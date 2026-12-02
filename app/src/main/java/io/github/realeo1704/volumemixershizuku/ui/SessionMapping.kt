package io.github.realeo1704.volumemixershizuku.ui

import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo

/**
 * Pure aggregation of raw audio sessions into the per-app cards shown by the UI.
 *
 * Kept free of Android and Shizuku types so it can be unit tested on the JVM.
 */
internal fun mapSessionsToApps(
    sessions: List<AudioSessionInfo>,
    outputs: List<AudioOutputInfo>,
): List<AppAudioUi> {
    val outputsById = outputs.associateBy { it.id }
    return sessions
        .groupBy { it.uid }
        .map { (uid, group) ->
            val packageName = group
                .map { it.packageName }
                .firstOrNull { !it.startsWith("uid:") }
                ?: "uid:$uid"
            val playingSessions = group.filter { it.isPlaying }
            val deviceSession = playingSessions.firstOrNull { it.deviceId != 0 || it.deviceName.isNotBlank() }
                ?: group.firstOrNull { it.deviceId != 0 || it.deviceName.isNotBlank() }
            val device = outputsById[deviceSession?.deviceId]
            AppAudioUi(
                uid = uid,
                packageName = packageName,
                label = if (packageName.startsWith("uid:")) "UID $uid" else packageName,
                icon = null,
                isPlaying = group.any { it.isPlaying },
                sessionCount = group.size,
                outputName = device?.name ?: deviceSession?.deviceName.orEmpty(),
                outputType = device?.type ?: 0,
                volume = 1f,
                volumeControllable = group.any { it.volumeControllable },
            )
        }
        .sortedWith(
            compareByDescending<AppAudioUi> { it.isPlaying }
                .thenBy { it.label.lowercase() },
        )
}