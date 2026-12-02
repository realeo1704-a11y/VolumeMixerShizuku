package io.github.realeo1704.volumemixershizuku.ui

import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo

/** One app shown by the mixer: a media player, or an app the user pinned to an output. */
internal data class MixerEntry(
    val uid: Int,
    val packageName: String,
    val outputName: String,
    val outputType: Int,
    val isPlaying: Boolean,
    val sessionCount: Int,
    val volumeControllable: Boolean,
    val route: RouteStatusInfo?,
)

/**
 * Pure aggregation of raw audio sessions, routes and outputs into mixer entries.
 *
 * Kept free of Android and Shizuku types so it can be unit tested on the JVM. Rows are ordered by:
 * pinned apps first, then playing apps, then paused ones.
 */
internal fun mapSessionsToApps(
    sessions: List<AudioSessionInfo>,
    outputs: List<AudioOutputInfo>,
    routes: List<RouteStatusInfo> = emptyList(),
    skippedUids: Set<Int> = emptySet(),
): List<MixerEntry> {
    val outputsById = outputs.associateBy { it.id }
    val routesByUid = routes.filter { it.uid > 0 }.associateBy { it.uid }

    val entries = LinkedHashMap<Int, MixerEntry>()

    sessions
        .filterNot { it.uid in skippedUids }
        .filterNot { it.isOwnProcess }
        .groupBy { it.uid }
        .forEach { (uid, group) ->
            val packageName =
                group.map { it.packageName }.firstOrNull { !it.startsWith("uid:") } ?: "uid:$uid"
            val playingSessions = group.filter { it.isPlaying }
            val deviceSession =
                playingSessions.firstOrNull { it.deviceId != 0 || it.deviceName.isNotBlank() }
                    ?: group.firstOrNull { it.deviceId != 0 || it.deviceName.isNotBlank() }
            val device = outputsById[deviceSession?.deviceId]
            entries[uid] =
                MixerEntry(
                    uid = uid,
                    packageName = packageName,
                    outputName = device?.name ?: deviceSession?.deviceName.orEmpty(),
                    outputType = device?.type ?: 0,
                    isPlaying = group.any { it.isPlaying },
                    sessionCount = group.size,
                    volumeControllable = group.any { it.volumeControllable },
                    route = routesByUid[uid],
                )
        }

    // Apps without a media player cannot be moved: show them only once they are pinned.
    routesByUid.forEach { (uid, route) ->
        if (uid in skippedUids || entries.containsKey(uid)) return@forEach
        entries[uid] =
            MixerEntry(
                uid = uid,
                packageName = route.packageName,
                outputName = route.currentDeviceName,
                outputType = route.currentDeviceType,
                isPlaying = false,
                sessionCount = 0,
                volumeControllable = false,
                route = route,
            )
    }

    return entries.values.sortedWith(
        compareByDescending<MixerEntry> {
                it.route != null && it.route.state != RouteStatusInfo.STATE_OK
            }
            .thenByDescending { it.isPlaying }
            .thenBy { it.packageName.lowercase() },
    )
}
