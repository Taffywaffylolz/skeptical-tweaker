package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.TweakCategory.AUDIO
import com.skeptical.models.TweakCategory.GAMING_PERFORMANCE
import com.skeptical.models.TweakCategory.INPUT_LATENCY
import com.skeptical.models.TweakCategory.KEYBOARD
import com.skeptical.models.TweakCategory.MOUSE
import com.skeptical.tweaks.RegDsl.dword
import com.skeptical.tweaks.RegDsl.sz

internal object RegistryTweaksGaming {
    private const val GAME_BAR = """Software\Microsoft\GameBar"""
    private const val GAME_CONFIG = """System\GameConfigStore"""
    private const val GAME_DVR = """Software\Microsoft\Windows\CurrentVersion\GameDVR"""
    private const val GAMES_TASK = """SOFTWARE\Microsoft\Windows NT\CurrentVersion\Multimedia\SystemProfile\Tasks\Games"""
    private const val MOUSE_KEY = """Control Panel\Mouse"""

    fun tweaks() = listOf(
        dword("reg.gaming.game_mode_on", "Turn on Windows Game Mode",
            "Set GameBar AutoGameModeEnabled to 1.",
            GAMING_PERFORMANCE, "HKCU", GAME_BAR, "AutoGameModeEnabled", 1, 0, RiskLevel.SAFE, false,
            "Enables Windows Game Mode for the current user. Game Mode prevents Windows Update from installing driver updates while a game runs and gives game processes a small scheduling preference. The benefit varies by game and is often small. It does not disable Game DVR or Game Bar.",
            recommended = true, impact = ImpactLevel.LOW, tags = listOf("gaming", "game-mode")),
        dword("reg.gaming.game_dvr_policy_off", "Disable Game DVR background recording by policy",
            "Set the GameDVR policy AllowGameDVR to 0.",
            GAMING_PERFORMANCE, "HKLM", """SOFTWARE\Policies\Microsoft\Windows\GameDVR""", "AllowGameDVR", 0, null, RiskLevel.LOW, true,
            "Turns off Game DVR capture for all users through policy. Game Bar recording and the background capture buffer are disabled, which can reduce GPU and disk overhead in some games. Screenshot shortcuts from Game Bar also stop working. Xbox Game Bar itself can still open unless its app or service is disabled." + " Revert removes the policy.",
            recommended = true, impact = ImpactLevel.LOW, tags = listOf("gaming", "game-dvr", "capture", "policy")),
        dword("reg.gaming.game_dvr_off", "Disable Game DVR for this user",
            "Set GameConfigStore GameDVR_Enabled to 0.",
            GAMING_PERFORMANCE, "HKCU", GAME_CONFIG, "GameDVR_Enabled", 0, 1, RiskLevel.LOW, false,
            "Turns off Game DVR for the current user. Background game capture stops, which can slightly reduce GPU load and remove the capture indicator. Game Bar screenshots and recording stop working. Revert re-enables Game DVR for this user.",
            recommended = true, impact = ImpactLevel.LOW, tags = listOf("gaming", "game-dvr", "capture")),
        dword("reg.gaming.app_capture_off", "Turn off app capture (background recording)",
            "Set GameDVR AppCaptureEnabled to 0.",
            GAMING_PERFORMANCE, "HKCU", GAME_DVR, "AppCaptureEnabled", 0, 1, RiskLevel.LOW, false,
            "Disables the background app-capture path used by Game Bar. This is one of the switches behind Game DVR and reduces capture overhead. Manual recording may also be unavailable until reverted.",
            impact = ImpactLevel.LOW, tags = listOf("gaming", "game-dvr", "capture")),
        dword("reg.gaming.historical_capture_off", "Turn off historical game capture",
            "Set GameDVR HistoricalCaptureEnabled to 0.",
            GAMING_PERFORMANCE, "HKCU", GAME_DVR, "HistoricalCaptureEnabled", 0, 1, RiskLevel.LOW, false,
            "Stops Game DVR from keeping a rolling buffer of recent gameplay for 'record what happened'. The buffer uses GPU encoding and disk writes, so disabling it can free resources; the effect depends on whether Game DVR was active.",
            impact = ImpactLevel.LOW, tags = listOf("gaming", "game-dvr", "capture")),
        dword("reg.gaming.game_bar_startup_panel_off", "Hide the Game Bar startup panel",
            "Set GameBar ShowStartupPanel to 0.",
            GAMING_PERFORMANCE, "HKCU", GAME_BAR, "ShowStartupPanel", 0, 1, RiskLevel.SAFE, false,
            "Stops the Xbox Game Bar welcome panel from appearing the first time it opens. It does not disable Game Bar itself.",
            impact = ImpactLevel.NONE, tags = listOf("gaming", "game-bar", "ui")),
        dword("reg.gaming.mmcss_priority", "Raise the MMCSS Games task priority",
            "Set SystemProfile\\Tasks\\Games Priority to 6.",
            GAMING_PERFORMANCE, "HKLM", GAMES_TASK, "Priority", 6, 2, RiskLevel.LOW, true,
            "Raises the base priority of the MMCSS 'Games' task class from 2 to 6. Games that register with MMCSS can receive a higher CPU priority. This can help frame pacing when background tasks compete for CPU time, but it can also starve background audio or recording tools. The effect is workload-dependent.",
            requirements = listOf("Administrator privileges", "Restart Windows"),
            impact = ImpactLevel.LOW, tags = listOf("gaming", "mmcss", "cpu", "priority")),
        sz("reg.gaming.mmcss_sched_category", "Set MMCSS Games scheduling category to High",
            "Set SystemProfile\\Tasks\\Games Scheduling Category to High.",
            GAMING_PERFORMANCE, "HKLM", GAMES_TASK, "Scheduling Category", "High", "Medium", RiskLevel.LOW, true,
            "Sets the scheduling category for the MMCSS 'Games' task class. The value is a string: High or Medium. Apply sets High; revert restores Medium (Windows default). High gives MMCSS-registered games a higher scheduling class, which may smooth frame times when other work runs. It does not increase raw FPS and can delay background tasks.",
            requirements = listOf("Administrator privileges", "Restart Windows"),
            impact = ImpactLevel.LOW, tags = listOf("gaming", "mmcss", "scheduler")),
        sz("reg.gaming.mmcss_sfio_priority", "Set MMCSS Games SFIO priority to High",
            "Set SystemProfile\\Tasks\\Games SFIO Priority to High.",
            GAMING_PERFORMANCE, "HKLM", GAMES_TASK, "SFIO Priority", "High", "Normal", RiskLevel.LOW, true,
            "Sets the SFIO priority for the MMCSS 'Games' task class. Apply sets High; revert restores Normal (Windows default). This can give MMCSS-registered games more consistent I/O scheduling while they run. It may delay disk access for background programs during gameplay.",
            requirements = listOf("Administrator privileges", "Restart Windows"),
            impact = ImpactLevel.LOW, tags = listOf("gaming", "mmcss", "io")),
        dword("reg.gaming.fse_behavior_off", "Disable fullscreen optimizations for all apps (advanced)",
            "Set GameConfigStore GameDVR_FSEBehaviorMode to 2.",
            GAMING_PERFORMANCE, "HKCU", GAME_CONFIG, "GameDVR_FSEBehaviorMode", 2, 0, RiskLevel.MEDIUM, false,
            "Asks Windows to prefer legacy exclusive fullscreen behaviour for apps instead of fullscreen optimizations. Use this only if per-game disabling does not work. Some games may show slower alt-tab, black screens or rendering glitches. This value is known from Windows 10 and may be ignored by newer builds; the per-game tweak is safer. Revert sets the mode back to 0 (Windows decides).",
            impact = ImpactLevel.LOW, tags = listOf("gaming", "fullscreen", "fso")),
        dword("reg.gaming.fse_honor_user", "Honor user fullscreen optimization choices",
            "Set GameConfigStore GameDVR_HonorUserFSEBehaviorMode to 1.",
            GAMING_PERFORMANCE, "HKCU", GAME_CONFIG, "GameDVR_HonorUserFSEBehaviorMode", 1, 0, RiskLevel.LOW, false,
            "Makes Windows honor the per-app fullscreen optimization flags in the compatibility database instead of overriding them globally. This complements the per-game fullscreen tweaks. Revert restores the Windows default (0).",
            impact = ImpactLevel.LOW, tags = listOf("gaming", "fullscreen", "fso")),

        // ---- Input devices
        sz("reg.input.mouse_accel_off_speed", "Disable mouse acceleration (MouseSpeed)",
            "Set Control Panel\\Mouse MouseSpeed to \"0\".",
            MOUSE, "HKCU", MOUSE_KEY, "MouseSpeed", "0", "1", RiskLevel.LOW, false,
            "Turns off the 'Enhance pointer precision' acceleration curve for the current user. Mouse movement becomes 1:1 with the sensor, which most competitive players prefer for consistent aim. Windows applies this immediately after the mouse settings are reopened or you sign out. Revert restores acceleration.",
            recommended = true, impact = ImpactLevel.LOW, tags = listOf("mouse", "gaming", "acceleration", "input")),
        sz("reg.input.mouse_threshold1_off", "Set mouse acceleration threshold 1 to zero",
            "Set Control Panel\\Mouse MouseThreshold1 to \"0\".",
            MOUSE, "HKCU", MOUSE_KEY, "MouseThreshold1", "0", "6", RiskLevel.LOW, false,
            "Part of disabling Windows pointer acceleration. With MouseSpeed, MouseThreshold1 and MouseThreshold2 set to 0, Windows no longer applies the acceleration curve. Revert restores the default threshold (6).",
            impact = ImpactLevel.LOW, tags = listOf("mouse", "gaming", "acceleration", "input")),
        sz("reg.input.mouse_threshold2_off", "Set mouse acceleration threshold 2 to zero",
            "Set Control Panel\\Mouse MouseThreshold2 to \"0\".",
            MOUSE, "HKCU", MOUSE_KEY, "MouseThreshold2", "0", "10", RiskLevel.LOW, false,
            "Part of disabling Windows pointer acceleration. Revert restores the default threshold (10).",
            impact = ImpactLevel.LOW, tags = listOf("mouse", "gaming", "acceleration", "input")),
        sz("reg.input.keyboard_delay_zero", "Set keyboard repeat delay to minimum",
            "Set Control Panel\\Keyboard KeyboardDelay to \"0\".",
            KEYBOARD, "HKCU", """Control Panel\Keyboard""", "KeyboardDelay", "0", "1", RiskLevel.SAFE, false,
            "Makes the keyboard start repeating almost immediately when a key is held down. This affects typing and in-game key repeat. It does not change key scan rate or hardware latency.",
            impact = ImpactLevel.NONE, tags = listOf("keyboard", "repeat", "input")),
        sz("reg.input.sticky_keys_shortcut_off", "Disable the Sticky Keys shortcut",
            "Set Accessibility\\StickyKeys Flags to \"506\".",
            KEYBOARD, "HKCU", """Control Panel\Accessibility\StickyKeys""", "Flags", "506", "510", RiskLevel.SAFE, false,
            "Stops pressing Shift five times from opening the Sticky Keys prompt. This prevents accidental pop-ups during games. Sticky Keys can still be enabled from Settings. Revert restores the shortcut flag (510).",
            impact = ImpactLevel.NONE, tags = listOf("keyboard", "accessibility", "gaming", "shortcut")),
        sz("reg.input.toggle_keys_shortcut_off", "Disable the Toggle Keys shortcut",
            "Set Accessibility\\ToggleKeys Flags to \"58\".",
            KEYBOARD, "HKCU", """Control Panel\Accessibility\ToggleKeys""", "Flags", "58", "62", RiskLevel.SAFE, false,
            "Stops holding Num Lock for five seconds from enabling Toggle Keys tones. Prevents accidental sounds during games.",
            impact = ImpactLevel.NONE, tags = listOf("keyboard", "accessibility", "gaming")),
        sz("reg.input.filter_keys_shortcut_off", "Disable the Filter Keys shortcut",
            "Set Accessibility\\FilterKeys Flags to \"122\".",
            KEYBOARD, "HKCU", """Control Panel\Accessibility\FilterKeys""", "Flags", "122", "126", RiskLevel.SAFE, false,
            "Stops holding the right Shift key for eight seconds from enabling Filter Keys, which ignores brief or repeated keystrokes. Prevents accidental missed inputs in games.",
            impact = ImpactLevel.NONE, tags = listOf("keyboard", "accessibility", "gaming")),
        dword("reg.input.foreground_lock_timeout_zero", "Reduce foreground lock timeout",
            "Set Control Panel\\Desktop ForegroundLockTimeout to 0.",
            INPUT_LATENCY, "HKCU", """Control Panel\Desktop""", "ForegroundLockTimeout", 0, 200000, RiskLevel.LOW, false,
            "Allows applications to take the foreground more readily instead of waiting for the previous foreground window to release the lock. This can make alt-tabbing back into a game or launcher faster, but it also makes focus-stealing by background apps easier. Revert restores 200000 ms.",
            impact = ImpactLevel.LOW, tags = listOf("input", "focus", "alt-tab")),

        // ---- Audio
        dword("reg.audio.no_ducking", "Disable audio ducking during calls",
            "Set Multimedia\\Audio UserDuckingPreference to 3.",
            AUDIO, "HKCU", """Software\Microsoft\Multimedia\Audio""", "UserDuckingPreference", 3, 0, RiskLevel.SAFE, false,
            "Stops Windows from reducing the volume of other sounds (for example game audio) when a communications app is active. Apply sets 'Do nothing' (3). Useful if voice chat or a call makes music and game sound drop. Revert restores the default ducking preference.",
            impact = ImpactLevel.NONE, tags = listOf("audio", "ducking", "gaming")),
    )
}
