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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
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
import com.skeptical.models.AppxInfo
import com.skeptical.models.AppxSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakSource
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.ChipButton
import com.skeptical.ui.components.EmptyState
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.QuickTweakRow
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.StatTile
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.truncateSafe

@Composable
fun ApplicationsScreen(state: AppState) {
    val accent = LocalAccent.current
    val snap = state.catalogSnapshot
    val packages = snap?.discovery?.appx ?: emptyList()
    var tab by remember { mutableStateOf("Installed apps") }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }

    val tweakByPackage = remember(snap) {
        val map = HashMap<String, Tweak>()
        snap?.tweaks?.forEach { t ->
            if (t.source == TweakSource.APPX && t.spec is AppxSpec) {
                map[(t.spec as AppxSpec).packageName.lowercase()] = t
            }
        }
        map
    }
    val appxTweaks = remember(snap) { snap?.tweaks?.filter { it.source == TweakSource.APPX } ?: emptyList() }
    val removedApplied = appxTweaks.filter { state.appliedRecords.containsKey(it.id) }
    val installedNames = remember(packages) { packages.map { it.name.lowercase() }.toSet() }
    val installedRemoved = removedApplied.filter { (it.spec as AppxSpec).packageName.lowercase() !in installedNames }

    val filtered = remember(packages, query, filter) {
        val q = query.trim().lowercase()
        packages.filter { p ->
            val tweak = tweakByPackage[p.name.lowercase()]
            val filterOk = when (filter) {
                "Removable" -> tweak != null
                "Protected" -> tweak == null
                "Frameworks" -> p.isFramework
                else -> true
            }
            val textOk = q.isEmpty() || p.name.lowercase().contains(q) || p.packageFullName.lowercase().contains(q) || p.installLocation.lowercase().contains(q)
            filterOk && textOk
        }
    }
    val removableCount = packages.count { tweakByPackage.containsKey(it.name.lowercase()) }
    val appsTweaks = state.filteredTweaks(preset = { it.source == TweakSource.FEATURE || it.source == TweakSource.CAPABILITY || it.source == TweakSource.APPX })

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        PageHeader(
            title = "Applications",
            subtitle = "Installed app packages, optional Windows features and capabilities from this PC. Removing a package is per-user and reversible.",
            actions = {
                SkButton("Installed apps settings", {
                    val r = SystemActionsService.openInstalledApps()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Optional features", {
                    val r = SystemActionsService.openOptionalFeatures()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Reload library", { state.reloadCatalog() }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogLoading)
            },
        )
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("APP PACKAGES", packages.size.toString(), Modifier.weight(1f), sub = "Installed packages discovered by Windows", icon = Icons.Rounded.Apps, iconColor = accent)
            StatTile("REMOVABLE IN LIBRARY", removableCount.toString(), Modifier.weight(1f), sub = "Packages with a safe remove tweak", icon = Icons.Rounded.Apps, iconColor = SkColors.Info)
            StatTile("REMOVED BY SKEPTICAL", removedApplied.size.toString(), Modifier.weight(1f), sub = "${installedRemoved.size} no longer installed", icon = Icons.Rounded.Apps, iconColor = SkColors.Success)
            StatTile("FEATURES & CAPABILITIES", appsTweaks.count { it.source != TweakSource.APPX }.toString(), Modifier.weight(1f), sub = "DISM entries in the library", icon = Icons.Rounded.Apps, iconColor = SkColors.Warning)
        }
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            ChipButton("Installed apps", tab == "Installed apps", { tab = "Installed apps" }, count = packages.size)
            ChipButton("Features & capabilities", tab == "Features & capabilities", { tab = "Features & capabilities" }, count = appsTweaks.count { it.source != TweakSource.APPX })
            Spacer(Modifier.weight(1f))
            if (tab == "Features & capabilities") {
                SkButton("Browse all app tweaks", {
                    state.navigate(AppPage.TWEAKS)
                    state.applyPreset(null, null)
                }, style = SkButtonStyle.GHOST, compact = true)
            }
        }
        Spacer(Modifier.height(10.dp))

        if (tab == "Features & capabilities") {
            TweakBrowser(
                state = state,
                tweaks = appsTweaks,
                modifier = Modifier.fillMaxWidth().weight(1f),
                topContent = { SectionTitle("Windows features, capabilities and app tweaks", "${appsTweaks.size} entries matched. Optional features and capabilities use DISM and need administrator privileges; protected core features are blocked.") },
                emptyTitle = "No app or feature tweaks match",
                emptyMessage = "Clear the search or filters to see Windows features, capabilities and app packages.",
            )
        } else {
            if (installedRemoved.isNotEmpty()) {
                SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
                    Column {
                        Text("Removed packages not currently installed", color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        installedRemoved.forEach { t -> QuickTweakRow(state, t, title = t.name, subtitle = "Revert re-registers the package from its saved install location.") }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkTextField(query, { query = it }, Modifier.weight(1f), placeholder = "Search package name, full name or install location…", leadingIcon = Icons.Rounded.Search)
                ChipButton("All", filter == "All", { filter = "All" }, count = packages.size)
                ChipButton("Removable", filter == "Removable", { filter = "Removable" }, count = removableCount)
                ChipButton("Protected", filter == "Protected", { filter = "Protected" }, count = packages.size - removableCount)
                ChipButton("Frameworks", filter == "Frameworks", { filter = "Frameworks" }, count = packages.count { it.isFramework })
            }
            Spacer(Modifier.height(10.dp))

            if (snap == null) {
                SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(17.dp), color = accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Enumerating installed app packages…", color = SkColors.TextSecondary, fontSize = 12.5.sp)
                    }
                }
            } else if (filtered.isEmpty()) {
                SkCard(Modifier.fillMaxWidth().weight(1f), padding = PaddingValues(18.dp)) {
                    EmptyState(
                        icon = Icons.Rounded.Apps,
                        title = if (packages.isEmpty()) "No app packages were reported" else "No packages match these filters",
                        message = if (packages.isEmpty()) "Windows did not return app packages. Reload the library and try again." else "Clear the search text or choose another filter.",
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                    items(filtered, key = { it.packageFullName.ifBlank { it.name } }) { pkg ->
                        AppPackageRow(state, pkg, tweakByPackage[pkg.name.lowercase()])
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPackageRow(state: AppState, pkg: AppxInfo, tweak: Tweak?) {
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
                Text(pkg.name, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(truncateSafe(pkg.packageFullName.ifBlank { pkg.packageFamilyName }, 110), color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (pkg.isFramework) {
                Badge("Framework", SkColors.Info)
                Spacer(Modifier.width(6.dp))
            }
            if (tweak != null) Badge("Removable", SkColors.Warning) else Badge("Protected / system", SkColors.TextMuted)
        }
        if (pkg.installLocation.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text("Location: ${truncateSafe(pkg.installLocation, 140)}", color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        if (tweak != null) {
            QuickTweakRow(
                state, tweak,
                title = "Remove package (current user)",
                subtitle = "Uses Remove-AppxPackage. Revert re-registers the package from its install location.",
            )
        } else {
            Text(
                if (pkg.isFramework) "Framework package: needed by other apps and never offered for removal."
                else "Protected or system package: not removed by Skeptical.",
                color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp,
            )
        }
    }
}
