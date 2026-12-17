package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.PowerSpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

/**
 * Additional documented Windows power-plan settings that are hidden from the normal Power
 * Options window. Every GUID and allowed value was read from Windows itself with
 * `powercfg -qh` on Windows 11 and is part of the standard Windows 10/11 power subsystem.
 * Settings that a PC or firmware does not expose are shown as Unavailable by the engine.
 */
object PowerTweaksExtra2 {
    private const val SUB_PROC = "54533251-82be-4824-96c1-47b60b740d00"
    private const val SUB_SLEEP = "238c9fa8-0aad-41ed-83f4-97be242c8f20"
    private const val SUB_DISK = "0012ee47-9041-4b5d-9b77-535fba8b1442"
    private const val SUB_USB = "2a737441-1930-4402-8d77-b2bebba308a3"
    private const val SUB_RESILIENCY = "2e601130-5351-4d9d-8e04-252966bad054"
    private const val SUB_INTERRUPT = "48672f38-7a9a-4bb2-8bf8-3d85be19de4e"
    private const val SUB_BUTTONS = "4f971e89-eebd-4455-a8de-9e59040e7347"
    private const val SUB_DISPLAY = "7516b95f-f776-4464-8c53-06167f40cc99"
    private const val SUB_NONE = "fea3413e-7e05-4911-9a71-700331f1c294"

    private fun p(
        id: String, name: String, desc: String, sub: String, subName: String, setting: String, settingName: String,
        ac: Long?, dc: Long?, label: String, category: TweakCategory, note: String,
        risk: RiskLevel = RiskLevel.LOW, impact: ImpactLevel = ImpactLevel.LOW, recommended: Boolean = false,
        defaultConfig: String = "Windows default", tags: List<String> = emptyList(),
    ): Tweak = Tweak(
        id = id, name = name, description = desc, category = category,
        explanation = "$desc Changes the documented Windows power setting '$settingName' on the active power plan. " +
            "$note Skeptical reveals the hidden setting with powercfg, writes the value, and reads it back to verify it. " +
            "Revert restores the value captured before applying.",
        benefits = listOf(
            "Changes a documented Windows power setting on the active power plan",
            "Revert restores the value captured before applying",
        ),
        requirements = listOf("Administrator privileges", "Active power plan supports this setting"),
        risk = risk, requiresAdmin = true,
        spec = PowerSpec(
            subgroupGuid = sub, settingGuid = setting, settingName = settingName,
            subgroupName = subName, acValue = ac, dcValue = dc, valueLabel = label,
        ),
        source = TweakSource.POWER, impact = impact, recommended = recommended,
        defaultConfig = defaultConfig, tags = tags + "powercfg",
    )

