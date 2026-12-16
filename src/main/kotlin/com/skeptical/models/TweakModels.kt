package com.skeptical.models

import kotlinx.serialization.Serializable

enum class TweakCategory(val title: String, val iconKey: String, val page: String) {
    WINDOWS_PERFORMANCE("Windows Performance", "speed", "performance"),
    GAMING_PERFORMANCE("Gaming Performance", "sports_esports", "gaming"),
    WINDOWS_10("Windows 10 Optimization", "history", "performance"),
    WINDOWS_11("Windows 11 Optimization", "auto_awesome", "performance"),
    CPU("CPU Optimization", "memory", "cpu"),
    GPU("GPU Optimization", "developer_board", "gpu"),
    NVIDIA("NVIDIA Optimization", "videocard", "gpu"),
    AMD("AMD Optimization", "videocard", "gpu"),
    INTEL("Intel Optimization", "memory", "cpu"),
    RAM("RAM Optimization", "storage", "memory"),
    STORAGE("Storage Optimization", "hard_drive", "storage"),
    SSD("SSD Optimization", "save", "storage"),
    HDD("HDD Optimization", "album", "storage"),
    NETWORK("Network Optimization", "wifi", "network"),
    DNS("DNS Configuration", "dns", "network"),
    TCP_IP("TCP/IP Configuration", "lan", "network"),
    PRIVACY("Privacy", "shield", "privacy"),
    TELEMETRY("Telemetry", "sensors_off", "privacy"),
    SERVICES("Windows Services", "settings_suggest", "services"),
    STARTUP("Startup Optimization", "rocket_launch", "startup"),
    BACKGROUND_APPS("Background Applications", "apps", "applications"),
    POWER("Power Management", "bolt", "power"),
    INPUT_LATENCY("Input Latency", "touch_app", "gaming"),
    MOUSE("Mouse Optimization", "mouse", "gaming"),
    KEYBOARD("Keyboard Optimization", "keyboard", "gaming"),
    AUDIO("Audio Optimization", "graphic_eq", "performance"),
    DISPLAY("Display Optimization", "monitor", "gpu"),
    FILE_EXPLORER("File Explorer", "folder", "performance"),
    WINDOWS_INTERFACE("Windows Interface", "dashboard", "performance"),
    SECURITY("Windows Security", "lock", "privacy"),
    APPLICATION("Application Optimization", "widgets", "applications"),
    BROWSER("Browser Optimization", "public", "applications"),
    MAINTENANCE("General System Maintenance", "build", "performance");

    companion object {
        fun fromSlug(value: String): TweakCategory =
            entries.firstOrNull { it.name.equals(value, true) || it.title.equals(value, true) } ?: WINDOWS_PERFORMANCE
    }
}

enum class RiskLevel(val label: String, val order: Int) {
    SAFE("Safe", 0),
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3),
    EXPERIMENTAL("Experimental", 4)
}

enum class ImpactLevel(val label: String, val order: Int) {
    NONE("No measurable effect", 0),
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3)
}

enum class TweakSource(val label: String) {
    REGISTRY("Registry"),
    SERVICE("Windows service"),
    SCHEDULED_TASK("Scheduled task"),
    EVENT_LOG("Event log"),
    POWER("Power configuration"),
    POWER_HIDDEN("Power configuration"),
    FEATURE("Windows feature"),
    CAPABILITY("Windows capability"),
    APPX("App package"),
    NET_ADAPTER("Network driver"),
    DNS("DNS client"),
    TCP_GLOBAL("TCP global"),
    TCP_TEMPLATE("TCP template"),
    IP_INTERFACE("IP interface"),
    NET_BINDING("Network binding"),
    NET_POWER("Adapter power"),
    FIREWALL("Firewall rule"),
    STARTUP("Startup item"),
    DEVICE("Plug and Play device"),
    DEVICE_POWER("Device power"),
    BCD("Boot configuration"),
    FSUTIL("NTFS behaviour"),
    GAME("Game profile")
}

enum class TweakStatus(val label: String) {
    UNKNOWN("Checking"),
    NOT_APPLIED("Not applied"),
    APPLIED("Applied"),
    CUSTOM("Custom value"),
    UNAVAILABLE("Unavailable"),
    ERROR("Error")
}

data class TweakRuntimeState(
    val status: TweakStatus = TweakStatus.UNKNOWN,
    val detail: String = "",
    val currentValue: String = "",
    val lastChecked: Long = 0L
)

@Serializable
enum class RegType(val code: Int, val label: String) {
    DWORD(4, "REG_DWORD"),
    QWORD(11, "REG_QWORD"),
    SZ(1, "REG_SZ"),
    EXPAND_SZ(2, "REG_EXPAND_SZ"),
    MULTI_SZ(7, "REG_MULTI_SZ"),
    BINARY(3, "REG_BINARY")
}

