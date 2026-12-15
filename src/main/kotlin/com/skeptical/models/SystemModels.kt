package com.skeptical.models

data class CpuInfo(
    val name: String = "Detecting...",
    val physicalCores: Int = 0,
    val logicalCores: Int = 0,
    val baseFrequencyMhz: Double = 0.0,
    val maxFrequencyMhz: Double = 0.0,
    val vendor: String = "",
    val architecture: String = "",
    val cacheL1Kb: Long = 0,
    val cacheL2Kb: Long = 0,
    val cacheL3Kb: Long = 0,
    val utilization: Double = 0.0,
    val temperatureC: Double? = null,
)

data class GpuInfo(
    val name: String = "Detecting...",
    val vendor: String = "",
    val vramMb: Long = 0,
    val driverVersion: String = "",
    val utilization: Double? = null,
    val temperatureC: Double? = null,
    val memoryUsedMb: Long? = null,
    val memoryTotalMb: Long? = null,
)

data class MemoryInfo(
    val totalBytes: Long = 0,
    val availableBytes: Long = 0,
    val usedBytes: Long = 0,
    val usagePercent: Double = 0.0,
    val swapTotalBytes: Long = 0,
    val swapUsedBytes: Long = 0,
    val virtualTotalBytes: Long = 0,
    val virtualUsedBytes: Long = 0,
)

data class DiskInfo(
    val name: String,
    val mount: String,
    val fileSystem: String,
    val totalBytes: Long,
    val usableBytes: Long,
    val usedBytes: Long,
    val usagePercent: Double,
    val isRemovable: Boolean = false,
)

data class NetworkSnapshot(
    val adapterName: String = "Not connected",
    val description: String = "",
    val status: String = "",
    val linkSpeed: String = "",
    val ipv4: String = "",
    val gateway: String = "",
    val dnsServers: List<String> = emptyList(),
    val macAddress: String = "",
    val ssid: String = "",
    val receivedBytesPerSec: Double = 0.0,
    val sentBytesPerSec: Double = 0.0,
    val latencyMs: Double? = null,
    val adapterCount: Int = 0,
)

data class DashboardMetrics(
    val cpu: CpuInfo = CpuInfo(),
    val gpu: GpuInfo = GpuInfo(),
    val memory: MemoryInfo = MemoryInfo(),
    val disks: List<DiskInfo> = emptyList(),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val osName: String = "Windows",
    val osVersion: String = "",
    val osBuild: String = "",
    val uptimeSeconds: Long = 0,
    val powerPlan: String = "",
    val startupCount: Int = 0,
    val activeServiceCount: Int = 0,
    val totalServiceCount: Int = 0,
    val appliedTweakCount: Int = 0,
    val catalogSize: Int = 0,
    val availableTweakCount: Int = 0,
    val cpuHistory: List<Float> = emptyList(),
    val gpuHistory: List<Float> = emptyList(),
    val memoryHistory: List<Float> = emptyList(),
    val netDownHistory: List<Float> = emptyList(),
    val netUpHistory: List<Float> = emptyList(),
    val healthScore: Int = 0,
    val healthSummary: String = "Collecting system data",
    val isAdmin: Boolean = false,
    val lastUpdated: Long = 0L,
)

data class StaticSystemInfo(
    val cpu: CpuInfo = CpuInfo(),
    val gpus: List<GpuInfo> = emptyList(),
    val motherboardManufacturer: String = "Unknown",
    val motherboardModel: String = "Unknown",
    val biosVendor: String = "Unknown",
    val biosVersion: String = "Unknown",
    val biosDate: String = "Unknown",
    val memoryModules: List<MemoryModuleInfo> = emptyList(),
    val drives: List<DriveDetail> = emptyList(),
    val osName: String = "Windows",
    val osEdition: String = "",
    val osVersion: String = "",
    val osBuild: String = "",
    val osArch: String = "",
    val installDate: String = "",
    val computerName: String = "",
    val username: String = "",
    val networkAdapters: List<AdapterDetail> = emptyList(),
    val drivers: List<DriverDetail> = emptyList(),
    val totalMemoryBytes: Long = 0,
)

data class MemoryModuleInfo(
    val slot: String,
    val manufacturer: String,
    val partNumber: String,
    val capacityGb: Double,
    val speedMhz: Int,
    val type: String,
    val formFactor: String,
)

