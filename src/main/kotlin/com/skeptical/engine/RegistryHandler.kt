package com.skeptical.engine

import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.RegistrySpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakRules
import com.skeptical.models.TweakStatus
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry

/**
 * Reads and writes registry values through Advapi32. Backups capture the exact value type and
 * data, or the absence of the value, so a revert restores the prior state even when Windows
 * never had an explicit value for the setting.
 */
object RegistryHandler : SpecHandler {
    private fun regTypeOf(code: Int, fallback: RegType): RegType =
        RegType.entries.firstOrNull { it.code == code } ?: fallback

    private fun encodeRead(r: RegRead, fallbackType: RegType): String = when (r) {
        is RegRead.Missing -> "M"
        is RegRead.Failure -> "M"
        is RegRead.Present -> {
            val t = regTypeOf(r.type, fallbackType)
            val data = r.data
            val encoded = when (data) {
                is RegData.Dword -> data.value.toString()
                is RegData.Qword -> data.value.toString()
                is RegData.Text -> data.value.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r")
                is RegData.MultiText -> data.values.joinToString("\u0001") { it.replace("\\", "\\\\").replace("\n", "\\n") }
                is RegData.Binary -> data.hex
            }
            "P\u0002${t.code}\u0002${t.name}\u0002$encoded"
        }
    }

    private fun decodeData(type: RegType, encoded: String): RegData = when (type) {
        RegType.DWORD, RegType.QWORD -> {
            val num = encoded.toLongOrNull() ?: 0L
            if (type == RegType.DWORD) RegData.Dword(num) else RegData.Qword(num)
        }
        RegType.SZ, RegType.EXPAND_SZ -> RegData.Text(
            encoded.replace("\\r", "\r").replace("\\n", "\n").replace("\\\\", "\\")
        )
        RegType.MULTI_SZ -> RegData.MultiText(
            if (encoded.isEmpty()) emptyList()
            else encoded.split('\u0001').map { it.replace("\\n", "\n").replace("\\\\", "\\") }
        )
        RegType.BINARY -> RegData.Binary(encoded)
    }

    private fun parseBackup(backup: BackupPayload, fallbackType: RegType): RegRead {
        val text = backup.text
        if (text.isBlank() || text == "M") return RegRead.Missing
        val parts = text.split('\u0002')
        if (parts.size < 4 || parts[0] != "P") return RegRead.Missing
        val typeCode = parts[1].toIntOrNull() ?: fallbackType.code
        val type = RegType.entries.firstOrNull { it.code == typeCode } ?: fallbackType
        val data = decodeData(type, parts.subList(3, parts.size).joinToString("\u0002"))
        return RegRead.Present(type.code, data)
    }

