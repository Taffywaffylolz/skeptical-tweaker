package com.skeptical

import com.skeptical.models.TweakSource
import com.skeptical.tweaks.CatalogAssembler
import com.skeptical.winapi.SystemDiscovery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Validates the merged catalog against live host discovery (or the cached snapshot in
 * .tmp/live_discovery.json when present): at least 2,500 tweaks, all ids unique,
 * registry-based entries at or below 500 (games are registry-backed too), and every tweak
 * carries the required descriptive fields.
 */
class CatalogCountTest {
    @Test
    fun catalogHasAtLeast2500UniqueGenuineTweaks() {
        val cached = File(".tmp/live_discovery.json")
        val cacheText = if (cached.exists()) cached.readText() else ""
        val discovery = if (cacheText.isNotBlank()) SystemDiscovery.parseJsonOutput(cacheText) else SystemDiscovery.discoverAll()
        val snapshot = CatalogAssembler.build(discovery)

        assertEquals(0, snapshot.duplicatesRemoved, "catalog must not contain duplicate ids")
        assertTrue(snapshot.total >= 2500, "catalog has ${snapshot.total} tweaks, expected at least 2500")

        val registryBased = snapshot.tweaks.count { it.source == TweakSource.REGISTRY || it.source == TweakSource.GAME }
        assertTrue(registryBased <= 500, "registry-based tweaks: $registryBased, expected <= 500")

        val ids = snapshot.tweaks.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "ids must be unique")

        for (t in snapshot.tweaks) {
            assertTrue(t.id.isNotBlank(), "blank id")
            assertTrue(t.name.isNotBlank(), "blank name for ${t.id}")
            assertTrue(t.description.isNotBlank(), "blank description for ${t.id}")
            assertTrue(t.explanation.length >= 40, "short explanation for ${t.id}")
            assertTrue(t.benefits.isNotEmpty(), "no benefits for ${t.id}")
            assertTrue(t.requirements.isNotEmpty(), "no requirements for ${t.id}")
            assertTrue(t.defaultConfig.isNotBlank(), "no default config for ${t.id}")
        }

        println(snapshot.summary())
        println("Registry-based (incl. games): $registryBased of ${snapshot.total}")
        File("build/catalog-count.txt").apply { parentFile.mkdirs() }.writeText(
            snapshot.summary() + "\nRegistry-based (incl. games): $registryBased\nTOTAL=${snapshot.total}\n"
        )
    }
}
