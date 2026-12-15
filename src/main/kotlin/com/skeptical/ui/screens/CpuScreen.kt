package com.skeptical.ui.screens

import com.skeptical.ui.components.ChipButton
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppPage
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
import com.skeptical.winapi.PowerSettingDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun powerValueLabel(def: PowerSettingDef, value: Long): String {
    val option = def.options.firstOrNull { it.index == value }
    if (option != null) return option.name
    return if (def.isNumeric) {
        val unit = if (def.units.isBlank()) "" else " ${def.units}"
        "$value$unit"
    } else value.toString()
}

@Composable
fun CpuScreen(state: AppState) {
    val accent = LocalAccent.current
    val d = state.dashboard
    val cpuInfo = remember { state.container.monitor.cpuDetail() }
    val cpu = d?.cpu ?: cpuInfo
    var refreshSettings by remember { androidx.compose.runtime.mutableStateOf(0) }
    val powerSettings by produceState<List<PowerSettingDef>?>(initialValue = null, d?.powerPlan, refreshSettings) {
        value = withContext(Dispatchers.IO) {
            try { state.container.powerPlans.activeSettings().filter { it.subgroupName.contains("Processor", true) || it.settingName.contains("processor", true) } }
            catch (_: Throwable) { emptyList() }
        }
    }
    val cpuTweaks = state.filteredTweaks(preset = {
        it.category == TweakCategory.CPU || it.category == TweakCategory.INTEL || it.source == TweakSource.POWER_HIDDEN
    })

    var tab by remember { mutableStateOf("Overview") }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "CPU",
            subtitle = "Processor details, live utilization and the processor power settings exposed by this PC.",
            actions = {
                SkButton("Power Plans", { state.navigate(AppPage.POWER_PLANS) }, icon = Icons.Rounded.Bolt, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Task Manager", { SystemActionsService.openTaskManager() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton("Overview", tab == "Overview", { tab = "Overview" })
            ChipButton("Tweaks", tab == "Tweaks", { tab = "Tweaks" }, count = cpuTweaks.size)
        }
        Spacer(Modifier.height(18.dp))

        if (tab == "Overview") {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SkCard(Modifier.weight(1.2f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Memory, null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Processor", color = SkColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                            Text(cpu.name, color = SkColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    InfoRow("Vendor", cpu.vendor.ifBlank { "—" })
                    InfoRow("Cores / threads", "${cpu.physicalCores} physical • ${cpu.logicalCores} logical")
                    InfoRow("Base / max clock", "${Format.mhz(cpu.baseFrequencyMhz)} / ${Format.mhz(cpu.maxFrequencyMhz)}")
                    InfoRow("Cache", "L1 ${cpu.cacheL1Kb} KB • L2 ${cpu.cacheL2Kb} KB • L3 ${cpu.cacheL3Kb} KB")
                    InfoRow("Architecture", "${cpu.architecture.ifBlank { "—" }} • ${d?.osName ?: "Windows"}")
                    InfoRow("Temperature", if (cpu.temperatureC != null) Format.temp(cpu.temperatureC) else "Not exposed by this firmware")
                }
            }
            SkCard(Modifier.weight(1f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Live utilization", color = SkColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("Last 60 samples • ${Format.percent(cpu.utilization, 1)} now", color = SkColors.TextMuted, fontSize = 11.sp)
                        }
                        Badge(Format.temp(cpu.temperatureC), if ((cpu.temperatureC ?: 0.0) > 85) SkColors.Warning else SkColors.TextSecondary)
                    }
                    Spacer(Modifier.height(10.dp))
                    LineChart(d?.history?.cpu ?: emptyList(), Modifier.fillMaxWidth().weight(1f), color = accent, fixedMax = 100f)
                    Spacer(Modifier.height(6.dp))
                    Text("Utilization is measured between OSHI ticks every 2 seconds.", color = SkColors.TextMuted, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(14.dp)) {
            Column(Modifier.fillMaxSize()) {
                SectionTitle(
                    "Processor power settings (active plan: ${d?.powerPlan ?: "—"})",
                    "Read from powercfg on this PC. Apply changes through the processor power tweaks below.",
                    trailing = {
                        SkButton("Refresh", { refreshSettings++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                    },
                )
                Spacer(Modifier.height(7.dp))
                val list = powerSettings
                if (list == null) {
                    Text("Reading active power plan settings…", color = SkColors.TextMuted, fontSize = 12.sp)
                } else if (list.isEmpty()) {
                    Text("No processor power settings are exposed by the active plan. Some OEM plans hide them; the tweaks below still show what is supported.", color = SkColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        list.forEach { def ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(def.settingName, color = SkColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Badge("AC: ${powerValueLabel(def, def.currentAc)}", accent)
                                Spacer(Modifier.width(6.dp))
                                Badge("DC: ${powerValueLabel(def, def.currentDc)}", SkColors.TextSecondary)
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
            tweaks = cpuTweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            topContent = { SectionTitle("Processor tweaks", "${cpuTweaks.size} processor, power and latency settings matched") },
            emptyTitle = "No processor tweaks match",
            emptyMessage = "Clear the search or filters to see CPU, Intel and processor power settings.",
        )
        }
    }
}
