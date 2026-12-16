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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.ActivityEntry
import com.skeptical.ui.AppState
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.ChipButton
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.AppLogger
import com.skeptical.util.LogLevel

@Composable
fun ActivityLogScreen(state: AppState) {
    val accent = LocalAccent.current
    var tab by remember { mutableStateOf("Activity") }
    var query by remember { mutableStateOf("") }
    var failuresOnly by remember { mutableStateOf(false) }
    val q = query.trim().lowercase()
    val entries: List<ActivityEntry> = state.activity
    val logLines = remember(state.activity, state.backups) { AppLogger.recent() }

    val filteredActivity = entries.filter { e ->
        if (failuresOnly && e.success) return@filter false
        if (q.isEmpty()) true
        else (e.kind + " " + e.title + " " + e.detail).lowercase().contains(q)
    }
    val filteredLog = logLines.filter { l ->
        if (failuresOnly && l.level != LogLevel.ERROR && l.level != LogLevel.WARN) return@filter false
        q.isEmpty() || l.message.lowercase().contains(q) || l.level.label.lowercase().contains(q)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Activity & Logs",
            subtitle = "Every applied tweak, revert and failure is recorded with its result and verification status. Logs never store passwords or session tokens.",
            actions = {
                SkButton("Export logs", { state.exportLogs() }, icon = Icons.Rounded.FileDownload, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("ACTIVITY ENTRIES", entries.size.toString(), Modifier.weight(1f), sub = "Recent apply, revert and batch operations", icon = Icons.Rounded.History, iconColor = accent)
            StatTile("FAILURES", entries.count { !it.success }.toString(), Modifier.weight(1f), sub = "Operations that did not complete", icon = Icons.Rounded.Error, iconColor = SkColors.Danger)
            StatTile("BACKUPS", state.backups.size.toString(), Modifier.weight(1f), sub = "Saved previous states ready to restore", icon = Icons.Rounded.History, iconColor = SkColors.Info)
            StatTile("LOG LINES", logLines.size.toString(), Modifier.weight(1f), sub = "Lines kept in memory (file rotated at 5 MB)", icon = Icons.Rounded.History, iconColor = SkColors.Warning)
        }
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ChipButton("Activity", tab == "Activity", { tab = "Activity" }, icon = Icons.Rounded.History, count = entries.size)
            ChipButton("Application Log", tab == "Log", { tab = "Log" }, icon = Icons.Rounded.History, count = logLines.size)
            Spacer(Modifier.weight(1f))
            ChipButton("Failures only", failuresOnly, { failuresOnly = !failuresOnly }, icon = Icons.Rounded.Error)
        }
        Spacer(Modifier.height(9.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(16.dp)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SkTextField(query, { query = it }, Modifier.weight(1f), placeholder = "Search by tweak name, kind or error text…", leadingIcon = Icons.Rounded.Search)
                    if (tab == "Activity") Badge("${filteredActivity.size} shown", accent) else Badge("${filteredLog.size} shown", accent)
                }
                Spacer(Modifier.height(10.dp))
                if (tab == "Activity") {
                    if (filteredActivity.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                            EmptyState(
                                icon = Icons.Rounded.History,
                                title = if (entries.isEmpty()) "No activity yet" else "No activity matches this filter",
                                message = if (entries.isEmpty()) "Apply or revert a tweak and it appears here with its result." else "Clear the search text or turn off Failures only.",
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(filteredActivity, key = { it.id }) { e -> ActivityRow(e) }
                        }
                    }
                } else {
                    if (filteredLog.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                            EmptyState(
                                icon = Icons.Rounded.History,
                                title = "No log lines match this filter",
                                message = "Clear the search text or turn off Failures only. The full log file is in the Skeptical logs folder.",
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(filteredLog) { l -> LogRow(l.time, l.level.label, logColor(l.level.label), l.message) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Export writes a text file to the Skeptical data folder with your activity entries, backup metadata and recent log lines. " +
                "Secrets such as passwords and sign-in tokens are never logged. Backup payloads are not included in the export.",
            color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
        )
    }
}

private fun logColor(level: String): Color = when (level) {
    "ERROR" -> SkColors.Danger
    "WARN" -> SkColors.Warning
    "OK" -> SkColors.Success
    "INFO" -> SkColors.Info
    else -> SkColors.TextMuted
}

@Composable
private fun ActivityRow(e: ActivityEntry) {
    val color = if (e.success) SkColors.Success else SkColors.Danger
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.title, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(7.dp))
                Badge(e.kind, if (e.kind == "revert") SkColors.Info else SkColors.TextMuted)
                Spacer(Modifier.width(6.dp))
                Badge(if (e.success) "Success" else "Failed", color)
            }
            if (e.detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(e.detail, color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
            }
            Spacer(Modifier.height(2.dp))
            Text(e.createdAt, color = SkColors.TextMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun LogRow(time: String, level: String, color: Color, message: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.45f)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(time, color = SkColors.TextMuted, fontSize = 10.5.sp, modifier = Modifier.width(62.dp))
        Badge(level, color)
        Spacer(Modifier.width(8.dp))
        Text(message, color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.weight(1f))
    }
}
