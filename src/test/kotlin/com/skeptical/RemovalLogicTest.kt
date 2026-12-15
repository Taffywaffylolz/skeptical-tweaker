package com.skeptical

import com.skeptical.services.InstalledProgram
import com.skeptical.services.RemovalService
import com.skeptical.services.RemovalTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

class RemovalLogicTest {
    private fun program(
        keyName: String = "DemoApp",
        hive: String = "HKLM",
        basePath: String = "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
        uninstall: String = "",
        quietUninstall: String = "",
    ) = InstalledProgram(
        keyName = keyName,
        hive = hive,
        basePath = basePath,
        displayName = "Demo App",
        publisher = "Demo",
        version = "1.0",
        sizeBytes = 1024,
        installLocation = "",
        uninstallString = uninstall,
        quietUninstallString = quietUninstall,
    )

    @Test
    fun msiProductCodeIsDetectedOnlyForWindowsInstaller() {
        val product = "{90160000-008C-0000-1000-0000000FF1CE}"
        assertEquals(product, program(uninstall = "MsiExec.exe /I$product").msiProductCode)
        assertEquals(product, program(uninstall = "MsiExec.exe /X$product /qn").msiProductCode)
        assertEquals(product, program(quietUninstall = "MsiExec.exe /X$product /qn").msiProductCode)
        assertNull(program(uninstall = "\"C:\\Program Files\\Demo\\uninstall.exe\" /S").msiProductCode)
        assertNull(program(uninstall = "MsiExec.exe /I$product extra".replace("MsiExec", "other")).msiProductCode)
    }

    @Test
    fun programIdentityAndAdminFlag() {
        val hklm = program(keyName = "{ABC}", hive = "HKLM")
        assertEquals("HKLM\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\{ABC}", hklm.registryKey)
        assertTrue(hklm.requiresAdmin)
        val hkcu = program(keyName = "Demo", hive = "HKCU")
        assertFalse(hkcu.requiresAdmin)
        assertEquals("program:hkcu:software\\microsoft\\windows\\currentversion\\uninstall:demo", hkcu.id)
    }

    @Test
    fun removalTargetsUseStableUniqueIds() {
        val ids = listOf(
            RemovalTarget.Program(program()).id,
            RemovalTarget.AppPackage("Microsoft.BingWeather", "Microsoft.BingWeather_8wekyb3d8bbwe").id,
            RemovalTarget.Feature("Microsoft-Hyper-V-All").id,
            RemovalTarget.Capability("MathRecognizer~~~~0.0.1.0").id,
        )
        assertEquals(ids.size, ids.toSet().size)
        assertEquals("appx:microsoft.bingweather", ids[1])
        assertEquals("feature:microsoft-hyper-v-all", ids[2])
        assertEquals("capability:mathrecognizer~~~~0.0.1.0", ids[3])
        assertEquals("MathRecognizer", RemovalTarget.Capability("MathRecognizer~~~~0.0.1.0").title)
    }

    @Test
    fun unsafeInstallFoldersAreRejected() {
        val root = Files.createTempDirectory("sk-removal-logic-")
        try {
            val appDir = Files.createDirectories(root.resolve("DemoApp"))
            assertTrue(RemovalService.isSafeInstallDir(appDir.toString()), "specific app folder should be safe")
            assertFalse(RemovalService.isSafeInstallDir("C:\\"))
            assertFalse(RemovalService.isSafeInstallDir("C:\\Windows"))
            assertFalse(RemovalService.isSafeInstallDir("C:\\Windows\\System32"))
            assertFalse(RemovalService.isSafeInstallDir("C:\\Program Files"))
            assertFalse(RemovalService.isSafeInstallDir("C:\\Program Files (x86)"))
            assertFalse(RemovalService.isSafeInstallDir("C:\\ProgramData"))
            assertFalse(RemovalService.isSafeInstallDir(System.getenv("USERPROFILE") ?: "C:\\Users"))
            assertFalse(RemovalService.isSafeInstallDir("C:\\Users"))
            assertFalse(RemovalService.isSafeInstallDir((System.getenv("LOCALAPPDATA") ?: "C:\\Users") + "\\Temp"), "the shared Temp folder must be rejected")
        } finally {
            Files.deleteIfExists(root.resolve("DemoApp"))
            Files.deleteIfExists(root)
        }
    }
}
