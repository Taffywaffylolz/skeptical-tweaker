package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakCategory.APPLICATION

/**
 * Additional documented enterprise policies for Microsoft Edge, Google Chrome and Mozilla
 * Firefox. They live under the standard HKLM policy keys, so they apply to every user on any
 * Windows 10/11 PC where the browser is installed. Settings are marked Low risk; content
 * permission blocks that can stop calls or camera use are marked Medium.
 */
object RegistryTweaksUniversalBrowsers {
    private const val EDGE = """SOFTWARE\Policies\Microsoft\Edge"""
    private const val CHROME = """SOFTWARE\Policies\Google\Chrome"""
    private const val FIREFOX = """SOFTWARE\Policies\Mozilla\Firefox"""

    private fun flag(
        id: String, name: String, desc: String, key: String, value: String, on: Long, off: Long?,
        risk: RiskLevel = RiskLevel.LOW, recommended: Boolean = false, note: String = "",
        tags: List<String> = listOf("policy", "browser"),
    ): Tweak = RegDsl.dword(
        id = "reg.univ.browser.$id", name = name,
        description = "$desc Sets $value = $on under HKLM\\$key.",
        category = APPLICATION, hive = "HKLM", key = key, value = value, on = on, off = off,
        risk = risk, admin = true,
        explanation = "$desc This is a documented browser policy stored under HKLM\\$key for every user on this PC. " +
            "${if (note.isNotBlank()) "$note " else ""}The change takes effect after the browser restarts or its policy refresh runs. " +
            "Revert restores the previous registry value, or removes the value when it was not set before applying.",
        recommended = recommended, impact = ImpactLevel.NONE, windows = "Windows 10 / 11",
        tags = tags + "policy",
    )

    private fun text(
        id: String, name: String, desc: String, key: String, value: String, on: String, off: String?,
        note: String = "", tags: List<String> = listOf("policy", "browser"),
    ): Tweak = RegDsl.sz(
        id = "reg.univ.browser.$id", name = name,
        description = "$desc Sets $value = \"$on\" under HKLM\\$key.",
        category = APPLICATION, hive = "HKLM", key = key, value = value, on = on, off = off,
        risk = RiskLevel.LOW, admin = true,
        explanation = "$desc This is a documented browser policy stored under HKLM\\$key for every user on this PC. " +
            "${if (note.isNotBlank()) "$note " else ""}The change takes effect after the browser restarts or its policy refresh runs. " +
            "Revert restores the previous registry value, or removes the value when it was not set before applying.",
        recommended = false, impact = ImpactLevel.NONE, windows = "Windows 10 / 11",
        tags = tags + "policy",
    )

