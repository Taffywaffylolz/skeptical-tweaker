package com.skeptical.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.services.BloatKind
import com.skeptical.services.DebloatCandidate
import com.skeptical.services.DebloatReport
import com.skeptical.services.DebloatService
import com.skeptical.services.SafetyRating
import com.skeptical.ui.AppState
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.DialogHeader
import com.skeptical.ui.components.SafetyBadge
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkCheckbox
import com.skeptical.ui.components.SkDialog
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors

/**
 * Debloat Everything workflow: scan -> choose -> confirm -> run with progress -> results report.
 * Essential Windows components, Defender, security services and drivers never enter this list:
 * the candidates come only from the curated DebloatCatalog and the protected tweak rules.
 */
@Composable
fun DebloatEverythingDialog(state: AppState) {
    val accent = LocalAccent.current
    val snapshot = state.catalogSnapshot
    val programs = state.installedPrograms
    val removed = state.forceDeletedIds
    val candidates = remember(snapshot, programs, removed) { DebloatService.scan(snapshot, programs, removed) }
    var selected by remember { mutableStateOf<Set<String>?>(null) }
    var stage by remember { mutableStateOf(0) }
    var restorePoint by remember { mutableStateOf(state.settings.autoRestorePoint) }

    LaunchedEffect(snapshot, programs) {
        if (selected == null && snapshot != null) selected = DebloatService.defaultSelection(candidates)
    }
    val chosen = selected ?: emptySet()
    val selectedCandidates = candidates.filter { it.key in chosen }
    val safeSelected = selectedCandidates.count { it.safety == SafetyRating.SAFE || it.safety == SafetyRating.USUALLY_SAFE }
    val riskySelected = selectedCandidates.count { it.safety == SafetyRating.CAUTION }
    val reversibleSelected = selectedCandidates.count { it.reversible }
    val scanning = snapshot == null || state.programsLoading

    fun toggle(key: String) {
        selected = if (key in chosen) chosen - key else chosen + key
    }

    SkDialog(onDismiss = { if (!state.batchRunning) state.closeDebloatEverything() }, width = 780.dp) {
        DialogHeader(
            title = if (stage == 0) "Debloat Everything" else "Confirm Debloat Everything",
            subtitle = if (stage == 0) "Pick what Windows should keep. Tick to process an item; clear the tick to skip it."
            else "Check the list before Skeptical changes anything on this PC.",
            onClose = { state.closeDebloatEverything() },
        )
        Spacer(Modifier.height(12.dp))

        if (snapshot == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Scanning this PC for bloat candidates…", color = SkColors.TextSecondary, fontSize = 12.5.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SkButton("Cancel", { state.closeDebloatEverything() }, style = SkButtonStyle.GHOST)
            }
            return@SkDialog
        }

        if (stage == 0) {
            Text(
                "Skeptical checked installed apps, Windows optional features, services, scheduled tasks, startup-linked items and installed programs against the curated bloat list. " +
                    "Essential Windows components, Defender, security services, drivers and Store dependencies are never listed. " +
                    "Reversible items are backed up and can be reverted; 'Force delete' items run an uninstaller and cannot be undone.",
                color = SkColors.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("FOUND", candidates.size.toString(), Modifier.weight(1f), sub = "Eligible items on this PC", icon = Icons.Rounded.DeleteSweep, iconColor = accent)
                StatTile("SELECTED", selectedCandidates.size.toString(), Modifier.weight(1f), sub = "$safeSelected safe • $riskySelected caution", icon = Icons.Rounded.CheckCircle, iconColor = SkColors.Success)
                StatTile("REVERSIBLE", "$reversibleSelected / ${selectedCandidates.size}", Modifier.weight(1f), sub = "Selected items with rollback", icon = Icons.Rounded.Undo, iconColor = SkColors.Info)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SkButton("Select all safe", {
                    selected = chosen + candidates.filter { it.reversible && (it.safety == SafetyRating.SAFE || it.safety == SafetyRating.USUALLY_SAFE) }.map { it.key }
                }, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Select everything", { selected = candidates.map { it.key }.toSet() }, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Clear", { selected = emptySet() }, style = SkButtonStyle.GHOST, compact = true)
                Spacer(Modifier.weight(1f))
                if (state.programsLoading) {
                    Text("Scanning programs…", color = SkColors.TextMuted, fontSize = 11.sp)
                } else {
                    SkButton("Rescan", {
                        state.reloadCatalog()
                        state.refreshPrograms(force = true)
                    }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                }
            }
            Spacer(Modifier.height(10.dp))

            if (candidates.isEmpty()) {
                SkCard(Modifier.fillMaxWidth(), background = SkColors.Surface, padding = PaddingValues(16.dp)) {
                    Text(
                        if (scanning) "Scanning this PC…" else "No bloat candidates were found on this PC. Nothing from the curated bloat list is installed here, or it was already removed.",
                        color = SkColors.TextSecondary, fontSize = 12.5.sp,
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(candidates, key = { it.key }) { c ->
                        val checked = c.key in chosen
                        DebloatPickRow(c, checked) { toggle(c.key) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${selectedCandidates.size} of ${candidates.size} selected", color = SkColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                SkButton("Cancel", { state.closeDebloatEverything() }, style = SkButtonStyle.GHOST)
                Spacer(Modifier.width(8.dp))
                SkButton("Continue", { stage = 1 }, style = SkButtonStyle.PRIMARY, enabled = selectedCandidates.isNotEmpty())
            }
        } else {
            val programsSelected = selectedCandidates.count { it.kind == BloatKind.PROGRAM || (it.target != null) }
            val willChange = selectedCandidates.filter { it.reversible }.size
            SkCard(Modifier.fillMaxWidth(), background = SkColors.Surface, padding = PaddingValues(14.dp)) {
                Column {
                    Text("Summary of changes", color = SkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "$willChange reversible change${if (willChange == 1) "" else "s"} will be applied through the verified tweak engine " +
                            "(apps, services, tasks and features that Skeptical can restore). " +
                            (if (programsSelected > 0) "$programsSelected force-delete item${if (programsSelected == 1) "" else "s"} will run an uninstaller and cannot be undone by Skeptical. " else "") +
                            "Each item is processed one at a time and its result is shown in the final report.",
                        color = SkColors.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Badge("$safeSelected safe or usually safe", SkColors.Success)
                        if (riskySelected > 0) Badge("$riskySelected use caution", SkColors.Warning)
                        Badge("$willChange reversible", SkColors.Info)
                        if (programsSelected > 0) Badge("$programsSelected irreversible", SkColors.Danger)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 230.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(selectedCandidates, key = { it.key }) { c ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(SkColors.Surface).padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.title, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (c.reversible) "Reversible" else "Force delete • irreversible",
                            color = if (c.reversible) SkColors.Info else SkColors.Danger, fontSize = 10.5.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        SafetyBadge(c.assessment)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (state.isAdmin) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SkColors.Surface)
                        .border(1.dp, SkColors.Border, RoundedCornerShape(10.dp))
                        .clickable { restorePoint = !restorePoint }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkCheckbox(restorePoint, { restorePoint = it })
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text("Create a Windows restore point first", color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Uses Checkpoint-Computer. If System Protection is off, the report shows that the restore point was not created and the run continues.", color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, tint = SkColors.Warning, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Skeptical is not running as administrator. Items that need admin rights are skipped and listed in the report. Restore points are unavailable.", color = SkColors.Warning, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SkButton("Back", { stage = 0 }, style = SkButtonStyle.GHOST)
                Spacer(Modifier.weight(1f))
                SkButton("Cancel", { state.closeDebloatEverything() }, style = SkButtonStyle.GHOST)
                Spacer(Modifier.width(8.dp))
                SkButton(
                    text = "Start Debloat (${selectedCandidates.size})",
                    onClick = { state.startDebloatEverything(selectedCandidates, restorePoint) },
                    icon = Icons.Rounded.DeleteSweep,
                    style = if (programsSelected > 0) SkButtonStyle.DANGER else SkButtonStyle.PRIMARY,
                    enabled = selectedCandidates.isNotEmpty() && !state.batchRunning,
                )
            }
        }
    }
}

@Composable
private fun DebloatPickRow(candidate: DebloatCandidate, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SkColors.Surface)
            .clickable(onClick = onToggle).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SkCheckbox(checked, { onToggle() }, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(candidate.title, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(7.dp))
                Badge(candidate.kind.label, SkColors.TextMuted)
                Spacer(Modifier.width(6.dp))
                Text(if (candidate.reversible) "Reversible" else "Irreversible (force delete)", color = if (candidate.reversible) SkColors.Info else SkColors.Danger, fontSize = 10.sp)
            }
            Spacer(Modifier.height(2.dp))
            Text(candidate.description, color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
            if (candidate.note.isNotBlank()) {
                Text("Note: ${candidate.note}", color = SkColors.Warning.copy(alpha = 0.9f), fontSize = 10.5.sp, lineHeight = 14.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        SafetyBadge(candidate.assessment)
    }
}

@Composable
fun DebloatReportDialog(state: AppState, report: DebloatReport) {
    val accent = LocalAccent.current
    SkDialog(onDismiss = { state.dismissDebloatReport() }, width = 720.dp) {
        DialogHeader("Debloat report", "Debloat Everything finished. Review each result below.", onClose = { state.dismissDebloatReport() })
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("SUCCEEDED", report.succeeded.toString(), Modifier.weight(1f), sub = "Verified or removed", icon = Icons.Rounded.CheckCircle, iconColor = SkColors.Success)
            StatTile("SKIPPED", report.skipped.toString(), Modifier.weight(1f), sub = "Unavailable or needs admin", icon = Icons.Rounded.Warning, iconColor = SkColors.Warning)
            StatTile("FAILED", report.failed.toString(), Modifier.weight(1f), sub = "Shown with the reason", icon = Icons.Rounded.Error, iconColor = SkColors.Danger)
        }
        if (report.restorePointNote.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(report.restorePointNote, color = if (report.restorePointNote.contains("not ", true)) SkColors.Warning else SkColors.TextSecondary, fontSize = 11.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(report.outcomes, key = { it.key }) { o ->
                val color = when (o.status) {
                    DebloatService.STATUS_SUCCESS -> SkColors.Success
                    DebloatService.STATUS_FAILED -> SkColors.Danger
                    DebloatService.STATUS_SKIPPED -> SkColors.Warning
                    else -> SkColors.TextMuted
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(SkColors.Surface).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(o.title, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(6.dp))
                            Badge(o.kind.label, SkColors.TextMuted)
                        }
                        if (o.message.isNotBlank()) {
                            Text(o.message, color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                        if (o.detail.isNotBlank() && (o.status == DebloatService.STATUS_FAILED || o.status == DebloatService.STATUS_SKIPPED)) {
                            Text(o.detail, color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Badge(o.status, color)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val revertable = report.revertableTweakIds
            if (revertable.isNotEmpty()) {
                SkButton(
                    text = "Revert applied (${revertable.size})",
                    onClick = { state.revertDebloatApplied(report) },
                    icon = Icons.Rounded.Undo,
                    style = SkButtonStyle.DANGER,
                    compact = true,
                    enabled = !state.batchRunning,
                )
            }
            Spacer(Modifier.weight(1f))
            SkButton("Export logs", { state.exportLogs() }, style = SkButtonStyle.GHOST, compact = true)
            Spacer(Modifier.width(8.dp))
            SkButton("Close", { state.dismissDebloatReport() }, style = SkButtonStyle.PRIMARY, compact = true)
        }
        if (report.failed > 0) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Error, null, tint = SkColors.Danger.copy(alpha = 0.8f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text("Failed items keep their previous Windows state; nothing was left half-applied. Open Activity & Logs for the full execution log.", color = SkColors.TextMuted, fontSize = 10.5.sp)
            }
        }
    }
}
