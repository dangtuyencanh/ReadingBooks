package io.github.dangtuyencanh.readingbooks.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppThemeMode
import io.github.dangtuyencanh.readingbooks.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenAiConfig: () -> Unit,
    onOpenReadingTime: () -> Unit,
    onOpenReadingHistory: () -> Unit,
    onOpenOfflineLibrary: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showTtsSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 96.dp)
        ) {
            SectionHeader(stringResource(R.string.settings_section_appearance))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_app_theme)) },
                supportingContent = {
                    Text(
                        when (state.appPrefs.themeMode) {
                            AppThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                            AppThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                            AppThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                        }
                    )
                },
                leadingContent = { Icon(Icons.Rounded.DarkMode, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable { showThemeDialog = true }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_language)) },
                supportingContent = {
                    Text(if (state.appPrefs.languageCode == "en") "English" else "Tiếng Việt")
                },
                leadingContent = { Icon(Icons.Rounded.Language, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable { showLanguageDialog = true }
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_library_auto_hide_bars)) },
                supportingContent = { Text(stringResource(R.string.settings_library_auto_hide_bars_desc)) },
                leadingContent = { Icon(Icons.Rounded.SwipeVertical, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.libraryPrefs.autoHideBars,
                        onCheckedChange = null
                    )
                },
                modifier = Modifier.toggleable(
                    value = state.libraryPrefs.autoHideBars,
                    role = Role.Switch,
                    onValueChange = viewModel::setLibraryAutoHideBars
                )
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionHeader(stringResource(R.string.settings_section_reader))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_tts)) },
                supportingContent = {
                    val voiceLabel = state.ttsPrefs.voiceName ?: stringResource(R.string.tts_system_default)
                    Text("${String.format(LocalLocale.current.platformLocale, "%.2fx", state.ttsPrefs.speed)} • $voiceLabel")
                },
                leadingContent = { Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable { showTtsSheet = true }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionHeader(stringResource(R.string.settings_section_ai))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_ai_config)) },
                supportingContent = {
                    val hasKey = state.aiConfig.apiKey.isNotBlank()
                    val summary = if (hasKey) {
                        "${state.aiConfig.provider.displayName} • ${state.aiConfig.effectiveModel}"
                    } else {
                        "${state.aiConfig.provider.displayName} • ${stringResource(R.string.settings_ai_not_configured)}"
                    }
                    Text(summary)
                },
                leadingContent = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenAiConfig)
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionHeader(stringResource(R.string.settings_section_security))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_biometric_lock)) },
                supportingContent = { Text(stringResource(R.string.settings_biometric_lock_desc)) },
                leadingContent = { Icon(Icons.Rounded.Fingerprint, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.appPrefs.biometricLockEnabled,
                        onCheckedChange = null
                    )
                },
                modifier = Modifier.toggleable(
                    value = state.appPrefs.biometricLockEnabled,
                    role = Role.Switch,
                    onValueChange = viewModel::setBiometricLock
                )
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_flag_secure)) },
                supportingContent = { Text(stringResource(R.string.settings_flag_secure_desc)) },
                leadingContent = { Icon(Icons.Rounded.ScreenLockPortrait, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.appPrefs.flagSecureEnabled,
                        onCheckedChange = null
                    )
                },
                modifier = Modifier.toggleable(
                    value = state.appPrefs.flagSecureEnabled,
                    role = Role.Switch,
                    onValueChange = viewModel::setFlagSecure
                )
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionHeader(stringResource(R.string.settings_section_data))
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_reading_time)) },
                leadingContent = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenReadingTime)
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_reading_history)) },
                leadingContent = { Icon(Icons.Rounded.History, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenReadingHistory)
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_offline_storage)) },
                leadingContent = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenOfflineLibrary)
            )
        }
    }

    if (showThemeDialog) {
        val options = listOf(
            AppThemeMode.SYSTEM to R.string.settings_theme_system,
            AppThemeMode.LIGHT to R.string.settings_theme_light,
            AppThemeMode.DARK to R.string.settings_theme_dark
        )
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(stringResource(R.string.settings_app_theme)) },
            text = {
                Column {
                    options.forEach { (mode, resId) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = state.appPrefs.themeMode == mode,
                                    role = Role.RadioButton,
                                    onClick = {
                                        viewModel.setThemeMode(mode)
                                        showThemeDialog = false
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = state.appPrefs.themeMode == mode, onClick = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(stringResource(resId))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text(stringResource(R.string.btn_close)) }
            }
        )
    }

    if (showLanguageDialog) {
        val langs = listOf("vi" to "Tiếng Việt", "en" to "English")
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                    langs.forEach { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = state.appPrefs.languageCode == code,
                                    role = Role.RadioButton,
                                    onClick = {
                                        viewModel.setLanguage(code)
                                        showLanguageDialog = false
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = state.appPrefs.languageCode == code, onClick = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text(stringResource(R.string.btn_close)) }
            }
        )
    }

    if (showTtsSheet) {
        TtsSettingsSheet(
            prefs = state.ttsPrefs,
            engines = state.ttsEngines,
            voices = state.ttsVoices,
            onRefresh = viewModel::refreshTtsInfo,
            onSelectEngine = viewModel::setTtsEngine,
            onSelectVoice = viewModel::setTtsVoice,
            onToggleFavoriteVoice = viewModel::toggleFavoriteVoice,
            onSpeedPitchChange = viewModel::setTtsSpeedPitch,
            onAddRule = viewModel::upsertPronunciationRule,
            onRemoveRule = viewModel::removePronunciationRule,
            onPreview = viewModel::previewTts,
            onDismiss = { showTtsSheet = false }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}
