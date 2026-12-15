package com.skeptical.winapi

import com.skeptical.util.PowerShell

data class PowerOption(val index: Long, val name: String)
data class PowerSettingDef(
    val subgroupGuid: String,
    val subgroupName: String,
    val settingGuid: String,
    val settingName: String,
    val alias: String,
    val min: Long?,
    val max: Long?,
    val increment: Long?,
    val units: String,
    val options: List<PowerOption>,
    val currentAc: Long,
    val currentDc: Long,
) {
    val id: String get() = settingGuid.lowercase()
    val isNumeric: Boolean get() = options.isEmpty() && min != null && max != null
}

data class PowerValues(val ac: Long, val dc: Long)

object PowerCfgParser {
    fun parse(output: String): List<PowerSettingDef> {
        val result = ArrayList<PowerSettingDef>()
        var subgroupGuid = ""
        var subgroupName = ""
        var settingGuid = ""
        var settingName = ""
        var alias = ""
        var min: Long? = null
        var max: Long? = null
        var increment: Long? = null
        var units = ""
        var options = ArrayList<PowerOption>()
        var pendingIndex: Long? = null
        var currentAc = 0L
        var currentDc = 0L
        var inSetting = false

        fun flush() {
            if (inSetting && settingGuid.isNotEmpty()) {
                result.add(
                    PowerSettingDef(
                        subgroupGuid, subgroupName, settingGuid, settingName, alias, min, max, increment, units,
                        options.toList(), currentAc, currentDc
                    )
                )
            }
            settingGuid = ""
            settingName = ""
            alias = ""
            min = null; max = null; increment = null; units = ""
            options = ArrayList()
            pendingIndex = null
            currentAc = 0L; currentDc = 0L
            inSetting = false
        }

        for (rawLine in output.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val subMatch = Regex("^Subgroup GUID:\\s*([0-9a-fA-F\\-]+)\\s*\\((.*)\\)$").find(line)
            if (subMatch != null) {
                flush()
                subgroupGuid = subMatch.groupValues[1]
                subgroupName = subMatch.groupValues[2]
                continue
            }
            if (line.startsWith("Power Scheme GUID:")) continue
            if (line.startsWith("GUID Alias:")) {
                if (inSetting && alias.isEmpty()) alias = line.substringAfter("GUID Alias:").trim()
                continue
            }
            val setMatch = Regex("^Power Setting GUID:\\s*([0-9a-fA-F\\-]+)\\s*\\((.*)\\)$").find(line)
            if (setMatch != null) {
                flush()
                inSetting = true
                settingGuid = setMatch.groupValues[1]
                settingName = setMatch.groupValues[2]
                continue
            }
            if (!inSetting) continue
            val idxMatch = Regex("^Possible Setting Index:\\s*([0-9a-fA-F]+)$").find(line)
            if (idxMatch != null) {
                pendingIndex = idxMatch.groupValues[1].toLongOrNull(16)
                continue
            }
            if (line.startsWith("Possible Setting Friendly Name:")) {
                val name = line.substringAfter("Possible Setting Friendly Name:").trim()
                if (pendingIndex != null) options.add(PowerOption(pendingIndex!!, name))
                pendingIndex = null
                continue
            }
            if (line.startsWith("Minimum Possible Setting:")) { min = parseHexOrNull(line.substringAfter(":").trim()); continue }
            if (line.startsWith("Maximum Possible Setting:")) { max = parseHexOrNull(line.substringAfter(":").trim()); continue }
            if (line.startsWith("Possible Settings increment:")) { increment = parseHexOrNull(line.substringAfter(":").trim()); continue }
            if (line.startsWith("Possible Settings units:")) { units = line.substringAfter(":").trim(); continue }
            if (line.startsWith("Current AC Power Setting Index:")) { currentAc = parseHexOrNull(line.substringAfter(":").trim()) ?: 0L; continue }
            if (line.startsWith("Current DC Power Setting Index:")) { currentDc = parseHexOrNull(line.substringAfter(":").trim()) ?: 0L; continue }
        }
        flush()
        return result
    }

    private fun parseHexOrNull(text: String): Long? {
        val clean = text.trim().removePrefix("0x").removePrefix("0X")
        return clean.toLongOrNull(16)
    }
}

object PowerCfg {
    data class QueryResult(val ok: Boolean, val values: PowerValues?, val raw: String, val message: String = "")

    fun query(subgroup: String, setting: String, scheme: String = "SCHEME_CURRENT"): QueryResult {
        val res = PowerShell.run("powercfg /q $scheme $subgroup $setting", 20)
        if (!res.ok) return QueryResult(false, null, res.output, "Could not query power setting.")
        val defs = PowerCfgParser.parse(res.output)
        val def = defs.firstOrNull() ?: return QueryResult(false, null, res.output, "Power setting is not available.")
        return QueryResult(true, PowerValues(def.currentAc, def.currentDc), res.output)
    }

    fun set(subgroup: String, setting: String, ac: Long?, dc: Long?, scheme: String = "SCHEME_CURRENT"): CmdOutcome {
        val parts = ArrayList<String>()
        if (ac != null) parts += "powercfg /setacvalueindex $scheme $subgroup $setting $ac"
        if (dc != null) parts += "powercfg /setdcvalueindex $scheme $subgroup $setting $dc"
        if (parts.isEmpty()) return CmdOutcome(false, "No AC or DC value supplied.")
        parts += "powercfg /setactive $scheme"
        val script = parts.joinToString("; ")
        val res = PowerShell.run(script, 30)
        return if (res.ok) CmdOutcome(true, res.output) else CmdOutcome(false, res.output.ifBlank { "powercfg failed." })
    }

    fun queryAll(scheme: String = "SCHEME_CURRENT"): List<PowerSettingDef> {
        val res = PowerShell.run("powercfg /q $scheme", 30)
        return if (res.ok) PowerCfgParser.parse(res.output) else emptyList()
    }
}

data class CmdOutcome(val ok: Boolean, val message: String)
