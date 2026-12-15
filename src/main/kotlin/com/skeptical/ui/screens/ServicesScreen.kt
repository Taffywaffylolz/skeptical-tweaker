package com.skeptical.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.ServiceSpec
import com.skeptical.models.TweakSource
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.QuickTweakRow
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkDropdown
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.truncateSafe

private val serviceModes = listOf("All", "Automatic", "Manual", "Disabled")
private val serviceStates = listOf("All", "Running", "Stopped")

@Composable
fun ServicesScreen(state: AppState) {
    val accent = LocalAccent.current
    val snap = state.catalogSnapshot
    val services = snap?.discovery?.services ?: emptyList()
    var query by remember { mutableStateOf("") }
    var modeFilter by remember { mutableStateOf("All") }
    var stateFilter by remember { mutableStateOf("All") }
    var expanded by remember { mutableStateOf<String?>(null) }

    val tweaksByService = remember(snap) {
        snap?.tweaks
            ?.filter { it.source == TweakSource.SERVICE && it.spec is ServiceSpec }
            ?.groupBy { (it.spec as ServiceSpec).serviceName.lowercase() }
            ?: emptyMap()
    }
    val filtered = remember(services, query, modeFilter, stateFilter) {
        val q = query.trim().lowercase()
        services.filter { s ->
            val modeOk = when (modeFilter) {
                "All" -> true
                "Automatic" -> s.startMode.startsWith("Auto", true)
                else -> s.startMode.equals(modeFilter, true)
            }
            val stateOk = when (stateFilter) {
                "All" -> true
                "Running" -> s.state.equals("Running", true)
                else -> !s.state.equals("Running", true)
            }
            val textOk = q.isEmpty() || s.name.lowercase().contains(q) || s.displayName.lowercase().contains(q) || s.pathName.lowercase().contains(q)
            modeOk && stateOk && textOk
        }
    }
    val running = services.count { it.state.equals("Running", true) }
    val automatic = services.count { it.startMode.startsWith("Auto", true) }
    val disabled = services.count { it.startMode.equals("Disabled", true) }
    val appliedHere = tweaksByService.values.flatten().count { state.appliedRecords.containsKey(it.id) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        PageHeader(
            title = "Services",
            subtitle = "Windows services discovered on this PC. Expand a service to apply or revert its Skeptical service tweaks.",
            actions = {
                SkButton("services.msc", {
                    val r = SystemActionsService.openServices()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Reload library", { state.reloadCatalog() }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogLoading)
            },
        )
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("SERVICES DISCOVERED", services.size.toString(), Modifier.weight(1f), sub = "Read from Windows service control manager", icon = Icons.Rounded.Build, iconColor = accent)
            StatTile("RUNNING NOW", running.toString(), Modifier.weight(1f), sub = "Current state is Running", icon = Icons.Rounded.Build, iconColor = SkColors.Success)
            StatTile("AUTOMATIC START", automatic.toString(), Modifier.weight(1f), sub = "$disabled disabled by Windows settings", icon = Icons.Rounded.Build, iconColor = SkColors.Warning)
            StatTile("APPLIED BY SKEPTICAL", appliedHere.toString(), Modifier.weight(1f), sub = "Service tweaks with an active backup", icon = Icons.Rounded.Build, iconColor = SkColors.Info)
        }
        Spacer(Modifier.height(12.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(15.dp)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SkTextField(
                        query, { query = it }, Modifier.weight(1f),
                        placeholder = "Search service name, display name or path…",
                        leadingIcon = Icons.Rounded.Search,
                    )
                    SkDropdown<String>("Start", modeFilter, serviceModes.map { it to it }, { modeFilter = it })
                    SkDropdown<String>("State", stateFilter, serviceStates.map { it to it }, { stateFilter = it })
                    Badge("${filtered.size} of ${services.size}", accent)
                }
                Spacer(Modifier.height(10.dp))
                when {
                    snap == null -> Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(17.dp), color = accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Discovering Windows services on this PC…", color = SkColors.TextSecondary, fontSize = 12.5.sp)
                    }
                    filtered.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                        EmptyState(
                            icon = Icons.Rounded.Build,
                            title = if (services.isEmpty()) "No services were reported" else "No services match these filters",
                            message = if (services.isEmpty()) "Windows did not return service data. Reload the library or open services.msc." else "Clear the search text or switch the Start and State filters.",
                        )
                    }
                    else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                        items(filtered, key = { it.name }) { svc ->
                            val related = tweaksByService[svc.name.lowercase()].orEmpty()
                            val open = expanded == svc.name
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(SkColors.SurfaceHigh.copy(alpha = 0.45f)),
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { expanded = if (open) null else svc.name }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = SkColors.TextMuted, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(svc.displayName.ifBlank { svc.name }, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${svc.name} • ${svc.startMode.ifBlank { "Unknown" }}", color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (related.isNotEmpty()) {
                                        Badge("${related.size} tweak${if (related.size == 1) "" else "s"}", accent)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Badge(if (svc.state.isBlank()) "Unknown" else svc.state, if (svc.state.equals("Running", true)) SkColors.Success else SkColors.TextMuted)
                                }
                                if (open) {
                                    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
                                        if (svc.pathName.isNotBlank()) {
                                            Text(truncateSafe(svc.pathName, 150), color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                                            Spacer(Modifier.height(6.dp))
                                        }
                                        if (related.isEmpty()) {
                                            Text(
                                                "No Skeptical service tweaks exist for this service. Core and protected Windows services are never offered for disabling.",
                                                color = SkColors.TextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
                                            )
                                        } else {
                                            related.forEach { t -> QuickTweakRow(state, t, title = t.name, subtitle = t.description) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Service changes require administrator privileges and are applied with the Windows service control manager. Protected core services (Defender, security, core system services) are never offered for disabling. Revert restores the startup type captured before applying; services are never deleted.",
            color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
        )
    }
}
