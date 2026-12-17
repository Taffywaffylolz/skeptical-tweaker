package com.skeptical.tweaks

import com.skeptical.util.AppJson
import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.Duration

/**
 * Live catalog fetched from the hosted Skeptical API. The payload can add or replace
 * registry/policy tweaks and event-log channels without shipping a new app build.
 * It can never inject arbitrary code: entries are parsed into the same registry and
 * event-log specs the bundled catalog uses, then checked by CatalogValidator.
 */
@Serializable
data class RemoteCatalogDto(
    val schema: Int = 1,
    val version: Long = 0,
    val checksum: String = "",
    val publishedAt: String = "",
    val policyCount: Int = 0,
    val logCount: Int = 0,
    val note: String = "",
    val policies: List<RegistryTweaksGenerated.Dto> = emptyList(),
    val logs: List<StaticResources.LogDto> = emptyList(),
)

object RemoteCatalog {
    private const val MAX_POLICIES = 20_000
    private const val MAX_LOGS = 20_000
    private val forbiddenPolicy = Regex(
        "(windows defender|windows firewall|applocker|smartscreen|bitlocker|credential guard|device guard|exploit guard|windows update|waasmedic|update orchestrator|winrm|remote desktop|remote assistance)",
        RegexOption.IGNORE_CASE,
    )

    private val lock = Any()

    @Volatile
    var current: RemoteCatalogDto? = null
        private set

    @Volatile
    private var cacheLoaded: Boolean = false

    val cacheFile: java.nio.file.Path get() = AppPaths.cacheDir.resolve("catalog-remote.json")

    /** Loads the cached live catalog once so offline launches keep the latest fetched data. */
    fun ensureCacheLoaded(): RemoteCatalogDto? {
        synchronized(lock) {
            if (!cacheLoaded) {
                cacheLoaded = true
                current = readCache()
            }
            return current
        }
    }

    fun cachedChecksum(): String? = ensureCacheLoaded()?.checksum?.takeIf { it.isNotBlank() }

    /** Checks a server or cache payload before it can enter the catalog. Returns null when valid. */
    fun validate(dto: RemoteCatalogDto): String? {
        if (dto.schema != 1) return "Unsupported catalog schema ${dto.schema}."
        if (dto.policies.size > MAX_POLICIES) return "Too many policy entries."
        if (dto.logs.size > MAX_LOGS) return "Too many event-log entries."
        if (dto.policies.isEmpty() && dto.logs.isEmpty()) return "The catalog has no entries."

        val policyIds = HashSet<String>()
        for (p in dto.policies) {
            if (!policyIds.add(p.id)) return "Duplicate policy id: ${p.id}"
            if (p.id.length > 160 || !Regex("^[a-z0-9][a-z0-9_.-]*$").matches(p.id)) return "Invalid policy id: ${p.id}"
            if (p.name.isBlank() || p.name.length > 300) return "Invalid policy name for ${p.id}."
            if (p.description.isBlank() || p.description.length > 1000) return "Invalid policy description for ${p.id}."
            if (p.explanation.length < 40 || p.explanation.length > 4000) return "Invalid policy explanation for ${p.id}."
            if (p.key.isBlank() || p.key.length > 1024 || p.key.contains('\u0000')) return "Invalid registry key for ${p.id}."
            if (p.valueName.isBlank() || p.valueName.length > 500) return "Invalid registry value name for ${p.id}."
            if (forbiddenPolicy.containsMatchIn("${p.name} ${p.key} ${p.valueName}")) return "Policy ${p.id} targets a protected security or update setting."
        }
        val builtPolicies = RegistryTweaksGenerated.fromDtos(dto.policies)
        if (builtPolicies.size != dto.policies.size) return "Some policy entries have an invalid type, category or value."

        val logNames = HashSet<String>()
        for (l in dto.logs) {
            if (l.logName.isBlank() || l.logName.length > 512) return "Invalid event-log channel name."
            if (!logNames.add(l.logName.lowercase())) return "Duplicate event-log channel: ${l.logName}"
            if (StaticTweakFactory.isProtectedLog(l.logName)) return "Protected event-log channel: ${l.logName}"
            if (l.maxSizeBytes < 0) return "Invalid size for event-log channel ${l.logName}."
        }
        val builtLogs = StaticTweakFactory.logTweaks(dto.logs)

        val issues = CatalogValidator.validate(builtPolicies + builtLogs)
        if (issues.isNotEmpty()) {
            val first = issues.first()
            return "${first.tweakId}: ${first.problem}"
        }
        return null
    }

