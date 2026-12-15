package com.skeptical.engine

import com.skeptical.util.AppJson
import com.skeptical.util.PowerShell

internal data class PsResult(val ok: Boolean, val output: String, val error: String = "")

/**
 * Runs a PowerShell fragment with terminating errors and a clear error marker. User data is
 * always passed through PowerShell.quote by callers; nothing is interpolated unquoted.
 */
internal fun runPs(body: String, timeoutSeconds: Long = 90): PsResult {
    val script = "\$ErrorActionPreference='Stop'; try { $body } catch { Write-Output ('SKERR:' + \$_.Exception.Message) }"
    val res = PowerShell.run(script, timeoutSeconds)
    val lines = res.output.lines()
    val errLine = lines.lastOrNull { it.trim().startsWith("SKERR:") }
    if (errLine != null) {
        return PsResult(false, lines.filter { !it.trim().startsWith("SKERR:") }.joinToString("\n").trim(), errLine.trim().removePrefix("SKERR:").trim())
    }
    if (res.timedOut) return PsResult(false, res.output, "The operation timed out after ${timeoutSeconds}s.")
    if (res.launchError != null) return PsResult(false, res.output, "Could not start PowerShell: ${res.launchError}")
    if (res.exitCode != 0) {
        return PsResult(false, res.output, res.output.ifBlank { "PowerShell exited with code ${res.exitCode}." })
    }
    return PsResult(true, res.output.trim())
}

internal fun encodePayload(payload: BackupPayload): String = AppJson.encodeToString(BackupPayload.serializer(), payload)

internal fun decodePayload(text: String?): BackupPayload? {
    if (text.isNullOrBlank()) return null
    return try {
        AppJson.decodeFromString(BackupPayload.serializer(), text)
    } catch (_: Throwable) {
        null
    }
}

internal fun q(value: String): String = PowerShell.quote(value)

internal fun firstErrorLine(text: String): String =
    text.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: "Unknown error"
