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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.skeptical.models.AppxSpec
import com.skeptical.models.FeatureSpec
import com.skeptical.models.ScheduledTaskSpec
import com.skeptical.models.ServiceSpec
import com.skeptical.models.ServiceStartMode
import com.skeptical.models.TaskAction
import com.skeptical.models.Tweak
import com.skeptical.models.TweakSource
import com.skeptical.models.TweakStatus
import com.skeptical.services.BloatDef
import com.skeptical.services.BloatKind
import com.skeptical.services.DebloatCatalog
import com.skeptical.services.RemovalTarget
import com.skeptical.services.SafetyAssessment
import com.skeptical.services.SafetyRating
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.ChipButton
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SafetyBadge
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkDropdown
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.safetyColor
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe

private const val D_TAB_ALL = "All"
private const val D_TAB_APPS = "Apps"
private const val D_TAB_PROGRAMS = "Programs"
private const val D_TAB_SERVICES = "Services"
private const val D_TAB_TASKS = "Tasks"
private const val D_TAB_FEATURES = "Features"

private data class DebloatItem(
    val kind: BloatKind,
    val key: String,
    val def: BloatDef,
    val title: String,
    val subtitle: String,
    val extra: String = "",
    val tweak: Tweak? = null,
    val target: RemovalTarget? = null,
) {
    val safety: SafetyAssessment get() = SafetyAssessment(def.safety, def.note.ifBlank { def.description })
}