    /** Stores a validated catalog in memory and in the local cache. */
    fun install(dto: RemoteCatalogDto): Boolean {
        if (validate(dto) != null) return false
        synchronized(lock) {
            current = dto
            cacheLoaded = true
            try {
                Files.createDirectories(cacheFile.parent)
                val tmp = cacheFile.resolveSibling("catalog-remote.json.tmp")
                Files.writeString(tmp, AppJson.encodeToString(RemoteCatalogDto.serializer(), dto), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
                Files.move(tmp, cacheFile, StandardCopyOption.REPLACE_EXISTING)
            } catch (t: Throwable) {
                AppLogger.warn("Could not write the live catalog cache", t)
            }
        }
        return true
    }

    /** Drops the in-memory catalog and cached file. Returns the previous catalog, for tests. */
    internal fun resetForTest(): RemoteCatalogDto? {
        synchronized(lock) {
            val prev = current
            current = null
            cacheLoaded = false
            try {
                Files.deleteIfExists(cacheFile)
            } catch (_: Throwable) { }
            return prev
        }
    }

    /** Clears only the in-memory copy so the cached file is read again, as on a fresh launch. */
    internal fun clearMemoryForTest() {
        synchronized(lock) {
            current = null
            cacheLoaded = false
        }
    }

    internal fun restoreForTest(dto: RemoteCatalogDto?) {
        synchronized(lock) {
            current = dto
            cacheLoaded = dto != null
        }
    }

    private fun readCache(): RemoteCatalogDto? {
        return try {
            val file = cacheFile
            if (!Files.exists(file)) return null
            val dto = AppJson.decodeFromString(RemoteCatalogDto.serializer(), Files.readString(file))
            val problem = validate(dto)
            if (problem != null) {
                AppLogger.warn("Ignoring invalid cached live catalog: $problem")
                null
            } else dto
        } catch (t: Throwable) {
            AppLogger.warn("Could not read the live catalog cache: ${t.message}")
            null
        }
    }
}

/** Client for GET /api/catalog on the hosted Skeptical API (Render, same service as auth). */
class RemoteCatalogClient(val baseUrl: String) {
    val enabled: Boolean get() = baseUrl.startsWith("http")
    private val base = baseUrl.trim().trimEnd('/')
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    sealed interface FetchResult {
        data class Updated(val catalog: RemoteCatalogDto) : FetchResult
        data class UpToDate(val catalog: RemoteCatalogDto?) : FetchResult
        data object NoCatalog : FetchResult
        data class Failed(val message: String) : FetchResult
    }

    /**
     * Fetches the latest catalog. Sends If-None-Match from the cached checksum so an
     * unchanged catalog costs a 304 reply instead of a full download.
     */
    fun fetch(timeoutSeconds: Long = 60): FetchResult {
        if (!enabled) return FetchResult.Failed("No catalog API is configured.")
        return try {
            val uri = URI.create("$base/api/catalog")
            val builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Accept", "application/json")
                .GET()
            val checksum = RemoteCatalog.cachedChecksum()
            if (!checksum.isNullOrBlank()) builder.header("If-None-Match", "\"$checksum\"")
            val res = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(Charsets.UTF_8))
            when (res.statusCode()) {
                200 -> {
                    val dto = try {
                        AppJson.decodeFromString(RemoteCatalogDto.serializer(), res.body())
                    } catch (t: Throwable) {
                        return FetchResult.Failed("The catalog server sent an unreadable reply.")
                    }
                    val problem = RemoteCatalog.validate(dto)
                    if (problem != null) return FetchResult.Failed("The catalog update was rejected: $problem")
                    if (!RemoteCatalog.install(dto)) return FetchResult.Failed("The catalog update could not be saved.")
                    FetchResult.Updated(dto)
                }
                304 -> FetchResult.UpToDate(RemoteCatalog.ensureCacheLoaded())
                404 -> FetchResult.NoCatalog
                else -> FetchResult.Failed("The catalog server replied with HTTP ${res.statusCode()}.")
            }
        } catch (t: Throwable) {
            AppLogger.warn("Live catalog check failed", t)
            FetchResult.Failed("Could not reach the catalog server. Check your internet connection and try again.")
        }
    }

    companion object {
        /**
         * Catalog API base address:
         *  1. SKEPTICAL_CATALOG_URL environment variable,
         *  2. a line in <app data>/catalog-server.txt,
         *  3. the hosted Render service in DEFAULT_API_BASE_URL.
         */
        fun fromConfig(): RemoteCatalogClient {
            val env = System.getenv("SKEPTICAL_CATALOG_URL")?.trim().orEmpty()
            if (env.startsWith("http")) return RemoteCatalogClient(env)
            val fromFile = try {
                val file = AppPaths.dataDir.resolve("catalog-server.txt")
                if (Files.exists(file)) Files.readAllLines(file).firstOrNull { it.isNotBlank() && !it.trim().startsWith("#") }?.trim().orEmpty() else ""
            } catch (_: Throwable) {
                ""
            }
            if (fromFile.startsWith("http")) return RemoteCatalogClient(fromFile)
            return RemoteCatalogClient(DEFAULT_API_BASE_URL)
        }

        const val DEFAULT_API_BASE_URL: String = "https://skeptical-login.onrender.com"
    }
}
