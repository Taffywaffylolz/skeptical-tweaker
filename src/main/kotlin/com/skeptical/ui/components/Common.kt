package com.skeptical.ui.components

import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.skeptical.models.RiskLevel
import com.skeptical.models.TweakStatus
import com.skeptical.services.SafetyAssessment
import com.skeptical.services.SafetyRating
import com.skeptical.ui.ToastKind
import com.skeptical.ui.ToastMessage
import com.skeptical.ui.theme.CardShape
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.PillShape
import com.skeptical.ui.theme.SkColors
import com.skeptical.ui.theme.SmallShape
import com.skeptical.ui.theme.riskColor
import com.skeptical.ui.theme.statusColor
import com.skeptical.util.Format

// ---------------------------------------------------------------------------------- surfaces

@Composable
fun SkCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(20.dp),
    background: Color = SkColors.Surface,
    onClick: (() -> Unit)? = null,
    borderColor: Color? = null,
    shape: androidx.compose.ui.graphics.Shape = CardShape,
    content: @Composable BoxScope.() -> Unit,
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val border by animateColorAsState(
        if (onClick != null && hovered) accent.copy(alpha = 0.55f) else (borderColor ?: SkColors.Border),
        label = "cardBorder",
    )
    val bg by animateColorAsState(
        if (onClick != null && hovered) SkColors.SurfaceHover else background,
        label = "cardBg",
    )
    var boxModifier = modifier
        .clip(shape)
        .background(bg)
        .border(1.dp, border, shape)
    if (onClick != null) {
        boxModifier = boxModifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    }
    Box(boxModifier.padding(padding), content = content)
}

@Composable
fun GradientCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(22.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val accent = LocalAccent.current
    val brush = Brush.linearGradient(
        listOf(
            accent.copy(alpha = 0.20f),
            Color(0xFF141021),
            Color(0xFF0D0A15),
        )
    )
    Box(
        modifier
            .clip(CardShape)
            .background(brush)
            .border(1.dp, Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), SkColors.Border, SkColors.Border.copy(alpha = 0.5f))), CardShape)
            .padding(padding),
        content = content,
    )
}

// ---------------------------------------------------------------------------------- buttons

enum class SkButtonStyle { PRIMARY, SECONDARY, GHOST, DANGER, SUCCESS }

