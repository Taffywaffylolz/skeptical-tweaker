package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.PowerSpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

/** Additional power-plan settings verified against the active Windows power scheme on the host. */
object PowerTweaksExtra {
    private const val SUB_SLEEP = "238c9fa8-0aad-41ed-83f4-97be242c8f20"
    private const val SUB_PROCESSOR = "54533251-82be-4824-96c1-47b60b740d00"
    private const val SUB_DISPLAY = "7516b95f-f776-4464-8c53-06167f40cc99"
    private const val SUB_MULTIMEDIA = "9596fb26-9850-41fd-ac3e-f7c3c00afd4b"

    fun tweaks(): List<Tweak> = listOf(
        power(
            id = "power.sleep.wake_timers_off", name = "Disable wake timers",
            description = "Stop scheduled tasks and apps from waking the PC from sleep.",
            sub = SUB_SLEEP, subName = "Sleep", setting = "bd3b718a-0680-4d9d-8ab2-e1d2b4ac806d",
            settingName = "Allow wake timers", ac = 0L, dc = 0L, valueLabel = "Disable",
            category = TweakCategory.POWER, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = true,
            explanation = "Disables wake timers on AC and battery power. The PC no longer wakes from sleep for scheduled maintenance, downloads or app timers. Sleep and manual wake (keyboard, mouse, power button) keep working. This can save battery and prevent unexpected wake-ups; Windows Update may run later when you next use the PC.",
            defaultConfig = "Important Wake Timers Only or Enable", tags = listOf("sleep", "wake", "power", "battery"),
        ),
        power(
            id = "power.sleep.hybrid_off.ac", name = "Turn off hybrid sleep (plugged in)",
            description = "Disable hybrid sleep on AC power.",
            sub = SUB_SLEEP, subName = "Sleep", setting = "94ac6d29-73ce-41a6-809f-6363ba21b47e",
            settingName = "Allow hybrid sleep", ac = 0L, dc = null, valueLabel = "Off",
            category = TweakCategory.POWER, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Hybrid sleep writes the contents of memory to disk as well as keeping memory powered, so the PC can recover if power is lost. Turning it off on AC power means sleep enters and resumes a little faster and avoids the extra disk write. A power loss during sleep then loses the session, like normal sleep. Battery behavior is unchanged.",
            defaultConfig = "On", tags = listOf("sleep", "hybrid", "power", "ac"),
        ),
        power(
            id = "power.cooling.active.ac", name = "Use active cooling policy when plugged in",
            description = "Set System cooling policy to Active on AC power.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "94d3a615-a899-4ac5-ae2b-e4d8f634367f",
            settingName = "System cooling policy", ac = 1L, dc = null, valueLabel = "Active",
            category = TweakCategory.CPU, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Tells Windows to increase fan speed before slowing the processor while plugged in. This can keep CPU performance steadier under sustained load, at the cost of more fan noise. Some systems leave cooling set to Passive and throttle before ramping fans. Battery behavior is unchanged.",
            defaultConfig = "Passive on some plans", tags = listOf("cpu", "cooling", "fan", "power", "ac"),
        ),
        power(
            id = "power.display.adaptive_brightness_off", name = "Disable adaptive display brightness",
            description = "Turn off adaptive brightness on AC and battery power.",
            sub = SUB_DISPLAY, subName = "Display", setting = "fbd9aa66-9553-4097-ba44-ed6e9d65eab8",
            settingName = "Enable adaptive brightness", ac = 0L, dc = 0L, valueLabel = "Off",
            category = TweakCategory.DISPLAY, risk = RiskLevel.SAFE, impact = ImpactLevel.NONE, recommended = false,
            explanation = "Stops Windows from adjusting the display brightness automatically based on the ambient light sensor. Brightness stays where you set it, which avoids unexpected dimming on laptops and all-in-one PCs. It has no effect on desktops without a light sensor and does not save battery. Only available when the power plan exposes this setting.",
            defaultConfig = "Off or On depending on the PC", tags = listOf("display", "brightness", "power"),
        ),
        power(
            id = "power.multimedia.sharing_no_sleep.ac", name = "Prevent sleep while sharing media (plugged in)",
            description = "Set When sharing media to Prevent idling to sleep on AC power.",
            sub = SUB_MULTIMEDIA, subName = "Multimedia settings", setting = "03680956-93bc-4294-bba6-4e0f09bb717f",
            settingName = "When sharing media", ac = 2L, dc = null, valueLabel = "Prevent idling to sleep",
            category = TweakCategory.POWER, risk = RiskLevel.LOW, impact = ImpactLevel.NONE, recommended = false,
            explanation = "Keeps the PC awake while it is sharing media over the network or streaming, instead of letting the idle timer put it to sleep. Useful for a PC used as a media server. It may increase power use on AC when sharing is active; battery behavior is unchanged. Only available when the plan exposes the setting.",
            defaultConfig = "Allow the computer to sleep", tags = listOf("multimedia", "sharing", "sleep", "power", "ac"),
        ),
        power(
            id = "power.processor.max_state_99.dc", name = "Cap maximum processor state at 99% on battery",
            description = "Limit the processor to 99% while on battery power.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "bc5038f7-23e0-4960-96da-33abaf5935ec",
            settingName = "Maximum processor state", ac = null, dc = 99L, valueLabel = "99%",
            category = TweakCategory.POWER, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Sets the maximum processor state to 99% on battery power. On many CPUs this disables the top turbo bins, which lowers peak power draw, temperature and fan noise and can extend battery life. It also reduces peak performance in CPU-heavy work while unplugged. AC behavior is unchanged. Revert restores the previous battery value.",
            defaultConfig = "100% on battery", tags = listOf("cpu", "battery", "turbo", "thermal", "power"),
        ),
        // Hidden processor settings: exposed by Windows but normally hidden from the Power Options UI.
        power(
            id = "power.processor.boost_disabled.ac", name = "Disable processor performance boost mode (plugged in)",
            description = "Turn off turbo/performance boost for the processor while plugged in.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "be337238-0d82-4146-a960-4f3749d470c7",
            settingName = "Processor performance boost mode", ac = 0L, dc = null, valueLabel = "Disabled",
            category = TweakCategory.CPU, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Disables processor performance boost (turbo) while plugged in. The CPU stays at or below its base frequency, which can significantly lower temperature, fan noise and peak power draw. It also reduces performance in CPU-heavy games and applications. This is a thermal/power option, not a speed tweak. This setting is hidden from the normal Power Options window; Skeptical reveals it with powercfg before changing it. Revert restores the previous AC value.",
            defaultConfig = "Enabled (Windows default)", tags = listOf("cpu", "turbo", "boost", "thermal", "hidden", "power", "ac"),
        ),
        power(
            id = "power.processor.boost_aggressive.ac", name = "Set processor performance boost mode to Aggressive (plugged in)",
            description = "Use the Aggressive boost policy for the processor while plugged in.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "be337238-0d82-4146-a960-4f3749d470c7",
            settingName = "Processor performance boost mode", ac = 2L, dc = null, valueLabel = "Aggressive",
            category = TweakCategory.CPU, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Sets the processor performance boost policy to Aggressive while plugged in. Windows keeps boost engaged more readily instead of backing off to save power. This can give steadier boost clocks in short, bursty workloads and games, but it increases heat, fan noise and power consumption. It does not raise the CPU's maximum boost clock and results depend on the firmware and cooling. This setting is hidden by default; Skeptical reveals it with powercfg. Revert restores the previous AC value.",
            defaultConfig = "Enabled (Windows default)", tags = listOf("cpu", "turbo", "boost", "gaming", "hidden", "power", "ac"),
        ),
        power(
            id = "power.processor.unpark_all.ac", name = "Unpark all CPU cores (plugged in)",
            description = "Set the minimum number of unparked cores to 100% while plugged in.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "0cc5b647-c1df-4637-891a-dec35c318583",
            settingName = "Processor performance core parking min cores", ac = 100L, dc = null, valueLabel = "100%",
            category = TweakCategory.CPU, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Keeps all physical cores unparked while plugged in instead of letting Windows park idle cores to save power. Unparking can reduce wake latency for short threads on some CPUs, but modern schedulers unpark cores very quickly and most systems see little or no difference. Idle power use rises slightly. This hidden setting is revealed with powercfg before changing it. Revert restores the previous AC value.",
            defaultConfig = "Windows default (often minimum 10-50%)", tags = listOf("cpu", "cores", "parking", "latency", "hidden", "power", "ac"),
        ),
        power(
            id = "power.processor.idle_disable.ac", name = "Disable processor idle states (experimental, plugged in)",
            description = "Set Processor idle disable to Disable idle states while plugged in.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "5d76a2ca-e8c0-402f-a133-2158492d58ad",
            settingName = "Processor idle disable", ac = 1L, dc = null, valueLabel = "Disable idle states",
            category = TweakCategory.CPU, risk = RiskLevel.EXPERIMENTAL, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Prevents the processor from entering C-states (idle sleep states) while plugged in. This is an experimental latency tweak: it can make timer and interrupt response more consistent on some hardware, but it keeps the CPU hot and power-hungry at idle and can conflict with thermal management. Most desktops see no measurable benefit; laptops may overheat. This hidden setting is revealed with powercfg. Revert restores the previous AC value.",
            defaultConfig = "Enabled (idle states allowed)", tags = listOf("cpu", "c-states", "idle", "latency", "experimental", "hidden", "power", "ac"),
        ),
        power(
            id = "power.processor.epp_performance.ac", name = "Set Energy Performance Preference to performance (plugged in)",
            description = "Set Energy Performance Preference (EPP) to 0 while plugged in.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "36687f9e-e3a5-4dbf-b1dc-15eb381c6863",
            settingName = "Energy Performance Preference", ac = 0L, dc = null, valueLabel = "Performance (0)",
            category = TweakCategory.CPU, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Sets the processor Energy Performance Preference hint to 0 (favour performance) while plugged in, where the firmware honors this interface (common on recent Intel and AMD mobile CPUs). It can keep clocks higher under light load at the cost of more heat and power. The meaning and range can vary by firmware; some desktops ignore it. This hidden setting is revealed with powercfg. Revert restores the previous AC value.",
            defaultConfig = "Firmware default (often balanced)", tags = listOf("cpu", "epp", "energy", "power", "hidden", "ac"),
        ),
    )

    private fun power(
        id: String, name: String, description: String, sub: String, subName: String, setting: String, settingName: String,
        ac: Long?, dc: Long?, valueLabel: String, category: TweakCategory, risk: RiskLevel, impact: ImpactLevel,
        recommended: Boolean, explanation: String, defaultConfig: String, tags: List<String>,
    ): Tweak = Tweak(
        id = id, name = name, description = description, category = category, explanation = explanation,
        benefits = listOf("Changes a documented Windows power setting on the active plan", "Revert restores the value captured before applying"),
        requirements = listOf("Administrator privileges", "Active power plan supports this setting"),
        risk = risk, requiresAdmin = true,
        spec = PowerSpec(subgroupGuid = sub, settingGuid = setting, settingName = settingName, subgroupName = subName, acValue = ac, dcValue = dc, valueLabel = valueLabel),
        source = TweakSource.POWER, impact = impact, recommended = recommended, defaultConfig = defaultConfig, tags = tags + "powercfg",
    )
}