    fun tweaks(): List<Tweak> = listOf(
        // ---- Processor boost policy and ramp timing
        p("power.proc.boost_policy_100.ac", "Set processor boost policy to 100% (plugged in)",
            "Set Processor performance boost policy to 100 on AC power.",
            SUB_PROC, "Processor power management", "45bcc044-d885-43e2-8605-ee0ec6e96b59", "Processor performance boost policy",
            100L, null, "100%", TweakCategory.CPU,
            "This value controls how aggressively the processor stays in boost above its base frequency. A higher value can keep boost clocks steadier in bursty work and games, at the cost of more heat and power. It does not raise the CPU's maximum clock. Battery behavior is unchanged.",
            defaultConfig = "60 on many plans", tags = listOf("cpu", "boost", "performance", "ac")),
        p("power.proc.boost_policy_100.dc", "Set processor boost policy to 100% (on battery)",
            "Set Processor performance boost policy to 100 on battery power.",
            SUB_PROC, "Processor power management", "45bcc044-d885-43e2-8605-ee0ec6e96b59", "Processor performance boost policy",
            null, 100L, "100%", TweakCategory.CPU,
            "This value controls how aggressively the processor stays in boost above its base frequency while on battery. A higher value can keep boost clocks steadier, at the cost of more battery drain and heat. It does not raise the CPU's maximum clock. AC behavior is unchanged.",
            risk = RiskLevel.MEDIUM, defaultConfig = "40 on many plans", tags = listOf("cpu", "boost", "performance", "battery")),
        p("power.proc.decrease_time_5.ac", "Keep processor clocks higher between bursts (plugged in)",
            "Set Processor performance decrease time to 5 on AC power.",
            SUB_PROC, "Processor power management", "d8edeb9b-95cf-4f95-a73c-b061973693c8", "Processor performance decrease time",
            5L, null, "5", TweakCategory.CPU,
            "Raises the delay before Windows steps the processor down to a lower performance state while plugged in. Clocks can stay higher between short bursts of work, which may reduce clock-change latency. It uses more power and produces more heat.",
            defaultConfig = "1 on many plans", tags = listOf("cpu", "clock", "latency", "ac")),
        p("power.proc.decrease_time_5.dc", "Keep processor clocks higher between bursts (on battery)",
            "Set Processor performance decrease time to 5 on battery power.",
            SUB_PROC, "Processor power management", "d8edeb9b-95cf-4f95-a73c-b061973693c8", "Processor performance decrease time",
            null, 5L, "5", TweakCategory.CPU,
            "Raises the delay before Windows steps the processor down to a lower performance state while on battery. Clocks can stay higher between short bursts, at the cost of battery drain and heat. AC behavior is unchanged.",
            risk = RiskLevel.MEDIUM, defaultConfig = "1 on many plans", tags = listOf("cpu", "clock", "latency", "battery")),

        // ---- Hybrid processor (performance and efficiency cores)
        p("power.proc.c1_increase_threshold_10.ac", "Make efficiency cores ramp up sooner (plugged in)",
            "Set the Processor Power Efficiency Class 1 increase threshold to 10 on AC power.",
            SUB_PROC, "Processor power management", "06cadf0e-64ed-448a-8927-ce7bf90eb35e",
            "Processor performance increase threshold for Processor Power Efficiency Class 1",
            10L, null, "10%", TweakCategory.CPU,
            "Lowers the load threshold that makes Windows raise the performance state of efficiency-class cores while plugged in. On hybrid Intel CPUs this can make light background work finish sooner. It may use slightly more power and produce more heat. It has no effect on CPUs without efficiency-class cores.",
            defaultConfig = "60 on many hybrid plans", tags = listOf("cpu", "hybrid", "efficiency", "latency", "ac")),
        p("power.proc.c1_decrease_threshold_30.ac", "Keep efficiency cores clocked higher (plugged in)",
            "Set the Processor Power Efficiency Class 1 decrease threshold to 30 on AC power.",
            SUB_PROC, "Processor power management", "12a0ab44-fe28-4fa9-b3bd-4b64f44960a7",
            "Processor performance decrease threshold for Processor Power Efficiency Class 1",
            30L, null, "30%", TweakCategory.CPU,
            "Raises the load threshold before Windows lowers the performance state of efficiency-class cores while plugged in. Clocks stay higher between short bursts of background work. It uses more power and produces more heat, and only applies to CPUs with efficiency-class cores.",
            defaultConfig = "20 on many hybrid plans", tags = listOf("cpu", "hybrid", "efficiency", "latency", "ac")),
        p("power.proc.c1_min_cores_100.ac", "Unpark all efficiency cores (plugged in)",
            "Set the Processor Power Efficiency Class 1 core parking minimum to 100% on AC power.",
            SUB_PROC, "Processor power management", "0cc5b647-c1df-4637-891a-dec35c318584",
            "Processor performance core parking min. cores for Processor Power Efficiency Class 1",
            100L, null, "100%", TweakCategory.CPU,
            "Keeps efficiency-class cores unparked while plugged in instead of letting Windows park idle cores. Unparking can reduce wake latency for short background threads on hybrid CPUs. Modern schedulers already unpark cores quickly, so the gain is often small and idle power use rises slightly.",
            defaultConfig = "0% on many hybrid plans", tags = listOf("cpu", "hybrid", "cores", "parking", "latency", "ac")),
        p("power.proc.c1_epp_0.ac", "Set efficiency-core Energy Performance Preference to performance (plugged in)",
            "Set the Processor Power Efficiency Class 1 Energy Performance Preference to 0 on AC power.",
            SUB_PROC, "Processor power management", "36687f9e-e3a5-4dbf-b1dc-15eb381c6864",
            "Processor energy performance preference policy for Processor Power Efficiency Class 1",
            0L, null, "Performance (0)", TweakCategory.CPU,
            "Sets the Energy Performance Preference hint of efficiency-class cores to 0 (favour performance) while plugged in, where the firmware honors this interface. It can keep clocks higher under light load at the cost of more heat and power. It only applies to hybrid CPUs with efficiency-class cores.",
            risk = RiskLevel.MEDIUM, defaultConfig = "33 on many hybrid plans", tags = listOf("cpu", "hybrid", "epp", "power", "ac")),

        // ---- Latency sensitivity hints
        p("power.proc.latency_unpark_100.ac", "Keep more cores unparked for latency-sensitive work (plugged in)",
            "Set the latency sensitivity hint for minimum unparked cores to 100% on AC power.",
            SUB_PROC, "Processor power management", "616cdaa5-695e-4545-97ad-97dc2d1bdd88",
            "Latency sensitivity hint min. unparked cores/packages",
            100L, null, "100%", TweakCategory.INPUT_LATENCY,
            "Tells the Windows scheduler to keep all cores unparked when a thread requests low latency (for example audio, games or real-time tools) while plugged in. It can reduce wake latency on some CPUs. It raises idle power use and produces more heat.",
            defaultConfig = "50 on many plans", tags = listOf("cpu", "cores", "latency", "scheduler", "ac")),
        p("power.proc.latency_unpark_100.dc", "Keep more cores unparked for latency-sensitive work (on battery)",
            "Set the latency sensitivity hint for minimum unparked cores to 100% on battery power.",
            SUB_PROC, "Processor power management", "616cdaa5-695e-4545-97ad-97dc2d1bdd88",
            "Latency sensitivity hint min. unparked cores/packages",
            null, 100L, "100%", TweakCategory.INPUT_LATENCY,
            "Tells the Windows scheduler to keep all cores unparked for low-latency threads while on battery. It can reduce wake latency on some CPUs at the cost of battery drain and heat. AC behavior is unchanged.",
            risk = RiskLevel.MEDIUM, defaultConfig = "50 on many plans", tags = listOf("cpu", "cores", "latency", "scheduler", "battery")),
        p("power.proc.latency_perf_100.ac", "Hint the processor to use its highest performance state for latency-sensitive work (plugged in)",
            "Set the latency sensitivity hint processor performance to 100 on AC power.",
            SUB_PROC, "Processor power management", "619b7505-003b-4e82-b7a6-4dd29c300971",
            "Latency sensitivity hint processor performance",
            100L, null, "100%", TweakCategory.INPUT_LATENCY,
            "Tells Windows to pick the highest performance state when a thread requests low latency while plugged in. This can help audio and real-time workloads on some systems. It increases power use and heat, and the effect depends on the CPU and firmware.",
            defaultConfig = "99 on many plans", tags = listOf("cpu", "latency", "scheduler", "ac")),
        p("power.proc.c1_latency_perf_100.ac", "Hint efficiency cores to use their highest state for latency-sensitive work (plugged in)",
            "Set the Processor Power Efficiency Class 1 latency sensitivity hint performance to 100 on AC power.",
            SUB_PROC, "Processor power management", "619b7505-003b-4e82-b7a6-4dd29c300972",
            "Latency sensitivity hint processor performance for Processor Power Efficiency Class 1",
            100L, null, "100%", TweakCategory.INPUT_LATENCY,
            "Tells Windows to pick the highest performance state for efficiency-class cores when a thread requests low latency while plugged in. It only applies to hybrid CPUs with efficiency-class cores and can raise power use and heat.",
            defaultConfig = "50 on many hybrid plans", tags = listOf("cpu", "hybrid", "latency", "scheduler", "ac")),

        // ---- Hybrid thread scheduling preference
        p("power.proc.hetero_sched_prefer_p.ac", "Prefer performance cores for new threads (plugged in)",
            "Set the Heterogeneous thread scheduling policy to Prefer performant processors on AC power.",
            SUB_PROC, "Processor power management", "93b8b6dc-0698-4d1c-9ee4-0644e900c85d",
            "Heterogeneous thread scheduling policy",
            2L, null, "Prefer performant processors", TweakCategory.CPU,
            "On hybrid CPUs, tells the scheduler to prefer performance cores for normal threads while plugged in. This can reduce latency and raise game frame rates on some hybrid systems. It raises power use and heat and has no effect on CPUs without performance and efficiency cores.",
            defaultConfig = "Automatic on most hybrid PCs", tags = listOf("cpu", "hybrid", "scheduler", "latency", "ac")),
        p("power.proc.hetero_short_prefer_p.ac", "Prefer performance cores for short-running threads (plugged in)",
            "Set the Heterogeneous short running thread scheduling policy to Prefer performant processors on AC power.",
            SUB_PROC, "Processor power management", "bae08b81-2d5e-4688-ad6a-13243356654b",
            "Heterogeneous short running thread scheduling policy",
            2L, null, "Prefer performant processors", TweakCategory.CPU,
            "On hybrid CPUs, tells the scheduler to place short-lived threads on performance cores while plugged in. This can speed up small bursts of work such as input handling and UI updates. It raises power use and only applies to hybrid CPUs.",
            defaultConfig = "Automatic on most hybrid PCs", tags = listOf("cpu", "hybrid", "scheduler", "latency", "ac")),
        p("power.proc.allow_throttle_off.ac", "Do not use processor throttle states (plugged in)",
            "Set Allow Throttle States to Off on AC power.",
            SUB_PROC, "Processor power management", "3b04d4fd-1cc7-4f23-ab1c-d1337819c4bb",
            "Allow Throttle States",
            0L, null, "Off", TweakCategory.CPU,
            "Stops Windows from using processor T-states (clock throttling states below the base frequency) while plugged in. Some CPUs do not expose T-states, and on those systems this setting does nothing. On CPUs that do, it can keep clocks more consistent at the cost of more heat and power.",
            risk = RiskLevel.MEDIUM, defaultConfig = "Automatic", tags = listOf("cpu", "throttle", "latency", "ac")),

        // ---- Sleep and away mode
        p("power.sleep.standby_states_off.ac", "Disable S1-S3 standby sleep states (plugged in)",
            "Set Allow Standby States to Off on AC power.",
            SUB_SLEEP, "Sleep", "abfc2519-3608-4c2a-94ea-171b0ed546ab", "Allow Standby States",
            0L, null, "Off", TweakCategory.POWER,
            "Prevents Windows from entering S1-S3 standby sleep while plugged in. The PC stays in the working S0 state instead of sleeping, which avoids sleep and resume transitions. It uses much more power and the PC may get warm in a closed laptop bag. Manual shutdown still works and battery behavior is unchanged.",
            risk = RiskLevel.MEDIUM, defaultConfig = "On", tags = listOf("sleep", "standby", "power", "ac")),
        p("power.sleep.away_mode_off.ac", "Turn off Away Mode (plugged in)",
            "Set Allow Away Mode Policy to No on AC power.",
            SUB_SLEEP, "Sleep", "25dfa149-5dd1-4736-b5ab-e8a37b5b8187", "Allow Away Mode Policy",
            0L, null, "No", TweakCategory.POWER,
            "Disables Away Mode, a legacy feature that lets media-center style apps keep the PC running while turning off audio and video. Normal sleep and wake keep working. Most PCs do not use Away Mode, so the change is small and easy to revert.",
            defaultConfig = "Yes on AC power", tags = listOf("sleep", "away-mode", "power", "ac")),

        // ---- Storage link power management
        p("power.disk.ahci_active.ac", "Disable AHCI link power management (plugged in)",
            "Set AHCI Link Power Management - HIPM/DIPM to Active on AC power.",
            SUB_DISK, "Hard disk", "0b2d69d7-a2a1-449c-9680-f91c70521c60", "AHCI Link Power Management - HIPM/DIPM",
            0L, null, "Active", TweakCategory.STORAGE,
            "Keeps SATA AHCI links in the Active state instead of entering HIPM or DIPM low-power states while plugged in. This can reduce command latency and stutter on some SATA SSDs and hard disks. It uses slightly more power; NVMe drives are not affected.",
            defaultConfig = "HIPM on many plans", tags = listOf("disk", "sata", "ahci", "latency", "ac")),
        p("power.disk.ahci_active.dc", "Disable AHCI link power management (on battery)",
            "Set AHCI Link Power Management - HIPM/DIPM to Active on battery power.",
            SUB_DISK, "Hard disk", "0b2d69d7-a2a1-449c-9680-f91c70521c60", "AHCI Link Power Management - HIPM/DIPM",
            null, 0L, "Active", TweakCategory.STORAGE,
            "Keeps SATA AHCI links in the Active state instead of entering low-power states while on battery. This can reduce storage latency and stutter on some laptops at the cost of battery life. AC behavior is unchanged and NVMe drives are not affected.",
            risk = RiskLevel.MEDIUM, defaultConfig = "HIPM on many plans", tags = listOf("disk", "sata", "ahci", "latency", "battery")),
        p("power.disk.ahci_adaptive_off.ac", "Disable AHCI adaptive link power management (plugged in)",
            "Set AHCI Link Power Management - Adaptive to 0 on AC power.",
            SUB_DISK, "Hard disk", "dab60367-53fe-4fbc-825e-521d069d2456", "AHCI Link Power Management - Adaptive",
            0L, null, "0 ms", TweakCategory.STORAGE,
            "Sets the adaptive AHCI link power management timeout to 0 milliseconds, so the controller does not enter adaptive low-power states while plugged in. This can reduce storage latency on some SATA systems. It uses slightly more power and has no effect on NVMe drives.",
            defaultConfig = "100 ms on many plans", tags = listOf("disk", "sata", "ahci", "latency", "ac")),
        p("power.disk.nvme_idle_primary_60s.ac", "Keep the primary NVMe SSD active longer (plugged in)",
            "Set the Primary NVMe Idle Timeout to 60000 milliseconds on AC power.",
            SUB_DISK, "Hard disk", "d639518a-e56d-4345-8af2-b9f32fb26109", "Primary NVMe Idle Timeout",
            60000L, null, "60 s", TweakCategory.STORAGE,
            "Makes the primary NVMe SSD wait up to 60 seconds idle before it can enter a low-power state while plugged in. This can remove wake delays for short reads on some drives. It uses slightly more power and depends on the SSD firmware supporting the setting.",
            defaultConfig = "200 ms on many plans", tags = listOf("disk", "nvme", "ssd", "latency", "ac")),
        p("power.disk.nvme_noppme_off.ac", "Disable NVMe NOPPME power management (plugged in)",
            "Set NVMe NOPPME to Off on AC power.",
            SUB_DISK, "Hard disk", "fc7372b6-ab2d-43ee-8797-15e9841f2cca", "NVMe NOPPME",
            0L, null, "Off", TweakCategory.STORAGE,
            "Turns off NVMe NOPPME power management while plugged in, so the SSD uses the latency settings requested by the driver instead of the NOPPME hint. It can reduce NVMe access latency on some systems at the cost of more power. It depends on drive firmware support.",
            defaultConfig = "On on many plans", tags = listOf("disk", "nvme", "ssd", "latency", "ac")),
        p("power.disk.nvme_latency_primary_0.ac", "Set NVMe primary latency tolerance to 0 (plugged in)",
            "Set the Primary NVMe Power State Transition Latency Tolerance to 0 on AC power.",
            SUB_DISK, "Hard disk", "fc95af4d-40e7-4b6d-835a-56d131dbc80e", "Primary NVMe Power State Transition Latency Tolerance",
            0L, null, "0 ms", TweakCategory.STORAGE,
            "Allows 0 milliseconds of extra latency for NVMe power state transitions while plugged in, which tells Windows to prefer the lowest-latency SSD state. It can improve storage responsiveness on some NVMe drives at the cost of more power. It depends on drive firmware support.",
            defaultConfig = "15 ms on many plans", tags = listOf("disk", "nvme", "ssd", "latency", "ac")),
        p("power.disk.nvme_latency_secondary_0.ac", "Set NVMe secondary latency tolerance to 0 (plugged in)",
            "Set the Secondary NVMe Power State Transition Latency Tolerance to 0 on AC power.",
            SUB_DISK, "Hard disk", "dbc9e238-6de9-49e3-92cd-8c2b4946b472", "Secondary NVMe Power State Transition Latency Tolerance",
            0L, null, "0 ms", TweakCategory.STORAGE,
            "Allows 0 milliseconds of extra latency for secondary NVMe power state transitions while plugged in. It can reduce latency on a second NVMe drive at the cost of more power. Systems with one NVMe drive are not affected.",
            defaultConfig = "100 ms on many plans", tags = listOf("disk", "nvme", "ssd", "latency", "ac")),

        // ---- USB 3 link power management
        p("power.usb.usb3_lpm_off.ac", "Disable USB 3 link power management (plugged in)",
            "Set USB 3 Link Power Management to Off on AC power.",
            SUB_USB, "USB settings", "d4e98f31-5ffe-4ce1-be31-1b38b384c009", "USB 3 Link Power Mangement",
            0L, null, "Off", TweakCategory.INPUT_LATENCY,
            "Stops USB 3 controllers from entering low-power link states while plugged in. This can reduce latency and dropouts for USB 3 devices such as audio interfaces, external SSDs and hubs. It uses more power and does not affect USB 2 devices.",
            defaultConfig = "Moderate power savings on many plans", tags = listOf("usb", "latency", "power", "ac")),
        p("power.usb.usb3_lpm_off.dc", "Disable USB 3 link power management (on battery)",
            "Set USB 3 Link Power Management to Off on battery power.",
            SUB_USB, "USB settings", "d4e98f31-5ffe-4ce1-be31-1b38b384c009", "USB 3 Link Power Mangement",
            null, 0L, "Off", TweakCategory.INPUT_LATENCY,
            "Stops USB 3 controllers from entering low-power link states while on battery. This can reduce latency and dropouts for USB 3 devices at the cost of battery life. AC behavior is unchanged and USB 2 devices are not affected.",
            risk = RiskLevel.MEDIUM, defaultConfig = "Moderate power savings on many plans", tags = listOf("usb", "latency", "power", "battery")),

        // ---- Idle resiliency and interrupt steering
        p("power.resiliency.deep_sleep_off.ac", "Disable deep sleep states (plugged in)",
            "Set Deep Sleep Enabled/Disabled to Deep Sleep Disabled on AC power.",
            SUB_RESILIENCY, "Idle Resiliency", "d502f7ee-1dc7-4efd-a55d-f04b6f5c0545", "Deep Sleep Enabled/Disabled",
            0L, null, "Deep Sleep Disabled", TweakCategory.POWER,
            "Disables deep sleep idle states on hardware that supports the Windows Idle Resiliency policy while plugged in. It can shorten wake latency for background work at the cost of more idle power. It has no effect on hardware that does not expose this setting.",
            risk = RiskLevel.MEDIUM, defaultConfig = "Deep Sleep Enabled", tags = listOf("sleep", "latency", "power", "ac")),
        p("power.resiliency.io_coalescing_0.ac", "Disable I/O coalescing timeout (plugged in, experimental)",
            "Set the IO coalescing time-out to 0 on AC power.",
            SUB_RESILIENCY, "Idle Resiliency", "c36f0eb4-2988-4a70-8eee-0884fc2c2433", "IO coalescing time-out",
            0L, null, "0 ms", TweakCategory.WINDOWS_PERFORMANCE,
            "Sets the I/O coalescing timeout to 0 milliseconds while plugged in, which disables batching of I/O completion interrupts on hardware that supports this policy. It can reduce I/O completion latency at the cost of more interrupts and power. The effect is experimental and hardware dependent.",
            risk = RiskLevel.EXPERIMENTAL, defaultConfig = "50 ms on many plans", tags = listOf("io", "latency", "experimental", "ac")),
        p("power.interrupt.steering_unparked.ac", "Steer device interrupts to any unparked processor (plugged in, experimental)",
            "Set Interrupt Steering Mode to Any unparked processor on AC power.",
            SUB_INTERRUPT, "Interrupt Steering Settings", "2bfc24f9-5ea2-4801-8213-3dbae01aa39d", "Interrupt Steering Mode",
            3L, null, "Any unparked processor", TweakCategory.INPUT_LATENCY,
            "Changes how Windows routes hardware interrupts while plugged in, from the default policy to any unparked processor. On some systems this can lower interrupt latency; on others it can conflict with vendor tuning. It requires a restart to fully apply.",
            risk = RiskLevel.EXPERIMENTAL, impact = ImpactLevel.LOW, defaultConfig = "Default", tags = listOf("interrupt", "latency", "experimental", "ac")),

        // ---- Power buttons
        p("power.button.sleep_do_nothing.ac", "Make the sleep button do nothing (plugged in)",
            "Set Sleep button action to Do nothing on AC power.",
            SUB_BUTTONS, "Power buttons and lid", "96996bc0-ad50-47ec-923b-6f41874dd9eb", "Sleep button action",
            0L, null, "Do nothing", TweakCategory.POWER,
            "Makes a short press of the dedicated sleep button do nothing while plugged in, which prevents accidental sleep during downloads or games. The PC can still be put to sleep from the Start menu. Battery behavior is unchanged.",
            defaultConfig = "Sleep on most PCs", tags = listOf("power", "button", "sleep", "ac")),
        p("power.button.start_menu_shutdown.ac", "Make the Start menu power button shut down (plugged in)",
            "Set the Start menu power button action to Shut down on AC power.",
            SUB_BUTTONS, "Power buttons and lid", "a7066653-8d6c-40a8-910e-a1f54b84c7e5", "Start menu power button",
            2L, null, "Shut down", TweakCategory.POWER,
            "Makes the power button in the Start menu shut Windows down instead of putting the PC to sleep while plugged in. This avoids leaving a desktop or media PC asleep by mistake. Battery behavior is unchanged; revert restores the previous action.",
            defaultConfig = "Sleep on most PCs", tags = listOf("power", "button", "shutdown", "ac")),

        // ---- Display and device idle policy
        p("power.display.advanced_color_quality.dc", "Prefer advanced color visual quality on battery",
            "Set Advanced Colour quality bias to visual quality on battery power.",
            SUB_DISPLAY, "Display", "684c3e69-a4f7-4014-8754-d45179a56167", "Advanced Colour quality bias",
            null, 1L, "Advanced Colour visual quality bias", TweakCategory.DISPLAY,
            "Tells Windows to favour visual quality over power saving for advanced color output while on battery. This can keep HDR and wide-color content looking as intended. It may use slightly more battery power; AC behavior is unchanged.",
            defaultConfig = "Power saving bias on battery", tags = listOf("display", "hdr", "color", "battery")),
        p("power.device.idle_performance.dc", "Keep devices in performance idle state on battery",
            "Set Device idle policy to Performance on battery power.",
            SUB_NONE, "Power settings without a subgroup", "4faab71a-92e5-4726-b531-224559672d19", "Device idle policy",
            null, 0L, "Performance", TweakCategory.POWER,
            "Tells Windows to keep hardware devices in their performance idle state while on battery instead of letting them enter deeper power-saving states. This can reduce device wake latency on some laptops at the cost of battery life. AC behavior is unchanged.",
            risk = RiskLevel.MEDIUM, defaultConfig = "Power savings on battery", tags = listOf("device", "idle", "latency", "battery")),
    )
}
