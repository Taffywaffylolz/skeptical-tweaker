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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.engine.ExecutionAction
import com.skeptical.models.GameProfileSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.models.TweakStatus
import com.skeptical.services.DetectedGame
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.LineChart
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.StatusPill
import com.skeptical.ui.components.TweakCard
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun profileLabel(t: Tweak): String = when ((t.spec as? GameProfileSpec)?.setting) {
    "gpu_preference" -> "High-performance GPU preference"
    "disable_fso" -> "Disable fullscreen optimizations"
    "high_dpi" -> "Disable display scaling (DPI)"
    else -> t.name
}

@Composable
private fun GameTweakRow(state: AppState, tweak: Tweak) {
    LaunchedEffect(tweak.id) { state.ensureVerified(tweak) }
    val rt = state.statusFor(tweak)
    val applied = state.appliedRecords.containsKey(tweak.id)
    val executing = state.executingIds[tweak.id]
    val color = when {
        applied -> SkColors.Success
        rt.status == TweakStatus.UNAVAILABLE -> SkColors.TextMuted
        else -> SkColors.TextSecondary
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(9.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.6f)).padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (applied) SkColors.Success else if (rt.status == TweakStatus.UNAVAILABLE) SkColors.TextMuted else SkColors.Info))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(profileLabel(tweak), color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    applied -> "Applied and backed up"
                    rt.status == TweakStatus.UNAVAILABLE -> rt.detail.ifBlank { "Not available on this PC" }
                    rt.status == TweakStatus.APPLIED -> "Already enabled in Windows"
                    rt.status == TweakStatus.UNKNOWN -> "Checking…"
                    else -> rt.detail.ifBlank { "Not applied" }
                },
                color = color, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (applied) {
            SkButton("Revert", { state.requestRevert(tweak) }, icon = Icons.Rounded.Undo, style = SkButtonStyle.DANGER, compact = true, loading = executing == ExecutionAction.REVERT, enabled = (executing == null || executing == ExecutionAction.REVERT) && !state.batchRunning)
        } else {
            val unavailable = rt.status == TweakStatus.UNAVAILABLE || rt.status == TweakStatus.APPLIED
            SkButton("Apply", { state.requestApply(tweak) }, icon = Icons.Rounded.PlayArrow, style = SkButtonStyle.SECONDARY, compact = true, loading = executing == ExecutionAction.APPLY, enabled = !unavailable && !state.batchRunning && executing == null)
        }
    }
}

@Composable
private fun GameProfileCard(state: AppState, detected: DetectedGame) {
    val accent = LocalAccent.current
    val game = detected.game
    SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(15.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SportsEsports, null, tint = accent, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(game.name, color = SkColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(game.category, color = SkColors.TextMuted, fontSize = 11.sp)
                }
                if (detected.installed) Badge("Detected", SkColors.Success) else Badge("Not detected", SkColors.TextMuted)
            }
            Spacer(Modifier.height(8.dp))
            if (detected.installed) {
                Text(
                    "${detected.executable} • ${truncateSafe(detected.executablePath ?: "", 62)}",
                    color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 2, lineHeight = 14.sp,
                )
            } else {
                Text(
                    "Skeptical did not find this game in its install folders, Steam libraries, Epic manifests or Xbox games folders. Its per-game tweaks stay unavailable until the game is installed. Nothing here touches anti-cheat or game security software.",
                    color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.height(9.dp))
            detected.tweaks.forEach { t -> GameTweakRow(state, t) }
            if (detected.installed && detected.tweaks.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    val anyNotApplied = detected.tweaks.any { !state.appliedRecords.containsKey(it.id) }
                    val anyApplied = detected.tweaks.any { state.appliedRecords.containsKey(it.id) }
                    SkButton("Apply profile", { state.requestBulkApply(detected.tweaks, "Apply ${game.name} profile") }, icon = Icons.Rounded.PlayArrow, style = SkButtonStyle.PRIMARY, compact = true, enabled = anyNotApplied && !state.batchRunning)
                    SkButton("Revert profile", { state.requestBulkRevert(detected.tweaks, "Revert ${game.name} profile") }, icon = Icons.Rounded.Undo, style = SkButtonStyle.SECONDARY, compact = true, enabled = anyApplied && !state.batchRunning)
                }
            }
        }
    }
}