sealed interface RegData {
    data class Dword(val value: Long) : RegData
    data class Qword(val value: Long) : RegData
    data class Text(val value: String) : RegData
    data class MultiText(val values: List<String>) : RegData
    data class Binary(val hex: String) : RegData
}

enum class ServiceStartMode(val win32Value: Int, val label: String) {
    BOOT(0, "Boot"), SYSTEM(1, "System"), AUTO(2, "Automatic"), MANUAL(3, "Manual"), DISABLED(4, "Disabled")
}

enum class TaskAction(val label: String) { DISABLE("Disable"), DELETE("Remove") }

enum class LogAction { DISABLE, SET_MAX_SIZE }

sealed interface TweakSpec

data class RegistrySpec(
    val hive: String,
    val key: String,
    val valueName: String,
    val valueType: RegType,
    val applyValue: RegData,
    val revertValue: RegData?,
) : TweakSpec

data class ServiceSpec(
    val serviceName: String,
    val displayName: String,
    val targetMode: ServiceStartMode,
    val delayedAuto: Boolean = false,
) : TweakSpec

data class ScheduledTaskSpec(
    val taskPath: String,
    val taskName: String,
    val action: TaskAction,
) : TweakSpec

data class EventLogSpec(
    val channel: String,
    val action: LogAction,
    val targetMaxBytes: Long = 0L,
) : TweakSpec

data class PowerSpec(
    val schemeGuid: String = "SCHEME_CURRENT",
    val subgroupGuid: String,
    val settingGuid: String,
    val settingName: String,
    val subgroupName: String,
    val acValue: Long? = null,
    val dcValue: Long? = null,
    val valueLabel: String,
) : TweakSpec

data class TcpGlobalSpec(val setting: String, val value: String, val displaySetting: String, val displayValue: String) : TweakSpec

data class TcpTemplateSpec(
    val templateName: String,
    val property: String,
    val value: String,
    val displayProperty: String,
    val displayValue: String,
) : TweakSpec

data class NetAdapterPropSpec(
    val adapterName: String,
    val keyword: String,
    val displayName: String,
    val targetRegistryValue: String,
    val targetDisplayValue: String,
) : TweakSpec

data class DnsSpec(
    val interfaceIndex: Int,
    val adapterName: String,
    val providerName: String,
    val serversV4: List<String>,
) : TweakSpec

data class IpInterfaceSpec(
    val interfaceIndex: Int,
    val interfaceAlias: String,
    val addressFamily: Int,
    val property: String,
    val value: String,
    val displayValue: String,
) : TweakSpec

data class NetBindingSpec(
    val adapterName: String,
    val adapterIndex: Int,
    val componentId: String,
    val displayName: String,
    val targetEnabled: Boolean = false,
) : TweakSpec

data class NetPowerSpec(
    val adapterName: String,
    val adapterIndex: Int,
    val property: String,
    val targetValue: Boolean,
    val displayProperty: String,
) : TweakSpec

data class FirewallSpec(
    val ruleName: String,
    val displayName: String,
) : TweakSpec

data class StartupSpec(
    val sourceType: String,
    val name: String,
    val command: String,
    val location: String,
    val registryHive: String? = null,
    val registryKey: String? = null,
) : TweakSpec

data class DeviceSpec(
    val instanceId: String,
    val friendlyName: String,
    val deviceClass: String,
) : TweakSpec

data class DevicePowerSpec(
    val instanceName: String,
    val deviceLabel: String,
) : TweakSpec

data class FeatureSpec(val featureName: String, val targetEnabled: Boolean = false, val blockedReason: String? = null) : TweakSpec

data class CapabilitySpec(val capabilityName: String, val targetPresent: Boolean = false, val blockedReason: String? = null) : TweakSpec

data class AppxSpec(
    val packageName: String,
    val packageFamilyName: String? = null,
    val installed: Boolean = true,
    val blockedReason: String? = null,
) : TweakSpec

data class BcdSpec(val element: String, val value: String) : TweakSpec

data class FsutilSpec(val behavior: String, val value: String) : TweakSpec

data class GameProfileSpec(
    val gameId: String,
    val gameName: String,
    val exeName: String,
    val setting: String,
    val dwordValue: Long? = null,
    val stringValue: String? = null,
) : TweakSpec

/** A single, individually identifiable optimization. */
data class Tweak(
    val id: String,
    val name: String,
    val description: String,
    val category: TweakCategory,
    val explanation: String,
    val benefits: List<String>,
    val requirements: List<String> = emptyList(),
    val risk: RiskLevel = RiskLevel.LOW,
    val requiresAdmin: Boolean = false,
    val spec: TweakSpec,
    val source: TweakSource,
    val impact: ImpactLevel = ImpactLevel.LOW,
    val recommended: Boolean = false,
    val defaultConfig: String = "Windows default",
    val tags: List<String> = emptyList(),
    val windows: String = "Windows 10 / 11",
)

