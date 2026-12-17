package com.skeptical.tweaks

import com.skeptical.models.AppxSpec
import com.skeptical.models.CapabilitySpec
import com.skeptical.models.EventLogSpec
import com.skeptical.models.FeatureSpec
import com.skeptical.models.ImpactLevel
import com.skeptical.models.LogAction
import com.skeptical.models.RiskLevel
import com.skeptical.models.ScheduledTaskSpec
import com.skeptical.models.ServiceSpec
import com.skeptical.models.ServiceStartMode
import com.skeptical.models.TaskAction
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.util.AppLogger
import java.security.MessageDigest

object StaticTweakFactory {
    fun safeId(value: String, max: Int = 48): String {
        val cleaned = value.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(max).ifBlank { "item" }
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }.take(8)
        return "${cleaned}_$digest"
    }

    // ------------------------------------------------------------------ services

    fun serviceTweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (svc in StaticResources.services) {
            if (ServicePolicy.isProtected(svc.name) || ServicePolicy.isPerUserTemplate(svc.name)) continue
            val defaultDescription = svc.description.ifBlank { "Windows service ${svc.displayName}." }
            val safe = ServicePolicy.isKnownSafe(svc.name)

            val manual = ServiceSpec(svc.name, svc.displayName, ServiceStartMode.MANUAL)
            out += Tweak(
                id = "service.manual.${safeId(svc.name)}",
                name = "Set ${svc.displayName} to Manual",
                description = "Start ${svc.displayName} only when Windows or an app requests it.",
                category = TweakCategory.SERVICES,
                explanation = "Changes the service startup type from its current value to Manual (demand start). " +
                    "The service stays installed and can still start when a program requests it. " +
                    "The standard Windows default is ${svc.defaultStart}. If the service is not installed on the target PC the tweak is shown as Unavailable. Revert restores the startup type captured before applying.",
                benefits = listOf("Avoids starting the service automatically at boot", "Keeps the service available on demand"),
                requirements = listOf("Administrator privileges", "Service: ${svc.name}"),
                risk = if (safe) RiskLevel.LOW else RiskLevel.MEDIUM,
                requiresAdmin = true,
                spec = manual,
                source = TweakSource.SERVICE,
                impact = ImpactLevel.LOW,
                recommended = safe,
                defaultConfig = "${svc.defaultStart} (standard Windows default for ${svc.name})",
                tags = listOf("service", "startup", svc.name.lowercase(), "manual"),
            )

            out += Tweak(
                id = "service.disable.${safeId(svc.name)}",
                name = "Disable ${svc.displayName}",
                description = "Set ${svc.displayName} to Disabled so it does not start automatically.",
                category = TweakCategory.SERVICES,
                explanation = ServicePolicy.explanationFor(svc.name, svc.displayName) +
                    " Service description: $defaultDescription Revert restores the startup type captured before applying; the service is never deleted.",
                benefits = listOf(
                    "Prevents the service from starting at boot",
                    "Can reduce idle memory and CPU use when the service would otherwise run",
                ),
                requirements = listOf("Administrator privileges", "Service: ${svc.name}"),
                risk = if (safe) RiskLevel.LOW else RiskLevel.MEDIUM,
                requiresAdmin = true,
                spec = ServiceSpec(svc.name, svc.displayName, ServiceStartMode.DISABLED),
                source = TweakSource.SERVICE,
                impact = ImpactLevel.LOW,
                recommended = false,
                defaultConfig = "${svc.defaultStart} (standard Windows default for ${svc.name})",
                tags = listOf("service", "background", svc.name.lowercase(), "disable"),
            )

            if (!svc.defaultStart.equals("Auto", true) && !svc.defaultStart.equals("Automatic", true)) {
                out += Tweak(
                    id = "service.auto.${safeId(svc.name)}",
                    name = "Set ${svc.displayName} to Automatic",
                    description = "Start ${svc.displayName} automatically at boot.",
                    category = TweakCategory.SERVICES,
                    explanation = "Changes the service startup type to Automatic so Windows starts ${svc.displayName} at every boot. " +
                        "This is the repair direction for services that were set to Manual or Disabled earlier: apply it if an app or Windows feature " +
                        "needs this service running and it no longer starts on its own. The change is verified in the Service Control Manager registry key and " +
                        "can be reverted to the startup type captured before applying. " +
                        ServicePolicy.explanationFor(svc.name, svc.displayName),
                    benefits = listOf("Makes sure the service starts with Windows", "Useful when an earlier tweak or guide disabled a service an app needs", "Reversible to the previous startup type"),
                    requirements = listOf("Administrator privileges", "Service: ${svc.name}"),
                    risk = if (safe) RiskLevel.LOW else RiskLevel.MEDIUM,
                    requiresAdmin = true,
                    spec = ServiceSpec(svc.name, svc.displayName, ServiceStartMode.AUTO),
                    source = TweakSource.SERVICE,
                    impact = ImpactLevel.LOW,
                    recommended = false,
                    defaultConfig = "${svc.defaultStart} (standard Windows default for ${svc.name})",
                    tags = listOf("service", "startup", svc.name.lowercase(), "automatic", "restore"),
                )
            }

            if (svc.defaultStart.equals("Auto", true) || svc.defaultStart.equals("Automatic", true)) {
                out += Tweak(
                    id = "service.delayed.${safeId(svc.name)}",
                    name = "Set ${svc.displayName} to Automatic (Delayed Start)",
                    description = "Keep ${svc.displayName} automatic but start it after the main boot services.",
                    category = TweakCategory.SERVICES,
                    explanation = "Changes the service startup type to Automatic (Delayed Start). The service still starts automatically, " +
                        "but Windows waits until the other automatic services and the desktop have started. This can shorten the time to a usable desktop " +
                        "when many services start at once. The service usually starts a short time after sign-in. " +
                        ServicePolicy.explanationFor(svc.name, svc.displayName) + " Revert restores the startup type captured before applying.",
                    benefits = listOf("Reduces startup contention during boot", "Keeps the service starting automatically shortly after sign-in"),
                    requirements = listOf("Administrator privileges", "Service: ${svc.name}"),
                    risk = if (safe) RiskLevel.LOW else RiskLevel.MEDIUM,
                    requiresAdmin = true,
                    spec = ServiceSpec(svc.name, svc.displayName, ServiceStartMode.AUTO, delayedAuto = true),
                    source = TweakSource.SERVICE,
                    impact = ImpactLevel.LOW,
                    recommended = safe,
                    defaultConfig = "${svc.defaultStart} (standard Windows default for ${svc.name})",
                    tags = listOf("service", "startup", "delayed", svc.name.lowercase()),
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------------ scheduled tasks

    private fun taskProtected(path: String, name: String): Boolean {
        val full = (path + name).lowercase()
        return full.contains("\\windows defender\\") || full.contains("\\updateorchestrator\\") ||
            full.contains("\\windowsupdate\\") || full.contains("waasmedic") || full.contains("\\defrag\\") && full.contains("scheduleddefrag")
    }

    private fun taskCategory(path: String, name: String): TweakCategory {
        val full = (path + name).lowercase()
        return when {
            full.contains("application experience") || full.contains("customer experience") ||
                full.contains("feedback") || full.contains("windows error reporting") ||
                full.contains("diagnostic") || full.contains("telemetry") -> TweakCategory.TELEMETRY
            full.contains("\\microsoft\\windows\\shell\\") || full.contains("maintenance") -> TweakCategory.BACKGROUND_APPS
            else -> TweakCategory.BACKGROUND_APPS
        }
    }

    private fun friendlyTaskName(name: String): String =
        name.replace(Regex("\\{[0-9A-Fa-f\\-]{20,}}"), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { name }

    fun taskTweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        val seen = HashSet<String>()
        for (task in StaticResources.tasks) {
            val path = task.taskPath.ifBlank { "\\" }.let { if (it.endsWith("\\")) it else "$it\\" }
            val full = path + task.taskName
            if (!seen.add(full.lowercase())) continue
            if (taskProtected(path, task.taskName)) continue
            val friendly = friendlyTaskName(task.taskName)
            val category = taskCategory(path, task.taskName)
            val catId = safeId(full)

            out += Tweak(
                id = "task.disable.$catId",
                name = "Disable task: $friendly",
                description = "Stop the scheduled task $full from running automatically.",
                category = category,
                explanation = "Sets the scheduled task to Disabled. The task definition and its trigger stay in place. " +
                    "Startup or background load only drops if this task actually runs on this PC. Revert returns the task to its earlier state (enabled or disabled).",
                benefits = listOf("Prevents the task from running in the background", "Keeps the task definition so it can be restored easily"),
                requirements = listOf("Administrator privileges", "Task: $full"),
                risk = RiskLevel.LOW,
                requiresAdmin = true,
                spec = ScheduledTaskSpec(path, task.taskName, TaskAction.DISABLE),
                source = TweakSource.SCHEDULED_TASK,
                impact = ImpactLevel.LOW,
                recommended = category == TweakCategory.TELEMETRY,
                defaultConfig = "Task enabled (default Windows configuration)",
                tags = listOf("task", "scheduler", "background", "scheduled", safeId(task.taskName, 24)),
            )

            out += Tweak(
                id = "task.delete.$catId",
                name = "Remove task: $friendly",
                description = "Unregister the scheduled task $full. A full XML backup is stored before removal.",
                category = category,
                explanation = "Exports the complete task definition to a backup, then removes the task from Task Scheduler. " +
                    "Removing a task has the same runtime effect as disabling it, but it also removes the entry from Task Scheduler. " +
                    "Revert recreates the task from the saved XML definition, including its triggers and settings.",
                benefits = listOf("Stops the task from running", "Removes leftover scheduled task entries", "Reversible from the saved XML backup"),
                requirements = listOf("Administrator privileges", "Task: $full"),
                risk = RiskLevel.MEDIUM,
                requiresAdmin = true,
                spec = ScheduledTaskSpec(path, task.taskName, TaskAction.DELETE),
                source = TweakSource.SCHEDULED_TASK,
                impact = ImpactLevel.LOW,
                recommended = false,
                defaultConfig = "Task registered and enabled by default",
                tags = listOf("task", "scheduler", "remove", "background"),
            )
        }
        return out
    }

    // ------------------------------------------------------------------ event logs

    private val protectedLogs = setOf(
        "system", "application", "security", "setup", "windows powershell", "key management service",
        "hardwareevents", "forwardedevents", "microsoft-windows-windows defender/operational",
        "microsoft-windows-windows defender/whc", "microsoft-windows-security-mitigations/operational",
        "microsoft-windows-codeintegrity/operational", "microsoft-windows-applocker/exe and dll",
    )

    fun isProtectedLog(channel: String): Boolean {
        val l = channel.lowercase()
        return l in protectedLogs || l.contains("defender") || l.contains("security") || l.contains("applocker")
    }

    fun logTweaks(logs: List<StaticResources.LogDto> = StaticResources.logs): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (log in logs) {
            if (isProtectedLog(log.logName)) continue
            val catId = safeId(log.logName)
            val label = log.logName.removePrefix("Microsoft-Windows-")
            out += Tweak(
                id = "log.disable.$catId",
                name = "Disable event log: $label",
                description = "Disable the ${log.logName} event channel.",
                category = TweakCategory.PRIVACY,
                explanation = "Disables the Windows event log channel ${log.logName}. Events are no longer written to this channel, " +
                    "so its diagnostic data is not recorded and its log file does not grow. Disabling a log usually has little or no measurable effect on speed. " +
                    "Do not disable logs that you or your support tools need for troubleshooting. Revert enables the channel again.",
                benefits = listOf("Less diagnostic data written to disk", "Reduces log growth for this channel", "No measurable speed gain on most systems"),
                requirements = listOf("Administrator privileges", "Event log channel: ${log.logName}"),
                risk = RiskLevel.LOW,
                requiresAdmin = true,
                spec = EventLogSpec(log.logName, LogAction.DISABLE),
                source = TweakSource.EVENT_LOG,
                impact = ImpactLevel.NONE,
                recommended = false,
                defaultConfig = "Channel ${if (log.isEnabled) "enabled" else "disabled"} in the catalog reference; typical maximum size ${com.skeptical.util.Format.bytes(log.maxSizeBytes)}",
                tags = listOf("eventlog", "logging", "privacy", "diagnostics"),
            )
            if (log.isEnabled && log.maxSizeBytes > 512L * 1024L) {
                val targetSize = if (log.maxSizeBytes > 4L * 1024 * 1024) 1024L * 1024L else 512L * 1024L
                val targetLabel = com.skeptical.util.Format.bytes(targetSize, 0)
                out += Tweak(
                    id = "log.size.$catId",
                    name = "Limit log size: $label ($targetLabel)",
                    description = "Limit the ${log.logName} event log to $targetLabel.",
                    category = TweakCategory.MAINTENANCE,
                    explanation = "Sets the maximum size of ${log.logName} to $targetLabel (the catalog reference value is ${com.skeptical.util.Format.bytes(log.maxSizeBytes)}; the tweak reads the real value on the target PC before changing it). " +
                        "Older records are overwritten sooner. This frees a small amount of disk space; on a modern SSD the benefit is negligible. " +
                        "It can remove older diagnostic records you might need for troubleshooting. Revert restores the previous maximum size captured before applying.",
                    benefits = listOf("Caps disk use for this log channel", "Keeps recent events while limiting historical growth", "Disk savings are small on most systems"),
                    requirements = listOf("Administrator privileges", "Event log channel: ${log.logName}"),
                    risk = RiskLevel.LOW,
                    requiresAdmin = true,
                    spec = EventLogSpec(log.logName, LogAction.SET_MAX_SIZE, targetSize),
                    source = TweakSource.EVENT_LOG,
                    impact = ImpactLevel.LOW,
                    recommended = false,
                    defaultConfig = "Typical maximum size ${com.skeptical.util.Format.bytes(log.maxSizeBytes)}",
                    tags = listOf("eventlog", "storage", "log-size"),
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------------ optional features & capabilities

    private val protectedFeatures = setOf(
        "netfx4-advsrvs", "netfx3", "microsoftwindowspowershellv2root", "microsoftwindowspowershellv2",
        "windows-defender-default-definitions", "searchengine-client-package",
        "printing-printtopdfservices-features", "printing-foundation-features",
        "printing-foundation-internetprinting-client", "printing-xpsservices-features",
        "microsoft-remotedesktopconnection", "mediaplayback",
    )

    fun featureTweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (f in StaticResources.features) {
            val name = f.featureName
            val lower = name.lowercase()
            val blocked = if (lower in protectedFeatures.map { it.lowercase() }) {
                "Protected feature: disabling it can break .NET, printing, PowerShell, search or other core Windows functions."
            } else null
            val isEnabled = f.state == "Enabled"
            out += Tweak(
                id = "feature.disable.${safeId(name)}",
                name = "Disable Windows feature: ${featureLabel(name)}",
                description = "Disable the optional Windows feature $name.",
                category = TweakCategory.WINDOWS_PERFORMANCE,
                explanation = "Disables the Windows optional feature $name with DISM. " +
                    "It is unavailable when the feature is not enabled on this PC. Disabling an optional feature removes its components from the active installation and can free disk space; " +
                    "some features require a restart. Revert enables the feature again (a restart may be needed). " +
                    "State in the Windows catalog reference: ${f.state}. If the feature is not present on the target PC the tweak is shown as Unavailable. ${if (blocked != null) blocked else ""}",
                benefits = listOf("Removes an optional Windows component you do not use", "Can reduce the attack surface and disk footprint"),
                requirements = listOf("Administrator privileges", "DISM feature: $name"),
                risk = if (blocked != null) RiskLevel.HIGH else RiskLevel.MEDIUM,
                requiresAdmin = true,
                spec = FeatureSpec(name, targetEnabled = false, blockedReason = blocked),
                source = TweakSource.FEATURE,
                impact = ImpactLevel.LOW,
                recommended = false,
                defaultConfig = "Feature state in catalog reference: ${f.state}",
                tags = listOf("feature", "dism", "optional", "windows-feature", if (isEnabled) "enabled" else "disabled"),
            )
        }
        return out
    }

    private fun featureLabel(name: String): String =
        name.replace('-', ' ').replace(Regex("\\s+"), " ").trim().ifBlank { name }

    private val protectedCapabilities = setOf(
        "Windows.Client.ShellComponents", "Tools.Graphics.DirectX", "OpenSSH.Client", "OneCoreUAP.OneSync",
        "Microsoft.Windows.Notepad", "Microsoft.Windows.MSPaint", "Microsoft.Windows.WordPad",
        "Print.Fax.Scan", "Media.WindowsMediaPlayer", "MathRecognizer", "App.Support.QuickAssist",
        "Hello.Face.18967", "Hello.Face.Migration.18967", "DirectX.Configuration.Database", "Analog.Holographic.Desktop",
        "Browser.InternetExplorer", "App.WirelessDisplay.Connect", "Windows.Desktop.EMS-SAC.Tools",
    )

    fun capabilityTweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (c in StaticResources.capabilities) {
            val name = c.capabilityName
            val base = name.substringBefore("~~~~")
            val blocked = when {
                base in protectedCapabilities -> "Protected capability: this component is needed by Windows, DirectX, input, display or development workflows. It is listed for reference and cannot be removed here."
                else -> null
            }
            out += Tweak(
                id = "capability.remove.${safeId(name)}",
                name = "Remove Windows capability: ${base.replace('.', ' ')}",
                description = "Remove the optional Windows capability $base.",
                category = TweakCategory.APPLICATION,
                explanation = "Removes the optional Windows capability $name with DISM. " +
                    "The tweak is available only when the capability is installed on the target PC; otherwise it is shown as Unavailable. Catalog reference state: ${if (c.installed) "installed" else "not installed"}. " +
                    "Revert adds the capability again from Windows Update or local payload; internet access may be needed. " +
                    "${if (blocked != null) blocked else ""}",
                benefits = listOf("Removes an optional on-demand component", "Frees disk space for unused tools and features"),
                requirements = listOf("Administrator privileges", "DISM capability: $name"),
                risk = if (blocked != null) RiskLevel.HIGH else RiskLevel.MEDIUM,
                requiresAdmin = true,
                spec = CapabilitySpec(name, targetPresent = false, blockedReason = blocked),
                source = TweakSource.CAPABILITY,
                impact = ImpactLevel.LOW,
                recommended = false,
                defaultConfig = "Capability state in catalog reference: ${c.state}",
                tags = listOf("capability", "dism", "optional", if (c.installed) "installed" else "not-installed"),
            )
        }
        return out
    }

    // ------------------------------------------------------------------ AppX packages

    private val removableAppx = setOf(
        "microsoft.xboxgameoverlay", "microsoft.office.onenote", "microsoft.windowscommunicationsapps",
        "microsoft.windowssoundrecorder", "microsoft.windowscamera", "microsoft.bingsearch",
        "microsoft.zunemusic", "microsoft.zunevideo", "microsoft.skypeapp", "microsoft.bingweather",
        "microsoft.bingnews", "microsoft.gethelp", "microsoft.getstarted", "microsoft.microsoftsolitairecollection",
        "microsoft.microsoftofficehub", "microsoft.people", "microsoft.yourphone", "microsoft.xboxapp",
        "microsoft.xboxgamingoverlay", "microsoft.mixedreality.portal", "microsoft.3dbuilder",
        "microsoft.microsoft3dviewer", "microsoft.microsoftstickynotes", "microsoft.oneconnect", "microsoft.print3d",
        "microsoft.wallet", "microsoft.windowsalarms", "microsoft.windowsmaps", "microsoft.windowsfeedbackhub",
        "microsoft.todos", "microsoft.powerautomatedesktop", "microsoft.windows.devhome", "microsoft.copilot",
        "clipchamp.clipchamp", "microsoftteams", "microsoft.outlookforwindows", "microsoft.549981c3f5f10",
        "microsoft.windowscommunicationsapps", "microsoftcorpack", "microsoft.microsoftjournal", "microsoft.blocknote",
        "microsoftcorporationii.quickassist",         "microsoft.windows.photos", "microsoft.windowscalculator", "microsoft.screensketch",
        "microsoft.paint", "microsoft.windowsnotepad", "microsoft.windows.terminal", "microsoft.windows.clock",
        "microsoft.gamingapp",
    )

    private val protectedAppxPrefixes = listOf(
        "windows.immersivecontrolpanel", "windows.printdialog", "microsoft.windowsstore", "microsoft.storepurchaseapp",
        "microsoft.desktopappinstaller", "microsoft.winget.source", "microsoft.windows.shellexperiencehost",
        "microsoft.windows.startmenuexperiencehost", "microsoft.windows.search", "microsoftwindows.client.cbs",
        "microsoft.windows.sechealthui", "microsoft.lockapp", "microsoft.windows.cloudexperiencehost",
        "microsoft.aad.brokerplugin", "microsoft.accountscontrol", "microsoft.asynctextservice", "microsoft.bioenrollment",
        "microsoft.creddialoghost", "microsoft.ecapp", "microsoft.windows.apprep.chxapp", "microsoft.windows.callingshellapp",
        "microsoft.windows.capturepicker", "microsoft.windows.contentdeliverymanager", "microsoft.windows.narratorquickstart",
        "microsoft.windows.oobenetwork", "microsoft.windows.parentalcontrols", "microsoft.windows.peopleexperiencehost",
        "microsoft.windows.pinningconfirmationdialog", "microsoft.windows.xgpuejectdialog", "microsoft.windows.callingShellApp".lowercase(),
        "microsoftwindows.undockeddevkit", "ncsiuwpapp", "windows.cbspreview", "microsoft.microsoftedge.stable",
        "microsoft.microsoftedgedevtoolsclient", "microsoft.heifimageextension", "microsoft.net.native", "microsoft.vclibs",
        "microsoft.ui.xaml", "microsoft.languageexperiencepack", "appup.", "realteksemiconductorcorp.", "acerincorporated.",
        "microsoft.xboxgamecallableui", "1527c705", "c5e2524a", "e2a4f912", "f46d4000",
    )

    private fun isProtectedAppx(name: String): Boolean {
        val l = name.lowercase()
        return protectedAppxPrefixes.any { l.startsWith(it) || l == it }
    }

    /** Standard inbox apps offered on every Windows 10/11 PC, whether or not this PC has them. */
    private val standardBloatware: List<String> by lazy {
        (removableAppx + UniversalCatalog.extraBloatware).distinctBy { it.lowercase() }.sorted()
    }

    fun appxTweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        val seen = HashSet<String>()
        for (packageName in standardBloatware) {
            val key = packageName.lowercase()
            if (!seen.add(key)) continue
            if (isProtectedAppx(packageName)) continue
            val blocked: String? = null
            out += Tweak(
                id = "appx.remove.${safeId(packageName)}",
                name = "Remove app: ${packageName.substringAfterLast('.')}",
                description = "Remove the $packageName app package for the current user.",
                category = TweakCategory.BACKGROUND_APPS,
                explanation = "Removes $packageName for the signed-in user with Remove-AppxPackage. The app is not deleted from the system image; " +
                    "its files normally remain in WindowsApps, and Revert re-registers the package from the saved install location. " +
                    "You can also reinstall it from Microsoft Store. Removing a preinstalled app reduces clutter and may stop its background tasks. " +
                    "The speed effect depends on whether the app runs in the background, so no specific gain is promised. " +
                    "This tweak is unavailable when the package is not installed for the current user.",
                benefits = listOf("Removes an unused preinstalled app for this user", "Can stop the app's background tasks and notifications", "Reversible from the saved package registration"),
                requirements = listOf("App package: $packageName"),
                risk = RiskLevel.MEDIUM,
                requiresAdmin = false,
                spec = AppxSpec(packageName, packageFamilyName = null, installed = true, blockedReason = blocked),
                source = TweakSource.APPX,
                impact = ImpactLevel.LOW,
                recommended = false,
                defaultConfig = "Preinstalled on Windows 10/11 editions that include this app",
                tags = listOf("appx", "bloatware", "store", "apps", "background"),
            )
        }
        return out
    }

    override fun toString(): String = "StaticTweakFactory"
}
