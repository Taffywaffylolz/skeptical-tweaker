package com.skeptical.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.services.InstalledProgram
import com.skeptical.services.RemovalTarget
import com.skeptical.services.SafetyAdvisor
import com.skeptical.services.SafetyAssessment
import com.skeptical.services.SafetyRating
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.ChipButton
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SafetyBadge
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkDropdown
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.safetyColor
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe

private const val TAB_PROGRAMS = "Programs"
private const val TAB_PACKAGES = "App packages"
private const val TAB_FEATURES = "Windows features"
private const val TAB_CAPABILITIES = "Capabilities"

@Composable
fun ApplicationsScreen(state: AppState) {
    val accent = LocalAccent.current
    val snap = state.catalogSnapshot
    val removed = state.forceDeletedIds
    val packages = remember(snap) { snap?.discovery?.appx ?: emptyList() }
    val features = remember(snap) {
        snap?.discovery?.features.orEmpty()
            .filter { it.installState == 1 || it.installState == 2 }
            .distinctBy { it.name.lowercase() }
    }
    val capabilities = remember(snap) {
        snap?.discovery?.capabilities.orEmpty()
            .filter { it.state.contains("Installed", true) || it.state.contains("Pending", true) }
            .distinctBy { it.name.lowercase() }
    }
    val programs = state.installedPrograms

    var tab by remember { mutableStateOf(TAB_PROGRAMS) }
    var query by remember { mutableStateOf("") }
    var safetyFilter by remember { mutableStateOf<SafetyRating?>(null) }
    LaunchedEffect(Unit) { state.refreshPrograms() }
    LaunchedEffect(tab) {
        query = ""
        safetyFilter = null
    }

    val q = query.trim().lowercase()
    val programRows = remember(programs, q, removed, safetyFilter) {
        (programs ?: emptyList()).filter { p ->
            p.id !in removed &&
                (safetyFilter == null || SafetyAdvisor.programSafety(p).rating == safetyFilter) &&
                (q.isEmpty() || p.displayName.lowercase().contains(q) || p.publisher.lowercase().contains(q) ||
                    p.installLocation.lowercase().contains(q) || p.version.lowercase().contains(q))
        }
    }
    val packageRows = remember(packages, q, removed, safetyFilter) {
        packages.filter { p ->
            val id = RemovalTarget.AppPackage(p.name, p.packageFullName).id
            id !in removed &&
                (safetyFilter == null || SafetyAdvisor.appxSafety(p).rating == safetyFilter) &&
                (q.isEmpty() || p.name.lowercase().contains(q) || p.packageFullName.lowercase().contains(q) || p.installLocation.lowercase().contains(q))
        }
    }
    val featureRows = remember(features, q, removed, safetyFilter) {
        features.filter { f ->
            RemovalTarget.Feature(f.name).id !in removed &&
                (safetyFilter == null || SafetyAdvisor.featureSafety(f).rating == safetyFilter) &&
                (q.isEmpty() || f.name.lowercase().contains(q))
        }
    }
    val capabilityRows = remember(capabilities, q, removed, safetyFilter) {
        capabilities.filter { c ->
            RemovalTarget.Capability(c.name).id !in removed &&
                (safetyFilter == null || SafetyAdvisor.capabilitySafety(c).rating == safetyFilter) &&
                (q.isEmpty() || c.name.lowercase().contains(q))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Applications",
            subtitle = "Delete installed programs, app packages, Windows features and capabilities one at a time. Each row shows if it is safe to remove. Force delete removes only the item you choose and cannot be undone.",
            actions = {
                SkButton("Installed apps settings", {
                    val r = SystemActionsService.openInstalledApps()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Optional features", {
                    val r = SystemActionsService.openOptionalFeatures()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Reload", {
                    state.reloadCatalog()
                    state.refreshPrograms(force = true)
                }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogLoading || state.programsLoading)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("INSTALLED PROGRAMS", programs?.size?.toString() ?: "…", Modifier.weight(1f), sub = "Classic Apps & features entries", icon = Icons.Rounded.Apps, iconColor = accent)
            StatTile("APP PACKAGES", packages.size.toString(), Modifier.weight(1f), sub = "Store / UWP packages for this user", icon = Icons.Rounded.Apps, iconColor = SkColors.Info)
            StatTile("WINDOWS FEATURES", features.size.toString(), Modifier.weight(1f), sub = "Optional features present on this PC", icon = Icons.Rounded.Apps, iconColor = SkColors.Warning)
            StatTile("CAPABILITIES", capabilities.size.toString(), Modifier.weight(1f), sub = "Installed Windows capabilities", icon = Icons.Rounded.Apps, iconColor = SkColors.Success)
        }
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ChipButton(TAB_PROGRAMS, tab == TAB_PROGRAMS, { tab = TAB_PROGRAMS }, count = programs?.size)
            ChipButton(TAB_PACKAGES, tab == TAB_PACKAGES, { tab = TAB_PACKAGES }, count = packageRows.size)
            ChipButton(TAB_FEATURES, tab == TAB_FEATURES, { tab = TAB_FEATURES }, count = featureRows.size)
            ChipButton(TAB_CAPABILITIES, tab == TAB_CAPABILITIES, { tab = TAB_CAPABILITIES }, count = capabilityRows.size)
            Spacer(Modifier.weight(1f))
            SkButton("Debloat", {
                state.navigate(AppPage.DEBLOAT)
            }, icon = Icons.Rounded.DeleteSweep, style = SkButtonStyle.GHOST, compact = true)
            SkButton("Reversible app tweaks", {
                state.navigate(AppPage.TWEAKS)
                state.applyPreset(null, null)
            }, style = SkButtonStyle.GHOST, compact = true)
        }
        Spacer(Modifier.height(10.dp))

        SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(18.dp)) {
            Column(Modifier.fillMaxSize()) {
                val searchHint = when (tab) {
                    TAB_PROGRAMS -> "Search program name, publisher, version or folder…"
                    TAB_PACKAGES -> "Search package name, full name or location…"
                    TAB_FEATURES -> "Search Windows feature name…"
                    else -> "Search Windows capability name…"
                }
                val countText = when (tab) {
                    TAB_PROGRAMS -> "${programRows.size} of ${programs?.size ?: 0} programs"
                    TAB_PACKAGES -> "${packageRows.size} of ${packages.size} packages"
                    TAB_FEATURES -> "${featureRows.size} of ${features.size} features"
                    else -> "${capabilityRows.size} of ${capabilities.size} capabilities"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SkTextField(query, { query = it }, Modifier.weight(1f), placeholder = searchHint, leadingIcon = Icons.Rounded.Search)
                    SkDropdown<SafetyRating?>(
                        label = "Safety",
                        selectedText = safetyFilter?.label ?: "Any safety",
                        options = listOf<Pair<SafetyRating?, String>>(null to "Any safety") + SafetyRating.entries.map { it as SafetyRating? to it.label },
                        onSelect = { safetyFilter = it },
                    )
                    Badge(countText, accent)
                }
                Spacer(Modifier.height(10.dp))

                when (tab) {
                    TAB_PROGRAMS -> {
                        when {
                            programs == null -> LoadingRow("Reading installed programs from the Windows uninstall registry…")
                            programRows.isEmpty() -> EmptyState(
                                icon = Icons.Rounded.Apps,
                                title = if (programs.isEmpty()) "No installed programs were found" else "No programs match this search",
                                message = if (programs.isEmpty()) "Windows returned no uninstall entries. Try Reload." else "Clear the search text to see all installed programs.",
                            )
                            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                                items(programRows, key = { it.id }) { p -> ProgramRow(state, p) }
                            }
                        }
                    }
                    TAB_PACKAGES -> {
                        when {
                            snap == null -> LoadingRow("Reading Windows app packages…")
                            packageRows.isEmpty() -> EmptyState(
                                icon = Icons.Rounded.Apps,
                                title = if (packages.isEmpty()) "No app packages were reported" else "No packages match this search",
                                message = "Clear the search text or press Reload to scan again.",
                            )
                            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                                items(packageRows, key = { it.packageFullName.ifBlank { it.name } }) { p ->
                                    RemovalRow(
                                        state = state,
                                        target = RemovalTarget.AppPackage(p.name, p.packageFullName),
                                        safety = SafetyAdvisor.appxSafety(p),
                                        subtitle = truncateSafe(p.packageFullName.ifBlank { p.packageFamilyName }, 140),
                                        extra = p.installLocation.takeIf { it.isNotBlank() }?.let { "Location: ${truncateSafe(it, 130)}" },
                                        badge = if (p.isFramework) "Framework" to SkColors.Info else null,
                                    )
                                }
                            }
                        }
                    }
                    TAB_FEATURES -> {
                        when {
                            snap == null -> LoadingRow("Reading Windows optional features…")
                            featureRows.isEmpty() -> EmptyState(
                                icon = Icons.Rounded.Apps,
                                title = "No features match this search",
                                message = "Clear the search text to see all enabled and disabled Windows features.",
                            )
                            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                                items(featureRows, key = { it.name.lowercase() }) { f ->
                                    val enabled = f.installState == 1
                                    RemovalRow(
                                        state = state,
                                        target = RemovalTarget.Feature(f.name),
                                        safety = SafetyAdvisor.featureSafety(f),
                                        subtitle = if (enabled) "Optional Windows feature — currently enabled" else "Optional Windows feature — currently disabled",
                                        extra = "Removed with DISM (Disable-WindowsOptionalFeature -Remove). A restart may be needed.",
                                        badge = if (enabled) "Enabled" to SkColors.Success else "Disabled" to SkColors.TextMuted,
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        when {
                            snap == null -> LoadingRow("Reading Windows capabilities…")
                            capabilityRows.isEmpty() -> EmptyState(
                                icon = Icons.Rounded.Apps,
                                title = when {
                                    query.isNotBlank() -> "No installed capabilities match this search"
                                    !state.isAdmin -> "Administrator rights are needed to list capabilities"
                                    else -> "No installed capabilities were reported"
                                },
                                message = when {
                                    query.isNotBlank() -> "Clear the search text to see all installed Windows capabilities."
                                    !state.isAdmin -> "Windows only lists optional capabilities to administrator processes. Click Run as administrator in the top bar, then Reload."
                                    else -> "Windows reports no installed optional capabilities on this PC."
                                },
                            )
                            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                                items(capabilityRows, key = { it.name.lowercase() }) { c ->
                                    RemovalRow(
                                        state = state,
                                        target = RemovalTarget.Capability(c.name),
                                        safety = SafetyAdvisor.capabilitySafety(c),
                                        subtitle = c.name,
                                        extra = "Removed with DISM (Remove-WindowsCapability). State: ${c.state}",
                                        badge = "Installed" to SkColors.Info,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgramRow(state: AppState, p: InstalledProgram) {
    val info = listOf(
        p.publisher.takeIf { it.isNotBlank() },
        p.version.takeIf { it.isNotBlank() }?.let { "v$it" },
        p.sizeBytes.takeIf { it > 0L }?.let { Format.bytes(it, 0) },
    ).filterNotNull().joinToString(" · ").ifBlank { "No publisher or version information" }
    val extra = if (p.installLocation.isNotBlank()) "Location: ${truncateSafe(p.installLocation, 130)}"
    else "Uninstall entry: ${truncateSafe(p.registryKey, 120)}"
    RemovalRow(
        state = state,
        target = RemovalTarget.Program(p),
        safety = SafetyAdvisor.programSafety(p),
        subtitle = info,
        extra = extra,
        badge = if (p.msiProductCode != null) "MSI" to SkColors.Info else "Uninstaller" to SkColors.TextMuted,
    )
}

@Composable
private fun RemovalRow(
    state: AppState,
    target: RemovalTarget,
    safety: SafetyAssessment,
    subtitle: String,
    extra: String? = null,
    badge: Pair<String, Color>? = null,
) {
    val busy = state.forceDeleting[target.id] == true
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(SkColors.SurfaceHigh.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(target.title, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = SkColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!extra.isNullOrBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(extra, color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(2.dp))
                Text(safety.reason, color = safetyColor(safety.rating).copy(alpha = 0.9f), fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (badge != null) {
                Spacer(Modifier.width(8.dp))
                Badge(badge.first, badge.second)
            }
            Spacer(Modifier.width(8.dp))
            SafetyBadge(safety)
            Spacer(Modifier.width(8.dp))
            SkButton(
                text = "Force delete",
                onClick = { state.requestForceDelete(target) },
                icon = Icons.Rounded.DeleteForever,
                style = SkButtonStyle.DANGER,
                compact = true,
                loading = busy,
                enabled = !busy && !state.batchRunning,
            )
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(17.dp), color = LocalAccent.current, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, color = SkColors.TextSecondary, fontSize = 12.5.sp)
    }
}
