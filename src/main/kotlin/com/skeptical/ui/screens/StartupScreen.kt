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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.StartupItem
import com.skeptical.models.StartupSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakSource
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.ChipButton
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.QuickTweakRow
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.truncateSafe

private fun startupKey(sourceType: String, name: String, location: String): String =
    "${sourceType.lowercase()}|${name.lowercase()}|${location.lowercase()}"

private fun startupSourceLabel(sourceType: String): String = when (sourceType) {
    "HKCU_RUN" -> "Current user Run key"
    "HKLM_RUN" -> "Machine Run key (64-bit)"
    "HKLM_RUN32" -> "Machine Run key (32-bit)"
    "STARTUP_USER" -> "User Startup folder"
    "STARTUP_COMMON" -> "All-users Startup folder"
    else -> sourceType.ifBlank { "Startup entry" }
}

private fun isUserScope(item: StartupItem): Boolean =
    item.sourceType == "HKCU_RUN" || item.sourceType == "STARTUP_USER"

@Composable
fun StartupScreen(state: AppState) {
    val accent = LocalAccent.current
    val snap = state.catalogSnapshot
    val startup = snap?.discovery?.startup ?: emptyList()
    var query by remember { mutableStateOf("") }
    var scopeFilter by remember { mutableStateOf("All") }

    val tweakByKey = remember(snap) {
        val map = HashMap<String, Tweak>()
        snap?.tweaks?.forEach { t ->
            if (t.source == TweakSource.STARTUP && t.spec is StartupSpec) {
                val s = t.spec as StartupSpec
                map[startupKey(s.sourceType, s.name, s.location)] = t
            }
        }
        map
    }
    val filtered = remember(startup, query, scopeFilter) {
        val q = query.trim().lowercase()
        startup.filter { s ->
            val scopeOk = when (scopeFilter) {
                "User" -> isUserScope(s)
                "Machine" -> !isUserScope(s)
                else -> true
            }
            val textOk = q.isEmpty() || s.name.lowercase().contains(q) || s.command.lowercase().contains(q) || s.location.lowercase().contains(q) || s.sourceType.lowercase().contains(q)
            scopeOk && textOk
        }
    }
    val userCount = startup.count { isUserScope(it) }
    val machineCount = startup.size - userCount
    val disabledBySkeptical = tweakByKey.values.count { state.appliedRecords.containsKey(it.id) }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Startup Manager",
            subtitle = "Programs and shortcuts that start with Windows, read from the Run keys and Startup folders on this PC.",
            actions = {
                SkButton("Task Manager startup", {
                    val r = SystemActionsService.openStartupSettings()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Reload library", { state.reloadCatalog() }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogLoading)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("STARTUP ITEMS", startup.size.toString(), Modifier.weight(1f), sub = "Run keys and Startup folders", icon = Icons.Rounded.RocketLaunch, iconColor = accent)
            StatTile("CURRENT USER", userCount.toString(), Modifier.weight(1f), sub = "HKCU Run key and user Startup folder", icon = Icons.Rounded.RocketLaunch, iconColor = SkColors.Info)
            StatTile("ALL USERS", machineCount.toString(), Modifier.weight(1f), sub = "Machine Run keys and common Startup folder", icon = Icons.Rounded.RocketLaunch, iconColor = SkColors.Warning)
            StatTile("DISABLED BY SKEPTICAL", disabledBySkeptical.toString(), Modifier.weight(1f), sub = "Startup entries with an active backup", icon = Icons.Rounded.RocketLaunch, iconColor = SkColors.Success)
        }
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SkTextField(query, { query = it }, Modifier.weight(1f), placeholder = "Search startup name, command, location or source…", leadingIcon = Icons.Rounded.Search)
            ChipButton("All", scopeFilter == "All", { scopeFilter = "All" }, count = startup.size)
            ChipButton("User", scopeFilter == "User", { scopeFilter = "User" }, count = userCount)
            ChipButton("Machine", scopeFilter == "Machine", { scopeFilter = "Machine" }, count = machineCount)
        }
        Spacer(Modifier.height(10.dp))

        if (snap == null) {
            SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(17.dp), color = accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Reading Run keys and Startup folders…", color = SkColors.TextSecondary, fontSize = 12.5.sp)
                }
            }
        } else if (filtered.isEmpty()) {
            SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(18.dp)) {
                EmptyState(
                    icon = Icons.Rounded.RocketLaunch,
                    title = if (startup.isEmpty()) "No startup items were found" else "No startup items match",
                    message = if (startup.isEmpty()) "Windows reported no Run key entries or Startup folder shortcuts." else "Clear the search text or switch the scope filter.",
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(filtered, key = { startupKey(it.sourceType, it.name, it.location) + it.command.take(40) }) { item ->
                    val tweak = tweakByKey[startupKey(item.sourceType, item.name, item.location)]
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SkColors.Surface)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(startupSourceLabel(item.sourceType), color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Badge(if (isUserScope(item)) "User" else "Machine", if (isUserScope(item)) SkColors.Info else SkColors.Warning)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Command: ${truncateSafe(item.command.ifBlank { "—" }, 150)}", color = SkColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Location: ${truncateSafe(item.location.ifBlank { "—" }, 150)}", color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        if (tweak != null) {
                            QuickTweakRow(state, tweak, title = "Disable at sign-in", subtitle = "Removes the autostart entry and keeps the program installed. Revert restores the entry.")
                        } else {
                            Text(
                                "No startup tweak is available for this entry in the current catalog. Manage it from Task Manager startup.",
                                color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Disabling a startup item removes or moves its autostart entry only. The program stays installed and still opens manually. Machine-wide entries need administrator privileges.",
            color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
        )
    }
}
