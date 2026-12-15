package com.skeptical.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.DriverDetail
import com.skeptical.models.StaticSystemInfo
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.InfoRow
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

private fun reportText(info: StaticSystemInfo): String = buildString {
    appendLine("Skeptical system report")
    appendLine("Computer: ${info.computerName}  User: ${info.username}")
    appendLine("OS: ${info.osName} ${info.osEdition} ${info.osVersion} build ${info.osBuild} (${info.osArch}), installed ${info.installDate}")
    appendLine("CPU: ${info.cpu.name} | ${info.cpu.physicalCores}C/${info.cpu.logicalCores}T | ${Format.mhz(info.cpu.baseFrequencyMhz)} base, ${Format.mhz(info.cpu.maxFrequencyMhz)} max | ${info.cpu.vendor}")
    appendLine("Motherboard: ${info.motherboardManufacturer} ${info.motherboardModel}")
    appendLine("BIOS: ${info.biosVendor} ${info.biosVersion} (${info.biosDate})")
    appendLine("Memory: ${Format.bytes(info.totalMemoryBytes)}")
    info.memoryModules.forEach { appendLine("  RAM: ${it.slot} ${it.capacityGb} GB ${it.type} ${it.formFactor} ${it.speedMhz} MHz ${it.manufacturer} ${it.partNumber}") }
    info.gpus.forEach { appendLine("GPU: ${it.name} | ${it.vendor} | VRAM ${it.vramMb} MB | driver ${it.driverVersion}") }
    info.drives.forEach { appendLine("Drive: ${it.model} | ${it.mediaType} ${it.interfaceType} | ${Format.bytes(it.sizeBytes)} | health ${it.healthStatus} | ${it.partitions}") }
    info.networkAdapters.forEach { appendLine("Adapter: ${it.name} | ${it.description} | ${it.status} | ${it.ipv4} | ${it.mac} | driver ${it.driverVersion}") }
    appendLine("Drivers: ${info.drivers.size} signed drivers reported by Windows")
}

