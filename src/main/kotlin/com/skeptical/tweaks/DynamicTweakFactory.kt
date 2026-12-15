package com.skeptical.tweaks

import com.skeptical.models.DevicePowerSpec
import com.skeptical.models.DeviceSpec
import com.skeptical.models.DnsSpec
import com.skeptical.models.FirewallRuleInfo
import com.skeptical.models.FirewallSpec
import com.skeptical.models.HostDiscovery
import com.skeptical.models.ImpactLevel
import com.skeptical.models.IpInterfaceSpec
import com.skeptical.models.NetAdapterPropSpec
import com.skeptical.models.NetBindingSpec
import com.skeptical.models.RiskLevel
import com.skeptical.models.StartupSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

/**
 * Builds tweaks for objects that exist only on the running PC: adapter properties, DNS settings,
 * IP interface behaviour, protocol bindings, firewall rules, startup items, devices and device
 * power management. Every entry is generated from live discovery data, never from guesses.
 */
object DynamicTweakFactory {
    private fun sid(value: String, max: Int = 44) = StaticTweakFactory.safeId(value, max)

    data class DnsProvider(val name: String, val servers: List<String>, val note: String)

    val dnsProviders: List<DnsProvider> = listOf(
        DnsProvider("Cloudflare", listOf("1.1.1.1", "1.0.0.1"), "Cloudflare's public resolver with a privacy policy that does not sell query data. It does not filter content."),
        DnsProvider("Cloudflare for Families", listOf("1.1.1.2", "1.0.0.2"), "Cloudflare's family resolver that blocks malware and adult content. Blocked domains return an error instead of loading."),
        DnsProvider("Google Public DNS", listOf("8.8.8.8", "8.8.4.4"), "Google's public resolver. Queries are handled by Google and are not filtered."),
        DnsProvider("Quad9", listOf("9.9.9.9", "149.112.112.112"), "Quad9 blocks malicious domains using threat intelligence and does not charge for the service."),
        DnsProvider("Quad9 without blocking", listOf("9.9.9.10", "149.112.112.10"), "Quad9's unfiltered resolver for cases where security blocking breaks a site."),
        DnsProvider("AdGuard DNS", listOf("94.140.14.14", "94.140.15.15"), "AdGuard DNS blocks ads and trackers at the DNS level. Some sites or apps that rely on those domains may not work."),
        DnsProvider("OpenDNS Home", listOf("208.67.222.222", "208.67.220.220"), "Cisco OpenDNS Home with phishing protection. Optional content filtering is configured in an OpenDNS account."),
        DnsProvider("OpenDNS FamilyShield", listOf("208.67.222.123", "208.67.220.123"), "Cisco OpenDNS resolver that blocks adult content for every device that uses it."),
        DnsProvider("AdGuard Family DNS", listOf("94.140.14.15", "94.140.15.16"), "AdGuard's family resolver that blocks ads, trackers and adult content at the DNS level."),
        DnsProvider("CleanBrowsing Security", listOf("185.228.168.9", "185.228.169.9"), "CleanBrowsing's security filter that blocks malicious domains without restricting most other content."),
        DnsProvider("CleanBrowsing Family", listOf("185.228.168.168", "185.228.169.168"), "CleanBrowsing's family filter that blocks adult content and enforces SafeSearch where supported."),
        DnsProvider("DNS.WATCH", listOf("84.200.69.80", "84.200.70.40"), "A small independent resolver that does not log or filter queries."),
        DnsProvider("Level3 / Verizon", listOf("4.2.2.1", "4.2.2.2"), "Level 3's long-running public resolver; unfiltered and widely reachable."),
        DnsProvider("Control D Free", listOf("76.76.2.0", "76.76.10.0"), "Control D's free anycast resolver with malware blocking. Custom filtering requires an account."),
        DnsProvider("NextDNS Anycast", listOf("45.90.28.0", "45.90.30.0"), "NextDNS anycast resolver endpoints. Without a NextDNS configuration ID these resolve normally and are not filtered; logging and filters are configured in a NextDNS profile."),
        DnsProvider("Yandex DNS Basic", listOf("77.88.8.8", "77.88.8.1"), "Yandex's basic public resolver. It does not filter adult content and is mainly hosted in Russia, so latency from other regions varies."),
        DnsProvider("Yandex DNS Family", listOf("77.88.8.7", "77.88.8.3"), "Yandex's family resolver that blocks adult content. It is mainly hosted in Russia, so latency from other regions varies."),
        DnsProvider("Hurricane Electric DNS", listOf("74.82.42.42"), "Hurricane Electric's free public resolver, run by an internet backbone provider. It is unfiltered and logs minimal data."),
    )

