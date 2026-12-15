package com.skeptical.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.TweakCategory
import com.skeptical.services.LiveSample
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.TweakScope
import com.skeptical.ui.components.GradientCard
import com.skeptical.ui.components.HealthRing
import com.skeptical.ui.components.LineChart
import com.skeptical.ui.components.DualLineChart
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkProgressBar
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe
import com.skeptical.winapi.AdminUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun healthFor(d: LiveSample?): Pair<Int, String> {
    if (d == null) return 0 to "Collecting live system data…"
    var score = 100
    val issues = ArrayList<String>()
    val mem = d.memory.usagePercent
    when {
        mem >= 90.0 -> { score -= 18; issues.add("memory is ${Format.percent(mem)} used") }
        mem >= 80.0 -> { score -= 8; issues.add("memory is ${Format.percent(mem)} used") }
    }
    val worstDisk = d.disks.maxByOrNull { it.usagePercent }
    if (worstDisk != null) {
        when {
            worstDisk.usagePercent >= 92.0 -> { score -= 16; issues.add("${worstDisk.mount} is ${Format.percent(worstDisk.usagePercent)} full") }
            worstDisk.usagePercent >= 82.0 -> { score -= 7; issues.add("${worstDisk.mount} is ${Format.percent(worstDisk.usagePercent)} full") }
        }
    }
    val temp = d.cpu.temperatureC
    if (temp != null) {
        when {
            temp >= 92.0 -> { score -= 15; issues.add("CPU temperature is ${Format.temp(temp)}") }
            temp >= 84.0 -> { score -= 7; issues.add("CPU temperature is ${Format.temp(temp)}") }
        }
    }
    if (d.cpu.utilization >= 92.0) { score -= 4; issues.add("CPU is near full load right now") }
    if (d.startupCount > 18) { score -= 5; issues.add("${d.startupCount} startup items are registered") }
    val summary = if (issues.isEmpty()) "Memory, storage and thermal readings look healthy." else "Watch: ${issues.joinToString("; ")}."
    return score.coerceIn(0, 100) to summary
}

