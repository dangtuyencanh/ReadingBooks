package io.github.dangtuyencanh.readingbooks.viewmodel

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dangtuyencanh.readingbooks.service.audio.GlobalAudioController
import io.github.dangtuyencanh.readingbooks.service.audio.GlobalAudioState
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class GlobalAudioViewModel @Inject constructor(
    private val audioController: GlobalAudioController
) : ViewModel() {

    val audioState: StateFlow<GlobalAudioState> = audioController.globalState

    fun togglePlayPause() = audioController.togglePlayPause()

    fun stopAll() = audioController.stopAll()
}
