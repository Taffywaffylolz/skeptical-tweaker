package com.skeptical.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.skeptical.ui.AppIcon
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkIconButton
import com.skeptical.ui.components.SkSearchField
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.PillShape
import com.skeptical.ui.theme.SkColors
import com.skeptical.ui.theme.SmallShape
import com.skeptical.winapi.AdminUtils
import kotlin.math.roundToInt

@Composable
fun FrameWindowScope.TitleBar(state: AppState, windowState: WindowState, onExit: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(Color(0xFF08060D))
            .padding(start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val drag = remember { DragState() }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(window, windowState.placement) {
                        detectDragGestures(
                            onDragStart = {
                                val start = window.location
                                drag.originX = start.x
                                drag.originY = start.y
                                drag.offsetX = 0f
                                drag.offsetY = 0f
                                drag.active = windowState.placement != WindowPlacement.Maximized
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (!drag.active) return@detectDragGestures
                                drag.offsetX += dragAmount.x
                                drag.offsetY += dragAmount.y
                                window.location = java.awt.Point(
                                    drag.originX + drag.offsetX.roundToInt(),
                                    drag.originY + drag.offsetY.roundToInt(),
                                )
                            },
                            onDragEnd = { drag.active = false },
                            onDragCancel = { drag.active = false },
                        )
                    }
                    .pointerInput(windowState.placement) {
                        detectTapGestures(
                            onDoubleTap = {
                                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                            },
                        )
                    }
            ) {
                Row(Modifier.fillMaxSize().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(AppIcon.painter, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Skeptical", color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp)
                    Spacer(Modifier.width(7.dp))
                    Text("PC Tweaker", color = SkColors.TextMuted, fontSize = 10.5.sp)
                    if (state.user != null) {
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.size(3.dp).clip(CircleShape).background(SkColors.TextMuted.copy(alpha = 0.6f)))
                        Spacer(Modifier.width(10.dp))
                        Text(state.page.title, color = SkColors.TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        WindowControl(Icons.Rounded.Minimize, "Minimize", onClick = { windowState.isMinimized = true })
        WindowControl(
            if (windowState.placement == WindowPlacement.Maximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
            if (windowState.placement == WindowPlacement.Maximized) "Restore" else "Maximize",
            onClick = {
                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
            },
        )
        WindowControl(Icons.Rounded.Close, "Close", danger = true, onClick = onExit)
        Spacer(Modifier.width(6.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(SkColors.Border.copy(alpha = 0.8f)))
}

/** Holds drag origin/offset for moving the undecorated window with the mouse. */
private class DragState {
    var active = false
    var originX = 0
    var originY = 0
    var offsetX = 0f
    var offsetY = 0f
}

@Composable
private fun WindowControl(icon: ImageVector, description: String, danger: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val accent = LocalAccent.current
    val bg by animateColorAsState(
        when {
            !hovered -> Color.Transparent
            danger -> Color(0xFFE5484D)
            else -> accent.copy(alpha = 0.18f)
        },
        animationSpec = tween(140),
        label = "winControlBg",
    )
    val fg by animateColorAsState(
        when {
            hovered && danger -> Color.White
            hovered -> SkColors.TextPrimary
            else -> SkColors.TextSecondary
        },
        animationSpec = tween(140),
        label = "winControlFg",
    )
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, animationSpec = tween(80), label = "winControlScale")
    Box(
        Modifier.width(40.dp).fillMaxHeight().padding(vertical = 5.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 26.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin.Center
                }
                .clip(RoundedCornerShape(8.dp))
                .background(bg)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = fg, modifier = Modifier.size(if (icon == Icons.Rounded.Close) 14.dp else 13.dp))
        }
    }
}

@Composable
fun Sidebar(state: AppState) {
    val accent = LocalAccent.current
    val scroll = rememberScrollState()
    Row(Modifier.width(204.dp).fillMaxHeight().background(SkColors.Sidebar)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll).padding(horizontal = 10.dp, vertical = 8.dp)) {
            val groups = remember { listOf("Overview", "Optimize", "Hardware", "System", "Safety") }
            groups.forEach { group ->
                val pages = AppPage.entries.filter { it.group == group }
                Text(
                    group.uppercase(),
                    color = SkColors.TextMuted.copy(alpha = 0.8f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    modifier = Modifier.padding(start = 9.dp, top = if (group == "Overview") 2.dp else 10.dp, bottom = 4.dp),
                )
                pages.forEach { p -> NavItem(p, state.page == p, accent) { state.navigate(p) } }
            }
            Spacer(Modifier.height(14.dp))
            val catalog = state.catalogSnapshot
            if (catalog != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.07f))
                        .border(1.dp, accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                ) {
                    Column {
                        Text("LIBRARY LOADED", color = accent.copy(alpha = 0.8f), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("${catalog.total} tweaks • ${state.appliedRecords.size} applied", color = SkColors.TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(SkColors.Border.copy(alpha = 0.8f)))
    }
}

@Composable
private fun NavItem(page: AppPage, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(
        when {
            selected -> accent.copy(alpha = 0.15f)
            hovered -> SkColors.SurfaceHover.copy(alpha = 0.7f)
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "navBg",
    )
    val iconTint by animateColorAsState(
        if (selected) accent else if (hovered) SkColors.TextSecondary else SkColors.TextMuted,
        animationSpec = tween(160),
        label = "navIcon",
    )
    val iconScale by animateFloatAsState(if (hovered && !selected) 1.12f else 1f, animationSpec = tween(130), label = "navIconScale")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Box(Modifier.width(3.dp).height(14.dp).clip(PillShape).background(accent))
            Spacer(Modifier.width(6.dp))
        } else {
            Spacer(Modifier.width(9.dp))
        }
        Icon(
            page.icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp).graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
                transformOrigin = TransformOrigin.Center
            },
        )
        Spacer(Modifier.width(9.dp))
        Text(
            page.title,
            color = if (selected) SkColors.TextPrimary else if (hovered) SkColors.TextPrimary.copy(alpha = 0.9f) else SkColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SidebarFooter(state: AppState) {
    // User card is rendered at the bottom of the sidebar column from MainShell.
}

@Composable
fun TopBar(state: AppState) {
    val accent = LocalAccent.current
    var search by remember { mutableStateOf("") }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(SkColors.Bg.copy(alpha = 0.55f))
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(state.page.group.uppercase(), color = SkColors.TextMuted.copy(alpha = 0.8f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
                Spacer(Modifier.height(1.dp))
                Text(state.page.title, color = SkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            SkSearchField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.width(220.dp).height(34.dp),
                placeholder = "Search all tweaks…",
                onSubmit = { if (search.isNotBlank()) { state.navigateToSearch(search); search = "" } },
            )
            Spacer(Modifier.width(12.dp))
            if (state.isAdmin) {
                Badge("Administrator", SkColors.Success, icon = Icons.Rounded.Shield)
            } else {
                SkButton(
                    "Run as administrator",
                    onClick = {
                        if (AdminUtils.relaunchAsAdmin()) {
                            state.toast("Elevation requested", "Approve the Windows prompt. A new elevated Skeptical window will open; you can close this one.", ToastKind.INFO)
                        } else {
                            state.toast("Could not request elevation", "Start Skeptical from a shortcut set to 'Run as administrator'.", ToastKind.ERROR)
                        }
                    },
                    icon = Icons.Rounded.AdminPanelSettings,
                    style = SkButtonStyle.SECONDARY,
                    compact = true,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.10f))))
                    .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Person, contentDescription = state.user?.displayName ?: "User", tint = accent, modifier = Modifier.size(16.dp))
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(SkColors.Border.copy(alpha = 0.7f)))
    }
}

@Composable
fun SidebarUserCard(state: AppState) {
    val user = state.user ?: return
    val accent = LocalAccent.current
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(SkColors.Surface)
            .border(1.dp, SkColors.Border, RoundedCornerShape(11.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.10f))))
                    .border(1.dp, accent.copy(alpha = 0.40f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(user.displayName, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(user.email, color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SkIconButton(
                Icons.Rounded.Logout,
                "Sign out",
                onClick = {
                    state.askConfirm(
                        com.skeptical.ui.ConfirmRequest(
                            title = "Sign out?",
                            message = "Your applied tweaks and backups stay saved for this account. You can sign in again at any time.",
                            confirmLabel = "Sign out",
                            onConfirm = { state.logout() },
                        )
                    )
                },
                size = 28.dp,
                iconSize = 15.dp,
                background = Color.Transparent,
            )
        }
    }
}
