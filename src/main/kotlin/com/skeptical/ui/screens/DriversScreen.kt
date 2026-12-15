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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.DriverDetail
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkDropdown
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors

@Composable
fun DriversScreen(state: AppState) {
    val accent = LocalAccent.current
    var refreshTick by remember { mutableStateOf(0) }
    val drivers by produceState<List<DriverDetail>?>(initialValue = null, refreshTick) {
        value = withContextRefresh(state, refreshTick > 0 || value == null)
    }
    var query by remember { mutableStateOf("") }
    var classFilter by remember { mutableStateOf<String?>(null) }
    val all = drivers ?: emptyList()
    val classes = remember(drivers) { all.map { it.className }.filter { it.isNotBlank() }.distinct().sorted() }
    val filtered = remember(all, query, classFilter) {
        val q = query.trim().lowercase()
        all.filter { d ->
            (classFilter == null || d.className == classFilter) &&
                (q.isEmpty() || d.originalName.lowercase().contains(q) || d.provider.lowercase().contains(q) || d.version.lowercase().contains(q) || d.className.lowercase().contains(q) || d.signer.lowercase().contains(q))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        PageHeader(
            title = "Drivers",
            subtitle = "Signed drivers installed on this PC, read from Win32_PnPSignedDriver. Skeptical lists drivers and never downloads or replaces binaries.",
            actions = {
                SkButton("Device Manager", { SystemActionsService.openDeviceManager() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Windows Update", { SystemActionsService.openWindowsUpdate() }, icon = Icons.Rounded.SystemUpdate, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Refresh", {
                    refreshTick++
                }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(14.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(15.dp)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SkTextField(query, { query = it }, Modifier.weight(1f), placeholder = "Search device, provider, class, version or signer…", leadingIcon = Icons.Rounded.Search)
                    SkDropdown<String?>(
                        label = "Class",
                        selectedText = classFilter ?: "All classes",
                        options = listOf<Pair<String?, String>>(null to "All classes") + classes.map { it as String? to it },
                        onSelect = { classFilter = it },
                    )
                    Badge("${filtered.size} of ${all.size} drivers", accent)
                }
                Spacer(Modifier.height(11.dp))
                if (drivers == null) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(17.dp), color = accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Enumerating signed drivers with PowerShell…", color = SkColors.TextSecondary, fontSize = 12.5.sp)
                    }
                } else if (filtered.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.SettingsEthernet,
                        title = if (all.isEmpty()) "No drivers were reported" else "No drivers match",
                        message = if (all.isEmpty()) "Windows did not return driver data. Try Refresh or open Device Manager." else "Clear the search text or choose 'All classes'.",
                    )
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text("DEVICE", color = SkColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp, modifier = Modifier.weight(1.5f))
                        Text("CLASS", color = SkColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp, modifier = Modifier.width(120.dp))
                        Text("PROVIDER", color = SkColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp, modifier = Modifier.width(150.dp))
                        Text("VERSION", color = SkColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp, modifier = Modifier.width(150.dp))
                        Text("DATE", color = SkColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp, modifier = Modifier.width(92.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(SkColors.Border))
                    LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp)) {
                        items(filtered) { d ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 1.5.dp).clip(RoundedCornerShape(7.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.42f)).padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1.5f)) {
                                    Text(d.originalName.ifBlank { d.publishedName }, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (d.signer.isNotBlank()) Text("Signed by ${d.signer}", color = SkColors.TextMuted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(d.className, color = SkColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(120.dp))
                                Text(d.provider, color = SkColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.dp))
                                Text(d.version, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.dp))
                                Text(d.date, color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, modifier = Modifier.width(92.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Driver updates come from Windows Update, Windows Update optional updates or your PC/device vendor. A newer driver version is not always faster or more stable; check vendor release notes before installing one.",
            color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
        )
    }
}

private suspend fun withContextRefresh(state: AppState, refresh: Boolean): List<DriverDetail> {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try { state.container.systemInfo.drivers(refresh = refresh) } catch (_: Throwable) { emptyList() }
    }
}
