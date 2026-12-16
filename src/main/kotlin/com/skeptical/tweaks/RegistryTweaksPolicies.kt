package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory

/**
 * Documented Explorer, Search, per-user privacy consent, browser policy and Windows policy
 * settings. Every entry names one exact registry value, the value it writes, the Windows
 * default, and why it matters. No performance gains are promised where Windows does not
 * guarantee them.
 */
object RegistryTweaksPolicies {
    private const val ADV = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Advanced"
    private const val SEARCH = "Software\\Microsoft\\Windows\\CurrentVersion\\SearchSettings"
    private const val CONSENT = "Software\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore"
    private const val EDGE = "SOFTWARE\\Policies\\Microsoft\\Edge"
    private const val CHROME = "SOFTWARE\\Policies\\Google\\Chrome"
    private const val FIREFOX = "SOFTWARE\\Policies\\Mozilla\\Firefox"
    private const val EXPLORER_POL = "SOFTWARE\\Policies\\Microsoft\\Windows\\Explorer"
    private const val TERMINAL = "SOFTWARE\\Policies\\Microsoft\\Windows NT\\Terminal Services"

    fun tweaks(): List<Tweak> = buildList {
        addAll(explorerAdvanced())
        add(classicContextMenu())
        addAll(searchSettings())
        addAll(consentStore())
        addAll(edgePolicies())
        addAll(chromePolicies())
        addAll(firefoxPolicies())
        addAll(miscPolicies())
    }

    private fun rd(
        id: String, name: String, desc: String, category: TweakCategory, hive: String, key: String, value: String,
        on: Long, off: Long?, risk: RiskLevel = RiskLevel.LOW, admin: Boolean = false,
        recommended: Boolean = false, note: String = "", tags: List<String> = listOf("policy"),
    ): Tweak {
        val scope = if (hive == "HKLM") "every user on this PC" else "the current user"
        val defaultText = if (off == null) "value not set (Windows default)" else "value $off (Windows default)"
        return RegDsl.dword(
            id = "reg.policy.$id",
            name = name,
            description = "$desc Writes $value = $on under $hive\\$key.",
            category = category,
            hive = hive,
            key = key,
            value = value,
            on = on,
            off = off,
            risk = risk,
            admin = admin,
            explanation = "$desc This changes the documented Windows setting $value for $scope. " +
                "The Windows default is $defaultText. ${if (note.isNotBlank()) "$note " else ""}" +
                "Skeptical writes the value through the registry API, reads it back to verify it, and Revert restores the value that was there before applying. " +
                "Some policies apply only after the app restarts, you sign out, or Windows restarts.",
            recommended = recommended,
            impact = ImpactLevel.NONE,
            windows = "Windows 10 / 11",
            tags = tags,
        )
    }

    // ------------------------------------------------------------------ Explorer / taskbar / Start

