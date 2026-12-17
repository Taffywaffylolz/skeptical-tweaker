package com.skeptical.tweaks

import com.skeptical.models.FirewallRuleInfo
import com.skeptical.models.HostDiscovery
import com.skeptical.models.Tweak
import com.skeptical.models.TweakSource
import com.skeptical.util.Format
import com.skeptical.winapi.FirewallRegistry
import com.skeptical.winapi.SystemDiscovery

data class CatalogSnapshot(
    val tweaks: List<Tweak>,
    val discovery: HostDiscovery,
    val duplicatesRemoved: Int,
    val unavailableFirewall: Boolean,
    val builtAt: Long = System.currentTimeMillis(),
) {
    val total: Int get() = tweaks.size
    fun countBySource(): Map<TweakSource, Int> = tweaks.groupingBy { it.source }.eachCount()
    fun countByCategory() = tweaks.groupingBy { it.category }.eachCount()
    fun summary(): String = buildString {
        appendLine("Catalog: ${tweaks.size} tweaks (${duplicatesRemoved} duplicate ids removed), built ${Format.isoNow()}")
        countBySource().toSortedMap(compareBy { it.ordinal }).forEach { (s, n) -> appendLine("  ${s.name}: $n") }
    }
}

/** Merges curated catalogs with live host discovery into one unique, ordered tweak collection. */
object CatalogAssembler {
    private fun targetKey(t: Tweak): String =
        com.skeptical.models.TweakRules.resourceKey(t.spec) + "|" + com.skeptical.models.TweakRules.targetSignature(t.spec)

    fun build(
        discovery: HostDiscovery,
        firewallRules: List<FirewallRuleInfo> = resolveFirewallRules(discovery),
        includeDynamic: Boolean = true,
        remote: RemoteCatalogDto? = null,
    ): CatalogSnapshot {
        val all = ArrayList<Tweak>(6000)
        all += RegistryTweaks.all
        // Official policy settings from vendor templates. Skip any policy that writes the same
        // target as a hand-written tweak so the catalog never carries two copies of one setting.
        val existingTargets = all.asSequence().map { targetKey(it) }.toHashSet()
        // Live API entries add to, or replace, bundled policy tweaks. A remote entry replaces a
        // bundled one with the same id or the same registry target.
        val remotePolicies = RegistryTweaksGenerated.fromDtos(remote?.policies.orEmpty())
        val remotePolicyIds = remotePolicies.map { it.id }.toHashSet()
        val remotePolicyTargets = remotePolicies.map { targetKey(it) }.toHashSet()
        for (t in RegistryTweaksGenerated.all) {
            val target = targetKey(t)
            if (t.id in remotePolicyIds || target in remotePolicyTargets) continue
            if (existingTargets.add(target)) all += t
        }
        for (t in remotePolicies) {
            val target = targetKey(t)
            if (existingTargets.add(target)) all += t
        }
        all += StaticTweakFactory.serviceTweaks()
        all += StaticTweakFactory.featureTweaks()
        all += StaticTweakFactory.capabilityTweaks()
        all += StaticTweakFactory.appxTweaks()
        all += StaticTweakFactory.taskTweaks()
        val remoteLogs = remote?.logs.orEmpty()
        val remoteLogNames = remoteLogs.map { it.logName.lowercase() }.toHashSet()
        val logDtos = StaticResources.logs.filter { it.logName.lowercase() !in remoteLogNames } + remoteLogs
        all += StaticTweakFactory.logTweaks(logDtos)
        all += PowerTweaks.tweaks()
        all += PowerTweaksExtra.tweaks()
        all += PowerTweaksExtra2.tweaks()
        all += TcpTweaks.tweaks()
        all += GameTweaks.tweaks()
        all += SystemTweaks.tweaks()
        if (includeDynamic) {
            // Live power-plan options are read from the running PC and added only when no hand-written tweak covers them.
            val coveredPower = all.asSequence().map { com.skeptical.models.TweakRules.resourceKey(it.spec) }.toHashSet()
            all += LivePowerTweaks.tweaks().filter { com.skeptical.models.TweakRules.resourceKey(it.spec) !in coveredPower }
            all += DynamicTweakFactory.tweaks(discovery, firewallRules)
        }
        val unique = LinkedHashMap<String, Tweak>(all.size)
        var duplicates = 0
        for (t in all) {
            if (unique.putIfAbsent(t.id, t) != null) duplicates++
        }
        return CatalogSnapshot(unique.values.toList(), discovery, duplicates, firewallRules.isEmpty())
    }

    private fun resolveFirewallRules(discovery: HostDiscovery): List<FirewallRuleInfo> {
        val fromDiscovery = discovery.firewall.filter { it.enabled && it.action.equals("Allow", true) }
        if (fromDiscovery.isNotEmpty()) return fromDiscovery
        return try {
            FirewallRegistry.enabledAllowRules()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun buildFromLiveDiscovery(remote: RemoteCatalogDto? = null): CatalogSnapshot = build(SystemDiscovery.discoverAll(), remote = remote)
}
