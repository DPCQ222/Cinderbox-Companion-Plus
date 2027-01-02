package com.sdvsync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sdvsync.ui.theme.ForestGreen
import com.sdvsync.ui.theme.SdvSyncThemeExtras

/**
 * Authentic Stardew Valley square carved wooden checkbox (replaces Material 3 rounded Switch).
 * Features a dark chestnut pixel frame, recessed parchment slot, and crisp green pixel checkmark.
 */
@Composable
fun StardewSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val colors = SdvSyncThemeExtras.colors
    val slotFill = if (checked) {
        if (colors.isDark) Color(0xFF283E1E) else Color(0xFFFFEBB8)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Box(
        modifier = modifier
            .size(28.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.TOGGLE)
                    onCheckedChange(!checked)
                }
            )
            .pixelBorderThin()
            .padding(4.dp)
            .background(slotFill),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Canvas(modifier = Modifier.size(16.dp)) {
                val u = size.width / 8f
                val checkColor = if (colors.isDark) Color(0xFF88E05A) else ForestGreen
                val shadowColor = Color(0xFF224D12)
                val pixels = listOf(
                    1 to 4, 2 to 5, 3 to 6, 4 to 5, 5 to 4, 6 to 3, 7 to 2,
                    1 to 5, 2 to 6, 3 to 7, 4 to 6, 5 to 5, 6 to 4, 7 to 3
                )
                pixels.forEach { (gx, gy) ->
                    drawRect(shadowColor, Offset(gx * u, (gy + 0.4f) * u), Size(u, u))
                    drawRect(checkColor, Offset(gx * u, gy * u), Size(u, u))
                }
            }
        }
    }
}

/**
 * Authentic Stardew Valley carved wooden/parchment square tab chip (replaces Material FilterChip).
 */
@Composable
fun StardewChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val colors = SdvSyncThemeExtras.colors
    val bgColor = if (selected) {
        if (colors.isDark) Color(0xFF5A3718) else Color(0xFFFFE59E)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    com.sdvsync.ui.audio.StardewSoundManager.play(com.sdvsync.ui.audio.StardewSfx.TAB)
                    onClick()
                }
            )
            .drawBehind {
                val px = 2.dp.toPx()
                val w = size.width
                val h = size.height
                val outer = if (selected) colors.pixelBorderDark else colors.pixelBorderShadow
                val topBevel = if (selected) colors.pixelBorderHighlight else colors.parchmentInnerShadow
                val bottomBevel = if (selected) colors.pixelBorderMidPlank else colors.pixelBorderPlank

                drawRect(bgColor, Offset(px, px), Size(w - 2 * px, h - 2 * px))
                drawRect(outer, Offset(px, 0f), Size(w - 2 * px, px))
                drawRect(outer, Offset(px, h - px), Size(w - 2 * px, px))
                drawRect(outer, Offset(0f, px), Size(px, h - 2 * px))
                drawRect(outer, Offset(w - px, px), Size(px, h - 2 * px))
                drawRect(topBevel, Offset(px, px), Size(w - 2 * px, px))
                drawRect(bottomBevel, Offset(px, h - 2 * px), Size(w - 2 * px, px))
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = textColor
        )
    }
}

/**
 * Authentic Stardew Valley recessed parchment text input box (replaces Material OutlinedTextField).
 */
@Composable
fun StardewTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    textStyle: TextStyle? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val colors = SdvSyncThemeExtras.colors
    val fieldBg = if (colors.isDark) Color(0xFF1E1511) else Color(0xFFFFF2CE)
    val resolvedStyle = (textStyle ?: MaterialTheme.typography.bodyMedium).copy(
        color = MaterialTheme.colorScheme.onSurface
    )

    Column(modifier = modifier) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pixelBorderThin()
                .padding(4.dp)
                .background(fieldBg)
                .padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(Modifier.width(8.dp))
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && !placeholder.isNullOrBlank()) {
                        Text(
                            text = placeholder,
                            style = resolvedStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = singleLine,
                        textStyle = resolvedStyle,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = visualTransformation,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (trailingIcon != null) {
                    Spacer(Modifier.width(8.dp))
                    trailingIcon()
                }
            }
        }
        if (!supportingText.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Custom Stardew Valley wooden scroll-corner modal dialog with arbitrary Compose body content
 * (replaces Material AlertDialog).
 */
@Composable
fun StardewModalDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val stardewColors = SdvSyncThemeExtras.colors
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .pixelBorder()
                .padding(8.dp),
            shape = RectangleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.parchmentGrain()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(stardewColors.pixelBorderPlank)
                )
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                        Spacer(Modifier.width(8.dp))
                    }
                    confirmButton()
                }
            }
        }
    }
}

