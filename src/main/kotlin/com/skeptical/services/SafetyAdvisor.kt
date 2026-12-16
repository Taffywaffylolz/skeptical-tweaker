package com.skeptical.services

import com.skeptical.models.AppxInfo
import com.skeptical.models.CapabilityInfo
import com.skeptical.models.OptionalFeatureInfo

/** How safe an item is to remove, as shown on the Applications and Debloat pages. */
enum class SafetyRating(val label: String) {
    SAFE("Safe to remove"),
    USUALLY_SAFE("Usually safe"),
    CAUTION("Use caution"),
    KEEP("Keep — system"),
}

data class SafetyAssessment(val rating: SafetyRating, val reason: String)

/**
 * Rule-based safety labels for installed programs, app packages, Windows features and
 * capabilities. The rules are conservative: anything that looks like a Windows component,
 * runtime or driver is marked "Keep — system".
 */
object SafetyAdvisor {
    // ------------------------------------------------------------------ programs

    private val keepProgramPatterns = listOf(
        "webview2", "visual c++", "redistributable", ".net ", "asp.net", "directx",
        "windows app runtime", "windows desktop runtime", "servicing stack", "update health tools",
        "driver", "chipset", "realtek", "nvidia", "amd radeon", "amd chipset", "intel(r) ",
        "synaptics", "broadcom", "qualcomm", "mediatek", "windows software development kit",
        "windows sdk", "windows subsystem for linux", "windows runtime",
    )

    private val securityPublishers = listOf(
        "mcafee", "norton", "avast", "avg ", "kaspersky", "bitdefender", "malwarebytes", "eset",
        "trend micro", "webroot", "avira", "sophos", "totalav",
    )

    private val consumerExtras = listOf(
        "microsoft teams", "skype", "copilot", "clipchamp", "solitaire", "bing", "xbox", "cortana",
        "microsoft news", "microsoft weather", "mixed reality", "3d viewer", "paint 3d", "oneconnect",
        "people", "get help", "feedback hub", "microsoft 365 (office) hub",
    )

    fun programSafety(p: InstalledProgram): SafetyAssessment {
        val name = p.displayName.lowercase()
        val publisher = p.publisher.lowercase()
        val all = "$name $publisher"

        val keep = keepProgramPatterns.firstOrNull { name.contains(it) }
        if (keep != null) {
            return SafetyAssessment(
                SafetyRating.KEEP,
                when {
                    name.contains("webview2") -> "Microsoft Edge WebView2 Runtime. Many apps use it to show web content."
                    name.contains("driver") || name.contains("chipset") || name.contains("realtek") ||
                        name.contains("nvidia") || name.contains("intel(r) ") || name.contains("amd ") ||
                        name.contains("synaptics") || name.contains("broadcom") || name.contains("qualcomm") ||
                        name.contains("mediatek") -> "Hardware driver or support software. Removing it can stop a device from working."
                    else -> "Windows runtime or system component that other programs depend on."
                },
            )
        }

        securityPublishers.firstOrNull { all.contains(it) }?.let {
            return SafetyAssessment(
                SafetyRating.CAUTION,
                "Security software. Windows Security (Defender) turns on again after removal.",
            )
        }

        if (name.contains("microsoft edge update")) {
            return SafetyAssessment(
                SafetyRating.CAUTION,
                "Keeps Microsoft Edge and its updater current. Remove Microsoft Edge itself instead if you do not want the browser.",
            )
        }
        if (name.contains("microsoft edge") && !name.contains("webview2")) {
            return SafetyAssessment(
                SafetyRating.CAUTION,
                "Edge is the default Windows browser. Windows Update may put it back on some builds. Keep Edge WebView2 Runtime: other apps use it.",
            )
        }
        if (name.contains("onedrive")) {
            return SafetyAssessment(
                SafetyRating.CAUTION,
                "Stops OneDrive file sync. Cloud files stay at onedrive.com; local copies in your OneDrive folder are not deleted.",
            )
        }
        if (name.contains("microsoft office") || name.contains("microsoft 365") || name.contains("office 16 click-to-run")) {
            return SafetyAssessment(
                SafetyRating.CAUTION,
                "Microsoft Office suite. Removing it deletes the Office apps; your documents stay in your files.",
            )
        }

        consumerExtras.firstOrNull { name.contains(it) }?.let {
            return SafetyAssessment(
                SafetyRating.USUALLY_SAFE,
                "Microsoft consumer extra, not a core Windows component. Check that you do not use it first.",
            )
        }

        if (publisher.contains("microsoft")) {
            return SafetyAssessment(
                SafetyRating.USUALLY_SAFE,
                "Microsoft program that is not a core Windows component. Check that you do not use it before removal.",
            )
        }
        if (publisher.isBlank()) {
            return SafetyAssessment(
                SafetyRating.SAFE,
                "No publisher information. This is not a Windows component; reinstall it from its source if needed.",
            )
        }
        return SafetyAssessment(
            SafetyRating.SAFE,
            "Third-party program. Windows does not need it; reinstall it from its source if you want it back.",
        )
    }

    // ------------------------------------------------------------------ app packages

