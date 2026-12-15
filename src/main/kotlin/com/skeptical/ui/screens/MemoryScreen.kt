package com.skeptical.ui.screens

import com.skeptical.ui.components.ChipButton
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.MemoryModuleInfo
import com.skeptical.models.TweakCategory
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.InfoRow
import com.skeptical.ui.components.LineChart
import com.skeptical.ui.components.MiniRing
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkProgressBar
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MemoryScreen(state: AppState) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val d = state.dashboard
    val mem = d?.memory ?: state.container.monitor.memoryInfo()
    var refreshTick by remember { mutableStateOf(0) }
    val modules by produceState<List<MemoryModuleInfo>>(initialValue = emptyList(), refreshTick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.systemInfo.staticInfo(refresh = refreshTick > 0).memoryModules } catch (_: Throwable) { emptyList() }
        }
    }
    val memTweaks = state.filteredTweaks(preset = {
        it.category == TweakCategory.RAM || it.tags.any { tag -> tag == "ram" || tag == "memory" }
    })

    var tab by remember { mutableStateOf("Overview") }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Memory",
            subtitle = "Physical RAM usage, installed modules, virtual memory and Windows Memory Diagnostic.",
            actions = {
                SkButton("Refresh modules", { refreshTick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = refreshTick > 0 && modules.isEmpty())
                SkButton("Memory Diagnostic", {
                    state.askConfirm(
                        com.skeptical.ui.ConfirmRequest(
                            title = "Run Windows Memory Diagnostic?",
                            message = "This opens the built-in mdsched.exe tool. It will ask you to restart the PC to test RAM. Skeptical does not restart Windows for you; save your work before choosing 'Restart now'.",
                            confirmLabel = "Open Memory Diagnostic",
                            onConfirm = {
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { state.container.maintenance.launchMemoryDiagnostic() }
                                    state.toast(r.message, r.detail, if (r.ok) ToastKind.SUCCESS else ToastKind.ERROR)
                                }
                            },
                        )
                    )
                }, icon = Icons.Rounded.HealthAndSafety, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton("Overview", tab == "Overview", { tab = "Overview" })
            ChipButton("Tweaks", tab == "Tweaks", { tab = "Tweaks" }, count = memTweaks.size)
        }
        Spacer(Modifier.height(18.dp))

        if (tab == "Overview") {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Overview
            SkCard(Modifier.weight(1.05f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MiniRing(mem.usagePercent.toFloat() / 100f, color = if (mem.usagePercent > 85) SkColors.Warning else accent, size = 54.dp, label = Format.percent(mem.usagePercent))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Physical memory", color = SkColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                            Text("${Format.bytes(mem.usedBytes)} used", color = SkColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("of ${Format.bytes(mem.totalBytes)} • ${Format.bytes(mem.availableBytes)} available", color = SkColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SkProgressBar((mem.usagePercent / 100.0).toFloat(), Modifier.fillMaxWidth(), color = if (mem.usagePercent > 85) SkColors.Warning else accent)
                    Spacer(Modifier.height(10.dp))
                    InfoRow("Committed virtual", "${Format.bytes(mem.virtualUsedBytes)} / ${Format.bytes(mem.virtualTotalBytes)}")
                    InfoRow("Swap / page file", "${Format.bytes(mem.swapUsedBytes)} used of ${Format.bytes(mem.swapTotalBytes)}")
                    InfoRow("Module count", if (modules.isEmpty()) "Reading SMBIOS…" else "${modules.size} installed module${if (modules.size == 1) "" else "s"}")
                }
            }
            // Chart
            SkCard(Modifier.weight(1f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Memory usage history", color = SkColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("Live sample every 2 seconds", color = SkColors.TextMuted, fontSize = 11.sp)
                        }
                        Text(Format.percent(mem.usagePercent, 1), color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    LineChart(d?.history?.memory ?: emptyList(), Modifier.fillMaxWidth().weight(1f), color = accent, fixedMax = 100f)
                    Spacer(Modifier.height(6.dp))
                    Text("High memory use is not always a problem: Windows caches files in unused RAM. Performance only drops when available memory runs out.", color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                }
            }
            // Modules
            SkCard(Modifier.weight(1.15f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Installed memory modules", "From Win32_PhysicalMemory")
                    Spacer(Modifier.height(8.dp))
                    if (modules.isEmpty()) {
                        Text("No memory module details were reported by SMBIOS on this PC. Some virtual machines and boards omit them.", color = SkColors.TextMuted, fontSize = 11.5.sp, lineHeight = 17.sp)
                    } else {
                        modules.forEach { m ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Storage, null, tint = accent, modifier = Modifier.size(14.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${m.slot} • ${String.format(java.util.Locale.ENGLISH, "%.0f", m.capacityGb)} GB ${m.type} ${m.formFactor}", color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text("${m.speedMhz} MHz • ${m.manufacturer} ${m.partNumber}".trim(), color = SkColors.TextMuted, fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        } else {
        TweakBrowser(
            state = state,
            tweaks = memTweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            topContent = { SectionTitle("Memory-related tweaks", "${memTweaks.size} RAM and memory-tagged tweaks matched") },
            emptyTitle = "No memory tweaks match",
            emptyMessage = "Clear the search or filters to see RAM optimization and memory-related Windows settings. Real memory limits depend on hardware and running apps.",
        )
        }
    }
}
