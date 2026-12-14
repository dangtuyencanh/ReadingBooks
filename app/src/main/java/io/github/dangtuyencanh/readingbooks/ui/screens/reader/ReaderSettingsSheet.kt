package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.CustomFontEntity
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderStyleConfig

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderSettingsSheet(
    style: ReaderStyleConfig,
    isPdfBook: Boolean,
    isAutoScrolling: Boolean,
    customFonts: List<CustomFontEntity>,
    onUpdateStyle: ((ReaderStyleConfig) -> ReaderStyleConfig) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onImportFontClick: () -> Unit,
    onDeleteFont: (CustomFontEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.reader_tab_reading)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.reader_tab_theme)) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(R.string.reader_tab_typography)) })
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tab) {
                    0 -> {
                        if (isPdfBook) {
                            Text(
                                stringResource(R.string.reader_pdf_display_mode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilterChip(
                                    selected = !style.pdfOriginalPageMode,
                                    onClick = { onUpdateStyle { it.copy(pdfOriginalPageMode = false) } },
                                    label = { Text(stringResource(R.string.reader_pdf_reflow_mode)) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = style.pdfOriginalPageMode,
                                    onClick = { onUpdateStyle { it.copy(pdfOriginalPageMode = true) } },
                                    label = { Text(stringResource(R.string.reader_pdf_original_mode)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Text(stringResource(R.string.reader_mode_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(
                                selected = !style.paginatedMode,
                                onClick = { onUpdateStyle { it.copy(paginatedMode = false) } },
                                label = { Text(stringResource(R.string.reader_mode_vertical)) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = style.paginatedMode,
                                onClick = { onUpdateStyle { it.copy(paginatedMode = true) } },
                                label = { Text(stringResource(R.string.reader_mode_horizontal)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SettingSwitchRow(stringResource(R.string.reader_tap_edges_turn_page), style.tapToTurnPage) { checked ->
                            onUpdateStyle { it.copy(tapToTurnPage = checked) }
                        }
                        SettingSwitchRow(stringResource(R.string.reader_keep_screen_on), style.keepScreenOn) { checked ->
                            onUpdateStyle { it.copy(keepScreenOn = checked) }
                        }
                        SettingSwitchRow(stringResource(R.string.reader_show_bottom_progress), style.showBottomProgress) { checked ->
                            onUpdateStyle { it.copy(showBottomProgress = checked) }
                        }
                        if (!style.paginatedMode && !(isPdfBook && style.pdfOriginalPageMode)) {
                            SettingSwitchRow(stringResource(R.string.reader_auto_scroll), isAutoScrolling) {
                                onToggleAutoScroll()
                            }
                            Text(stringResource(R.string.reader_auto_scroll_speed, style.autoScrollSpeed))
                            Slider(
                                value = style.autoScrollSpeed,
                                onValueChange = { v -> onUpdateStyle { it.copy(autoScrollSpeed = v) } },
                                valueRange = 0.5f..3.0f
                            )
                        }
                        Text(stringResource(R.string.reader_overlay_target_lang), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("vi" to "Tiếng Việt", "en" to "English", "ja" to "日本語", "zh" to "中文").forEach { (code, label) ->
                                FilterChip(
                                    selected = style.overlayTargetLang == code,
                                    onClick = { onUpdateStyle { it.copy(overlayTargetLang = code) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    1 -> {
                        Text(stringResource(R.string.reader_theme_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReaderStyleConfig.PRESET_KEYS.forEach { key ->
                                val pal = ReaderStyleConfig.paletteFor(key)
                                val selected = style.themeKey == key
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { onUpdateStyle { it.copy(themeKey = key) } }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(pal.bgColor)
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else pal.chromeDividerColor,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Aa", color = pal.textColor, style = MaterialTheme.typography.labelMedium)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(readerThemeLabel(key), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        SettingSwitchRow(stringResource(R.string.reader_use_system_brightness), style.useSystemBrightness) { checked ->
                            onUpdateStyle { it.copy(useSystemBrightness = checked) }
                        }
                        if (!style.useSystemBrightness) {
                            Text(stringResource(R.string.reader_brightness_percent, (style.customBrightness * 100).toInt()))
                            Slider(
                                value = style.customBrightness,
                                onValueChange = { v -> onUpdateStyle { it.copy(customBrightness = v) } },
                                valueRange = 0.05f..1.0f
                            )
                        }
                    }

                    2 -> {
                        Text(stringResource(R.string.reader_font_size_percent, (style.fontScale * 100).toInt()))
                        Slider(
                            value = style.fontScale,
                            onValueChange = { v -> onUpdateStyle { it.copy(fontScale = v) } },
                            valueRange = 0.75f..2.0f
                        )
                        Text(stringResource(R.string.reader_line_spacing_value, style.lineSpacingMultiplier))
                        Slider(
                            value = style.lineSpacingMultiplier,
                            onValueChange = { v -> onUpdateStyle { it.copy(lineSpacingMultiplier = v) } },
                            valueRange = 1.2f..2.2f
                        )
                        Text(stringResource(R.string.reader_horizontal_margin_value, style.horizontalMarginDp))
                        Slider(
                            value = style.horizontalMarginDp.toFloat(),
                            onValueChange = { v -> onUpdateStyle { it.copy(horizontalMarginDp = v.toInt()) } },
                            valueRange = 8f..40f
                        )
                        SettingSwitchRow(stringResource(R.string.reader_first_line_indent), style.firstLineIndent) { checked ->
                            onUpdateStyle { it.copy(firstLineIndent = checked) }
                        }
                        SettingSwitchRow(stringResource(R.string.reader_justify_text), style.justified) { checked ->
                            onUpdateStyle { it.copy(justified = checked) }
                        }

                        Text(stringResource(R.string.reader_font_family), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "serif" to R.string.reader_font_serif,
                                "sans" to R.string.reader_font_sans,
                                "mono" to R.string.reader_font_mono
                            ).forEach { (k, labelRes) ->
                                FilterChip(
                                    selected = style.fontKey == k,
                                    onClick = { onUpdateStyle { it.copy(fontKey = k) } },
                                    label = { Text(stringResource(labelRes)) }
                                )
                            }
                            customFonts.forEach { cf ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(
                                        selected = style.fontKey == cf.filePath,
                                        onClick = { onUpdateStyle { it.copy(fontKey = cf.filePath) } },
                                        label = { Text(cf.displayName) }
                                    )
                                    IconButton(onClick = { onDeleteFont(cf) }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.reader_delete_custom_font, cf.displayName),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedButton(onClick = onImportFontClick, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.reader_import_custom_font))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun readerThemeLabel(key: String): String = when (key) {
    "light" -> stringResource(R.string.reader_theme_light)
    "cream" -> stringResource(R.string.reader_theme_cream)
    "sepia" -> stringResource(R.string.reader_theme_sepia)
    "slate" -> stringResource(R.string.reader_theme_slate)
    "dark" -> stringResource(R.string.reader_theme_dark)
    "oled" -> stringResource(R.string.reader_theme_oled)
    "system" -> stringResource(R.string.reader_theme_system)
    else -> key.replaceFirstChar { it.uppercase() }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
