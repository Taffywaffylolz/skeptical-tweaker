package com.skeptical.services

/** Kinds of item shown on the Debloat page. */
enum class BloatKind(val label: String) {
    APP_PACKAGE("App package"),
    PROGRAM("Program"),
    SERVICE("Service"),
    TASK("Scheduled task"),
    FEATURE("Windows feature"),
}

/**
 * One curated bloat item. [key] is the lower-case match value for its kind:
 * exact/prefix package name, program name keyword, service name, task path+name fragment,
 * or feature name.
 */
data class BloatDef(
    val kind: BloatKind,
    val key: String,
    val name: String,
    val description: String,
    val safety: SafetyRating,
    val note: String = "",
    val exclude: List<String> = emptyList(),
)

/** Things most debloat guides remove. Only items found on this PC are listed on the page. */
object DebloatCatalog {
    val appPackages: List<BloatDef> = listOf(
        def(BloatKind.APP_PACKAGE, "microsoft.bingsearch", "Bing Search", "Web results and Bing suggestions in Windows Search.", SafetyRating.SAFE, "Start menu search still finds local apps, files and settings."),
        def(BloatKind.APP_PACKAGE, "microsoft.bingweather", "Weather", "MSN Weather app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.bingnews", "News", "MSN News app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.bingfinance", "Finance", "MSN Money app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.bingsports", "Sports", "MSN Sports app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.yourphone", "Phone Link", "Links your phone to this PC for calls, messages and photos.", SafetyRating.SAFE, "You can install Phone Link again from Microsoft Store."),
        def(BloatKind.APP_PACKAGE, "microsoftwindows.crossdevice", "Cross Device Experience", "Phone Link cross-device host package.", SafetyRating.SAFE, "Phone Link cannot connect to this PC while this package is missing."),
        def(BloatKind.APP_PACKAGE, "microsoft.copilot", "Copilot", "Windows Copilot assistant app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "clipchamp.clipchamp", "Clipchamp", "Video editor app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoftteams", "Microsoft Teams (personal)", "Personal Microsoft Teams chat app.", SafetyRating.SAFE, "Work or school Teams uses a separate installer."),
        def(BloatKind.APP_PACKAGE, "microsoft.outlookforwindows", "Outlook for Windows", "New Outlook mail app.", SafetyRating.USUALLY_SAFE, "Keep it if you read mail in Outlook. Classic Outlook is not affected."),
        def(BloatKind.APP_PACKAGE, "microsoft.zunemusic", "Media Player (Groove)", "Music player app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.zunevideo", "Movies & TV", "Video player app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.skypeapp", "Skype", "Skype messaging app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.gethelp", "Get Help", "Microsoft support app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.getstarted", "Tips", "Windows tips and welcome app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.microsoftsolitairecollection", "Solitaire Collection", "Microsoft Solitaire games.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.microsoftofficehub", "Microsoft 365 (Office) hub", "Hub app for Microsoft 365 and Office links.", SafetyRating.SAFE, "Installed desktop Office programs are not affected."),
        def(BloatKind.APP_PACKAGE, "microsoft.people", "People", "Contacts app.", SafetyRating.USUALLY_SAFE, "Contact data stays in your account and Mail apps."),
        def(BloatKind.APP_PACKAGE, "microsoft.xboxapp", "Xbox Console Companion", "Old Xbox console app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.xboxgamingoverlay", "Xbox Game Bar", "Game Bar overlay (Win+G).", SafetyRating.USUALLY_SAFE, "Win+G capture and widgets stop working."),
        def(BloatKind.APP_PACKAGE, "microsoft.xboxgameoverlay", "Game Bar overlay", "Game Bar overlay helper.", SafetyRating.USUALLY_SAFE, "Part of Xbox Game Bar."),
        def(BloatKind.APP_PACKAGE, "microsoft.gamingapp", "Xbox app", "Xbox app for Game Pass and game installs.", SafetyRating.USUALLY_SAFE, "Needed to play Game Pass games and manage Xbox game installs."),
        def(BloatKind.APP_PACKAGE, "microsoft.mixedreality.portal", "Mixed Reality Portal", "Windows Mixed Reality app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.3dbuilder", "3D Builder", "3D model builder app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.microsoft3dviewer", "3D Viewer", "Viewer for 3D models.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.print3d", "Print 3D", "3D print helper app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.wallet", "Wallet", "Old Microsoft Wallet app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.windowsalarms", "Clock", "Alarms and timers app.", SafetyRating.SAFE, "Alarms and timers live in this Store app."),
        def(BloatKind.APP_PACKAGE, "microsoft.windowsmaps", "Maps", "Offline maps app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.windowsfeedbackhub", "Feedback Hub", "Microsoft feedback app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.todos", "Microsoft To Do", "To Do task app.", SafetyRating.SAFE, "Task lists sync back from your Microsoft account when you reinstall it."),
        def(BloatKind.APP_PACKAGE, "microsoft.microsoftjournal", "Microsoft Journal", "Handwriting notes app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.oneconnect", "OneConnect", "Old mobile hotspot helper.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.windowscommunicationsapps", "Mail and Calendar", "Legacy Mail and Calendar app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.549981c3f5f10", "Cortana", "Cortana assistant app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.windows.devhome", "Dev Home", "Developer dashboard app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.powerautomatedesktop", "Power Automate", "Desktop flow automation app.", SafetyRating.SAFE),
        def(BloatKind.APP_PACKAGE, "microsoft.microsoftstickynotes", "Sticky Notes", "Sticky notes app.", SafetyRating.CAUTION, "Notes are stored on this PC. Open Sticky Notes and save anything you need before removal."),
        def(BloatKind.APP_PACKAGE, "microsoft.windowscamera", "Camera", "Camera app.", SafetyRating.USUALLY_SAFE, "Video calls in other apps keep working; the Camera app is needed for quick photos, QR codes and document scans."),
        def(BloatKind.APP_PACKAGE, "microsoft.windowssoundrecorder", "Sound Recorder", "Voice recording app.", SafetyRating.SAFE),
    )

    val programs: List<BloatDef> = listOf(
        def(BloatKind.PROGRAM, "onedrive", "Microsoft OneDrive", "OneDrive cloud file sync.", SafetyRating.CAUTION, "Stops OneDrive file sync. Cloud files stay at onedrive.com; local copies in your OneDrive folder are not deleted."),
        def(BloatKind.PROGRAM, "microsoft edge update", "Microsoft Edge Update", "Update service for Microsoft Edge.", SafetyRating.CAUTION, "Remove Microsoft Edge itself instead if you do not want the browser."),
        def(BloatKind.PROGRAM, "microsoft edge", "Microsoft Edge", "Microsoft Edge browser.", SafetyRating.CAUTION, "Edge is the default browser. Windows Update may put it back on some builds. Keep Edge WebView2 Runtime: other apps use it.", exclude = listOf("webview2", "update")),
        def(BloatKind.PROGRAM, "microsoft teams", "Microsoft Teams (classic)", "Classic Microsoft Teams desktop app.", SafetyRating.USUALLY_SAFE, "You can reinstall Teams from Microsoft if you need it."),
        def(BloatKind.PROGRAM, "copilot", "Microsoft Copilot", "Microsoft Copilot desktop app.", SafetyRating.USUALLY_SAFE),
        def(BloatKind.PROGRAM, "skype", "Skype", "Skype desktop app.", SafetyRating.SAFE),
        def(BloatKind.PROGRAM, "bing", "Bing desktop apps", "Bing Bar, Bing Wallpaper or other Bing desktop extras.", SafetyRating.SAFE),
        def(BloatKind.PROGRAM, "mcafee", "McAfee software", "Preinstalled McAfee trial or scan tool.", SafetyRating.CAUTION, "Security software. Windows Security (Defender) turns on again after removal."),
        def(BloatKind.PROGRAM, "norton", "Norton software", "Preinstalled Norton trial or scan tool.", SafetyRating.CAUTION, "Security software. Windows Security (Defender) turns on again after removal."),
    )

    val services: List<BloatDef> = listOf(
        def(BloatKind.SERVICE, "diagtrack", "Connected User Experiences and Telemetry", "Windows diagnostic data service.", SafetyRating.SAFE, "Diagnostic history and feedback uploads stop. Windows still collects the required diagnostic data it needs."),
        def(BloatKind.SERVICE, "dmwappushservice", "WAP Push Message Routing", "Device management push message service.", SafetyRating.SAFE),
        def(BloatKind.SERVICE, "mapsbroker", "Downloaded Maps Manager", "Starts the offline maps downloader.", SafetyRating.SAFE, "Offline maps will not update automatically."),
        def(BloatKind.SERVICE, "retaildemo", "Retail Demo Service", "Store demo mode for display PCs.", SafetyRating.SAFE),
        def(BloatKind.SERVICE, "wersvc", "Windows Error Reporting", "Sends crash and error reports to Microsoft.", SafetyRating.USUALLY_SAFE, "Crash reports stay local and are not sent."),
        def(BloatKind.SERVICE, "fax", "Fax", "Fax sending and receiving.", SafetyRating.SAFE),
        def(BloatKind.SERVICE, "remoteregistry", "Remote Registry", "Lets remote users change this PC's registry.", SafetyRating.SAFE, "Windows disables this service by default."),
        def(BloatKind.SERVICE, "wisvc", "Windows Insider Service", "Windows Insider Preview enrolment service.", SafetyRating.SAFE, "You cannot join Windows Insider builds while it is disabled."),
        def(BloatKind.SERVICE, "xblauthmanager", "Xbox Live Auth Manager", "Xbox Live sign-in service.", SafetyRating.USUALLY_SAFE, "Xbox app sign-in and some Xbox games stop working."),
        def(BloatKind.SERVICE, "xblgamesave", "Xbox Live Game Save", "Syncs Xbox cloud saves.", SafetyRating.USUALLY_SAFE, "Xbox cloud saves stop syncing."),
        def(BloatKind.SERVICE, "xboxnetapisvc", "Xbox Live Networking Service", "Xbox Live networking service.", SafetyRating.USUALLY_SAFE, "Xbox Live multiplayer and networking stop working."),
        def(BloatKind.SERVICE, "sysmain", "SysMain (Superfetch)", "Prefetches programs into RAM to speed up launch.", SafetyRating.CAUTION, "On hard drives this service helps launch speed. On SSDs it can be disabled, but the gain is small."),
        def(BloatKind.SERVICE, "wsearch", "Windows Search", "Indexes files for Start menu and File Explorer search.", SafetyRating.CAUTION, "Start menu and File Explorer search become slow or incomplete."),
        def(BloatKind.SERVICE, "dosvc", "Delivery Optimization", "Shares Windows Update downloads between PCs.", SafetyRating.USUALLY_SAFE, "Windows Update still works but may download more from the internet."),
        def(BloatKind.SERVICE, "tzautoupdate", "Auto Time Zone Updater", "Sets the time zone automatically.", SafetyRating.USUALLY_SAFE, "Set your time zone manually in Settings > Time & language."),
    )

    val tasks: List<BloatDef> = listOf(
        def(BloatKind.TASK, "application experience\\microsoft compatibility appraiser", "Microsoft Compatibility Appraiser", "Checks app and driver compatibility for Windows upgrades.", SafetyRating.SAFE, "Windows upgrade checks may take longer to report."),
        def(BloatKind.TASK, "application experience\\programdataupdater", "Program Data Updater", "Collects program data for compatibility telemetry.", SafetyRating.SAFE),
        def(BloatKind.TASK, "customer experience improvement program\\consolidator", "CEIP Consolidator", "Sends Customer Experience Improvement Program data.", SafetyRating.SAFE),
        def(BloatKind.TASK, "customer experience improvement program\\usbceip", "USB CEIP", "Collects USB usage statistics for Microsoft.", SafetyRating.SAFE),
        def(BloatKind.TASK, "feedback\\siuf\\dmclient", "Feedback SIUF", "Sends feedback and diagnostic uploads.", SafetyRating.SAFE),
        def(BloatKind.TASK, "diskdiagnostic\\microsoft-windows-diskdiagnosticdatacollector", "Disk Diagnostic Data Collector", "Collects disk failure diagnostic data for Microsoft.", SafetyRating.SAFE),
        def(BloatKind.TASK, "windows error reporting\\queuereporting", "Windows Error Reporting Queue", "Uploads queued crash reports.", SafetyRating.USUALLY_SAFE, "Crash reports stay local and are not sent."),
        def(BloatKind.TASK, "maps\\mapstoasttask", "Maps Toast Task", "Shows Maps app suggestions.", SafetyRating.SAFE),
        def(BloatKind.TASK, "maps\\mapsupdatetask", "Maps Update Task", "Updates offline maps in the background.", SafetyRating.SAFE),
        def(BloatKind.TASK, "autochk\\proxy", "Autochk Proxy", "Runs autochk checks at logon.", SafetyRating.USUALLY_SAFE),
    )

    val features: List<BloatDef> = listOf(
        def(BloatKind.FEATURE, "workfolders-client", "Work Folders Client", "Work Folders sync client.", SafetyRating.SAFE, "Work or school Work Folders stop syncing."),
        def(BloatKind.FEATURE, "directplay", "DirectPlay", "Old game networking API.", SafetyRating.USUALLY_SAFE, "Some old games need DirectPlay."),
        def(BloatKind.FEATURE, "smb1protocol", "SMB 1.0/CIFS File Sharing", "Old network file sharing protocol.", SafetyRating.USUALLY_SAFE, "Very old NAS drives and network shares may not connect."),
        def(BloatKind.FEATURE, "faxservicesclientpackage", "Windows Fax and Scan", "Fax and scan tools.", SafetyRating.SAFE),
        def(BloatKind.FEATURE, "internet-explorer-optional-amd64", "Internet Explorer 11", "Legacy Internet Explorer browser.", SafetyRating.SAFE, "Very old sites and apps that need IE stop working."),
    )

    val all: List<BloatDef> = appPackages + programs + services + tasks + features

    private fun def(kind: BloatKind, key: String, name: String, description: String, safety: SafetyRating, note: String = "", exclude: List<String> = emptyList()) =
        BloatDef(kind, key.lowercase(), name, description, safety, note, exclude.map { it.lowercase() })

    /** App package definition: exact package name or a name that starts with the key plus a dot. */
    fun appPackageDef(packageName: String): BloatDef? {
        val n = packageName.lowercase()
        return appPackages.firstOrNull { n == it.key || n.startsWith(it.key + ".") }
    }

    fun programDef(displayName: String): BloatDef? {
        val n = displayName.lowercase()
        return programs.firstOrNull { def ->
            n.contains(def.key) && def.exclude.none { n.contains(it) }
        }
    }

    fun serviceDef(serviceName: String): BloatDef? {
        val n = serviceName.lowercase()
        return services.firstOrNull { it.key == n }
    }

    fun taskDef(taskPath: String, taskName: String): BloatDef? {
        val path = taskPath.ifBlank { "\\" }.let { if (it.endsWith("\\")) it else "$it\\" }
        val full = (path + taskName).lowercase()
        return tasks.firstOrNull { full.contains(it.key) }
    }

    fun featureDef(featureName: String): BloatDef? {
        val n = featureName.lowercase()
        return features.firstOrNull { it.key == n }
    }
}
