package com.skeptical.tweaks

import com.skeptical.models.AppxSpec
import com.skeptical.models.BcdSpec
import com.skeptical.models.CapabilitySpec
import com.skeptical.models.DevicePowerSpec
import com.skeptical.models.DeviceSpec
import com.skeptical.models.DnsSpec
import com.skeptical.models.EventLogSpec
import com.skeptical.models.FeatureSpec
import com.skeptical.models.FirewallSpec
import com.skeptical.models.FsutilSpec
import com.skeptical.models.GameProfileSpec
import com.skeptical.models.IpInterfaceSpec
import com.skeptical.models.LogAction
import com.skeptical.models.NetAdapterPropSpec
import com.skeptical.models.NetBindingSpec
import com.skeptical.models.NetPowerSpec
import com.skeptical.models.PowerSpec
import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.skeptical.models.RegistrySpec
import com.skeptical.models.ScheduledTaskSpec
import com.skeptical.models.ServiceSpec
import com.skeptical.models.StartupSpec
import com.skeptical.models.TcpGlobalSpec
import com.skeptical.models.TcpTemplateSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakRules
import com.skeptical.models.TweakSource

data class ValidationIssue(val tweakId: String, val problem: String)

/**
 * Static checks over the whole tweak catalog. Used by the automated tests and available to
 * developers before adding a new group of tweaks. It does not execute anything on Windows.
 */
object CatalogValidator {
    private val idPattern = Regex("^[a-z0-9][a-z0-9_.-]*$")
    private val badWords = Regex("\\b(todo|fixme|placeholder|lorem ipsum)\\b")

    fun validate(tweaks: List<Tweak>): List<ValidationIssue> {
        val issues = ArrayList<ValidationIssue>()
        val ids = HashSet<String>()
        val resourceTargets = HashMap<String, Tweak>()

        for (t in tweaks) {
            fun add(problem: String) { issues.add(ValidationIssue(t.id.ifBlank { "(blank id)" }, problem)) }

            if (!ids.add(t.id)) add("duplicate tweak id")
            if (!idPattern.matches(t.id)) add("id has characters outside a-z, 0-9, '_', '.', '-'")
            if (t.name.isBlank()) add("missing name")
            if (t.description.isBlank()) add("missing description")
            if (t.explanation.length < 40) add("explanation is too short")
            if (t.benefits.isEmpty()) add("missing benefits")
            if (t.requirements.isEmpty()) add("missing requirements")
            if (t.defaultConfig.isBlank()) add("missing default configuration")
            if (t.windows.isBlank()) add("missing Windows version requirement")
            val text = (t.name + " " + t.description + " " + t.explanation + " " + t.tags.joinToString(" ")).lowercase()
            badWords.find(text)?.let { add("placeholder text '${it.value}' found in metadata") }

            sourceMismatch(t)?.let { add(it) }
            when (val spec = t.spec) {
                is RegistrySpec -> validateRegistry(spec) { add(it) }
                is ServiceSpec -> if (spec.serviceName.isBlank()) add("service name is blank")
                is ScheduledTaskSpec -> if (spec.taskName.isBlank()) add("scheduled task name is blank")
                is EventLogSpec -> {
                    if (spec.channel.isBlank()) add("event log channel is blank")
                    if (spec.action == LogAction.SET_MAX_SIZE && spec.targetMaxBytes <= 0) add("event log target size must be positive")
                }
                is PowerSpec -> {
                    if (spec.settingGuid.isBlank() || spec.subgroupGuid.isBlank()) add("power setting GUID is blank")
                    if (spec.acValue == null && spec.dcValue == null) add("power tweak has no AC or DC target")
                }
                is TcpGlobalSpec -> {
                    if (spec.setting.isBlank() || spec.value.isBlank()) add("TCP global tweak has a blank setting or value")
                }
                is TcpTemplateSpec -> {
                    if (spec.templateName.isBlank() || spec.property.isBlank() || spec.value.isBlank()) add("TCP template tweak is incomplete")
                    if (!spec.templateName.endsWith("Custom")) add("TCP template '${spec.templateName}' cannot be changed by Set-NetTCPSetting")
                }
                is NetAdapterPropSpec -> if (spec.adapterName.isBlank() || spec.keyword.isBlank() || spec.targetRegistryValue.isBlank()) add("adapter property tweak is incomplete")
                is DnsSpec -> if (spec.serversV4.isEmpty() || spec.serversV4.any { !isIpv4(it) }) add("DNS tweak has no valid IPv4 server list")
                is IpInterfaceSpec -> if (spec.property.isBlank() || spec.value.isBlank() || spec.interfaceIndex <= 0) add("IP interface tweak is incomplete")
                is NetBindingSpec -> if (spec.adapterName.isBlank() || spec.componentId.isBlank()) add("network binding tweak is incomplete")
                is NetPowerSpec -> if (spec.adapterName.isBlank() || spec.property.isBlank()) add("adapter power tweak is incomplete")
                is FirewallSpec -> if (spec.ruleName.isBlank()) add("firewall tweak has a blank rule name")
                is StartupSpec -> if (spec.name.isBlank() || spec.sourceType.isBlank()) add("startup tweak is incomplete")
                is DeviceSpec -> if (spec.instanceId.isBlank()) add("device tweak has a blank instance id")
                is DevicePowerSpec -> if (spec.instanceName.isBlank()) add("device power tweak has a blank instance name")
                is FeatureSpec -> if (spec.featureName.isBlank()) add("feature tweak has a blank feature name")
                is CapabilitySpec -> if (spec.capabilityName.isBlank()) add("capability tweak has a blank capability name")
                is AppxSpec -> if (spec.packageName.isBlank()) add("app package tweak has a blank package name")
                is BcdSpec -> if (spec.element.isBlank() || spec.value.isBlank()) add("boot configuration tweak is incomplete")
                is FsutilSpec -> if (spec.behavior.isBlank() || spec.value.isBlank()) add("fsutil tweak is incomplete")
                is GameProfileSpec -> if (spec.gameId.isBlank() || spec.exeName.isBlank() || spec.setting.isBlank()) add("game profile tweak is incomplete")
            }

            // Two tweaks that write the exact same target to the same resource would make one of them redundant.
            val key = TweakRules.resourceKey(t.spec) + "|" + TweakRules.targetSignature(t.spec)
            val existing = resourceTargets.putIfAbsent(key, t)
            if (existing != null && existing.id != t.id) {
                add("writes the same target as '${existing.id}' for resource ${TweakRules.resourceKey(t.spec)}")
            }
        }
        return issues
    }