/**
 * Stardew carved wooden nameplate plaque for section titles so headings remain
 * razor-sharp and unmistakable floating over the scenic 16-bit valley backdrop.
 */
@Composable
fun StardewSectionPlaque(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .pixelBorderThin()
            .padding(4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Authentic Stardew Valley wooden-framed pixel progress bar.
 */
@Composable
fun StardewProgressBar(progress: Float, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 14.dp) {
    val clamped = progress.coerceIn(0f, 1f)
    val colors = SdvSyncThemeExtras.colors
    val trackBg = if (colors.isDark) Color(0xFF211712) else Color(0xFFE7C78C)
    val fillColor = if (clamped >= 1f) Color(0xFF47942E) else Color(0xFFD98A1C)
    val fillHighlight = if (clamped >= 1f) Color(0xFF7CD452) else Color(0xFFFFCA45)

    Box(
        modifier = modifier
            .height(height)
            .pixelBorderThin()
            .padding(3.dp)
            .background(trackBg)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .drawBehind {
                        drawRect(fillColor, Offset.Zero, size)
                        drawRect(fillHighlight, Offset.Zero, Size(size.width, (size.height * 0.35f).coerceAtLeast(2f)))
                    }
            )
        }
    }
}

/**
 * Authentic Stardew Valley carved wooden groove slider with square pixel wooden thumb,
 * replacing Material 3 circular Slider for 100% visual consistency across phones & tablets.
 */
@Composable
fun StardewSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = SdvSyncThemeExtras.colors
    val haptic = LocalHapticFeedback.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableIntStateOf(1) }

    val trackBg = if (colors.isDark) Color(0xFF1F1612) else Color(0xFFE6C386)
    val fillColor = if (colors.isDark) Color(0xFFC47D18) else Color(0xFFD98A1C)
    val fillHighlight = if (colors.isDark) Color(0xFFF3B749) else Color(0xFFFFCA45)
    val thumbFill = if (colors.isDark) Color(0xFF4B3526) else Color(0xFFFFE5A0)
    val thumbNotch = if (colors.isDark) Color(0xFFD8A054) else Color(0xFF9C5518)

    fun updateFromX(xPx: Float) {
        if (!enabled || trackWidthPx <= 0) return
        val nextFraction = (xPx / trackWidthPx.toFloat()).coerceIn(0f, 1f)
        val nextValue = valueRange.start + nextFraction * span
        onValueChange(nextValue)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    updateFromX(offset.x)
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    updateFromX(change.position.x)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            val px = 2.dp.toPx()
            val trackH = 12.dp.toPx()
            val trackTop = (size.height - trackH) / 2f
            val thumbW = 18.dp.toPx()
            val thumbH = 24.dp.toPx()
            val usableW = (size.width - thumbW).coerceAtLeast(1f)
            val thumbLeft = usableW * fraction
            val thumbTop = (size.height - thumbH) / 2f

            // Wooden recessed track border
            drawRect(colors.pixelBorderDark, Offset(0f, trackTop), Size(size.width, trackH))
            drawRect(trackBg, Offset(px, trackTop + px), Size(size.width - 2 * px, trackH - 2 * px))

            // Golden progress fill
            val fillW = (thumbLeft + thumbW / 2f - px).coerceIn(0f, size.width - 2 * px)
            if (fillW > 0f) {
                drawRect(fillColor, Offset(px, trackTop + px), Size(fillW, trackH - 2 * px))
                drawRect(fillHighlight, Offset(px, trackTop + px), Size(fillW, (trackH - 2 * px) * 0.36f))
            }

            // Carved square pixel wooden thumb with drop shadow
            drawRect(
                Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.25f),
                Offset(thumbLeft + px, thumbTop + px),
                Size(thumbW, thumbH)
            )
            drawRect(colors.pixelBorderDark, Offset(thumbLeft, thumbTop), Size(thumbW, thumbH))
            drawRect(
                colors.pixelBorderHighlight,
                Offset(thumbLeft + px, thumbTop + px),
                Size(thumbW - 2 * px, thumbH - 2 * px)
            )
            drawRect(
                thumbFill,
                Offset(thumbLeft + 1.5f * px, thumbTop + 1.5f * px),
                Size(thumbW - 3 * px, thumbH - 3 * px)
            )
            // Center grip notch
            drawRect(
                thumbNotch,
                Offset(thumbLeft + thumbW / 2f - px * 0.5f, thumbTop + thumbH * 0.28f),
                Size(px, thumbH * 0.44f)
            )
        }
    }
}
