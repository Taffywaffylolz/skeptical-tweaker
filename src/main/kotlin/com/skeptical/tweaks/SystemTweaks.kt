package com.skeptical.tweaks

import com.skeptical.models.BcdSpec
import com.skeptical.models.FsutilSpec
import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

/** Boot configuration (BCD) and NTFS (fsutil) tweaks. Both are real Windows management tools. */
object SystemTweaks {
    fun tweaks(): List<Tweak> = listOf(
        Tweak(
            id = "bcd.bootmenu_legacy",
            name = "Use the legacy boot menu",
            description = "Set the boot manager menu policy to Legacy.",
            category = TweakCategory.WINDOWS_INTERFACE,
            explanation = "Switches the pre-boot menu from the modern Windows 10/11 boot menu to the classic text-style boot menu. On some systems the legacy menu appears faster and works with older keyboards or remote consoles. Windows 11 still supports it, but the menu looks older and lacks some modern options.",
            benefits = listOf("Classic boot menu appears with fewer graphics", "Can help on systems where the modern boot menu is slow or unresponsive"),
            requirements = listOf("Administrator privileges", "UEFI or BIOS boot entry for the current Windows installation"),
            risk = RiskLevel.LOW, requiresAdmin = true,
            spec = BcdSpec("bootmenupolicy", "Legacy"), source = TweakSource.BCD,
            impact = ImpactLevel.NONE, recommended = false,
            defaultConfig = "Standard (modern boot menu)", tags = listOf("bcd", "boot", "bootmgr", "menu"),
        ),
        Tweak(
            id = "bcd.disabledynamictick",
            name = "Disable dynamic timer tick coalescing",
            description = "Set disabledynamictick to Yes in the boot configuration.",
            category = TweakCategory.INPUT_LATENCY,
            explanation = "Stops Windows from coalescing timer interrupts when the CPU is idle. This is an experimental tweak: it can make timer behaviour more consistent for some latency-sensitive workloads, but it prevents the CPU from using deeper idle states and increases power use and heat. It may also conflict with Hyper-V/VBS. Most systems see no measurable benefit; use only for testing and revert if stability or battery life changes.",
            benefits = listOf("Removes dynamic tick coalescing", "Can change timer jitter on some hardware (experimental)"),
            requirements = listOf("Administrator privileges", "Restart required", "May conflict with virtualization-based security / Hyper-V"),
            risk = RiskLevel.EXPERIMENTAL, requiresAdmin = true,
            spec = BcdSpec("disabledynamictick", "Yes"), source = TweakSource.BCD,
            impact = ImpactLevel.LOW, recommended = false,
            defaultConfig = "No (dynamic ticks enabled)", tags = listOf("bcd", "timer", "latency", "experimental"),
        ),
        Tweak(
            id = "bcd.tscsyncpolicy_enhanced",
            name = "Set TSC sync policy to Enhanced",
            description = "Set tscsyncpolicy to Enhanced in the boot configuration.",
            category = TweakCategory.CPU,
            explanation = "Selects the Enhanced synchronization policy for the CPU timestamp counter across processor cores. On some systems this keeps core timestamps more tightly aligned. It is experimental and hardware-dependent; on others it makes no difference or can cause timing instability with certain firmware. Revert restores the Windows default policy.",
            benefits = listOf("Tighter TSC synchronization on supported hardware (experimental)", "Reversible boot setting"),
            requirements = listOf("Administrator privileges", "Restart required"),
            risk = RiskLevel.EXPERIMENTAL, requiresAdmin = true,
            spec = BcdSpec("tscsyncpolicy", "Enhanced"), source = TweakSource.BCD,
            impact = ImpactLevel.LOW, recommended = false,
            defaultConfig = "Default", tags = listOf("bcd", "cpu", "tsc", "experimental"),
        ),
        Tweak(
            id = "bcd.useplatformtick",
            name = "Use the platform clock source for timers (experimental)",
            description = "Set useplatformtick to Yes in the boot configuration.",
            category = TweakCategory.INPUT_LATENCY,
            explanation = "Forces Windows to use the platform clock source for timer interrupts instead of the default timer behaviour. This is an experimental option intended for latency testing on some hardware. On many systems it changes nothing; on others it can cause timer drift, audio crackles or instability, and it may conflict with virtualization-based security. Revert restores the Windows default.",
            benefits = listOf("Changes the boot timer clock source (experimental)", "Easy to revert from the boot configuration"),
            requirements = listOf("Administrator privileges", "Restart required", "May conflict with Hyper-V / VBS"),
            risk = RiskLevel.EXPERIMENTAL, requiresAdmin = true,
            spec = BcdSpec("useplatformtick", "Yes"), source = TweakSource.BCD,
            impact = ImpactLevel.LOW, recommended = false,
            defaultConfig = "No", tags = listOf("bcd", "timer", "latency", "experimental"),
        ),
        Tweak(
            id = "fsutil.disable_last_access",
            name = "Disable NTFS last access timestamp updates",
            description = "Set the fsutil disablelastaccess behaviour to 1.",
            category = TweakCategory.STORAGE,
            explanation = "Stops NTFS from updating the last-access time each time a file is read. This removes a small write operation from file reads, which can slightly reduce disk activity on hard drives and systems with many files. Some backup and indexing tools use last-access times and may behave differently. Last-write times are not affected. Revert restores the previous fsutil setting.",
            benefits = listOf("Avoids writing a timestamp on every file read", "Slightly reduces background disk writes on HDDs"),
            requirements = listOf("Administrator privileges", "NTFS volumes"),
            risk = RiskLevel.LOW, requiresAdmin = true,
            spec = FsutilSpec("disablelastaccess", "1"), source = TweakSource.FSUTIL,
            impact = ImpactLevel.LOW, recommended = false,
            defaultConfig = "User managed (Windows default)", tags = listOf("ntfs", "storage", "fsutil", "timestamps"),
        ),
        Tweak(
            id = "fsutil.trim_enabled",
            name = "Ensure TRIM is enabled for SSDs",
            description = "Set the fsutil DisableDeleteNotify behaviour to 0 so TRIM is enabled.",
            category = TweakCategory.SSD,
            explanation = "TRIM tells an SSD which blocks no longer contain data so it can erase them in advance and keep write speed consistent. The value 0 means TRIM is enabled, 1 means it is disabled. On a correctly configured SSD this is already 0 and the tweak shows as applied. Setting it to 0 only fixes a system where TRIM was turned off. Revert sets the previous value, which may re-disable TRIM.",
            benefits = listOf("Keeps SSD write performance consistent over time", "Ensures Windows sends TRIM commands to SSDs"),
            requirements = listOf("Administrator privileges", "NTFS volume on a TRIM-capable SSD"),
            risk = RiskLevel.LOW, requiresAdmin = true,
            spec = FsutilSpec("DisableDeleteNotify", "0"), source = TweakSource.FSUTIL,
            impact = ImpactLevel.LOW, recommended = true,
            defaultConfig = "0 (TRIM enabled)", tags = listOf("ssd", "trim", "fsutil", "storage"),
        ),
    )
}
