package com.skeptical.services

import com.skeptical.models.AdapterDetail
import com.skeptical.models.DriveDetail
import com.skeptical.models.DriverDetail
import com.skeptical.models.MemoryModuleInfo
import com.skeptical.models.StaticSystemInfo
import com.skeptical.util.AppLogger
import com.skeptical.util.Format
import com.skeptical.winapi.WinRegistry
import oshi.SystemInfo
import java.time.Instant
import java.time.ZoneId

/** Static hardware and Windows inventory. Collected once and cached; drivers can be refreshed. */
class SystemInfoService(private val monitor: SystemMonitorService) {
    private val systemInfo = SystemInfo()
    private val hal = systemInfo.hardware

    @Volatile private var cached: StaticSystemInfo? = null
    @Volatile private var cachedDrivers: List<DriverDetail>? = null

    fun staticInfo(refresh: Boolean = false): StaticSystemInfo {
        cached?.let { if (!refresh) return it }
        val info = collect()
        cached = info
        return info
    }

    fun drivers(refresh: Boolean = false): List<DriverDetail> {
        cachedDrivers?.let { if (!refresh) return it }
        val list = collectDrivers()
        cachedDrivers = list
        if (cached != null) cached = cached!!.copy(drivers = list)
        return list
    }

    fun refreshAll(): StaticSystemInfo {
        cachedDrivers = null
        cached = null
        return staticInfo(refresh = true)
    }

    private fun memoryModules(): List<MemoryModuleInfo> {
        return psJsonObjects(
            "Get-CimInstance Win32_PhysicalMemory | Select-Object DeviceLocator,Manufacturer,PartNumber,Capacity,Speed,ConfiguredClockSpeed,SMBIOSMemoryType,FormFactor",
            20,
        ).map { o ->
            val typeCode = o.number("SMBIOSMemoryType").toInt()
            val type = when (typeCode) {
                20 -> "DDR"; 21 -> "DDR2"; 24 -> "DDR3"; 26 -> "DDR4"; 34 -> "DDR5"; 35 -> "LPDDR4"; 36 -> "LPDDR5"
                else -> if (typeCode > 0) "Type $typeCode" else "Unknown"
            }
            val ff = when (o.number("FormFactor").toInt()) {
                8 -> "DIMM"; 12 -> "SODIMM"; 13 -> "SRIMM"; else -> "Unknown"
            }
            val speed = o.number("ConfiguredClockSpeed").takeIf { it > 0 } ?: o.number("Speed")
            MemoryModuleInfo(
                slot = o.text("DeviceLocator").ifBlank { "Slot" },
                manufacturer = o.text("Manufacturer").trim().ifBlank { "Unknown" },
                partNumber = o.text("PartNumber").trim().ifBlank { "Unknown" },
                capacityGb = o.number("Capacity") / (1024.0 * 1024.0 * 1024.0),
                speedMhz = speed.toInt(),
                type = type,
                formFactor = ff,
            )
        }.sortedBy { it.slot }
    }

