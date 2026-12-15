package com.skeptical.engine

import com.skeptical.models.PowerSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import com.skeptical.util.ProcessRunner
import com.skeptical.winapi.PowerCfg

/** Reads and changes the active power plan through powercfg. Backup stores AC and DC indices. */
object PowerHandler : SpecHandler {
    private fun unhide(spec: PowerSpec) {
        // Hidden power settings are exposed by Windows when the attribute is cleared. Failure is
        // harmless for settings that are already visible or unsupported.
        ProcessRunner.run(listOf("powercfg", "-attributes", spec.subgroupGuid, spec.settingGuid, "-ATTRIB_HIDE"), 20)
    }

    private fun setValue(spec: PowerSpec, ac: Long?, dc: Long?): CmdOut {
        if (ac != null) {
            val r = ProcessRunner.run(listOf("powercfg", "/setacvalueindex", "SCHEME_CURRENT", spec.subgroupGuid, spec.settingGuid, ac.toString()), 25)
            if (!r.ok) return CmdOut(false, "powercfg /setacvalueindex failed: ${firstErrorLine(r.output)}")
        }
        if (dc != null) {
            val r = ProcessRunner.run(listOf("powercfg", "/setdcvalueindex", "SCHEME_CURRENT", spec.subgroupGuid, spec.settingGuid, dc.toString()), 25)
            if (!r.ok) return CmdOut(false, "powercfg /setdcvalueindex failed: ${firstErrorLine(r.output)}")
        }
        val act = ProcessRunner.run(listOf("powercfg", "/setactive", "SCHEME_CURRENT"), 25)
        if (!act.ok) return CmdOut(false, "powercfg /setactive failed: ${firstErrorLine(act.output)}")
        return CmdOut(true, "OK")
    }

    private data class CmdOut(val ok: Boolean, val message: String)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as PowerSpec
        val res = PowerCfg.query(spec.subgroupGuid, spec.settingGuid)
        val values = res.values
        if (!res.ok || values == null) {
            return RuntimeCheck(
                TweakStatus.UNAVAILABLE,
                "Power setting '${spec.settingName}' is not available in the active power plan on this PC (hidden, unsupported by the hardware, or absent).",
                "Not available",
            )
        }
        val current = "AC=${values.ac}, DC=${values.dc}"
        val acOk = spec.acValue == null || values.ac == spec.acValue
        val dcOk = spec.dcValue == null || values.dc == spec.dcValue
        return if (acOk && dcOk) {
            RuntimeCheck(TweakStatus.APPLIED, "Active power plan matches the target value (${spec.valueLabel}).", current)
        } else {
            RuntimeCheck(TweakStatus.NOT_APPLIED, "Current power plan value: $current. Target: ${spec.valueLabel}.", current)
        }
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as PowerSpec
        val res = PowerCfg.query(spec.subgroupGuid, spec.settingGuid)
        val values = res.values
        if (!res.ok || values == null) {
            return ApplyOutcome(OpResult(false, "This power setting is not available in the active power plan on this PC.", "Unavailable", unavailable = true))
        }
        val payload = BackupPayload(text = "${values.ac}:${values.dc}", note = "power setting ${spec.settingGuid}")
        unhide(spec)
        val set = setValue(spec, spec.acValue, spec.dcValue)
        if (!set.ok) return ApplyOutcome(OpResult(false, "Could not change the power setting.", set.message), payload)
        val check = PowerCfg.query(spec.subgroupGuid, spec.settingGuid)
        val now = check.values
        val ok = check.ok && now != null &&
            (spec.acValue == null || now.ac == spec.acValue) &&
            (spec.dcValue == null || now.dc == spec.dcValue)
        return if (ok) {
            ApplyOutcome(OpResult(true, "Power setting '${spec.settingName}' set to ${spec.valueLabel} and verified.", "AC=${now!!.ac}, DC=${now.dc}"), payload, "AC=${now.ac}, DC=${now.dc}")
        } else {
            ApplyOutcome(OpResult(false, "Windows did not keep the requested power setting.", "Expected ${spec.valueLabel}, found ${now?.let { "AC=${it.ac}, DC=${it.dc}" } ?: "unreadable"}."), payload)
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as PowerSpec
        val parts = backup.text.split(':')
        val ac = parts.getOrNull(0)?.toLongOrNull()
        val dc = parts.getOrNull(1)?.toLongOrNull()
        if (ac == null || dc == null) return OpResult(false, "The power setting backup is invalid.")
        if (PowerCfg.query(spec.subgroupGuid, spec.settingGuid).values == null) {
            return OpResult(false, "The power setting is not available in the active power plan.", unavailable = true)
        }
        unhide(spec)
        val set = setValue(spec, ac, dc)
        if (!set.ok) return OpResult(false, "Could not restore the power setting.", set.message)
        val now = PowerCfg.query(spec.subgroupGuid, spec.settingGuid).values
        return if (now != null && now.ac == ac && now.dc == dc) {
            OpResult(true, "Power setting restored (AC=$ac, DC=$dc).")
        } else {
            OpResult(false, "The power setting did not return to its previous values.", "Expected AC=$ac, DC=$dc; found ${now?.let { "AC=${it.ac}, DC=${it.dc}" } ?: "unreadable"}.")
        }
    }
}
