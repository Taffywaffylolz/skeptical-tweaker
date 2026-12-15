package com.skeptical.engine

import com.skeptical.models.AppxSpec
import com.skeptical.models.CapabilitySpec
import com.skeptical.models.FeatureSpec
import com.skeptical.models.GameProfileSpec
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakStatus
import com.skeptical.tweaks.GameCatalog
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry
import java.nio.file.Files
import java.nio.file.Path
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

/** Windows optional features / capabilities via DISM PowerShell cmdlets. */
object FeatureHandler : SpecHandler {
    private fun state(name: String): Pair<String?, String> {
        val ps = runPs(
            "\$f = Get-WindowsOptionalFeature -Online -FeatureName ${q(name)} -ErrorAction Stop; " +
                "if (-not \$f) { throw 'Feature not found' }; Write-Output ([string]\$f.State)",
            60,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        return ps.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty() to ""
    }

    private fun isDisabledLabel(s: String) = s.startsWith("Disabled", true) || s.equals("DisablePending", true)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as FeatureSpec
        if (spec.blockedReason != null) return RuntimeCheck(TweakStatus.UNAVAILABLE, spec.blockedReason, "Protected")
        if (!admin) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Run Skeptical as administrator to inspect Windows optional features.", "Requires administrator")
        val (state, err) = state(spec.featureName)
        if (state == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Optional feature '${spec.featureName}' is not present on this PC ($err).", "Unavailable")
        return if (isDisabledLabel(state)) RuntimeCheck(TweakStatus.APPLIED, "Feature state: $state.", state)
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Feature state: $state.", state)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as FeatureSpec
        if (spec.blockedReason != null) return ApplyOutcome(OpResult(false, spec.blockedReason, unavailable = true))
        if (!admin) return ApplyOutcome(OpResult(false, "Administrator privileges are required to change optional features.", needsAdmin = true))
        val (before, err) = state(spec.featureName)
        if (before == null) return ApplyOutcome(OpResult(false, "Optional feature '${spec.featureName}' is not present on this PC.", err, unavailable = true))
        val payload = BackupPayload(text = before, note = "optional feature ${spec.featureName}")
        val ps = runPs("Disable-WindowsOptionalFeature -Online -FeatureName ${q(spec.featureName)} -NoRestart -ErrorAction Stop | Out-Null; Write-Output 'OK'", 420)
        if (!ps.ok) return ApplyOutcome(OpResult(false, "DISM could not disable '${spec.featureName}'.", firstErrorLine(ps.error)), payload)
        val (after, aerr) = state(spec.featureName)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the feature state after disabling it.", aerr), payload)
        return if (isDisabledLabel(after)) {
            val pending = after.equals("DisablePending", true)
            ApplyOutcome(OpResult(true, "Feature '${spec.featureName}' disabled and verified.", if (pending) "Windows marked the feature DisablePending; restart Windows to finish." else "State: $after"), payload, after)
        } else ApplyOutcome(OpResult(false, "The feature is still enabled after the request.", "State: $after. A pending restart may be required; restart and re-check."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as FeatureSpec
        if (!admin) return OpResult(false, "Administrator privileges are required to change optional features.", needsAdmin = true)
        if (isDisabledLabel(backup.text.trim())) return OpResult(true, "Feature was already disabled before applying; nothing was changed.")
        val ps = runPs("Enable-WindowsOptionalFeature -Online -FeatureName ${q(spec.featureName)} -NoRestart -ErrorAction Stop | Out-Null; Write-Output 'OK'", 420)
        if (!ps.ok) return OpResult(false, "DISM could not re-enable '${spec.featureName}'.", firstErrorLine(ps.error))
        val (after, err) = state(spec.featureName)
        if (after == null) return OpResult(false, "Could not verify the feature state after re-enabling it.", err)
        return if (after.equals("Enabled", true) || after.equals("EnablePending", true)) {
            OpResult(true, "Feature '${spec.featureName}' enabled${if (after.equals("EnablePending", true)) " (restart pending)" else ""} and verified.", "State: $after")
        } else OpResult(false, "The feature is not enabled after the request.", "State: $after. A pending restart may be required.")
    }
}

object CapabilityHandler : SpecHandler {
    private fun state(name: String): Pair<String?, String> {
        val ps = runPs(
            "\$c = Get-WindowsCapability -Online -Name ${q(name)} -ErrorAction Stop; " +
                "if (-not \$c) { throw 'Capability not found' }; Write-Output (([string]\$c.State).Split('.')[-1])",
            90,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        return ps.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty() to ""
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as CapabilitySpec
        if (spec.blockedReason != null) return RuntimeCheck(TweakStatus.UNAVAILABLE, spec.blockedReason, "Protected")
        if (!admin) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Run Skeptical as administrator to inspect Windows capabilities.", "Requires administrator")
        val (state, err) = state(spec.capabilityName)
        if (state == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Capability '${spec.capabilityName.substringBefore("~~~~")}' is not available on this PC ($err).", "Unavailable")
        return when {
            state.equals("Installed", true) -> RuntimeCheck(TweakStatus.NOT_APPLIED, "Capability state: Installed.", state)
            state.equals("UninstallPending", true) -> RuntimeCheck(TweakStatus.APPLIED, "Capability is pending removal.", state)
            state.contains("NotPresent", true) -> RuntimeCheck(TweakStatus.UNAVAILABLE, "Capability is not installed on this PC.", state)
            else -> RuntimeCheck(TweakStatus.NOT_APPLIED, "Capability state: $state.", state)
        }
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as CapabilitySpec
        if (spec.blockedReason != null) return ApplyOutcome(OpResult(false, spec.blockedReason, unavailable = true))
        if (!admin) return ApplyOutcome(OpResult(false, "Administrator privileges are required to change Windows capabilities.", needsAdmin = true))
        val (before, err) = state(spec.capabilityName)
        if (before == null) return ApplyOutcome(OpResult(false, "Capability '${spec.capabilityName.substringBefore("~~~~")}' is not available on this PC.", err, unavailable = true))
        if (!before.equals("Installed", true)) return ApplyOutcome(OpResult(false, "Capability is not installed on this PC.", "State: $before", unavailable = true))
        val payload = BackupPayload(text = before, note = "capability ${spec.capabilityName}")
        val ps = runPs("Remove-WindowsCapability -Online -Name ${q(spec.capabilityName)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 420)
        if (!ps.ok) return ApplyOutcome(OpResult(false, "DISM could not remove '${spec.capabilityName.substringBefore("~~~~")}'.", firstErrorLine(ps.error)), payload)
        val (after, aerr) = state(spec.capabilityName)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the capability state after removal.", aerr), payload)
        return if (after.contains("NotPresent", true) || after.equals("UninstallPending", true)) {
            ApplyOutcome(OpResult(true, "Capability removed and verified.", if (after.equals("UninstallPending", true)) "Restart pending to finish removal." else "State: $after"), payload, after)
        } else ApplyOutcome(OpResult(false, "The capability is still installed after the request.", "State: $after"), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as CapabilitySpec
        if (!admin) return OpResult(false, "Administrator privileges are required to change Windows capabilities.", needsAdmin = true)
        val ps = runPs("Add-WindowsCapability -Online -Name ${q(spec.capabilityName)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 600)
        if (!ps.ok) return OpResult(false, "Windows could not add the capability back. It may need internet access or installation media.", firstErrorLine(ps.error))
        val (after, err) = state(spec.capabilityName)
        if (after == null) return OpResult(false, "Could not verify the capability state after adding it back.", err)
        return if (after.equals("Installed", true) || after.equals("InstallPending", true)) {
            OpResult(true, "Capability restored${if (after.equals("InstallPending", true)) " (restart pending)" else ""} and verified.")
        } else OpResult(false, "The capability is not installed after the request.", "State: $after. It may need internet access or a restart.")
    }
}

/** Store (AppX) packages for the current user. */
object AppxHandler : SpecHandler {
    private data class AppxState(val fullName: String, val location: String)

    private fun state(name: String): Pair<AppxState?, String> {
        val ps = runPs(
            "\$p = Get-AppxPackage -Name ${q(name)} -ErrorAction SilentlyContinue | Select-Object -First 1; " +
                "if (-not \$p) { Write-Output 'MISSING' } else { Write-Output ('PRESENT' + [char]1 + \$p.PackageFullName + [char]1 + \$p.InstallLocation) }",
            40,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val line = ps.output.lines().lastOrNull { it.trim().startsWith("MISSING") || it.trim().startsWith("PRESENT") }?.trim()
            ?: return null to "Empty package query output."
        if (line == "MISSING") return null to "MISSING"
        val parts = line.split('\u0001')
        return AppxState(parts.getOrNull(1).orEmpty(), parts.getOrNull(2).orEmpty()) to ""
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as AppxSpec
        if (spec.blockedReason != null) return RuntimeCheck(TweakStatus.UNAVAILABLE, spec.blockedReason, "Protected")
        val (st, err) = state(spec.packageName)
        if (st == null) {
            return if (err == "MISSING") RuntimeCheck(TweakStatus.UNAVAILABLE, "App package '${spec.packageName}' is not installed for the current user.", "Not installed")
            else RuntimeCheck(TweakStatus.ERROR, "Could not query app packages: $err", "Unreadable")
        }
        return RuntimeCheck(TweakStatus.NOT_APPLIED, "App package is installed for the current user.", st.fullName)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as AppxSpec
        if (spec.blockedReason != null) return ApplyOutcome(OpResult(false, spec.blockedReason, unavailable = true))
        val (st, err) = state(spec.packageName)
        if (st == null) {
            return ApplyOutcome(OpResult(false, "App package '${spec.packageName}' is not installed for the current user.", err, unavailable = err == "MISSING"))
        }
        val payload = BackupPayload(text = st.fullName + "\u0002" + st.location, note = "appx ${spec.packageName}")
        val ps = runPs("Remove-AppxPackage -Package ${q(st.fullName)} -ErrorAction Stop; Write-Output 'OK'", 90)
        if (!ps.ok) return ApplyOutcome(OpResult(false, "Windows could not remove '${spec.packageName}'.", firstErrorLine(ps.error)), payload)
        val (after, aerr) = state(spec.packageName)
        return if (after == null && aerr == "MISSING") {
            ApplyOutcome(OpResult(true, "App '${spec.packageName}' removed for the current user and verified.", "The package files may remain in WindowsApps; revert re-registers the app from the saved install location."), payload, "Removed for current user")
        } else ApplyOutcome(OpResult(false, "The app package is still installed after the request.", aerr), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as AppxSpec
        val parts = backup.text.split('\u0002')
        val location = parts.getOrNull(1).orEmpty()
        if (location.isBlank()) return OpResult(false, "The app package backup is invalid.")
        val manifest = Path.of(location).resolve("AppxManifest.xml")
        if (!Files.exists(manifest)) {
            return OpResult(false, "The original app files are no longer present at $location, so the package cannot be re-registered. Reinstall '${spec.packageName}' from Microsoft Store.", "Missing manifest: $manifest")
        }
        val ps = runPs("Add-AppxPackage -DisableDevelopmentMode -Register ${q(manifest.toAbsolutePath().toString())} -ErrorAction Stop; Write-Output 'OK'", 90)
        if (!ps.ok) return OpResult(false, "Windows could not re-register '${spec.packageName}'.", firstErrorLine(ps.error))
        val (after, err) = state(spec.packageName)
        return if (after != null) OpResult(true, "App '${spec.packageName}' restored and verified.")
        else OpResult(false, "The app package is not installed after the restore attempt.", err.ifBlank { "Package still missing." })
    }
}

/** Locates installed game executables for per-game profile tweaks. */
object GameLocator {
    private val cache = ConcurrentHashMap<String, Optional<String>>()

    fun findExecutable(spec: GameProfileSpec): String? = findExecutable(spec.gameId, spec.exeName)

    fun findExecutable(gameId: String, exeName: String): String? {
        val game = GameCatalog.games.firstOrNull { it.id == gameId }
        val markers = game?.installMarkers ?: emptyList()
        val key = exeName.lowercase() + "|" + markers.joinToString("|")
        return cache.getOrPut(key) { Optional.ofNullable(search(exeName, markers)) }.orElse(null)
    }

    private fun search(exeName: String, markers: List<String>): String? {
        val roots = LinkedHashSet<Path>()
        fun add(path: String?) {
            if (path.isNullOrBlank()) return
            try {
                val p = Path.of(path)
                if (Files.isDirectory(p)) roots.add(p)
            } catch (_: Throwable) { }
        }
        add(System.getenv("ProgramFiles"))
        add(System.getenv("ProgramFiles(x86)"))
        add(System.getenv("ProgramData"))
        add(System.getenv("LOCALAPPDATA"))
        add(System.getenv("APPDATA"))
        try { FileSystems_drives().forEach { add(it) } } catch (_: Throwable) { }

        // Steam libraries
        val steamRoots = LinkedHashSet<String>()
        WinRegistry.readString("HKCU", "Software\\Valve\\Steam", "SteamPath")?.let { steamRoots.add(it) }
        WinRegistry.readString("HKLM", "SOFTWARE\\WOW6432Node\\Valve\\Steam", "InstallPath")?.let { steamRoots.add(it) }
        for (sr in steamRoots) {
            add(sr.replace("/", "\\"))
            val vdf = Path.of(sr.replace("/", "\\"), "steamapps", "libraryfolders.vdf")
            try {
                if (Files.exists(vdf)) {
                    val text = Files.readString(vdf)
                    Regex("\"path\"\\s+\"([^\"]+)\"").findAll(text).forEach { m ->
                        add(m.groupValues[1].replace("\\\\", "\\"))
                    }
                }
            } catch (_: Throwable) { }
        }
        // Epic Games manifest install locations
        val manifestDir = Path.of(System.getenv("ProgramData") ?: "C:\\ProgramData", "Epic", "EpicGamesLauncher", "Data", "Manifests")
        try {
            if (Files.isDirectory(manifestDir)) {
                Files.list(manifestDir).use { stream ->
                    stream.filter { it.fileName.toString().endsWith(".item", true) }.limit(80).forEach { item ->
                        try {
                            val text = Files.readString(item)
                            Regex("\"InstallLocation\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)?.let { loc ->
                                val cleaned = loc.replace("\\\\", "\\")
                                add(cleaned)
                                add(Path.of(cleaned).parent?.toString())
                            }
                        } catch (_: Throwable) { }
                    }
                }
            }
        } catch (_: Throwable) { }
        // Xbox / common game folders on every fixed drive
        try {
            FileSystems_drives().forEach { drive ->
                add(Path.of(drive, "XboxGames").toString())
                add(Path.of(drive, "Riot Games").toString())
                add(Path.of(drive, "Games").toString())
            }
        } catch (_: Throwable) { }

        for (root in roots) {
            for (marker in markers) {
                val dir = try { root.resolve(marker) } catch (_: Throwable) { continue }
                if (!Files.isDirectory(dir)) continue
                findIn(dir, exeName, 8)?.let { return it }
            }
            // Direct check in a few usual locations below the root
            for (sub in listOf("Games", "Riot Games", "Epic Games", "XboxGames")) {
                val dir = root.resolve(sub)
                if (Files.isDirectory(dir)) findIn(dir, exeName, 6)?.let { return it }
            }
        }
        return null
    }

    private fun FileSystems_drives(): List<String> =
        java.io.File.listRoots().filter { it.canRead() }.map { it.absolutePath }

    private fun findIn(dir: Path, exeName: String, depth: Int): String? {
        return try {
            Files.walk(dir, depth).use { stream ->
                stream.filter { Files.isRegularFile(it) && it.fileName.toString().equals(exeName, true) }
                    .findFirst().map { it.toAbsolutePath().toString() }.orElse(null)
            }
        } catch (_: Throwable) {
            null
        }
    }
}

/** Per-game GPU preference, fullscreen optimization and DPI compatibility flags. */
object GameProfileHandler : SpecHandler {
    private const val GPU_KEY = "Software\\Microsoft\\DirectX\\UserGpuPreferences"
    private const val LAYERS_KEY = "Software\\Microsoft\\Windows NT\\CurrentVersion\\AppCompatFlags\\Layers"

    private fun readRaw(key: String, value: String): Pair<String?, String?> {
        // returns (text or null when missing, error message or null)
        return when (val r = WinRegistry.read("HKCU", key, value)) {
            is RegRead.Present -> ((r.data as? RegData.Text)?.value ?: "") to null
            is RegRead.Missing -> null to null
            is RegRead.Failure -> null to r.message
        }
    }

    private fun flagsOf(raw: String?): List<String> =
        raw.orEmpty().split(Regex("\\s+")).map { it.trim().uppercase() }.filter { it.isNotEmpty() && it != "~" }.distinct()

    private fun gpuValueOf(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw.split(';').map { it.trim() }.filter { it.contains('=') }
            .firstOrNull { it.substringBefore('=').trim().equals("GpuPreference", true) }?.substringAfter('=')?.trim()
    }

    private fun targetFlag(spec: GameProfileSpec): String = spec.stringValue.orEmpty().replace("~", "").trim().uppercase()

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as GameProfileSpec
        val exe = GameLocator.findExecutable(spec)
            ?: return RuntimeCheck(TweakStatus.UNAVAILABLE, "${spec.gameName} executable (${spec.exeName}) was not detected on this PC.", "Game not detected")
        return when (spec.setting) {
            "gpu_preference" -> {
                val (raw, err) = readRaw(GPU_KEY, exe)
                if (err != null) return RuntimeCheck(TweakStatus.ERROR, "Could not read the GPU preference: $err", "Unreadable")
                val gpu = gpuValueOf(raw)
                if (gpu == "2") RuntimeCheck(TweakStatus.APPLIED, "GPU preference is High performance for ${spec.exeName}.", "GpuPreference=2")
                else RuntimeCheck(TweakStatus.NOT_APPLIED, "GPU preference is ${if (gpu == null) "not set" else "GpuPreference=$gpu"}.", gpu?.let { "GpuPreference=$it" } ?: "Not set")
            }
            "disable_fso", "high_dpi" -> {
                val (raw, err) = readRaw(LAYERS_KEY, exe)
                if (err != null) return RuntimeCheck(TweakStatus.ERROR, "Could not read compatibility flags: $err", "Unreadable")
                val flag = targetFlag(spec)
                val has = flagsOf(raw).contains(flag)
                RuntimeCheck(
                    if (has) TweakStatus.APPLIED else TweakStatus.NOT_APPLIED,
                    if (has) "Compatibility flag $flag is set for ${spec.exeName}." else "Compatibility flag $flag is not set for ${spec.exeName}.",
                    flagsOf(raw).joinToString(" ").ifBlank { "(none)" },
                )
            }
            else -> RuntimeCheck(TweakStatus.ERROR, "Unknown game profile setting '${spec.setting}'.", "Unsupported")
        }
    }

    private fun writeSz(key: String, value: String, data: String): RegRead =
        WinRegistry.write("HKCU", key, value, RegType.SZ, RegData.Text(data))

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as GameProfileSpec
        val exe = GameLocator.findExecutable(spec)
            ?: return ApplyOutcome(OpResult(false, "${spec.gameName} executable (${spec.exeName}) was not detected on this PC, so this profile cannot be applied.", unavailable = true))
        return when (spec.setting) {
            "gpu_preference" -> {
                val (raw, err) = readRaw(GPU_KEY, exe)
                if (err != null) return ApplyOutcome(OpResult(false, "Could not read the current GPU preference: $err"))
                val payload = BackupPayload(text = raw ?: "M", note = "gpu preference for $exe")
                val parts = raw.orEmpty().split(';').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("GpuPreference=", true) }.toMutableList()
                parts.add("GpuPreference=2")
                val newValue = parts.joinToString(";") + ";"
                val w = writeSz(GPU_KEY, exe, newValue)
                if (w is RegRead.Failure) return ApplyOutcome(OpResult(false, "Could not write the GPU preference: ${w.message}", w.message), payload)
                val (after, aerr) = readRaw(GPU_KEY, exe)
                return if (gpuValueOf(after) == "2") ApplyOutcome(OpResult(true, "High-performance GPU preference set for ${spec.exeName} and verified.", "GpuPreference=2"), payload, "GpuPreference=2")
                else ApplyOutcome(OpResult(false, "The GPU preference did not persist.", aerr ?: "Value not found after writing."), payload)
            }
            "disable_fso", "high_dpi" -> {
                val (raw, err) = readRaw(LAYERS_KEY, exe)
                if (err != null) return ApplyOutcome(OpResult(false, "Could not read compatibility flags: $err"))
                val flag = targetFlag(spec)
                val payload = BackupPayload(text = raw ?: "M", note = "compat flags for $exe")
                val flags = flagsOf(raw).toMutableList()
                if (!flags.contains(flag)) flags.add(flag)
                val newValue = "~ " + flags.joinToString(" ")
                val w = writeSz(LAYERS_KEY, exe, newValue)
                if (w is RegRead.Failure) return ApplyOutcome(OpResult(false, "Could not write compatibility flags: ${w.message}", w.message), payload)
                val (after, aerr) = readRaw(LAYERS_KEY, exe)
                return if (flagsOf(after).contains(flag)) ApplyOutcome(OpResult(true, "Compatibility flag $flag applied for ${spec.exeName} and verified.", newValue), payload, newValue)
                else ApplyOutcome(OpResult(false, "The compatibility flag did not persist.", aerr ?: "Value not found after writing."), payload)
            }
            else -> return ApplyOutcome(OpResult(false, "Unsupported game profile setting '${spec.setting}'."))
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as GameProfileSpec
        val exe = GameLocator.findExecutable(spec)
            ?: return OpResult(false, "${spec.gameName} executable (${spec.exeName}) is not detected, so its profile cannot be reverted automatically.", unavailable = true)
        return when (spec.setting) {
            "gpu_preference" -> {
                if (backup.text == "M") {
                    val del = WinRegistry.deleteValue("HKCU", GPU_KEY, exe)
                    if (del is RegRead.Failure) return OpResult(false, "Could not remove the GPU preference: ${del.message}")
                    val (after, _) = readRaw(GPU_KEY, exe)
                    return if (after == null) OpResult(true, "GPU preference removed; Windows will decide again.") else OpResult(false, "The GPU preference value is still present.")
                }
                val w = writeSz(GPU_KEY, exe, backup.text)
                if (w is RegRead.Failure) return OpResult(false, "Could not restore the previous GPU preference: ${w.message}")
                val (after, _) = readRaw(GPU_KEY, exe)
                return if (after == backup.text) OpResult(true, "Previous GPU preference restored.") else OpResult(false, "The GPU preference did not return to its previous value.")
            }
            "disable_fso", "high_dpi" -> {
                val flag = targetFlag(spec)
                val (raw, err) = readRaw(LAYERS_KEY, exe)
                if (err != null) return OpResult(false, "Could not read compatibility flags: $err")
                val remaining = flagsOf(raw).filter { it != flag }
                if (remaining.isEmpty()) {
                    val del = WinRegistry.deleteValue("HKCU", LAYERS_KEY, exe)
                    if (del is RegRead.Failure) return OpResult(false, "Could not clear the compatibility flags: ${del.message}")
                    val (after, _) = readRaw(LAYERS_KEY, exe)
                    return if (after == null) OpResult(true, "Compatibility flag $flag removed; no flags remain for ${spec.exeName}.")
                    else OpResult(false, "Compatibility flags are still present for ${spec.exeName}.", "Remaining value: $after")
                }
                val newValue = "~ " + remaining.joinToString(" ")
                val w = writeSz(LAYERS_KEY, exe, newValue)
                if (w is RegRead.Failure) return OpResult(false, "Could not update compatibility flags: ${w.message}")
                val (after, _) = readRaw(LAYERS_KEY, exe)
                return if (!flagsOf(after).contains(flag)) OpResult(true, "Compatibility flag $flag removed; other flags were kept.", newValue)
                else OpResult(false, "The compatibility flag is still set after the revert.")
            }
            else -> return OpResult(false, "Unsupported game profile setting '${spec.setting}'.")
        }
    }
}
