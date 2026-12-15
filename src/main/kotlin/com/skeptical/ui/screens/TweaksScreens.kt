package com.skeptical.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors

@Composable
fun TweaksScreen(state: AppState) {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Tweaks",
            subtitle = "Browse, search and apply every tweak in the library. Each change is verified and backed up.",
        )
        Spacer(Modifier.height(20.dp))
        TweakBrowser(state, state.filteredTweaks(), Modifier.fillMaxWidth().weight(1f), showScopeTabs = true)
    }
}

private val performanceCategories = setOf(
    TweakCategory.WINDOWS_PERFORMANCE, TweakCategory.WINDOWS_10, TweakCategory.WINDOWS_11,
    TweakCategory.MAINTENANCE, TweakCategory.FILE_EXPLORER, TweakCategory.WINDOWS_INTERFACE,
)

@Composable
fun WindowsOptimizationScreen(state: AppState) {
    val accent = LocalAccent.current
    val tweaks = state.filteredTweaks(extraCategories = performanceCategories)
    val snap = state.catalogSnapshot
    val allPerf = remember(snap) { snap?.tweaks?.filter { it.category in performanceCategories } ?: emptyList() }
    val appliedInView = allPerf.count { state.appliedRecords.containsKey(it.id) }
    val supported = allPerf.count { state.runtimeStates[it.id]?.status != com.skeptical.models.TweakStatus.UNAVAILABLE }
    val recommendedInView = allPerf.count { it.recommended }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Windows Optimization",
            subtitle = "Performance, interface, File Explorer and maintenance options for Windows 10 and 11.",
            actions = {
                SkButton("Performance Options", {
                    val r = SystemActionsService.openUrl("SystemPropertiesPerformance.exe")
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Startup apps", {
                    SystemActionsService.openStartupSettings()
                }, icon = Icons.Rounded.RocketLaunch, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("OPTIMIZATION TWEAKS", allPerf.size.toString(), Modifier.weight(1f), sub = "Performance, UI, Explorer, maintenance", icon = Icons.Rounded.Speed, iconColor = accent)
            StatTile("RECOMMENDED", recommendedInView.toString(), Modifier.weight(1f), sub = "Safe starting points in this section", icon = Icons.Rounded.Recommend, iconColor = SkColors.Info)
            StatTile("APPLIED HERE", appliedInView.toString(), Modifier.weight(1f), sub = "Backed up by Skeptical for this account", icon = Icons.Rounded.CheckCircle, iconColor = SkColors.Success)
            StatTile("SUPPORTED ON THIS PC", supported.toString(), Modifier.weight(1f), sub = "Not marked unavailable by handlers", icon = Icons.Rounded.Tune, iconColor = SkColors.Warning)
        }
        Spacer(Modifier.height(18.dp))

        TweakBrowser(
            state = state,
            tweaks = tweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            emptyTitle = "No optimization tweaks match",
            emptyMessage = "Clear the search or filters to see the Windows performance, interface, File Explorer and maintenance tweaks.",
        )
    }
}

@Composable
fun PrivacyScreen(state: AppState) {
    val accent = LocalAccent.current
    val tweaks = state.filteredTweaks(extraCategories = setOf(TweakCategory.PRIVACY, TweakCategory.TELEMETRY, TweakCategory.SECURITY))
    val snap = state.catalogSnapshot
    val privacyAll = remember(snap) { snap?.tweaks?.filter { it.category == TweakCategory.PRIVACY || it.category == TweakCategory.TELEMETRY || it.category == TweakCategory.SECURITY } ?: emptyList() }
    val applied = privacyAll.count { state.appliedRecords.containsKey(it.id) }
    val telemetryTasks = remember(snap) { snap?.tweaks?.count { it.source == TweakSource.SCHEDULED_TASK && it.category == TweakCategory.TELEMETRY } ?: 0 }
    val diagnosticLogs = remember(snap) { snap?.tweaks?.count { it.source == TweakSource.EVENT_LOG } ?: 0 }
    val highRisk = privacyAll.count { it.risk == com.skeptical.models.RiskLevel.HIGH || it.risk == com.skeptical.models.RiskLevel.EXPERIMENTAL }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Privacy",
            subtitle = "Telemetry, diagnostic data, background tasks, event logging and privacy-related settings.",
            actions = {
                SkButton("Privacy settings", { SystemActionsService.openUrl("ms-settings:privacy") }, icon = Icons.Rounded.Shield, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Diagnostics", { SystemActionsService.openUrl("ms-settings:privacy-diagnostics") }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("PRIVACY LIBRARY", privacyAll.size.toString(), Modifier.weight(1f), sub = "Privacy, telemetry and security entries", icon = Icons.Rounded.Shield, iconColor = accent)
            StatTile("APPLIED BY YOU", applied.toString(), Modifier.weight(1f), sub = "Revert any of them from Restore & Backups", icon = Icons.Rounded.CheckCircle, iconColor = SkColors.Success)
            StatTile("TELEMETRY TASKS", telemetryTasks.toString(), Modifier.weight(1f), sub = "Scheduled tasks in the telemetry category", icon = Icons.Rounded.Recommend, iconColor = SkColors.Info)
            StatTile("DIAGNOSTIC LOGS", diagnosticLogs.toString(), Modifier.weight(1f), sub = "Non-protected event channels you can size-cap or disable", icon = Icons.Rounded.Backup, iconColor = SkColors.Warning)
        }
        Spacer(Modifier.height(18.dp))

        SkCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp), background = SkColors.Surface) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shield, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("How Skeptical handles privacy and security", color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Essential Windows security features (Defender, core security logs, protected services and features) are never disabled: those entries are blocked or excluded. $highRisk entries in this section are classified High or Experimental risk and ask for confirmation before applying. " +
                            "Telemetry settings reduce diagnostic collection; they do not promise a measurable speed increase, and some scheduled tasks may not exist on your edition of Windows.",
                        color = SkColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 17.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        TweakBrowser(
            state = state,
            tweaks = tweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            emptyTitle = "No privacy tweaks match",
            emptyMessage = "Clear the search or filters to see privacy, telemetry and security-related tweaks.",
        )
    }
}

/** Tiny helper for screens that render a compact section header inside cards. */
@Composable
fun CardSection(title: String, subtitle: String? = null) {
    SectionTitle(title, subtitle)
}
