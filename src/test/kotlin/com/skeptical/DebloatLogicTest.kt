package com.skeptical

import com.skeptical.models.AppxInfo
import com.skeptical.models.CapabilityInfo
import com.skeptical.models.OptionalFeatureInfo
import com.skeptical.services.BloatKind
import com.skeptical.services.DebloatCatalog
import com.skeptical.services.InstalledProgram
import com.skeptical.services.SafetyAdvisor
import com.skeptical.services.SafetyRating
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DebloatLogicTest {
    private fun program(displayName: String, publisher: String = "") = InstalledProgram(
        keyName = "Key",
        hive = "HKLM",
        basePath = "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
        displayName = displayName,
        publisher = publisher,
        version = "1.0",
        sizeBytes = 0,
        installLocation = "",
        uninstallString = "uninstall.exe",
        quietUninstallString = "",
    )

    private fun appx(name: String, framework: Boolean = false) = AppxInfo(
        name = name,
        packageFullName = name + "_1.0.0.0_x64__abc",
        packageFamilyName = name + "_abc",
        installLocation = "",
        isFramework = framework,
    )

    @Test
    fun programSafetyMarksSystemComponentsAndCautionItems() {
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.programSafety(program("Microsoft Edge WebView2 Runtime", "Microsoft Corporation")).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.programSafety(program("Realtek High Definition Audio Driver", "Realtek Semiconductor")).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.programSafety(program("Microsoft Visual C++ 2015-2022 Redistributable (x64)", "Microsoft Corporation")).rating)
        assertEquals(SafetyRating.CAUTION, SafetyAdvisor.programSafety(program("Microsoft Edge", "Microsoft Corporation")).rating)
        assertEquals(SafetyRating.CAUTION, SafetyAdvisor.programSafety(program("Microsoft OneDrive", "Microsoft Corporation")).rating)
        assertEquals(SafetyRating.CAUTION, SafetyAdvisor.programSafety(program("McAfee WebAdvisor", "McAfee, LLC")).rating)
        assertEquals(SafetyRating.USUALLY_SAFE, SafetyAdvisor.programSafety(program("Microsoft Teams", "Microsoft Corporation")).rating)
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.programSafety(program("Google Chrome", "Google LLC")).rating)
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.programSafety(program("Demo App")).rating)
    }

    @Test
    fun appxSafetyUsesBloatCatalogAndProtectsSystemPackages() {
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.appxSafety(appx("Microsoft.BingWeather")).rating)
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.appxSafety(appx("Microsoft.YourPhone")).rating)
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.appxSafety(appx("Microsoft.BingSearch")).rating)
        assertEquals(SafetyRating.CAUTION, SafetyAdvisor.appxSafety(appx("Microsoft.MicrosoftEdge.Stable")).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.appxSafety(appx("Microsoft.WindowsStore")).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.appxSafety(appx("Microsoft.NET.Native.Runtime")).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.appxSafety(appx("Some.Framework", framework = true)).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.appxSafety(appx("Microsoft.Windows.Photos")).rating)
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.appxSafety(appx("Contoso.Notes")).rating)
        assertEquals(SafetyRating.CAUTION, SafetyAdvisor.appxSafety(appx("Microsoft.MicrosoftStickyNotes")).rating)
    }

    @Test
    fun featureAndCapabilitySafetyProtectCoreItems() {
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.featureSafety(OptionalFeatureInfo("MediaPlayback", 1)).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.featureSafety(OptionalFeatureInfo("NetFx3", 1)).rating)
        assertEquals(SafetyRating.SAFE, SafetyAdvisor.featureSafety(OptionalFeatureInfo("WorkFolders-Client", 1)).rating)
        assertEquals(SafetyRating.USUALLY_SAFE, SafetyAdvisor.featureSafety(OptionalFeatureInfo("Some-Optional-Feature", 1)).rating)
        assertEquals(SafetyRating.KEEP, SafetyAdvisor.capabilitySafety(CapabilityInfo("MathRecognizer~~~~0.0.1.0", "Installed")).rating)
        assertEquals(SafetyRating.USUALLY_SAFE, SafetyAdvisor.capabilitySafety(CapabilityInfo("Some.Capability~~~~0.0.1.0", "Installed")).rating)
    }

    @Test
    fun debloatCatalogMatchesKnownItems() {
        assertNotNull(DebloatCatalog.appPackageDef("Microsoft.BingSearch"))
        assertNotNull(DebloatCatalog.appPackageDef("Microsoft.YourPhone"))
        assertNotNull(DebloatCatalog.appPackageDef("microsoftwindows.crossdevice.something"))
        assertNull(DebloatCatalog.appPackageDef("Microsoft.WindowsTerminal"))

        assertEquals("microsoft edge", DebloatCatalog.programDef("Microsoft Edge")?.key)
        assertNull(DebloatCatalog.programDef("Microsoft Edge WebView2 Runtime"))
        assertEquals("microsoft edge update", DebloatCatalog.programDef("Microsoft Edge Update")?.key)
        assertEquals("onedrive", DebloatCatalog.programDef("Microsoft OneDrive")?.key)

        assertEquals("diagtrack", DebloatCatalog.serviceDef("DiagTrack")?.key)
        assertNull(DebloatCatalog.serviceDef("RpcSs"))

        val task = DebloatCatalog.taskDef("\\Microsoft\\Windows\\Application Experience\\", "Microsoft Compatibility Appraiser")
        assertNotNull(task)
        assertNull(DebloatCatalog.taskDef("\\Microsoft\\Windows\\UpdateOrchestrator\\", "Schedule Scan"))

        assertNotNull(DebloatCatalog.featureDef("WorkFolders-Client"))
        assertNull(DebloatCatalog.featureDef("NetFx3"))
    }

    @Test
    fun debloatCatalogEntriesAreConsistent() {
        val all = DebloatCatalog.all
        assertTrue(all.size >= 60)
        assertEquals(all.size, all.map { it.kind to it.key }.toSet().size, "keys must be unique per kind")
        all.forEach { def ->
            assertTrue(def.name.isNotBlank(), "blank name for ${def.key}")
            assertTrue(def.description.isNotBlank(), "blank description for ${def.key}")
            assertTrue(def.safety != SafetyRating.KEEP, "bloat entries must not be rated keep: ${def.key}")
            assertEquals(def.kind, BloatKind.entries.first { it == def.kind })
        }
    }
}