    private fun stripEscapes(text: String): String = text

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as RegistrySpec
        return when (val read = WinRegistry.read(spec.hive, spec.key, spec.valueName)) {
            is RegRead.Failure -> RuntimeCheck(
                TweakStatus.ERROR,
                detail = "Registry read failed: ${read.message}",
                currentValue = "Unreadable",
            )
            is RegRead.Missing -> {
                if (spec.revertValue == null) {
                    RuntimeCheck(TweakStatus.NOT_APPLIED, detail = "Value is not set, which matches the default state for this tweak.", currentValue = "(not set)")
                } else {
                    RuntimeCheck(TweakStatus.NOT_APPLIED, detail = "Value is not set.", currentValue = "(not set)")
                }
            }
            is RegRead.Present -> {
                val current = TweakRules.registryValueSummary(read.data, regTypeOf(read.type, spec.valueType))
                when {
                    equalsExpected(spec.applyValue, spec.valueType, read) ->
                        RuntimeCheck(TweakStatus.APPLIED, detail = "Current value matches the applied target.", currentValue = current)
                    spec.revertValue != null && equalsExpected(spec.revertValue, spec.valueType, read) ->
                        RuntimeCheck(TweakStatus.NOT_APPLIED, detail = "Current value matches the default/revert value.", currentValue = current)
                    else ->
                        RuntimeCheck(
                            TweakStatus.CUSTOM,
                            detail = "Current value differs from both the target and the default value. Applying will overwrite it after saving a backup.",
                            currentValue = current,
                        )
                }
            }
        }
    }

    private fun equalsExpected(expected: RegData, type: RegType, actual: RegRead.Present): Boolean {
        // REG_SZ and REG_EXPAND_SZ compare by text content; numeric types compare numerically.
        val actualType = RegType.entries.firstOrNull { it.code == actual.type }
        if (expected is RegData.Text && actual.data is RegData.Text) return expected.value == actual.data.value
        if ((expected is RegData.Dword || expected is RegData.Qword) && (actual.data is RegData.Dword || actual.data is RegData.Qword)) {
            val e = if (expected is RegData.Dword) expected.value else (expected as RegData.Qword).value
            val a = when (val d = actual.data) {
                is RegData.Dword -> d.value
                is RegData.Qword -> d.value
                else -> 0L
            }
            return e == a
        }
        if (actualType == null) return false
        return WinRegistry.dataEquals(expected, type, actual.type, actual.data)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as RegistrySpec
        val before = WinRegistry.read(spec.hive, spec.key, spec.valueName)
        if (before is RegRead.Failure) {
            return ApplyOutcome(OpResult(false, "Could not read the current registry value before applying.", before.message))
        }
        val payload = BackupPayload(text = encodeRead(before, spec.valueType), note = "${spec.hive}\\${spec.key}\\${spec.valueName}")
        val write = WinRegistry.write(spec.hive, spec.key, spec.valueName, spec.valueType, spec.applyValue)
        if (write is RegRead.Failure) {
            return ApplyOutcome(OpResult(false, "Registry write failed: ${write.message}", write.message), payload)
        }
        val check = WinRegistry.read(spec.hive, spec.key, spec.valueName)
        val applied = check is RegRead.Present && equalsExpected(spec.applyValue, spec.valueType, check)
        return if (applied) {
            val after = TweakRules.registryValueSummary(spec.applyValue, spec.valueType)
            ApplyOutcome(OpResult(true, "Registry value set and verified.", "${spec.hive}\\${spec.key}\\${spec.valueName} = $after"), payload, after)
        } else {
            val now = if (check is RegRead.Present) TweakRules.registryValueSummary(check.data, regTypeOf(check.type, spec.valueType)) else "(not set)"
            ApplyOutcome(OpResult(false, "Windows did not keep the new registry value.", "Expected ${TweakRules.registryValueSummary(spec.applyValue, spec.valueType)}, found $now."), payload)
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as RegistrySpec
        val previous = parseBackup(backup, spec.valueType)
        return when (previous) {
            is RegRead.Missing -> {
                val del = WinRegistry.deleteValue(spec.hive, spec.key, spec.valueName)
                if (del is RegRead.Failure) return OpResult(false, "Could not remove the registry value: ${del.message}", del.message)
                val check = WinRegistry.read(spec.hive, spec.key, spec.valueName)
                if (check is RegRead.Missing) OpResult(true, "Registry value removed; restored to its original unset state.")
                else OpResult(false, "Registry value is still present after removal.", "The value may be protected or recreated by Windows.")
            }
            is RegRead.Present -> {
                val type = RegType.entries.firstOrNull { it.code == previous.type } ?: spec.valueType
                val write = WinRegistry.write(spec.hive, spec.key, spec.valueName, type, previous.data)
                if (write is RegRead.Failure) return OpResult(false, "Could not restore the previous registry value: ${write.message}", write.message)
                val check = WinRegistry.read(spec.hive, spec.key, spec.valueName)
                if (check is RegRead.Present && equalsExpected(previous.data, type, check)) {
                    OpResult(true, "Previous registry value restored and verified.")
                } else {
                    OpResult(false, "Windows did not keep the restored registry value.", "Expected ${TweakRules.registryValueSummary(previous.data, type)}.")
                }
            }
            is RegRead.Failure -> OpResult(false, "Backup data is invalid: ${previous.message}")
        }
    }
}
