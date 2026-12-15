package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.RegistrySpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

/**
 * Compact builders for the curated registry catalog. Every entry names an exact registry
 * value, an apply state, and a revert state (a value or deletion). Defaults keep entries
 * readable while every tweak still carries its own id, description and explanation.
 */
internal object RegDsl {
    fun dword(
        id: String, name: String, description: String, category: TweakCategory, hive: String, key: String, value: String,
        on: Long, off: Long?, risk: RiskLevel, admin: Boolean, explanation: String, recommended: Boolean = false,
        impact: ImpactLevel = ImpactLevel.LOW, requirements: List<String> = emptyList(), benefits: List<String> = emptyList(),
        windows: String = "Windows 10 / 11", tags: List<String> = emptyList(),
    ): Tweak = build(
        id, name, description, category, hive, key, value, RegType.DWORD, RegData.Dword(on),
        off?.let { RegData.Dword(it) }, risk, admin, explanation, recommended, impact, requirements, benefits, windows, tags
    )

    fun qword(
        id: String, name: String, description: String, category: TweakCategory, hive: String, key: String, value: String,
        on: Long, off: Long?, risk: RiskLevel, admin: Boolean, explanation: String, recommended: Boolean = false,
        impact: ImpactLevel = ImpactLevel.LOW, requirements: List<String> = emptyList(), benefits: List<String> = emptyList(),
        windows: String = "Windows 10 / 11", tags: List<String> = emptyList(),
    ): Tweak = build(
        id, name, description, category, hive, key, value, RegType.QWORD, RegData.Qword(on),
        off?.let { RegData.Qword(it) }, risk, admin, explanation, recommended, impact, requirements, benefits, windows, tags
    )

    fun sz(
        id: String, name: String, description: String, category: TweakCategory, hive: String, key: String, value: String,
        on: String, off: String?, risk: RiskLevel, admin: Boolean, explanation: String, recommended: Boolean = false,
        impact: ImpactLevel = ImpactLevel.LOW, requirements: List<String> = emptyList(), benefits: List<String> = emptyList(),
        windows: String = "Windows 10 / 11", tags: List<String> = emptyList(), expand: Boolean = false,
    ): Tweak = build(
        id, name, description, category, hive, key, value, if (expand) RegType.EXPAND_SZ else RegType.SZ,
        RegData.Text(on), off?.let { RegData.Text(it) }, risk, admin, explanation, recommended, impact, requirements, benefits, windows, tags
    )

    private fun build(
        id: String, name: String, description: String, category: TweakCategory, hive: String, key: String, valueName: String,
        type: RegType, on: RegData, off: RegData?, risk: RiskLevel, admin: Boolean, explanation: String, recommended: Boolean,
        impact: ImpactLevel, requirements: List<String>, benefits: List<String>, windows: String, tags: List<String>,
    ): Tweak {
        val autoReqs = buildList {
            if (admin) add("Administrator privileges")
            if (requirements.isEmpty()) add("Registry: $hive\\$key\\$valueName (${type.label})") else addAll(requirements)
        }
        val autoBenefits = if (benefits.isNotEmpty()) benefits else listOf(
            "Applies the documented Windows setting: $name",
            "Revert restores the previous registry value (or removes it when it was added)",
        )
        val defaultText = if (off == null) "Value not set (Windows default)" else "Value ${com.skeptical.models.TweakRules.registryValueSummary(off, type)}"
        return Tweak(
            id = id, name = name, description = description, category = category, explanation = explanation,
            benefits = autoBenefits, requirements = autoReqs, risk = risk, requiresAdmin = admin,
            spec = RegistrySpec(hive, key, valueName, type, on, off), source = TweakSource.REGISTRY,
            impact = impact, recommended = recommended, defaultConfig = defaultText, tags = (tags + "registry").distinct(), windows = windows,
        )
    }
}

internal fun Tweak.regTag(tag: String): Tweak = copy(tags = (tags + tag).distinct())
