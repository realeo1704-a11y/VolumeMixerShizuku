package io.github.realeo1704.volumemixershizuku.data

import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import io.github.realeo1704.volumemixershizuku.IAudioMixerService
import io.github.realeo1704.volumemixershizuku.shizuku.ShizukuController
import io.github.realeo1704.volumemixershizuku.shizuku.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class AudioMixerRepository(private val controller: ShizukuController) {
    val status: StateFlow<ShizukuStatus> = controller.status
    val service: StateFlow<IAudioMixerService?> = controller.service

    fun refresh() = controller.refresh()
    fun requestPermission() = controller.requestPermission()
    fun openShizuku() = controller.openShizukuApp()
    fun openDownloadPage() = controller.openDownloadPage()
    fun openSetupGuide() = controller.openSetupGuide()

    suspend fun loadSessions(): List<AudioSessionInfo> = withContext(Dispatchers.IO) {
        service.value?.sessions.orEmpty()
    }

    suspend fun loadOutputs(): List<AudioOutputInfo> = withContext(Dispatchers.IO) {
        service.value?.outputs.orEmpty()
    }

    suspend fun setUidVolume(uid: Int, volume: Float) = withContext(Dispatchers.IO) {
        service.value?.setUidVolume(uid, volume.coerceIn(0f, 1f))
    }

    suspend fun diagnostics(): String = withContext(Dispatchers.IO) {
        service.value?.diagnostics.orEmpty()
    }
}
