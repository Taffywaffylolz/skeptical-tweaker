package com.skeptical.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.ui.AppState
import com.skeptical.ui.CompatFilter
import com.skeptical.ui.TweakScope
import com.skeptical.ui.TweakSort
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors

@Composable
fun TweakBrowser(
    state: AppState,
    tweaks: List<Tweak>,
    modifier: Modifier = Modifier,
    showScopeTabs: Boolean = false,
    topContent: (@Composable () -> Unit)? = null,
    emptyTitle: String = "No tweaks match these filters",
    emptyMessage: String = "Try a different search, clear a filter, or switch the scope tab. Dynamic tweaks only exist for hardware, adapters and apps detected on this PC.",
) {
    val accent = LocalAccent.current
    val catalog = state.catalogSnapshot
    Column(modifier) {
        if (topContent != null) {
            topContent()
            Spacer(Modifier.height(18.dp))
        }
        if (showScopeTabs) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val snap = catalog
                val scopeCounts = remember(snap) {
                    mapOf(
                        TweakScope.ALL to (snap?.total ?: 0),
                        TweakScope.RECOMMENDED to (snap?.tweaks?.count { it.recommended } ?: 0),
                    )
                }
                TweakScope.entries.forEach { scope ->
                    val count = when (scope) {
                        TweakScope.ALL -> scopeCounts[TweakScope.ALL] ?: 0
                        TweakScope.RECOMMENDED -> scopeCounts[TweakScope.RECOMMENDED] ?: 0
                        TweakScope.FAVORITES -> state.favoriteIds.size
                        TweakScope.RECENT -> state.recentIds.size
                        TweakScope.APPLIED -> state.appliedRecords.size
                    }
                    ChipButton(scope.label, state.scopeFilter == scope, { state.scopeFilter = scope }, count = count)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Search + sort row
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            SkTextField(
                value = state.query,
                onValueChange = { state.query = it },
                modifier = Modifier.weight(1f),
                placeholder = "Search by name, description, tag, category, source or id…",
                leadingIcon = Icons.Rounded.Search,
                trailingIcon = if (state.query.isNotEmpty()) {
                    {
                        Box(Modifier.padding(end = 8.dp).size(28.dp).clip(RoundedCornerShape(8.dp)).clickableSimple { state.query = "" }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Clear search", tint = SkColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                } else null,
            )
            SkDropdown<TweakSort>(
                label = "Sort",
                selectedText = state.sort.label,
                options = TweakSort.entries.map { it to it.label },
                onSelect = { state.sort = it },
            )
        }
        Spacer(Modifier.height(12.dp))

        // Filter dropdowns (centred; the Reset button sits at the end when filters are active)
        val filtersActive = state.query.isNotBlank() || state.filterCategory != null || state.filterRisk != null || state.filterCompat != CompatFilter.ALL || state.filterSource != null || state.sort != TweakSort.RECOMMENDED
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            SkDropdown<TweakCategory?>(
                label = "Category",
                selectedText = state.filterCategory?.title ?: "All categories",
                options = listOf<Pair<TweakCategory?, String>>(null to "All categories") + TweakCategory.entries.map { it as TweakCategory? to it.title },
                onSelect = { state.filterCategory = it },
            )
            SkDropdown<RiskLevel?>(
                label = "Risk",
                selectedText = state.filterRisk?.let { "${it.label} risk" } ?: "Any risk",
                options = listOf<Pair<RiskLevel?, String>>(null to "Any risk") + RiskLevel.entries.map { it as RiskLevel? to "${it.label} risk" },
                onSelect = { state.filterRisk = it },
            )
            SkDropdown<CompatFilter>(
                label = "Compatibility",
                selectedText = state.filterCompat.label,
                options = CompatFilter.entries.map { it to it.label },
                onSelect = { state.filterCompat = it },
            )
            SkDropdown<TweakSource?>(
                label = "Source",
                selectedText = state.filterSource?.label ?: "All sources",
                options = listOf<Pair<TweakSource?, String>>(null to "All sources") + TweakSource.entries.map { it as TweakSource? to it.label },
                onSelect = { state.filterSource = it },
            )
            }
            if (filtersActive) {
                Spacer(Modifier.width(8.dp))
                SkButton("Reset", { state.clearFilters() }, style = SkButtonStyle.GHOST, compact = true)
            }
        }
        Spacer(Modifier.height(16.dp))

        // Selection bar
        val allShownSelected = tweaks.isNotEmpty() && tweaks.all { it.id in state.selectedIds }
        val anySelected = state.selectedIds.isNotEmpty()
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(if (anySelected) accent.copy(alpha = 0.09f) else SkColors.Surface.copy(alpha = 0.65f))
                .border(1.dp, if (anySelected) accent.copy(alpha = 0.3f) else SkColors.Border, RoundedCornerShape(11.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkCheckbox(allShownSelected, { checked ->
                if (checked) state.selectOnly(tweaks) else state.clearSelection()
            }, enabled = tweaks.isNotEmpty() && !state.batchRunning)
            Spacer(Modifier.width(8.dp))
            Text(
                "Select shown (${tweaks.size})",
                color = SkColors.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickableSimple(enabled = tweaks.isNotEmpty() && !state.batchRunning) {
                    if (allShownSelected) state.clearSelection() else state.selectOnly(tweaks)
                },
            )
            if (anySelected) {
                Spacer(Modifier.width(12.dp))
                Text("${state.selectedIds.size} selected", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${tweaks.size} tweak${if (tweaks.size == 1) "" else "s"}" + (catalog?.let { " of ${it.total}" } ?: ""),
                color = SkColors.TextMuted,
                fontSize = 11.sp,
            )
            if (anySelected) {
                Spacer(Modifier.width(10.dp))
                SkButton("Apply selected", { state.applySelected() }, icon = Icons.Rounded.PlayArrow, style = SkButtonStyle.PRIMARY, compact = true, enabled = !state.batchRunning)
                Spacer(Modifier.width(6.dp))
                SkButton("Revert selected", { state.revertSelected() }, icon = Icons.Rounded.Undo, style = SkButtonStyle.SECONDARY, compact = true, enabled = !state.batchRunning)
                Spacer(Modifier.width(6.dp))
                SkButton("Clear", { state.clearSelection() }, style = SkButtonStyle.GHOST, compact = true, enabled = !state.batchRunning)
            }
        }
        Spacer(Modifier.height(14.dp))

        if (tweaks.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                EmptyState(
                    icon = Icons.Rounded.Tune,
                    title = if (state.catalogLoading) "Building the tweak library…" else emptyTitle,
                    message = if (state.catalogLoading) "Skeptical is discovering services, tasks, event logs, network adapters and power settings on this PC." else emptyMessage,
                    action = if (!state.catalogLoading && (state.query.isNotBlank() || state.filterCategory != null || state.filterRisk != null || state.filterCompat != CompatFilter.ALL || state.filterSource != null) || state.scopeFilter != TweakScope.ALL) {
                        { SkButton("Clear filters & scope", {
                            state.scopeFilter = TweakScope.ALL
                            state.clearFilters()
                        }, style = SkButtonStyle.SECONDARY) }
                    } else null,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 300.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                items(tweaks, key = { it.id }) { tweak ->
                    TweakCard(state, tweak)
                }
            }
        }
    }
}

/** Small clickable helper for lightweight text/icon actions. */
fun Modifier.clickableSimple(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.clickable(enabled = enabled, onClick = onClick)