    private fun explorerAdvanced(): List<Tweak> = listOf(
        rd("adv_separate_process", "Run File Explorer windows in a separate process", "Run each folder window in its own explorer.exe process, so a crash in one window does not close all windows.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "SeparateProcess", 1, 0),
        rd("adv_quick_recent_off", "Hide recent files in Quick access", "Stop File Explorer listing recently opened files in Quick access.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "ShowRecent", 0, 1),
        rd("adv_quick_frequent_off", "Hide frequent folders in Quick access", "Stop File Explorer listing frequently used folders in Quick access.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "ShowFrequent", 0, 1),
        rd("adv_quick_cloud_off", "Hide Office.com files in Quick access", "Stop File Explorer showing cloud files from Office.com in Quick access.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "ShowCloudFilesInQuickAccess", 0, 1),
        rd("adv_compact_mode", "Use compact spacing in File Explorer", "Make rows in File Explorer closer together so more items fit on screen.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "UseCompactMode", 1, 0, RiskLevel.SAFE),
        rd("adv_search_mode_icon", "Show taskbar search as an icon instead of a box", "Use the compact search icon on the taskbar to save taskbar space. Click it or press Win to search.", TweakCategory.WINDOWS_INTERFACE, "HKCU", ADV, "SearchboxTaskbarMode", 1, 2, RiskLevel.SAFE),
        rd("adv_snap_assist_off", "Turn off Snap Assist suggestions", "Stop Windows suggesting other windows to fill the screen when you snap a window. Manual snapping still works.", TweakCategory.WINDOWS_INTERFACE, "HKCU", ADV, "SnapAssist", 0, 1, RiskLevel.SAFE),
        rd("adv_persist_browsers", "Reopen File Explorer windows after sign-in", "Ask File Explorer to restore the folder windows that were open when you signed out.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "PersistBrowsers", 1, 0),
        rd("adv_checkboxes", "Show check boxes to select files", "Show a check box on every file and folder in File Explorer for easier multi-select.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "AutoCheckSelect", 1, 0, RiskLevel.SAFE),
        rd("adv_status_bar", "Show the status bar in File Explorer", "Show the status bar with item count and size at the bottom of folder windows.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "ShowStatusBar", 1, 0, RiskLevel.SAFE),
        rd("adv_always_menus", "Always show the full menu bar in File Explorer", "Keep the classic File/Edit/View menu bar visible instead of hiding it until Alt is pressed.", TweakCategory.FILE_EXPLORER, "HKCU", ADV, "AlwaysShowMenus", 1, 0, RiskLevel.SAFE),
        rd("adv_cortana_button_off", "Hide the Cortana button on the taskbar (Windows 10)", "Remove the Cortana circle from the Windows 10 taskbar.", TweakCategory.WINDOWS_INTERFACE, "HKCU", ADV, "ShowCortanaButton", 0, 1, RiskLevel.SAFE),
    )

    private fun classicContextMenu(): Tweak = RegDsl.sz(
        id = "reg.policy.win11_classic_context_menu",
        name = "Use the full classic right-click menu (Windows 11)",
        description = "Show the complete Windows 10 style context menu instead of the shortened Windows 11 menu with 'Show more options'.",
        category = TweakCategory.FILE_EXPLORER,
        hive = "HKCU",
        key = "Software\\Classes\\CLSID\\{86ca1aa0-34aa-4e8b-a509-50c905bae2a2}\\InprocServer32",
        value = "",
        on = "",
        off = null,
        risk = RiskLevel.LOW,
        admin = false,
        explanation = "Creates an empty InprocServer32 default value that tells Windows Explorer to use the classic context menu handler. " +
            "The full right-click menu appears in one step instead of behind 'Show more options'. " +
            "This is a per-user change. Revert deletes the value so Windows 11 returns to the new menu after Explorer restarts or Windows restarts. " +
            "The empty key may remain in the registry; it has no effect without the value.",
        recommended = false,
        impact = ImpactLevel.NONE,
        tags = listOf("explorer", "context-menu", "windows-11", "interface"),
    )

    // ------------------------------------------------------------------ Search settings

    private fun searchSettings(): List<Tweak> = listOf(
        rd("search_highlights_off", "Turn off search highlights", "Stop the search box showing rotating highlights, facts and web suggestions. Local search still works.", TweakCategory.PRIVACY, "HKCU", SEARCH, "IsDynamicSearchBoxEnabled", 0, 1),
        rd("search_device_history_off", "Turn off device search history", "Stop Windows saving your search history on this PC.", TweakCategory.PRIVACY, "HKCU", SEARCH, "IsDeviceSearchHistoryEnabled", 0, 1, recommended = true),
        rd("search_msa_cloud_off", "Turn off Microsoft account cloud search", "Stop Windows Search sending your search terms to your Microsoft account to return cloud results.", TweakCategory.PRIVACY, "HKCU", SEARCH, "IsMSACloudSearchEnabled", 0, 1),
        rd("search_aad_cloud_off", "Turn off work or school account cloud search", "Stop Windows Search querying your work or school cloud for results.", TweakCategory.PRIVACY, "HKCU", SEARCH, "IsAADCloudSearchEnabled", 0, 1),
    )

    // ------------------------------------------------------------------ Per-user capability consent

    private data class ConsentRow(val key: String, val label: String)

    private val consentRows = listOf(
        ConsentRow("location", "Location"),
        ConsentRow("webcam", "Camera"),
        ConsentRow("microphone", "Microphone"),
        ConsentRow("contacts", "Contacts"),
        ConsentRow("appointments", "Calendar"),
        ConsentRow("email", "Email"),
        ConsentRow("messaging", "Messaging"),
        ConsentRow("phoneCall", "Phone calls"),
        ConsentRow("radios", "Radios"),
        ConsentRow("userNotificationListener", "Notification access"),
        ConsentRow("appDiagnostics", "App diagnostics"),
        ConsentRow("documentsLibrary", "Documents library"),
        ConsentRow("picturesLibrary", "Pictures library"),
        ConsentRow("videosLibrary", "Videos library"),
        ConsentRow("broadFileSystemAccess", "Broad file system access"),
        ConsentRow("backgroundSpatialPerception", "Background spatial perception"),
        ConsentRow("bluetoothSync", "Bluetooth sync"),
        ConsentRow("activity", "Activity history access"),
    )

    private fun consentStore(): List<Tweak> = consentRows.map { row ->
        RegDsl.sz(
            id = "reg.policy.consent_${row.key.lowercase()}",
            name = "Deny ${row.label.lowercase()} access for all apps (current user)",
            description = "Set the per-user Windows privacy consent for ${row.label.lowercase()} to Deny.",
            category = TweakCategory.PRIVACY,
            hive = "HKCU",
            key = "$CONSENT\\${row.key}",
            value = "Value",
            on = "Deny",
            off = "Allow",
            risk = RiskLevel.LOW,
            admin = false,
            explanation = "Sets the current user's Privacy & security consent value for ${row.label} to Deny. " +
                "Windows denies apps access to this capability or resource until you allow it again in Settings > Privacy & security > ${row.label}. " +
                "This affects the signed-in user only and does not disable the device, driver or any security feature. " +
                "Some features that need ${row.label.lowercase()} will ask for permission or stop working while it is denied. " +
                "Revert restores the previous consent value captured before applying.",
            recommended = false,
            impact = ImpactLevel.NONE,
            windows = "Windows 10 / 11",
            tags = listOf("privacy", "permission", "consentstore", row.key.lowercase()),
        )
    }

    // ------------------------------------------------------------------ Microsoft Edge policies

    private fun edgePolicies(): List<Tweak> = listOf(
        rd("edge_startup_searchbar_off", "Turn off the Windows Search bar in Edge", "Stop Edge adding a search bar to the Windows taskbar on startup.", TweakCategory.APPLICATION, "HKLM", EDGE, "SearchbarIsEnabledOnStartup", 0, 1, admin = true, tags = listOf("browser", "edge", "taskbar")),
        rd("edge_promotions_off", "Turn off Microsoft Edge promotions", "Stop Edge showing promotional tabs and messages.", TweakCategory.APPLICATION, "HKLM", EDGE, "PromotionsEnabled", 0, 1, admin = true, tags = listOf("browser", "edge")),
        rd("edge_copilot_cdp_off", "Turn off Edge Copilot with commercial data protection", "Disable the work-mode Copilot feature in Edge.", TweakCategory.APPLICATION, "HKLM", EDGE, "CopilotCDPEnabled", 0, 1, admin = true, tags = listOf("browser", "edge", "copilot")),
        rd("edge_copilot_page_context_off", "Turn off Copilot page context sharing in Edge", "Stop Edge sending page content to Copilot for summaries and questions.", TweakCategory.APPLICATION, "HKLM", EDGE, "CopilotPageContext", 0, 1, admin = true, tags = listOf("browser", "edge", "copilot", "privacy")),
        rd("edge_discover_context_off", "Turn off page context for Edge features", "Stop Edge providing page content to Discover and other page-aware features.", TweakCategory.APPLICATION, "HKLM", EDGE, "DiscoverPageContextEnabled", 0, 1, admin = true, tags = listOf("browser", "edge", "privacy")),
        rd("edge_rewards_off", "Turn off Microsoft Rewards in Edge", "Hide Microsoft Rewards points and offers in Edge.", TweakCategory.APPLICATION, "HKLM", EDGE, "ShowMicrosoftRewards", 0, 1, admin = true, tags = listOf("browser", "edge")),
        rd("edge_math_solver_off", "Turn off Edge Math Solver", "Disable the Math Solver tool in Edge.", TweakCategory.APPLICATION, "HKLM", EDGE, "MathSolverEnabled", 0, 1, admin = true, tags = listOf("browser", "edge")),
        rd("edge_vertical_tabs_off", "Turn off Edge vertical tabs", "Disable the vertical tab layout option in Edge.", TweakCategory.APPLICATION, "HKLM", EDGE, "VerticalTabsAllowed", 0, 1, admin = true, tags = listOf("browser", "edge")),
        RegDsl.sz(
            id = "reg.policy.edge_blank_new_tab",
            name = "Open a blank page for new Microsoft Edge tabs",
            description = "Set the Edge New Tab Page Location policy to about:blank.",
            category = TweakCategory.APPLICATION,
            hive = "HKLM",
            key = EDGE,
            value = "NewTabPageLocation",
            on = "about:blank",
            off = null,
            risk = RiskLevel.LOW,
            admin = true,
            explanation = "Sets the documented Edge policy NewTabPageLocation to about:blank. New tabs open an empty local page instead of the MSN feed, " +
                "so no feed content is downloaded and the tab opens faster. The address bar and navigation buttons still work. " +
                "Edge may still display the blank title text. Revert removes the policy so Edge returns to its normal new tab page. " +
                "The policy applies to all users on this PC and takes effect after Edge restarts.",
            recommended = true,
            impact = ImpactLevel.LOW,
            windows = "Windows 10 / 11",
            tags = listOf("browser", "edge", "new-tab", "network"),
        ),
    )

    // ------------------------------------------------------------------ Google Chrome policies

    private fun chromePolicies(): List<Tweak> = listOf(
        rd("chrome_signin_off", "Turn off Google Chrome browser sign-in", "Stop Chrome signing in to a Google account from the browser settings.", TweakCategory.APPLICATION, "HKLM", CHROME, "BrowserSignin", 0, 1, admin = true, tags = listOf("browser", "chrome", "privacy")),
        rd("chrome_promotions_off", "Turn off Chrome promotions", "Stop Chrome showing promotional tabs and messages.", TweakCategory.APPLICATION, "HKLM", CHROME, "PromotionsEnabled", 0, 1, admin = true, tags = listOf("browser", "chrome")),
        rd("chrome_notifications_block", "Block website notifications by default in Chrome", "Set Chrome to block site notification prompts unless you allow them.", TweakCategory.APPLICATION, "HKLM", CHROME, "DefaultNotificationsSetting", 2, 1, admin = true, note = "Websites can still be allowed from Site settings. Value 2 blocks notifications, 1 asks, 3 allows.", tags = listOf("browser", "chrome", "privacy")),
        rd("chrome_geolocation_block", "Block location requests by default in Chrome", "Set Chrome to block websites asking for your location unless you allow them.", TweakCategory.APPLICATION, "HKLM", CHROME, "DefaultGeolocationSetting", 2, 1, admin = true, tags = listOf("browser", "chrome", "privacy")),
        rd("chrome_sensors_block", "Block motion sensor access by default in Chrome", "Set Chrome to block websites reading motion and orientation sensors unless you allow them.", TweakCategory.APPLICATION, "HKLM", CHROME, "DefaultSensorsSetting", 2, 1, admin = true, tags = listOf("browser", "chrome", "privacy")),
        rd("chrome_payment_query_off", "Turn off Chrome payment method queries", "Stop websites checking whether you saved a payment method in Chrome.", TweakCategory.APPLICATION, "HKLM", CHROME, "PaymentMethodQueryEnabled", 0, 1, admin = true, tags = listOf("browser", "chrome", "privacy")),
        rd("chrome_variations_off", "Turn off Chrome field trials (variations)", "Stop Chrome downloading and running experimental field-trial configurations. Chrome still updates normally.", TweakCategory.APPLICATION, "HKLM", CHROME, "ChromeVariations", 2, 0, admin = true, note = "Value 2 disables variations; 0 lets Chrome run all field trials as usual. Some staged fixes arrive through variations.", tags = listOf("browser", "chrome", "privacy")),
    )

    // ------------------------------------------------------------------ Mozilla Firefox policies

    private fun firefoxPolicies(): List<Tweak> {
        fun fx(id: String, name: String, desc: String, policy: String, note: String = ""): Tweak = RegDsl.sz(
            id = "reg.policy.firefox_$id",
            name = name,
            description = "$desc Sets the Firefox policy $policy to true.",
            category = TweakCategory.APPLICATION,
            hive = "HKLM",
            key = FIREFOX,
            value = policy,
            on = "true",
            off = "false",
            risk = RiskLevel.LOW,
            admin = true,
            explanation = "$desc This sets the documented Firefox enterprise policy $policy to true for all users on this PC. $note " +
                "Firefox reads policies from HKLM\\$FIREFOX at startup, so restart Firefox to apply it. " +
                "Revert sets the policy value back to false (or removes it when it was not set before applying).",
            recommended = false,
            impact = ImpactLevel.NONE,
            windows = "Windows 10 / 11",
            tags = listOf("browser", "firefox", "policy", "privacy"),
        )
        return listOf(
            fx("telemetry_off", "Turn off Firefox telemetry", "Stop Firefox sending usage and performance telemetry.", "DisableTelemetry"),
            fx("studies_off", "Turn off Firefox studies", "Stop Firefox enrolling this browser in Shield and Nimbus studies.", "DisableFirefoxStudies"),
            fx("pocket_off", "Turn off Firefox Pocket", "Disable the Pocket recommended content service in Firefox.", "DisablePocket"),
            fx("feedback_off", "Turn off Firefox feedback commands", "Remove the feedback and report-a-problem menu entries that send data to Mozilla.", "DisableFeedbackCommands"),
            fx("default_browser_agent_off", "Turn off the Firefox default browser agent", "Stop the background task that checks whether Firefox is still the default browser.", "DisableDefaultBrowserAgent", "On Windows this also stops the scheduled telemetry task."),
            fx("accounts_off", "Turn off Firefox account sign-in and sync", "Disable Firefox Accounts, sync and device pairing in the browser.", "DisableFirefoxAccounts", "Bookmarks and passwords already on this PC are not removed."),
        )
    }

    // ------------------------------------------------------------------ Other documented policies

    private fun miscPolicies(): List<Tweak> = listOf(
        rd("policy_no_autorun", "Disable AutoRun for all drives", "Stop Windows automatically running autorun.inf content from drives.", TweakCategory.WINDOWS_INTERFACE, "HKLM", EXPLORER_POL, "NoAutorun", 1, 0, RiskLevel.LOW, admin = true, recommended = true),
        rd("policy_no_autoplay_nonvolume", "Disable AutoPlay for non-volume devices", "Stop AutoPlay actions for cameras, phones and other non-volume devices.", TweakCategory.WINDOWS_INTERFACE, "HKLM", EXPLORER_POL, "NoAutoplayfornonVolume", 1, 0, RiskLevel.LOW, admin = true),
        rd("policy_rdp_deny", "Block incoming Remote Desktop connections", "Deny Remote Desktop connections to this PC with the Terminal Services policy.", TweakCategory.SECURITY, "HKLM", TERMINAL, "fDenyTSConnections", 1, 0, RiskLevel.MEDIUM, admin = true, note = "Turn it back on if you use Remote Desktop to reach this PC."),
        rd("policy_remote_assistance_off", "Turn off Remote Assistance invitations", "Stop Windows accepting Remote Assistance help invitations from other people.", TweakCategory.SECURITY, "HKLM", TERMINAL, "fAllowToGetHelp", 0, 1, RiskLevel.LOW, admin = true),
        rd("legacy_default_printer", "Stop Windows managing the default printer", "Turn off 'Let Windows manage my default printer' so the last printer you choose stays the default.", TweakCategory.WINDOWS_INTERFACE, "HKCU", "Software\\Microsoft\\Windows NT\\CurrentVersion\\Windows", "LegacyDefaultPrinterMode", 1, 0, RiskLevel.LOW),
        rd("notifications_toast_off", "Turn off Windows notification banners", "Stop apps showing toast notification banners. The Action Center still stores notifications.", TweakCategory.WINDOWS_INTERFACE, "HKCU", "Software\\Microsoft\\Windows\\CurrentVersion\\PushNotifications", "ToastEnabled", 0, 1, RiskLevel.LOW, note = "Security alerts that depend on toast banners may appear only in the Action Center."),
        rd("wer_machine_off", "Turn off Windows Error Reporting for all users", "Stop Windows Error Reporting creating and queueing crash reports for all users.", TweakCategory.PRIVACY, "HKLM", "SOFTWARE\\Microsoft\\Windows\\Windows Error Reporting", "Disabled", 1, 0, RiskLevel.LOW, admin = true),
    )
}