    private fun drives(): List<DriveDetail> {
        val disks = psJsonObjects(
            "Get-PhysicalDisk | Select-Object FriendlyName,SerialNumber,MediaType,BusType,Size,FirmwareVersion,HealthStatus",
            25,
        )
        val partitionSummary = try {
            com.skeptical.util.ProcessRunner.run(
                listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    "Get-Disk | ForEach-Object { [pscustomobject]@{ n=\$_.Number; p=[string]\$_.PartitionStyle; m=((Get-Partition -DiskNumber \$_.Number -ErrorAction SilentlyContinue | ForEach-Object { \$_.DriveLetter } | Where-Object { \$_ } ) -join ',') } } | ConvertTo-Json -Compress"),
                12,
            )
        } catch (_: Throwable) { null }
        val partitions = HashMap<Int, String>()
        if (partitionSummary != null && partitionSummary.ok) {
            try {
                val line = partitionSummary.output.lines().firstOrNull { it.trim().startsWith("[") || it.trim().startsWith("{") }
                if (line != null) {
                    val el = com.skeptical.util.AppJson.parseToJsonElement(line.trim())
                    val arr = when (el) {
                        is kotlinx.serialization.json.JsonArray -> el
                        is kotlinx.serialization.json.JsonObject -> kotlinx.serialization.json.JsonArray(listOf(el))
                        else -> kotlinx.serialization.json.JsonArray(emptyList())
                    }
                    arr.forEachIndexed { idx, item ->
                        val o = item as? kotlinx.serialization.json.JsonObject ?: return@forEachIndexed
                        val n = o.text("n").toIntOrNull() ?: idx
                        val letters = o.text("m")
                        partitions[n] = if (letters.isBlank()) o.text("p").ifBlank { "No drive letter" } else "Drive ${letters}"
                    }
                }
            } catch (_: Throwable) { }
        }
        return disks.mapIndexed { index, o ->
            val rawHealth = o.text("HealthStatus").ifBlank { "Unknown" }
            DriveDetail(
                model = o.text("FriendlyName").ifBlank { "Disk ${index + 1}" },
                serial = o.text("SerialNumber").trim().ifBlank { "Unknown" },
                interfaceType = o.text("BusType").ifBlank { "Unknown" },
                mediaType = o.text("MediaType").ifBlank { "Unspecified" },
                sizeBytes = o.number("Size"),
                partitions = partitions[index] ?: "See Disk Management",
                firmware = o.text("FirmwareVersion").trim().ifBlank { "Unknown" },
                healthStatus = rawHealth,
                temperatureC = null,
                smartStatus = if (rawHealth.equals("Healthy", true)) "Windows reports Healthy" else "Windows reports $rawHealth",
            )
        }
    }

    private fun adapters(): List<AdapterDetail> {
        return psJsonObjects(
            "Get-NetAdapter | ForEach-Object { [pscustomobject]@{ name=\$_.Name; desc=\$_.InterfaceDescription; mac=\$_.MacAddress; status=[string]\$_.Status; speed=[string]\$_.LinkSpeed; ip=((Get-NetIPAddress -InterfaceIndex \$_.ifIndex -AddressFamily IPv4 -ErrorAction SilentlyContinue | Select-Object -First 1).IPAddress); driverVersion=[string]\$_.DriverVersion; driverDate=[string]\$_.DriverDate } }",
            25,
        ).map { o ->
            AdapterDetail(
                name = o.text("name"),
                description = o.text("desc"),
                mac = o.text("mac"),
                status = o.text("status"),
                speed = o.text("speed"),
                ipv4 = o.text("ip"),
                driverVersion = o.text("driverVersion"),
                driverDate = parsePsDate(o.text("driverDate")),
            )
        }
    }

    private fun collectDrivers(): List<DriverDetail> {
        return try {
            psJsonObjects(
                "Get-CimInstance Win32_PnPSignedDriver | Where-Object { \$_.DeviceName -and \$_.DriverProviderName } | Select-Object DeviceName,DriverProviderName,DriverVersion,DriverDate,Signer,DeviceClass,PdoName",
                35,
            ).map { o ->
                DriverDetail(
                    publishedName = o.text("PdoName").ifBlank { o.text("DeviceName") },
                    originalName = o.text("DeviceName"),
                    provider = o.text("DriverProviderName").ifBlank { "Unknown" },
                    className = o.text("DeviceClass").ifBlank { "Unknown" },
                    version = o.text("DriverVersion").ifBlank { "Unknown" },
                    date = parsePsDate(o.text("DriverDate")),
                    signer = o.text("Signer").ifBlank { "Unknown" },
                )
            }.sortedWith(compareBy({ it.className.lowercase() }, { it.originalName.lowercase() }))
        } catch (t: Throwable) {
            AppLogger.warn("Driver enumeration failed", t)
            emptyList()
        }
    }

    private fun collect(): StaticSystemInfo {
        val cpu = monitor.cpuDetail()
        val gpus = monitor.allGpus()
        val key = "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion"
        val product = WinRegistry.readString("HKLM", key, "ProductName") ?: "Windows"
        val display = WinRegistry.readString("HKLM", key, "DisplayVersion") ?: ""
        val buildNum = WinRegistry.readString("HKLM", key, "CurrentBuildNumber") ?: ""
        val ubr = WinRegistry.readString("HKLM", key, "UBR") ?: ""
        val build = if (ubr.isNotBlank()) "$buildNum.$ubr" else buildNum
        val edition = WinRegistry.readString("HKLM", key, "EditionID") ?: display
        val osName = if (product.contains("Windows 10") && (buildNum.toIntOrNull() ?: 0) >= 22000) product.replace("Windows 10", "Windows 11") else product
        val installRaw = WinRegistry.read("HKLM", key, "InstallDate")
        val installDate = try {
            val secs = (installRaw as? com.skeptical.winapi.RegRead.Present)?.data.let { d ->
                (d as? com.skeptical.models.RegData.Dword)?.value
            }
            if (secs != null && secs > 0) Format.dateTime(secs * 1000).substringBefore(",") else "Unknown"
        } catch (_: Throwable) { "Unknown" }

        val boardManu = try { hal.computerSystem.baseboard.manufacturer } catch (_: Throwable) { "Unknown" }
        val boardModel = try { hal.computerSystem.baseboard.model } catch (_: Throwable) { "Unknown" }
        val firmware = try { hal.computerSystem.firmware } catch (_: Throwable) { null }
        val totalMem = try { hal.memory.total } catch (_: Throwable) { 0L }

        val drivers = cachedDrivers ?: collectDrivers().also { cachedDrivers = it }
        return StaticSystemInfo(
            cpu = cpu,
            gpus = gpus,
            motherboardManufacturer = boardManu.ifBlank { "Unknown" },
            motherboardModel = boardModel.ifBlank { "Unknown" },
            biosVendor = firmware?.manufacturer?.ifBlank { "Unknown" } ?: "Unknown",
            biosVersion = firmware?.version?.ifBlank { "Unknown" } ?: "Unknown",
            biosDate = firmware?.releaseDate?.take(10)?.ifBlank { "Unknown" } ?: "Unknown",
            memoryModules = memoryModules(),
            drives = drives(),
            osName = osName,
            osEdition = edition,
            osVersion = display.ifBlank { System.getProperty("os.version") ?: "" },
            osBuild = build,
            osArch = System.getProperty("os.arch") ?: "",
            installDate = installDate,
            computerName = System.getenv("COMPUTERNAME") ?: "Unknown",
            username = System.getenv("USERNAME") ?: "Unknown",
            networkAdapters = adapters(),
            drivers = drivers,
            totalMemoryBytes = totalMem,
        )
    }
}
