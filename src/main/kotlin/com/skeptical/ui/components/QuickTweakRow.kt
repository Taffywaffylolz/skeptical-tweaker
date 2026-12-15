package com.skeptical.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Undo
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
import com.skeptical.ui.theme.SkColors

/**
 * Compact tweak row for system pages (Services, Startup, Applications). It uses the same
 * execution engine and verification cache as the tweak cards, so Apply/Revert stay backed up
 * and verified.
 */
@Composable
fun QuickTweakRow(
    state: AppState,
    tweak: Tweak,
    modifier: Modifier = Modifier,
    title: String = tweak.name,
    subtitle: String? = null,
) {
    LaunchedEffect(tweak.id) { state.ensureVerified(tweak) }
    val rt = state.statusFor(tweak)
    val applied = state.appliedRecords.containsKey(tweak.id)
    val executing = state.executingIds[tweak.id]
    val unavailable = rt.status == TweakStatus.UNAVAILABLE
    val needsAdmin = tweak.requiresAdmin && !state.isAdmin
    val alreadyOn = !applied && rt.status == TweakStatus.APPLIED
    val color: Color = when {
        applied -> SkColors.Success
        unavailable || alreadyOn -> SkColors.TextMuted
        needsAdmin -> SkColors.Warning
        else -> SkColors.TextSecondary
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(SkColors.SurfaceHigh.copy(alpha = 0.6f))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (applied) SkColors.Success else if (unavailable || alreadyOn) SkColors.TextMuted else SkColors.Info))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle ?: when {
                    applied -> "Applied and backed up by Skeptical"
                    unavailable -> rt.detail.ifBlank { "Not available on this PC" }
                    needsAdmin -> "Needs administrator privileges"
                    rt.status == TweakStatus.UNKNOWN -> "Checking current state…"
                    rt.status == TweakStatus.APPLIED -> rt.detail.ifBlank { "Already in this state in Windows" }
                    else -> rt.detail.ifBlank { "Not applied" }
                },
                color = color,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (applied) {
            SkButton(
                text = "Revert",
                onClick = { state.requestRevert(tweak) },
                icon = Icons.Rounded.Undo,
                style = SkButtonStyle.DANGER,
                compact = true,
                loading = executing == ExecutionAction.REVERT,
                enabled = (executing == null || executing == ExecutionAction.REVERT) && !state.batchRunning,
            )
        } else {
            SkButton(
                text = "Apply",
                onClick = { state.requestApply(tweak) },
                icon = Icons.Rounded.PlayArrow,
                style = SkButtonStyle.SECONDARY,
                compact = true,
                loading = executing == ExecutionAction.APPLY,
                enabled = !unavailable && !needsAdmin && !alreadyOn && executing == null && !state.batchRunning,
            )
        }
    }
}
