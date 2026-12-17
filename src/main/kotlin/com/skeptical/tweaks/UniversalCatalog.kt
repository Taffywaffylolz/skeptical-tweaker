package com.skeptical.tweaks

/**
 * Extra standard Windows 10/11 components that are not always present in the bundled catalog
 * snapshot (for example Hyper-V, WSL, IIS or Message Queuing services and features that were
 * disabled on the PC where the snapshot was taken). They are standard Windows components, so a
 * packaged build offers them on every Windows 10/11 PC. Tweaks whose component is absent on the
 * target PC are shown as Unavailable by the engine, never as an error.
 */
object UniversalCatalog {
    val services: List<StaticResources.ServiceDto> = listOf(
        StaticResources.ServiceDto("vmcompute", "Hyper-V Host Compute Service", "Manual", "Provides the Hyper-V host compute service for virtual machines and Windows Sandbox."),
        StaticResources.ServiceDto("vmms", "Hyper-V Virtual Machine Management", "Manual", "Manages virtual machines on a Hyper-V host."),
        StaticResources.ServiceDto("LxssManager", "LxssManager", "Manual", "Windows Subsystem for Linux (WSL) management service."),
        StaticResources.ServiceDto("WslService", "WSL Service", "Manual", "Runs Windows Subsystem for Linux distributions installed from the Microsoft Store."),
        StaticResources.ServiceDto("WAS", "Windows Process Activation Service", "Manual", "Hosts IIS application pools and worker processes."),
        StaticResources.ServiceDto("W3SVC", "World Wide Web Publishing Service", "Manual", "Provides web server hosting for Internet Information Services (IIS)."),
        StaticResources.ServiceDto("MSMQ", "Message Queuing", "Manual", "Provides message queuing for distributed applications."),
        StaticResources.ServiceDto("MQTriggers", "Message Queuing Triggers", "Manual", "Runs rules on messages in Message Queuing queues."),
        StaticResources.ServiceDto("SmbWitness", "SMB Witness Service", "Manual", "Coordinates SMB transparent failover for file shares."),
        StaticResources.ServiceDto("NfsClnt", "Client for NFS", "Manual", "Allows this PC to access files on Network File System (NFS) shares."),
        StaticResources.ServiceDto("sshd", "OpenSSH SSH Server", "Manual", "Accepts incoming SSH connections when the optional OpenSSH Server capability is installed."),
        StaticResources.ServiceDto("SNMP", "SNMP Service", "Manual", "Provides Simple Network Management Protocol agent service when the SNMP feature is installed."),
    )

    val tasks: List<StaticResources.TaskDto> = listOf(
        StaticResources.TaskDto("\\Microsoft\\Windows\\Application Experience\\", "AitAgent"),
        StaticResources.TaskDto("\\Microsoft\\Windows\\Customer Experience Improvement Program\\", "KernelCeipTask"),
        StaticResources.TaskDto("\\Microsoft\\Windows\\Shell\\", "FamilySafetyUpload"),
    )

    val logs: List<StaticResources.LogDto> = listOf(
        StaticResources.LogDto("Microsoft-Windows-GroupPolicy/Operational", "Operational", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-WMI-Activity/Error", "Error", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-Kernel-Processor-Power/Diagnostic", "Diagnostic", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-SMBServer/Operational", "Operational", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-SMBClient/Operational", "Operational", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-Backup/Operational", "Operational", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-SystemRestore/Operational", "Operational", 1L * 1024 * 1024, true),
        StaticResources.LogDto("Microsoft-Windows-ComponentServicing/Operational", "Operational", 1L * 1024 * 1024, true),
    )

    val features: List<StaticResources.FeatureDto> = listOf(
        StaticResources.FeatureDto("Microsoft-Hyper-V-All", "Disabled"),
        StaticResources.FeatureDto("Microsoft-Hyper-V", "Disabled"),
        StaticResources.FeatureDto("Microsoft-Hyper-V-Tools-All", "Disabled"),
        StaticResources.FeatureDto("Microsoft-Hyper-V-Management-PowerShell", "Disabled"),
        StaticResources.FeatureDto("Microsoft-Hyper-V-Management-Clients", "Disabled"),
        StaticResources.FeatureDto("Containers", "Disabled"),
        StaticResources.FeatureDto("Containers-DisposableClientVM", "Disabled"),
        StaticResources.FeatureDto("SNMP", "Disabled"),
    )

    val extraBloatware: List<String> = listOf(
        "Microsoft.MSPaint",
        "Microsoft.XboxSpeechToTextOverlay",
        "Microsoft.BingFinance",
        "Microsoft.BingSports",
        "Microsoft.BingFoodAndDrink",
        "Microsoft.BingHealthAndFitness",
        "Microsoft.BingTravel",
        "Microsoft.WindowsReadingList",
        "Microsoft.Whiteboard",
        "MicrosoftCorporationII.MicrosoftFamily",
        "Microsoft.Windows.Weather",
        "Microsoft.Windows.SkyDrive",
        "Microsoft.Windows.Cortana",
        "Microsoft.XboxIdentityProvider",
        "Microsoft.VP9VideoExtensions",
        "Microsoft.WebMediaExtensions",
        "Microsoft.WebpImageExtension",
        "Microsoft.RawImageExtension",
        "Microsoft.AV1VideoExtension",
        "Microsoft.HEVCVideoExtension",
        "Microsoft.MPEG2VideoExtension",
    )
}