@Composable
fun GamingScreen(state: AppState) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    var refreshTick by remember { mutableStateOf(0) }
    val games by produceState<List<DetectedGame>?>(initialValue = null, refreshTick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.games.detectGames(refresh = refreshTick > 0) } catch (_: Throwable) { emptyList() }
        }
    }
    val d = state.dashboard
    val gamingRegistry = remember(state.catalogSnapshot) {
        state.catalogSnapshot?.tweaks?.filter {
            it.category == TweakCategory.GAMING_PERFORMANCE && it.source == TweakSource.REGISTRY && it.recommended
        }?.take(6) ?: emptyList()
    }
    val startupCount = state.catalogSnapshot?.discovery?.startup?.map { it.name + it.sourceType }?.distinct()?.size ?: 0

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        PageHeader(
            title = "Gaming",
            subtitle = "Per-game graphics preferences, Windows gaming settings and real-time hardware load. Anti-cheat and game security are never modified.",
            actions = {
                SkButton("Graphics settings", { SystemActionsService.openGraphicsSettings() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Game Mode", { SystemActionsService.openUrl("ms-settings:gaming-gamemode") }, icon = Icons.Rounded.SportsEsports, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(12.dp))

        // Live load strip
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GameStat(Modifier.weight(1f), "CPU LOAD", d?.let { Format.percent(it.cpu.utilization) } ?: "—", d?.let { "${truncateSafe(it.cpu.name, 26)} • ${Format.temp(it.cpu.temperatureC)}" } ?: "Collecting…", Icons.Rounded.Memory, accent)
            GameStat(Modifier.weight(1f), "GPU LOAD", d?.gpu?.utilization?.let { Format.percent(it) } ?: "N/A", d?.let { "${truncateSafe(it.gpu.name, 26)} • ${Format.temp(it.gpu.temperatureC)}" } ?: "Collecting…", Icons.Rounded.DeveloperBoard, SkColors.Success)
            GameStat(Modifier.weight(1f), "MEMORY", d?.let { Format.percent(it.memory.usagePercent) } ?: "—", d?.let { "${Format.bytes(it.memory.usedBytes)} of ${Format.bytes(it.memory.totalBytes)}" } ?: "Collecting…", Icons.Rounded.Storage, SkColors.Info)
            GameStat(Modifier.weight(1f), "STARTUP ITEMS", startupCount.toString(), "Manage in Startup Manager", Icons.Rounded.Wifi, SkColors.Warning)
        }
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Left: game profile cards
            Column(Modifier.weight(1.3f).verticalScroll(rememberScrollState())) {
                SectionTitle(
                    "Game profiles",
                    "Detected games and their per-game Windows settings (HKCU only, no game files touched)",
                    trailing = {
                        SkButton("Detect again", {
                            state.container.games.clearCache()
                            refreshTick++
                        }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                    },
                )
                Spacer(Modifier.height(10.dp))
                val list = games
                if (list == null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SkColors.Surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), color = accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Scanning common install folders, Steam libraries and Epic manifests for supported games…", color = SkColors.TextSecondary, fontSize = 12.sp)
                    }
                } else {
                    list.forEach { detected ->
                        GameProfileCard(state, detected)
                        Spacer(Modifier.height(10.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            // Right: gaming settings, registry tweaks, links
            Column(Modifier.weight(0.95f).verticalScroll(rememberScrollState())) {
                SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(15.dp)) {
                    Column {
                        SectionTitle("Windows gaming settings", "Open the real Windows pages")
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            SkButton("Game Mode", { SystemActionsService.openUrl("ms-settings:gaming-gamemode") }, style = SkButtonStyle.SECONDARY, compact = true)
                            SkButton("Game Bar", { SystemActionsService.openUrl("ms-settings:gaming-gamebar") }, style = SkButtonStyle.SECONDARY, compact = true)
                            SkButton("Captures", { SystemActionsService.openUrl("ms-settings:gaming-gamemode") }, style = SkButtonStyle.GHOST, compact = true)
                        }
                        Spacer(Modifier.height(7.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            SkButton("Display", { SystemActionsService.openDisplaySettings() }, style = SkButtonStyle.SECONDARY, compact = true)
                            SkButton("Mouse", { SystemActionsService.openMouseSettings() }, style = SkButtonStyle.SECONDARY, compact = true)
                            SkButton("Power", { SystemActionsService.openPowerSettings() }, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Windows does not expose a trustworthy FPS counter to desktop apps. Skeptical shows real CPU, GPU and memory load; use your game's own counter or driver overlay for FPS.",
                            color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp,
                        )
                    }
                }
                if (gamingRegistry.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    SectionTitle("Recommended gaming tweaks", "Registry entries in the Gaming Performance category")
                    Spacer(Modifier.height(9.dp))
                    gamingRegistry.forEach { t ->
                        TweakCard(state, t)
                        Spacer(Modifier.height(9.dp))
                    }
                    SkButton("See all gaming tweaks", {
                        state.navigate(AppPage.TWEAKS)
                        state.applyPreset(TweakCategory.GAMING_PERFORMANCE)
                    }, style = SkButtonStyle.SECONDARY, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(12.dp))
                SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(15.dp)) {
                    Column {
                        SectionTitle("Background and input")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "$startupCount startup items are registered on this PC. Disabling apps you do not need at sign-in can free memory and reduce disk load; it does not guarantee more FPS.",
                            color = SkColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            SkButton("Startup Manager", { state.navigate(AppPage.STARTUP) }, style = SkButtonStyle.SECONDARY, compact = true)
                            SkButton("Task Manager", {
                                val r = SystemActionsService.openTaskManager()
                                if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                            }, style = SkButtonStyle.SECONDARY, compact = true)
                            SkButton("Network", { state.navigate(AppPage.NETWORK) }, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun GameStat(modifier: Modifier, label: String, value: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    SkCard(modifier, padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = SkColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Text(value, color = SkColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(sub, color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
