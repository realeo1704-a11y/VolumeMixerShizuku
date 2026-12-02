package io.github.realeo1704.volumemixershizuku.ui

import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.realeo1704.volumemixershizuku.AppContainer
import io.github.realeo1704.volumemixershizuku.data.AudioMixerRepository
import io.github.realeo1704.volumemixershizuku.data.RoutePreferences
import io.github.realeo1704.volumemixershizuku.data.VolumePreferences
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo
import io.github.realeo1704.volumemixershizuku.shizuku.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class MainViewModel(
    private val repository: AudioMixerRepository,
    private val volumePreferences: VolumePreferences,
    private val routePreferences: RoutePreferences,
    private val packageManager: PackageManager,
    private val packageName: String,
    private val ownUid: Int,
) : ViewModel() {

    /** UIDs already restored in this session, so a failing route is not retried forever. */
    private val restoredUids = mutableSetOf<Int>()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val volumes = volumePreferences.loadAll().toMutableMap()
    private val lastNonZeroVolume = volumes.filterValues { it > 0f }.toMutableMap()
    private val routes = HashMap<Int, RouteStatusInfo>()
    private val metadataCache = mutableMapOf<String, AppMetadata>()
    private val pendingVolumeJobs = mutableMapOf<Int, Job>()
    private val refreshMutex = Mutex()

    private var screenActive = false
    private var pollingJob: Job? = null

    init {
        viewModelScope.launch {
            repository.status.collect { status ->
                val previous = _uiState.value.connection
                if (status is ShizukuStatus.Connected) {
                    _uiState.update { it.copy(connection = status) }
                    if (previous !is ShizukuStatus.Connected) {
                        _uiState.update {
                            it.copy(
                                isInitialLoading = true,
                                hasLoadedSessions = false,
                                errorMessage = null,
                            )
                        }
                        loadConnectedState()
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            connection = status,
                            apps = emptyList(),
                            outputs = emptyList(),
                            diagnostics = "",
                            isInitialLoading = false,
                            isRefreshing = false,
                            hasLoadedSessions = false,
                            simultaneousPlayback = false,
                        )
                    }
                }
            }
        }
    }

    fun setScreenActive(active: Boolean) {
        screenActive = active
        if (active) {
            ensurePolling()
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    fun refresh() {
        repository.refresh()
        if (repository.status.value is ShizukuStatus.Connected) {
            viewModelScope.launch {
                reloadSessions(manual = true)
                loadAuxiliaryData()
            }
        }
    }

    fun requestPermission() = repository.requestPermission()

    fun openShizuku() = repository.openShizuku()

    fun openDownloadPage() = repository.openDownloadPage()

    fun openSetupGuide() = repository.openSetupGuide()

    fun onVolumeChanged(uid: Int, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        volumes[uid] = clamped
        if (clamped > 0f) lastNonZeroVolume[uid] = clamped

        _uiState.update { state ->
            state.copy(
                apps =
                    state.apps.map { app ->
                        if (app.uid == uid) app.copy(volume = clamped) else app
                    },
            )
        }

        pendingVolumeJobs.remove(uid)?.cancel()
        val job =
            viewModelScope.launch {
                delay(90)
                volumePreferences.set(uid, clamped)
                runCatching { repository.setUidVolume(uid, clamped) }
                    .onFailure { throwable ->
                        _uiState.update { it.copy(errorMessage = throwable.userMessage()) }
                    }
                // The pinning track follows the per-app volume even when the app is silent.
                routes[uid]?.let { route ->
                    val target =
                        _uiState.value.outputs.firstOrNull {
                            it.type == route.targetDeviceType &&
                                (route.targetDeviceAddress.isBlank() ||
                                    it.address == route.targetDeviceAddress)
                        }
                    if (target != null) {
                        runCatching {
                            repository.setUidRoute(uid, target.type, targetAddress(target), clamped)
                        }
                    }
                }
            }
        pendingVolumeJobs[uid] = job
        job.invokeOnCompletion { if (pendingVolumeJobs[uid] === job) pendingVolumeJobs.remove(uid) }
    }

    fun toggleMute(uid: Int) {
        val app = _uiState.value.apps.firstOrNull { it.uid == uid } ?: return
        if (app.volume > 0.01f) {
            lastNonZeroVolume[uid] = app.volume
            onVolumeChanged(uid, 0f)
        } else {
            onVolumeChanged(uid, lastNonZeroVolume[uid] ?: 1f)
        }
    }

    /**
     * Pins an app to an output. The service applies it immediately: the silent track it starts
     * makes the device mix exist now, and a player the app opens afterwards lands on that mix. A
     * player the app already had keeps sounding on its original output until the user pauses and
     * plays again.
     */
    fun applyRoute(uid: Int, output: AudioOutputInfo) = launchRoute(uid, output)

    fun clearRoute(uid: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(routingBusyUid = uid) }
            runCatching { repository.clearUidRoute(uid) }
                .onSuccess {
                    routes.remove(uid)
                    routePreferences.remove(uid)
                }
                .onFailure { throwable ->
                    _uiState.update { it.copy(errorMessage = throwable.userMessage()) }
                }
            _uiState.update { it.copy(routingBusyUid = null) }
            reloadSessions(manual = false)
        }
    }

    /**
     * Manual "Riavvia" action: pauses and resumes the app so it drops the current track
     * and creates a new one, which is the only moment AudioPolicyService applies a route
     * chosen while the app was already playing.
     */
    fun restartRoute(uid: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(routingBusyUid = uid) }
            val result = repository.restartUidPlayback(uid)
            if (result != null) {
                routes[uid] = result
                if (result.targetDeviceType != 0) {
                    routePreferences.save(uid, result.targetDeviceType, result.targetDeviceAddress)
                }
                if (result.state == RouteStatusInfo.STATE_FAILED) {
                    _uiState.update { it.copy(errorMessage = result.note) }
                }
            } else {
                _uiState.update { it.copy(errorMessage = "Restart request failed") }
            }
            _uiState.update { it.copy(routingBusyUid = null) }
            reloadSessions(manual = false)
        }
    }


    fun setSimultaneousPlayback(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(simultaneousBusy = true) }
            val result = runCatching { repository.setSimultaneousPlayback(enabled) }.getOrNull()
            val actual =
                runCatching { repository.isSimultaneousPlaybackEnabled() }.getOrDefault(enabled)
            volumePreferences.setSimultaneousPlayback(actual)
            _uiState.update {
                it.copy(
                    simultaneousPlayback = actual,
                    simultaneousPlaybackMessage = result,
                    simultaneousBusy = false,
                )
            }
        }
    }

    fun dismissSimultaneousMessage() {
        _uiState.update { it.copy(simultaneousPlaybackMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun launchRoute(uid: Int, target: AudioOutputInfo) {
        viewModelScope.launch {
            _uiState.update { it.copy(routingBusyUid = uid) }
            val result =
                repository.setUidRoute(uid, target.type, targetAddress(target), volumes[uid] ?: 1f)
            if (result != null) {
                routes[uid] = result
                if (result.targetDeviceType != 0) {
                    routePreferences.save(uid, result.targetDeviceType, result.targetDeviceAddress)
                }
            } else {
                _uiState.update { it.copy(errorMessage = "Routing request failed") }
            }
            _uiState.update { it.copy(routingBusyUid = null) }
            reloadSessions(manual = false)
        }
    }

    private fun targetAddress(output: AudioOutputInfo): String = output.address

    /**
     * Re-applies the outputs pinned before the shell process was recreated.
     *
     * The daemon normally keeps its routes; this is the safety net for the cases where it cannot
     * (Shizuku restart, phone reboot, service upgrade) so the mixer comes back as the user left it
     * instead of needing to be configured again.
     */
    private suspend fun restoreSavedRoutes(statuses: List<RouteStatusInfo>) {
        val saved = routePreferences.loadAll()
        if (saved.isEmpty()) return
        val alreadyRouted = statuses.filter { it.targetDeviceType != 0 }.map { it.uid }.toSet()
        val missing = saved.filterKeys { it !in alreadyRouted && it !in routes }
        if (missing.isEmpty()) return
        val outputs = runCatching { repository.loadOutputs() }.getOrDefault(emptyList())
        missing.forEach { (uid, target) ->
            // A failure (device half-connected, ROM that refuses the mix) must not become
            // a retry on every polling tick: one attempt per connection is enough.
            if (!restoredUids.add(uid)) return@forEach
            val output = outputs.firstOrNull { deviceKey(it) == target } ?: return@forEach
            val result =
                runCatching {
                        repository.setUidRoute(
                            uid, output.type, targetAddress(output), volumes[uid] ?: 1f)
                    }
                    .getOrNull() ?: return@forEach
            if (result.targetDeviceType != 0) routes[uid] = result
        }
    }

    private fun deviceKey(output: AudioOutputInfo): String =
        output.type.toString() + "/" + output.address

    /** Re-reads the output list so a headset paired while the app is open shows up. */
    private suspend fun refreshOutputs() {
        val outputs = runCatching { repository.loadOutputs() }.getOrNull() ?: return
        if (outputs != _uiState.value.outputs) {
            _uiState.update { it.copy(outputs = outputs) }
        }
    }

    private fun ensurePolling() {
        if (!screenActive || pollingJob?.isActive == true) return
        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    if (repository.status.value is ShizukuStatus.Connected) {
                        refreshOutputs()
                        reloadSessions(manual = false)
                    }
                    delay(POLL_INTERVAL_MS)
                }
            }
    }

    private fun loadConnectedState() {
        viewModelScope.launch {
            applyPersistedVolumes()
            restoredUids.clear()
            loadAuxiliaryData()
            reloadSessions(manual = false)
            if (screenActive) ensurePolling()
        }
    }

    private suspend fun applyPersistedVolumes() {
        for ((uid, volume) in volumes) {
            runCatching { repository.setUidVolume(uid, volume) }
        }
    }

    private suspend fun loadAuxiliaryData() {
        if (repository.status.value !is ShizukuStatus.Connected) return
        val outputs = runCatching { repository.loadOutputs() }.getOrDefault(emptyList())
        val diagnostics = runCatching { repository.diagnostics() }.getOrDefault("")
        var simultaneous =
            runCatching { repository.isSimultaneousPlaybackEnabled() }.getOrDefault(false)
        // The shell process can be recreated (Shizuku update or restart): restore the
        // focus policy the user asked for instead of handing audio focus back silently.
        val desired = volumePreferences.loadSimultaneousPlayback()
        if (desired != simultaneous) {
            runCatching { repository.setSimultaneousPlayback(desired) }
            simultaneous =
                runCatching { repository.isSimultaneousPlaybackEnabled() }
                    .getOrDefault(simultaneous)
        }
        _uiState.update {
            it.copy(
                outputs = outputs, diagnostics = diagnostics, simultaneousPlayback = simultaneous)
        }
    }

    private suspend fun reloadSessions(manual: Boolean) {
        if (repository.status.value !is ShizukuStatus.Connected) return
        if (!refreshMutex.tryLock()) {
            if (manual) _uiState.update { it.copy(isRefreshing = false) }
            return
        }

        if (manual) _uiState.update { it.copy(isRefreshing = true) }
        try {
            val sessions = repository.loadSessions()
            val statuses = repository.loadRouteStatus()
            // The service is the source of truth: a route cleared there (or lost with a
            // restarted shell process) must disappear from the cards as well.
            routes.clear()
            statuses
                .filter { it.uid > 0 && it.targetDeviceType != 0 }
                .forEach { routes[it.uid] = it }
            restoreSavedRoutes(statuses)
            val outputs = _uiState.value.outputs
            val apps =
                withContext(Dispatchers.IO) {
                    enrichWithUiData(
                        mapSessionsToApps(
                            sessions = sessions,
                            outputs = outputs,
                            routes = routes.values.toList(),
                            skippedUids = setOf(0, ownUid),
                        ),
                    )
                }
            _uiState.update {
                it.copy(
                    apps = apps,
                    isInitialLoading = false,
                    isRefreshing = false,
                    hasLoadedSessions = true,
                    errorMessage = null,
                )
            }
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = t.userMessage(),
                )
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    private fun enrichWithUiData(entries: List<MixerEntry>): List<AppAudioUi> =
        entries.map { entry ->
            val metadata = resolveMetadata(entry.packageName)
            AppAudioUi(
                uid = entry.uid,
                packageName = entry.packageName,
                label = metadata.label,
                icon = metadata.icon,
                isPlaying = entry.isPlaying,
                sessionCount = entry.sessionCount,
                outputName = entry.outputName,
                outputType = entry.outputType,
                volume = volumes[entry.uid] ?: 1f,
                volumeControllable = entry.volumeControllable,
                route = entry.route,
            )
        }

    private fun resolveMetadata(packageName: String): AppMetadata {
        metadataCache[packageName]?.let {
            return it
        }
        if (packageName.startsWith("uid:")) {
            return AppMetadata(
                packageName.removePrefix("uid:").toIntOrNull()?.let { "UID $it" } ?: packageName,
                null)
        }

        val metadata =
            try {
                val info = packageManager.getApplicationInfo(packageName, 0)
                val label =
                    packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
                val icon =
                    runCatching {
                            packageManager
                                .getApplicationIcon(packageName)
                                .toBitmap(ICON_PX, ICON_PX)
                                .asImageBitmap()
                        }
                        .getOrNull()
                AppMetadata(label, icon)
            } catch (_: PackageManager.NameNotFoundException) {
                AppMetadata(packageName, null)
            } catch (_: Throwable) {
                AppMetadata(packageName, null)
            }
        metadataCache[packageName] = metadata
        return metadata
    }

    private data class AppMetadata(val label: String, val icon: ImageBitmap?)

    override fun onCleared() {
        pendingVolumeJobs.values.forEach { it.cancel() }
        pendingVolumeJobs.clear()
        pollingJob?.cancel()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
                return MainViewModel(
                    repository = container.repository,
                    volumePreferences = container.volumePreferences,
                    routePreferences = container.routePreferences,
                    packageManager = container.packageManager,
                    packageName = container.packageName,
                    ownUid =
                        runCatching {
                                container.packageManager
                                    .getApplicationInfo(container.packageName, 0)
                                    .uid
                            }
                            .getOrDefault(0),
                )
                    as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 1_500L
        private const val ICON_PX = 96
    }
}

private fun Throwable.userMessage(): String {
    val detail = message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName
    return detail
}