    fun tweaks(discovery: HostDiscovery, firewallRules: List<FirewallRuleInfo>): List<Tweak> {
        val out = ArrayList<Tweak>()
        out += netAdapterTweaks(discovery)
        out += dnsTweaks(discovery)
        out += ipInterfaceTweaks(discovery)
        out += bindingTweaks(discovery)
        out += startupTweaks(discovery)
        out += devicePowerTweaks(discovery)
        out += deviceTweaks(discovery)
        out += firewallTweaks(firewallRules)
        return out
    }

    // ------------------------------------------------------------------ adapter advanced properties

    private fun netAdapterTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (p in d.netProps) {
            val displays = p.validDisplayValues
            val regs = p.validRegistryValues
            if (displays.size <= 1 || displays.size != regs.size) continue
            if (p.displayName.isBlank() || p.keyword.isBlank()) continue
            val current = p.displayValue.trim()
            for (i in displays.indices) {
                val display = displays[i].trim()
                if (display.isEmpty() || display.equals(current, ignoreCase = true)) continue
                val reg = regs[i].trim()
                if (reg.isEmpty()) continue
                val powerish = listOf("power", "wake", "energy", "green", "eee", "gigabit lite", "u-apsd", "mimo", "transmit power", "sleep", "auto disable gigabit", "shutdown wake").any { p.displayName.contains(it, true) }
                val risky = p.displayName.contains("speed & duplex", true) || p.displayName.contains("jumbo", true) || p.displayName.contains("vlan", true)
                val risk = if (risky) RiskLevel.MEDIUM else RiskLevel.LOW
                val category = if (powerish) TweakCategory.POWER else TweakCategory.NETWORK
                val id = "netprop.${sid(p.adapterName + "|" + p.keyword + "|" + display)}"
                out += Tweak(
                    id = id,
                    name = "Set ${p.displayName} to $display on ${p.adapterName}",
                    description = "Change the '${p.displayName}' advanced property of adapter ${p.adapterName} from '$current' to '$display'.",
                    category = category,
                    explanation = netPropExplanation(p.displayName, p.adapterName, current, display),
                    benefits = listOf("Changes a real property exposed by the ${p.adapterName} driver", "Revert restores the previous value '$current'"),
                    requirements = listOf("Administrator privileges", "Network adapter: ${p.adapterName}", "Adapter property: ${p.displayName}"),
                    risk = risk, requiresAdmin = true,
                    spec = NetAdapterPropSpec(p.adapterName, p.keyword, p.displayName, reg, display),
                    source = TweakSource.NET_ADAPTER, impact = ImpactLevel.LOW, recommended = false,
                    defaultConfig = "Device default: ${p.defaultValue ?: "not reported"}; current at discovery: $current",
                    tags = listOf("network", "adapter", p.adapterName.lowercase(), p.keyword.lowercase(), "driver", "advanced-property"),
                )
            }
        }
        return out
    }

    private fun netPropExplanation(name: String, adapter: String, current: String, target: String): String {
        val l = name.lowercase()
        val specific = when {
            l.contains("speed & duplex") -> "Speed & Duplex overrides the link negotiation between the adapter and the switch. Changing it away from Auto Negotiation can force a lower speed or cause the link to fail if the switch does not support the forced mode. Use it only for troubleshooting a negotiation problem, not for general speed gains."
            l.contains("jumbo") -> "Jumbo Frame increases the maximum Ethernet frame size. It only works when the switch, router and every device on the path also support the same frame size; otherwise you get dropped packets or slow transfers. Internet traffic usually stays at 1500 bytes."
            l.contains("vlan") || l.contains("priority & vlan") -> "VLAN and priority settings control 802.1Q tagging between the adapter and a managed switch. On a normal home network VLAN tagging can break connectivity. Use only when your network is configured for it."
            l.contains("interrupt moderation") -> "Interrupt moderation makes the adapter wait briefly and batch interrupts before interrupting the CPU. Disabling it can reduce latency by a small amount at the cost of more CPU use and interrupts; enabling it lowers CPU load and can improve throughput."
            l.contains("rss") || l.contains("receive side scaling") || l.contains("maximum number of rss queues") -> "Receive Side Scaling spreads network receive work across CPU cores and sets how many queues the adapter uses. More queues can help on multi-core CPUs at high throughput; fewer queues reduce CPU wake-ups on low-traffic links."
            l.contains("offload") || l.contains("checksum") || l.contains("large send") || l.contains("packet coalescing") || l.contains("flow control") -> "This is a hardware offload or pacing feature. Offloads move packet work from the CPU to the network adapter, so disabling one usually increases CPU use and can lower throughput. Disabling is useful mainly to diagnose driver bugs, corrupted frames or unusual latency behaviour. Flow control pauses Ethernet traffic instead of dropping frames; disabling it avoids head-of-line pauses but can increase packet loss under congestion."
            l.contains("wake") || l.contains("wowlan") || l.contains("arp offload") || l.contains("ns offload") || l.contains("gtk rekeying") || l.contains("shutdown wake") || l.contains("s0ix") -> "This setting controls Wake-on-LAN or wake-pattern offloading while the PC sleeps. Disabling wake features stops the adapter from waking the PC and saves standby power; enabling lets network traffic or magic packets wake it. It does not change normal network speed."
            l.contains("power saving") || l.contains("energy-efficient") || l.contains("advanced eee") || l.contains("green ethernet") || l.contains("gigabit lite") || l.contains("u-apsd") || l.contains("mimo power save") || l.contains("transmit power") || l.contains("auto disable gigabit") -> "This setting controls adapter power saving. Disabling power saving keeps the link at full performance and can reduce latency spikes or link drops, at the cost of higher power use. Enabling it saves power and may reduce throughput or wake responsiveness depending on the adapter."
            l.contains("roaming aggressiveness") || l.contains("preferred band") || l.contains("channel width") || l.contains("wireless mode") || l.contains("802.11") || l.contains("mixed mode protection") || l.contains("fat channel") || l.contains("throughput booster") || l.contains("sleep on wowlan") -> "This is a Wi-Fi driver setting. Roaming aggressiveness changes how eagerly the adapter switches access points. Preferred band and channel width change which band and width the adapter favours, which can improve throughput or stability with a given router. Wireless mode selects allowed 802.11 standards; disabling a standard can drop the link to a slower rate. Results depend on the router and radio environment."
            else -> "This changes an advanced property exposed by the $adapter network driver."
        }
        return "Changes '$name' on $adapter from '$current' to '$target'. $specific Skeptical does not promise a speed or ping improvement: driver behaviour varies by hardware and network. Revert restores '$current'."
    }

    // ------------------------------------------------------------------ DNS providers

    private fun dnsTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        val adapters = d.adapters.filter { it.interfaceIndex > 0 }
        for (a in adapters) {
            for (provider in dnsProviders) {
                val id = "dns.${sid(a.name + "|" + provider.name)}"
                out += Tweak(
                    id = id,
                    name = "Use ${provider.name} DNS on ${a.name}",
                    description = "Set ${a.name} to use ${provider.name} (${provider.servers.joinToString(", ")}) for IPv4 DNS.",
                    category = TweakCategory.DNS,
                    explanation = "Sets static IPv4 DNS servers ${provider.servers.joinToString(" and ")} on adapter ${a.name}. ${provider.note} " +
                        "Changing the DNS provider does not automatically reduce ping or increase download speed. DNS only resolves names to addresses; the speed of lookups depends on the resolver's distance and cache. " +
                        "The HTTPS/SVCB style DNS-over-HTTPS feature is not configured by this tweak. Revert restores the DNS servers captured before applying (usually automatic/DHCP).",
                    benefits = listOf("Uses the DNS servers you choose", "Revert restores the previous DNS configuration for this adapter"),
                    requirements = listOf("Administrator privileges", "Network adapter: ${a.name}"),
                    risk = if (provider.servers.contains("94.140.14.14")) RiskLevel.LOW else RiskLevel.SAFE,
                    requiresAdmin = true,
                    spec = DnsSpec(a.interfaceIndex, a.name, provider.name, provider.servers),
                    source = TweakSource.DNS, impact = ImpactLevel.LOW, recommended = provider.name == "Cloudflare" || provider.name == "Quad9",
                    defaultConfig = "Automatic (from DHCP or router)",
                    tags = listOf("network", "dns", provider.name.lowercase(), a.name.lowercase(), "privacy"),
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------------ IP interface behaviour

    private fun ipInterfaceTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (i in d.ipInterfaces) {
            if (i.interfaceAlias.contains("Loopback", true)) continue
            val alias = i.interfaceAlias
            val familyLabel = if (i.addressFamily == 2) "IPv4" else if (i.addressFamily == 23) "IPv6" else continue
            val baseId = "${alias.lowercase()}|${i.addressFamily}"
            // Router discovery applies to IPv4; on IPv6, disable managed address configuration (DHCPv6 stateful).
            if (i.addressFamily == 2 && i.routerDiscovery != 0) {
                out += ipTweak(
                    i.interfaceAlias, i.interfaceIndex, i.addressFamily, "RouterDiscovery", "Disabled", "Disabled", "Disable router discovery on $alias (IPv4)",
                    "Tells Windows not to accept IPv4 router discovery advertisements on $alias. The default gateway learned from DHCP keeps working, and this avoids changing routes based on router advertisements. On networks that rely only on router advertisements for the default gateway, connectivity can break. Revert re-enables the previous value.",
                )
            }
            if (i.addressFamily == 23 && i.managedAddressConfiguration) {
                out += ipTweak(
                    i.interfaceAlias, i.interfaceIndex, i.addressFamily, "ManagedAddressConfiguration", "Disabled", "Disabled", "Disable managed address configuration on $alias (IPv6)",
                    "Disables the managed (stateful DHCPv6) address configuration flag on $alias for IPv6. Windows still forms link-local and SLAAC addresses from router advertisements, and DNS learned from router advertisements still works on most networks. Networks that assign IPv6 addresses only through stateful DHCPv6 lose IPv6 connectivity. Revert restores the previous value.",
                )
            }
            // Prefer this adapter for IPv4 traffic with the lowest automatic metric value.
            if (i.addressFamily == 2 && i.interfaceMetric > 1 &&
                d.adapters.any { it.name.equals(i.interfaceAlias, true) && !it.status.equals("Disconnected", true) }
            ) {
                out += Tweak(
                    id = "ipiface.metric1.${sid(i.interfaceAlias + "|" + i.addressFamily)}",
                    name = "Prefer $alias: set IPv4 interface metric to 1",
                    description = "Lower the IPv4 interface metric of $alias to 1 so Windows favours it over other adapters.",
                    category = TweakCategory.NETWORK,
                    explanation = "Sets a manual IPv4 interface metric of 1 on $alias (currently ${i.interfaceMetric}). Windows adds route metrics when choosing a path, so a lower metric makes this adapter preferred for internet traffic when several adapters are connected. This can help when Ethernet and Wi-Fi are both active and you want the wired link used for games or downloads. It does not increase bandwidth or lower ping, and if you apply it to two adapters they tie. Revert restores the previous metric and automatic setting.",
                    benefits = listOf("Makes Windows prefer this adapter when multiple connections are active", "Uses the documented IPv4 interface metric"),
                    requirements = listOf("Administrator privileges", "Interface: $alias (index ${i.interfaceIndex})"),
                    risk = RiskLevel.LOW, requiresAdmin = true,
                    spec = IpInterfaceSpec(i.interfaceIndex, alias, i.addressFamily, "InterfaceMetric", "1", "1"),
                    source = TweakSource.IP_INTERFACE, impact = ImpactLevel.LOW, recommended = false,
                    defaultConfig = "Automatic metric (currently ${i.interfaceMetric})",
                    tags = listOf("network", "tcpip", "interface", "metric", alias.lowercase()),
                )
            }
        }
        return out
    }

    private fun ipTweak(
        alias: String, index: Int, family: Int, property: String, value: String, display: String, name: String, explanation: String,
    ): Tweak = Tweak(
        id = "ipiface.${property.lowercase()}.${sid(alias + "|" + family)}",
        name = name,
        description = "Set $property to $display on interface $alias (${if (family == 2) "IPv4" else "IPv6"}).",
        category = TweakCategory.TCP_IP,
        explanation = explanation,
        benefits = listOf("Changes a Windows IP interface setting with Set-NetIPInterface", "Revert restores the value captured before applying"),
        requirements = listOf("Administrator privileges", "Interface: $alias (index $index)"),
        risk = RiskLevel.LOW, requiresAdmin = true,
        spec = IpInterfaceSpec(index, alias, family, property, value, display),
        source = TweakSource.IP_INTERFACE, impact = ImpactLevel.LOW, recommended = false,
        defaultConfig = "Windows default for $property",
        tags = listOf("network", "tcpip", "interface", alias.lowercase(), property.lowercase()),
    )

    // ------------------------------------------------------------------ protocol bindings

    private val optionalBindingNames = setOf(
        "link-layer topology discovery mapper i/o driver",
        "link-layer topology discovery responder",
        "microsoft lldp protocol driver",
        "qos packet scheduler",
    )

    private fun bindingTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (b in d.bindings) {
            val display = b.displayName
            val lname = display.lowercase()
            val enableDisabled = !b.enabled
            val disableOptional = b.enabled && lname in optionalBindingNames
            if (!enableDisabled && !disableOptional) continue
            val targetEnabled = enableDisabled
            val id = "netbinding.${if (targetEnabled) "enable" else "disable"}.${sid(b.name + "|" + b.componentId)}"
            val name = if (targetEnabled) "Enable '$display' on ${b.name}" else "Disable '$display' on ${b.name}"
            val explanation = if (targetEnabled) {
                "Enables the '$display' protocol binding (${b.componentId}) on adapter ${b.name}. It was disabled at discovery. Enable it if a feature that needs this protocol stopped working. This changes no other adapter."
            } else {
                "Unbinds '$display' (${b.componentId}) from adapter ${b.name}. " +
                    when (lname) {
                        "qos packet scheduler" -> "This removes the QoS packet scheduler from the adapter. Normal internet traffic keeps working; apps that rely on Windows QoS policies or traffic shaping lose that behaviour. The speed gain, if any, is very small."
                        "microsoft lldp protocol driver" -> "This stops LLDP announcements used by managed switches and network topology tools. Home internet access is not affected."
                        else -> "This disables the Link-Layer Topology Discovery protocol, which is used for network mapping and device discovery in File Explorer. File sharing and internet access keep working; other PCs may no longer show this PC in the network map."
                    } + " Revert re-binds the protocol."
            }
            out += Tweak(
                id = id, name = name,
                description = "${if (targetEnabled) "Enable" else "Disable"} the $display binding on ${b.name}.",
                category = TweakCategory.NETWORK, explanation = explanation,
                benefits = listOf(if (targetEnabled) "Restores a protocol binding that was disabled" else "Removes an unused protocol binding from this adapter", "Revert restores the previous binding state"),
                requirements = listOf("Administrator privileges", "Network adapter: ${b.name}", "Component ID: ${b.componentId}"),
                risk = RiskLevel.LOW, requiresAdmin = true,
                spec = NetBindingSpec(b.name, b.adapterIndex, b.componentId, display, targetEnabled),
                source = TweakSource.NET_BINDING, impact = ImpactLevel.LOW, recommended = false,
                defaultConfig = "Binding ${if (b.enabled) "enabled" else "disabled"} at discovery", tags = listOf("network", "binding", "protocol", b.name.lowercase()),
            )
        }
        return out
    }

    // ------------------------------------------------------------------ startup items

    private fun startupTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        val seen = HashSet<String>()
        for (s in d.startup) {
            if (s.name.isBlank()) continue
            val key = (s.sourceType + "|" + s.name + "|" + s.location).lowercase()
            if (!seen.add(key)) continue
            val isRegistry = s.sourceType.startsWith("HK")
            val userScope = s.sourceType == "HKCU_RUN" || s.sourceType == "STARTUP_USER"
            val id = "startup.disable.${sid(key)}"
            val where = when (s.sourceType) {
                "HKCU_RUN" -> "the current user's Run key"
                "HKLM_RUN" -> "the machine-wide Run key (64-bit)"
                "HKLM_RUN32" -> "the machine-wide Run key (32-bit view)"
                "STARTUP_USER" -> "the current user's Startup folder"
                "STARTUP_COMMON" -> "the all-users Startup folder"
                else -> s.location
            }
            val explanation = "Stops '$s.name' from starting automatically at sign-in by removing its entry from $where. " +
                "The program itself is not uninstalled and can still be opened manually from Start or its install folder. " +
                "If the entry is a driver helper, security tray icon or audio/input utility, that tray helper may not start with Windows; associated services and drivers are unchanged. " +
                "Revert restores the startup entry with the command captured before applying: ${s.command.take(160)}." +
                (if (isRegistry) "" else " Folder shortcuts are moved to a backup folder instead of being deleted.")
            out += Tweak(
                id = id, name = "Disable startup item: ${s.name}",
                description = "Stop ${s.name} from launching automatically at sign-in.",
                category = TweakCategory.STARTUP, explanation = explanation,
                benefits = listOf("Reduces programs launched at sign-in", "Keeps the program installed; only the autostart is removed", "Revert restores the previous startup entry"),
                requirements = if (userScope) listOf("Startup location: $where") else listOf("Administrator privileges", "Startup location: $where"),
                risk = RiskLevel.LOW, requiresAdmin = !userScope,
                spec = StartupSpec(s.sourceType, s.name, s.command, s.location, s.registryHive, s.registryKey),
                source = TweakSource.STARTUP, impact = ImpactLevel.LOW, recommended = false,
                defaultConfig = "Starts automatically at sign-in (${s.location})",
                tags = listOf("startup", "autorun", "signin", s.sourceType.lowercase()),
            )
        }
        return out
    }

    // ------------------------------------------------------------------ device power management

    private fun devicePowerTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (p in d.devicePower) {
            if (!p.enable) continue
            val label = friendlyLabelFor(p.instanceName, d)
            val id = "device.power.disable.${sid(p.instanceName)}"
            out += Tweak(
                id = id, name = "Disable power saving for device: $label",
                description = "Stop Windows from turning off '$label' to save power.",
                category = TweakCategory.POWER,
                explanation = "Clears the 'Allow the computer to turn off this device to save power' flag for $label (${p.instanceName}). " +
                    "Windows will no longer power down this device to save energy. This can stop USB devices, network adapters, audio devices or hubs from dropping, waking slowly or stuttering after idle, but it increases standby power use, especially on laptops. " +
                    "The flag is real and reversible; not every device exposes it. Revert re-enables the power saving flag.",
                benefits = listOf("Prevents Windows from powering down this device while idle", "Can fix devices that wake slowly or disconnect after idle", "Revert restores the previous power management flag"),
                requirements = listOf("Administrator privileges", "Device: ${p.instanceName}"),
                risk = RiskLevel.LOW, requiresAdmin = true,
                spec = DevicePowerSpec(p.instanceName, label),
                source = TweakSource.DEVICE_POWER, impact = ImpactLevel.LOW, recommended = false,
                defaultConfig = "Power saving allowed for this device",
                tags = listOf("power", "device", "usb", "latency", label.lowercase().take(30)),
            )
        }
        return out
    }

    private fun friendlyLabelFor(instanceName: String, d: HostDiscovery): String {
        val exact = d.devices.firstOrNull { it.instanceId.equals(instanceName, true) }
        if (exact != null) return exact.friendlyName
        val prefix = instanceName.substringBeforeLast('\\', instanceName)
        val related = d.devices.firstOrNull { it.instanceId.startsWith(prefix, true) || it.instanceId.contains(instanceName.substringAfter('\\', "\u0000"), true) }
        return related?.friendlyName ?: instanceName
    }

    // ------------------------------------------------------------------ safe device disable

    private val safeDeviceClasses = setOf(
        "Bluetooth", "Biometric", "Camera", "Image", "Modem", "SmartCardReader", "Infrared", "Proximity", "Sensors", "WSDPrintDevice",
    )

    private fun deviceTweaks(d: HostDiscovery): List<Tweak> {
        val out = ArrayList<Tweak>()
        val seen = HashSet<String>()
        for (dev in d.devices) {
            if (dev.deviceClass !in safeDeviceClasses) continue
            if (dev.friendlyName.isBlank()) continue
            if (!seen.add(dev.instanceId.lowercase())) continue
            val id = "device.disable.${sid(dev.instanceId)}"
            out += Tweak(
                id = id, name = "Disable device: ${dev.friendlyName}",
                description = "Disable the ${dev.deviceClass} device '${dev.friendlyName}'.",
                category = TweakCategory.APPLICATION,
                explanation = "Disables the Plug and Play device '${dev.friendlyName}' (${dev.deviceClass}, ${dev.instanceId}) with Disable-PnpDevice. " +
                    "Use this when you do not use the device: a webcam, fingerprint reader, Bluetooth radio, modem or sensor. Disabling it stops its driver from loading and can remove wake sources and background activity. " +
                    "The hardware is not removed and the driver is not deleted. Features that need the device stop working until you revert. Revert enables the device again; some devices need a restart to work fully.",
                benefits = listOf("Stops an unused device driver from loading", "Can remove unintended wake sources", "Fully reversible with Enable-PnpDevice"),
                requirements = listOf("Administrator privileges", "Device: ${dev.instanceId}"),
                risk = RiskLevel.MEDIUM, requiresAdmin = true,
                spec = DeviceSpec(dev.instanceId, dev.friendlyName, dev.deviceClass),
                source = TweakSource.DEVICE, impact = ImpactLevel.LOW, recommended = false,
                defaultConfig = "Device ${dev.status.ifBlank { "Present" }} at discovery",
                tags = listOf("device", "pnp", dev.deviceClass.lowercase(), "hardware"),
            )
        }
        return out
    }

    // ------------------------------------------------------------------ firewall rules

    private fun firewallTweaks(rules: List<FirewallRuleInfo>): List<Tweak> {
        val out = ArrayList<Tweak>()
        val seen = HashSet<String>()
        for (r in rules) {
            if (!r.enabled || !r.action.equals("Allow", true)) continue
            val dir = when (r.direction.lowercase()) {
                "inbound", "in" -> "Inbound"
                "outbound", "out" -> "Outbound"
                else -> continue
            }
            if (!seen.add(r.name.lowercase())) continue
            val inbound = dir == "Inbound"
            val appExe = r.appPath.substringAfterLast('\\').substringAfterLast('/')
            val appNote = if (r.appPath.isNotBlank() && !r.appPath.equals("System", true)) {
                if (appExe.isNotBlank()) " The rule applies to $appExe (${r.appPath})." else " The rule applies to ${r.appPath}."
            } else if (r.appPath.equals("System", true)) " The rule applies to Windows system services." else ""
            val explanation = if (inbound) {
                "Disables the enabled inbound Allow firewall rule '${r.displayName}'.$appNote Devices on the network can no longer open connections to this app or service through this rule, which reduces the PC's network exposure. If file sharing, casting, game hosting or another LAN feature stops working, revert this rule. This does not disable Windows Firewall itself."
            } else {
                "Disables the enabled outbound Allow firewall rule '${r.displayName}'.$appNote Windows will block traffic covered by this rule, so the app or service may lose online features or fail to connect. Use it only for apps you want to keep offline; it is not a general speed or ping tweak. Revert re-enables the rule."
            }
            out += Tweak(
                id = "firewall.disable.${sid(r.name)}",
                name = "$dir firewall rule: block ${r.displayName}",
                description = "${if (inbound) "Disable the inbound Allow rule" else "Disable the outbound Allow rule"} ${r.displayName} (${r.name}).",
                category = TweakCategory.SECURITY,
                explanation = explanation,
                benefits = if (inbound) listOf("Closes an inbound port or program exception you do not need", "Reduces network-accessible services", "Revert re-enables the rule")
                else listOf("Blocks an app or service from using this outbound exception", "Can stop unwanted outbound connections", "Revert re-enables the rule"),
                requirements = listOf("Administrator privileges", "Firewall rule: ${r.name}", "Profile: ${r.profile.ifBlank { "any" }}"),
                risk = if (inbound) RiskLevel.LOW else RiskLevel.MEDIUM, requiresAdmin = true,
                spec = FirewallSpec(r.name, r.displayName),
                source = TweakSource.FIREWALL, impact = ImpactLevel.NONE, recommended = false,
                defaultConfig = "Allow rule enabled (${r.direction})",
                tags = listOf("firewall", "network", "security", if (inbound) "inbound" else "outbound", "rule"),
            )
        }
        return out
    }
}
