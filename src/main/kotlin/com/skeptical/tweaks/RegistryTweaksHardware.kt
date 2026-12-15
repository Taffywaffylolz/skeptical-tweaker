package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.TweakCategory.GPU
import com.skeptical.tweaks.RegDsl.dword

internal object RegistryTweaksHardware {
    private const val GRAPHICS = """SYSTEM\CurrentControlSet\Control\GraphicsDrivers"""

    fun tweaks() = listOf(
        dword("reg.gpu.hags_on", "Enable Hardware-Accelerated GPU Scheduling",
            "Set GraphicsDrivers HwSchMode to 2.",
            GPU, "HKLM", GRAPHICS, "HwSchMode", 2, 1, RiskLevel.MEDIUM, true,
            "Enables Hardware-Accelerated GPU Scheduling on Windows 10 2004+ and Windows 11. The GPU manages its own video memory scheduling instead of leaving all scheduling to the CPU. On supported GPUs and drivers this can reduce latency slightly or improve frame pacing in some workloads; on others there is no measurable difference, and some older drivers become unstable. Requires a restart. Revert sets the value to 1 (disabled) and requires a restart.",
            recommended = false, impact = ImpactLevel.LOW,
            requirements = listOf("Administrator privileges", "Windows 10 version 2004 or newer / Windows 11", "Supported GPU and driver", "Restart required"),
            benefits = listOf("Lets the GPU schedule its own VRAM work", "May reduce latency on supported hardware; not guaranteed"),
            tags = listOf("gpu", "hags", "scheduling", "display")),
        dword("reg.gpu.tdr_delay_10", "Increase GPU timeout detection delay to 10 seconds",
            "Set GraphicsDrivers TdrDelay to 10 seconds.",
            GPU, "HKLM", GRAPHICS, "TdrDelay", 10, 2, RiskLevel.MEDIUM, true,
            "Timeout Detection and Recovery (TDR) resets the graphics driver when the GPU does not respond for 2 seconds by default. Raising the delay to 10 seconds gives long compute, shader compilation or heavy game loads more time before Windows resets the driver. It can prevent 'display driver stopped responding' errors, but a truly hung GPU takes longer to recover and the screen may freeze longer. Requires a restart.",
            recommended = false, impact = ImpactLevel.LOW,
            requirements = listOf("Administrator privileges", "Restart required", "Applies to all WDDM graphics drivers"),
            benefits = listOf("Reduces false driver-reset errors during long GPU workloads", "Useful for heavy compute, shader compilation and modded games"),
            tags = listOf("gpu", "tdr", "nvidia", "amd", "intel", "driver")),
        dword("reg.gpu.tdr_ddi_delay_10", "Increase GPU DDI timeout delay to 10 seconds",
            "Set GraphicsDrivers TdrDdiDelay to 10 seconds.",
            GPU, "HKLM", GRAPHICS, "TdrDdiDelay", 10, 5, RiskLevel.MEDIUM, true,
            "Sets how long the display driver interface waits before declaring a timeout. Raising it from 5 to 10 seconds gives drivers more time for long-running calls and can reduce TDR events on some systems. It can delay recovery from a real driver hang. Requires a restart.",
            requirements = listOf("Administrator privileges", "Restart required"),
            impact = ImpactLevel.LOW, tags = listOf("gpu", "tdr", "driver")),
    )
}
