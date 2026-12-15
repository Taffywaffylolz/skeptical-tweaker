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
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.DriveDetail
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.services.CleanTarget
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkCheckbox
import com.skeptical.ui.components.SkProgressBar
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StorageScreen(state: AppState) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val d = state.dashboard
    val volumes = d?.disks?.takeIf { it.isNotEmpty() } ?: remember { state.container.monitor.storageVolumes() }
    var refreshTick by remember { mutableStateOf(0) }
    val drives by produceState<List<DriveDetail>>(initialValue = emptyList(), refreshTick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.systemInfo.staticInfo(refresh = refreshTick > 0).drives } catch (_: Throwable) { emptyList() }
        }
    }
    var scanTick by remember { mutableStateOf(0) }
    val targets by produceState<List<CleanTarget>?>(initialValue = null, scanTick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.maintenance.scan() } catch (_: Throwable) { emptyList() }
        }
    }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cleaning by remember { mutableStateOf(false) }
    LaunchedEffect(targets, scanTick) {
        targets?.let { list -> selected = list.filter { it.exists && (!it.requiresAdmin || state.isAdmin) }.map { it.id }.toSet() }
    }
    val storageTweaks = state.filteredTweaks(preset = {
        it.category in setOf(TweakCategory.STORAGE, TweakCategory.SSD, TweakCategory.HDD, TweakCategory.MAINTENANCE) || it.source == TweakSource.FSUTIL
    })

    fun cleanSelected() {
        val list = targets?.filter { it.id in selected } ?: return
        if (list.isEmpty() || cleaning) return
        val totalSize = list.sumOf { it.sizeBytes }
        state.askConfirm(
            com.skeptical.ui.ConfirmRequest(
                title = "Clean ${list.size} temporary file location${if (list.size == 1) "" else "s"}?",
                message = "Skeptical will delete files inside the selected locations (about ${Format.bytes(totalSize)}). Files in use or protected are skipped, never forced. System folders require administrator rights.",
                confirmLabel = "Clean ${Format.bytes(totalSize)}",
                danger = true,
                onConfirm = {
                    cleaning = true
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) { state.container.maintenance.clean(list) }
                        cleaning = false
                        state.toast(outcome.message, "Skipped ${outcome.skippedFiles} locked files. Each folder size is re-scanned after cleaning.", if (outcome.skippedFiles > 0) ToastKind.INFO else ToastKind.SUCCESS)
                        scanTick++
                    }
                },
            )
        )
    }

    var tab by remember { mutableStateOf("Overview") }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Storage",
            subtitle = "Volumes, physical drive health, temporary file cleanup and storage-related Windows settings.",
            actions = {
                SkButton("Disk Management", { SystemActionsService.openDiskManagement() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Optimize Drives", { SystemActionsService.openUrl("dfrgui.exe") }, icon = Icons.Rounded.FolderOpen, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton("Overview", tab == "Overview", { tab = "Overview" })
            ChipButton("Tweaks", tab == "Tweaks", { tab = "Tweaks" }, count = storageTweaks.size)
        }
        Spacer(Modifier.height(18.dp))

        if (tab == "Overview") {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Volumes
            SkCard(Modifier.weight(1f).fillMaxSize(), padding = PaddingValues(14.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Volumes", "${volumes.size} local volume${if (volumes.size == 1) "" else "s"}")
                    Spacer(Modifier.height(8.dp))
                    if (volumes.isEmpty()) {
                        Text("No volumes reported yet.", color = SkColors.TextMuted, fontSize = 12.sp)
                    } else {
                        volumes.forEach { v ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(v.mount, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(6.dp))
                                Text("${v.fileSystem} • ${truncateSafe(v.name, 22)}", color = SkColors.TextMuted, fontSize = 10.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(Format.percent(v.usagePercent), color = if (v.usagePercent > 88) SkColors.Warning else SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(4.dp))
                            SkProgressBar((v.usagePercent / 100.0).toFloat(), Modifier.fillMaxWidth(), color = if (v.usagePercent > 88) SkColors.Warning else accent, height = 5.dp)
                            Spacer(Modifier.height(3.dp))
                            Text("${Format.bytes(v.usableBytes)} free of ${Format.bytes(v.totalBytes)}", color = SkColors.TextMuted, fontSize = 10.5.sp)
                            Spacer(Modifier.height(9.dp))
                        }
                    }
                }
            }
            // Physical drives
            SkCard(Modifier.weight(1.05f).fillMaxSize(), padding = PaddingValues(14.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Physical drives & health", trailing = {
                        SkButton("Refresh", { refreshTick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                    })
                    Spacer(Modifier.height(8.dp))
                    if (drives.isEmpty()) {
                        Text("No physical drive details were returned. This can happen on RAID or virtual storage controllers.", color = SkColors.TextMuted, fontSize = 11.5.sp, lineHeight = 17.sp)
                    } else {
                        drives.forEach { dr ->
                            val healthy = dr.healthStatus.equals("Healthy", true)
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Storage, null, tint = accent, modifier = Modifier.size(15.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(dr.model, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Badge(dr.healthStatus, if (healthy) SkColors.Success else if (dr.healthStatus.equals("Unknown", true)) SkColors.TextMuted else SkColors.Warning)
                                    }
                                    Text("${dr.mediaType} • ${dr.interfaceType} • ${Format.bytes(dr.sizeBytes)}", color = SkColors.TextMuted, fontSize = 10.5.sp)
                                    Text("${dr.partitions} • Firmware ${dr.firmware}", color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Health comes from Get-PhysicalDisk. S.M.A.R.T. warnings and temperatures are not always exposed by every controller or USB enclosure.", color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }
            // Cleanup
            SkCard(Modifier.weight(1.5f).fillMaxSize(), padding = PaddingValues(14.dp)) {
                Column(Modifier.fillMaxSize()) {
                    SectionTitle(
                        "Temporary file cleanup",
                        if (targets == null) "Scanning temporary locations…" else "Selected ${Format.bytes(targets?.filter { it.id in selected }?.sumOf { it.sizeBytes } ?: 0)}",
                        trailing = {
                            SkButton("Rescan", { scanTick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                            Spacer(Modifier.width(6.dp))
                            SkButton("Clean selected", { cleanSelected() }, icon = Icons.Rounded.CleaningServices, style = SkButtonStyle.PRIMARY, compact = true, loading = cleaning, enabled = selected.isNotEmpty() && !cleaning)
                        },
                    )
                    Spacer(Modifier.height(7.dp))
                    val list = targets
                    if (list == null) {
                        Text("Calculating folder sizes…", color = SkColors.TextMuted, fontSize = 12.sp)
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            list.forEach { t ->
                                val canUse = t.exists && (!t.requiresAdmin || state.isAdmin)
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 2.5.dp).clip(RoundedCornerShape(9.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.5f)).padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SkCheckbox(t.id in selected, { checked ->
                                        selected = if (checked) selected + t.id else selected - t.id
                                    }, enabled = canUse && !cleaning)
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(t.name, color = if (canUse) SkColors.TextPrimary else SkColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (t.requiresAdmin && !state.isAdmin) {
                                                Spacer(Modifier.width(6.dp))
                                                Badge("Admin", SkColors.Warning)
                                            }
                                        }
                                        Text(
                                            if (!t.exists) "Not present on this PC" else truncateSafe(t.note.ifBlank { t.description }, 70),
                                            color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(Format.bytes(t.sizeBytes), color = SkColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text("${t.fileCount} files", color = SkColors.TextMuted, fontSize = 9.5.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Windows and apps may keep files locked; Skeptical skips them and reports how many were skipped. Delivery Optimization and Windows Update caches are rebuilt by Windows when needed.", color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        } else {
        TweakBrowser(
            state = state,
            tweaks = storageTweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            topContent = { SectionTitle("Storage tweaks", "${storageTweaks.size} storage, SSD, HDD, NTFS and maintenance tweaks matched") },
            emptyTitle = "No storage tweaks match",
            emptyMessage = "Clear the search or filters to see storage, fsutil/TRIM and maintenance tweaks.",
        )
        }
    }
}
