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
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.GpuInfo
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.InfoRow
import com.skeptical.ui.components.LineChart
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.winapi.RegRead
import com.skeptical.winapi.WinRegistry

private data class GpuPref(val exePath: String, val preference: String)

private fun readGpuPreferences(): List<GpuPref> {
    val key = "Software\\Microsoft\\DirectX\\UserGpuPreferences"
    return try {
        WinRegistry.enumValueNames("HKCU", key).mapNotNull { name ->
            val raw = WinRegistry.readString("HKCU", key, name) ?: return@mapNotNull null
            val value = raw.split(';').map { it.trim() }.firstOrNull { it.startsWith("GpuPreference=", true) }?.substringAfter('=')?.trim()
            GpuPref(name, value ?: "not set")
        }.sortedBy { it.exePath.lowercase() }
    } catch (_: Throwable) { emptyList() }
}

@Composable
fun GpuScreen(state: AppState) {
    val accent = LocalAccent.current
    val d = state.dashboard
    val gpus = remember { state.container.monitor.allGpus() }
    val live = d?.gpu ?: GpuInfo(name = "Detecting GPU…")
    var prefTick by remember { mutableStateOf(0) }
    val prefs = remember(prefTick, state.appliedRecords.size) { readGpuPreferences() }
    val gpuTweaks = state.filteredTweaks(preset = {
        it.category in setOf(TweakCategory.GPU, TweakCategory.NVIDIA, TweakCategory.AMD, TweakCategory.DISPLAY) ||
            ((it.source == TweakSource.POWER || it.source == TweakSource.POWER_HIDDEN) && it.category == TweakCategory.GPU)
    })
    val hasLiveUtil = live.utilization != null

    var tab by remember { mutableStateOf("Overview") }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "GPU",
            subtitle = "Graphics adapters detected on this PC, live load where the driver exposes it, and per-app Windows graphics preferences.",
            actions = {
                SkButton("Graphics settings", { SystemActionsService.openGraphicsSettings() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Display settings", { SystemActionsService.openDisplaySettings() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton("Overview", tab == "Overview", { tab = "Overview" })
            ChipButton("Tweaks", tab == "Tweaks", { tab = "Tweaks" }, count = gpuTweaks.size)
        }
        Spacer(Modifier.height(18.dp))

        if (tab == "Overview") {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SkCard(Modifier.weight(1.1f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Detected graphics adapters", "${gpus.size} adapter${if (gpus.size == 1) "" else "s"} from WMI / OSHI")
                    Spacer(Modifier.height(8.dp))
                    gpus.forEachIndexed { index, g ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.DeveloperBoard, null, tint = accent, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(g.name, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(g.vendor.takeIf { it.isNotBlank() }, if (g.vramMb > 0) "${g.vramMb} MB VRAM" else null, g.driverVersion.takeIf { it.isNotBlank() }?.let { "Driver $it" }).joinToString(" • ").ifBlank { "Driver details not reported" },
                                    color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp,
                                )
                            }
                        }
                        if (index < gpus.lastIndex) Spacer(Modifier.height(4.dp))
                    }
                }
            }
            SkCard(Modifier.weight(1.2f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Live GPU load", color = SkColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(live.name, color = SkColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (hasLiveUtil) {
                            Badge("${Format.percent(live.utilization ?: 0.0, 1)} • ${Format.temp(live.temperatureC)}", SkColors.Success)
                        } else {
                            Badge("Utilization not exposed", SkColors.TextMuted)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (hasLiveUtil) {
                        LineChart(d?.history?.gpu ?: emptyList(), Modifier.fillMaxWidth().weight(1f), color = SkColors.Success, fixedMax = 100f)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (live.memoryUsedMb != null && live.memoryTotalMb != null) Badge("VRAM ${live.memoryUsedMb} / ${live.memoryTotalMb} MB", accent)
                            if (live.driverVersion.isNotBlank()) Badge("Driver ${live.driverVersion}", SkColors.TextSecondary)
                            Badge("Source: nvidia-smi", SkColors.TextMuted)
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.6f)).padding(16.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.DeveloperBoard, null, tint = SkColors.TextMuted, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.height(7.dp))
                                Text("Windows does not expose GPU utilization for this adapter to desktop apps.", color = SkColors.TextSecondary, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                Spacer(Modifier.height(4.dp))
                                Text("Skeptical shows live NVIDIA counters when nvidia-smi is installed and does not invent numbers for other drivers.", color = SkColors.TextMuted, fontSize = 10.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(14.dp)) {
            Column(Modifier.fillMaxSize()) {
                SectionTitle(
                    "Per-app graphics preferences (HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences)",
                    "Preferences currently stored by Windows for this user. Game profiles are applied from the Gaming page or the Gaming Performance tweaks.",
                    trailing = {
                        SkButton("Refresh", { prefTick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                        Spacer(Modifier.width(6.dp))
                        SkButton("Open settings", { SystemActionsService.openGraphicsSettings() }, style = SkButtonStyle.SECONDARY, compact = true)
                    },
                )
                Spacer(Modifier.height(6.dp))
                if (prefs.isEmpty()) {
                    Text("No per-app GPU preferences exist yet for this user. Applying a game's GPU preference tweak writes GpuPreference=2 here.", color = SkColors.TextMuted, fontSize = 11.5.sp, lineHeight = 17.sp)
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        prefs.forEach { p ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(p.exePath, color = SkColors.TextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Badge(
                                    when (p.preference) {
                                        "2" -> "High performance"
                                        "1" -> "Power saving"
                                        "0" -> "Let Windows decide"
                                        else -> "GpuPreference=${p.preference}"
                                    },
                                    if (p.preference == "2") SkColors.Success else SkColors.TextSecondary,
                                )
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
            tweaks = gpuTweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            topContent = { SectionTitle("Graphics tweaks", "${gpuTweaks.size} GPU, NVIDIA, AMD, display and PCIe power tweaks matched") },
            emptyTitle = "No GPU tweaks match",
            emptyMessage = "Clear the search or filters to see GPU, display and NVIDIA/AMD related tweaks supported by this PC.",
        )
        }
    }
}

