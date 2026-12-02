package io.github.realeo1704.volumemixershizuku.data.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** One AudioPlaybackConfiguration as seen by the shell-UID service. */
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
    /** True for the silent route tracks owned by the shell service itself. */
    val isOwnProcess: Boolean = false,
) : Parcelable
