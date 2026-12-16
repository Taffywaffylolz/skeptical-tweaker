package com.skeptical

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.skeptical.engine.ExecutionResult
import com.skeptical.ui.AppIcon
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.BatchSummary
import com.skeptical.ui.ConfirmRequest
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkCheckbox
import com.skeptical.ui.components.SkDialog
import com.skeptical.ui.components.SkProgressBar
import com.skeptical.ui.components.DialogHeader
import com.skeptical.ui.components.ToastHost
import com.skeptical.ui.components.Badge
import com.skeptical.ui.screens.ActivityLogScreen
import com.skeptical.ui.screens.ApplicationsScreen
import com.skeptical.ui.screens.AuthScreen
import com.skeptical.ui.screens.CpuScreen
import com.skeptical.ui.screens.DashboardScreen
import com.skeptical.ui.screens.DebloatEverythingDialog
import com.skeptical.ui.screens.DebloatReportDialog
import com.skeptical.ui.screens.DebloatScreen
import com.skeptical.ui.screens.DriversScreen
import com.skeptical.ui.screens.GamingScreen
import com.skeptical.ui.screens.GpuScreen
import com.skeptical.ui.screens.MemoryScreen
import com.skeptical.ui.screens.NetworkScreen
import com.skeptical.ui.screens.PowerPlansScreen
import com.skeptical.ui.screens.PrivacyScreen
import com.skeptical.ui.screens.RestoreScreen
import com.skeptical.ui.screens.ServicesScreen
import com.skeptical.ui.screens.SettingsScreen
import com.skeptical.ui.screens.StartupScreen
import com.skeptical.ui.screens.StorageScreen
import com.skeptical.ui.screens.SystemInfoScreen
import com.skeptical.ui.screens.TweaksScreen
import com.skeptical.ui.screens.WindowsOptimizationScreen
import com.skeptical.ui.shell.Sidebar
import com.skeptical.ui.shell.SidebarUserCard
import com.skeptical.ui.shell.TitleBar
import com.skeptical.ui.shell.TopBar
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.ui.theme.SkepticalTheme
import com.skeptical.ui.theme.parseHexColor
import com.skeptical.winapi.WindowResize
import java.awt.Dimension

fun main() = application {
    val container = remember { AppContainer() }
    val state = remember { AppState(container) }
    // Fit the initial window to the real desktop (scaled displays, taskbar and small screens included).
    val screenFit = remember {
        try {
            val ge = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
            val bounds = ge.maximumWindowBounds
            val scale = ge.defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX.coerceAtLeast(1.0)
            // AWT reports the desktop in screen pixels while Compose sizes the window in density-independent dp.
            val availW = (bounds.width / scale).toInt()
            val availH = (bounds.height / scale).toInt()
            // Compact default size that always fits inside the desktop work area.
            val w = minOf(1300, availW - 24).coerceAtLeast(minOf(1040, availW))
            val h = minOf(800, availH - 16).coerceAtLeast(minOf(660, availH))
            Triple(w, h, scale)
        } catch (_: Throwable) {
            Triple(1300, 800, 1.0)
        }
    }
    val windowState = rememberWindowState(size = DpSize(screenFit.first.dp, screenFit.second.dp), position = WindowPosition(Alignment.Center))

    Window(
        onCloseRequest = {
            state.dispose()
            exitApplication()
        },
        title = "Skeptical",
        icon = AppIcon.painter,
        undecorated = true,
        state = windowState,
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension((minOf(1040, screenFit.first) * screenFit.third).toInt(), (minOf(660, screenFit.second) * screenFit.third).toInt())
            window.background = java.awt.Color(6, 5, 10)
        }
        val accent = parseHexColor(state.settings.accentColor) ?: SkColors.Accent
        SkepticalTheme(accent = accent) {
            Box(Modifier.fillMaxSize().background(if (state.settings.themeName == "Ultra Black") SkColors.BgPure else SkColors.Bg)) {
                // Ambient background glow (brushes are cached so scrolling and animations do not rebuild shaders).
                val glowAlpha = if (state.settings.themeName == "Ultra Black") 0.05f else 0.11f
                val topGlow = remember(accent, glowAlpha) { Brush.radialGradient(listOf(accent.copy(alpha = glowAlpha), Color.Transparent)) }
                val bottomGlow = remember(glowAlpha) { Brush.radialGradient(listOf(Color(0xFF7C3AED).copy(alpha = glowAlpha * 0.55f), Color.Transparent)) }
                Box(
                    Modifier
                        .size(760.dp)
                        .align(Alignment.TopEnd)
                        .background(topGlow, shape = androidx.compose.foundation.shape.CircleShape)
                )
                Box(
                    Modifier
                        .size(560.dp)
                        .align(Alignment.BottomStart)
                        .background(bottomGlow, shape = androidx.compose.foundation.shape.CircleShape)
                )

                Column(Modifier.fillMaxSize()) {
                    TitleBar(state, windowState) {
                        state.dispose()
                        exitApplication()
                    }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when {
                            state.booting -> BootSplash()
                            state.user == null -> AuthScreen(state)
                            else -> MainShell(state)
                        }
                    }
                }

                ToastHost(
                    toasts = state.toasts,
                    onDismiss = state::dismissToast,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                )

                state.confirmRequest?.let { req -> ConfirmDialog(state, req) }
                state.detailTweakId?.let { id ->
                    state.tweakById(id)?.let { t ->
                        com.skeptical.ui.components.TweakDetailDialog(state, t) { state.closeDetail() }
                    }
                }
                if (state.batchRunning) BatchProgressDialog(state)
                state.batchSummary?.let { summary -> BatchSummaryDialog(state, summary) }
                if (state.debloatWizardOpen && !state.batchRunning) DebloatEverythingDialog(state)
                state.debloatReport?.let { report -> DebloatReportDialog(state, report) }
                ResizeHandles(windowState)
            }
        }
    }
}