@Composable
fun SkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: SkButtonStyle = SkButtonStyle.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
    compact: Boolean = false,
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && !loading
    val baseBg: Color
    val hoverBg: Color
    val contentColor: Color
    var borderColor: Color? = null
    when (style) {
        SkButtonStyle.PRIMARY -> {
            baseBg = accent
            hoverBg = accent.copy(alpha = 0.86f) // slightly blended
            contentColor = Color(0xFF12081F)
        }
        SkButtonStyle.SECONDARY -> {
            baseBg = SkColors.SurfaceHigh
            hoverBg = Color(0xFF231D35)
            contentColor = SkColors.TextPrimary
            borderColor = SkColors.BorderStrong
        }
        SkButtonStyle.GHOST -> {
            baseBg = Color.Transparent
            hoverBg = SkColors.SurfaceHover
            contentColor = SkColors.TextSecondary
        }
        SkButtonStyle.DANGER -> {
            baseBg = SkColors.Danger.copy(alpha = 0.14f)
            hoverBg = SkColors.Danger.copy(alpha = 0.24f)
            contentColor = SkColors.Danger
            borderColor = SkColors.Danger.copy(alpha = 0.35f)
        }
        SkButtonStyle.SUCCESS -> {
            baseBg = SkColors.Success.copy(alpha = 0.14f)
            hoverBg = SkColors.Success.copy(alpha = 0.24f)
            contentColor = SkColors.Success
            borderColor = SkColors.Success.copy(alpha = 0.35f)
        }
    }
    val bg by animateColorAsState(
        when {
            !active -> baseBg.copy(alpha = if (style == SkButtonStyle.GHOST) 0.0f else 0.4f)
            hovered || pressed -> hoverBg
            else -> baseBg
        },
        label = "buttonBg",
    )
    val alpha by animateFloatAsState(if (active) 1f else 0.45f, label = "buttonAlpha")
    val pressScale by animateFloatAsState(if (pressed && active) 0.96f else 1f, animationSpec = tween(90), label = "buttonScale")
    val height = if (compact) 32.dp else 38.dp
    Row(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                transformOrigin = TransformOrigin.Center
            }
            .alpha(if (style == SkButtonStyle.GHOST || style == SkButtonStyle.DANGER || style == SkButtonStyle.SUCCESS || style == SkButtonStyle.SECONDARY) alpha else 1f)
            .clip(SmallShape)
            .background(if (style == SkButtonStyle.PRIMARY) Brush.horizontalGradient(listOf(if (active) baseBg else baseBg.copy(alpha = 0.4f), if (active) (if (hovered) accent.copy(alpha = 0.82f) else accent.copy(alpha = 0.88f)) else accent.copy(alpha = 0.3f))) else Brush.horizontalGradient(listOf(bg, bg)))
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, SmallShape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = active, onClick = onClick)
            .padding(horizontal = if (compact) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = contentColor, strokeWidth = 2.dp)
            Spacer(Modifier.width(7.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(if (compact) 15.dp else 17.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            color = if (style == SkButtonStyle.PRIMARY) Color(0xFF13091F).copy(alpha = if (active) 1f else 0.7f) else contentColor.copy(alpha = alpha),
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SkIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = SkColors.TextSecondary,
    enabled: Boolean = true,
    size: Dp = 34.dp,
    background: Color = SkColors.SurfaceHigh,
    iconSize: Dp = 18.dp,
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(if (hovered) accent.copy(alpha = 0.18f) else background, label = "iconBtnBg")
    val fg by animateColorAsState(if (hovered) accent else tint, label = "iconBtnFg")
    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(SmallShape)
            .background(bg)
            .border(1.dp, SkColors.Border, SmallShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(iconSize))
    }
}

// ---------------------------------------------------------------------------------- inputs

@Composable
fun SkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isPassword: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    onSubmit: (() -> Unit)? = null,
    minLines: Int = 1,
) {
    val accent = LocalAccent.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = SkColors.TextMuted, fontSize = 13.sp) }) else null,
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null, tint = SkColors.TextMuted, modifier = Modifier.size(18.dp)) } },
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onSubmit?.invoke() }, onGo = { onSubmit?.invoke() }, onSearch = { onSubmit?.invoke() }),
        shape = SmallShape,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = SkColors.TextPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent,
            unfocusedBorderColor = SkColors.BorderStrong,
            disabledBorderColor = SkColors.Border.copy(alpha = 0.5f),
            focusedContainerColor = SkColors.SurfaceHigh,
            unfocusedContainerColor = SkColors.SurfaceHigh,
            disabledContainerColor = SkColors.SurfaceHigh.copy(alpha = 0.5f),
            cursorColor = accent,
            focusedTextColor = SkColors.TextPrimary,
            unfocusedTextColor = SkColors.TextPrimary,
            disabledTextColor = SkColors.TextMuted,
            focusedPlaceholderColor = SkColors.TextMuted,
            unfocusedPlaceholderColor = SkColors.TextMuted,
        ),
    )
}

/** Compact single-line search box that fits inside toolbars (OutlinedTextField is too tall and clips). */
@Composable
fun SkSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    onSubmit: (() -> Unit)? = null,
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val border by animateColorAsState(if (focused) accent else SkColors.BorderStrong, animationSpec = tween(160), label = "searchBorder")
    val iconTint by animateColorAsState(if (focused) accent else SkColors.TextMuted, animationSpec = tween(160), label = "searchIcon")
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        textStyle = TextStyle(fontSize = 12.5.sp, color = SkColors.TextPrimary),
        cursorBrush = SolidColor(accent),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(SmallShape)
                    .background(SkColors.SurfaceHigh)
                    .border(1.dp, border, SmallShape)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = SkColors.TextMuted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            }
        },
    )
}

