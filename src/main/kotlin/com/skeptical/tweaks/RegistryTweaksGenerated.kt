package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.util.AppJson
import com.skeptical.util.AppLogger
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/**
 * Official policy settings generated from the vendor policy templates:
 *  - Windows 10 22H2 and Windows 11 25H2 Administrative Templates (ADMX/ADML)
 *  - Google Chrome Enterprise policy templates
 *  - Microsoft Edge policy templates
 *  - Mozilla Firefox policy templates
 *
 * Only single-value policies and simple enum choices are included. Security protections,
 * update controls, recovery features, logging, remote management and obsolete settings are
 * filtered out by the generator before this file is bundled. Every entry writes a real
 * registry value under a standard Windows policy key.
 */
object RegistryTweaksGenerated {
    @Serializable
    data class Dto(
        val id: String,
        val name: String,
        val description: String,
        val category: String,
        val hive: String,
        val key: String,
        val valueName: String,
        val type: String,
        val on: String,
        val off: String? = null,
        val risk: String = "LOW",
        val admin: Boolean = true,
        val windows: String = "Windows 10 / 11",
        val explanation: String,
        val tags: List<String> = emptyList(),
    )

    val all: List<Tweak> by lazy { load() }

    private fun load(): List<Tweak> {
        val text = StaticResources.readText("catalog/policies.json") ?: return emptyList()
        val dtos = try {
            AppJson.decodeFromString(ListSerializer(Dto.serializer()), text)
        } catch (t: Throwable) {
            AppLogger.warn("Could not load generated policy catalog: ${t.message}")
            return emptyList()
        }
        return fromDtos(dtos)
    }

    /** Builds tweaks from server-supplied policy entries with the same validation as bundled ones. */
    fun fromDtos(dtos: List<Dto>): List<Tweak> = dtos.mapNotNull { build(it) }

    private fun build(d: Dto): Tweak? {
        val category = TweakCategory.entries.firstOrNull { it.name == d.category } ?: TweakCategory.WINDOWS_PERFORMANCE
        val risk = when (d.risk.uppercase()) {
            "HIGH" -> RiskLevel.HIGH
            "MEDIUM" -> RiskLevel.MEDIUM
            "SAFE" -> RiskLevel.SAFE
            else -> RiskLevel.LOW
        }
        val tags = d.tags
        return when (d.type.uppercase()) {
            "DWORD" -> {
                val on = d.on.toLongOrNull() ?: return null
                val off = d.off?.toLongOrNull()
                if (d.off != null && off == null) return null
                RegDsl.dword(
                    id = d.id, name = d.name, description = d.description, category = category,
                    hive = d.hive, key = d.key, value = d.valueName, on = on, off = off,
                    risk = risk, admin = d.admin, explanation = d.explanation, recommended = false,
                    impact = ImpactLevel.NONE, windows = d.windows, tags = tags,
                )
            }
            "QWORD" -> {
                val on = d.on.toLongOrNull() ?: return null
                val off = d.off?.toLongOrNull()
                if (d.off != null && off == null) return null
                RegDsl.qword(
                    id = d.id, name = d.name, description = d.description, category = category,
                    hive = d.hive, key = d.key, value = d.valueName, on = on, off = off,
                    risk = risk, admin = d.admin, explanation = d.explanation, recommended = false,
                    impact = ImpactLevel.NONE, windows = d.windows, tags = tags,
                )
            }
            "SZ", "EXPAND_SZ" -> RegDsl.sz(
                id = d.id, name = d.name, description = d.description, category = category,
                hive = d.hive, key = d.key, value = d.valueName, on = d.on, off = d.off,
                risk = risk, admin = d.admin, explanation = d.explanation, recommended = false,
                impact = ImpactLevel.NONE, windows = d.windows, tags = tags,
                expand = d.type.equals("EXPAND_SZ", true),
            )
            else -> null
        }
    }
}
