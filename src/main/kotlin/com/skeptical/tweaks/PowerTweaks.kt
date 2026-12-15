package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.PowerSpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

object PowerTweaks {
    private const val SUB_PROCESSOR = "54533251-82be-4824-96c1-47b60b740d00"
    private const val SUB_PCIEXPRESS = "501a4d13-42af-4429-9fd1-a8218c268e20"
    private const val SUB_USB = "2a737441-1930-4402-8d77-b2bebba308a3"
    private const val SUB_WIRELESS = "19cbb8fa-5279-450e-9fac-8a3d5fedd0c1"
    private const val SUB_IGPU = "44f3beca-a7c0-460e-9df2-bb8b99e0cba6"
    private const val SUB_BACKGROUND = "0d7dbae2-4294-402a-ba8e-26777e8488cd"
    private const val SUB_MULTIMEDIA = "9596fb26-9850-41fd-ac3e-f7c3c00afd4b"

    fun tweaks(): List<Tweak> = listOf(
        power(
            id = "power.wifi.max_performance.ac",
            name = "Set wireless adapter power saving to Maximum Performance (plugged in)",
            description = "Set the Wireless Adapter Settings power plan to Maximum Performance while on AC power.",
            sub = SUB_WIRELESS, subName = "Wireless Adapter Settings", setting = "12bbebe6-58d6-4636-95bb-3217ef867c1a",
            settingName = "Power Saving Mode", ac = 0L, dc = null, valueLabel = "Maximum Performance",
            category = TweakCategory.NETWORK, risk = RiskLevel.LOW, impact = ImpactLevel.MEDIUM, recommended = true,
            explanation = "Stops Windows from asking the Wi-Fi adapter to enter a power-saving state while the PC is plugged in. " +
                "This can reduce latency spikes and brief throughput drops on some Wi-Fi cards. It uses more power and has no effect on Ethernet. " +
                "Revert restores the AC value captured before applying.",
            requirements = listOf("Administrator privileges", "A Wi-Fi adapter", "Active power plan supports this setting"),
            defaultConfig = "AC value recorded by Windows (commonly Maximum Performance on modern plans)",
            tags = listOf("wifi", "power", "latency", "ac"),
        ),
        power(
            id = "power.usb.selective_suspend.off.ac",
            name = "Disable USB selective suspend (plugged in)",
            description = "Turn off USB selective suspend on AC power.",
            sub = SUB_USB, subName = "USB settings", setting = "48e6b7a6-50f5-4782-a5d4-53bb8f07e226",
            settingName = "USB selective suspend setting", ac = 0L, dc = null, valueLabel = "Disabled",
            category = TweakCategory.INPUT_LATENCY, risk = RiskLevel.LOW, impact = ImpactLevel.MEDIUM, recommended = true,
            explanation = "Prevents Windows from suspending idle USB devices while the PC is plugged in. This can help with USB mice, keyboards, audio interfaces and controllers that wake slowly, stutter or disconnect. " +
                "It can increase power use slightly. Laptops still use selective suspend on battery because only the AC value is changed. Revert restores the previous AC value.",
            requirements = listOf("Administrator privileges", "Active power plan supports USB selective suspend"),
            defaultConfig = "Enabled on AC power",
            tags = listOf("usb", "input", "latency", "power", "ac"),
        ),
        power(
            id = "power.pcie.aspm.off.ac",
            name = "Disable PCI Express link state power management (plugged in)",
            description = "Set PCIe Link State Power Management to Off on AC power.",
            sub = SUB_PCIEXPRESS, subName = "PCI Express", setting = "ee12f906-d277-404b-b6da-e5fa1a576df5",
            settingName = "Link State Power Management", ac = 0L, dc = null, valueLabel = "Off",
            category = TweakCategory.GPU, risk = RiskLevel.MEDIUM, impact = ImpactLevel.MEDIUM, recommended = true,
            explanation = "Keeps PCI Express links active instead of entering low-power link states while plugged in. " +
                "This can reduce wake latency for GPUs, NVMe SSDs and network cards on some systems. It increases idle power use and heat. " +
                "Laptops keep the battery value unchanged. Revert restores the previous AC value.",
            requirements = listOf("Administrator privileges", "Active power plan supports PCI Express link state management"),
            defaultConfig = "Maximum power savings on AC power",
            tags = listOf("pcie", "gpu", "nvme", "latency", "power", "ac"),
        ),
        power(
            id = "power.igpu.max_performance.ac",
            name = "Set Intel graphics power plan to Maximum Performance (plugged in)",
            description = "Use the Maximum Performance Intel graphics power plan on AC power.",
            sub = SUB_IGPU, subName = "Intel(R) Graphics Settings", setting = "3619c3f2-afb2-4afc-b0e9-e7fef372de36",
            settingName = "Intel(R) Graphics Power Plan", ac = 2L, dc = null, valueLabel = "Maximum Performance",
            category = TweakCategory.INTEL, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = true,
            explanation = "Sets the Intel graphics power plan to Maximum Performance while plugged in. " +
                "This can keep the integrated GPU at higher clocks for desktop smoothness and light GPU work. It has no effect on a discrete-only system or when the setting is absent. " +
                "Revert restores the previous AC value.",
            requirements = listOf("Administrator privileges", "Intel graphics driver power setting"),
            defaultConfig = "Balanced on AC power",
            tags = listOf("intel", "igpu", "graphics", "power", "ac"),
        ),
        power(
            id = "power.processor.min_state_100.ac",
            name = "Raise minimum processor state to 100% (plugged in)",
            description = "Keep the processor at or near its maximum state on AC power by setting Minimum processor state to 100%.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "893dee8e-2bef-41e0-89c6-b55d0929964c",
            settingName = "Minimum processor state", ac = 100L, dc = null, valueLabel = "100%",
            category = TweakCategory.CPU, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Sets the minimum processor state to 100% while plugged in, so Windows does not park clocks below the selected performance state. " +
                "This can make clock speed more consistent, but it does not increase maximum performance and it raises idle power, heat and fan noise. " +
                "Modern processors usually ramp up quickly, so many systems see no noticeable gain. Battery value is unchanged. Revert restores the previous AC value.",
            requirements = listOf("Administrator privileges", "Active power plan supports processor power management"),
            defaultConfig = "5% minimum processor state on AC power",
            tags = listOf("cpu", "clock", "power", "ac"),
        ),
        power(
            id = "power.processor.max_state_99.ac",
            name = "Cap maximum processor state at 99% (plugged in)",
            description = "Limit the processor to 99% on AC power to reduce peak turbo power and heat.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "bc5038f7-23e0-4960-96da-33abaf5935ec",
            settingName = "Maximum processor state", ac = 99L, dc = null, valueLabel = "99%",
            category = TweakCategory.CPU, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Sets the maximum processor state to 99% on AC power. On many CPUs this disables the top turbo bins, which lowers peak temperature, fan noise and power draw. " +
                "It also reduces peak performance in CPU-heavy games and applications. This is a thermal/power tweak, not a speed tweak. Revert restores the previous AC value.",
            requirements = listOf("Administrator privileges", "Active power plan supports maximum processor state"),
            defaultConfig = "100% on AC power",
            tags = listOf("cpu", "thermal", "turbo", "power", "ac"),
        ),
        power(
            id = "power.cooling.active.dc",
            name = "Use active cooling policy on battery",
            description = "Set System cooling policy to Active on battery power.",
            sub = SUB_PROCESSOR, subName = "Processor power management", setting = "94d3a615-a899-4ac5-ae2b-e4d8f634367f",
            settingName = "System cooling policy", dc = 1L, ac = null, valueLabel = "Active",
            category = TweakCategory.POWER, risk = RiskLevel.MEDIUM, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Tells Windows to increase fan speed before slowing the processor while on battery. This can keep performance steadier under load, " +
                "at the cost of more fan noise and battery drain. AC behaviour is unchanged. Revert restores the previous battery value.",
            requirements = listOf("Administrator privileges", "A system with controllable cooling"),
            defaultConfig = "Passive cooling on battery",
            tags = listOf("cpu", "cooling", "battery", "power"),
        ),
        power(
            id = "power.slideshow.paused.ac",
            name = "Pause desktop slideshow while on AC power",
            description = "Set the desktop background slide show to Paused.",
            sub = SUB_BACKGROUND, subName = "Desktop background settings", setting = "309dce9b-bef4-4119-9921-a851fb12f0f4",
            settingName = "Slide show", ac = 1L, dc = null, valueLabel = "Paused",
            category = TweakCategory.WINDOWS_PERFORMANCE, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Pauses the automatic desktop background slide show while plugged in. This stops the periodic image decode and redraw work. " +
                "It has no effect on games or foreground apps and its speed effect is small. Revert restores the previous AC value.",
            requirements = listOf("Administrator privileges", "Desktop background slide show"),
            defaultConfig = "Available (slide show can run)",
            tags = listOf("desktop", "slideshow", "background", "power"),
        ),
        power(
            id = "power.video_bias.performance.dc",
            name = "Prefer video playback performance on battery",
            description = "Set Video playback quality bias to performance while on battery.",
            sub = SUB_MULTIMEDIA, subName = "Multimedia settings", setting = "10778347-1370-4ee0-8bbd-33bdacaade49",
            settingName = "Video playback quality bias", dc = 1L, ac = null, valueLabel = "Video playback performance bias",
            category = TweakCategory.DISPLAY, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Tells Windows to favour smooth video playback over power saving while on battery. It may increase battery drain during video playback. " +
                "AC behaviour is unchanged. Revert restores the previous battery value.",
            requirements = listOf("Administrator privileges", "Active power plan supports multimedia settings"),
            defaultConfig = "Video playback power-saving bias on battery",
            tags = listOf("video", "display", "battery", "power"),
        ),
        power(
            id = "power.video_playing.power_saving.dc",
            name = "Prefer power savings when playing video on battery",
            description = "Set When playing video to Optimise power savings while on battery.",
            sub = SUB_MULTIMEDIA, subName = "Multimedia settings", setting = "34c7b99f-9a6d-4b3c-8dc7-b6693b78cef4",
            settingName = "When playing video", dc = 2L, ac = null, valueLabel = "Optimise power savings",
            category = TweakCategory.POWER, risk = RiskLevel.LOW, impact = ImpactLevel.LOW, recommended = false,
            explanation = "Tells Windows to favour lower power use while playing video on battery. This can extend battery life. " +
                "Video may show more frame drops on slower hardware. AC behaviour is unchanged. Revert restores the previous battery value.",
            requirements = listOf("Administrator privileges", "Active power plan supports multimedia settings"),
            defaultConfig = "Balanced on battery",
            tags = listOf("video", "battery", "power"),
        ),
    )

    private fun power(
        id: String, name: String, description: String, sub: String, subName: String, setting: String, settingName: String,
        ac: Long?, dc: Long?, valueLabel: String, category: TweakCategory, risk: RiskLevel, impact: ImpactLevel,
        recommended: Boolean, explanation: String, requirements: List<String>, defaultConfig: String, tags: List<String>,
    ): Tweak = Tweak(
        id = id, name = name, description = description, category = category, explanation = explanation,
        benefits = listOf("Changes a documented Windows power setting", "Applies to the active power plan", "Reversible to the previous value"),
        requirements = requirements, risk = risk, requiresAdmin = true,
        spec = PowerSpec(subgroupGuid = sub, settingGuid = setting, settingName = settingName, subgroupName = subName, acValue = ac, dcValue = dc, valueLabel = valueLabel),
        source = TweakSource.POWER, impact = impact, recommended = recommended, defaultConfig = defaultConfig, tags = tags + "powercfg",
    )
}
