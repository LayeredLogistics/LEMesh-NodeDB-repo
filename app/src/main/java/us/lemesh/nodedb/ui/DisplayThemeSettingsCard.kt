package us.lemesh.nodedb.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import us.lemesh.nodedb.R
import us.lemesh.nodedb.ui.theme.AccentPreset
import us.lemesh.nodedb.ui.theme.FlashIntensity
import us.lemesh.nodedb.ui.theme.HorizonColors
import us.lemesh.nodedb.ui.theme.HorizonShapes
import us.lemesh.nodedb.ui.theme.JetBrainsMonoFontFamily
import us.lemesh.nodedb.ui.theme.LocalTacticalPalette
import us.lemesh.nodedb.ui.theme.ThemeMode
import us.lemesh.nodedb.ui.theme.swatchColor

@Composable
fun DisplayThemeSettingsCard(
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    accentPreset: AccentPreset,
    onSelectAccentPreset: (AccentPreset) -> Unit,
    oledBlack: Boolean,
    onToggleOledBlack: () -> Unit,
    autoPairMapWithTheme: Boolean,
    onToggleAutoPairMapWithTheme: () -> Unit,
    flashIntensity: FlashIntensity,
    onSelectFlashIntensity: (FlashIntensity) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    val isDark = HorizonColors.isDark
    val activeAccent = HorizonColors.accent

    Surface(
        color = palette.level2MetricWell,
        contentColor = palette.textPrimary,
        shape = HorizonShapes.ControlShape,
        border = BorderStroke(1.dp, palette.wellBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("display_theme_settings_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = activeAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.display_theme_card_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
            }

            // Theme Mode Selector: System / Dark / Light
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.display_theme_mode_label).uppercase(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeSegmentedOption(
                        label = stringResource(R.string.display_theme_mode_system),
                        icon = Icons.Rounded.AutoMode,
                        selected = themeMode == ThemeMode.SYSTEM,
                        accentColor = activeAccent,
                        onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
                        testTag = "theme_mode_system",
                        modifier = Modifier.weight(1f)
                    )
                    ThemeSegmentedOption(
                        label = stringResource(R.string.display_theme_mode_dark),
                        icon = Icons.Rounded.DarkMode,
                        selected = themeMode == ThemeMode.DARK,
                        accentColor = activeAccent,
                        onClick = { onSelectThemeMode(ThemeMode.DARK) },
                        testTag = "theme_mode_dark",
                        modifier = Modifier.weight(1f)
                    )
                    ThemeSegmentedOption(
                        label = stringResource(R.string.display_theme_mode_light),
                        icon = Icons.Rounded.LightMode,
                        selected = themeMode == ThemeMode.LIGHT,
                        accentColor = activeAccent,
                        onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                        testTag = "theme_mode_light",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Accent Color Swatch Picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.display_accent_label).uppercase(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary
                    )
                    Text(
                        text = accentPreset.label.uppercase(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = activeAccent
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val isSelected = accentPreset == preset
                        val swatchColor = preset.swatchColor(isDark)
                        val cd = stringResource(R.string.display_accent_select_cd_fmt, preset.label)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = cd
                                    selected = isSelected
                                }
                                .clickable(role = Role.RadioButton) {
                                    onSelectAccentPreset(preset)
                                }
                                .testTag("accent_preset_${preset.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) palette.textPrimary else palette.cardBorder,
                                        shape = CircleShape
                                    )
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (swatchColor.luminance() > 0.4f) Color(0xFF070B10) else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Flash Intensity Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlashOn,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.display_flash_intensity_label).uppercase(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlashSegmentedOption(
                        label = stringResource(R.string.display_flash_full),
                        selected = flashIntensity == FlashIntensity.FULL,
                        accentColor = activeAccent,
                        onClick = { onSelectFlashIntensity(FlashIntensity.FULL) },
                        testTag = "flash_intensity_full",
                        modifier = Modifier.weight(1f)
                    )
                    FlashSegmentedOption(
                        label = stringResource(R.string.display_flash_subtle),
                        selected = flashIntensity == FlashIntensity.SUBTLE,
                        accentColor = activeAccent,
                        onClick = { onSelectFlashIntensity(FlashIntensity.SUBTLE) },
                        testTag = "flash_intensity_subtle",
                        modifier = Modifier.weight(1f)
                    )
                    FlashSegmentedOption(
                        label = stringResource(R.string.display_flash_off),
                        selected = flashIntensity == FlashIntensity.OFF,
                        accentColor = activeAccent,
                        onClick = { onSelectFlashIntensity(FlashIntensity.OFF) },
                        testTag = "flash_intensity_off",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // OLED Pure Black Switch
            DisplayToggleRow(
                icon = Icons.Rounded.Contrast,
                title = stringResource(R.string.display_oled_black_title),
                subtitle = stringResource(R.string.display_oled_black_sub),
                checked = oledBlack,
                accentColor = activeAccent,
                onToggle = onToggleOledBlack,
                rowTestTag = "oled_black_row",
                switchTestTag = "oled_black_toggle"
            )

            // Auto-Pair Map Style Switch
            DisplayToggleRow(
                icon = Icons.Rounded.Map,
                title = stringResource(R.string.display_auto_pair_map_title),
                subtitle = stringResource(R.string.display_auto_pair_map_sub),
                checked = autoPairMapWithTheme,
                accentColor = activeAccent,
                onToggle = onToggleAutoPairMapWithTheme,
                rowTestTag = "auto_pair_map_row",
                switchTestTag = "auto_pair_map_toggle"
            )
        }
    }
}

@Composable
private fun ThemeSegmentedOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    OutlinedButton(
        onClick = onClick,
        shape = HorizonShapes.ControlShape,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else palette.cardBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) accentColor.copy(alpha = 0.18f) else palette.level1CardSurface,
            contentColor = if (selected) accentColor else palette.textSecondary
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun FlashSegmentedOption(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTacticalPalette.current
    OutlinedButton(
        onClick = onClick,
        shape = HorizonShapes.ControlShape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else palette.cardBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) accentColor.copy(alpha = 0.18f) else palette.level1CardSurface,
            contentColor = if (selected) accentColor else palette.textSecondary
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DisplayToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onToggle: () -> Unit,
    rowTestTag: String,
    switchTestTag: String
) {
    val palette = LocalTacticalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp)
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) accentColor else palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = HorizonColors.onAccent,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.level1CardSurface
            ),
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}
