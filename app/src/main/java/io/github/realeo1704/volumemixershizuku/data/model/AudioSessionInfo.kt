package io.github.realeo1704.volumemixershizuku.data.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * One AudioPlaybackConfiguration as seen by the shell-UID service.
 *
 * The partial volume is deliberately not read back from the platform: Android exposes
 * a write-only player proxy. The service keeps the value it applied per UID.
 */
@Parcelize
data class AudioSessionInfo(
    val uid: Int,
    val pid: Int,
    val playerId: Int,
    val packageName: String,
    val playerState: Int,
    val deviceId: Int,
    val deviceName: String,
    val isPlaying: Boolean,
    val volumeControllable: Boolean,
) : Parcelable
