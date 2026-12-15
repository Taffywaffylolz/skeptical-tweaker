package com.skeptical.engine

import com.skeptical.models.EventLogSpec
import com.skeptical.models.LogAction
import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import com.skeptical.util.Format
import com.skeptical.util.ProcessRunner

/** Enables/disables event log channels and changes their maximum size with wevtutil. */
object LogHandler : SpecHandler {
    private data class LogState(val enabled: Boolean, val maxBytes: Long)

    private fun query(channel: String): Pair<LogState?, String> {
        val sb = StringBuilder()
        val ps = runPs(
            "\$l = Get-WinEvent -ListLog ${q(channel)} -ErrorAction Stop; " +
                "Write-Output ((\$l.IsEnabled.ToString()) + '|' + [string][int64]\$l.MaximumSizeInBytes)",
            30,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val line = ps.output.lines().lastOrNull { it.contains('|') }?.trim() ?: return null to "Empty log query output."
        val parts = line.split('|')
        val enabled = parts.getOrNull(0)?.trim().equals("true", true)
        val max = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: 0L
        return LogState(enabled, max) to ""
    }

    private fun wevtutilSet(channel: String, enabled: Boolean?, maxBytes: Long?): CmdSimple {
        val args = ArrayList<String>()
        args += "wevtutil"; args += "sl"; args += channel
        if (enabled != null) args += "/e:${if (enabled) "true" else "false"}"
        if (maxBytes != null) args += "/ms:$maxBytes"
        val res = ProcessRunner.run(args, 30)
        return when {
            res.timedOut -> CmdSimple(false, "wevtutil timed out.")
            res.launchError != null -> CmdSimple(false, "Could not start wevtutil: ${res.launchError}")
            res.exitCode != 0 -> CmdSimple(false, res.output.ifBlank { "wevtutil exited with code ${res.exitCode}" })
            else -> CmdSimple(true, res.output)
        }
    }

    private data class CmdSimple(val ok: Boolean, val message: String)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as EventLogSpec
        val (state, error) = query(spec.channel)
        if (state == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Event log channel '${spec.channel}' is not available on this PC ($error).", "Unavailable")
        val current = "${if (state.enabled) "Enabled" else "Disabled"}, max ${Format.bytes(state.maxBytes)}"
        return when (spec.action) {
            LogAction.DISABLE -> if (!state.enabled) {
                RuntimeCheck(TweakStatus.APPLIED, "Channel is disabled.", current)
            } else RuntimeCheck(TweakStatus.NOT_APPLIED, "Channel is enabled.", current)
            LogAction.SET_MAX_SIZE -> if (state.maxBytes == spec.targetMaxBytes) {
                RuntimeCheck(TweakStatus.APPLIED, "Maximum size is ${Format.bytes(state.maxBytes)}.", current)
            } else RuntimeCheck(TweakStatus.NOT_APPLIED, "Maximum size is ${Format.bytes(state.maxBytes)}.", current)
        }
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as EventLogSpec
        val (state, error) = query(spec.channel)
        if (state == null) return ApplyOutcome(OpResult(false, "Event log channel '${spec.channel}' is not available on this PC.", error, unavailable = true))
        val payload = BackupPayload(text = "${if (state.enabled) 1 else 0}:${state.maxBytes}", note = "event log ${spec.channel}")
        return when (spec.action) {
            LogAction.DISABLE -> {
                if (!state.enabled) return ApplyOutcome(OpResult(true, "Channel is already disabled.", ""), payload, "Disabled")
                val res = wevtutilSet(spec.channel, enabled = false, maxBytes = null)
                if (!res.ok) return ApplyOutcome(OpResult(false, "Could not disable the event log channel.", firstErrorLine(res.message)), payload)
                val (after, qerr) = query(spec.channel)
                if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the event log channel after disabling it.", qerr), payload)
                if (after.enabled) return ApplyOutcome(OpResult(false, "The event log channel is still enabled after the change."), payload)
                ApplyOutcome(OpResult(true, "Event log channel disabled and verified."), payload, "Disabled, max ${Format.bytes(after.maxBytes)}")
            }
            LogAction.SET_MAX_SIZE -> {
                val res = wevtutilSet(spec.channel, enabled = null, maxBytes = spec.targetMaxBytes)
                if (!res.ok) return ApplyOutcome(OpResult(false, "Could not change the event log maximum size.", firstErrorLine(res.message)), payload)
                val (after, qerr) = query(spec.channel)
                if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the event log channel after resizing it.", qerr), payload)
                if (after.maxBytes != spec.targetMaxBytes) {
                    return ApplyOutcome(OpResult(false, "The event log maximum size did not change to the requested value.", "Requested ${Format.bytes(spec.targetMaxBytes)}, found ${Format.bytes(after.maxBytes)}."), payload)
                }
                ApplyOutcome(OpResult(true, "Event log maximum size set to ${Format.bytes(after.maxBytes)} and verified."), payload, "Disabled=${!after.enabled}, max ${Format.bytes(after.maxBytes)}")
            }
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as EventLogSpec
        val parts = backup.text.split(':')
        val enabled = parts.getOrNull(0) == "1"
        val max = parts.getOrNull(1)?.toLongOrNull() ?: return OpResult(false, "The event log backup is invalid.")
        val res = wevtutilSet(spec.channel, enabled = enabled, maxBytes = if (max > 0) max else null)
        if (!res.ok) return OpResult(false, "Could not restore the event log configuration.", firstErrorLine(res.message))
        val (after, qerr) = query(spec.channel)
        if (after == null) return OpResult(false, "Could not verify the event log channel after restoring it.", qerr)
        return if (after.enabled == enabled && (max <= 0 || after.maxBytes == max)) {
            OpResult(true, "Event log restored: ${if (after.enabled) "Enabled" else "Disabled"}, max ${Format.bytes(after.maxBytes)}.")
        } else {
            OpResult(false, "The event log configuration did not return to its previous state.", "Expected enabled=$enabled, max=${Format.bytes(max)}, found enabled=${after.enabled}, max=${Format.bytes(after.maxBytes)}.")
        }
    }
}
