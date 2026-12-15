package com.skeptical.engine

import com.skeptical.models.BcdSpec
import com.skeptical.models.DevicePowerSpec
import com.skeptical.models.DeviceSpec
import com.skeptical.models.FsutilSpec
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.StartupSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakRules
import com.skeptical.models.TweakStatus
import com.skeptical.util.AppPaths
import com.skeptical.util.ProcessRunner
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Registry Run keys and Startup folder shortcuts. */
object StartupHandler : SpecHandler {
    private fun isRegistry(spec: StartupSpec) = spec.sourceType.startsWith("HK") || spec.registryHive != null

    private fun regHive(spec: StartupSpec) = spec.registryHive ?: when (spec.sourceType) {
        "HKCU_RUN" -> "HKCU"
        else -> "HKLM"
    }

    private fun regKey(spec: StartupSpec) = spec.registryKey ?: when (spec.sourceType) {
        "HKLM_RUN32" -> "Software\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Run"
        else -> "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    }

    private fun folderSource(spec: StartupSpec): Path {
        val fromSpec = spec.command.takeIf { it.isNotBlank() }?.let { Path.of(it) }
        if (fromSpec != null && fromSpec.isAbsolute) return fromSpec
        val base = if (spec.sourceType == "STARTUP_COMMON") {
            Path.of(System.getenv("ProgramData") ?: "C:\\ProgramData", "Microsoft", "Windows", "Start Menu", "Programs", "StartUp")
        } else {
            Path.of(System.getenv("APPDATA") ?: (System.getProperty("user.home") + "\\AppData\\Roaming"), "Microsoft", "Windows", "Start Menu", "Programs", "Startup")
        }
        return base.resolve(spec.name)
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as StartupSpec
        if (isRegistry(spec)) {
            return when (val r = WinRegistry.read(regHive(spec), regKey(spec), spec.name)) {
                is RegRead.Present -> RuntimeCheck(TweakStatus.NOT_APPLIED, "Startup entry is present.", TweakRules.registryValueSummary(r.data, RegType.SZ))
                is RegRead.Missing -> RuntimeCheck(TweakStatus.UNAVAILABLE, "Startup entry is not present (already removed or not created yet).", "Not present")
                is RegRead.Failure -> RuntimeCheck(TweakStatus.ERROR, "Could not read the startup entry: ${r.message}", "Unreadable")
            }
        }
        val file = folderSource(spec)
        return if (Files.exists(file)) RuntimeCheck(TweakStatus.NOT_APPLIED, "Startup shortcut is present.", file.fileName.toString())
        else RuntimeCheck(TweakStatus.UNAVAILABLE, "Startup shortcut is not present (already removed or moved).", "Not present")
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as StartupSpec
        if (isRegistry(spec)) {
            val read = WinRegistry.read(regHive(spec), regKey(spec), spec.name)
            if (read is RegRead.Missing) return ApplyOutcome(OpResult(false, "Startup entry '${spec.name}' was not found; it may already be disabled.", unavailable = true))
            if (read is RegRead.Failure) return ApplyOutcome(OpResult(false, "Could not read the startup entry: ${read.message}", read.message))
            val value = (read as RegRead.Present).data as? RegData.Text
            val old = value?.value ?: spec.command
            val payload = BackupPayload(text = old, note = "startup ${regHive(spec)} ${regKey(spec)} ${spec.name}")
            val del = WinRegistry.deleteValue(regHive(spec), regKey(spec), spec.name)
            if (del is RegRead.Failure) return ApplyOutcome(OpResult(false, "Could not remove the startup entry: ${del.message}", del.message), payload)
            val after = WinRegistry.read(regHive(spec), regKey(spec), spec.name)
            return if (after is RegRead.Missing) {
                ApplyOutcome(OpResult(true, "Startup entry '${spec.name}' removed and verified.", "The program stays installed and can be started manually."), payload, "Disabled")
            } else ApplyOutcome(OpResult(false, "The startup entry is still present after removal."), payload)
        }
        val source = folderSource(spec)
        if (!Files.exists(source)) return ApplyOutcome(OpResult(false, "Startup shortcut '${spec.name}' was not found; it may already be disabled.", unavailable = true))
        val dir = AppPaths.backupDir.resolve("startup")
        Files.createDirectories(dir)
        val dest = dir.resolve("${System.currentTimeMillis()}_${spec.name}")
        return try {
            Files.move(source, dest, StandardCopyOption.REPLACE_EXISTING)
            val payload = BackupPayload(text = "folder", file = dest.toAbsolutePath().toString(), note = "startup shortcut ${spec.name}")
            if (!Files.exists(source) && Files.exists(dest)) {
                ApplyOutcome(OpResult(true, "Startup shortcut '${spec.name}' moved to the Skeptical backup folder.", "Backup: ${dest.fileName}"), payload, "Disabled (shortcut moved)")
            } else ApplyOutcome(OpResult(false, "The startup shortcut could not be moved."), payload)
        } catch (t: Throwable) {
            ApplyOutcome(OpResult(false, "Could not move the startup shortcut.", t.message ?: t.javaClass.simpleName))
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as StartupSpec
        if (isRegistry(spec)) {
            val old = backup.text
            if (old.isBlank()) return OpResult(false, "The startup entry backup is empty.")
            val write = WinRegistry.write(regHive(spec), regKey(spec), spec.name, RegType.SZ, RegData.Text(old))
            if (write is RegRead.Failure) return OpResult(false, "Could not restore the startup entry: ${write.message}", write.message)
            val check = WinRegistry.read(regHive(spec), regKey(spec), spec.name)
            return if (check is RegRead.Present && (check.data as? RegData.Text)?.value == old) {
                OpResult(true, "Startup entry '${spec.name}' restored and verified.")
            } else OpResult(false, "The startup entry was written but could not be verified.")
        }
        val saved = backup.file
        if (saved.isNullOrBlank() || !Files.exists(Path.of(saved))) {
            return OpResult(false, "The moved startup shortcut backup file is missing.", "Expected file: ${saved ?: "(none)"}")
        }
        val target = folderSource(spec)
        return try {
            Files.createDirectories(target.parent)
            Files.move(Path.of(saved), target, StandardCopyOption.REPLACE_EXISTING)
            if (Files.exists(target)) OpResult(true, "Startup shortcut '${spec.name}' restored to ${target.parent}.")
            else OpResult(false, "The shortcut was moved but is not present at the original location.")
        } catch (t: Throwable) {
            OpResult(false, "Could not restore the startup shortcut.", t.message ?: t.javaClass.simpleName)
        }
    }
}

/** Plug and Play device enable/disable using Disable-PnpDevice and Enable-PnpDevice. */
object DeviceHandler : SpecHandler {
    private fun state(instanceId: String): Pair<Pair<String, Int?>?, String> {
        val ps = runPs(
            "\$d = Get-PnpDevice -InstanceId ${q(instanceId)} -ErrorAction Stop; " +
                "if (-not \$d) { throw 'Device not found' }; Write-Output (([string]\$d.Status) + '|' + [string]\$d.Problem)",
            25,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val line = ps.output.lines().lastOrNull { it.contains('|') }?.trim() ?: return null to "Empty device query output."
        val parts = line.split('|')
        val status = parts.getOrNull(0).orEmpty().trim()
        val problem = parts.getOrNull(1)?.trim()?.toIntOrNull()
        return (status to problem) to ""
    }

    private fun isDisabled(s: Pair<String, Int?>) = s.second == 22 || (s.first.equals("Error", true) && s.second == 22) || s.first.equals("Unknown", true) && s.second == 22

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as DeviceSpec
        val (st, err) = state(spec.instanceId)
        if (st == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Device '${spec.friendlyName}' is no longer present ($err).", "Unavailable")
        val label = "${st.first}${st.second?.let { " (problem $it)" } ?: ""}"
        return if (isDisabled(st)) RuntimeCheck(TweakStatus.APPLIED, "Device is disabled (problem code 22).", label)
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Device is present: $label.", label)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as DeviceSpec
        val (before, err) = state(spec.instanceId)
        if (before == null) return ApplyOutcome(OpResult(false, "Device '${spec.friendlyName}' is not present on this PC.", err, unavailable = true))
        val payload = BackupPayload(text = "${before.first}|${before.second ?: ""}", note = "device ${spec.instanceId}")
        val ps = runPs("Disable-PnpDevice -InstanceId ${q(spec.instanceId)} -Confirm:\$false -ErrorAction Stop | Out-Null; Write-Output 'OK'", 40)
        if (!ps.ok) return ApplyOutcome(OpResult(false, "Windows could not disable '${spec.friendlyName}'.", firstErrorLine(ps.error)), payload)
        val (after, aerr) = state(spec.instanceId)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify device state after disabling it.", aerr), payload)
        return if (isDisabled(after)) {
            ApplyOutcome(OpResult(true, "Device '${spec.friendlyName}' disabled and verified.", "Problem code 22 (disabled). A restart may be needed for some devices to release fully."), payload, "Disabled")
        } else ApplyOutcome(OpResult(false, "The device is still enabled after the disable request.", "Status: ${after.first}, problem ${after.second ?: "none"}."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as DeviceSpec
        val ps = runPs("Enable-PnpDevice -InstanceId ${q(spec.instanceId)} -Confirm:\$false -ErrorAction Stop | Out-Null; Write-Output 'OK'", 40)
        if (!ps.ok) return OpResult(false, "Windows could not re-enable '${spec.friendlyName}'.", firstErrorLine(ps.error))
        val (after, err) = state(spec.instanceId)
        if (after == null) return OpResult(false, "Could not verify device state after re-enabling it.", err)
        return if (!isDisabled(after)) OpResult(true, "Device '${spec.friendlyName}' re-enabled and verified.", "Status: ${after.first}. Some devices need a restart to work fully.")
        else OpResult(false, "The device is still disabled after the enable request.", "Problem code ${after.second ?: "none"}.")
    }
}

/** MSPower_DeviceEnable "Allow the computer to turn off this device to save power". */
object DevicePowerHandler : SpecHandler {
    private fun query(instanceName: String): Pair<Boolean?, String> {
        val ps = runPs(
            "\$p = Get-CimInstance -Namespace root/wmi -ClassName MSPower_DeviceEnable -ErrorAction Stop | Where-Object { \$_.InstanceName -eq ${q(instanceName)} } | Select-Object -First 1; " +
                "if (-not \$p) { throw 'Device power settings not available for this device' }; Write-Output ([string]\$p.Enable)",
            25,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val line = ps.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
        return when (line.lowercase()) {
            "true" -> true to ""
            "false" -> false to ""
            else -> null to "Unexpected power state '$line'."
        }
    }

    private fun setEnable(instanceName: String, enable: Boolean): PsResult =
        runPs(
            "\$p = Get-CimInstance -Namespace root/wmi -ClassName MSPower_DeviceEnable -ErrorAction Stop | Where-Object { \$_.InstanceName -eq ${q(instanceName)} } | Select-Object -First 1; " +
                "if (-not \$p) { throw 'Device power settings not available for this device' }; " +
                "Set-CimInstance -InputObject \$p -Property @{ Enable = \$${if (enable) "true" else "false"} } -ErrorAction Stop | Out-Null; Write-Output 'OK'",
            30,
        )

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as DevicePowerSpec
        val (enabled, err) = query(spec.instanceName)
        if (enabled == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Windows power management is not exposed for '${spec.deviceLabel}' ($err).", "Unavailable")
        return if (!enabled) RuntimeCheck(TweakStatus.APPLIED, "Windows is not allowed to power down this device to save power.", "Power saving disabled")
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Windows may turn off this device to save power.", "Power saving enabled")
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as DevicePowerSpec
        val (old, err) = query(spec.instanceName)
        if (old == null) return ApplyOutcome(OpResult(false, "Windows power management is not exposed for '${spec.deviceLabel}'.", err, unavailable = true))
        if (old == false) return ApplyOutcome(OpResult(true, "Power saving is already disabled for this device."), BackupPayload("False", note = spec.instanceName), "Power saving disabled")
        val payload = BackupPayload(text = if (old == true) "True" else "False", note = "device power ${spec.instanceName}")
        val res = setEnable(spec.instanceName, false)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Windows did not change the power management flag for '${spec.deviceLabel}'.", firstErrorLine(res.error)), payload)
        val (after, aerr) = query(spec.instanceName)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the power management flag after changing it.", aerr), payload)
        return if (after == false) ApplyOutcome(OpResult(true, "Power saving disabled for '${spec.deviceLabel}' and verified."), payload, "Power saving disabled")
        else ApplyOutcome(OpResult(false, "The device still allows Windows to turn it off to save power."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as DevicePowerSpec
        val restore = backup.text.trim().lowercase() != "false"
        val res = setEnable(spec.instanceName, restore)
        if (!res.ok) return OpResult(false, "Could not restore the power management flag for '${spec.deviceLabel}'.", firstErrorLine(res.error))
        val (after, err) = query(spec.instanceName)
        if (after == null) return OpResult(false, "Could not verify the power management flag after restoring it.", err)
        return if (after == restore) OpResult(true, "Power management flag restored (${if (restore) "power saving allowed" else "power saving disabled"}).")
        else OpResult(false, "The power management flag did not return to its previous state.")
    }
}

/** Boot configuration data via bcdedit. */
object BcdHandler : SpecHandler {
    private fun enumCurrent(): Pair<Map<String, String>?, String> {
        val res = ProcessRunner.run(listOf("bcdedit", "/enum", "{current}"), 25)
        if (res.timedOut) return null to "bcdedit timed out."
        if (res.launchError != null) return null to "Could not start bcdedit: ${res.launchError}"
        if (res.exitCode != 0) return null to firstErrorLine(res.output)
        val map = HashMap<String, String>()
        for (line in res.output.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2) map[parts[0].lowercase()] = parts[1].trim()
        }
        return map to ""
    }

    private fun bcd(args: List<String>): CmdSimple {
        val res = ProcessRunner.run(listOf("bcdedit") + args, 25)
        return when {
            res.timedOut -> CmdSimple(false, "bcdedit timed out.")
            res.launchError != null -> CmdSimple(false, "Could not start bcdedit: ${res.launchError}")
            res.exitCode != 0 -> CmdSimple(false, res.output.ifBlank { "bcdedit exited with code ${res.exitCode}" })
            else -> CmdSimple(true, res.output)
        }
    }

    private data class CmdSimple(val ok: Boolean, val message: String)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as BcdSpec
        if (!admin) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Run Skeptical as administrator to inspect this boot configuration setting.", "Requires administrator")
        val (map, err) = enumCurrent()
        if (map == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "The boot configuration could not be read ($err).", "Unavailable")
        val raw = map[spec.element.lowercase()]
        return when {
            raw == null -> RuntimeCheck(TweakStatus.NOT_APPLIED, "Value is not set (Windows default).", "Not set")
            raw.equals(spec.value, true) -> RuntimeCheck(TweakStatus.APPLIED, "Current value: $raw.", raw)
            else -> RuntimeCheck(TweakStatus.NOT_APPLIED, "Current value: $raw. Target: ${spec.value}.", raw)
        }
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as BcdSpec
        if (!admin) return ApplyOutcome(OpResult(false, "Administrator privileges are required to change boot settings.", needsAdmin = true))
        val (map, err) = enumCurrent()
        if (map == null) return ApplyOutcome(OpResult(false, "The boot configuration could not be read.", err, unavailable = true))
        val payload = BackupPayload(text = map[spec.element.lowercase()].orEmpty(), note = "bcdedit {current} ${spec.element}")
        val res = bcd(listOf("/set", "{current}", spec.element, spec.value))
        if (!res.ok) return ApplyOutcome(OpResult(false, "bcdedit rejected the new boot setting.", firstErrorLine(res.message)), payload)
        val (after, aerr) = enumCurrent()
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the boot setting after applying it.", aerr), payload)
        return if (after[spec.element.lowercase()]?.equals(spec.value, true) == true) {
            ApplyOutcome(OpResult(true, "Boot setting ${spec.element} set to ${spec.value} and verified.", "Takes full effect after the next restart."), payload, spec.value)
        } else ApplyOutcome(OpResult(false, "The boot setting did not change to the requested value.", "Found ${after[spec.element.lowercase()] ?: "not set"}."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as BcdSpec
        if (!admin) return OpResult(false, "Administrator privileges are required to change boot settings.", needsAdmin = true)
        val old = backup.text.trim()
        val res = if (old.isEmpty()) bcd(listOf("/deletevalue", "{current}", spec.element)) else bcd(listOf("/set", "{current}", spec.element, old))
        if (!res.ok) return OpResult(false, "bcdedit could not restore the previous boot setting.", firstErrorLine(res.message))
        val (after, err) = enumCurrent()
        if (after == null) return OpResult(false, "Could not verify the boot setting after restoring it.", err)
        val now = after[spec.element.lowercase()]
        return if ((old.isEmpty() && now == null) || (old.isNotEmpty() && now?.equals(old, true) == true)) {
            OpResult(true, "Boot setting ${spec.element} restored to ${old.ifEmpty { "default (not set)" }}.")
        } else OpResult(false, "The boot setting did not return to its previous value.", "Expected ${old.ifEmpty { "not set" }}, found ${now ?: "not set"}.")
    }
}

/** NTFS behaviours with fsutil. */
object FsutilHandler : SpecHandler {
    private fun query(behavior: String): Pair<String?, String> {
        val res = ProcessRunner.run(listOf("fsutil", "behavior", "query", behavior), 25)
        if (res.timedOut) return null to "fsutil timed out."
        if (res.launchError != null) return null to "Could not start fsutil: ${res.launchError}"
        if (res.exitCode != 0) return null to firstErrorLine(res.output)
        val match = Regex("=\\s*(\\d+)").find(res.output) ?: return null to "Could not parse the fsutil output."
        return match.groupValues[1] to ""
    }

    private fun set(behavior: String, value: String): CmdSimple {
        val res = ProcessRunner.run(listOf("fsutil", "behavior", "set", behavior, value), 25)
        val output = res.output
        return when {
            res.timedOut -> CmdSimple(false, "fsutil timed out.")
            res.launchError != null -> CmdSimple(false, "Could not start fsutil: ${res.launchError}")
            res.exitCode != 0 || output.contains("Error", true) || output.contains("invalid", true) -> CmdSimple(false, output.ifBlank { "fsutil exited with code ${res.exitCode}" })
            else -> CmdSimple(true, output)
        }
    }

    private data class CmdSimple(val ok: Boolean, val message: String)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as FsutilSpec
        val (cur, err) = query(spec.behavior)
        if (cur == null) return RuntimeCheck(TweakStatus.ERROR, "Could not read the NTFS behaviour '${spec.behavior}' ($err).", "Unreadable")
        return if (cur == spec.value) RuntimeCheck(TweakStatus.APPLIED, "Current value: $cur.", cur)
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Current value: $cur. Target: ${spec.value}.", cur)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as FsutilSpec
        val (old, err) = query(spec.behavior)
        if (old == null) return ApplyOutcome(OpResult(false, "Could not read the current NTFS behaviour.", err))
        val payload = BackupPayload(text = old, note = "fsutil behavior ${spec.behavior}")
        val res = set(spec.behavior, spec.value)
        if (!res.ok) return ApplyOutcome(OpResult(false, "fsutil rejected the new value.", firstErrorLine(res.message)), payload)
        val (after, aerr) = query(spec.behavior)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the NTFS behaviour after applying it.", aerr), payload)
        return if (after == spec.value) ApplyOutcome(OpResult(true, "fsutil ${spec.behavior} set to $after and verified."), payload, after)
        else ApplyOutcome(OpResult(false, "The NTFS behaviour did not change to the requested value.", "Requested ${spec.value}, found $after."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as FsutilSpec
        val old = backup.text.trim()
        if (old.isEmpty()) return OpResult(false, "The fsutil backup is empty.")
        val res = set(spec.behavior, old)
        if (!res.ok) return OpResult(false, "fsutil could not restore the previous value.", firstErrorLine(res.message))
        val (after, err) = query(spec.behavior)
        if (after == null) return OpResult(false, "Could not verify the NTFS behaviour after restoring it.", err)
        return if (after == old) OpResult(true, "fsutil ${spec.behavior} restored to $after.")
        else OpResult(false, "The NTFS behaviour did not return to its previous value.", "Expected $old, found $after.")
    }
}
