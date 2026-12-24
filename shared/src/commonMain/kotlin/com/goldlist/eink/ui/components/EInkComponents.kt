package com.goldlist.eink.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.goldlist.eink.ui.theme.EInkColors

val EInkShape = RoundedCornerShape(4.dp)
private val EInkMuted = Color(0xFF555555)

@Composable
fun EInkTopBar(
    title: String,
    subtitle: String? = null,
    backLabel: String? = null,
    onBack: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    secondaryActionEnabled: Boolean = true,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EInkColors.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                        .border(1.5.dp, EInkColors.Black, EInkShape)
                        .clickable(onClick = onBack)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = backLabel ?: "←",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (secondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .border(
                            if (secondaryActionEnabled) 1.5.dp else 1.dp,
                            if (secondaryActionEnabled) EInkColors.Black else EInkMuted,
                            EInkShape
                        )
                        .then(if (secondaryActionEnabled) Modifier.clickable(onClick = onSecondaryAction) else Modifier)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (secondaryActionEnabled) EInkColors.Black else EInkMuted
                        )
                    )
                }
            }

            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .border(1.5.dp, EInkColors.Black, EInkShape)
                        .clickable(onClick = onAction)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
        HorizontalDivider(thickness = 2.dp, color = EInkColors.Black)
    }
}

@Composable
fun EInkPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val bg = if (enabled) EInkColors.Black else EInkColors.White
    val fg = if (enabled) EInkColors.White else EInkMuted
    val borderColor = if (enabled) EInkColors.Black else EInkMuted
    val borderWidth = if (enabled) 2.dp else 1.dp

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .background(bg, EInkShape)
            .border(borderWidth, borderColor, EInkShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                color = fg,
                fontWeight = if (enabled) FontWeight.Bold else FontWeight.Normal
            ),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EInkSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .background(EInkColors.White, EInkShape)
            .border(if (enabled) 2.dp else 1.dp, if (enabled) EInkColors.Black else EInkMuted, EInkShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                color = if (enabled) EInkColors.Black else EInkMuted,
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal
            ),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EInkSmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true
) {
    val bg = if (selected && enabled) EInkColors.Black else EInkColors.White
    val fg = when {
        !enabled -> EInkMuted
        selected -> EInkColors.White
        else -> EInkColors.Black
    }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 42.dp)
            .background(bg, EInkShape)
            .border(if (enabled) 1.5.dp else 1.dp, if (enabled) EInkColors.Black else EInkMuted, EInkShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = fg,
                fontWeight = if (selected && enabled) FontWeight.Bold else FontWeight.SemiBold
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EInkCardBox(
    modifier: Modifier = Modifier,
    borderWidth: Dp = 1.5.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(EInkColors.White, EInkShape)
            .border(BorderStroke(borderWidth, EInkColors.Black), EInkShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content
    )
}

@Composable
fun EInkBadge(
    text: String,
    inverted: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bg = if (inverted) EInkColors.Black else EInkColors.White
    val fg = if (inverted) EInkColors.White else EInkColors.Black
    Box(
        modifier = modifier
            .background(bg, EInkShape)
            .border(1.dp, EInkColors.Black, EInkShape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(color = fg)
        )
    }
}

@Composable
fun EInkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(EInkColors.White, EInkShape)
                .border(1.5.dp, EInkColors.Black, EInkShape)
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = EInkMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                minLines = minLines,
                visualTransformation = visualTransformation,
                cursorBrush = SolidColor(EInkColors.Black),
                keyboardOptions = KeyboardOptions(
                    capitalization = capitalization
                ),
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 17.sp,
                    lineHeight = 24.sp,
                    color = EInkColors.Black
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun EInkPaginator(
    currentPage: Int,
    totalPages: Int,
    prevLabel: String,
    nextLabel: String,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 1) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        EInkSmallButton(
            text = "← $prevLabel",
            enabled = currentPage > 0,
            onClick = { onPageChange(currentPage - 1) }
        )
        Text(
            text = "${currentPage + 1} / $totalPages",
            style = MaterialTheme.typography.titleMedium
        )
        EInkSmallButton(
            text = "$nextLabel →",
            enabled = currentPage < totalPages - 1,
            onClick = { onPageChange(currentPage + 1) }
        )
    }
}

@Composable
fun EInkStepperRow(
    label: String,
    subtitle: String,
    valueText: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            EInkSmallButton(
                text = "−",
                enabled = canDecrement,
                onClick = onDecrement
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(56.dp)
            )
            EInkSmallButton(
                text = "+",
                enabled = canIncrement,
                onClick = onIncrement
            )
        }
    }
}

@Composable
fun EInkDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(EInkColors.White, EInkShape)
                .border(2.dp, EInkColors.Black, EInkShape)
                .padding(18.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}
