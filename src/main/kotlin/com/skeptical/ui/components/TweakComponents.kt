package com.skeptical.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.engine.ExecutionAction
import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import com.skeptical.ui.AppState
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TweakCard(state: AppState, tweak: Tweak, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    LaunchedEffect(tweak.id) { state.ensureVerified(tweak) }
    val rt = state.statusFor(tweak)
    val executing = state.executingIds[tweak.id]
    val applied = state.appliedRecords.containsKey(tweak.id)
    val fav = tweak.id in state.favoriteIds
    val selected = tweak.id in state.selectedIds
    val unavailable = rt.status == TweakStatus.UNAVAILABLE
    val needsAdmin = tweak.requiresAdmin && !state.isAdmin
    val busy = state.batchRunning || executing != null

    SkCard(
        modifier = modifier.fillMaxWidth(),
        padding = PaddingValues(18.dp),
        onClick = { state.openDetail(tweak) },
        borderColor = if (selected) accent.copy(alpha = 0.55f) else null,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 2.dp)) {
                    SkCheckbox(selected, { state.toggleSelected(tweak.id) }, enabled = !state.batchRunning)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tweak.name,
                        color = SkColors.TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tweak.description,
                        color = SkColors.TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { state.toggleFavorite(tweak) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (fav) "Remove from favorites" else "Add to favorites",
                        tint = if (fav) Color(0xFFFBBF24) else SkColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(11.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(rt.status)
                Badge(tweak.category.title, accent.copy(alpha = 0.9f))
                RiskBadge(tweak.risk)
                if (needsAdmin) Badge("Admin", SkColors.Warning, icon = Icons.Rounded.Lock)
                if (tweak.recommended) Badge("Recommended", SkColors.Info, icon = Icons.Rounded.Recommend)
            }
            if (rt.currentValue.isNotBlank() && rt.status != TweakStatus.UNKNOWN) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Current: ${truncateSafe(rt.currentValue, 64)}",
                    color = SkColors.TextMuted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (applied) {
                    SkButton(
                        text = "Revert",
                        onClick = { state.requestRevert(tweak) },
                        icon = Icons.Rounded.Undo,
                        style = SkButtonStyle.DANGER,
                        compact = true,
                        loading = executing == ExecutionAction.REVERT,
                        enabled = !busy || executing == ExecutionAction.REVERT,
                    )
                } else {
                    val label = when {
                        unavailable -> "Unavailable"
                        needsAdmin -> "Needs admin"
                        rt.status == TweakStatus.APPLIED -> "Already applied"
                        else -> "Apply"
                    }
                    SkButton(
                        text = label,
                        onClick = { state.requestApply(tweak) },
                        icon = Icons.Rounded.PlayArrow,
                        style = if (unavailable || needsAdmin || rt.status == TweakStatus.APPLIED) SkButtonStyle.SECONDARY else SkButtonStyle.PRIMARY,
                        compact = true,
                        loading = executing == ExecutionAction.APPLY,
                        enabled = !busy && !unavailable && !needsAdmin && rt.status != TweakStatus.APPLIED,
                    )
                }
                Spacer(Modifier.weight(1f))
                SkIconButton(
                    icon = Icons.Rounded.Info,
                    contentDescription = "Tweak details",
                    onClick = { state.openDetail(tweak) },
                    size = 30.dp,
                    iconSize = 17.dp,
                    background = Color.Transparent,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TweakDetailDialog(state: AppState, tweak: Tweak, onClose: () -> Unit) {
    val accent = LocalAccent.current
    LaunchedEffect(tweak.id) { state.ensureVerified(tweak) }
    val rt = state.statusFor(tweak)
    val executing = state.executingIds[tweak.id]
    val applied = state.appliedRecords.containsKey(tweak.id)
    val backup = state.backups.firstOrNull { it.tweakId == tweak.id }
    val fav = tweak.id in state.favoriteIds
    val needsAdmin = tweak.requiresAdmin && !state.isAdmin
    val unavailable = rt.status == TweakStatus.UNAVAILABLE
    val busy = state.batchRunning || executing != null

    SkDialog(onDismiss = onClose, width = 780.dp) {
        DialogHeader(tweak.name, "${tweak.category.title}  •  ${tweak.source.label}", onClose)
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            StatusPill(rt.status)
            RiskBadge(tweak.risk)
            Badge(tweak.impact.label, SkColors.Info)
            if (tweak.requiresAdmin) Badge(if (state.isAdmin) "Administrator" else "Needs administrator", if (state.isAdmin) SkColors.Success else SkColors.Warning, icon = Icons.Rounded.Lock)
            else Badge("No admin needed", SkColors.Success)
            if (tweak.recommended) Badge("Recommended", accent, icon = Icons.Rounded.Recommend)
        }
        Spacer(Modifier.height(16.dp))

        SkCard(
            modifier = Modifier.fillMaxWidth(),
            background = SkColors.Surface,
            padding = PaddingValues(15.dp),
            borderColor = if (rt.status == TweakStatus.ERROR) SkColors.Danger.copy(alpha = 0.45f) else null,
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Current system state", color = SkColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    SkButton("Verify now", { state.refreshTweakVerification(tweak) }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                }
                Spacer(Modifier.height(4.dp))
                Text(rt.detail.ifBlank { "Not checked yet." }, color = SkColors.TextPrimary, fontSize = 12.5.sp, lineHeight = 18.sp)
                if (rt.currentValue.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(SkColors.SurfaceHigh).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("Value  ", color = SkColors.TextMuted, fontSize = 11.sp)
                        Text(truncateSafe(rt.currentValue, 140), color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (applied && backup != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Skeptical backup #${backup.id} saved ${Format.relative(parseIsoToMillis(backup.createdAt))} — revert restores the state captured before applying.",
                        color = SkColors.TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                } else if (rt.status == TweakStatus.APPLIED && !applied) {
                    Spacer(Modifier.height(8.dp))
                    Text("This setting already matches the target state on this PC. No change is needed.", color = SkColors.TextSecondary, fontSize = 11.5.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Text(tweak.description, color = SkColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
        Spacer(Modifier.height(10.dp))
        Text(tweak.explanation, color = SkColors.TextSecondary, fontSize = 12.5.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                DetailSectionTitle("Expected benefits")
                tweak.benefits.forEach { BulletLine(it) }
            }
            Column(Modifier.weight(1f)) {
                DetailSectionTitle("Requirements & compatibility")
                val reqs = if (tweak.requirements.isEmpty()) listOf("Windows 10 or Windows 11") else tweak.requirements
                reqs.forEach { BulletLine(it) }
                BulletLine(tweak.windows)
            }
        }
        Spacer(Modifier.height(16.dp))

        DetailSectionTitle("Default configuration")
        Text(tweak.defaultConfig, color = SkColors.TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(14.dp))

        DetailSectionTitle("Identifier & tags")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Badge(tweak.source.label, SkColors.TextSecondary)
            Badge(tweak.id, SkColors.TextMuted)
            tweak.tags.take(8).forEach { Badge(it, accent.copy(alpha = 0.85f)) }
        }
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (applied) {
                SkButton(
                    "Revert to previous state",
                    { state.requestRevert(tweak) },
                    icon = Icons.Rounded.Undo,
                    style = SkButtonStyle.DANGER,
                    loading = executing == ExecutionAction.REVERT,
                    enabled = !busy || executing == ExecutionAction.REVERT,
                )
            } else {
                val label = when {
                    unavailable -> "Not available on this PC"
                    needsAdmin -> "Needs administrator"
                    rt.status == TweakStatus.APPLIED -> "Already applied"
                    else -> "Apply tweak"
                }
                SkButton(
                    label,
                    { state.requestApply(tweak) },
                    icon = Icons.Rounded.PlayArrow,
                    style = if (unavailable || needsAdmin || rt.status == TweakStatus.APPLIED) SkButtonStyle.SECONDARY else SkButtonStyle.PRIMARY,
                    loading = executing == ExecutionAction.APPLY,
                    enabled = !busy && !unavailable && !needsAdmin && rt.status != TweakStatus.APPLIED,
                )
            }
            SkButton(
                if (fav) "Remove favorite" else "Add to favorites",
                { state.toggleFavorite(tweak) },
                icon = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                style = SkButtonStyle.SECONDARY,
            )
            Spacer(Modifier.weight(1f))
            SkButton("Close", onClose, style = SkButtonStyle.GHOST)
        }
    }
}

@Composable
private fun DetailSectionTitle(text: String) {
    Text(text, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun BulletLine(text: String) {
    Row(Modifier.padding(vertical = 2.5.dp)) {
        Box(Modifier.padding(top = 6.dp).size(4.dp).clip(CircleShape).background(LocalAccent.current))
        Spacer(Modifier.width(8.dp))
        Text(text, color = SkColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

fun parseIsoToMillis(text: String): Long = try {
    java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: Throwable) {
    try { java.time.Instant.parse(text).toEpochMilli() } catch (_: Throwable) { 0L }
}
