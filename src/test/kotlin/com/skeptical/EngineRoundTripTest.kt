package com.skeptical

import com.skeptical.auth.AuthService
import com.skeptical.db.BackupRepository
import com.skeptical.db.Database
import com.skeptical.db.TweakStateRepository
import com.skeptical.engine.ExecutionStatus
import com.skeptical.engine.TweakEngine
import com.skeptical.models.AuthResult
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.RegistrySpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.models.TweakStatus
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Exercises the real execution engine against a harmless HKCU test value:
 * verify -> apply -> verify -> idempotent re-apply -> revert -> verify, plus backup storage
 * and the admin guard. Nothing outside HKCU\Software\Skeptical\EngineTest is touched.
 */
class EngineRoundTripTest {
    private val key = "Software\\Skeptical\\EngineTest"
    private val valueName = "Flag"

    private fun testTweak(requiresAdmin: Boolean = false, revertValue: RegData? = RegData.Dword(0)) = Tweak(
        id = "test.engine.flag",
        name = "Engine self-test flag",
        description = "Writes a test DWORD in HKCU for engine verification.",
        category = TweakCategory.WINDOWS_PERFORMANCE,
        explanation = "Self-test tweak used only by the automated engine round-trip test; it never touches real Windows settings.",
        benefits = listOf("Validates apply, verify and revert"),
        requirements = listOf("Windows, current user registry access"),
        risk = RiskLevel.SAFE,
        requiresAdmin = requiresAdmin,
        spec = RegistrySpec("HKCU", key, valueName, RegType.DWORD, RegData.Dword(1), revertValue),
        source = TweakSource.REGISTRY,
        defaultConfig = "0 (test default)",
        windows = "Windows 10 / 11",
    )

    @Test
    fun applyVerifyRevertRoundTripStoresBackups() = runBlocking {
        WinRegistry.deleteValue("HKCU", key, valueName)
        val db = Database()
        val auth = AuthService(db)
        val reg = auth.register("engine_${System.currentTimeMillis()}@example.com", "Engine Tester", "Passw0rd!23")
        assertEquals(AuthResult.SUCCESS, reg.result, reg.message)
        val userId = reg.user!!.id
        val stateRepo = TweakStateRepository(db)
        val backupRepo = BackupRepository(db)
        val engine = TweakEngine(stateRepo, backupRepo, adminProvider = { true }, catalogLookup = { null })
        val tweak = testTweak()

        val before = engine.verify(tweak, admin = true)
        assertTrue(before.status != TweakStatus.APPLIED, "fresh test value must not read as applied")

        val applied = engine.apply(userId, tweak, admin = true)
        assertEquals(ExecutionStatus.SUCCESS, applied.status, "${applied.message} ${applied.detail}")
        assertNotNull(applied.backupId, "apply must return a backup id")
        val raw = WinRegistry.read("HKCU", key, valueName)
        assertTrue(raw is RegRead.Present, "value should exist after apply: $raw")
        assertEquals(1L, ((raw as RegRead.Present).data as RegData.Dword).value)

        val after = engine.verify(tweak, admin = true)
        assertEquals(TweakStatus.APPLIED, after.status, "verify after apply: ${after.detail}")

        val again = engine.apply(userId, tweak, admin = true)
        assertEquals(ExecutionStatus.SUCCESS, again.status, "idempotent re-apply: ${again.message}")
        assertEquals(1, backupRepo.latestApplied(userId).count { it.tweakId == tweak.id }, "re-apply must not duplicate the backup")

        val reverted = engine.revert(userId, tweak, tweak.id, admin = true)
        assertEquals(ExecutionStatus.SUCCESS, reverted.status, "${reverted.message} ${reverted.detail}")
        val rawAfter = WinRegistry.read("HKCU", key, valueName)
        assertTrue(rawAfter is RegRead.Missing, "revert must restore the original unset state (the value did not exist before apply), got $rawAfter")
        val finalCheck = engine.verify(tweak, admin = true)
        assertTrue(finalCheck.status != TweakStatus.APPLIED, "reverted tweak must not verify as applied")
        assertTrue(backupRepo.latestApplied(userId).none { it.tweakId == tweak.id }, "reverted backup must no longer be active")

        // Revert without an active backup must be reported as NO_BACKUP, never success.
        val secondRevert = engine.revert(userId, tweak, tweak.id, admin = true)
        assertEquals(ExecutionStatus.NO_BACKUP, secondRevert.status, "second revert: ${secondRevert.message}")

        // Admin guard: no change and NEEDS_ADMIN when not elevated.
        WinRegistry.deleteValue("HKCU", key, valueName)
        val adminTweak = testTweak(requiresAdmin = true)
        val blocked = engine.apply(userId, adminTweak, admin = false)
        assertEquals(ExecutionStatus.NEEDS_ADMIN, blocked.status, blocked.message)
        assertTrue(WinRegistry.read("HKCU", key, valueName) is RegRead.Missing, "blocked apply must not write anything")

        WinRegistry.deleteValue("HKCU", key, valueName)
        db.close()
    }
}
