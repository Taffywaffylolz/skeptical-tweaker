package com.skeptical

import com.skeptical.models.HostDiscovery
import com.skeptical.models.TweakSource
import com.skeptical.tweaks.CatalogAssembler
import com.skeptical.tweaks.CatalogValidator
import com.skeptical.winapi.SystemDiscovery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Validates the catalog in two ways:
 *  1. Portable catalog: built with no host discovery, so it contains only tweaks that come with
 *     the app on every Windows 10/11 PC (no firewall rules, startup items, adapters, devices or
 *     other data from the PC where the app was built). This is what other PCs receive.
 *  2. Live catalog: portable catalog plus tweaks discovered on the running PC (or the cached
 *     snapshot in .tmp/live_discovery.json when present).
 * Both must have unique ids, complete metadata and a clean static validation result.
 */
class CatalogCountTest {
    private fun assertComplete(tweaks: List<com.skeptical.models.Tweak>) {
        for (t in tweaks) {
            assertTrue(t.id.isNotBlank(), "blank id")
            assertTrue(t.name.isNotBlank(), "blank name for ${t.id}")
            assertTrue(t.description.isNotBlank(), "blank description for ${t.id}")
            assertTrue(t.explanation.length >= 40, "short explanation for ${t.id}")
            assertTrue(t.benefits.isNotEmpty(), "no benefits for ${t.id}")
            assertTrue(t.requirements.isNotEmpty(), "no requirements for ${t.id}")
            assertTrue(t.defaultConfig.isNotBlank(), "no default config for ${t.id}")
        }
    }

    private fun writeCount(name: String, text: String) {
        File("build/$name").apply { parentFile.mkdirs() }.writeText(text)
    }

    @Test
    fun portableCatalogHasNoHostData() {
        val snapshot = CatalogAssembler.build(HostDiscovery(), firewallRules = emptyList(), includeDynamic = false)
        assertEquals(0, snapshot.duplicatesRemoved, "portable catalog must not contain duplicate ids")
        assertTrue(snapshot.total >= 5000, "portable catalog has ${snapshot.total} tweaks, expected at least 5000")

        val hostOnlySources = setOf(
            TweakSource.NET_ADAPTER, TweakSource.DNS, TweakSource.IP_INTERFACE, TweakSource.NET_BINDING,
            TweakSource.FIREWALL, TweakSource.STARTUP, TweakSource.DEVICE, TweakSource.DEVICE_POWER,
        )
        assertEquals(emptySet<TweakSource>(), snapshot.tweaks.map { it.source }.filter { it in hostOnlySources }.toSet(),
            "portable catalog must not contain host-only discovery tweaks")

        val ids = snapshot.tweaks.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "ids must be unique")
        assertComplete(snapshot.tweaks)
        val issues = CatalogValidator.validate(snapshot.tweaks)
        assertEquals(emptyList<String>(), issues.map { "${it.tweakId}: ${it.problem}" }, "portable catalog validation issues")

        println("Portable catalog:\n" + snapshot.summary())
        writeCount("catalog-portable-count.txt", snapshot.summary() + "\nTOTAL=${snapshot.total}\n")
    }

    @Test
    fun liveCatalogAddsHostTweaksWithoutDuplicates() {
        val cached = File(".tmp/live_discovery.json")
        val cacheText = if (cached.exists()) cached.readText() else ""
        val discovery = if (cacheText.isNotBlank()) SystemDiscovery.parseJsonOutput(cacheText) else SystemDiscovery.discoverAll()
        val portable = CatalogAssembler.build(HostDiscovery(), firewallRules = emptyList(), includeDynamic = false)
        val snapshot = CatalogAssembler.build(discovery)

        assertEquals(0, snapshot.duplicatesRemoved, "catalog must not contain duplicate ids")
        assertTrue(snapshot.total >= portable.total, "live catalog (${snapshot.total}) must include the portable catalog (${portable.total})")
        assertTrue(snapshot.total >= 5000, "live catalog has ${snapshot.total} tweaks, expected at least 5000")
        assertTrue(snapshot.tweaks.size == snapshot.tweaks.map { it.id }.toSet().size, "ids must be unique")

        val registryBased = snapshot.tweaks.count { it.source == TweakSource.REGISTRY || it.source == TweakSource.GAME }
        // Most registry tweaks are official vendor policy settings from the bundled templates.
        assertTrue(registryBased <= 4000, "registry-based tweaks: $registryBased, expected <= 4000")
        assertComplete(snapshot.tweaks)

        println(snapshot.summary())
        println("Registry-based (incl. games): $registryBased of ${snapshot.total}")
        writeCount("catalog-count.txt", snapshot.summary() + "\nRegistry-based (incl. games): $registryBased\nTOTAL=${snapshot.total}\n")
    }
}