@Composable
fun <T> SkDropdown(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    resetOption: Pair<T, String>? = null,
    onReset: (() -> Unit)? = null,
    accentSelected: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val accent = LocalAccent.current
    Box(modifier) {
        Row(
            Modifier
                .height(34.dp)
                .clip(SmallShape)
                .background(SkColors.SurfaceHigh)
                .border(1.dp, if (expanded) accent else SkColors.BorderStrong, SmallShape)
                .clickable { expanded = true }
                .padding(start = 11.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = SkColors.TextMuted, fontSize = 11.sp)
            Spacer(Modifier.width(6.dp))
            Text(selectedText, color = SkColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
            Spacer(Modifier.width(3.dp))
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = SkColors.TextMuted, modifier = Modifier.size(17.dp))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(SkColors.SurfaceHigh).border(1.dp, SkColors.BorderStrong, RoundedCornerShape(10.dp)).heightIn(max = 360.dp),
        ) {
            if (resetOption != null) {
                DropdownMenuItem(
                    text = { Text(resetOption.second, color = if (label == "Reset") accent else SkColors.TextSecondary, fontSize = 12.sp) },
                    onClick = { expanded = false; onReset?.invoke() },
                )
            }
            options.forEach { (value, text) ->
                val selected = text == selectedText
                DropdownMenuItem(
                    text = { Text(text, color = if (selected && accentSelected) accent else SkColors.TextPrimary, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                    onClick = { expanded = false; onSelect(value) },
                )
            }
        }
    }
}

@Composable
fun SkSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = accent,
            checkedBorderColor = accent,
            uncheckedThumbColor = SkColors.TextSecondary,
            uncheckedTrackColor = SkColors.SurfaceHigh,
            uncheckedBorderColor = SkColors.BorderStrong,
            disabledCheckedTrackColor = accent.copy(alpha = 0.4f),
            disabledUncheckedTrackColor = SkColors.SurfaceHigh.copy(alpha = 0.5f),
        ),
    )
}

@Composable
fun SkCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, accentColor: Color? = null) {
    val accent = accentColor ?: LocalAccent.current
    Box(
        modifier = modifier
            .size(18.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(5.dp))
            .background(if (checked) accent else Color.Transparent)
            .border(1.5.dp, if (checked) accent else SkColors.TextMuted, RoundedCornerShape(5.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF12081F), modifier = Modifier.size(13.dp))
    }
}

// ---------------------------------------------------------------------------------- badges / status

@Composable
fun Badge(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier
            .clip(PillShape)
            .background(color.copy(alpha = 0.13f))
            .border(1.dp, color.copy(alpha = 0.28f), PillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

fun safetyColor(rating: SafetyRating): Color = when (rating) {
    SafetyRating.SAFE -> SkColors.Success
    SafetyRating.USUALLY_SAFE -> SkColors.Info
    SafetyRating.CAUTION -> SkColors.Warning
    SafetyRating.KEEP -> SkColors.Danger
}

fun safetyIcon(rating: SafetyRating): ImageVector = when (rating) {
    SafetyRating.SAFE -> Icons.Rounded.CheckCircle
    SafetyRating.USUALLY_SAFE -> Icons.Rounded.Info
    SafetyRating.CAUTION -> Icons.Rounded.Warning
    SafetyRating.KEEP -> Icons.Rounded.Lock
}

@Composable
fun SafetyBadge(assessment: SafetyAssessment, modifier: Modifier = Modifier) {
    Badge(assessment.rating.label, safetyColor(assessment.rating), modifier, icon = safetyIcon(assessment.rating))
}

@Composable
fun RiskBadge(risk: RiskLevel, modifier: Modifier = Modifier) {
    Badge("${risk.label} risk", riskColor(risk), modifier)
}

@Composable
fun StatusPill(status: TweakStatus, modifier: Modifier = Modifier, customLabel: String? = null) {
    val color = statusColor(status)
    Row(
        modifier
            .clip(PillShape)
            .background(color.copy(alpha = if (status == TweakStatus.APPLIED) 0.16f else 0.09f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(customLabel ?: status.label, color = if (status == TweakStatus.NOT_APPLIED) SkColors.TextSecondary else color, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SkProgressBar(progress: Float, modifier: Modifier = Modifier, color: Color? = null, height: Dp = 6.dp, track: Color = SkColors.SurfaceHover) {
    val accent = color ?: LocalAccent.current
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), animationSpec = tween(380), label = "progressFill")
    Box(modifier.height(height).clip(PillShape).background(track)) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(PillShape)
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.65f), accent)))
        )
    }
}

