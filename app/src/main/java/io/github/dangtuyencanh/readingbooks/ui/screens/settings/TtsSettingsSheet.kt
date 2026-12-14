package io.github.dangtuyencanh.readingbooks.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.local.datastore.TtsPrefs
import io.github.dangtuyencanh.readingbooks.service.tts.TtsEngineInfo
import io.github.dangtuyencanh.readingbooks.service.tts.TtsVoiceInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TtsSettingsSheet(
    prefs: TtsPrefs,
    engines: List<TtsEngineInfo>,
    voices: List<TtsVoiceInfo>,
    onRefresh: () -> Unit,
    onSelectEngine: (String?) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onToggleFavoriteVoice: (String) -> Unit,
    onSpeedPitchChange: (Float, Float) -> Unit,
    onAddRule: (String, String) -> Unit,
    onRemoveRule: (String) -> Unit,
    onPreview: (String) -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }

    var voiceSearch by remember { mutableStateOf("") }
    var ruleSource by remember { mutableStateOf("") }
    var ruleTarget by remember { mutableStateOf("") }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            val previewSample = stringResource(R.string.tts_preview_sample)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_tts),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(onClick = { onPreview(previewSample) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.tts_test_button))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.tts_speed_label, prefs.speed),
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = prefs.speed,
                onValueChange = { onSpeedPitchChange(it, prefs.pitch) },
                valueRange = 0.5f..2.5f
            )

            Text(
                text = stringResource(R.string.tts_pitch_label, prefs.pitch),
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = prefs.pitch,
                onValueChange = { onSpeedPitchChange(prefs.speed, it) },
                valueRange = 0.5f..2.0f
            )

            if (engines.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(stringResource(R.string.tts_engine_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    engines.take(3).forEach { eng ->
                        FilterChip(
                            selected = prefs.enginePkg == eng.packageName,
                            onClick = { onSelectEngine(eng.packageName) },
                            label = { Text(eng.label.take(18)) }
                        )
                    }
                }
            }

            if (voices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(stringResource(R.string.tts_voices_title, voices.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = voiceSearch,
                    onValueChange = { voiceSearch = it },
                    placeholder = { Text(stringResource(R.string.tts_voices_filter_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                val filteredVoices = remember(voices, voiceSearch, prefs.favoriteVoices) {
                    voices
                        .filter { v ->
                            voiceSearch.isBlank() ||
                                v.name.contains(voiceSearch, true) ||
                                v.localeDisplay.contains(voiceSearch, true) ||
                                v.languageTag.contains(voiceSearch, true)
                        }
                        .sortedByDescending { it.name in prefs.favoriteVoices }
                        .take(12)
                }
                filteredVoices.forEach { v ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectVoice(v.name) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = prefs.voiceName == v.name, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(v.localeDisplay, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${v.languageTag} • ${v.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onToggleFavoriteVoice(v.name) }) {
                            Icon(
                                if (v.name in prefs.favoriteVoices) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = stringResource(R.string.tts_favorite_voice_toggle)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.tts_pronunciation_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = ruleSource,
                    onValueChange = { ruleSource = it },
                    placeholder = { Text(stringResource(R.string.tts_pronunciation_word)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = ruleTarget,
                    onValueChange = { ruleTarget = it },
                    placeholder = { Text(stringResource(R.string.tts_pronunciation_speak_as)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        if (ruleSource.isNotBlank() && ruleTarget.isNotBlank()) {
                            onAddRule(ruleSource, ruleTarget)
                            ruleSource = ""
                            ruleTarget = ""
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.tts_add_pronunciation_rule))
                }
            }
            prefs.pronunciationRules.forEach { (k, v) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$k → $v", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemoveRule(k) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.tts_remove_pronunciation_rule, k)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}