object TweakRules {
    fun resourceKey(spec: TweakSpec): String = when (spec) {
        is RegistrySpec -> "reg:${spec.hive.uppercase()}\\${spec.key.lowercase()}\\${spec.valueName.lowercase()}"
        is ServiceSpec -> "service:${spec.serviceName.lowercase()}"
        is ScheduledTaskSpec -> "task:${(spec.taskPath + spec.taskName).lowercase()}"
        is EventLogSpec -> "log:${spec.channel.lowercase()}"
        is PowerSpec -> "power:${spec.subgroupGuid}:${spec.settingGuid}:${if (spec.acValue != null) "ac" else ""}${if (spec.dcValue != null) "dc" else ""}"
        is TcpGlobalSpec -> "tcp.global:${spec.setting.lowercase()}"
        is TcpTemplateSpec -> "tcp.template:${spec.templateName.lowercase()}:${spec.property.lowercase()}"
        is NetAdapterPropSpec -> "net.adapter:${spec.adapterName.lowercase()}:${spec.keyword.lowercase()}"
        is DnsSpec -> "dns:${spec.interfaceIndex}"
        is IpInterfaceSpec -> "ip.interface:${spec.interfaceIndex}:${spec.addressFamily}:${spec.property.lowercase()}"
        is NetBindingSpec -> "net.binding:${spec.adapterIndex}:${spec.componentId.lowercase()}"
        is NetPowerSpec -> "net.power:${spec.adapterIndex}:${spec.property.lowercase()}"
        is FirewallSpec -> "firewall:${spec.ruleName.lowercase()}"
        is StartupSpec -> "startup:${spec.sourceType.lowercase()}:${spec.location.lowercase()}:${spec.name.lowercase()}"
        is DeviceSpec -> "device:${spec.instanceId.lowercase()}"
        is DevicePowerSpec -> "device.power:${spec.instanceName.lowercase()}"
        is FeatureSpec -> "feature:${spec.featureName.lowercase()}"
        is CapabilitySpec -> "capability:${spec.capabilityName.lowercase()}"
        is AppxSpec -> "appx:${spec.packageName.lowercase()}"
        is BcdSpec -> "bcd:${spec.element.lowercase()}"
        is FsutilSpec -> "fsutil:${spec.behavior.lowercase()}"
        is GameProfileSpec -> "game:${spec.gameId.lowercase()}:${spec.exeName.lowercase()}:${spec.setting.lowercase()}"
    }

    fun targetSignature(spec: TweakSpec): String = when (spec) {
        is RegistrySpec -> "reg:${spec.applyValue}"
        is ServiceSpec -> "service:${spec.targetMode}:${spec.delayedAuto}"
        is ScheduledTaskSpec -> "task:${spec.action}"
        is EventLogSpec -> "log:${spec.action}:${spec.targetMaxBytes}"
        is PowerSpec -> "power:${spec.acValue}:${spec.dcValue}"
        is TcpGlobalSpec -> "tcp:${spec.value}"
        is TcpTemplateSpec -> "tcp:${spec.property}:${spec.value}"
        is NetAdapterPropSpec -> "net:${spec.targetRegistryValue}"
        is DnsSpec -> "dns:${spec.serversV4.joinToString(",")}"
        is IpInterfaceSpec -> "ip:${spec.value}"
        is NetBindingSpec -> "binding:${spec.targetEnabled}"
        is NetPowerSpec -> "netpower:${spec.targetValue}"
        is FirewallSpec -> "firewall:disabled"
        is StartupSpec -> "startup:disabled"
        is DeviceSpec -> "device:disabled"
        is DevicePowerSpec -> "devicepower:disabled"
        is FeatureSpec -> "feature:${spec.targetEnabled}"
        is CapabilitySpec -> "capability:${spec.targetPresent}"
        is AppxSpec -> "appx:removed"
        is BcdSpec -> "bcd:${spec.value}"
        is FsutilSpec -> "fsutil:${spec.value}"
        is GameProfileSpec -> "game:${spec.dwordValue}:${spec.stringValue}"
    }

    fun registryValueSummary(data: RegData?, type: RegType): String = when (data) {
        null -> "(value removed)"
        is RegData.Dword -> data.value.toString()
        is RegData.Qword -> data.value.toString()
        is RegData.Text -> "\"${data.value}\""
        is RegData.MultiText -> data.values.joinToString("; ") { "\"$it\"" }
        is RegData.Binary -> data.hex
    }
}

/** Serializable DTO used by bundled registry catalog files. */
@Serializable
data class RegistryTweakDto(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val explanation: String,
    val benefits: List<String> = emptyList(),
    val requirements: List<String> = emptyList(),
    val risk: String = "LOW",
    val admin: Boolean = false,
    val hive: String,
    val key: String,
    val valueName: String = "",
    val type: String = "DWORD",
    val on: String = "",
    val off: String? = null,
    val impact: String = "LOW",
    val recommended: Boolean = true,
    val windows: String = "10,11",
    val tags: List<String> = emptyList(),
)
