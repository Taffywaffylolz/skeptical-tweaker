package com.skeptical.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.ui.AppIcon
import com.skeptical.ui.AppState
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.theme.CardShape
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.PillShape
import com.skeptical.ui.theme.SkColors
import com.skeptical.ui.theme.SmallShape
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

private enum class AuthMode { SIGN_IN, REGISTER, RESET_REQUEST, RESET_CONFIRM }

@Composable
fun AuthScreen(state: AppState) {
    val accent = LocalAccent.current
    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var resetCodeInput by remember { mutableStateOf("") }

    LaunchedEffect(state.resetCode) {
        if (state.resetCode != null && mode == AuthMode.RESET_REQUEST) {
            mode = AuthMode.RESET_CONFIRM
            resetCodeInput = ""
            confirm = ""
            password = ""
        }
    }
    LaunchedEffect(state.authSuggestLogin) {
        if (state.authSuggestLogin) {
            mode = AuthMode.SIGN_IN
            password = ""
            confirm = ""
            resetCodeInput = ""
            state.clearAuthSuggestLogin()
        }
    }

    fun switchMode(next: AuthMode) {
        mode = next
        state.clearAuthMessages()
    }

    Row(Modifier.fillMaxSize().background(SkColors.Bg)) {
        // Brand panel
        Box(
            Modifier
                .weight(1.05f)
                .fillMaxHeight()
                .background(Brush.linearGradient(listOf(Color(0xFF160C2A), Color(0xFF0A0713), Color(0xFF06050A)))),
        ) {
            Box(
                Modifier
                    .size(520.dp)
                    .align(Alignment.TopStart)
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.20f), Color.Transparent)), CircleShape)
            )
            Box(
                Modifier
                    .size(420.dp)
                    .align(Alignment.BottomEnd)
                    .background(Brush.radialGradient(listOf(Color(0x337C3AED), Color.Transparent)), CircleShape)
            )
            Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        AppIcon.logo,
                        contentDescription = "Skeptical Cheats",
                        modifier = Modifier.width(200.dp).height(84.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(PillShape).background(accent.copy(alpha = 0.15f)).border(1.dp, accent.copy(alpha = 0.35f), PillShape).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text("1.0.0", color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(0.8f))
                Text("Tune Windows\nwith confidence.", color = SkColors.TextPrimary, fontSize = 36.sp, fontWeight = FontWeight.Bold, lineHeight = 42.sp, letterSpacing = (-1.0).sp)
                Spacer(Modifier.height(14.dp))
                Text(
                    "A serious optimization suite for Windows 10 and 11. Real system settings, real verification and a backup before every single change.",
                    color = SkColors.TextSecondary, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.widthIn(max = 420.dp),
                )
                Spacer(Modifier.height(22.dp))
                val catalogCount = state.catalogSnapshot?.total ?: 2500
                BrandFeature(Icons.Rounded.Tune, "${if (state.catalogSnapshot != null) "$catalogCount" else "2,500+"} individual tweaks across services, tasks, events, power, network, apps and more")
                BrandFeature(Icons.Rounded.Backup, "Every applied change saves the previous state first, so it can be reverted")
                BrandFeature(Icons.Rounded.AdminPanelSettings, "Live CPU, GPU, memory, storage and network monitoring from your actual hardware")
                BrandFeature(
                    Icons.Rounded.Lock,
                    if (state.cloudAuthEnabled) "Secure cloud accounts with hashed passwords and persistent sessions"
                    else "Local accounts with PBKDF2-hashed passwords and persistent sessions",
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (state.cloudAuthEnabled) "Backups, tweak history and settings stay on this PC. Accounts are hosted securely on the cloud. Skeptical makes no unsupported FPS or ping promises."
                    else "Accounts, backups and settings stay on this PC. Skeptical makes no unsupported FPS or ping promises.",
                    color = SkColors.TextMuted, fontSize = 11.5.sp, lineHeight = 17.sp,
                )
            }
        }

        // Form panel
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(SkColors.Bg),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(380.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 20.dp),
            ) {
                val heading = when (mode) {
                    AuthMode.SIGN_IN -> "Welcome back"
                    AuthMode.REGISTER -> "Create your account"
                    AuthMode.RESET_REQUEST -> "Reset your password"
                    AuthMode.RESET_CONFIRM -> "Choose a new password"
                }
                val sub = when (mode) {
                    AuthMode.SIGN_IN -> "Sign in to load your backups, favorites and applied tweaks."
                    AuthMode.REGISTER -> "One account per email address. Your password is hashed before it is stored."
                    AuthMode.RESET_REQUEST -> "Enter the email of your local account to generate a one-time reset code."
                    AuthMode.RESET_CONFIRM -> "Enter the 6-digit reset code and your new password."
                }
                Text(heading, color = SkColors.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                Spacer(Modifier.height(5.dp))
                Text(sub, color = SkColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(20.dp))

                if (mode == AuthMode.SIGN_IN || mode == AuthMode.REGISTER) {
                    Row(
                        Modifier
                            .clip(SmallShape)
                            .background(SkColors.Surface)
                            .border(1.dp, SkColors.Border, SmallShape)
                            .padding(4.dp),
                    ) {
                        AuthTab("Sign in", mode == AuthMode.SIGN_IN, Modifier.weight(1f)) { switchMode(AuthMode.SIGN_IN) }
                        AuthTab("Create account", mode == AuthMode.REGISTER, Modifier.weight(1f)) { switchMode(AuthMode.REGISTER) }
                    }
                    Spacer(Modifier.height(18.dp))
                }

                state.authError?.let { err ->
                    AuthBanner(err, isError = true)
                    Spacer(Modifier.height(14.dp))
                }
                state.authInfo?.let { info ->
                    AuthBanner(info, isError = false)
                    Spacer(Modifier.height(14.dp))
                }
                state.resetCode?.let { code ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(accent.copy(alpha = 0.10f))
                            .border(1.dp, accent.copy(alpha = 0.4f), CardShape)
                            .padding(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Your local reset code", color = SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(code, color = SkColors.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp, modifier = Modifier.weight(1f))
                            SkButton("Copy", {
                                try {
                                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(code), null)
                                    state.toast("Reset code copied", "", com.skeptical.ui.ToastKind.INFO)
                                } catch (_: Throwable) { }
                            }, style = SkButtonStyle.SECONDARY, compact = true)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("No email service is connected to this local account system, so the code is shown here once. It expires in 15 minutes.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                }

                var showPassword by remember { mutableStateOf(false) }
                val eye: @Composable () -> Unit = {
                    Box(Modifier.padding(end = 8.dp).size(30.dp).clip(SmallShape).clickable { showPassword = !showPassword }, contentAlignment = Alignment.Center) {
                        Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = if (showPassword) "Hide password" else "Show password", tint = SkColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
                when (mode) {
                    AuthMode.SIGN_IN -> {
                        SkTextField(email, { email = it }, Modifier.fillMaxWidth(), placeholder = "Email address", leadingIcon = Icons.Rounded.Email, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
                        Spacer(Modifier.height(10.dp))
                        SkTextField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = "Password", leadingIcon = Icons.Rounded.Lock, isPassword = !showPassword, trailingIcon = eye, onSubmit = { if (!state.authBusy) state.login(email, password) })
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text("Forgot password?", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(SmallShape).clickable { switchMode(AuthMode.RESET_REQUEST) }.padding(horizontal = 4.dp, vertical = 4.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        SkButton("Sign in", { state.login(email, password) }, Modifier.fillMaxWidth().height(38.dp), loading = state.authBusy, enabled = !state.authBusy)
                        Spacer(Modifier.height(20.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Text("New to Skeptical? ", color = SkColors.TextMuted, fontSize = 12.sp)
                            Text("Create an account", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(SmallShape).clickable { switchMode(AuthMode.REGISTER) }.padding(horizontal = 3.dp, vertical = 4.dp))
                        }
                    }
                    AuthMode.REGISTER -> {
                        SkTextField(displayName, { displayName = it }, Modifier.fillMaxWidth(), placeholder = "Display name", leadingIcon = Icons.Rounded.Person, imeAction = ImeAction.Next)
                        Spacer(Modifier.height(10.dp))
                        SkTextField(email, { email = it }, Modifier.fillMaxWidth(), placeholder = "Email address", leadingIcon = Icons.Rounded.Email, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
                        Spacer(Modifier.height(10.dp))
                        SkTextField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = "Password (8+ characters, letters and numbers)", leadingIcon = Icons.Rounded.Lock, isPassword = !showPassword, trailingIcon = eye, imeAction = ImeAction.Next)
                        Spacer(Modifier.height(4.dp))
                        Text("At least 8 characters, including one letter and one number. The same password may be used by different accounts.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        SkTextField(confirm, { confirm = it }, Modifier.fillMaxWidth(), placeholder = "Confirm password", leadingIcon = Icons.Rounded.Lock, isPassword = !showPassword, onSubmit = { if (!state.authBusy) state.register(email, displayName, password, confirm) })
                        Spacer(Modifier.height(20.dp))
                        SkButton("Create account", { state.register(email, displayName, password, confirm) }, Modifier.fillMaxWidth().height(38.dp), loading = state.authBusy, enabled = !state.authBusy)
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            Text("Already have an account? ", color = SkColors.TextMuted, fontSize = 12.sp)
                            Text("Sign in", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(SmallShape).clickable { switchMode(AuthMode.SIGN_IN) }.padding(horizontal = 3.dp, vertical = 4.dp))
                        }
                    }
                    AuthMode.RESET_REQUEST -> {
                        SkTextField(email, { email = it }, Modifier.fillMaxWidth(), placeholder = "Account email address", leadingIcon = Icons.Rounded.Email, keyboardType = KeyboardType.Email, onSubmit = { if (!state.authBusy) state.requestPasswordReset(email) })
                        Spacer(Modifier.height(20.dp))
                        SkButton("Create reset code", { state.requestPasswordReset(email) }, Modifier.fillMaxWidth().height(38.dp), loading = state.authBusy, enabled = !state.authBusy)
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            Text("Remembered your password? ", color = SkColors.TextMuted, fontSize = 12.sp)
                            Text("Back to sign in", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(SmallShape).clickable { switchMode(AuthMode.SIGN_IN) }.padding(horizontal = 3.dp, vertical = 4.dp))
                        }
                    }
                    AuthMode.RESET_CONFIRM -> {
                        SkTextField(resetCodeInput, { v -> resetCodeInput = v.filter { it.isDigit() }.take(6) }, Modifier.fillMaxWidth(), placeholder = "6-digit reset code", leadingIcon = Icons.Rounded.Pin, keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                        Spacer(Modifier.height(10.dp))
                        SkTextField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = "New password", leadingIcon = Icons.Rounded.Lock, isPassword = !showPassword, trailingIcon = eye, imeAction = ImeAction.Next)
                        Spacer(Modifier.height(10.dp))
                        SkTextField(confirm, { confirm = it }, Modifier.fillMaxWidth(), placeholder = "Confirm new password", leadingIcon = Icons.Rounded.Lock, isPassword = !showPassword, onSubmit = { if (!state.authBusy) state.resetPassword(email, resetCodeInput, password, confirm) })
                        Spacer(Modifier.height(4.dp))
                        Text("At least 8 characters, including one letter and one number. Resetting signs out existing sessions.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                        Spacer(Modifier.height(20.dp))
                        SkButton("Change password", { state.resetPassword(email, resetCodeInput, password, confirm) }, Modifier.fillMaxWidth().height(38.dp), loading = state.authBusy, enabled = !state.authBusy)
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            Text("Didn't get a code? ", color = SkColors.TextMuted, fontSize = 12.sp)
                            Text("Request a new one", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(SmallShape).clickable { switchMode(AuthMode.RESET_REQUEST); state.resetCode?.let { } }.padding(horizontal = 3.dp, vertical = 4.dp))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth().clip(SmallShape).background(SkColors.Surface.copy(alpha = 0.6f)).padding(11.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = SkColors.TextMuted, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.cloudAuthEnabled) "Skeptical accounts are hosted on the Skeptical cloud server. Passwords are hashed on the server, and your tweak history, backups and settings stay on this PC."
                        else "Skeptical uses a local account backend on this PC. No API keys or server secrets are embedded, and passwords are never stored in plain text.",
                        color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val accent = LocalAccent.current
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = SkColors.TextSecondary, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AuthTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val bg by animateColorAsState(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent, animationSpec = tween(180), label = "authTabBg")
    val border by animateColorAsState(if (selected) accent.copy(alpha = 0.5f) else Color.Transparent, animationSpec = tween(180), label = "authTabBorder")
    val fg by animateColorAsState(if (selected) accent else SkColors.TextSecondary, animationSpec = tween(180), label = "authTabFg")
    Box(
        modifier
            .clip(SmallShape)
            .background(bg)
            .border(1.dp, border, SmallShape)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AuthBanner(text: String, isError: Boolean) {
    val color = if (isError) SkColors.Danger else SkColors.Success
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SmallShape)
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), SmallShape)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(if (isError) Icons.Rounded.Error else Icons.Rounded.CheckCircle, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = if (isError) Color(0xFFFCA5A5) else Color(0xFFA7F3D0), fontSize = 12.sp, lineHeight = 17.sp)
    }
}
