package io.github.realeo1704.volumemixershizuku.ui

import androidx.compose.ui.graphics.ImageBitmap
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.shizuku.ShizukuStatus

data class AppAudioUi(
    val uid: Int,
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val isPlaying: Boolean,
    val sessionCount: Int,
    val outputName: String,
    val outputType: Int,
    val volume: Float,
    val volumeControllable: Boolean,
)

data class MainUiState(
    val connection: ShizukuStatus = ShizukuStatus.Checking,
    val apps: List<AppAudioUi> = emptyList(),
    val outputs: List<AudioOutputInfo> = emptyList(),
    val diagnostics: String = "",
    val isInitialLoading: Boolean = false,
    val hasLoadedSessions: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)