    private val protectedAppxPrefixes = listOf(
        "windows.immersivecontrolpanel", "windows.printdialog", "microsoft.windowsstore", "microsoft.storepurchaseapp",
        "microsoft.desktopappinstaller", "microsoft.winget.source", "microsoft.windows.shellexperiencehost",
        "microsoft.windows.startmenuexperiencehost", "microsoft.windows.search", "microsoftwindows.client.cbs",
        "microsoft.windows.sechealthui", "microsoft.lockapp", "microsoft.windows.cloudexperiencehost",
        "microsoft.aad.brokerplugin", "microsoft.accountscontrol", "microsoft.asynctextservice", "microsoft.bioenrollment",
        "microsoft.creddialoghost", "microsoft.ecapp", "microsoft.windows.apprep.chxapp", "microsoft.windows.callingshellapp",
        "microsoft.windows.capturepicker", "microsoft.windows.contentdeliverymanager", "microsoft.windows.narratorquickstart",
        "microsoft.windows.oobenetwork", "microsoft.windows.parentalcontrols", "microsoft.windows.peopleexperiencehost",
        "microsoft.windows.pinningconfirmationdialog", "microsoft.windows.xgpuejectdialog", "microsoftwindows.undockeddevkit",
        "ncsiuwpapp", "windows.cbspreview", "microsoft.microsoftedgedevtoolsclient", "microsoft.heifimageextension",
        "microsoft.net.native", "microsoft.vclibs", "microsoft.ui.xaml", "microsoft.languageexperiencepack", "appup.",
        "realteksemiconductorcorp.", "acerincorporated.", "microsoft.xboxgamecallableui", "1527c705", "c5e2524a",
        "e2a4f912", "f46d4000",
    )

    fun appxSafety(a: AppxInfo): SafetyAssessment {
        val n = a.name.lowercase()
        DebloatCatalog.appPackageDef(a.name)?.let { def ->
            return SafetyAssessment(def.safety, def.note.ifBlank { def.description })
        }
        if (a.isFramework) {
            return SafetyAssessment(SafetyRating.KEEP, "Framework package used by other apps. Removing it can break them.")
        }
        if (n.startsWith("microsoft.microsoftedge")) {
            return SafetyAssessment(SafetyRating.CAUTION, "Microsoft Edge browser package. Keep it if you use Edge or its web apps.")
        }
        if (protectedAppxPrefixes.any { n.startsWith(it) || n == it }) {
            return SafetyAssessment(SafetyRating.KEEP, "Windows shell, Store, security or runtime package. Removing it can break Windows.")
        }
        if (n.startsWith("windows.") || n.startsWith("microsoft.windows.") || n.startsWith("microsoft.ui.") ||
            n.startsWith("microsoft.services") || n.startsWith("microsoft.net.") || n.startsWith("microsoft.vclibs") ||
            n.startsWith("microsoft.corporation")
        ) {
            return SafetyAssessment(SafetyRating.KEEP, "Windows component package used by the system.")
        }
        if (n.startsWith("microsoft.") || n.startsWith("microsoftcorp")) {
            return SafetyAssessment(SafetyRating.USUALLY_SAFE, "Microsoft Store app that is not part of core Windows. Check that you do not use it first.")
        }
        return SafetyAssessment(SafetyRating.SAFE, "Third-party Store app. You can install it again from Microsoft Store.")
    }

    // ------------------------------------------------------------------ features / capabilities

    private val keepFeatures = setOf(
        "netfx4-advsrvs", "netfx3", "microsoftwindowspowershellv2root", "microsoftwindowspowershellv2",
        "windows-defender-default-definitions", "searchengine-client-package", "printing-printtopdfservices-features",
        "printing-foundation-features", "printing-foundation-internetprinting-client", "printing-xpsservices-features",
        "microsoft-remotedesktopconnection", "mediaplayback",
    )

    fun featureSafety(f: OptionalFeatureInfo): SafetyAssessment {
        val n = f.name.lowercase()
        DebloatCatalog.featureDef(f.name)?.let { def ->
            return SafetyAssessment(def.safety, def.note.ifBlank { def.description })
        }
        if (n in keepFeatures) {
            return SafetyAssessment(SafetyRating.KEEP, "Windows needs this feature for .NET, printing, PowerShell, media or remote desktop.")
        }
        return SafetyAssessment(SafetyRating.USUALLY_SAFE, "Optional Windows feature. You can turn it on again later from Windows Features.")
    }

    private val keepCapabilities = setOf(
        "windows.client.shellcomponents", "tools.graphics.directx", "openssh.client", "onecoreuap.onesync",
        "microsoft.windows.notepad", "microsoft.windows.mspaint", "microsoft.windows.wordpad",
        "print.fax.scan", "media.windowsmediaplayer", "mathrecognizer", "app.support.quickassist",
        "directx.configuration.database", "analog.holographic.desktop", "browser.internetexplorer",
        "app.wirelessdisplay.connect", "windows.desktop.ems-sac.tools",
    )

    fun capabilitySafety(c: CapabilityInfo): SafetyAssessment {
        val n = c.name.substringBefore("~~~~").lowercase()
        if (n in keepCapabilities || n.startsWith("hello.face") || n.startsWith("language.")) {
            return SafetyAssessment(SafetyRating.KEEP, "Windows component or language resource that apps and features may need.")
        }
        return SafetyAssessment(SafetyRating.USUALLY_SAFE, "Optional Windows capability. You can add it back later from Windows Update or install media.")
    }
}
