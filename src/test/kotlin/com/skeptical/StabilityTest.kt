package com.skeptical

import com.skeptical.auth.AuthService
import com.skeptical.db.BackupRepository
import com.skeptical.db.Database
import com.skeptical.db.SettingsRepository
import com.skeptical.db.TweakStateRepository
import com.skeptical.engine.ExecutionStatus
import com.skeptical.engine.TweakEngine
import com.skeptical.models.AppSettings
import com.skeptical.models.AuthResult
import com.skeptical.models.HostDiscovery
import com.skeptical.models.ImpactLevel
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.RegistrySpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.ServiceInfo
import com.skeptical.models.ServiceSpec
import com.skeptical.models.ServiceStartMode
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.services.DebloatService
import com.skeptical.services.SafetyRating
import com.skeptical.tweaks.CatalogSnapshot
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StabilityTest {
    private fun serviceTweak(service: String, name: String): Tweak = Tweak(
        id = "service.disable.$service",
        name = name,
        description = "Disable $service.",
        category = TweakCategory.SERVICES,
        explanation = "Test fixture tweak used only by the automated Debloat Everything selection test.",
        benefits = listOf("Tests candidate scanning"),
        requirements = listOf("Administrator privileges"),
        risk = RiskLevel.LOW,
        requiresAdmin = true,
        spec = ServiceSpec(service, name, ServiceStartMode.DISABLED),
        source = TweakSource.SERVICE,
        impact = ImpactLevel.LOW,
        defaultConfig = "Automatic",
    )

    @Test
    fun debloatScanFindsCuratedItemsAndSelectsOnlyReversibleSafeOnes() {
        val diag = serviceTweak("DiagTrack", "Connected User Experiences and Telemetry")
        val sysmain = serviceTweak("SysMain", "SysMain")
        val unrelated = serviceTweak("Spooler", "Print Spooler")
        val snap = CatalogSnapshot(
            tweaks = listOf(diag, sysmain, unrelated),
            discovery = HostDiscovery(
                services = listOf(
                    ServiceInfo("DiagTrack", "Connected User Experiences and Telemetry", "Auto", "Running"),
                    ServiceInfo("SysMain", "SysMain", "Auto", "Running"),
                    ServiceInfo("Spooler", "Print Spooler", "Auto", "Running"),
                )
            ),
            duplicatesRemoved = 0,
            unavailableFirewall = false,
        )
        val candidates = DebloatService.scan(snap, null, emptySet())
        assertEquals(2, candidates.size, "only curated bloat services should be listed, never unrelated services")
        assertTrue(candidates.any { it.key == "service:diagtrack" && it.reversible })
        assertTrue(candidates.none { it.key == "service:spooler" })
        val defaults = DebloatService.defaultSelection(candidates)
        assertTrue("service:diagtrack" in defaults, "safe reversible item must be selected by default")
        assertFalse("service:sysmain" in defaults, "caution item must not be selected by default")
        assertEquals(emptyList<Any>(), DebloatService.scan(null, null, emptySet()))
    }

    @Test
    fun corruptSettingsAreBackedUpAndDefaultsRestored() {
        val db = Database()
        val auth = AuthService(db)
        val email = "stability_${System.currentTimeMillis()}@example.com"
        val reg = auth.register(email, "Stability Tester", "Passw0rd!23")
        assertEquals(AuthResult.SUCCESS, reg.result, reg.message)
        val uid = reg.user!!.id
        val repo = SettingsRepository(db)
        repo.save(uid, AppSettings(accentColor = "#D946EF", notifications = false))
        assertEquals("#D946EF", repo.load(uid).accentColor)

        db.update("UPDATE settings SET value = '{not valid json' WHERE user_id = ? AND key = 'app_settings'", uid)
        val recovered = repo.load(uid)
        assertEquals(AppSettings(), recovered, "corrupt settings must fall back to safe defaults")
        val backup = db.queryOne("SELECT value FROM settings WHERE user_id = ? AND key = 'app_settings_corrupt_backup'", uid) { it.getString(1) }
        assertNotNull(backup, "unreadable settings must be preserved under a backup key")
        assertEquals("{not valid json", backup)
        db.close()
    }

    @Test
    fun dryRunModeNeverChangesWindowsState() = runBlocking {
        val key = "Software\\Skeptical\\DryRunTest"
        WinRegistry.deleteValue("HKCU", key, "Value")
        val db = Database()
        val auth = AuthService(db)
        val reg = auth.register("dryrun_${System.currentTimeMillis()}@example.com", "Dry Run", "Passw0rd!23")
        assertEquals(AuthResult.SUCCESS, reg.result, reg.message)
        val engine = TweakEngine(TweakStateRepository(db), BackupRepository(db), adminProvider = { true }, dryRun = true)
        val tweak = Tweak(
            id = "test.dryrun.flag",
            name = "Dry-run test flag",
            description = "Test flag for dry-run mode.",
            category = TweakCategory.WINDOWS_PERFORMANCE,
            explanation = "Fixture tweak used only by the automated dry-run test; it must never be written.",
            benefits = listOf("Validates dry-run mode"),
            requirements = listOf("Windows, current user registry access"),
            risk = RiskLevel.SAFE,
            spec = RegistrySpec("HKCU", key, "Value", RegType.DWORD, RegData.Dword(7), RegData.Dword(0)),
            source = TweakSource.REGISTRY,
            defaultConfig = "0 (test default)",
        )
        val res = engine.apply(reg.user!!.id, tweak, admin = true)
        assertEquals(ExecutionStatus.SKIPPED, res.status, "dry-run apply must be reported as skipped, not success")
        assertTrue(res.message.contains("Test mode", true))
        assertTrue(WinRegistry.read("HKCU", key, "Value") is RegRead.Missing, "dry-run must not write to the registry")
        val check = engine.verify(tweak, admin = true)
        assertFalse(check.status == com.skeptical.models.TweakStatus.APPLIED)
        db.close()
    }
}
