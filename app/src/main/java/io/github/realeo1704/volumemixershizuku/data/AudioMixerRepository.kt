package io.github.realeo1704.volumemixershizuku.data

import io.github.realeo1704.volumemixershizuku.IAudioMixerService
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo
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

    suspend fun loadSessions(): List<AudioSessionInfo> =
        withContext(Dispatchers.IO) { service.value?.sessions.orEmpty() }

    suspend fun loadOutputs(): List<AudioOutputInfo> =
        withContext(Dispatchers.IO) { service.value?.outputs.orEmpty() }

    suspend fun setUidVolume(uid: Int, volume: Float) =
        withContext(Dispatchers.IO) { service.value?.setUidVolume(uid, volume.coerceIn(0f, 1f)) }

    suspend fun setUidRoute(
        uid: Int,
        deviceType: Int,
        deviceAddress: String,
        volume: Float,
    ): RouteStatusInfo? =
        withContext(Dispatchers.IO) {
            runCatching {
                    service.value?.setUidRoute(
                        uid, deviceType, deviceAddress, volume.coerceIn(0f, 1f))
                }
                .getOrNull()
        }

    suspend fun clearUidRoute(uid: Int): RouteStatusInfo? =
        withContext(Dispatchers.IO) {
            runCatching { service.value?.clearUidRoute(uid) }.getOrNull()
        }

    /** Pause + play the app so the AudioTrack is rebuilt and the route takes effect. */
    suspend fun restartUidPlayback(uid: Int): RouteStatusInfo? =
        withContext(Dispatchers.IO) {
            runCatching { service.value?.restartUidPlayback(uid) }.getOrNull()
        }

    suspend fun loadRouteStatus(): List<RouteStatusInfo> =
        withContext(Dispatchers.IO) {
            runCatching { service.value?.routeStatus }.getOrNull().orEmpty()
        }

    suspend fun setSimultaneousPlayback(enabled: Boolean): String? =
        withContext(Dispatchers.IO) {
            runCatching { service.value?.setSimultaneousPlayback(enabled) }.getOrNull()
        }

    suspend fun isSimultaneousPlaybackEnabled(): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { service.value?.simultaneousPlayback }.getOrNull() ?: false
        }

    suspend fun diagnostics(): String =
        withContext(Dispatchers.IO) { service.value?.diagnostics.orEmpty() }
}