private fun healthLabel(score: Int): String = when {
    score >= 85 -> "Excellent"
    score >= 70 -> "Good"
    score >= 50 -> "Fair"
    else -> "Needs attention"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(state: AppState) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val d = state.dashboard
    val (score, summary) = remember(d) { healthFor(d) }
    val cpuHist = d?.history?.cpu ?: emptyList()
    val gpuHist = d?.history?.gpu ?: emptyList()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Dashboard",
            subtitle = "Live data from this PC${d?.let { " • updated ${Format.time(state.dashboardUpdatedAt)}" } ?: ""}",
            actions = {
                SkButton("Refresh", {
                    scope.launch {
                        val s = withContext(Dispatchers.IO) { state.container.monitor.sample() }
                        state.toast("System sample refreshed", "CPU ${Format.percent(s.cpu.utilization)}, RAM ${Format.percent(s.memory.usagePercent)}", ToastKind.INFO)
                    }
                }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        if (state.catalogLoading) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.08f)).border(1.dp, accent.copy(alpha = 0.2f), RoundedCornerShape(12.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), color = accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Discovering this PC and building the tweak library… The dashboard stays usable while the catalog loads.", color = SkColors.TextSecondary, fontSize = 12.5.sp)
            }
            Spacer(Modifier.height(18.dp))
        }
        state.catalogError?.let { err ->
            SkCard(Modifier.fillMaxWidth(), background = SkColors.Danger.copy(alpha = 0.08f), borderColor = SkColors.Danger.copy(alpha = 0.3f), padding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = SkColors.Danger, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Catalog error: $err", color = SkColors.Danger, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    SkButton("Retry", { state.reloadCatalog() }, style = SkButtonStyle.SECONDARY, compact = true)
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // ---------------------------------------------------------------- health + quick actions
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            GradientCard(Modifier.weight(1.25f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HealthRing(score = score, color = accent, size = 128.dp)
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("System health", color = SkColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(9.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
                                Text(healthLabel(score), color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(summary, color = SkColors.TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(14.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniInfo("OS", d?.let { "${it.osName} ${it.osVersion}".trim() } ?: "—")
                            MiniInfo("Uptime", d?.let { Format.uptime(it.uptimeSeconds) } ?: "—")
                            MiniInfo("Power plan", d?.powerPlan?.ifBlank { "—" } ?: "—")
                            MiniInfo("Applied", "${state.appliedRecords.size} tweaks")
                        }
                    }
                }
            }
            SkCard(Modifier.weight(0.85f)) {
                Column {
                    SectionTitle("Quick optimization", "Real actions, no fake one-click magic")
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickAction("Recommended tweaks", Icons.Rounded.Recommend, Modifier.weight(1f)) {
                            state.navigate(AppPage.TWEAKS)
                            state.scopeFilter = TweakScope.RECOMMENDED
                        }
                        QuickAction("Clean temporary files", Icons.Rounded.CleaningServices, Modifier.weight(1f)) { state.navigate(AppPage.STORAGE) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickAction("Flush DNS cache", Icons.Rounded.Dns, Modifier.weight(1f)) {
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { state.container.networkDiagnostics.flushDns() }
                                state.toast(r.message, r.detail, if (r.ok) ToastKind.SUCCESS else ToastKind.ERROR)
                            }
                        }
                        QuickAction("Create restore point", Icons.Rounded.Backup, Modifier.weight(1f)) {
                            state.askConfirm(
                                com.skeptical.ui.ConfirmRequest(
                                    title = "Create a Windows restore point?",
                                    message = "Skeptical will call Windows System Protection (Checkpoint-Computer) with the description 'Skeptical manual restore point'. This needs administrator rights and System Protection enabled.",
                                    confirmLabel = "Create restore point",
                                    onConfirm = { state.createRestorePointNow("Skeptical manual restore point") },
                                )
                            )
                        }
                    }
                    if (!state.isAdmin) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(SkColors.Warning.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = SkColors.Warning, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Running without administrator rights: tweaks that need elevation are marked and stay disabled.", color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            SkButton("Elevate", {
                                if (AdminUtils.relaunchAsAdmin()) state.toast("Elevation requested", "Approve the Windows prompt to open an elevated window.", ToastKind.INFO)
                                else state.toast("Could not request elevation", "Start Skeptical as administrator manually.", ToastKind.ERROR)
                            }, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------------------------------------------------------- stat tiles
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile(
                "CPU UTILIZATION",
                if (d != null) Format.percent(d.cpu.utilization) else "—",
                Modifier.weight(1f),
                sub = d?.let { "${truncateSafe(it.cpu.name, 30)} • ${Format.temp(it.cpu.temperatureC)}" } ?: "Collecting…",
                icon = Icons.Rounded.Memory, iconColor = accent,
                onClick = { state.navigate(AppPage.CPU) },
            )
            StatTile(
                "GPU UTILIZATION",
                d?.gpu?.utilization?.let { Format.percent(it) } ?: "N/A",
                Modifier.weight(1f),
                sub = d?.let { g ->
                    "${truncateSafe(g.gpu.name, 26)} • ${Format.temp(g.gpu.temperatureC)}" + if (g.gpu.utilization == null) " • usage not exposed" else ""
                } ?: "Collecting…",
                icon = Icons.Rounded.DeveloperBoard, iconColor = SkColors.Success,
                onClick = { state.navigate(AppPage.GPU) },
            )
            StatTile(
                "MEMORY USAGE",
                d?.let { "${Format.bytes(it.memory.usedBytes)} / ${Format.bytes(it.memory.totalBytes)}" } ?: "—",
                Modifier.weight(1f),
                sub = d?.let { "${Format.percent(it.memory.usagePercent)} used • ${Format.bytes(it.memory.availableBytes)} available" } ?: "Collecting…",
                icon = Icons.Rounded.Storage, iconColor = SkColors.Info,
                onClick = { state.navigate(AppPage.MEMORY) },
            )
            StatTile(
                "APPLIED TWEAKS",
                state.appliedRecords.size.toString(),
                Modifier.weight(1f),
                sub = state.catalogSnapshot?.let { "${it.total} in library • ${it.duplicatesRemoved} duplicates removed" } ?: "Library loading…",
                icon = Icons.Rounded.Tune, iconColor = SkColors.Warning,
                onClick = { state.navigate(AppPage.TWEAKS); state.scopeFilter = TweakScope.APPLIED },
            )
        }
        Spacer(Modifier.height(20.dp))

        // ---------------------------------------------------------------- performance + storage
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SkCard(Modifier.weight(1.65f)) {
                Column {
                    SectionTitle("Performance history", "Live samples, one every 2 seconds")
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
                                Spacer(Modifier.width(6.dp))
                                Text("CPU", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(d?.let { Format.percent(it.cpu.utilization) } ?: "—", color = SkColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(8.dp))
                            LineChart(cpuHist, Modifier.fillMaxWidth().height(112.dp), color = accent, fixedMax = 100f)
                            Spacer(Modifier.height(6.dp))
                            Text(d?.cpu?.name ?: "Detecting CPU…", color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(SkColors.Success))
                                Spacer(Modifier.width(6.dp))
                                Text("GPU", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(d?.gpu?.utilization?.let { Format.percent(it) } ?: "N/A", color = SkColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(8.dp))
                            if (d?.gpu?.utilization != null) {
                                LineChart(gpuHist, Modifier.fillMaxWidth().height(112.dp), color = SkColors.Success, fixedMax = 100f)
                            } else {
                                Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(8.dp)).background(SkColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                                    Text("GPU utilization is not exposed by this driver", color = SkColors.TextMuted, fontSize = 11.sp)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(d?.gpu?.name ?: "Detecting GPU…", color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            SkCard(Modifier.weight(1f)) {
                Column {
                    SectionTitle("Storage volumes", "Live free space", trailing = {
                        SkButton("Details", { state.navigate(AppPage.STORAGE) }, style = SkButtonStyle.GHOST, compact = true)
                    })
                    Spacer(Modifier.height(14.dp))
                    val volumes = d?.disks ?: emptyList()
                    if (volumes.isEmpty()) {
                        Text("No fixed volumes were reported yet.", color = SkColors.TextMuted, fontSize = 12.sp)
                    } else {
                        volumes.take(4).forEach { disk ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(disk.mount, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(6.dp))
                                Text(truncateSafe(disk.name, 26), color = SkColors.TextMuted, fontSize = 10.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(Format.percent(disk.usagePercent), color = if (disk.usagePercent > 88) SkColors.Warning else SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(5.dp))
                            SkProgressBar((disk.usagePercent / 100.0).toFloat(), Modifier.fillMaxWidth(), color = if (disk.usagePercent > 88) SkColors.Warning else accent, height = 5.dp)
                            Spacer(Modifier.height(4.dp))
                            Text("${Format.bytes(disk.usedBytes)} used • ${Format.bytes(disk.usableBytes)} free of ${Format.bytes(disk.totalBytes)}", color = SkColors.TextMuted, fontSize = 10.5.sp)
                            Spacer(Modifier.height(11.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // ---------------------------------------------------------------- network + system
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SkCard(Modifier.weight(1.2f)) {
                Column {
                    SectionTitle("Network", "Active adapter and throughput", trailing = {
                        SkButton("Open Network", { state.navigate(AppPage.NETWORK) }, style = SkButtonStyle.GHOST, compact = true)
                    })
                    Spacer(Modifier.height(10.dp))
                    val net = d?.network
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Wifi, null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(net?.adapterName ?: "Detecting…", color = SkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(net?.ipv4?.takeIf { it.isNotBlank() }, net?.linkSpeed?.takeIf { it.isNotBlank() }, net?.status?.takeIf { it.isNotBlank() }).joinToString(" • ").ifBlank { "No active IPv4 address" },
                                color = SkColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("↓ ${Format.bytesPerSec(net?.receivedBytesPerSec ?: 0.0)}", color = SkColors.Success, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("↑ ${Format.bytesPerSec(net?.sentBytesPerSec ?: 0.0)}", color = SkColors.Info, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    DualLineChart(
                        d?.history?.netDown ?: emptyList(),
                        d?.history?.netUp ?: emptyList(),
                        firstColor = SkColors.Success,
                        secondColor = SkColors.Info,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text("Download", color = SkColors.Success, fontSize = 10.sp)
                        Spacer(Modifier.width(12.dp))
                        Text("Upload", color = SkColors.Info, fontSize = 10.sp)
                        Spacer(Modifier.weight(1f))
                        Text(net?.gateway?.takeIf { it.isNotBlank() }?.let { "Gateway $it" } ?: "", color = SkColors.TextMuted, fontSize = 10.sp)
                    }
                }
            }
            SkCard(Modifier.weight(1f)) {
                Column {
                    SectionTitle("System", "Windows and service overview")
                    Spacer(Modifier.height(8.dp))
                    DashInfoRow("Windows", d?.let { "${it.osName} ${it.osVersion}".trim() } ?: "—")
                    DashInfoRow("Build", d?.osBuild?.ifBlank { "—" } ?: "—")
                    DashInfoRow("Uptime", d?.let { Format.uptime(it.uptimeSeconds) } ?: "—")
                    DashInfoRow("Power plan", d?.powerPlan?.ifBlank { "—" } ?: "—")
                    DashInfoRow("Startup items", d?.startupCount?.toString() ?: "—")
                    DashInfoRow("Services running", d?.let { "${it.activeServiceCount} of ${it.totalServiceCount}" } ?: "—")
                    DashInfoRow("Administrator", if (state.isAdmin) "Yes" else "No")
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // ---------------------------------------------------------------- activity + recently applied + categories
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SkCard(Modifier.weight(1.15f)) {
                Column {
                    SectionTitle("Recent activity", "Your latest actions and account events", trailing = {
                        SkButton("All backups", { state.navigate(AppPage.RESTORE) }, style = SkButtonStyle.GHOST, compact = true)
                    })
                    Spacer(Modifier.height(10.dp))
                    val acts = state.activity.take(6)
                    if (acts.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.History, null, tint = SkColors.TextMuted, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("No activity yet. Apply a tweak and its result will be recorded here.", color = SkColors.TextMuted, fontSize = 12.sp)
                        }
                    } else {
                        acts.forEach { a ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                                val color = when (a.kind) {
                                    "apply" -> accent
                                    "revert" -> SkColors.Success
                                    else -> SkColors.Info
                                }
                                Box(Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(if (a.success) color else SkColors.Danger))
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(a.title, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(a.detail, color = SkColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(timeAgo(a.createdAt), color = SkColors.TextMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            SkCard(Modifier.weight(1f)) {
                Column {
                    SectionTitle("Recently applied by you", "Current backed-up tweaks", trailing = {
                        SkButton("All", { state.navigate(AppPage.TWEAKS); state.scopeFilter = TweakScope.APPLIED }, style = SkButtonStyle.GHOST, compact = true)
                    })
                    Spacer(Modifier.height(10.dp))
                    val applied = state.appliedRecords.values.sortedByDescending { it.appliedAt }.take(5)
                    if (applied.isEmpty()) {
                        Text("Nothing applied yet. Open the Tweaks library or Recommended to start with safe, reversible settings.", color = SkColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    } else {
                        applied.forEach { rec ->
                            val t = state.tweakById(rec.tweakId)
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(9.dp)).background(SkColors.SurfaceHigh).clickable { state.openDetailById(rec.tweakId) }.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = SkColors.Success, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t?.name ?: rec.tweakId, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t?.category?.title ?: "Tweak", color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1)
                                }
                                if (t != null) {
                                    Text("Revert", color = SkColors.Danger, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { state.requestRevert(t) }.padding(horizontal = 6.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }
            SkCard(Modifier.weight(0.95f)) {
                Column {
                    SectionTitle("Recommended categories", "Curated starting points")
                    Spacer(Modifier.height(10.dp))
                    val cats = listOf(
                        Triple(TweakCategory.PRIVACY, "Privacy & telemetry", Icons.Rounded.Shield),
                        Triple(TweakCategory.TELEMETRY, "Telemetry tasks", Icons.Rounded.Recommend),
                        Triple(TweakCategory.STARTUP, "Startup & background", Icons.Rounded.RocketLaunch),
                        Triple(TweakCategory.NETWORK, "Network & DNS", Icons.Rounded.Wifi),
                        Triple(TweakCategory.SSD, "Storage & SSD", Icons.Rounded.Storage),
                        Triple(TweakCategory.POWER, "Power & input latency", Icons.Rounded.Bolt),
                    )
                    val counts = state.catalogSnapshot?.countByCategory() ?: emptyMap()
                    cats.forEach { (cat, label, icon) ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.5.dp).clip(RoundedCornerShape(9.dp)).clickable {
                                state.navigate(AppPage.TWEAKS)
                                state.applyPreset(cat)
                            }.padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, null, tint = accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = SkColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text((counts[cat] ?: 0).toString(), color = SkColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun MiniInfo(label: String, value: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF16111F).copy(alpha = 0.8f))
            .border(1.dp, SkColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = SkColors.TextMuted, fontSize = 10.sp)
        Spacer(Modifier.width(5.dp))
        Text(value, color = SkColors.TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun QuickAction(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SkColors.SurfaceHigh)
            .border(1.dp, SkColors.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(text, color = SkColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, lineHeight = 15.sp, maxLines = 2)
    }
}

@Composable
private fun DashInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = SkColors.TextMuted, fontSize = 11.5.sp, modifier = Modifier.width(120.dp))
        Text(value, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

fun timeAgo(iso: String): String {
    val millis = try {
        java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    } catch (_: Throwable) {
        try { java.time.Instant.parse(iso).toEpochMilli() } catch (_: Throwable) { 0L }
    }
    return if (millis <= 0) "" else Format.relative(millis)
}
