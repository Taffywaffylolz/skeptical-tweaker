package com.skeptical.services

import com.skeptical.util.AppJson
import com.skeptical.util.AppLogger
import com.skeptical.util.PowerShell
import com.skeptical.util.ProcessRunner
import com.skeptical.util.asArray
import com.skeptical.util.long
import com.skeptical.util.obj
import com.skeptical.util.str
import com.skeptical.winapi.AdminUtils
import java.nio.file.Files
import java.nio.file.Path

/** An entry from the classic Windows "Apps & features" uninstall registry. */
data class InstalledProgram(
    val keyName: String,
    val hive: String,
    val basePath: String,
    val displayName: String,
    val publisher: String,
    val version: String,
    val sizeBytes: Long,
    val installLocation: String,
    val uninstallString: String,
    val quietUninstallString: String,
) {
    val id: String get() = "program:${hive.lowercase()}:${basePath.lowercase()}:${keyName.lowercase()}"
    val registryKey: String get() = "$hive\\$basePath\\$keyName"
    val requiresAdmin: Boolean get() = hive.equals("HKLM", true)

    /** MSI product code (with braces) when Windows Installer handles this entry. */
    val msiProductCode: String?
        get() {
            val text = quietUninstallString.ifBlank { uninstallString }
            if (!text.contains("msiexec", true)) return null
            val m = Regex("\\{[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}}").find(text) ?: return null
            return m.value
        }
}

/** The item a force delete acts on. One target = one item removed. */
sealed interface RemovalTarget {
    val id: String
    val title: String
    val kindLabel: String

    data class Program(val program: InstalledProgram) : RemovalTarget {
        override val id: String get() = program.id
        override val title: String get() = program.displayName
        override val kindLabel: String get() = "program"
    }

    data class AppPackage(val packageName: String, val packageFullName: String) : RemovalTarget {
        override val id: String get() = "appx:${packageName.lowercase()}"
        override val title: String get() = packageName
        override val kindLabel: String get() = "app package"
    }

    data class Feature(val featureName: String) : RemovalTarget {
        override val id: String get() = "feature:${featureName.lowercase()}"
        override val title: String get() = featureName
        override val kindLabel: String get() = "Windows feature"
    }

    data class Capability(val capabilityName: String) : RemovalTarget {
        override val id: String get() = "capability:${capabilityName.lowercase()}"
        override val title: String get() = capabilityName.substringBefore("~~~~")
        override val kindLabel: String get() = "Windows capability"
    }
}

data class RemovalOutcome(
    val ok: Boolean,
    val message: String,
    val detail: String = "",
    val needsAdmin: Boolean = false,
)

/**
 * Force deletion of installed programs, app packages, Windows optional features and capabilities.
 * Every call removes one item only. Items Windows protects stay protected: DISM/AppX errors are
 * reported back instead of being hidden.
 */
object RemovalService {
    private data class PsRes(val ok: Boolean, val output: String, val error: String)

    private fun runPs(body: String, timeoutSeconds: Long = 120): PsRes {
        val script = "\$ErrorActionPreference='Stop'; try { $body } catch { Write-Output ('SKERR:' + \$_.Exception.Message) }"
        val res = PowerShell.run(script, timeoutSeconds)
        val lines = res.output.lines()
        val errLine = lines.lastOrNull { it.trim().startsWith("SKERR:") }
        if (errLine != null) {
            return PsRes(false, lines.filter { !it.trim().startsWith("SKERR:") }.joinToString("\n").trim(), errLine.trim().removePrefix("SKERR:").trim())
        }
        if (res.timedOut) return PsRes(false, res.output, "The operation timed out after ${timeoutSeconds}s.")
        if (res.launchError != null) return PsRes(false, res.output, "Could not start PowerShell: ${res.launchError}")
        if (res.exitCode != 0) return PsRes(false, res.output, res.output.ifBlank { "PowerShell exited with code ${res.exitCode}." })
        return PsRes(true, res.output.trim(), "")
    }

    // ------------------------------------------------------------------ installed programs

