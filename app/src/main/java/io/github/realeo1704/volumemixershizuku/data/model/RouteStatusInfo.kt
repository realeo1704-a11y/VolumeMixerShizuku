package io.github.realeo1704.volumemixershizuku.data.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * Result of a per-app output routing request.
 *
 * [state] tells the UI whether the app is already pinned to [targetDeviceType], whether it
 * must start/restart playback for the framework to use the new device, or whether the
 * device simply cannot be targeted on this ROM.
 */
@Parcelize
data class RouteStatusInfo(
    val uid: Int,
    val packageName: String,
    val label: String,
    val state: Int,
    val currentDeviceType: Int,
    val currentDeviceName: String,
    val targetDeviceType: Int,
    val targetDeviceName: String,
    /** HAL address of the chosen output: two Bluetooth sinks share the same type. */
    val targetDeviceAddress: String,
    val needsRestart: Boolean,
    val note: String,
) : Parcelable {
    companion object {
        const val STATE_OK = 0
        const val STATE_ACTIVE = 1
        const val STATE_PENDING_MEDIA = 2
        const val STATE_PENDING_SEPARATE_TRACK = 3
        const val STATE_UNSUPPORTED = 4
        const val STATE_FAILED = 5
    }
}