@Composable
private fun MainShell(state: AppState) {
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(206.dp).fillMaxHeight().background(SkColors.Sidebar)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                SidebarContent(state)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                SidebarUserCard(state)
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(SkColors.Border.copy(alpha = 0.8f)))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            TopBar(state)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = state.page,
                    transitionSpec = {
                        (fadeIn(tween(190)) + slideInHorizontally(tween(220)) { it / 40 }) togetherWith fadeOut(tween(110))
                    },
                    label = "pageTransition",
                ) { page ->
                    when (page) {
                        AppPage.DASHBOARD -> DashboardScreen(state)
                        AppPage.TWEAKS -> TweaksScreen(state)
                        AppPage.GAMING -> GamingScreen(state)
                        AppPage.WINDOWS_OPTIMIZATION -> WindowsOptimizationScreen(state)
                        AppPage.PRIVACY -> PrivacyScreen(state)
                        AppPage.DEBLOAT -> DebloatScreen(state)
                        AppPage.NETWORK -> NetworkScreen(state)
                        AppPage.CPU -> CpuScreen(state)
                        AppPage.GPU -> GpuScreen(state)
                        AppPage.MEMORY -> MemoryScreen(state)
                        AppPage.STORAGE -> StorageScreen(state)
                        AppPage.SYSTEM_INFO -> SystemInfoScreen(state)
                        AppPage.DRIVERS -> DriversScreen(state)
                        AppPage.SERVICES -> ServicesScreen(state)
                        AppPage.STARTUP -> StartupScreen(state)
                        AppPage.APPLICATIONS -> ApplicationsScreen(state)
                        AppPage.POWER_PLANS -> PowerPlansScreen(state)
                        AppPage.RESTORE -> RestoreScreen(state)
                        AppPage.ACTIVITY -> ActivityLogScreen(state)
                        AppPage.SETTINGS -> SettingsScreen(state)
                    }
                }
            }
        }
    }
}

/** Sidebar nav column (the outer column also carries the user card at the bottom). */
@Composable
private fun SidebarContent(state: AppState) {
    Sidebar(state)
}

@Composable
private fun BootSplash() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(
                AppIcon.logo,
                contentDescription = "Skeptical Cheats",
                modifier = Modifier.width(210.dp).height(136.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
            Spacer(Modifier.height(10.dp))
            Text("Restoring your session…", color = SkColors.TextMuted, fontSize = 12.5.sp)
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = LocalAccent.current, strokeWidth = 2.5.dp)
        }
    }
}

@Composable
private fun ConfirmDialog(state: AppState, req: ConfirmRequest) {
    var restorePoint by remember(req) { mutableStateOf(req.restorePointDefault) }
    SkDialog(onDismiss = { state.dismissConfirm() }, width = 490.dp) {
        DialogHeader(req.title, onClose = { state.dismissConfirm() })
        Spacer(Modifier.height(14.dp))
        Text(req.message, color = SkColors.TextSecondary, fontSize = 13.sp, lineHeight = 20.sp)
        if (req.showRestorePointOption && state.isAdmin) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SkColors.Surface)
                    .border(1.dp, SkColors.Border, RoundedCornerShape(10.dp))
                    .clickable { restorePoint = !restorePoint }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkCheckbox(restorePoint, { restorePoint = it })
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Create a Windows restore point first", color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Text("Uses Windows System Protection (Checkpoint-Computer). It may fail if System Protection is off; the tweak still proceeds.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            SkButton("Cancel", { state.dismissConfirm() }, style = SkButtonStyle.GHOST)
            Spacer(Modifier.width(8.dp))
            SkButton(req.confirmLabel, { state.resolveConfirm(restorePoint) }, style = if (req.danger) SkButtonStyle.DANGER else SkButtonStyle.PRIMARY)
        }
    }
}