@Composable
fun DebloatScreen(state: AppState) {
    val accent = LocalAccent.current
    val snap = state.catalogSnapshot
    val removed = state.forceDeletedIds
    val programs = state.installedPrograms
    var tab by remember { mutableStateOf(D_TAB_ALL) }
    var query by remember { mutableStateOf("") }
    var safetyFilter by remember { mutableStateOf<SafetyRating?>(null) }
    LaunchedEffect(Unit) { state.refreshPrograms() }
    LaunchedEffect(tab) { query = "" }

    val appxRows = remember(snap, removed) {
        if (snap == null) emptyList() else {
            snap.discovery.appx
                .filter { !it.isFramework }
                .distinctBy { it.name.lowercase() }
                .mapNotNull { a ->
                    val def = DebloatCatalog.appPackageDef(a.name) ?: return@mapNotNull null
                    val target = RemovalTarget.AppPackage(a.name, a.packageFullName)
                    if (target.id in removed) return@mapNotNull null
                    val tweak = snap.tweaks.firstOrNull {
                        it.source == TweakSource.APPX && (it.spec as? AppxSpec)?.packageName?.equals(a.name, true) == true
                    }
                    DebloatItem(
                        kind = BloatKind.APP_PACKAGE,
                        key = "appx:${a.name.lowercase()}",
                        def = def,
                        title = def.name,
                        subtitle = "Package: ${a.name}" + (if (a.packageFullName.isNotBlank()) " • ${truncateSafe(a.packageFullName, 90)}" else ""),
                        extra = if (a.installLocation.isNotBlank() && tweak == null) "Location: ${truncateSafe(a.installLocation, 120)}" else "",
                        tweak = tweak,
                        target = if (tweak == null) target else null,
                    )
                }
                .sortedBy { it.def.name.lowercase() }
        }
    }

    val programRows = remember(programs, removed) {
        (programs ?: emptyList()).mapNotNull { p ->
            val def = DebloatCatalog.programDef(p.displayName) ?: return@mapNotNull null
            val target = RemovalTarget.Program(p)
            if (target.id in removed) return@mapNotNull null
            val info = listOf(
                p.publisher.takeIf { it.isNotBlank() },
                p.version.takeIf { it.isNotBlank() }?.let { "v$it" },
                p.sizeBytes.takeIf { it > 0L }?.let { Format.bytes(it, 0) },
            ).filterNotNull().joinToString(" • ").ifBlank { "No publisher or version information" }
            DebloatItem(
                kind = BloatKind.PROGRAM,
                key = target.id,
                def = def,
                title = p.displayName,
                subtitle = info,
                extra = if (p.installLocation.isNotBlank()) "Location: ${truncateSafe(p.installLocation, 120)}" else "Uninstall entry: ${truncateSafe(p.registryKey, 110)}",
                target = target,
            )
        }.sortedBy { it.def.name.lowercase() }
    }

    val serviceRows = remember(snap) {
        if (snap == null) emptyList() else {
            val disableByService = snap.tweaks
                .filter { it.source == TweakSource.SERVICE }
                .mapNotNull { t ->
                    val s = t.spec as? ServiceSpec ?: return@mapNotNull null
                    if (s.targetMode == ServiceStartMode.DISABLED) s.serviceName.lowercase() to t else null
                }
                .toMap()
            snap.discovery.services.mapNotNull { svc ->
                val def = DebloatCatalog.serviceDef(svc.name) ?: return@mapNotNull null
                val tweak = disableByService[svc.name.lowercase()] ?: return@mapNotNull null
                DebloatItem(
                    kind = BloatKind.SERVICE,
                    key = "service:${svc.name.lowercase()}",
                    def = def,
                    title = def.name,
                    subtitle = "Service: ${svc.name} • Start: ${svc.startMode.ifBlank { "Unknown" }} • State: ${svc.state.ifBlank { "Unknown" }}",
                    extra = "Set to Disabled with the Windows service control manager. Revert restores the earlier startup type; the service is never deleted.",
                    tweak = tweak,
                )
            }.sortedBy { it.def.name.lowercase() }
        }
    }

    val taskRows = remember(snap) {
        if (snap == null) emptyList() else {
            val disableByTask = snap.tweaks
                .filter { it.source == TweakSource.SCHEDULED_TASK }
                .mapNotNull { t ->
                    val s = t.spec as? ScheduledTaskSpec ?: return@mapNotNull null
                    if (s.action == TaskAction.DISABLE) (s.taskPath + s.taskName).lowercase() to t else null
                }
                .toMap()
            snap.discovery.tasks.mapNotNull { task ->
                val path = task.taskPath.ifBlank { "\\" }.let { if (it.endsWith("\\")) it else "$it\\" }
                val def = DebloatCatalog.taskDef(path, task.taskName) ?: return@mapNotNull null
                val tweak = disableByTask[(path + task.taskName).lowercase()] ?: return@mapNotNull null
                DebloatItem(
                    kind = BloatKind.TASK,
                    key = "task:${(path + task.taskName).lowercase()}",
                    def = def,
                    title = def.name,
                    subtitle = "Task: ${truncateSafe(path + task.taskName, 110)}",
                    extra = "Sets the scheduled task to Disabled. Revert enables it again; the task is not deleted.",
                    tweak = tweak,
                )
            }.sortedBy { it.def.name.lowercase() }
        }
    }

    val featureRows = remember(snap) {
        if (snap == null) emptyList() else {
            val disableByFeature = snap.tweaks
                .filter { it.source == TweakSource.FEATURE }
                .mapNotNull { t ->
                    val s = t.spec as? FeatureSpec ?: return@mapNotNull null
                    if (!s.targetEnabled) s.featureName.lowercase() to t else null
                }
                .toMap()
            snap.discovery.features
                .filter { it.installState == 1 }
                .distinctBy { it.name.lowercase() }
                .mapNotNull { f ->
                    val def = DebloatCatalog.featureDef(f.name) ?: return@mapNotNull null
                    val tweak = disableByFeature[f.name.lowercase()] ?: return@mapNotNull null
                    DebloatItem(
                        kind = BloatKind.FEATURE,
                        key = "feature:${f.name.lowercase()}",
                        def = def,
                        title = def.name,
                        subtitle = "Windows optional feature: ${f.name}",
                        extra = "Disabled and removed with DISM. Revert enables the feature again; a restart may be needed.",
                        tweak = tweak,
                    )
                }
                .sortedBy { it.def.name.lowercase() }
        }
    }

    val allRows = remember(appxRows, programRows, serviceRows, taskRows, featureRows) {
        appxRows + programRows + serviceRows + taskRows + featureRows
    }
    val q = query.trim().lowercase()
    fun matches(item: DebloatItem): Boolean {
        if (safetyFilter != null && item.def.safety != safetyFilter) return false
        if (q.isEmpty()) return true
        return item.def.name.lowercase().contains(q) || item.def.description.lowercase().contains(q) ||
            item.def.note.lowercase().contains(q) || item.title.lowercase().contains(q) ||
            item.subtitle.lowercase().contains(q) || item.extra.lowercase().contains(q) || item.def.key.contains(q)
    }

    val safeCount = allRows.count { it.def.safety == SafetyRating.SAFE || it.def.safety == SafetyRating.USUALLY_SAFE }
    val cautionCount = allRows.count { it.def.safety == SafetyRating.CAUTION }
    val reversibleCount = allRows.count { it.tweak != null }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Debloat",
            subtitle = "Remove preinstalled apps, packages, programs, services, tasks and features that most debloat guides remove. Every row shows if it is safe to remove.",
            actions = {
                SkButton("DEBLOAT EVERYTHING", { state.openDebloatEverything() }, icon = Icons.Rounded.DeleteSweep, style = SkButtonStyle.PRIMARY, compact = true, enabled = snap != null && !state.batchRunning)
                SkButton("Applications", { state.navigate(AppPage.APPLICATIONS) }, icon = Icons.Rounded.Apps, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Reload", {
                    state.reloadCatalog()
                    state.refreshPrograms(force = true)
                }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogLoading || state.programsLoading)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("BLOAT FOUND", allRows.size.toString(), Modifier.weight(1f), sub = "Matches the curated bloat list on this PC", icon = Icons.Rounded.DeleteSweep, iconColor = accent)
            StatTile("SAFE OR USUALLY SAFE", safeCount.toString(), Modifier.weight(1f), sub = "Windows does not need these", icon = Icons.Rounded.DeleteSweep, iconColor = SkColors.Success)
            StatTile("USE CAUTION", cautionCount.toString(), Modifier.weight(1f), sub = "Read the note before you remove it", icon = Icons.Rounded.DeleteSweep, iconColor = SkColors.Warning)
            StatTile("REVERSIBLE", reversibleCount.toString(), Modifier.weight(1f), sub = "Removed by the backup engine; Revert restores it", icon = Icons.Rounded.DeleteSweep, iconColor = SkColors.Info)
        }
        Spacer(Modifier.height(14.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton(D_TAB_ALL, tab == D_TAB_ALL, { tab = D_TAB_ALL }, count = allRows.size)
            ChipButton(D_TAB_APPS, tab == D_TAB_APPS, { tab = D_TAB_APPS }, count = appxRows.size)
            ChipButton(D_TAB_PROGRAMS, tab == D_TAB_PROGRAMS, { tab = D_TAB_PROGRAMS }, count = programRows.size)
            ChipButton(D_TAB_SERVICES, tab == D_TAB_SERVICES, { tab = D_TAB_SERVICES }, count = serviceRows.size)
            ChipButton(D_TAB_TASKS, tab == D_TAB_TASKS, { tab = D_TAB_TASKS }, count = taskRows.size)
            ChipButton(D_TAB_FEATURES, tab == D_TAB_FEATURES, { tab = D_TAB_FEATURES }, count = featureRows.size)
        }
        Spacer(Modifier.height(14.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(18.dp)) {
            Column(Modifier.fillMaxSize()) {
                val searchHint = when (tab) {
                    D_TAB_APPS -> "Search app package bloat…"
                    D_TAB_PROGRAMS -> "Search program bloat…"
                    D_TAB_SERVICES -> "Search service bloat…"
                    D_TAB_TASKS -> "Search scheduled task bloat…"
                    D_TAB_FEATURES -> "Search Windows feature bloat…"
                    else -> "Search bloat by name, package, service, task or note…"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SkTextField(query, { query = it }, Modifier.weight(1f), placeholder = searchHint, leadingIcon = Icons.Rounded.Search)
                    SkDropdown<SafetyRating?>(
                        label = "Safety",
                        selectedText = safetyFilter?.label ?: "Any safety",
                        options = listOf<Pair<SafetyRating?, String>>(null to "Any safety") + SafetyRating.entries.map { it as SafetyRating? to it.label },
                        onSelect = { safetyFilter = it },
                    )
                    Badge("${allRows.count(::matches)} shown", accent)
                }
                Spacer(Modifier.height(10.dp))

                if (snap == null) {
                    DebloatLoadingRow("Reading Windows apps, services, tasks and features on this PC…")
                } else if (tab == D_TAB_ALL) {
                    val groups = listOf(
                        "App packages" to appxRows.filter(::matches),
                        "Programs" to programRows.filter(::matches),
                        "Services" to serviceRows.filter(::matches),
                        "Scheduled tasks" to taskRows.filter(::matches),
                        "Windows features" to featureRows.filter(::matches),
                    ).filter { it.second.isNotEmpty() }
                    if (groups.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                            EmptyState(
                                icon = Icons.Rounded.DeleteSweep,
                                title = if (allRows.isEmpty()) "No bloat items were found on this PC" else "No bloat items match this search",
                                message = if (allRows.isEmpty()) "Nothing from the curated bloat list is installed here. Press Reload to scan this PC again." else "Clear the search text or set Safety back to Any safety.",
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 10.dp)) {
                            groups.forEach { (label, rows) ->
                                item(key = "header-$label") { DebloatGroupHeader(label, rows.size) }
                                items(rows, key = { it.key }) { item -> DebloatRowCard(state, item) }
                            }
                        }
                    }
                } else {
                    val rows = when (tab) {
                        D_TAB_APPS -> appxRows
                        D_TAB_PROGRAMS -> programRows
                        D_TAB_SERVICES -> serviceRows
                        D_TAB_TASKS -> taskRows
                        else -> featureRows
                    }
                    val visible = rows.filter(::matches)
                    when {
                        tab == D_TAB_PROGRAMS && programs == null -> DebloatLoadingRow("Reading installed programs from the Windows uninstall registry…")
                        visible.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                            EmptyState(
                                icon = Icons.Rounded.DeleteSweep,
                                title = if (rows.isEmpty()) "Nothing from the bloat list was found here" else "No items match this search",
                                message = if (rows.isEmpty()) "This PC has no matching items from the curated bloat list in this category." else "Clear the search text or set Safety back to Any safety.",
                            )
                        }
                        else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 10.dp)) {
                            items(visible, key = { it.key }) { item -> DebloatRowCard(state, item) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "App packages, services, scheduled tasks and features are changed through the Skeptical backup engine and can be reverted. Programs and app packages without a reversible tweak use Force delete, which cannot be undone. Windows protects core components, so a protected item shows an error instead of being removed.",
            color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
        )
    }
}

@Composable
private fun DebloatGroupHeader(label: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label.uppercase(), color = SkColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
        Spacer(Modifier.width(6.dp))
        Text(count.toString(), color = SkColors.TextMuted.copy(alpha = 0.8f), fontSize = 10.sp)
    }
}

