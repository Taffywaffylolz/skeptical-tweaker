package com.skeptical.winapi

import com.skeptical.models.AdapterInfo
import com.skeptical.models.AppxInfo
import com.skeptical.models.BindingInfo
import com.skeptical.models.CapabilityInfo
import com.skeptical.models.DeviceInfo
import com.skeptical.models.DevicePowerInfo
import com.skeptical.models.EventLogInfo
import com.skeptical.models.FirewallRuleInfo
import com.skeptical.models.HostDiscovery
import com.skeptical.models.IpInterfaceInfo
import com.skeptical.models.NetPropInfo
import com.skeptical.models.NetPropState
import com.skeptical.models.OptionalFeatureInfo
import com.skeptical.models.ScheduledTaskInfo
import com.skeptical.models.ServiceInfo
import com.skeptical.models.StartupItem
import com.skeptical.util.AppJson
import com.skeptical.util.AppLogger
import com.skeptical.util.PowerShell
import com.skeptical.util.asArray
import com.skeptical.util.bool
import com.skeptical.util.int
import com.skeptical.util.long
import com.skeptical.util.obj
import com.skeptical.util.str
import com.skeptical.util.stringList
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

object SystemDiscovery {
    fun discoveryScript(): String {
        val stream = SystemDiscovery::class.java.getResourceAsStream("/scripts/discover.ps1")
            ?: error("Missing discovery script resource")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun discoverAll(): HostDiscovery {
        val result = PowerShell.run(discoveryScript(), timeoutSeconds = 180)
        if (result.output.isBlank()) {
            AppLogger.warn("System discovery returned no data: ${result.launchError ?: "exit ${result.exitCode}"}")
            return HostDiscovery(isAdmin = AdminUtils.isAdmin(), discoveryErrors = listOf("Discovery returned no data."))
        }
        return parseJsonOutput(result.output)
    }

    /** Parses the JSON emitted by discover.ps1 (or a previously captured copy of it). */
    fun parseJsonOutput(output: String): HostDiscovery {
        val jsonText = extractJson(output)
        return try {
            val root = AppJson.parseToJsonElement(jsonText) as JsonObject
            parse(root)
        } catch (t: Throwable) {
            AppLogger.error("Could not parse discovery output", t)
            HostDiscovery(isAdmin = AdminUtils.isAdmin(), discoveryErrors = listOf("Could not parse discovery data."))
        }
    }

    private fun extractJson(output: String): String {
        val start = output.indexOf('{')
        val end = output.lastIndexOf('}')
        return if (start >= 0 && end > start) output.substring(start, end + 1) else output.trim()
    }

    private fun parse(root: JsonObject): HostDiscovery {
        val services = root["services"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ServiceInfo(name, o.str("DisplayName"), o.str("StartMode"), o.str("State"), o.str("PathName"))
        }
        val tasks = root["tasks"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("TaskName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ScheduledTaskInfo(o.str("TaskPath").ifBlank { "\\" }, name, o.str("State"))
        }
        val logs = root["logs"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("LogName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            EventLogInfo(name, o.str("LogType"), o.long("MaximumSizeInBytes"), o.bool("IsEnabled", true))
        }
        val features = root["features"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            OptionalFeatureInfo(name, o.int("InstallState"))
        }
        val capabilities = root["capabilities"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CapabilityInfo(name, o.str("State"))
        }
        val appx = root["appx"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            AppxInfo(name, o.str("PackageFullName"), o.str("PackageFamilyName"), o.str("InstallLocation"), o.bool("IsFramework"))
        }
        val adapters = root["adapters"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            AdapterInfo(name, o.str("InterfaceGuid"), o.int("InterfaceIndex"), o.str("InterfaceDescription"), o.str("Status"), o.str("LinkSpeed"), o.str("MacAddress"))
        }
        val netProps = root["netProps"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name")
            val keyword = o.str("RegistryKeyword")
            if (name.isBlank() || keyword.isBlank()) return@mapNotNull null
            NetPropInfo(name, o.str("DisplayName"), keyword, o.str("DisplayValue"), o.stringList("ValidDisplayValues"), o.stringList("ValidRegistryValues"), o["DefaultValue"]?.takeIf { it !is JsonNull }?.let { it.toString().trim('"') })
        }
        val netPropState = root["netPropState"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name")
            val kw = o.str("RegistryKeyword")
            if (name.isBlank() || kw.isBlank()) return@mapNotNull null
            NetPropState(name, kw, o.str("DisplayValue"), o["RegistryValue"]?.takeIf { it !is JsonNull }?.let { it.toString().trim('"') })
        }
        val ipInterfaces = root["ipInterfaces"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val alias = o.str("InterfaceAlias").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            IpInterfaceInfo(
                alias, o.int("InterfaceIndex"), o.int("AddressFamily"), o.bool("Dhcp"), o.int("InterfaceMetric"),
                o.bool("WeakHostSend"), o.bool("WeakHostReceive"), o.bool("Forwarding"), o.bool("IgnoreDefaultRoutes"),
                o.int("RouterDiscovery"), o.bool("ManagedAddressConfiguration"), o.bool("AdvertiseDefaultRoute")
            )
        }
        val adapterIndexByName = adapters.associate { it.name.lowercase() to it.interfaceIndex }
        val bindings = root["bindings"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name")
            val cid = o.str("ComponentID")
            if (name.isBlank() || cid.isBlank()) return@mapNotNull null
            BindingInfo(name, o.str("DisplayName"), cid, o.bool("Enabled"), adapterIndexByName[name.lowercase()] ?: 0)
        }
        val firewall = root["firewall"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            FirewallRuleInfo(name, o.str("DisplayName").ifBlank { name }, o.bool("Enabled"), o.str("Direction"), o.str("Action"), o.str("Profile"))
        }
        val devices = root["devices"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val id = o.str("InstanceId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val problem = o["Problem"]?.takeIf { it !is JsonNull }?.let { runCatching { it.toString().toInt() }.getOrNull() }
            DeviceInfo(o.str("FriendlyName").ifBlank { id }, id, o.str("Class"), o.str("Status"), problem)
        }
        val devicePower = root["devicePower"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val instance = o.str("InstanceName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            DevicePowerInfo(instance, o.bool("Enable", true))
        }
        val startup = root["startup"].asArray().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val name = o.str("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            StartupItem(name, o.str("command"), o.str("location"), "", o.str("sourceType"), o.str("registryHive").ifBlank { null }, o.str("registryKey").ifBlank { null })
        }
        val plan = root.str("powerPlan")
        return HostDiscovery(
            services = services, tasks = tasks, logs = logs, features = features, capabilities = capabilities, appx = appx,
            adapters = adapters, netProps = netProps, netPropState = netPropState, ipInterfaces = ipInterfaces, bindings = bindings,
            startup = startup, firewall = firewall, devices = devices, devicePower = devicePower, powerPlan = plan,
            isAdmin = root.bool("isAdmin")
        )
    }
}
