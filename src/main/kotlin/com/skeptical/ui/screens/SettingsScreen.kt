package com.skeptical.ui.screens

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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.InfoRow
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkDropdown
import com.skeptical.ui.components.SkSwitch
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.ui.theme.accentOptions
import com.skeptical.ui.theme.parseHexColor
import com.skeptical.ui.theme.themeOptions
import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths
import com.skeptical.util.Format
import com.skeptical.winapi.AdminUtils

@Composable
private fun SettingToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Text(description, color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(12.dp))
        SkSwitch(checked, onChange)
    }
}

@Composable
private fun SettingsCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable () -> Unit) {
    val accent = LocalAccent.current
    SkCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(9.dp))
                SectionTitle(title, subtitle)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun SettingsScreen(state: AppState) {
    val accent = LocalAccent.current
    val settings = state.settings
    val user = state.user

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Settings",
            subtitle = "Appearance, startup behaviour, safety, notifications, logging, updates and account.",
            actions = {
                SkButton("Data folder", {
                    val r = SystemActionsService.openDataFolder()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.FolderOpen, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Log folder", {
                    val r = SystemActionsService.openLogFolder()
                    if (!r.ok) state.toast(r.message, r.detail, ToastKind.ERROR)
                }, icon = Icons.Rounded.Article, style = SkButtonStyle.SECONDARY, compact = true)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left column
            Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) {
                SettingsCard("Appearance", "Theme and accent colour are saved to your account.", Icons.Rounded.Palette) {
                    Text("Theme", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        themeOptions.forEach { opt ->
                            val selected = settings.themeName == opt.name
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent.copy(alpha = 0.14f) else SkColors.SurfaceHigh)
                                    .border(1.dp, if (selected) accent.copy(alpha = 0.6f) else SkColors.Border, RoundedCornerShape(10.dp))
                                    .clickable { state.updateSettings(settings.copy(themeName = opt.name)) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(opt.name, color = if (selected) accent else SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(opt.description, color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                                }
                                if (selected) Icon(Icons.Rounded.Check, null, tint = accent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Accent colour", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        val currentAccent = parseHexColor(settings.accentColor) ?: SkColors.Accent
                        Text(settings.accentColor.uppercase(), color = SkColors.TextMuted, fontSize = 11.sp)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(18.dp).clip(CircleShape).background(currentAccent).border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        accentOptions.forEach { opt ->
                            val selected = settings.accentColor.equals(opt.hex, true)
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(opt.color)
                                    .border(2.dp, if (selected) Color.White else Color.Transparent, CircleShape)
                                    .clickable { state.updateSettings(settings.copy(accentColor = opt.hex)) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) Icon(Icons.Rounded.Check, opt.name, tint = Color(0xFF12081F), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Violet, orchid and indigo keep the black and purple look. Other accents are available for personal preference.", color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp)
                }
                Spacer(Modifier.height(14.dp))

                SettingsCard("Startup behaviour", "Choose where Skeptical opens after sign-in.", Icons.Rounded.Speed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Start page", color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Text("Used when 'Remember last page' is off.", color = SkColors.TextMuted, fontSize = 11.sp)
                        }
                        SkDropdown<AppPage>(
                            label = "Page",
                            selectedText = AppPage.fromNameOrNull(settings.startPage)?.title ?: AppPage.DASHBOARD.title,
                            options = AppPage.entries.map { it to it.title },
                            onSelect = { state.updateSettings(settings.copy(startPage = it.name)) },
                        )
                    }
                    SettingToggleRow("Remember last page", "Reopen the page you were on when you last closed Skeptical.", settings.rememberLastPage) {
                        state.updateSettings(settings.copy(rememberLastPage = it))
                    }
                }
                Spacer(Modifier.height(14.dp))

                SettingsCard("Safety & backups", "Controls that protect you before a change is applied.", Icons.Rounded.Shield) {
                    SettingToggleRow("Confirm high-risk tweaks", "Ask for confirmation before applying High or Experimental risk tweaks.", settings.confirmHighRisk) {
                        state.updateSettings(settings.copy(confirmHighRisk = it))
                    }
                    SettingToggleRow("Offer restore point by default", "Pre-select the Windows restore point option in confirmation dialogs (needs administrator).", settings.autoRestorePoint) {
                        state.updateSettings(settings.copy(autoRestorePoint = it))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Skeptical always saves a backup of the previous state before applying a tweak. Backups cannot be turned off.", color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp)
                }
                Spacer(Modifier.height(14.dp))

                SettingsCard("Updates", "Live tweak library from the Skeptical API.", Icons.Rounded.Refresh) {
                    SettingToggleRow("Check for updates", "Fetch the latest tweak library automatically in the background. You do not need to download a new app build.", settings.checkUpdates) {
                        state.updateSettings(settings.copy(checkUpdates = it))
                    }
                    Spacer(Modifier.height(4.dp))
                    InfoRow("Library source", if (state.catalogSyncBusy) "Checking the catalog API…" else state.liveCatalogLabel)
                    state.remoteCatalog?.let { live ->
                        if (live.publishedAt.isNotBlank()) InfoRow("Published", live.publishedAt.take(19).replace('T', ' ') + " UTC")
                    }
                    state.catalogSyncMessage?.let { msg ->
                        Spacer(Modifier.height(2.dp))
                        Text(msg, color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    SkButton("Check for catalog updates", { state.syncCatalogNow() }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogSyncBusy)
                    Spacer(Modifier.height(6.dp))
                    Text("The API can add or update official policy/registry tweaks and event-log channels; these merge with the built-in library. Other tweak types still ship with the app. If the API is offline, the last cached or built-in library is used.", color = SkColors.TextMuted, fontSize = 10.5.sp, lineHeight = 15.sp)
                }
                Spacer(Modifier.height(18.dp))
            }

            // Right column
            Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) {
                SettingsCard("Notifications & logging", "Control Skeptical's feedback and diagnostic log.", Icons.Rounded.Notifications) {
                    SettingToggleRow("Show notifications", "Show toast messages in the corner for normal results. Errors and warnings are always shown.", settings.notifications) {
                        state.updateSettings(settings.copy(notifications = it))
                    }
                    SettingToggleRow("Detailed logging", "Write debug details to the local log file. Logs stay on this PC.", settings.detailedLogging) {
                        state.updateSettings(settings.copy(detailedLogging = it))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Badge("Log size ${Format.bytes(AppLogger.logFileSize())}", SkColors.TextSecondary)
                        SkButton("Clear log file", {
                            state.askConfirm(
                                com.skeptical.ui.ConfirmRequest(
                                    title = "Clear the Skeptical log file?",
                                    message = "This deletes the local diagnostic log at ${AppPaths.logFile}. Your tweaks, backups and account are not touched.",
                                    confirmLabel = "Clear log",
                                    danger = true,
                                    onConfirm = {
                                        AppLogger.clearLogFile()
                                        state.toast("Log file cleared", "New entries will be written to a fresh log file.", ToastKind.SUCCESS)
                                    },
                                )
                            )
                        }, icon = Icons.Rounded.CleaningServices, style = SkButtonStyle.SECONDARY, compact = true)
                    }
                }
                Spacer(Modifier.height(14.dp))

                SettingsCard("Application", "Version, library and local data.", Icons.Rounded.Settings) {
                    InfoRow("Version", "Skeptical 1.0.0")
                    InfoRow("Tweak library", state.catalogSnapshot?.let { snap -> "${snap.total} tweaks • ${state.liveCatalogLabel} • ${snap.duplicatesRemoved} duplicates removed" } ?: "Loading…")
                    InfoRow("Applied tweaks", state.appliedRecords.size.toString())
                    InfoRow("Privileges", if (state.isAdmin) "Administrator" else "Standard user")
                    InfoRow("Data folder", AppPaths.baseDir.toString())
                    InfoRow("Database", AppPaths.databaseFile.toString())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkButton("Reload library", { state.reloadCatalog() }, icon = Icons.Rounded.Refresh, style = SkButtonStyle.SECONDARY, compact = true, loading = state.catalogLoading)
                        if (!state.isAdmin) {
                            SkButton("Run as administrator", {
                                if (AdminUtils.relaunchAsAdmin()) state.toast("Elevation requested", "Approve the Windows prompt. A new elevated Skeptical window will open.", ToastKind.INFO)
                                else state.toast("Could not request elevation", "Start Skeptical from a shortcut set to 'Run as administrator'.", ToastKind.ERROR)
                            }, icon = Icons.Rounded.AdminPanelSettings, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                if (user != null) {
                    var displayName by remember(user.id, user.displayName) { mutableStateOf(user.displayName) }
                    var currentPw by remember(user.id) { mutableStateOf("") }
                    var newPw by remember(user.id) { mutableStateOf("") }
                    var confirmPw by remember(user.id) { mutableStateOf("") }
                    SettingsCard("Account", "${user.email} • member since ${user.createdAt.take(10)}", Icons.Rounded.Person) {
                        Text("Display name", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkTextField(displayName, { displayName = it }, Modifier.weight(1f), placeholder = "Display name")
                            SkButton("Update name", { state.updateProfile(displayName) }, icon = Icons.Rounded.Person, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Change password", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(5.dp))
                        SkTextField(currentPw, { currentPw = it }, Modifier.fillMaxWidth(), placeholder = "Current password", isPassword = true, leadingIcon = Icons.Rounded.Lock)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkTextField(newPw, { newPw = it }, Modifier.weight(1f), placeholder = "New password", isPassword = true)
                            SkTextField(confirmPw, { confirmPw = it }, Modifier.weight(1f), placeholder = "Confirm new password", isPassword = true)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkButton("Change password", {
                                state.changePassword(currentPw, newPw, confirmPw)
                                currentPw = ""
                                newPw = ""
                                confirmPw = ""
                            }, icon = Icons.Rounded.Lock, style = SkButtonStyle.SECONDARY, compact = true)
                            Spacer(Modifier.weight(1f))
                            SkButton("Sign out", {
                                state.askConfirm(
                                    com.skeptical.ui.ConfirmRequest(
                                        title = "Sign out?",
                                        message = "Your applied tweaks and backups stay saved for this account. You can sign in again at any time.",
                                        confirmLabel = "Sign out",
                                        onConfirm = { state.logout() },
                                    )
                                )
                            }, style = SkButtonStyle.GHOST, compact = true)
                        }
                        state.accountMessage?.let { msg ->
                            Spacer(Modifier.height(8.dp))
                            Text(msg, color = SkColors.Success, fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                        state.accountError?.let { err ->
                            Spacer(Modifier.height(8.dp))
                            Text(err, color = SkColors.Danger, fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }

                SettingsCard("About Skeptical", "Premium Windows PC optimization and tweaking.", Icons.Rounded.Tune) {
                    Text(
                        "Skeptical shows real Windows settings from this PC and changes them only through documented Windows interfaces: the registry, the service control manager, powercfg, Task Scheduler, DISM, Appx, netsh/PowerShell and Plug and Play. Every change is verified after it is written and backed up so it can be reverted. No fake stats, no placeholder buttons.",
                        color = SkColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}
