package com.skeptical

import com.skeptical.models.HostDiscovery
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.RegistrySpec
import com.skeptical.tweaks.CatalogAssembler
import com.skeptical.tweaks.RegistryTweaksGenerated
import com.skeptical.tweaks.RemoteCatalog
import com.skeptical.tweaks.RemoteCatalogClient
import com.skeptical.tweaks.RemoteCatalogDto
import com.skeptical.tweaks.StaticResources
import com.skeptical.util.AppJson
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteCatalogTest {
    private fun policy(
        id: String,
        name: String = "Remote test policy",
        key: String = "Software\\Skeptical\\CatalogTest",
        valueName: String = "EnableTest",
        type: String = "DWORD",
        on: String = "1",
        off: String? = "0",
        explanation: String = "This is a test registry policy from the live catalog with enough explanation text for validation.",
        category: String = "WINDOWS_PERFORMANCE",
    ) = RegistryTweaksGenerated.Dto(
        id = id,
        name = name,
        description = "Test policy from the hosted catalog.",
        category = category,
        hive = "HKCU",
        key = key,
        valueName = valueName,
        type = type,
        on = on,
        off = off,
        risk = "LOW",
        admin = false,
        windows = "Windows 10 / 11",
        explanation = explanation,
        tags = listOf("policy", "test"),
    )

    private fun log(name: String = "Microsoft-Windows-Skeptical-Test/Operational") =
        StaticResources.LogDto(logName = name, logType = "Operational", maxSizeBytes = 2L * 1024 * 1024, isEnabled = true)

    @Test
    fun remoteCatalogAddsReplacesAndMergesWithBundle() {
        val baseline = CatalogAssembler.build(HostDiscovery(), firewallRules = emptyList(), includeDynamic = false)

        val firstBundled = RegistryTweaksGenerated.all.first()
        val spec = firstBundled.spec as RegistrySpec
        val on = when (val data = spec.applyValue) {
            is RegData.Dword -> data.value.toString()
            is RegData.Qword -> data.value.toString()
            is RegData.Text -> data.value
            else -> error("Unexpected bundled policy value: $data")
        }
        val off = when (val data = spec.revertValue) {
            null -> null
            is RegData.Dword -> data.value.toString()
            is RegData.Qword -> data.value.toString()
            is RegData.Text -> data.value
            else -> null
        }
        val override = RegistryTweaksGenerated.Dto(
            id = "reg.remote.override.test",
            name = "Remote override of ${firstBundled.name}",
            description = firstBundled.description,
            category = firstBundled.category.name,
            hive = spec.hive,
            key = spec.key,
            valueName = spec.valueName,
            type = when (spec.valueType) {
                RegType.DWORD -> "DWORD"
                RegType.QWORD -> "QWORD"
                RegType.SZ -> "SZ"
                RegType.EXPAND_SZ -> "EXPAND_SZ"
                else -> error("Unexpected type ${spec.valueType}")
            },
            on = on,
            off = off,
            risk = "LOW",
            admin = spec.hive.equals("HKLM", true),
            windows = "Windows 10 / 11",
            explanation = "This remote catalog entry overrides a bundled policy with the same registry target and carries a valid explanation.",
            tags = listOf("policy", "remote"),
        )
        val added = policy("reg.remote.test.catalog_1")
        val dto = RemoteCatalogDto(
            schema = 1,
            version = 3,
            checksum = "checksum-test",
            publishedAt = "2026-12-17T00:00:00Z",
            policyCount = 2,
            logCount = 1,
            policies = listOf(override, added),
            logs = listOf(log()),
        )
        assertNull(RemoteCatalog.validate(dto))

        val merged = CatalogAssembler.build(HostDiscovery(), firewallRules = emptyList(), includeDynamic = false, remote = dto)
        val byId = merged.tweaks.associateBy { it.id }
        assertNotNull(byId["reg.remote.override.test"], "remote override should be present")
        assertNotNull(byId[added.id], "remote new policy should be present")
        assertNull(byId[firstBundled.id], "bundled policy replaced by the remote override should be gone")
        assertTrue(merged.tweaks.any { it.id.startsWith("log.disable.") && it.name.contains("Skeptical-Test") })
        assertTrue(merged.tweaks.any { it.id.startsWith("log.size.") && it.name.contains("Skeptical-Test") })
        // 1 new policy + 2 tweaks for the new log; the override replaces one bundled tweak.
        assertEquals(baseline.total + 3, merged.total)
        assertEquals(baseline.total, CatalogAssembler.build(HostDiscovery(), firewallRules = emptyList(), includeDynamic = false).total)
    }

    @Test
    fun validationRejectsUnsafeOrBrokenEntries() {
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 2, version = 1, policies = listOf(policy("reg.remote.a")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1)))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, policies = listOf(policy("Bad ID!")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, policies = listOf(policy("reg.remote.a"), policy("reg.remote.a")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, policies = listOf(policy("reg.remote.a", explanation = "too short")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, policies = listOf(policy("reg.remote.a", key = "SOFTWARE\\Policies\\Microsoft\\Windows Defender", valueName = "DisableAntiSpyware")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, logs = listOf(log("Security")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, logs = listOf(log("Microsoft-Windows-Windows Defender/Operational")))))
        assertNotNull(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, logs = listOf(log(), log("microsoft-windows-skeptical-test/operational")))))
        assertFalse(RemoteCatalog.validate(RemoteCatalogDto(schema = 1, version = 1, policies = listOf(policy("reg.remote.ok")), logs = listOf(log()))) != null)
    }

    @Test
    fun clientAcceptsRealCatalogFromServerWhenConfigured() {
        val base = System.getenv("SKEPTICAL_CATALOG_TEST_URL")?.trim().orEmpty()
        if (base.isEmpty()) return
        val previous = RemoteCatalog.resetForTest()
        try {
            val client = RemoteCatalogClient(base)
            val first = client.fetch(timeoutSeconds = 60)
            assertTrue(first is RemoteCatalogClient.FetchResult.Updated, "real catalog fetch failed: $first")
            val catalog = (first as RemoteCatalogClient.FetchResult.Updated).catalog
            assertTrue(catalog.policies.size >= 1000, "expected the full policy catalog, got ${catalog.policies.size}")
            assertTrue(catalog.logs.size >= 100, "expected event-log channels, got ${catalog.logs.size}")
            assertEquals(catalog.version, RemoteCatalog.current?.version)
            val again = client.fetch(timeoutSeconds = 60)
            assertTrue(again is RemoteCatalogClient.FetchResult.UpToDate, "second real fetch should be 304: $again")
        } finally {
            RemoteCatalog.resetForTest()
            RemoteCatalog.restoreForTest(previous)
        }
    }

    @Test
    fun clientDownloadsCachesAndHandlesNotModified() {
        val previous = RemoteCatalog.resetForTest()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            var mode = "ok"
            val incoming = mutableListOf<String?>()
            val good = RemoteCatalogDto(
                schema = 1,
                version = 7,
                checksum = "abc123",
                publishedAt = "2026-12-17T00:00:00Z",
                policyCount = 1,
                logCount = 0,
                policies = listOf(policy("reg.remote.http.test")),
            )
            val goodBody = AppJson.encodeToString(RemoteCatalogDto.serializer(), good)
            server.createContext("/api/catalog") { exchange ->
                incoming += exchange.requestHeaders.getFirst("If-None-Match")
                when (mode) {
                    "ok" -> {
                        val etag = exchange.requestHeaders.getFirst("If-None-Match")
                        if (etag == "\"abc123\"") {
                            exchange.sendResponseHeaders(304, -1)
                            exchange.close()
                        } else {
                            val bytes = goodBody.toByteArray(Charsets.UTF_8)
                            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                            exchange.sendResponseHeaders(200, bytes.size.toLong())
                            exchange.responseBody.use { it.write(bytes) }
                        }
                    }
                    "invalid" -> {
                        val bytes = """{"schema":1,"version":8,"checksum":"bad","policies":[{"id":"reg.remote.bad","name":"x","description":"x","category":"WINDOWS_PERFORMANCE","hive":"HKCU","key":"Software\\X","valueName":"V","type":"DWORD","on":"1","explanation":"short"}]}""".toByteArray(Charsets.UTF_8)
                        exchange.sendResponseHeaders(200, bytes.size.toLong())
                        exchange.responseBody.use { it.write(bytes) }
                    }
                    "missing" -> {
                        val bytes = """{"error":"No catalog","code":"NO_CATALOG"}""".toByteArray(Charsets.UTF_8)
                        exchange.sendResponseHeaders(404, bytes.size.toLong())
                        exchange.responseBody.use { it.write(bytes) }
                    }
                }
            }
            server.start()
            val port = server.address.port
            val client = RemoteCatalogClient("http://127.0.0.1:$port")

            val first = client.fetch(timeoutSeconds = 5)
            assertTrue(first is RemoteCatalogClient.FetchResult.Updated, "first fetch should update: $first")
            assertEquals(7, (first as RemoteCatalogClient.FetchResult.Updated).catalog.version)
            assertEquals(7, RemoteCatalog.current?.version)
            assertTrue(Files.exists(RemoteCatalog.cacheFile), "catalog cache should be written")
            assertNull(incoming.first(), "first request must not send If-None-Match")

            val second = client.fetch(timeoutSeconds = 5)
            assertTrue(second is RemoteCatalogClient.FetchResult.UpToDate, "second fetch should be 304: $second")
            assertEquals("\"abc123\"", incoming.getOrNull(1))

            // Cached catalog survives a fresh load (simulates an offline restart).
            RemoteCatalog.clearMemoryForTest()
            val cached = RemoteCatalog.ensureCacheLoaded()
            assertNotNull(cached, "cache should load after restart")
            assertEquals("abc123", cached.checksum)

            mode = "invalid"
            val invalid = client.fetch(timeoutSeconds = 5)
            assertTrue(invalid is RemoteCatalogClient.FetchResult.Failed, "invalid payload must fail: $invalid")
            assertEquals("abc123", RemoteCatalog.current?.checksum, "invalid payload must not replace the catalog")

            mode = "missing"
            val missing = client.fetch(timeoutSeconds = 5)
            assertTrue(missing is RemoteCatalogClient.FetchResult.NoCatalog, "404 should mean no catalog: $missing")
        } finally {
            server.stop(0)
            RemoteCatalog.resetForTest()
            RemoteCatalog.restoreForTest(previous)
        }
    }
}
