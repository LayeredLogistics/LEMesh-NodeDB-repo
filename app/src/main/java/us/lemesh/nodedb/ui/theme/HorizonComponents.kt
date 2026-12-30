package us.lemesh.nodedb.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HorizonCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(HorizonDimens.CardPadding),
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalTacticalPalette.current
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(HorizonDimens.SpaceSm),
            content = content
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = palette.level1CardSurface,
            contentColor = palette.textPrimary,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
            modifier = modifier.fillMaxWidth()
        ) { body() }
    } else {
        Surface(
            color = palette.level1CardSurface,
            contentColor = palette.textPrimary,
            shape = HorizonShapes.CardShape,
            border = BorderStroke(palette.cardBorderWidth, palette.cardBorder),
            modifier = modifier.fillMaxWidth()
        ) { body() }
    }
}

@Composable
fun HorizonStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String = "",
    accent: Color = HorizonColors.accent,
    supporting: String? = null
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level2MetricWell,
        contentColor = palette.textPrimary,
        shape = HorizonShapes.WellShape,
        border = BorderStroke(1.dp, palette.wellBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.tnum(),
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.isNotBlank()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textUnitSuffix,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
            if (!supporting.isNullOrBlank()) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HorizonSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun HorizonStatusChip(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = HorizonColors.accent,
    selected: Boolean = false
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = if (selected) color.copy(alpha = 0.18f) else palette.level2MetricWell,
        contentColor = if (selected) color else palette.textSecondary,
        shape = HorizonShapes.ChipShape,
        border = BorderStroke(1.dp, if (selected) color.copy(alpha = 0.7f) else palette.wellBorder),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun HorizonEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    testTag: String = "horizon_empty_state"
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = HorizonColors.accent,
                modifier = Modifier.size(36.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textMuted,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonColors.accent,
                    contentColor = HorizonColors.onAccent
                )
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun HorizonLoadingState(
    message: String,
    modifier: Modifier = Modifier,
    testTag: String = "horizon_loading_state"
) {
    val palette = LocalTacticalPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = HorizonColors.accent,
            strokeWidth = 3.dp,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun HorizonErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = "Retry",
    onAction: (() -> Unit)? = null,
    testTag: String = "horizon_error_state"
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = HorizonColors.snrWeak.copy(alpha = 0.10f),
        contentColor = palette.textPrimary,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(1.dp, HorizonColors.snrWeak.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HorizonColors.snrWeak,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HorizonColors.snrWeak,
                        contentColor = Color.White
                    )
                ) {
                    Text(actionLabel, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun HorizonHudSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalTacticalPalette.current
    Surface(
        color = palette.level3FloatingHud,
        contentColor = palette.textPrimary,
        shape = HorizonShapes.CardShape,
        border = BorderStroke(palette.hudBorderWidth, palette.hudBorder),
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        Box(modifier = Modifier.padding(HorizonDimens.SpaceMd)) {
            content()
        }
    }
}

@Composable
fun HorizonSpacerSm() {
    Spacer(modifier = Modifier.height(HorizonDimens.SpaceSm))
}