// ---------------------------------------------------------------------------------- text & layout helpers

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = SkColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = SkColors.TextMuted, fontSize = 12.sp)
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun PageHeader(title: String, subtitle: String, modifier: Modifier = Modifier, actions: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = SkColors.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, color = SkColors.TextMuted, fontSize = 13.sp)
        }
        if (actions != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = SkColors.TextPrimary, mono: Boolean = false) {
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = SkColors.TextMuted, fontSize = 12.sp, modifier = Modifier.width(150.dp))
        Text(
            value.ifBlank { "—" },
            color = valueColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) androidx.compose.ui.text.font.FontFamily.Monospace else null,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    icon: ImageVector? = null,
    iconColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val accent = LocalAccent.current
    val tint = iconColor ?: accent
    SkCard(modifier = modifier, padding = PaddingValues(18.dp), onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(Modifier.size(30.dp).clip(SmallShape).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(label, color = SkColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(10.dp))
            Text(value, color = SkColors.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(sub, color = SkColors.TextSecondary, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(SkColors.SurfaceHigh).border(1.dp, SkColors.Border, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = SkColors.TextMuted, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, color = SkColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        Text(message, color = SkColors.TextMuted, fontSize = 12.5.sp, modifier = Modifier.widthIn(max = 420.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(14.dp))
            action()
        }
    }
}

@Composable
fun ChipButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, count: Int? = null) {
    val accent = LocalAccent.current
    Row(
        modifier
            .height(32.dp)
            .clip(PillShape)
            .background(if (selected) accent.copy(alpha = 0.18f) else SkColors.SurfaceHigh)
            .border(1.dp, if (selected) accent.copy(alpha = 0.55f) else SkColors.Border, PillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else SkColors.TextMuted, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, color = if (selected) accent else SkColors.TextSecondary, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
        if (count != null) {
            Spacer(Modifier.width(5.dp))
            Text(count.toString(), color = if (selected) accent.copy(alpha = 0.85f) else SkColors.TextMuted, fontSize = 10.5.sp)
        }
    }
}

// ---------------------------------------------------------------------------------- modal dialog

@Composable
fun SkDialog(
    onDismiss: () -> Unit,
    width: Dp = 640.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xB3050408)), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss))
            Box(
                Modifier
                    .padding(24.dp)
                    .width(width)
                    .widthIn(max = width)
                    .heightIn(max = 760.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF120E1B))
                    .border(1.dp, SkColors.BorderStrong, RoundedCornerShape(20.dp))
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent() } } }
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            ) {
                Column(content = content)
            }
        }
    }
}

@Composable
fun DialogHeader(title: String, subtitle: String? = null, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(title, color = SkColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = SkColors.TextMuted, fontSize = 12.sp)
            }
        }
        SkIconButton(Icons.Rounded.Close, "Close", onClose, size = 30.dp, iconSize = 16.dp, background = Color.Transparent)
    }
}

// ---------------------------------------------------------------------------------- toasts

@Composable
fun ToastHost(toasts: List<ToastMessage>, onDismiss: (Long) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.widthIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        toasts.forEach { t ->
            val color = when (t.kind) {
                ToastKind.SUCCESS -> SkColors.Success
                ToastKind.ERROR -> SkColors.Danger
                ToastKind.WARNING -> SkColors.Warning
                ToastKind.INFO -> LocalAccent.current
            }
            val entrance = remember(t.id) { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(
                visibleState = entrance,
                enter = fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 3 },
            ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xF215111F))
                    .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable { onDismiss(t.id) }
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    when (t.kind) {
                        ToastKind.SUCCESS -> Icons.Rounded.Check
                        ToastKind.ERROR -> Icons.Rounded.Error
                        ToastKind.WARNING -> Icons.Rounded.Warning
                        ToastKind.INFO -> Icons.Rounded.Info
                    },
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(17.dp).padding(top = 1.dp),
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(t.message, color = SkColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    if (t.detail.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(t.detail, color = SkColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                }
            }
            }
        }
    }
}

// ---------------------------------------------------------------------------------- misc

@Composable
fun KeyValuePill(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(SmallShape)
            .background(SkColors.SurfaceHigh)
            .border(1.dp, SkColors.Border, SmallShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = SkColors.TextMuted, fontSize = 10.5.sp)
        Spacer(Modifier.width(6.dp))
        Text(value, color = SkColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

fun bytesText(value: Long): String = Format.bytes(value)