@Composable
private fun BatchProgressDialog(state: AppState) {
    val progress = state.batchProgress
    val done = progress?.first ?: 0
    val total = progress?.second ?: 0
    SkDialog(onDismiss = { }, width = 430.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LocalAccent.current, strokeWidth = 2.5.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(state.batchTitle, color = SkColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(state.debloatProgressText.ifBlank { "Working through the operation queue…" }, color = SkColors.TextMuted, fontSize = 11.5.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(18.dp))
        val frac = if (total > 0) done.toFloat() / total else 0f
        SkProgressBar(frac, Modifier.fillMaxWidth(), height = 8.dp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$done of $total processed", color = SkColors.TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            SkButton("Cancel", { state.cancelBatch() }, style = SkButtonStyle.SECONDARY, compact = true)
        }
        Spacer(Modifier.height(8.dp))
        Text("Each tweak is verified individually and backed up before the next one starts. Cancelling stops before the next item.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun BatchSummaryDialog(state: AppState, summary: BatchSummary) {
    val accent = LocalAccent.current
    SkDialog(onDismiss = { state.dismissBatchSummary() }, width = 600.dp) {
        DialogHeader("Operation results", summary.title, onClose = { state.dismissBatchSummary() })
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResultStat("Succeeded", summary.succeeded, SkColors.Success, Modifier.weight(1f))
            ResultStat("Failed", summary.failed, SkColors.Danger, Modifier.weight(1f))
            ResultStat("Skipped", summary.unavailable, SkColors.TextSecondary, Modifier.weight(1f))
            ResultStat("Needs admin", summary.needsAdmin, SkColors.Warning, Modifier.weight(1f))
            if (summary.cancelled > 0) ResultStat("Cancelled", summary.cancelled, SkColors.Info, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        if (summary.failures.isEmpty()) {
            SkCard(Modifier.fillMaxWidth(), background = SkColors.Surface, padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SkColors.Success, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("No failures or conflicts were reported. Every succeeded item was verified by its handler.", color = SkColors.TextSecondary, fontSize = 12.5.sp)
                }
            }
        } else {
            Text("Items that need attention", color = SkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            summary.failures.take(10).forEach { r -> FailureRow(r) }
            if (summary.failures.size > 10) {
                Spacer(Modifier.height(6.dp))
                Text("…and ${summary.failures.size - 10} more. The full execution history is in Restore & Backups → Activity.", color = SkColors.TextMuted, fontSize = 11.5.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SkButton("Close", { state.dismissBatchSummary() }, style = SkButtonStyle.PRIMARY)
        }
    }
}

@Composable
private fun ResultStat(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.09f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value.toString(), color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = SkColors.TextSecondary, fontSize = 10.5.sp)
    }
}

@Composable
private fun FailureRow(r: ExecutionResult) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(SkColors.Surface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = SkColors.Warning, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(r.tweakName, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(listOf(r.message, r.detail).filter { it.isNotBlank() }.joinToString(" — "), color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        Badge(r.status.label, when (r.status) {
            com.skeptical.engine.ExecutionStatus.FAILED -> SkColors.Danger
            com.skeptical.engine.ExecutionStatus.CONFLICT -> SkColors.Warning
            com.skeptical.engine.ExecutionStatus.NEEDS_ADMIN -> SkColors.Warning
            else -> SkColors.TextMuted
        })
    }
}

/** Invisible native resize borders for the undecorated window. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.ResizeHandles(windowState: WindowState) {
    if (windowState.placement == WindowPlacement.Maximized) return
    @Composable
    fun Handle(alignment: Alignment, width: androidx.compose.ui.unit.Dp? = null, height: androidx.compose.ui.unit.Dp? = null, hit: Int) {
        Box(
            Modifier
                .align(alignment)
                .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
                .then(if (height != null) Modifier.height(height) else Modifier.fillMaxHeight())
                .pointerInput(hit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press) {
                                event.changes.forEach { it.consume() }
                                WindowResize.beginResize(hit)
                                break
                            }
                        }
                    }
                }
        )
    }
    // The outer Box of the window content is the coordinate space.
    Handle(Alignment.TopCenter, height = 4.dp, hit = WindowResize.HIT_TOP)
    Handle(Alignment.BottomCenter, height = 4.dp, hit = WindowResize.HIT_BOTTOM)
    Handle(Alignment.CenterStart, width = 4.dp, hit = WindowResize.HIT_LEFT)
    Handle(Alignment.CenterEnd, width = 4.dp, hit = WindowResize.HIT_RIGHT)
    Handle(Alignment.TopStart, width = 10.dp, height = 10.dp, hit = WindowResize.HIT_TOPLEFT)
    Handle(Alignment.TopEnd, width = 10.dp, height = 10.dp, hit = WindowResize.HIT_TOPRIGHT)
    Handle(Alignment.BottomStart, width = 10.dp, height = 10.dp, hit = WindowResize.HIT_BOTTOMLEFT)
    Handle(Alignment.BottomEnd, width = 10.dp, height = 10.dp, hit = WindowResize.HIT_BOTTOMRIGHT)
}
