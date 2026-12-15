package com.skeptical.tweaks

/**
 * Safety policy for Windows service tweaks. Essential operating-system services, security
 * services and update components are never offered for disabling. Per-user template
 * instances are also skipped because they are managed by Windows per session.
 */
object ServicePolicy {
    private val essential = setOf(
        "rpcss", "rpceptmapper", "dcomlaunch", "power", "plugplay", "brokerinfrastructure",
        "systemeventsbroker", "lsm", "samss", "gpsvc", "keyiso", "cryptsvc", "eventlog",
        "eventsystem", "schedule", "sens", "winmgmt", "profsvc", "usermanager", "nsi",
        "netprofm", "nlasvc", "wcmsvc", "dhcp", "dnscache", "lanmanworkstation", "lanmanserver",
        "themes", "audiosrv", "audioendpointbuilder", "coremessagingregistrar", "staterepository",
        "wlanSvc".lowercase(), "winhttpautoproxysvc", "appinfo", "appxsvc", "clipsvc", "licenseManager".lowercase(),
        "storsvc", "fontcache", "camsvc", "tokenbroker", "dispbrokerdesktopsvc", "systemeventsbroker",
        "deviceassociationbroker".lowercase()
    )

    private val securityAndUpdate = setOf(
        "windefend", "wdnissvc", "securityhealthservice", "wscsvc", "mpssvc", "bfe", "sense",
        "sgrmbroker", "webthreatdefsvc", "webthreatdefusersvc", "mdcoreSvc".lowercase(), "wuauserv",
        "trustedinstaller", "usosvc", "waasmedicsvc", "bits", "licensemanager", "clipsvc"
    )

    private val protectedNames: Set<String> = (essential + securityAndUpdate).map { it.lowercase() }.toSet()

    private val knownSafe = setOf(
        "diagtrack", "dmwappushservice", "mapsbroker", "retaildemo", "fax", "xblauthmanager",
        "xblgamesave", "xboxgipsvc", "xboxnetapisvc", "sysmain", "wsearch", "wersvc", "pcasvc",
        "trkwks", "remoteregistry", "ssdpsrv", "upnphost", "wmpnetworksvc", "wpnsvc",
        "ajrouter", "alg", "appidsvc", "axinstsv", "bthavctpsvc", "certpropsvc", "comsysapp",
        "dmwappushservice", "dsmsvc", "dusmsvc", "embeddedmode", "entappsvc", "geolocation",
        "icssvc", "lms", "messaging", "netlogon", "pimindexmaintenanceSvc".lowercase(), "qwave",
        "rasman", "remoteaccess", "scardsvr", "scdevicenum", "scpolicysvc", "seclogon", "sharedaccess",
        "smbhelper", "snmp", "specialadministrationconsole", "ssdpsrv", "stisvc", "upnphost",
        "walletSvc".lowercase(), "wbengine", "wcncsvc", "webclient", "wecsvc", "wercplsupport",
        "wfdsconmgrsvc", "wiasrpc", "wlidsvc", "wlpasvc", "wmmsvc", "wmpnetworksvc", "wpcmonSvc".lowercase(),
        "wpdBusEnum".lowercase(), "wsearch", "wwansvc", "xblauthmanager"
    )

    private val perUserTemplate = Regex("_[0-9a-fA-F]{6}$")

    fun isProtected(name: String): Boolean = name.lowercase() in protectedNames
    fun isPerUserTemplate(name: String): Boolean = perUserTemplate.containsMatchIn(name)
    fun isKnownSafe(name: String): Boolean = name.lowercase() in knownSafe

    /** A short, truthful explanation of what disabling this service affects. */
    fun explanationFor(name: String, displayName: String): String {
        return when (name.lowercase()) {
            "diagtrack" -> "Stops the Connected User Experiences and Telemetry service. Windows sends less diagnostic data and performs fewer background telemetry uploads. Security telemetry through Defender is handled by separate services and is not changed."
            "dmwappushservice" -> "Stops the WAP Push message routing service. This legacy device-management service is not needed on most home PCs."
            "sysmain" -> "Stops SysMain (formerly Superfetch), which preloads frequently used programs into RAM. On hard drives this can reduce background disk activity. On SSDs and fast systems the benefit is usually small or negligible; some programs may open slightly slower after a reboot."
            "wsearch" -> "Stops Windows Search indexing. This reduces background disk and CPU activity while files are indexed. Start menu file search, Outlook search and Explorer content search become slower or unavailable. On SSDs the performance gain is usually small."
            "mapsbroker" -> "Stops the Downloaded Maps Manager, which only runs when a downloaded offline map is used. Safe to disable unless offline maps are needed."
            "retaildemo" -> "Stops Retail Demo mode, a store display feature that is not used on a personal PC."
            "wersvc" -> "Stops Windows Error Reporting. Fewer crash-report uploads run in the background. Error reports are no longer sent to Microsoft or app vendors."
            "pcasvc" -> "Stops the Program Compatibility Assistant. It will no longer watch for known compatibility problems in older programs. Most users do not notice the difference."
            "fax" -> "Stops the Fax service. Sending and receiving faxes through Windows is no longer available. Most users do not use this feature."
            "xblauthmanager", "xblgamesave", "xboxgipsvc", "xboxnetapisvc" -> "Stops an Xbox Live / Xbox accessory service. Games and apps that use Xbox Live, Xbox Game Pass or Xbox controllers may lose sign-in, cloud saves or accessory support. Revert before using those features."
            "trkwks" -> "Stops the Distributed Link Tracking Client. Shortcuts and files moved between NTFS volumes are no longer tracked automatically. This has no effect on local file access."
            "remoteregistry" -> "Stops the Remote Registry service. Remote computers can no longer read this PC's registry. Local programs are unaffected. This is also a useful security hardening step."
            "ssdpsrv", "upnphost" -> "Stops the SSDP Discovery / UPnP Device Host service. DLNA media sharing and some network device discovery features stop working."
            "wmpnetworksvc" -> "Stops Windows Media Player Network Sharing. Media streaming from this PC to other devices stops. Local playback keeps working."
            "wpnservice" -> "Stops the Windows Push Notifications system service. Some app notifications, including mail and calendar alerts, may not arrive. The Start menu and Action Center keep working."
            "spoolsv" -> "Stops the Print Spooler. Printing and Faxing from this PC stop working until the service is started again. This also reduces exposure to print-spooler vulnerabilities when no printer is used."
            "remoteaccess", "rasman" -> "Stops Remote Access Connection Manager components. VPN and dial-up connections created with Windows may stop working."
            "sharedaccess" -> "Stops Internet Connection Sharing. Other devices can no longer share this PC's internet connection."
            "seclogon" -> "Stops Secondary Logon. 'Run as different user' no longer works. Normal UAC elevation is handled by AppInfo and is not changed."
            "scardsvr", "scdevicenum", "scpolicysvc" -> "Stops a smart card service. Smart card logon and smart card readers stop working. Safe to disable if no smart card is used."
            "bthavctpsvc" -> "Stops the Bluetooth AVCTP service. Some Bluetooth audio/video remote-control features stop working."
            else -> "Stops the $displayName service. Programs or hardware that depend on it may stop working. Enable it again if you notice a missing feature."
        }
    }
}