@Composable
private fun DebloatLoadingRow(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(17.dp), color = LocalAccent.current, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, color = SkColors.TextSecondary, fontSize = 12.5.sp)
    }
}

@Composable
private fun DebloatRowCard(state: AppState, item: DebloatItem) {
    val tweak = item.tweak
    if (tweak != null) DebloatTweakRow(state, item, tweak) else DebloatForceRow(state, item)
}

@Composable
private fun DebloatRowShell(
    item: DebloatItem,
    statusText: String?,
    statusColor: androidx.compose.ui.graphics.Color,
    action: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(SkColors.SurfaceHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    Badge(item.kind.label, SkColors.TextMuted.copy(alpha = 0.9f))
                }
                Spacer(Modifier.height(2.dp))
                Text(item.subtitle, color = SkColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(item.def.description, color = SkColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.def.note.isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text("Note: ${item.def.note}", color = SkColors.Warning.copy(alpha = 0.88f), fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (!item.extra.isNullOrBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(item.extra, color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!statusText.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(statusText, color = statusColor, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            SafetyBadge(item.safety)
            Spacer(Modifier.width(8.dp))
            action()
        }
    }
}

@Composable
private fun DebloatTweakRow(state: AppState, item: DebloatItem, tweak: Tweak) {
    LaunchedEffect(tweak.id) { state.ensureVerified(tweak) }
    val rt = state.statusFor(tweak)
    val applied = state.appliedRecords.containsKey(tweak.id)
    val executing = state.executingIds[tweak.id]
    val unavailable = rt.status == TweakStatus.UNAVAILABLE
    val needsAdmin = tweak.requiresAdmin && !state.isAdmin
    val alreadyOn = !applied && rt.status == TweakStatus.APPLIED
    val (status, color) = when {
        applied -> "Applied and backed up by Skeptical" to SkColors.Success
        unavailable -> (rt.detail.ifBlank { "Not available on this PC" }) to SkColors.TextMuted
        needsAdmin -> "Needs administrator privileges" to SkColors.Warning
        rt.status == TweakStatus.UNKNOWN -> "Checking current state…" to SkColors.TextSecondary
        alreadyOn -> (rt.detail.ifBlank { "Already in this state in Windows" }) to SkColors.TextMuted
        else -> (rt.detail.ifBlank { "Not applied" }) to SkColors.TextSecondary
    }
    DebloatRowShell(item, status, color) {
        if (applied) {
            SkButton(
                text = "Revert",
                onClick = { state.requestRevert(tweak) },
                icon = Icons.Rounded.Undo,
                style = SkButtonStyle.DANGER,
                compact = true,
                loading = executing == com.skeptical.engine.ExecutionAction.REVERT,
                enabled = (executing == null || executing == com.skeptical.engine.ExecutionAction.REVERT) && !state.batchRunning,
            )
        } else {
            val isApp = tweak.source == TweakSource.APPX
            SkButton(
                text = if (isApp) "Remove" else "Apply",
                onClick = { state.requestApply(tweak) },
                icon = if (isApp) Icons.Rounded.DeleteForever else Icons.Rounded.PlayArrow,
                style = SkButtonStyle.SECONDARY,
                compact = true,
                loading = executing == com.skeptical.engine.ExecutionAction.APPLY,
                enabled = !unavailable && !needsAdmin && !alreadyOn && executing == null && !state.batchRunning,
            )
        }
    }
}

@Composable
private fun DebloatForceRow(state: AppState, item: DebloatItem) {
    val target = item.target ?: return
    val busy = state.forceDeleting[target.id] == true
    DebloatRowShell(item, "Force delete runs the uninstaller and removes the leftovers. Skeptical cannot undo this.", safetyColor(SafetyRating.CAUTION)) {
        SkButton(
            text = "Force delete",
            onClick = { state.requestForceDelete(target) },
            icon = Icons.Rounded.DeleteForever,
            style = SkButtonStyle.DANGER,
            compact = true,
            loading = busy,
            enabled = !busy && !state.batchRunning,
        )
    }
}
