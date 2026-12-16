package com.skeptical

import com.skeptical.engine.ErrorTranslator
import com.skeptical.tweaks.CatalogAssembler
import com.skeptical.tweaks.CatalogValidator
import com.skeptical.winapi.SystemDiscovery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class QualityGateTest {
    @Test
    fun error87AndOtherWindowsErrorsHavePlainExplanations() {
        val e87 = ErrorTranslator.translate("sc.exe failed: [SC] ChangeServiceConfig ERROR_INVALID_PARAMETER : 87")
        assertTrue(e87.known, "error 87 must be recognised")
        assertEquals("87", e87.code)
        assertTrue(e87.text.contains("invalid parameter", true))
        assertTrue(e87.text.contains("Details: sc.exe failed", true), "original text must be kept")

        assertTrue(ErrorTranslator.isError87("The parameter is incorrect"))
        assertTrue(ErrorTranslator.isError87("0x80070057"))
        assertTrue(ErrorTranslator.translate("Access is denied.").text.contains("administrator", true))
        assertTrue(ErrorTranslator.translate("0x80070005").known)
        assertTrue(ErrorTranslator.translate("The operation timed out after 30s.").text.contains("did not finish in time", true))
        val unknown = ErrorTranslator.translate("Something unusual happened")
        assertFalse(unknown.known)
        assertEquals("Something unusual happened", unknown.text)
        assertEquals(87, ErrorTranslator.numericCode("ERROR_INVALID_PARAMETER : 87"))
        assertEquals(5, ErrorTranslator.numericCode("0x80070005"))
    }

    @Test
    fun catalogPassesIntegrityValidation() {
        val cached = File(".tmp/live_discovery.json")
        val cacheText = if (cached.exists()) cached.readText() else ""
        val discovery = if (cacheText.isNotBlank()) SystemDiscovery.parseJsonOutput(cacheText) else SystemDiscovery.discoverAll()
        val snapshot = CatalogAssembler.build(discovery)
        val issues = CatalogValidator.validate(snapshot.tweaks)
        if (issues.isNotEmpty()) {
            println("Catalog validation issues (${issues.size}):")
            issues.take(60).forEach { println("  ${it.tweakId}: ${it.problem}") }
        }
        assertTrue(issues.isEmpty(), "catalog has ${issues.size} validation issue(s): ${issues.take(5)}")
    }
}
