package com.skeptical.ui.screens

import com.skeptical.ui.components.ChipButton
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.skeptical.models.TweakSource
import com.skeptical.services.PowerPlan
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.winapi.PowerSettingDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PowerPlansScreen(state: AppState) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val plans by produceState<List<PowerPlan>?>(initialValue = null, tick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.powerPlans.listPlans() } catch (_: Throwable) { emptyList() }
        }
    }
    val active = plans?.firstOrNull { it.active }
    val defs by produceState<List<PowerSettingDef>?>(initialValue = null, active?.guid, tick) {
        value = withContext(Dispatchers.IO) {
            try { state.container.powerPlans.activeSettings() } catch (_: Throwable) { emptyList() }
        }
    }
    var switching by remember { mutableStateOf<String?>(null) }

    fun activate(plan: PowerPlan) {
        if (switching != null || plan.active) return
        switching = plan.guid
        scope.launch {
            val r = withContext(Dispatchers.IO) { state.container.powerPlans.setActive(plan.guid) }
            switching = null
            state.toast(r.message, r.detail, if (r.ok) ToastKind.SUCCESS else ToastKind.ERROR)
            tick++
        }
    }

    val powerTweaks = state.filteredTweaks(preset = {
        it.source == TweakSource.POWER || it.source == TweakSource.POWER_HIDDEN
    })

    var tab by remember { mutableStateOf("Overview") }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Power Plans",
            subtitle = "Windows power schemes on this PC, the active plan's exposed settings and the power configuration tweaks in the library.",
            actions = {
                SkButton("Refresh", { tick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Power settings", { SystemActionsService.openPowerSettings() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Classic power options", { SystemActionsService.openUrl("powercfg.cpl") }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton("Overview", tab == "Overview", { tab = "Overview" })
            ChipButton("Tweaks", tab == "Tweaks", { tab = "Tweaks" }, count = powerTweaks.size)
        }
        Spacer(Modifier.height(18.dp))

        if (tab == "Overview") {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Plans
            SkCard(Modifier.weight(1f).fillMaxSize(), padding = PaddingValues(14.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Power schemes", if (active != null) "Active: ${active.name}" else "Reading powercfg /list…")
                    Spacer(Modifier.height(9.dp))
                    val list = plans
                    if (list == null) {
                        Text("Reading power plans…", color = SkColors.TextMuted, fontSize = 12.sp)
                    } else if (list.isEmpty()) {
                        Text("powercfg returned no plans. This can happen in some virtual machines or restricted accounts.", color = SkColors.TextMuted, fontSize = 11.5.sp, lineHeight = 17.sp)
                    } else {
                        list.forEach { plan ->
                            val isActive = plan.active
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(11.dp))
                                    .background(if (isActive) accent.copy(alpha = 0.13f) else SkColors.SurfaceHigh.copy(alpha = 0.5f))
                                    .border(1.dp, if (isActive) accent.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(11.dp))
                                    .clickable(enabled = switching == null && !isActive) { activate(plan) }
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(20.dp).clip(CircleShape).background(if (isActive) accent else Color.Transparent).border(1.5.dp, if (isActive) accent else SkColors.TextMuted, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isActive) Icon(Icons.Rounded.Check, null, tint = Color(0xFF12081F), modifier = Modifier.size(13.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(plan.name, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(plan.guid, color = SkColors.TextMuted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (isActive) Badge("Active", accent)
                                else if (switching == plan.guid) {
                                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(14.dp), color = accent, strokeWidth = 2.dp)
                                } else {
                                    Text("Set active", color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Switching uses 'powercfg /setactive <GUID>' and is verified by reading the active flag back. Power plans only change how Windows balances performance and energy; a plan does not increase peak hardware performance beyond what the firmware allows.", color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }
            // Active settings
            SkCard(Modifier.weight(1.45f).fillMaxSize(), padding = PaddingValues(14.dp)) {
                Column(Modifier.fillMaxSize()) {
                    SectionTitle("Active plan settings", if (defs == null) "Querying powercfg /query SCHEME_CURRENT…" else "${defs?.size ?: 0} settings exposed by this plan", trailing = {
                        SkButton("Refresh", { tick++ }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.GHOST, compact = true)
                    })
                    Spacer(Modifier.height(7.dp))
                    val list = defs
                    if (list == null) {
                        Text("Reading active power settings…", color = SkColors.TextMuted, fontSize = 12.sp)
                    } else if (list.isEmpty()) {
                        Text("No active power settings could be read from powercfg.", color = SkColors.TextMuted, fontSize = 11.5.sp)
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            list.forEach { def ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.5.dp).clip(RoundedCornerShape(8.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.4f)).padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(def.settingName, color = SkColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(def.subgroupName, color = SkColors.TextMuted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Badge("AC ${powerValueLabel(def, def.currentAc)}", accent)
                                    Spacer(Modifier.width(5.dp))
                                    Badge("DC ${powerValueLabel(def, def.currentDc)}", SkColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        } else {
        TweakBrowser(
            state = state,
            tweaks = powerTweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            topContent = { SectionTitle("Power configuration tweaks", "${powerTweaks.size} supported power settings (AC and DC values) matched") },
            emptyTitle = "No power tweaks match",
            emptyMessage = "Clear the search or filters to see the power configuration settings exposed by this PC.",
        )
        }
    }
}
