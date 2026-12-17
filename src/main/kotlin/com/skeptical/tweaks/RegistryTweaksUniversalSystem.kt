package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory

/**
 * Universal Windows settings that are not in the older curated groups: extra remote desktop,
 * printing, update, OneDrive and Office policies, plus per-user Explorer, input and
 * notification settings. Every entry targets a standard Windows 10/11 registry value.
 */
object RegistryTweaksUniversalSystem {
    private const val TERMINAL = """SOFTWARE\Policies\Microsoft\Windows NT\Terminal Services"""
    private const val PRINTERS = """SOFTWARE\Policies\Microsoft\Windows NT\Printers"""
    private const val WU = """SOFTWARE\Policies\Microsoft\Windows\WindowsUpdate"""
    private const val UX = """SOFTWARE\Microsoft\WindowsUpdate\UX\Settings"""
    private const val ONEDRIVE = """SOFTWARE\Policies\Microsoft\OneDrive"""
    private const val OFFICE = """SOFTWARE\Policies\Microsoft\Office\16.0\Common"""
    private const val EXPLORER_POL = """SOFTWARE\Policies\Microsoft\Windows\Explorer"""
    private const val SYSTEM_POL = """SOFTWARE\Policies\Microsoft\Windows\System"""
    private const val ADV = """Software\Microsoft\Windows\CurrentVersion\Explorer\Advanced"""
    private const val PRIVACY_APP = """SOFTWARE\Policies\Microsoft\Windows\AppCompat"""

    private fun dword(
        id: String, name: String, desc: String, category: TweakCategory, hive: String, key: String, value: String,
        on: Long, off: Long?, risk: RiskLevel = RiskLevel.LOW, admin: Boolean = true, recommended: Boolean = false,
        note: String = "", impact: ImpactLevel = ImpactLevel.NONE, tags: List<String> = listOf("policy"),
    ): Tweak {
        val scope = if (hive == "HKLM") "every user on this PC" else "the current user"
        return RegDsl.dword(
            id = "reg.univ.sys.$id", name = name,
            description = "$desc Writes $value = $on under $hive\\$key.",
            category = category, hive = hive, key = key, value = value, on = on, off = off,
            risk = risk, admin = admin,
            explanation = "$desc This changes the documented Windows setting $value for $scope. " +
                "${if (note.isNotBlank()) "$note " else ""}Skeptical writes the value with the registry API and reads it back to verify it. " +
                "Revert restores the previous value, or removes it when it was not set before applying. Some settings apply after you sign out or restart.",
            recommended = recommended, impact = impact, windows = "Windows 10 / 11", tags = tags + "registry",
        )
    }

    private fun text(
        id: String, name: String, desc: String, category: TweakCategory, hive: String, key: String, value: String,
        on: String, off: String?, risk: RiskLevel = RiskLevel.SAFE, admin: Boolean = false,
        note: String = "", tags: List<String> = listOf("registry"),
    ): Tweak {
        val scope = if (hive == "HKLM") "every user on this PC" else "the current user"
        return RegDsl.sz(
            id = "reg.univ.sys.$id", name = name,
            description = "$desc Writes $value = \"$on\" under $hive\\$key.",
            category = category, hive = hive, key = key, value = value, on = on, off = off,
            risk = risk, admin = admin,
            explanation = "$desc This changes the documented Windows setting $value for $scope. " +
                "${if (note.isNotBlank()) "$note " else ""}Skeptical writes the value with the registry API and reads it back to verify it. " +
                "Revert restores the previous value, or removes it when it was not set before applying.",
            recommended = false, impact = ImpactLevel.NONE, windows = "Windows 10 / 11", tags = tags + "registry",
        )
    }

