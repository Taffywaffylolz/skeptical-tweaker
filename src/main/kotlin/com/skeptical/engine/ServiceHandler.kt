package com.skeptical.engine

import com.skeptical.models.RegData
import com.skeptical.models.ServiceSpec
import com.skeptical.models.ServiceStartMode
import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import com.skeptical.util.ProcessRunner
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry

/** Changes Windows service startup types with sc.exe and verifies the result in the registry. */
object ServiceHandler : SpecHandler {
    private fun key(name: String) = "SYSTEM\\CurrentControlSet\\Services\\$name"

    private fun readStart(name: String): Int? {
        return when (val r = WinRegistry.read("HKLM", key(name), "Start")) {
            is RegRead.Present -> (r.data as? RegData.Dword)?.value?.toInt()
            else -> null
        }
    }

    private fun readDelayed(name: String): Boolean {
        val r = WinRegistry.read("HKLM", key(name), "DelayedAutostart")
        return r is RegRead.Present && (r.data as? RegData.Dword)?.value == 1L
    }

    private fun label(start: Int, delayed: Boolean): String = when (start) {
        0 -> "Boot"
        1 -> "System"
        2 -> if (delayed) "Automatic (Delayed Start)" else "Automatic"
        3 -> "Manual"
        4 -> "Disabled"
        else -> "Unknown ($start)"
    }

    private fun matches(spec: ServiceSpec, start: Int, delayed: Boolean): Boolean {
        if (start != spec.targetMode.win32Value) return false
        return if (spec.targetMode == ServiceStartMode.AUTO) delayed == spec.delayedAuto else true
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as ServiceSpec
        val start = readStart(spec.serviceName)
            ?: return RuntimeCheck(TweakStatus.UNAVAILABLE, "Service '${spec.serviceName}' is not installed on this PC.", "Not installed")
        val delayed = readDelayed(spec.serviceName)
        val current = label(start, delayed)
        return if (matches(spec, start, delayed)) {
            RuntimeCheck(TweakStatus.APPLIED, "Service startup type is $current.", current)
        } else {
            RuntimeCheck(TweakStatus.NOT_APPLIED, "Current startup type: $current.", current)
        }
    }

    private fun scConfig(name: String, value: String): CmdOutcomeSimple {
        val res = ProcessRunner.run(listOf("sc.exe", "config", name, "start=", value), 30)
        if (res.timedOut) return CmdOutcomeSimple(false, "sc.exe timed out.")
        if (res.launchError != null) return CmdOutcomeSimple(false, "Could not start sc.exe: ${res.launchError}")
        if (res.exitCode != 0) return CmdOutcomeSimple(false, res.output.ifBlank { "sc.exe exited with code ${res.exitCode}" })
        return CmdOutcomeSimple(true, res.output)
    }

    private data class CmdOutcomeSimple(val ok: Boolean, val message: String)

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as ServiceSpec
        val start = readStart(spec.serviceName)
            ?: return ApplyOutcome(OpResult(false, "Service '${spec.serviceName}' is not installed on this PC.", unavailable = true))
        val delayed = readDelayed(spec.serviceName)
        val payload = BackupPayload(text = "$start:${if (delayed) 1 else 0}", note = "service ${spec.serviceName}")
        val value = when {
            spec.targetMode == ServiceStartMode.DISABLED -> "disabled"
            spec.targetMode == ServiceStartMode.MANUAL -> "manual"
            spec.targetMode == ServiceStartMode.AUTO && spec.delayedAuto -> "delayed-auto"
            spec.targetMode == ServiceStartMode.AUTO -> "auto"
            else -> return ApplyOutcome(OpResult(false, "Startup type ${spec.targetMode.label} is not supported for services by this tool."), payload)
        }
        val res = scConfig(spec.serviceName, value)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Could not change the startup type of ${spec.serviceName}.", firstErrorLine(res.message)), payload)
        val newStart = readStart(spec.serviceName)
        val newDelayed = readDelayed(spec.serviceName)
        if (newStart == null || !matches(spec, newStart, newDelayed)) {
            val found = if (newStart == null) "unknown" else label(newStart, newDelayed)
            return ApplyOutcome(OpResult(false, "Windows did not keep the requested startup type for ${spec.serviceName}.", "Requested ${spec.targetMode.label}${if (spec.delayedAuto) " (Delayed Start)" else ""}, found $found."), payload)
        }
        var detail = "Startup type is now ${label(newStart, newDelayed)}."
        if (spec.targetMode == ServiceStartMode.DISABLED) {
            val stop = ProcessRunner.run(listOf("sc.exe", "stop", spec.serviceName), 25)
            if (stop.ok) detail += " The running service was stopped."
            else detail += " The service was not running or could not be stopped now; the Disabled setting takes effect at the next restart."
        }
        return ApplyOutcome(OpResult(true, "Service ${spec.serviceName} set to ${label(newStart, newDelayed)} and verified.", detail), payload, label(newStart, newDelayed))
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as ServiceSpec
        val parts = backup.text.split(':')
        val start = parts.getOrNull(0)?.toIntOrNull()
            ?: return OpResult(false, "The service backup is invalid; the startup type cannot be restored automatically.")
        val delayed = parts.getOrNull(1) == "1"
        if (readStart(spec.serviceName) == null) {
            return OpResult(false, "Service '${spec.serviceName}' no longer exists on this PC.", unavailable = true)
        }
        val value = when (start) {
            2 -> if (delayed) "delayed-auto" else "auto"
            3 -> "manual"
            4 -> "disabled"
            else -> return OpResult(false, "The original startup type (${label(start, delayed)}) cannot be restored with sc.exe.")
        }
        val res = scConfig(spec.serviceName, value)
        if (!res.ok) return OpResult(false, "Could not restore the startup type of ${spec.serviceName}.", firstErrorLine(res.message))
        val nowStart = readStart(spec.serviceName)
        val nowDelayed = readDelayed(spec.serviceName)
        return if (nowStart == start && (start != 2 || nowDelayed == delayed)) {
            OpResult(true, "Service startup type restored to ${label(start, nowDelayed)}.")
        } else {
            OpResult(false, "Windows did not keep the restored startup type.", "Expected ${label(start, delayed)}, found ${if (nowStart == null) "unknown" else label(nowStart, nowDelayed)}.")
        }
    }
}
