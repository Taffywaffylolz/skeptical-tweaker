package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.PowerSpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.winapi.PowerCfg
import com.skeptical.winapi.PowerSettingDef

/**
 * Builds tweaks from the power settings that the running PC actually exposes through
 * `powercfg /q`. Each option is a documented value index for that setting on the active
 * power plan. Settings with many numeric choices or no friendly option names are skipped,
 * so the list never invents values the hardware or Windows version does not offer.
 */
object LivePowerTweaks {
    fun tweaks(settings: List<PowerSettingDef> = safeQueryAll()): List<Tweak> {
        val out = ArrayList<Tweak>()
        val seen = HashSet<String>()
        for (s in settings) {
            if (s.subgroupGuid.isBlank() || s.settingGuid.isBlank() || s.settingName.isBlank()) continue
            val options = s.options.filter { it.name.isNotBlank() && !it.name.startsWith("?") }
            if (options.size < 2 || options.size > 8) continue
            val current = options.firstOrNull { it.index == s.currentAc }
            for (option in options) {
                if (option.index == s.currentAc) continue
                val settingId = s.settingGuid.lowercase()
                val id = "power.live.$settingId.${option.index}"
                if (!seen.add(id)) continue
                val currentLabel = current?.name ?: "Windows default (${s.currentAc})"
                val isBatteryRelated = s.settingName.contains("battery", true) || s.settingName.contains("critical", true) ||
                    s.settingName.contains("reserve", true) || s.settingName.contains("low power", true)
                out += Tweak(
                    id = id,
                    name = "Set ${s.settingName} to ${option.name} (plugged in)",
                    description = "Change the '${s.settingName}' power setting (${s.subgroupName}) to '${option.name}' on AC power.",
                    category = powerCategory(s),
                    explanation = "Sets the '${s.settingName}' setting under '${s.subgroupName}' in the active Windows power plan to the option " +
                        "'${option.name}' (powercfg index ${option.index}) while the PC is plugged in. " +
                        "Windows currently exposes this option for the setting, and the current AC value is '$currentLabel'. " +
                        "Only the plugged-in (AC) value changes; battery behaviour stays as configured. " +
                        "The power plan is re-applied by powercfg after the write, and Skeptical reads the value back to confirm it. " +
                        "Revert restores the AC value captured before applying.",
                    benefits = listOf(
                        "Changes a real power setting exposed by this PC",
                        "Verified by reading the active power plan back",
                        "Reversible to the value captured before applying",
                    ),
                    requirements = listOf("Administrator privileges", "Active power plan supports '${s.settingName}'"),
                    risk = if (isBatteryRelated) RiskLevel.MEDIUM else RiskLevel.LOW,
                    requiresAdmin = true,
                    spec = PowerSpec(
                        subgroupGuid = s.subgroupGuid,
                        settingGuid = s.settingGuid,
                        settingName = s.settingName,
                        subgroupName = s.subgroupName,
                        acValue = option.index,
                        dcValue = null,
                        valueLabel = option.name,
                    ),
                    source = TweakSource.POWER,
                    impact = ImpactLevel.LOW,
                    recommended = false,
                    defaultConfig = "Current AC option: $currentLabel",
                    tags = listOf("power", "powercfg", "live", s.subgroupName.lowercase(), s.settingName.lowercase()),
                )
            }
        }
        return out
    }

    private fun powerCategory(s: PowerSettingDef): TweakCategory {
        val n = (s.settingName + " " + s.subgroupName).lowercase()
        return when {
            n.contains("wireless") || n.contains("wifi") || n.contains("wi-fi") -> TweakCategory.NETWORK
            n.contains("usb") -> TweakCategory.INPUT_LATENCY
            n.contains("pci") || n.contains("graphics") -> TweakCategory.GPU
            n.contains("processor") || n.contains("cpu") -> TweakCategory.CPU
            n.contains("display") || n.contains("video") -> TweakCategory.DISPLAY
            n.contains("disk") || n.contains("storage") || n.contains("hard") -> TweakCategory.STORAGE
            else -> TweakCategory.POWER
        }
    }

    private fun safeQueryAll(): List<PowerSettingDef> = try {
        PowerCfg.queryAll()
    } catch (_: Throwable) {
        emptyList()
    }
}
