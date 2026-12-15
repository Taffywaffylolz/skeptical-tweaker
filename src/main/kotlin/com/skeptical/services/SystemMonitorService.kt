package com.skeptical.services

import com.skeptical.models.CpuInfo
import com.skeptical.models.DiskInfo
import com.skeptical.models.GpuInfo
import com.skeptical.models.MemoryInfo
import com.skeptical.models.NetworkSnapshot
import com.skeptical.util.AppLogger
import com.skeptical.util.ProcessRunner
import com.skeptical.winapi.WinRegistry
import oshi.SystemInfo
import oshi.hardware.CentralProcessor
import oshi.hardware.HardwareAbstractionLayer
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicReference

/** Live hardware and OS metrics read from OSHI, native counters and nvidia-smi where available. */
class SystemMonitorService(
    private val discoveryProvider: () -> com.skeptical.models.HostDiscovery = { com.skeptical.models.HostDiscovery() },
) {
    private val systemInfo = SystemInfo()
    private val hal: HardwareAbstractionLayer = systemInfo.hardware
    private val os = systemInfo.operatingSystem

    private var previousTicks: LongArray = LongArray(0)
    private val cpuHistory = ArrayDeque<Float>()
    private val gpuHistory = ArrayDeque<Float>()
    private val memoryHistory = ArrayDeque<Float>()
    private val netDownHistory = ArrayDeque<Float>()
    private val netUpHistory = ArrayDeque<Float>()

    private var gpuStatic: GpuInfo? = null
    private var nvidiaSmiChecked = false
    private var nvidiaSmiAvailable = false
    private var lastNetBytes: Pair<Long, Long>? = null
    private var lastNetSampleTime = 0L
    private var cachedNet: NetworkSnapshot? = null
    private var cachedNetTime = 0L
    private var cachedGateway: String? = null
    private var cachedGatewayInterface = -1
    private var cachedGatewayTime = 0L
    private var cachedNvidia: GpuInfo? = null
    private var cachedNvidiaTime = 0L
    private var cachedOs: Triple<String, String, String>? = null
    private val cachedPowerPlan = AtomicReference("")

    /** Static CPU identity from OSHI. */
    fun cpuInfo(utilization: Double = 0.0, temperature: Double? = null): CpuInfo {
        val processor: CentralProcessor = hal.processor
        val id = processor.processorIdentifier
        val name = id.name.trim().replace(Regex("\\s+"), " ")
        return CpuInfo(
            name = name.ifBlank { "Unknown CPU" },
            physicalCores = processor.physicalProcessorCount,
            logicalCores = processor.logicalProcessorCount,
            baseFrequencyMhz = id.vendorFreq / 1_000_000.0,
            maxFrequencyMhz = processor.maxFreq / 1_000_000.0,
            vendor = id.vendor,
            architecture = System.getProperty("os.arch") ?: "",
            cacheL1Kb = 0,
            cacheL2Kb = 0,
            cacheL3Kb = 0,
            utilization = utilization,
            temperatureC = temperature,
        )
    }

    fun cpuDetail(): CpuInfo {
        val info = cpuInfo()
        return try {
            val cache = hal.processor.processorCaches
            if (cache.isEmpty()) info else {
                var l1 = 0L
                var l2 = 0L
                var l3 = 0L
                for (c in cache) {
                    val size = c.cacheSize
                    when (c.level.toInt()) {
                        1 -> l1 += size
                        2 -> l2 += size
                        3 -> l3 += size
                    }
                }
                info.copy(cacheL1Kb = l1 / 1024, cacheL2Kb = l2 / 1024, cacheL3Kb = l3 / 1024)
            }
        } catch (_: Throwable) { info }
    }

    fun memoryInfo(): MemoryInfo {
        val mem = hal.memory
        val total = mem.total
        val avail = mem.available
        val used = (total - avail).coerceAtLeast(0)
        val vmem = mem.virtualMemory
        val swapTotal = vmem.swapTotal
        val swapUsed = vmem.swapUsed
        return MemoryInfo(
            totalBytes = total,
            availableBytes = avail,
            usedBytes = used,
            usagePercent = if (total > 0) used.toDouble() / total * 100.0 else 0.0,
            swapTotalBytes = swapTotal,
            swapUsedBytes = swapUsed.coerceAtLeast(0),
            virtualTotalBytes = vmem.virtualMax,
            virtualUsedBytes = vmem.virtualInUse,
        )
    }

    fun disks(): List<DiskInfo> {
        return try {
            val stores = os.fileSystem.fileStores
            hal.diskStores.mapNotNull { store ->
                if (store.size <= 0) return@mapNotNull null
                val osStore = stores.firstOrNull { fs ->
                    try { fs.volume.equals(store.name, true) || fs.name.equals(store.name, true) } catch (_: Throwable) { false }
                }
                val total = store.size
                val usable = osStore?.usableSpace ?: 0L
                val used = (total - usable).coerceAtLeast(0)
                DiskInfo(
                    name = store.model ?: store.name,
                    mount = osStore?.mount ?: store.name.substringBefore(" "),
                    fileSystem = osStore?.type ?: "NTFS",
                    totalBytes = total,
                    usableBytes = usable,
                    usedBytes = used,
                    usagePercent = if (total > 0) used.toDouble() / total * 100.0 else 0.0,
                )
            }.sortedBy { it.mount }
        } catch (t: Throwable) {
            AppLogger.warn("Disk enumeration failed", t)
            emptyList()
        }
    }

    fun storageVolumes(): List<DiskInfo> {
        return try {
            os.fileSystem.fileStores.filter { it.totalSpace > 0 && it.mount.isNotBlank() && it.isLocal }.map { fs ->
                val total = fs.totalSpace
                val usable = fs.usableSpace
                val used = (total - usable).coerceAtLeast(0)
                DiskInfo(
                    name = fs.label.ifBlank { fs.name }.ifBlank { fs.description }.take(48),
                    mount = fs.mount,
                    fileSystem = fs.type,
                    totalBytes = total,
                    usableBytes = usable,
                    usedBytes = used,
                    usagePercent = if (total > 0) used.toDouble() / total * 100.0 else 0.0,
                )
            }.sortedBy { it.mount }
        } catch (t: Throwable) {
            AppLogger.warn("Volume enumeration failed", t)
            emptyList()
        }
    }

    private fun nvidiaSmi(): GpuInfo? {
        if (!nvidiaSmiChecked) {
            nvidiaSmiChecked = true
            nvidiaSmiAvailable = ProcessRunner.run(
                listOf("nvidia-smi", "--query-gpu=name", "--format=csv,noheader"), 4
            ).let { it.ok && it.output.isNotBlank() }
        }
        if (!nvidiaSmiAvailable) return null
        // nvidia-smi starts a process, so keep the last reading briefly instead of spawning one every poll.
        val now = System.currentTimeMillis()
        cachedNvidia?.let { if (now - cachedNvidiaTime < 5000) return it }
        val res = ProcessRunner.run(
            listOf("nvidia-smi", "--query-gpu=name,utilization.gpu,temperature.gpu,memory.used,memory.total,driver_version", "--format=csv,noheader,nounits"), 4
        )
        if (!res.ok) return cachedNvidia
        val line = res.output.lines().firstOrNull { it.isNotBlank() } ?: return cachedNvidia
        val p = line.split(',').map { it.trim() }
        if (p.size < 6) return cachedNvidia
        val info = GpuInfo(
            name = p[0],
            vendor = "NVIDIA",
            vramMb = p[4].toLongOrNull() ?: 0L,
            driverVersion = p[5],
            utilization = p[1].toDoubleOrNull(),
            temperatureC = p[2].toDoubleOrNull()?.takeIf { it > 0 },
            memoryUsedMb = p[3].toLongOrNull(),
            memoryTotalMb = p[4].toLongOrNull(),
        )
        cachedNvidia = info
        cachedNvidiaTime = now
        return info
    }

    private fun gpuPsStatic(): GpuInfo? {
        return try {
            val res = ProcessRunner.run(
                listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    "Get-CimInstance Win32_VideoController | Select-Object -First 1 Name,AdapterRAM,DriverVersion,AdapterCompatibility | ConvertTo-Json -Compress"),
                8,
            )
            if (!res.ok) return null
            val json = res.output.lines().firstOrNull { it.trim().startsWith("{") } ?: return null
            val obj = com.skeptical.util.AppJson.parseToJsonElement(json) as? kotlinx.serialization.json.JsonObject ?: return null
            fun field(k: String): String = (obj[k] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
            GpuInfo(
                name = field("Name").ifBlank { "Graphics adapter" },
                vendor = field("AdapterCompatibility"),
                vramMb = (field("AdapterRAM").toDoubleOrNull()?.toLong() ?: 0L) / (1024L * 1024L),
                driverVersion = field("DriverVersion"),
            )
        } catch (_: Throwable) { null }
    }

    fun gpuInfo(): GpuInfo {
        val nv = try { nvidiaSmi() } catch (_: Throwable) { null }
        if (nv != null) return nv
        gpuStatic?.let { return it }
        val ps = gpuPsStatic()
        val cards = try {
            hal.graphicsCards.map { g -> GpuInfo(name = g.name, vendor = g.vendor, vramMb = g.vRam / (1024L * 1024L), driverVersion = g.versionInfo ?: "") }
        } catch (_: Throwable) { emptyList() }
        val chosen = when {
            ps != null && ps.name.isNotBlank() -> if (cards.any { it.vendor.equals("NVIDIA", true) }) {
                cards.firstOrNull { it.vendor.equals("NVIDIA", true) }?.copy(name = ps.name, driverVersion = ps.driverVersion.ifBlank { cards.first().driverVersion }) ?: ps
            } else ps
            cards.isNotEmpty() -> cards.first()
            else -> GpuInfo(name = "No display adapter detected")
        }
        gpuStatic = chosen
        return chosen
    }

    fun allGpus(): List<GpuInfo> {
        val out = ArrayList<GpuInfo>()
        try {
            val res = ProcessRunner.run(
                listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    "Get-CimInstance Win32_VideoController | Select-Object Name,AdapterRAM,DriverVersion,AdapterCompatibility | ConvertTo-Json -Compress"),
                10,
            )
            if (res.ok) {
                val text = res.output.lines().firstOrNull { it.trim().startsWith("{") || it.trim().startsWith("[") }
                if (text != null) {
                    val el = com.skeptical.util.AppJson.parseToJsonElement(text)
                    val arr = when (el) {
                        is kotlinx.serialization.json.JsonArray -> el
                        is kotlinx.serialization.json.JsonObject -> kotlinx.serialization.json.JsonArray(listOf(el))
                        else -> kotlinx.serialization.json.JsonArray(emptyList())
                    }
                    for (item in arr) {
                        val o = item as? kotlinx.serialization.json.JsonObject ?: continue
                        fun s(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        out.add(GpuInfo(
                            name = s("Name") ?: "Graphics adapter",
                            vendor = s("AdapterCompatibility") ?: "",
                            vramMb = (s("AdapterRAM")?.toDoubleOrNull()?.toLong() ?: 0L) / (1024L * 1024L),
                            driverVersion = s("DriverVersion") ?: "",
                        ))
                    }
                }
            }
        } catch (_: Throwable) { }
        return out.ifEmpty { listOf(gpuInfo()) }
    }

    fun osNameAndVersion(): Triple<String, String, String> {
        cachedOs?.let { return it }
        val key = "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion"
        val product = WinRegistry.readString("HKLM", key, "ProductName") ?: "Windows"
        val display = WinRegistry.readString("HKLM", key, "DisplayVersion") ?: WinRegistry.readString("HKLM", key, "ReleaseId") ?: System.getProperty("os.version") ?: ""
        val build = WinRegistry.readString("HKLM", key, "CurrentBuildNumber") ?: WinRegistry.readString("HKLM", key, "CurrentBuild") ?: ""
        val ubr = WinRegistry.readString("HKLM", key, "UBR")
        val buildFull = if (!ubr.isNullOrBlank()) "$build.$ubr" else build
        val name = if (product.contains("Windows 10") && (build.toIntOrNull() ?: 0) >= 22000) product.replace("Windows 10", "Windows 11") else product
        val triple = Triple(name, display, buildFull)
        cachedOs = triple
        return triple
    }

    fun powerPlanName(): String {
        val cached = cachedPowerPlan.get()
        if (cached.isNotBlank()) return cached
        val fromDiscovery = discoveryProvider().powerPlan
        if (fromDiscovery.isNotBlank()) {
            cachedPowerPlan.set(fromDiscovery)
            return fromDiscovery
        }
        val res = ProcessRunner.run(listOf("powercfg", "/getactivescheme"), 6)
        val match = Regex("\\(([^)]+)\\)").find(res.output)
        val name = match?.groupValues?.get(1) ?: ""
        if (name.isNotBlank()) cachedPowerPlan.set(name)
        return name.ifBlank { "Unknown" }
    }

    fun invalidatePowerPlan() { cachedPowerPlan.set("") }

    private fun networkSnapshot(): NetworkSnapshot {
        val now = System.currentTimeMillis()
        cachedNet?.let { if (now - cachedNetTime < 1500) return it }
        val discovery = discoveryProvider()
        val snapshot = try {
            val allIfs = hal.networkIFs
            val nifs = allIfs.filter { !it.displayName.contains("Loopback", true) && it.macaddr != "00:00:00:00:00:00" }
            var chosen = nifs.firstOrNull { n ->
                n.iPv4addr.any { it.isNotBlank() && !it.startsWith("169.254.") } && n.ifOperStatus.name.equals("UP", true)
            } ?: nifs.firstOrNull { it.ifOperStatus.name.equals("UP", true) } ?: nifs.firstOrNull()
            var ipv4 = ""
            var gateway = ""
            if (chosen != null) {
                val n = chosen
                ipv4 = n.iPv4addr.firstOrNull { it.isNotBlank() && !it.startsWith("169.254.") } ?: ""
                if (ipv4.isBlank()) {
                    try {
                        val nis = NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList()
                        val match = nis.firstOrNull { it.name.equals(n.name, true) || it.displayName.equals(n.displayName, true) || it.index == n.index }
                        if (match != null) {
                            ipv4 = match.inetAddresses.toList().filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress }?.hostAddress ?: ""
                        }
                    } catch (_: Throwable) { }
                }
                // The default gateway rarely changes; cache it for a minute to avoid starting PowerShell every poll.
                if (cachedGateway != null && cachedGatewayInterface == n.index && now - cachedGatewayTime < 60_000) {
                    gateway = cachedGateway.orEmpty()
                } else {
                    try {
                        gateway = ProcessRunner.run(listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                            "(Get-NetIPConfiguration -InterfaceIndex ${n.index} -ErrorAction SilentlyContinue | Select-Object -First 1).IPv4DefaultGateway.NextHop"), 5).output.lines().firstOrNull()?.trim().orEmpty()
                    } catch (_: Throwable) { }
                    cachedGateway = gateway
                    cachedGatewayInterface = n.index
                    cachedGatewayTime = now
                }
                n.updateAttributes()
                val received = allIfs.sumOf { it.bytesRecv }
                val sent = allIfs.sumOf { it.bytesSent }
                val prev = lastNetBytes
                val tprev = lastNetSampleTime
                var downRate = 0.0
                var upRate = 0.0
                if (prev != null && now > tprev) {
                    val dt = (now - tprev) / 1000.0
                    downRate = ((received - prev.first).coerceAtLeast(0)) / dt
                    upRate = ((sent - prev.second).coerceAtLeast(0)) / dt
                }
                lastNetBytes = received to sent
                lastNetSampleTime = now
                val adapterName = discovery.adapters.firstOrNull { it.interfaceIndex == n.index }?.name?.takeIf { it.isNotBlank() }
                    ?: discovery.adapters.firstOrNull { it.name.equals(n.displayName, true) || it.description.equals(n.displayName, true) || it.description.equals(n.name, true) }?.name
                    ?: n.displayName
                NetworkSnapshot(
                    adapterName = adapterName,
                    description = n.displayName,
                    status = n.ifOperStatus.name.lowercase(),
                    linkSpeed = if (n.speed > 0) "${n.speed / 1_000_000} Mbps" else "",
                    ipv4 = ipv4,
                    gateway = gateway,
                    macAddress = n.macaddr,
                    receivedBytesPerSec = downRate,
                    sentBytesPerSec = upRate,
                    adapterCount = discovery.adapters.size,
                )
            } else NetworkSnapshot(adapterName = "Not connected", adapterCount = discovery.adapters.size)
        } catch (t: Throwable) {
            AppLogger.warn("Network snapshot failed", t)
            NetworkSnapshot()
        }
        cachedNet = snapshot
        cachedNetTime = now
        return snapshot
    }

    fun invalidateNetwork() {
        cachedNet = null
        cachedGateway = null
        cachedGatewayTime = 0L
    }

    /** One live poll. Returns everything needed by the dashboard and hardware pages. */
    fun sample(): LiveSample {
        val now = System.currentTimeMillis()
        val cpuUtil = try {
            val ticks = hal.processor.systemCpuLoadTicks
            if (previousTicks.isEmpty()) {
                previousTicks = ticks.copyOf()
                Thread.sleep(100)
                val load = hal.processor.getSystemCpuLoadBetweenTicks(previousTicks)
                previousTicks = hal.processor.systemCpuLoadTicks
                load
            } else {
                val load = hal.processor.getSystemCpuLoadBetweenTicks(previousTicks)
                previousTicks = ticks.copyOf()
                load
            }
        } catch (_: Throwable) { 0.0 }
        val cpuPct = (cpuUtil * 100.0).coerceIn(0.0, 100.0)
        val temp = try {
            val t = hal.sensors.cpuTemperature
            if (t > 5.0 && t < 125.0) t else null
        } catch (_: Throwable) { null }
        val cpu = cpuDetail().copy(utilization = cpuPct, temperatureC = temp)
        val memory = memoryInfo()
        val gpu = gpuInfo()
        val gpuPct = gpu.utilization ?: 0.0
        val net = networkSnapshot()
        val osInfo = osNameAndVersion()
        val uptime = try { os.systemUptime } catch (_: Throwable) { 0L }
        val discovery = discoveryProvider()
        val activeServices = discovery.services.count { it.state.equals("Running", true) }
        synchronized(this) {
            push(cpuHistory, cpuPct.toFloat())
            if (gpu.utilization != null) push(gpuHistory, gpuPct.toFloat())
            push(memoryHistory, memory.usagePercent.toFloat())
            push(netDownHistory, net.receivedBytesPerSec.toFloat())
            push(netUpHistory, net.sentBytesPerSec.toFloat())
        }
        return LiveSample(
            cpu = cpu,
            gpu = gpu,
            memory = memory,
            disks = storageVolumes(),
            network = net,
            osName = osInfo.first,
            osVersion = osInfo.second,
            osBuild = osInfo.third,
            uptimeSeconds = uptime,
            powerPlan = powerPlanName(),
            startupCount = discovery.startup.map { it.name + "|" + it.sourceType + "|" + it.location }.distinct().size,
            activeServiceCount = activeServices,
            totalServiceCount = discovery.services.size,
            history = HistorySnapshot(
                cpu = synchronized(this) { cpuHistory.toList() },
                gpu = synchronized(this) { gpuHistory.toList() },
                memory = synchronized(this) { memoryHistory.toList() },
                netDown = synchronized(this) { netDownHistory.toList() },
                netUp = synchronized(this) { netUpHistory.toList() },
            ),
            timestamp = now,
        )
    }

    private fun push(buf: ArrayDeque<Float>, value: Float) {
        buf.addLast(value)
        while (buf.size > 60) buf.removeFirst()
    }
}

data class HistorySnapshot(
    val cpu: List<Float> = emptyList(),
    val gpu: List<Float> = emptyList(),
    val memory: List<Float> = emptyList(),
    val netDown: List<Float> = emptyList(),
    val netUp: List<Float> = emptyList(),
)

data class LiveSample(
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
    val history: HistorySnapshot = HistorySnapshot(),
    val timestamp: Long = 0,
)
