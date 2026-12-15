package com.skeptical

import com.skeptical.auth.AuthService
import com.skeptical.db.Database
import com.skeptical.models.AuthResult
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.winapi.PowerCfgParser
import com.skeptical.winapi.SystemDiscovery
import com.skeptical.winapi.WinRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CoreInfrastructureTest {
    @Test
    fun registryRoundTrip() {
        val key = "Software\\Skeptical\\SelfTest"
        val name = "RoundTripValue"
        WinRegistry.deleteValue("HKCU", key, name)
        val write = WinRegistry.write("HKCU", key, name, RegType.DWORD, RegData.Dword(42))
        assertTrue(write is com.skeptical.winapi.RegRead.Present, "write result: $write")
        val read = WinRegistry.read("HKCU", key, name)
        assertTrue(read is com.skeptical.winapi.RegRead.Present, "read result: $read")
        read as com.skeptical.winapi.RegRead.Present
        assertEquals(42L, (read.data as RegData.Dword).value)
        WinRegistry.deleteValue("HKCU", key, name)
        assertTrue(WinRegistry.read("HKCU", key, name) is com.skeptical.winapi.RegRead.Missing)
    }

    @Test
    fun discoveryReturnsRealHostData() {
        val host = SystemDiscovery.discoverAll()
        println("Discovery: services=${host.services.size} tasks=${host.tasks.size} logs=${host.logs.size} features=${host.features.size} appx=${host.appx.size} adapters=${host.adapters.size} netProps=${host.netProps.size} bindings=${host.bindings.size} ipif=${host.ipInterfaces.size} startup=${host.startup.size} devices=${host.devices.size} powerPlan=${host.powerPlan}")
        assertTrue(host.services.size > 100, "Expected real services from host")
        assertTrue(host.logs.isNotEmpty(), "Expected event logs")
        assertTrue(host.tasks.isNotEmpty(), "Expected scheduled tasks")
        assertTrue(host.adapters.isNotEmpty(), "Expected network adapters")
        assertTrue(host.netProps.isNotEmpty(), "Expected adapter properties")
    }

    @Test
    fun powerParserReadsSettings() {
        val settings = com.skeptical.winapi.PowerCfg.queryAll()
        println("Power settings: ${settings.size}")
        assertTrue(settings.size >= 10)
        assertTrue(settings.any { it.alias == "PROCTHROTTLEMIN" || it.settingName.contains("processor", true) })
    }

    @Test
    fun authLifecycleWithHashedPasswords() {
        val db = Database()
        val auth = AuthService(db)
        val email = "test_${System.currentTimeMillis()}@example.com"
        val reg = auth.register(email, "Tester", "Passw0rd!23")
        assertEquals(AuthResult.SUCCESS, reg.result, reg.message)
        assertNotNull(reg.user)
        assertEquals(AuthResult.EMAIL_TAKEN, auth.register(email.uppercase(), "Other", "Passw0rd!23").result)
        assertEquals(AuthResult.SUCCESS, auth.register("other_${System.currentTimeMillis()}@example.com", "Other", "Passw0rd!23").result)
        val hash = db.queryOne("SELECT password_hash FROM users WHERE email = ?", email) { it.getString(1) }
        assertNotNull(hash)
        assertTrue(hash != "Passw0rd!23" && hash.length > 30)
        auth.logout()
        assertEquals(AuthResult.INVALID_CREDENTIALS, auth.login(email, "wrong").result)
        val login = auth.login(email, "Passw0rd!23")
        assertEquals(AuthResult.SUCCESS, login.result, login.message)
        val restored = auth.restoreSession()
        assertEquals(email, restored?.email)
        val req = auth.requestPasswordReset(email)
        assertEquals(AuthResult.SUCCESS, req.result, req.message)
        val code = req.resetCode!!
        assertEquals(AuthResult.INVALID_CODE, auth.resetPassword(email, "000000", "NewPassw0rd!").result.takeIf { code != "000000" } ?: AuthResult.INVALID_CODE)
        val reset = auth.resetPassword(email, code, "NewPassw0rd!45")
        assertEquals(AuthResult.SUCCESS, reset.result, reset.message)
        assertEquals(AuthResult.SUCCESS, auth.login(email, "NewPassw0rd!45").result)
        db.close()
    }
}
