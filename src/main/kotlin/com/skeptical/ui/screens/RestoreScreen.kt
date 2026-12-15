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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Undo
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.ActivityEntry
import com.skeptical.models.BackupRecord
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.ChipButton
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.components.parseIsoToMillis
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe

@Composable
fun RestoreScreen(state: AppState) {
    val accent = LocalAccent.current
    var tab by remember { mutableStateOf("Backups") }
    var restoreDesc by remember { mutableStateOf("Skeptical manual restore point") }
    var creating by remember { mutableStateOf(false) }

    val backups = state.backups
    val applied = state.appliedRecords
    val activeBackups = backups.count { it.status == "applied" && it.revertedAt == null }
    val revertedCount = backups.count { it.status == "reverted" }
    val failedCount = backups.count { it.status == "failed" }

    fun openFolder(block: () -> com.skeptical.services.ActionResult) {
        val r = block()
        if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        PageHeader(
            title = "Restore & Backups",
            subtitle = "Every tweak saves the previous state before it is applied. Revert one change, one backup, or everything Skeptical applied.",
            actions = {
                SkButton("Revert all applied", { state.requestRevertAllApplied() }, icon = Icons.Rounded.Restore, style = SkButtonStyle.DANGER, compact = true, enabled = applied.isNotEmpty() && !state.batchRunning)
                SkButton("System Protection", {
                    openFolder { SystemActionsService.openSystemProtection() }
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Backup folder", {
                    openFolder { SystemActionsService.openBackupFolder() }
                }, icon = Icons.Rounded.FolderOpen, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("APPLIED TWEAKS", applied.size.toString(), Modifier.weight(1f), sub = "Currently applied by this account", icon = Icons.Rounded.CheckCircle, iconColor = accent)
            StatTile("ACTIVE BACKUPS", activeBackups.toString(), Modifier.weight(1f), sub = "Saved previous states ready to restore", icon = Icons.Rounded.Backup, iconColor = SkColors.Success)
            StatTile("REVERTED", revertedCount.toString(), Modifier.weight(1f), sub = "$failedCount failed backup record${if (failedCount == 1) "" else "s"}", icon = Icons.Rounded.Restore, iconColor = SkColors.Info)
            StatTile("ACTIVITY ENTRIES", state.activity.size.toString(), Modifier.fillMaxWidth(0.24f), sub = "Recent apply and revert history", icon = Icons.Rounded.History, iconColor = SkColors.Warning)
        }
        Spacer(Modifier.height(12.dp))

        SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(13.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Icon(Icons.Rounded.Shield, null, tint = accent, modifier = Modifier.size(18.dp))
                Column(Modifier.weight(1.2f)) {
                    Text("Windows System Restore point", color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("Uses Checkpoint-Computer. Needs administrator privileges and System Protection enabled on the system drive.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
                }
                SkTextField(restoreDesc, { restoreDesc = it }, Modifier.weight(1f), placeholder = "Restore point description")
                SkButton(
                    "Create restore point",
                    {
                        if (!creating) {
                            creating = true
                            state.createRestorePointNow(restoreDesc.ifBlank { "Skeptical manual restore point" })
                            creating = false
                        }
                    },
                    icon = Icons.Rounded.Shield,
                    style = SkButtonStyle.SECONDARY,
                    compact = true,
                    enabled = state.isAdmin && !creating,
                )
            }
            if (!state.isAdmin) {
                Spacer(Modifier.height(6.dp))
                Text("Skeptical is not running as administrator, so Windows restore points cannot be created from here. Restart Skeptical as administrator to enable this button.", color = SkColors.Warning, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ChipButton("Backups", tab == "Backups", { tab = "Backups" }, icon = Icons.Rounded.Backup, count = backups.size)
            ChipButton("Activity", tab == "Activity", { tab = "Activity" }, icon = Icons.Rounded.History, count = state.activity.size)
            Spacer(Modifier.weight(1f))
            if (tab == "Backups" && applied.isNotEmpty()) {
                Text("${applied.size} tweak${if (applied.size == 1) "" else "s"} applied — use Revert on a row or Revert all applied above.", color = SkColors.TextMuted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(9.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(14.dp)) {
            Column(Modifier.fillMaxSize()) {
                if (tab == "Backups") {
                    if (backups.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            EmptyState(
                                icon = Icons.Rounded.Backup,
                                title = "No backups yet",
                                message = "When you apply a tweak, Skeptical saves its previous state here so you can restore it with one click.",
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(backups, key = { it.id }) { rec -> BackupRow(state, rec) }
                        }
                    }
                } else {
                    if (state.activity.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            EmptyState(
                                icon = Icons.Rounded.History,
                                title = "No activity yet",
                                message = "Apply or revert a tweak and the result is recorded here with its time and outcome.",
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(state.activity, key = { it.id }) { entry -> ActivityRow(entry) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupRow(state: AppState, rec: BackupRecord) {
    val accent = LocalAccent.current
    val active = rec.status == "applied" && rec.revertedAt == null
    val statusColor: Color = when {
        active -> SkColors.Success
        rec.status == "reverted" -> SkColors.Info
        rec.status == "failed" -> SkColors.Danger
        else -> SkColors.TextMuted
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SkColors.SurfaceHigh.copy(alpha = 0.5f))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rec.tweakName, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(7.dp))
                Badge(rec.status.replaceFirstChar { it.uppercase() }, statusColor)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Backup #${rec.id} • ${rec.action} • ${rec.source} • ${Format.relative(parseIsoToMillis(rec.createdAt))}",
                color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Before: ${truncateSafe(rec.beforeState.replace(Regex("\\s+"), " "), 130)}",
                color = SkColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (rec.afterState.isNotBlank()) {
                Text(
                    "After: ${truncateSafe(rec.afterState.replace(Regex("\\s+"), " "), 130)}",
                    color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (rec.revertedAt != null) {
                Text("Reverted: ${truncateSafe(rec.revertedAt, 30)}", color = SkColors.Info, fontSize = 10.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.width(8.dp))
        if (active) {
            SkButton(
                "Revert",
                { state.revertBackup(rec) },
                icon = Icons.Rounded.Undo,
                style = SkButtonStyle.DANGER,
                compact = true,
                enabled = !state.batchRunning && !state.batchRunning,
            )
        } else {
            Text(
                if (rec.status == "reverted") "Restored" else "No action",
                color = if (rec.status == "reverted") SkColors.Info else SkColors.TextMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ActivityRow(entry: ActivityEntry) {
    val color = if (entry.success) SkColors.Success else SkColors.Danger
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SkColors.SurfaceHigh.copy(alpha = 0.5f))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            if (entry.success) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
            contentDescription = null, tint = color,
            modifier = Modifier.padding(top = 1.dp).size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (entry.detail.isNotBlank()) {
                Text(entry.detail, color = SkColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Badge(entry.kind.replaceFirstChar { it.uppercase() }, color)
            Spacer(Modifier.height(3.dp))
            Text(Format.relative(parseIsoToMillis(entry.createdAt)), color = SkColors.TextMuted, fontSize = 10.sp)
        }
    }
}