@Composable
fun SystemInfoScreen(state: AppState) {
    val accent = LocalAccent.current
    var refreshTick by remember { mutableStateOf(0) }
    val info by produceState<StaticSystemInfo?>(initialValue = null, refreshTick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.systemInfo.staticInfo(refresh = refreshTick > 0) } catch (_: Throwable) { null }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "System Information",
            subtitle = "Hardware and Windows inventory collected from OSHI and WMI on this PC.",
            actions = {
                SkButton("Refresh", { refreshTick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Copy report", {
                    val i = info
                    if (i == null) state.toast("Report not ready", "Wait for the hardware scan to finish.", ToastKind.INFO)
                    else {
                        try {
                            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(reportText(i)), null)
                            state.toast("System report copied", "The plain-text inventory is now on the clipboard.", ToastKind.SUCCESS)
                        } catch (t: Throwable) {
                            state.toast("Could not copy the report", t.message ?: "", ToastKind.ERROR)
                        }
                    }
                }, icon = Icons.Rounded.ContentCopy, style = SkButtonStyle.SECONDARY, compact = true, enabled = info != null)
            },
        )
        Spacer(Modifier.height(18.dp))

        val i = info
        if (i == null) {
            SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Collecting hardware and Windows details…", color = SkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Querying SMBIOS, Win32_PhysicalMemory, Get-PhysicalDisk, Get-NetAdapter and signed drivers.", color = SkColors.TextMuted, fontSize = 11.5.sp)
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column {
                            SectionTitle("Windows", "${i.computerName} • ${i.username}")
                            Spacer(Modifier.height(6.dp))
                            InfoRow("Edition", "${i.osName} ${i.osEdition}")
                            InfoRow("Version", i.osVersion.ifBlank { "—" })
                            InfoRow("Build", i.osBuild.ifBlank { "—" })
                            InfoRow("Architecture", i.osArch)
                            InfoRow("Installed", i.installDate)
                            InfoRow("Total memory", Format.bytes(i.totalMemoryBytes))
                        }
                    }
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column {
                            SectionTitle("Processor")
                            Spacer(Modifier.height(6.dp))
                            Text(i.cpu.name, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
                            Spacer(Modifier.height(4.dp))
                            InfoRow("Cores / threads", "${i.cpu.physicalCores} physical • ${i.cpu.logicalCores} logical")
                            InfoRow("Base / max clock", "${Format.mhz(i.cpu.baseFrequencyMhz)} / ${Format.mhz(i.cpu.maxFrequencyMhz)}")
                            InfoRow("Cache", "L1 ${i.cpu.cacheL1Kb} KB • L2 ${i.cpu.cacheL2Kb} KB • L3 ${i.cpu.cacheL3Kb} KB")
                            InfoRow("Vendor", i.cpu.vendor.ifBlank { "—" })
                            InfoRow("Architecture", i.cpu.architecture.ifBlank { "—" })
                        }
                    }
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column {
                            SectionTitle("Motherboard & BIOS")
                            Spacer(Modifier.height(6.dp))
                            InfoRow("Board vendor", i.motherboardManufacturer)
                            InfoRow("Board model", i.motherboardModel)
                            InfoRow("BIOS vendor", i.biosVendor)
                            InfoRow("BIOS version", i.biosVersion)
                            InfoRow("BIOS date", i.biosDate)
                            InfoRow("Graphics adapters", i.gpus.joinToString(", ") { g -> g.name }.ifBlank { "—" })
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column(Modifier.heightInMax(250.dp).verticalScroll(rememberScrollState())) {
                            SectionTitle("Graphics adapters", "${i.gpus.size} reported")
                            Spacer(Modifier.height(8.dp))
                            i.gpus.forEach { g ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                    Column(Modifier.weight(1f)) {
                                        Text(g.name, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("${g.vendor.ifBlank { "Unknown vendor" }} • ${if (g.vramMb > 0) "${g.vramMb} MB VRAM" else "VRAM not reported"} • driver ${g.driverVersion.ifBlank { "—" }}", color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp)
                                    }
                                }
                            }
                        }
                    }
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column(Modifier.heightInMax(250.dp).verticalScroll(rememberScrollState())) {
                            SectionTitle("Memory modules", "${i.memoryModules.size} reported")
                            Spacer(Modifier.height(8.dp))
                            if (i.memoryModules.isEmpty()) Text("SMBIOS did not report module details on this PC.", color = SkColors.TextMuted, fontSize = 11.5.sp)
                            i.memoryModules.forEach { m ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${m.slot} — ${String.format(java.util.Locale.ENGLISH, "%.0f", m.capacityGb)} GB ${m.type} ${m.formFactor} @ ${m.speedMhz} MHz", color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Text("${m.manufacturer} • ${m.partNumber}", color = SkColors.TextMuted, fontSize = 10.5.sp)
                                    }
                                }
                            }
                        }
                    }
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column(Modifier.heightInMax(250.dp).verticalScroll(rememberScrollState())) {
                            SectionTitle("Storage devices", "${i.drives.size} reported")
                            Spacer(Modifier.height(8.dp))
                            if (i.drives.isEmpty()) Text("No physical drive details were returned by Get-PhysicalDisk.", color = SkColors.TextMuted, fontSize = 11.5.sp)
                            i.drives.forEach { dr ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(dr.model, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Text("${dr.mediaType} • ${dr.interfaceType} • ${Format.bytes(dr.sizeBytes)} • ${dr.healthStatus} • ${dr.partitions}", color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp)
                                        Text("Serial ${dr.serial} • Firmware ${dr.firmware}", color = SkColors.TextMuted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkCard(Modifier.weight(1.4f), padding = PaddingValues(15.dp)) {
                        Column {
                            SectionTitle("Network adapters", "${i.networkAdapters.size} adapters")
                            Spacer(Modifier.height(8.dp))
                            i.networkAdapters.forEach { a ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${a.name} — ${a.description}", color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${a.ipv4.ifBlank { "No IPv4" }} • ${a.mac} • driver ${a.driverVersion.ifBlank { "—" }} ${a.driverDate}", color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Badge("${a.status.ifBlank { "Unknown" }} • ${a.speed}", if (a.status.equals("Up", true)) SkColors.Success else SkColors.TextMuted)
                                }
                            }
                        }
                    }
                    SkCard(Modifier.weight(1f), padding = PaddingValues(15.dp)) {
                        Column {
                            SectionTitle("Installed drivers", "${i.drivers.size} signed drivers")
                            Spacer(Modifier.height(8.dp))
                            Text("Windows reports ${i.drivers.size} signed driver packages. Classes: ${i.drivers.groupingBy { it.className }.eachCount().entries.sortedByDescending { it.value }.take(6).joinToString(", ") { "${it.key} (${it.value})" }}.", color = SkColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 17.sp)
                            Spacer(Modifier.height(10.dp))
                            SkButton("Open Drivers page", { state.navigate(AppPage.DRIVERS) }, icon = Icons.Rounded.SettingsEthernet, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

private fun Modifier.heightInMax(max: androidx.compose.ui.unit.Dp): Modifier = this.heightIn(max = max)