    fun tweaks(): List<Tweak> = buildList {
        // ---------------- Google Chrome ----------------
        add(flag("chrome_guest_mode_off", "Turn off Chrome guest mode", "Stop users opening Chrome in guest mode.", CHROME, "BrowserGuestModeEnabled", 0, 1, recommended = true, tags = listOf("browser", "chrome")))
        add(flag("chrome_add_person_off", "Stop adding new Chrome profiles", "Disable creating extra Chrome profiles from the profile menu or settings.", CHROME, "BrowserAddPersonEnabled", 0, 1, tags = listOf("browser", "chrome")))
        add(flag("chrome_incognito_disabled", "Disable Chrome Incognito mode", "Turn off Incognito windows in Chrome. Normal windows keep working.", CHROME, "IncognitoModeAvailability", 1, 0, note = "Value 0 enables Incognito, 1 disables it and 2 forces all windows to be Incognito.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_autoplay_block", "Block automatic media autoplay in Chrome", "Stop websites from starting video or audio without a click.", CHROME, "AutoplayAllowed", 0, 1, note = "Sites that need autoplay can still run after you click play or allow sound for the site.", tags = listOf("browser", "chrome", "media")))
        add(flag("chrome_popups_block", "Block website pop-ups by default in Chrome", "Set the Chrome default pop-up permission to Block.", CHROME, "DefaultPopupsSetting", 2, null, note = "Sites can still be allowed from Site settings. Value 2 blocks pop-ups; leaving the policy unset lets the user choose.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_web_bluetooth_block", "Block Web Bluetooth by default in Chrome", "Stop websites asking to connect to Bluetooth devices.", CHROME, "DefaultWebBluetoothGuardSetting", 2, null, note = "Value 2 blocks Web Bluetooth; value 3 lets sites ask the user.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_web_usb_block", "Block WebUSB by default in Chrome", "Stop websites asking to connect to USB devices.", CHROME, "DefaultWebUsbGuardSetting", 2, null, note = "Value 2 blocks WebUSB; value 3 lets sites ask the user.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_web_hid_block", "Block WebHID by default in Chrome", "Stop websites asking to connect to HID input and game devices.", CHROME, "DefaultWebHidGuardSetting", 2, null, note = "Value 2 blocks WebHID; value 3 lets sites ask the user.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_serial_block", "Block Web Serial by default in Chrome", "Stop websites asking for access to serial ports.", CHROME, "DefaultSerialGuardSetting", 2, null, note = "Value 2 blocks serial access; value 3 lets sites ask the user.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_fs_read_block", "Block File System API reads in Chrome", "Stop websites asking for read access to files and folders.", CHROME, "DefaultFileSystemReadGuardSetting", 2, null, note = "Value 2 denies file and folder read access; value 3 lets sites ask.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_fs_write_block", "Block File System API writes in Chrome", "Stop websites asking for write access to files and folders.", CHROME, "DefaultFileSystemWriteGuardSetting", 2, null, note = "Value 2 denies file and folder write access; value 3 lets sites ask.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_local_fonts_block", "Block local font access by default in Chrome", "Stop websites reading the list of fonts installed on this PC.", CHROME, "DefaultLocalFontsSetting", 2, null, note = "Value 2 blocks local font access; value 3 lets sites ask the user.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_window_mgmt_block", "Block window management by default in Chrome", "Stop websites arranging or closing other windows on your screen.", CHROME, "DefaultWindowManagementSetting", 2, null, note = "Value 2 blocks the Window Management API; value 3 lets sites ask the user.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_clipboard_block", "Block clipboard access by default in Chrome", "Stop websites reading or writing your clipboard through the clipboard permission.", CHROME, "DefaultClipboardSetting", 2, null, note = "Value 2 blocks the clipboard site permission; value 3 lets sites ask. Normal Ctrl+C and Ctrl+V still work.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_safe_search_on", "Force strict SafeSearch in Chrome", "Force Google SafeSearch to filter explicit search results.", CHROME, "ForceGoogleSafeSearch", 1, 0, note = "SafeSearch still shows search results; explicit content is filtered.", tags = listOf("browser", "chrome")))
        add(flag("chrome_youtube_restrict", "Force strict YouTube Restricted Mode in Chrome", "Set YouTube Restricted Mode to strict for the browser.", CHROME, "ForceYouTubeRestrict", 2, 0, note = "Value 0 does not force restricted mode, 1 is moderate and 2 is strict.", tags = listOf("browser", "chrome")))
        add(flag("chrome_restore_new_tab", "Open the New Tab page when Chrome starts", "Set Chrome startup behavior to open the New Tab page instead of restoring old tabs.", CHROME, "RestoreOnStartup", 5, null, note = "Value 5 opens the New Tab page; value 1 restores the previous session.", tags = listOf("browser", "chrome")))
        add(flag("chrome_home_newtab", "Use the New Tab page as Chrome's home page", "Make the Home button open the New Tab page.", CHROME, "HomepageIsNewTabPage", 1, 0, tags = listOf("browser", "chrome")))
        add(flag("chrome_bookmark_bar", "Always show the Chrome bookmarks bar", "Show the bookmarks bar on every tab.", CHROME, "BookmarkBarEnabled", 1, 0, tags = listOf("browser", "chrome")))
        add(flag("chrome_prompt_download_location", "Ask where to save each Chrome download", "Show the Save As dialog for every download instead of saving to Downloads automatically.", CHROME, "PromptForDownloadLocation", 1, 0, tags = listOf("browser", "chrome")))
        add(flag("chrome_pdf_external", "Open PDF files with the default PDF app in Chrome", "Download or open PDF links with the Windows PDF handler instead of the built-in Chrome PDF viewer.", CHROME, "AlwaysOpenPdfExternally", 1, 0, tags = listOf("browser", "chrome")))
        add(flag("chrome_task_manager_end", "Allow ending processes from Chrome Task Manager", "Keep the End Process button working in Chrome's built-in Task Manager.", CHROME, "TaskManagerEndProcessEnabled", 1, 0, tags = listOf("browser", "chrome")))
        add(flag("chrome_remote_debugging_off", "Block Chrome remote debugging", "Stop Chrome accepting remote debugging connections on this PC.", CHROME, "RemoteDebuggingAllowed", 0, 1, recommended = true, note = "Remote debugging lets other tools inspect and control the browser through a local port.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_feedback_off", "Turn off Chrome user feedback", "Stop Chrome sending feedback and survey prompts.", CHROME, "UserFeedbackAllowed", 0, 1, tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_high_efficiency_on", "Turn on Chrome Memory Saver mode", "Enable Chrome High Efficiency Mode so background tabs are discarded to free memory.", CHROME, "HighEfficiencyModeEnabled", 1, 0, note = "Background tabs reload when you return to them; unsaved form state in discarded tabs can be lost.", tags = listOf("browser", "chrome", "memory")))
        add(flag("chrome_quic_off", "Turn off QUIC in Chrome", "Stop Chrome using the QUIC protocol and use TCP instead.", CHROME, "QuicAllowed", 0, 1, tags = listOf("browser", "chrome", "network")))
        add(flag("chrome_password_manager_off", "Turn off Chrome password manager", "Stop Chrome offering to save and fill passwords.", CHROME, "PasswordManagerEnabled", 0, 1, note = "Passwords already saved are not deleted; use a separate password manager if you need one.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_network_time_off", "Stop Chrome network time queries", "Stop Chrome asking Google servers for the network time.", CHROME, "BrowserNetworkTimeQueriesEnabled", 0, 1, tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_audio_capture_block", "Block microphone access in Chrome", "Stop websites using the microphone in Chrome.", CHROME, "AudioCaptureAllowed", 0, 1, risk = RiskLevel.MEDIUM, note = "Voice and video call sites will not get microphone access until this policy is reverted.", tags = listOf("browser", "chrome", "privacy")))
        add(flag("chrome_video_capture_block", "Block camera access in Chrome", "Stop websites using the camera in Chrome.", CHROME, "VideoCaptureAllowed", 0, 1, risk = RiskLevel.MEDIUM, note = "Video call sites will not get camera access until this policy is reverted.", tags = listOf("browser", "chrome", "privacy")))
        add(text("chrome_https_only", "Force HTTPS-Only mode in Chrome", "Ask Chrome to upgrade all navigations to HTTPS.", CHROME, "HttpsOnlyMode", "force_enabled", "allowed", note = "Value \"force_enabled\" turns on HTTPS-Only mode; \"allowed\" lets the user choose. Sites without HTTPS show a warning and can still be opened manually.", tags = listOf("browser", "chrome", "security")))

        // ---------------- Microsoft Edge ----------------
        add(flag("edge_guest_mode_off", "Turn off Edge guest mode", "Stop users opening Edge in guest mode.", EDGE, "BrowserGuestModeEnabled", 0, 1, recommended = true, tags = listOf("browser", "edge")))
        add(flag("edge_add_profile_off", "Stop adding new Edge profiles", "Disable creating extra profiles from the Edge profile menu or settings.", EDGE, "BrowserAddProfileEnabled", 0, 1, tags = listOf("browser", "edge")))
        add(flag("edge_inprivate_disabled", "Disable Edge InPrivate mode", "Turn off InPrivate windows in Edge. Normal windows keep working.", EDGE, "InPrivateModeAvailability", 1, 0, note = "Value 0 enables InPrivate, 1 disables it and 2 forces all windows to be InPrivate.", tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_web_widget_startup_off", "Stop the Edge web widget starting with Windows", "Stop the Edge web widget from launching automatically at sign-in.", EDGE, "WebWidgetIsEnabledOnStartup", 0, 1, tags = listOf("browser", "edge")))
        add(flag("edge_newtab_content_off", "Turn off news and content on the Edge new tab page", "Show a plain new tab page without news feed content and background content.", EDGE, "NewTabPageContentEnabled", 0, 1, tags = listOf("browser", "edge")))
        add(flag("edge_newtab_hide_top_sites", "Hide top sites on the Edge new tab page", "Stop the new tab page showing your frequently visited sites.", EDGE, "NewTabPageHideDefaultTopSites", 1, 0, tags = listOf("browser", "edge")))
        add(flag("edge_password_generator_off", "Turn off the Edge password generator", "Stop Edge suggesting generated passwords in sign-up forms.", EDGE, "PasswordGeneratorEnabled", 0, 1, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_password_manager_off", "Turn off Edge password manager", "Stop Edge offering to save and fill passwords.", EDGE, "PasswordManagerEnabled", 0, 1, note = "Passwords already saved are not deleted.", tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_quic_off", "Turn off QUIC in Edge", "Stop Edge using QUIC and fall back to TCP.", EDGE, "QuicAllowed", 0, 1, tags = listOf("browser", "edge", "network")))
        add(flag("edge_autoplay_block", "Block automatic media autoplay in Edge", "Stop websites starting video or audio without a click.", EDGE, "AutoplayAllowed", 0, 1, tags = listOf("browser", "edge", "media")))
        add(flag("edge_popups_block", "Block website pop-ups by default in Edge", "Set the Edge default pop-up permission to Block.", EDGE, "DefaultPopupsSetting", 2, null, note = "Sites can still be allowed from Site permissions. Value 2 blocks pop-ups.", tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_web_bluetooth_block", "Block Web Bluetooth by default in Edge", "Stop websites asking to connect to Bluetooth devices.", EDGE, "DefaultWebBluetoothGuardSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_web_usb_block", "Block WebUSB by default in Edge", "Stop websites asking to connect to USB devices.", EDGE, "DefaultWebUsbGuardSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_web_hid_block", "Block WebHID by default in Edge", "Stop websites asking to connect to HID devices.", EDGE, "DefaultWebHidGuardSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_serial_block", "Block Web Serial by default in Edge", "Stop websites asking for serial port access.", EDGE, "DefaultSerialGuardSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_fs_read_block", "Block File System API reads in Edge", "Stop websites asking for read access to files and folders.", EDGE, "DefaultFileSystemReadGuardSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_fs_write_block", "Block File System API writes in Edge", "Stop websites asking for write access to files and folders.", EDGE, "DefaultFileSystemWriteGuardSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_local_fonts_block", "Block local font access by default in Edge", "Stop websites reading the fonts installed on this PC.", EDGE, "DefaultLocalFontsSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_window_mgmt_block", "Block window management by default in Edge", "Stop websites arranging or closing other windows.", EDGE, "DefaultWindowManagementSetting", 2, null, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_clipboard_block", "Block clipboard access by default in Edge", "Stop websites reading or writing the clipboard through the clipboard permission.", EDGE, "DefaultClipboardSetting", 2, null, note = "Normal Ctrl+C and Ctrl+V still work.", tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_tracking_strict", "Set Edge tracking prevention to Strict", "Use the Strict level of Edge tracking prevention.", EDGE, "TrackingPrevention", 3, 2, note = "Value 2 is Balanced and 3 is Strict. Strict blocks more trackers; some sites may not work correctly.", tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_visual_search_off", "Turn off visual search in Edge", "Stop Edge showing the visual search button on images.", EDGE, "VisualSearchEnabled", 0, 1, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_speech_recognition_off", "Turn off speech recognition in Edge", "Stop Edge using the speech recognition feature for web pages.", EDGE, "SpeechRecognitionEnabled", 0, 1, tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_discover_off", "Turn off Edge Discover", "Disable the Discover content feature in Edge.", EDGE, "EdgeDiscoverEnabled", 0, 1, tags = listOf("browser", "edge")))
        add(flag("edge_restore_new_tab", "Open the New Tab page when Edge starts", "Set Edge startup behavior to open the New Tab page instead of restoring old tabs.", EDGE, "RestoreOnStartup", 5, null, note = "Value 5 opens the New Tab page; value 1 restores the previous session.", tags = listOf("browser", "edge")))
        add(flag("edge_home_newtab", "Use the New Tab page as Edge's home page", "Make the Home button open the New Tab page.", EDGE, "HomepageIsNewTabPage", 1, 0, tags = listOf("browser", "edge")))
        add(flag("edge_bookmark_bar", "Always show the Edge favorites bar", "Show the favorites bar on every tab.", EDGE, "BookmarkBarEnabled", 1, 0, tags = listOf("browser", "edge")))
        add(flag("edge_pdf_external", "Open PDF files with the default PDF app in Edge", "Open PDF links with the Windows PDF handler instead of the built-in Edge PDF viewer.", EDGE, "AlwaysOpenPdfExternally", 1, 0, tags = listOf("browser", "edge")))
        add(flag("edge_prompt_download_location", "Ask where to save each Edge download", "Show the Save As dialog for every download.", EDGE, "PromptForDownloadLocation", 1, 0, tags = listOf("browser", "edge")))
        add(flag("edge_cast_private_only", "Restrict Cast to private network addresses", "Stop Edge Cast from connecting to Cast devices on public IP addresses.", EDGE, "MediaRouterCastAllowAllIPs", 0, 1, tags = listOf("browser", "edge", "network")))
        add(flag("edge_dns_interception_off", "Turn off Edge DNS interception checks", "Stop Edge probing for DNS interception at startup and on network changes.", EDGE, "DNSInterceptionChecksEnabled", 0, 1, tags = listOf("browser", "edge", "network")))
        add(flag("edge_audio_capture_block", "Block microphone access in Edge", "Stop websites using the microphone in Edge.", EDGE, "AudioCaptureAllowed", 0, 1, risk = RiskLevel.MEDIUM, note = "Voice and video call sites will not get microphone access until this policy is reverted.", tags = listOf("browser", "edge", "privacy")))
        add(flag("edge_video_capture_block", "Block camera access in Edge", "Stop websites using the camera in Edge.", EDGE, "VideoCaptureAllowed", 0, 1, risk = RiskLevel.MEDIUM, note = "Video call sites will not get camera access until this policy is reverted.", tags = listOf("browser", "edge", "privacy")))

        // ---------------- Mozilla Firefox ----------------
        fun fx(id: String, name: String, desc: String, policy: String, on: String = "true", off: String? = "false", note: String = ""): Tweak = RegDsl.sz(
            id = "reg.univ.browser.firefox_$id", name = name,
            description = "$desc Sets the Firefox policy $policy to $on under HKLM\\$FIREFOX.",
            category = APPLICATION, hive = "HKLM", key = FIREFOX, value = policy, on = on, off = off,
            risk = RiskLevel.LOW, admin = true,
            explanation = "$desc This sets the documented Firefox enterprise policy $policy to $on for every user on this PC. " +
                "${if (note.isNotBlank()) "$note " else ""}Firefox reads its policies at startup, so restart Firefox to apply it. " +
                "Revert restores the previous value or removes the value when it was not set before applying.",
            recommended = false, impact = ImpactLevel.NONE, windows = "Windows 10 / 11",
            tags = listOf("browser", "firefox", "privacy", "policy"),
        )
        add(fx("form_history_off", "Turn off Firefox form history", "Stop Firefox saving what you type in forms.", "DisableFormHistory"))
        add(fx("password_reveal_off", "Stop Firefox revealing saved passwords", "Hide the reveal-password button in Firefox's password manager.", "DisablePasswordReveal"))
        add(fx("default_check_off", "Stop Firefox asking to be the default browser", "Stop Firefox checking whether it is the default browser.", "DontCheckDefaultBrowser"))
        add(fx("offer_save_logins_off", "Stop Firefox offering to save passwords", "Stop Firefox asking to save logins.", "OfferToSaveLogins", on = "false", off = "true", note = "Saved logins are not deleted."))
        add(fx("password_manager_off", "Turn off the Firefox password manager", "Disable saving and filling passwords in Firefox.", "PasswordManagerEnabled", on = "false", off = "true"))
        add(fx("search_suggest_off", "Turn off Firefox search suggestions", "Stop Firefox sending address-bar typing to the search provider for suggestions.", "SearchSuggestEnabled", on = "false", off = "true"))
        add(fx("block_about_addons", "Block Firefox add-on management page", "Block the about:addons page in Firefox.", "BlockAboutAddons"))
        add(fx("block_about_config", "Block Firefox advanced configuration page", "Block the about:config page in Firefox.", "BlockAboutConfig"))
        add(fx("block_about_profiles", "Block Firefox profile management page", "Block the about:profiles page in Firefox.", "BlockAboutProfiles"))
        add(fx("block_about_support", "Block Firefox troubleshooting page", "Block the about:support page in Firefox.", "BlockAboutSupport"))
        add(fx("devtools_off", "Turn off Firefox developer tools", "Disable the built-in developer tools in Firefox.", "DisableDeveloperTools"))
        add(fx("forget_button_off", "Hide the Firefox Forget button", "Remove the Forget button from the Firefox toolbar.", "DisableForgetButton"))
        add(fx("private_browsing_off", "Disable Firefox private browsing", "Turn off private browsing windows in Firefox.", "DisablePrivateBrowsing"))
        add(fx("profile_import_off", "Stop Firefox importing data from other browsers", "Disable the profile import wizard in Firefox.", "DisableProfileImport"))
        add(fx("profile_refresh_off", "Disable Firefox profile refresh", "Stop the Firefox Refresh feature from resetting the profile.", "DisableProfileRefresh"))
        add(fx("screenshots_off", "Turn off Firefox screenshots", "Disable the built-in Firefox Screenshots tool.", "DisableFirefoxScreenshots"))
        add(fx("default_bookmarks_off", "Do not create Firefox default bookmarks", "Stop Firefox adding its default set of bookmarks to new profiles.", "NoDefaultBookmarks"))
        add(fx("downloads_temp", "Download Firefox files to the temp folder first", "Save Firefox downloads to the temporary folder before moving them to the destination.", "StartDownloadsInTempDirectory"))
        add(fx("hardware_accel_off", "Turn off Firefox hardware acceleration", "Disable GPU compositing and video decoding acceleration in Firefox.", "HardwareAcceleration", on = "false", off = "true", note = "This can fix graphics glitches on some drivers but raises CPU use and can lower video and page performance."))
    }
}