    fun tweaks(): List<Tweak> = listOf(
        // ---- Remote Desktop host hardening
        dword("rdp_camera_redirect_off", "Block camera redirection in Remote Desktop", "Stop Remote Desktop sessions from using this PC's cameras.", TweakCategory.SECURITY, "HKLM", TERMINAL, "fDisableCam", 1, 0, note = "Remote Desktop sessions can still share the clipboard only if clipboard redirection is also disabled.", tags = listOf("rdp", "remote-desktop", "security", "privacy")),
        dword("rdp_password_saving_off", "Stop saving credentials for Remote Desktop", "Disable the 'Remember my credentials' option in Remote Desktop connections.", TweakCategory.SECURITY, "HKLM", TERMINAL, "DisablePasswordSaving", 1, 0, tags = listOf("rdp", "remote-desktop", "password", "security")),

        // ---- Printing security
        dword("print_driver_admin_only", "Only administrators can install printer drivers", "Restrict printer driver installation to administrators.", TweakCategory.SECURITY, "HKLM", PRINTERS, "RestrictDriverInstallationToAdministrators", 1, null, note = "Standard users may need an administrator to add a printer that needs a new driver. Existing printers keep working.", tags = listOf("printing", "drivers", "security")),

        // ---- Windows Update and active hours
        dword("wu_ms_update_products", "Receive Microsoft product updates through Windows Update", "Include other Microsoft products such as Office updates in Windows Update.", TweakCategory.APPLICATION, "HKLM", WU, "AllowMUUpdateService", 1, 0, tags = listOf("windows-update", "office")),
        dword("wu_active_hours_start", "Set active hours start to 08:00", "Set the Windows Update active hours start time to 08:00.", TweakCategory.WINDOWS_PERFORMANCE, "HKLM", UX, "ActiveHoursStart", 8, null, note = "Active hours stop Windows Update from restarting the PC automatically during the window from start to end. Value is an hour from 0 to 23.", tags = listOf("windows-update", "active-hours")),
        dword("wu_active_hours_end", "Set active hours end to 17:00", "Set the Windows Update active hours end time to 17:00.", TweakCategory.WINDOWS_PERFORMANCE, "HKLM", UX, "ActiveHoursEnd", 17, null, note = "Active hours stop Windows Update from restarting the PC automatically during the window from start to end. Value is an hour from 0 to 23.", tags = listOf("windows-update", "active-hours")),

        // ---- OneDrive
        dword("onedrive_personal_sync_off", "Block personal OneDrive sync (work accounts only)", "Stop OneDrive from syncing personal Microsoft accounts; work or school accounts are unaffected.", TweakCategory.PRIVACY, "HKLM", ONEDRIVE, "DisablePersonalSync", 1, 0, risk = RiskLevel.MEDIUM, note = "Personal OneDrive folders stop syncing until the policy is reverted. Local files are not deleted.", tags = listOf("onedrive", "sync", "privacy")),

        // ---- Microsoft Office machine policies
        dword("office_machine_telemetry_off", "Turn off Office diagnostic telemetry for all users", "Set DisableTelemetry to 1 under the Office Common Privacy policy key.", TweakCategory.TELEMETRY, "HKLM", "$OFFICE\\Privacy", "DisableTelemetry", 1, null, note = "Office desktop apps (Office 2016 and Microsoft 365) stop sending optional usage telemetry for every user. Licensing and update traffic continue.", tags = listOf("office", "telemetry", "privacy")),
        dword("office_machine_survey_off", "Turn off Office survey prompts for all users", "Set DisableSurvey to 1 under the Office Common Privacy policy key.", TweakCategory.TELEMETRY, "HKLM", "$OFFICE\\Privacy", "DisableSurvey", 1, null, tags = listOf("office", "survey", "privacy")),
        dword("office_online_content_off", "Block online content in Office documents", "Set UseOnlineContent to 0 so Office does not load online content such as templates and linked media.", TweakCategory.APPLICATION, "HKLM", "$OFFICE\\Internet", "UseOnlineContent", 0, 1, risk = RiskLevel.MEDIUM, note = "Templates and cloud-only features that need online content stop working. Local documents keep opening normally.", tags = listOf("office", "online-content", "privacy")),

        // ---- Explorer policies
        dword("explorer_windows_tips_off", "Turn off Windows tips and suggestions", "Set NoWindowsTips to 1 to stop Windows showing tips and suggestion pop-ups.", TweakCategory.WINDOWS_INTERFACE, "HKLM", EXPLORER_POL, "NoWindowsTips", 1, 0, tags = listOf("explorer", "tips", "interface")),
        dword("explorer_no_store_open_with", "Stop the Store suggestion when opening files", "Set NoUseStoreOpenWith to 1 so Windows does not offer to look for an app in the Microsoft Store.", TweakCategory.WINDOWS_INTERFACE, "HKLM", EXPLORER_POL, "NoUseStoreOpenWith", 1, 0, tags = listOf("explorer", "store", "interface")),

        // ---- Sign-in and lock screen privacy
        dword("system_lock_screen_notifications_off", "Hide app notifications on the lock screen", "Set DisableLockScreenAppNotifications to 1.", TweakCategory.PRIVACY, "HKLM", SYSTEM_POL, "DisableLockScreenAppNotifications", 1, 0, tags = listOf("lock-screen", "notifications", "privacy")),
        dword("system_hide_account_details_signin", "Hide account details on the sign-in screen", "Set BlockUserFromShowingAccountDetailsOnSignin to 1.", TweakCategory.PRIVACY, "HKLM", SYSTEM_POL, "BlockUserFromShowingAccountDetailsOnSignin", 1, 0, note = "Your email address and account picture are hidden on the sign-in screen; sign-in itself is unchanged.", tags = listOf("signin", "privacy")),

        // ---- Program Compatibility Assistant
        dword("appcompat_pca_off", "Turn off Program Compatibility Assistant prompts", "Set DisablePCA to 1 under the Application Compatibility policy key.", TweakCategory.WINDOWS_PERFORMANCE, "HKLM", PRIVACY_APP, "DisablePCA", 1, 0, note = "Windows stops offering compatibility fixes after an old program fails. Windows still applies compatibility settings you set in program properties.", tags = listOf("appcompat", "pca")),

        // ---- Per-user File Explorer settings
        dword("explorer_navpane_expand_folder", "Expand the File Explorer navigation pane to the open folder", "Set NavPaneExpandToCurrentFolder to 1.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "NavPaneExpandToCurrentFolder", 1, 0, admin = false, tags = listOf("explorer", "navigation", "interface")),
        dword("explorer_navpane_all_folders", "Show all folders in the File Explorer navigation pane", "Set NavPaneShowAllFolders to 1.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "NavPaneShowAllFolders", 1, 0, admin = false, tags = listOf("explorer", "navigation", "interface")),
        dword("explorer_ui_hover_time", "Show taskbar previews sooner", "Set ExtendedUIHoverTime to 100 milliseconds so taskbar thumbnail previews appear faster.", TweakCategory.WINDOWS_INTERFACE, "HKCU", ADV, "ExtendedUIHoverTime", 100, 400, admin = false, note = "The default hover delay is usually 400 milliseconds. A lower value makes previews appear sooner; 0 is not needed because Windows adds its own short delay.", tags = listOf("explorer", "taskbar", "hover")),

        // ---- Per-user appearance, input and notifications
        dword("personalize_color_prevalence", "Show the accent color on Start and the taskbar", "Set ColorPrevalence to 1 under Themes\\Personalize.", TweakCategory.WINDOWS_INTERFACE, "HKCU", """Software\Microsoft\Windows\CurrentVersion\Themes\Personalize""", "ColorPrevalence", 1, 0, admin = false, note = "This uses your current Windows accent color on the Start menu and taskbar. Dark or light app mode is unchanged.", tags = listOf("personalize", "accent", "taskbar")),
        text("keyboard_numlock_boot", "Turn Num Lock on at sign-in", "Set InitialKeyboardIndicators to 2 for the current user.", TweakCategory.KEYBOARD, "HKCU", """Control Panel\Keyboard""", "InitialKeyboardIndicators", "2", "0", note = "The setting is per user. Some PCs also store it under the default user profile for the sign-in screen.", tags = listOf("keyboard", "numlock", "signin")),
        dword("notifications_global_toasts_off", "Turn off desktop notification banners for the current user", "Set NOC_GLOBAL_SETTING_TOASTS_ENABLED to 0.", TweakCategory.WINDOWS_INTERFACE, "HKCU", """Software\Microsoft\Windows\CurrentVersion\Notifications\Settings""", "NOC_GLOBAL_SETTING_TOASTS_ENABLED", 0, 1, admin = false, note = "Apps still run normally; notification banners no longer appear. The Action Center queue is controlled by the separate ToastEnabled value.", tags = listOf("notifications", "interface")),
        text("mouse_snap_default_button", "Move the mouse pointer to the default button in dialogs", "Set SnapToDefaultButton to 1 in the mouse settings.", TweakCategory.MOUSE, "HKCU", """Control Panel\Mouse""", "SnapToDefaultButton", "1", "0", note = "When a dialog box opens, the pointer moves onto the default button. This can make dialogs faster for keyboard users and some users with motor impairments.", tags = listOf("mouse", "accessibility", "pointer")),
    )
}