data class DriveDetail(
    val model: String,
    val serial: String,
    val interfaceType: String,
    val mediaType: String,
    val sizeBytes: Long,
    val partitions: String,
    val firmware: String,
    val healthStatus: String = "Unknown",
    val temperatureC: Double? = null,
    val smartStatus: String = "Unavailable",
)

data class AdapterDetail(
    val name: String,
    val description: String,
    val mac: String,
    val status: String,
    val speed: String,
    val ipv4: String,
    val driverVersion: String = "",
    val driverDate: String = "",
)

data class DriverDetail(
    val publishedName: String,
    val originalName: String,
    val provider: String,
    val className: String,
    val version: String,
    val date: String,
    val signer: String = "",
)

data class ServiceInfo(
    val name: String,
    val displayName: String,
    val startMode: String,
    val state: String,
    val pathName: String = "",
)

data class ScheduledTaskInfo(
    val taskPath: String,
    val taskName: String,
    val state: String,
)

data class EventLogInfo(
    val logName: String,
    val logType: String,
    val maxSizeBytes: Long,
    val isEnabled: Boolean,
)

data class OptionalFeatureInfo(val name: String, val installState: Int)

data class AppxInfo(
    val name: String,
    val packageFullName: String,
    val packageFamilyName: String,
    val installLocation: String,
    val isFramework: Boolean,
)

data class AdapterInfo(
    val name: String,
    val interfaceGuid: String,
    val interfaceIndex: Int,
    val description: String,
    val status: String,
    val linkSpeed: String,
    val macAddress: String,
)

data class NetPropInfo(
    val adapterName: String,
    val displayName: String,
    val keyword: String,
    val displayValue: String,
    val validDisplayValues: List<String> = emptyList(),
    val validRegistryValues: List<String> = emptyList(),
    val defaultValue: String? = null,
)

data class NetPropState(
    val adapterName: String,
    val keyword: String,
    val displayValue: String,
    val registryValue: String?,
)

data class IpInterfaceInfo(
    val interfaceAlias: String,
    val interfaceIndex: Int,
    val addressFamily: Int,
    val dhcp: Boolean,
    val interfaceMetric: Int,
    val weakHostSend: Boolean,
    val weakHostReceive: Boolean,
    val forwarding: Boolean,
    val ignoreDefaultRoutes: Boolean,
    val routerDiscovery: Int,
    val managedAddressConfiguration: Boolean,
    val advertiseDefaultRoute: Boolean,
)

data class BindingInfo(
    val name: String,
    val displayName: String,
    val componentId: String,
    val enabled: Boolean,
    val adapterIndex: Int = 0,
)

data class StartupItem(
    val name: String,
    val command: String,
    val location: String,
    val user: String,
    val sourceType: String,
    val registryHive: String? = null,
    val registryKey: String? = null,
)

data class FirewallRuleInfo(
    val name: String,
    val displayName: String,
    val enabled: Boolean,
    val direction: String,
    val action: String,
    val profile: String,
    val appPath: String = "",
)

data class DeviceInfo(
    val friendlyName: String,
    val instanceId: String,
    val deviceClass: String,
    val status: String,
    val problem: Int?,
)

data class DevicePowerInfo(val instanceName: String, val enable: Boolean)

data class CapabilityInfo(val name: String, val state: String)

data class HostDiscovery(
    val services: List<ServiceInfo> = emptyList(),
    val tasks: List<ScheduledTaskInfo> = emptyList(),
    val logs: List<EventLogInfo> = emptyList(),
    val features: List<OptionalFeatureInfo> = emptyList(),
    val capabilities: List<CapabilityInfo> = emptyList(),
    val appx: List<AppxInfo> = emptyList(),
    val adapters: List<AdapterInfo> = emptyList(),
    val netProps: List<NetPropInfo> = emptyList(),
    val netPropState: List<NetPropState> = emptyList(),
    val ipInterfaces: List<IpInterfaceInfo> = emptyList(),
    val bindings: List<BindingInfo> = emptyList(),
    val startup: List<StartupItem> = emptyList(),
    val firewall: List<FirewallRuleInfo> = emptyList(),
    val devices: List<DeviceInfo> = emptyList(),
    val devicePower: List<DevicePowerInfo> = emptyList(),
    val powerPlan: String = "",
    val activePowerSettingValues: Map<String, Pair<Long, Long>> = emptyMap(),
    val isAdmin: Boolean = false,
    val discoveryErrors: List<String> = emptyList(),
)