    /** Reads the classic uninstall registry (64-bit, 32-bit and per-user). Read-only. */
    fun listInstalledPrograms(): List<InstalledProgram> {
        val roots = listOf(
            Triple("HKLM", "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall", "HKLM:\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall"),
            Triple("HKLM", "SOFTWARE\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall", "HKLM:\\SOFTWARE\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall"),
            Triple("HKCU", "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall", "HKCU:\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall"),
        )
        val script = buildString {
            append("\$apps = New-Object System.Collections.ArrayList\n")
            append("\$roots = @(\n")
            append(roots.joinToString(",\n") { (hive, base, ps) -> "  @{ hive='$hive'; base='$base'; ps='$ps' }" })
            append("\n)\n")
            append("foreach (\$r in \$roots) {\n")
            append("  if (-not (Test-Path -LiteralPath \$r.ps)) { continue }\n")
            append("  foreach (\$k in @(Get-ChildItem -LiteralPath \$r.ps -ErrorAction SilentlyContinue)) {\n")
            append("    \$p = Get-ItemProperty -LiteralPath \$(\$k.PSPath) -ErrorAction SilentlyContinue\n")
            append("    if (\$null -eq \$p) { continue }\n")
            append("    \$name = \"\$(\$p.DisplayName)\".Trim()\n")
            append("    if (-not \$name) { continue }\n")
            append("    if (\"\$(\$p.SystemComponent)\" -eq '1') { continue }\n")
            append("    if (\"\$(\$p.ParentKeyName)\") { continue }\n")
            append("    if (\"\$(\$p.ReleaseType)\" -match 'Update|Hotfix|Security Update|ServicePack') { continue }\n")
            append("    \$un = \"\$(\$p.UninstallString)\".Trim(); \$qun = \"\$(\$p.QuietUninstallString)\".Trim()\n")
            append("    if (-not \$un -and -not \$qun) { continue }\n")
            append("    \$size = 0\n")
            append("    try { if (\$null -ne \$p.EstimatedSize) { \$size = [int64]\$p.EstimatedSize * 1024 } } catch { }\n")
            append("    \$null = \$apps.Add([pscustomobject]@{ keyName=\"\$(\$k.PSChildName)\"; hive=\$r.hive; basePath=\$r.base; displayName=\$name; publisher=\"\$(\$p.Publisher)\".Trim(); version=\"\$(\$p.DisplayVersion)\".Trim(); sizeBytes=\$size; installLocation=\"\$(\$p.InstallLocation)\".Trim(); uninstallString=\$un; quietUninstallString=\$qun })\n")
            append("  }\n")
            append("}\n")
            append("\$apps | Sort-Object displayName | ConvertTo-Json -Depth 3 -Compress\n")
        }
        val res = PowerShell.run(script, 90)
        if (res.timedOut || res.launchError != null || res.output.isBlank()) {
            AppLogger.warn("Installed program scan failed: ${res.launchError ?: if (res.timedOut) "timeout" else "empty output"}")
            return emptyList()
        }
        val start = res.output.indexOfFirst { it == '[' || it == '{' }
        if (start < 0) return emptyList()
        val end = res.output.lastIndexOf(']').let { if (it > start) it else res.output.lastIndexOf('}') }
        if (end <= start) return emptyList()
        return try {
            AppJson.parseToJsonElement(res.output.substring(start, end + 1)).asArray().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                val name = o.str("displayName").trim()
                val key = o.str("keyName").trim()
                val hive = o.str("hive").trim()
                val base = o.str("basePath").trim()
                if (name.isBlank() || key.isBlank() || hive.isBlank() || base.isBlank()) return@mapNotNull null
                InstalledProgram(
                    keyName = key, hive = hive, basePath = base, displayName = name,
                    publisher = o.str("publisher").trim(), version = o.str("version").trim(),
                    sizeBytes = o.long("sizeBytes"), installLocation = o.str("installLocation").trim(),
                    uninstallString = o.str("uninstallString").trim(), quietUninstallString = o.str("quietUninstallString").trim(),
                )
            }.distinctBy { it.id }.sortedBy { it.displayName.lowercase() }
        } catch (t: Throwable) {
            AppLogger.warn("Could not parse installed program list: ${t.message}")
            emptyList()
        }
    }

    /**
     * True when the folder is specific enough to delete: not a drive root, not a system or shared
     * folder (Windows, Program Files, ProgramData, user profile, AppData roots).
     */
    internal fun isSafeInstallDir(raw: String): Boolean {
        val trimmed = raw.trim().trim('"')
        if (trimmed.isBlank()) return false
        val path = try { Path.of(trimmed).toAbsolutePath().normalize() } catch (_: Throwable) { return false }
        if (!Files.exists(path)) return false
        if (path.nameCount < 2) return false
        val lower = path.toString().lowercase().trimEnd('\\')
        val win = (System.getenv("SystemRoot") ?: "C:\\Windows").lowercase().trimEnd('\\')
        val pf = (System.getenv("ProgramFiles") ?: "C:\\Program Files").lowercase().trimEnd('\\')
        val pf86 = (System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)").lowercase().trimEnd('\\')
        val pd = (System.getenv("ProgramData") ?: "C:\\ProgramData").lowercase().trimEnd('\\')
        val local = System.getenv("LOCALAPPDATA")?.lowercase()?.trimEnd('\\').orEmpty()
        val roaming = System.getenv("APPDATA")?.lowercase()?.trimEnd('\\').orEmpty()
        val profile = System.getenv("USERPROFILE")?.lowercase()?.trimEnd('\\').orEmpty()
        val banned = buildSet {
            addAll(listOf(win, pf, pf86, pd, "c:\\users"))
            if (local.isNotEmpty()) addAll(listOf(local, "$local\\programs", "$local\\temp", "$local\\microsoft"))
            if (roaming.isNotEmpty()) addAll(listOf(roaming, "$roaming\\microsoft"))
            if (profile.isNotEmpty()) add(profile)
        }
        if (lower in banned) return false
        if (win.isNotEmpty() && lower.startsWith("$win\\")) return false
        if (profile.isNotEmpty() && lower == profile) return false
        return true
    }

    private fun forceDeleteProgram(p: InstalledProgram): RemovalOutcome {
        if (p.requiresAdmin && !AdminUtils.isAdmin()) {
            return RemovalOutcome(false, "Administrator privileges are required to force delete a machine-wide program.", "Restart Skeptical as administrator and try again.", needsAdmin = true)
        }
        val notes = ArrayList<String>()
        val msi = p.msiProductCode
        if (msi != null) {
            val r = ProcessRunner.run(listOf("msiexec.exe", "/x", msi, "/qn", "/norestart"), 600)
            if (r.timedOut) notes.add("Windows Installer timed out and was stopped.")
            else if (r.ok || r.exitCode == 3010 || r.exitCode == 1641 || r.exitCode == 1605) notes.add("Windows Installer uninstall finished (code ${r.exitCode}).")
            else notes.add("Windows Installer returned code ${r.exitCode}; continuing with force cleanup.")
        } else {
            val cmd = p.quietUninstallString.ifBlank { p.uninstallString }
            if (cmd.isNotBlank()) {
                val r = runPs(
                    "\$u = Start-Process -FilePath 'cmd.exe' -ArgumentList @('/c', ${PowerShell.quote(cmd)}) -WindowStyle Hidden -PassThru\n" +
                        "if (-not \$u.WaitForExit(120000)) { try { & taskkill.exe /PID \$u.Id /T /F | Out-Null } catch { }; Write-Output 'RESULT:TIMEOUT' } else { Write-Output ('RESULT:' + \$u.ExitCode) }",
                    180,
                )
                if (r.ok) {
                    val line = r.output.lines().lastOrNull { it.trim().startsWith("RESULT:") }?.trim()?.removePrefix("RESULT:").orEmpty()
                    notes.add(if (line == "TIMEOUT") "The uninstaller did not finish in 120 seconds and was closed." else "Uninstaller exit code: ${line.ifBlank { "unknown" }}.")
                } else {
                    notes.add("The uninstaller could not run: ${r.error}")
                }
            }
        }

        // Stop processes running from the install folder, then remove the uninstall entry.
        val regPath = "Registry::" + when (p.hive.uppercase()) {
            "HKLM" -> "HKEY_LOCAL_MACHINE\\"
            "HKCU" -> "HKEY_CURRENT_USER\\"
            else -> "HKEY_LOCAL_MACHINE\\"
        } + p.basePath + "\\" + p.keyName
        val loc = p.installLocation.trim().trim('"')
        val clean = runPs(
            "\$loc = ${PowerShell.quote(loc)}\n" +
                "if (\$loc -and (Test-Path -LiteralPath \$loc)) {\n" +
                "  Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object { \$_.ExecutablePath -and \$_.ExecutablePath.StartsWith(\$loc, [System.StringComparison]::OrdinalIgnoreCase) } | ForEach-Object { try { Stop-Process -Id \$_.ProcessId -Force -ErrorAction SilentlyContinue } catch { } }\n" +
                "  Start-Sleep -Milliseconds 700\n" +
                "}\n" +
                "\$key = ${PowerShell.quote(regPath)}\n" +
                "if (Test-Path -LiteralPath \$key) { Remove-Item -LiteralPath \$key -Recurse -Force -ErrorAction Stop }\n" +
                "if (Test-Path -LiteralPath \$key) { Write-Output 'KEY:STILL' } else { Write-Output 'KEY:GONE' }",
            90,
        )
        val keyGone = clean.ok && clean.output.lines().any { it.trim() == "KEY:GONE" }
        val keyNote = when {
            keyGone -> "Uninstall entry removed."
            !clean.ok -> "Could not remove the uninstall entry: ${clean.error}"
            else -> "The uninstall entry is still present; Windows or the program may protect it."
        }

        var folderNote = ""
        val safeDir = isSafeInstallDir(loc)
        if (safeDir) {
            val del = runPs(
                "Remove-Item -LiteralPath ${PowerShell.quote(loc)} -Recurse -Force -ErrorAction SilentlyContinue\n" +
                    "if (Test-Path -LiteralPath ${PowerShell.quote(loc)}) { Write-Output 'DIR:STILL' } else { Write-Output 'DIR:GONE' }",
                240,
            )
            val dirGone = del.ok && del.output.lines().any { it.trim() == "DIR:GONE" }
            folderNote = if (dirGone) "Install folder deleted." else "Some files in $loc are in use or protected and were left behind."
        } else if (loc.isNotBlank() && runCatching { Files.exists(Path.of(loc)) }.getOrDefault(false)) {
            folderNote = "The install folder was not deleted automatically because its path is shared or unsafe: $loc"
        }

        val detail = (notes + keyNote + listOfNotNull(folderNote.takeIf { it.isNotBlank() })).joinToString(" ")
        return if (keyGone) RemovalOutcome(true, "Removed '${p.displayName}' and verified.", detail)
        else RemovalOutcome(false, "Could not remove '${p.displayName}'.", detail)
    }

    // ------------------------------------------------------------------ Windows features

    private fun forceDeleteFeature(name: String): RemovalOutcome {
        if (!AdminUtils.isAdmin()) {
            return RemovalOutcome(false, "Administrator privileges are required to force delete a Windows feature.", "Restart Skeptical as administrator and try again.", needsAdmin = true)
        }
        val qn = PowerShell.quote(name)
        val r = runPs(
            "Disable-WindowsOptionalFeature -Online -FeatureName $qn -Remove -NoRestart -ErrorAction Stop | Out-Null\n" +
                "\$f = Get-WindowsOptionalFeature -Online -FeatureName $qn -ErrorAction SilentlyContinue\n" +
                "if (\$null -eq \$f) { Write-Output 'STATE:GONE' } else { Write-Output ('STATE:' + ([string]\$f.State).Split('.')[-1]) }",
            600,
        )
        if (!r.ok) return RemovalOutcome(false, "Windows could not remove the feature '$name'.", r.error)
        val state = r.output.lines().lastOrNull { it.trim().startsWith("STATE:") }?.trim()?.removePrefix("STATE:").orEmpty()
        val done = state == "GONE" || state.startsWith("Disabled", true) || state.equals("DisablePending", true)
        return if (done) {
            RemovalOutcome(true, "Feature '$name' removed and verified.", "State: $state${if (state.contains("Pending", true)) ". Restart Windows to finish." else ""}")
        } else {
            RemovalOutcome(false, "The feature '$name' is still enabled after the request.", "State: ${state.ifBlank { "unknown" }}. Windows may need a restart, or the feature is required by the system.")
        }
    }

    // ------------------------------------------------------------------ Windows capabilities

    private fun forceDeleteCapability(name: String): RemovalOutcome {
        if (!AdminUtils.isAdmin()) {
            return RemovalOutcome(false, "Administrator privileges are required to force delete a Windows capability.", "Restart Skeptical as administrator and try again.", needsAdmin = true)
        }
        val qn = PowerShell.quote(name)
        val r = runPs(
            "Remove-WindowsCapability -Online -Name $qn -ErrorAction Stop | Out-Null\n" +
                "\$c = Get-WindowsCapability -Online -Name $qn -ErrorAction SilentlyContinue\n" +
                "if (\$null -eq \$c) { Write-Output 'STATE:GONE' } else { Write-Output ('STATE:' + ([string]\$c.State).Split('.')[-1]) }",
            600,
        )
        if (!r.ok) return RemovalOutcome(false, "Windows could not remove the capability '${name.substringBefore("~~~~")}'.", r.error)
        val state = r.output.lines().lastOrNull { it.trim().startsWith("STATE:") }?.trim()?.removePrefix("STATE:").orEmpty()
        val done = state == "GONE" || state.contains("NotPresent", true) || state.contains("UninstallPending", true) || state.contains("Removed", true)
        return if (done) {
            RemovalOutcome(true, "Capability '${name.substringBefore("~~~~")}' removed and verified.", "State: $state${if (state.contains("Pending", true)) ". Restart Windows to finish." else ""}")
        } else {
            RemovalOutcome(false, "The capability '${name.substringBefore("~~~~")}' is still installed after the request.", "State: ${state.ifBlank { "unknown" }}. Windows may need a restart.")
        }
    }

    // ------------------------------------------------------------------ app packages

    private fun forceDeleteAppx(name: String): RemovalOutcome {
        val admin = AdminUtils.isAdmin()
        val qn = PowerShell.quote(name)
        val body = buildString {
            append("\$name = $qn\n")
            append("\$done = @()\n\$problems = @()\n")
            append("try { foreach (\$p in @(Get-AppxPackage -Name \$name -ErrorAction SilentlyContinue)) { Remove-AppxPackage -Package \$p.PackageFullName -ErrorAction Stop; \$done += 'current user' } } catch { \$problems += \$_.Exception.Message }\n")
            if (admin) {
                append("try { foreach (\$p in @(Get-AppxPackage -AllUsers -Name \$name -ErrorAction SilentlyContinue)) { Remove-AppxPackage -Package \$p.PackageFullName -AllUsers -ErrorAction Stop } } catch { \$problems += \$_.Exception.Message }\n")
                append("try { foreach (\$d in @(Get-AppxProvisionedPackage -Online -ErrorAction SilentlyContinue | Where-Object { \$_.DisplayName -eq \$name })) { Remove-AppxProvisionedPackage -Online -PackageName \$d.PackageName -ErrorAction Stop | Out-Null } } catch { \$problems += \$_.Exception.Message }\n")
            }
            append("Start-Sleep -Milliseconds 600\n")
            append("Write-Output ('REMAIN:' + @(Get-AppxPackage -Name \$name -ErrorAction SilentlyContinue).Count)\n")
            if (admin) append("Write-Output ('REMAIN_ALL:' + @(Get-AppxPackage -AllUsers -Name \$name -ErrorAction SilentlyContinue).Count)\n")
            append("Write-Output ('DONE:' + (\$done -join ', '))\n")
            append("Write-Output ('PROBLEM:' + (\$problems -join ' | '))\n")
        }
        val r = runPs(body, 240)
        if (!r.ok) return RemovalOutcome(false, "Windows could not remove the app package '$name'.", r.error)
        fun valOf(prefix: String): String = r.output.lines().lastOrNull { it.trim().startsWith(prefix) }?.trim()?.removePrefix(prefix).orEmpty()
        val remain = valOf("REMAIN:").toIntOrNull() ?: -1
        val remainAll = if (admin) (valOf("REMAIN_ALL:").toIntOrNull() ?: -1) else 0
        val done = valOf("DONE:")
        val problem = valOf("PROBLEM:")
        val gone = remain == 0 && (remainAll == 0 || remainAll == -1)
        val detail = buildString {
            if (done.isNotBlank()) append("Removed for the $done. ")
            if (admin) append("All-users and provisioned copies were cleaned up where present. ")
            else append("Run as administrator to remove it for all users and from the Windows image. ")
            if (remain > 0) append("The package is still registered for the current user. ")
            if (remainAll > 0) append("$remainAll registration(s) remain for other users. ")
            if (problem.isNotBlank()) append(problem)
        }.trim()
        return if (gone) RemovalOutcome(true, "App package '$name' removed and verified.", detail)
        else RemovalOutcome(false, "The app package '$name' could not be fully removed.", detail.ifBlank { "The package is still installed." })
    }

    // ------------------------------------------------------------------ entry point

    /** Force deletes exactly one target. */
    fun forceDelete(target: RemovalTarget): RemovalOutcome = try {
        when (target) {
            is RemovalTarget.Program -> forceDeleteProgram(target.program)
            is RemovalTarget.AppPackage -> forceDeleteAppx(target.packageName)
            is RemovalTarget.Feature -> forceDeleteFeature(target.featureName)
            is RemovalTarget.Capability -> forceDeleteCapability(target.capabilityName)
        }
    } catch (t: Throwable) {
        AppLogger.warn("Force delete failed: ${t.message}")
        RemovalOutcome(false, "Force delete failed unexpectedly.", t.message ?: t.javaClass.simpleName)
    }
}