    private fun sourceMismatch(t: Tweak): String? {
        val expected = when (t.spec) {
            is RegistrySpec -> setOf(TweakSource.REGISTRY)
            is ServiceSpec -> setOf(TweakSource.SERVICE)
            is ScheduledTaskSpec -> setOf(TweakSource.SCHEDULED_TASK)
            is EventLogSpec -> setOf(TweakSource.EVENT_LOG)
            is PowerSpec -> setOf(TweakSource.POWER, TweakSource.POWER_HIDDEN)
            is TcpGlobalSpec -> setOf(TweakSource.TCP_GLOBAL)
            is TcpTemplateSpec -> setOf(TweakSource.TCP_TEMPLATE)
            is NetAdapterPropSpec -> setOf(TweakSource.NET_ADAPTER)
            is DnsSpec -> setOf(TweakSource.DNS)
            is IpInterfaceSpec -> setOf(TweakSource.IP_INTERFACE)
            is NetBindingSpec -> setOf(TweakSource.NET_BINDING)
            is NetPowerSpec -> setOf(TweakSource.NET_POWER)
            is FirewallSpec -> setOf(TweakSource.FIREWALL)
            is StartupSpec -> setOf(TweakSource.STARTUP)
            is DeviceSpec -> setOf(TweakSource.DEVICE)
            is DevicePowerSpec -> setOf(TweakSource.DEVICE_POWER)
            is FeatureSpec -> setOf(TweakSource.FEATURE)
            is CapabilitySpec -> setOf(TweakSource.CAPABILITY)
            is AppxSpec -> setOf(TweakSource.APPX)
            is BcdSpec -> setOf(TweakSource.BCD)
            is FsutilSpec -> setOf(TweakSource.FSUTIL)
            is GameProfileSpec -> setOf(TweakSource.GAME)
        }
        return if (t.source !in expected) "source ${t.source} does not match spec ${t.spec::class.simpleName}" else null
    }

    private fun validateRegistry(spec: RegistrySpec, add: (String) -> Unit) {
        if (spec.hive.uppercase() !in setOf("HKCU", "HKLM", "HKCR", "HKU", "HKCC")) add("unknown registry hive '${spec.hive}'")
        if (spec.key.isBlank()) add("registry key is blank")
        typeMatches(spec.valueType, spec.applyValue)?.let { add("apply value: $it") }
        spec.revertValue?.let { typeMatches(spec.valueType, it)?.let { msg -> add("revert value: $msg") } }
        if (spec.applyValue.toString().length > 32767) add("registry value is too large")
        if (spec.valueName.length > 16383) add("registry value name is too long")
        if (spec.revertValue == spec.applyValue) add("apply and revert values are identical")
    }

    private fun typeMatches(type: RegType, data: RegData): String? {
        when (type) {
            RegType.DWORD -> {
                if (data !is RegData.Dword) return "expected Dword data for REG_DWORD"
                if (data.value < 0 || data.value > 0xFFFFFFFFL) return "DWORD value ${data.value} is outside 0..4294967295"
            }
            RegType.QWORD -> {
                if (data !is RegData.Qword) return "expected Qword data for REG_QWORD"
                if (data.value < 0) return "QWORD value must not be negative"
            }
            RegType.SZ, RegType.EXPAND_SZ -> if (data !is RegData.Text) return "expected Text data for ${type.label}"
            RegType.MULTI_SZ -> if (data !is RegData.MultiText) return "expected MultiText data for REG_MULTI_SZ"
            RegType.BINARY -> {
                if (data !is RegData.Binary) return "expected Binary data for REG_BINARY"
                if (data.hex.length % 2 != 0 || !data.hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return "binary data is not valid hex"
            }
        }
        return null
    }

    private fun isIpv4(text: String): Boolean {
        val parts = text.split('.')
        if (parts.size != 4) return false
        return parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true && (p.length == 1 || !p.startsWith("0")) }
    }
}
