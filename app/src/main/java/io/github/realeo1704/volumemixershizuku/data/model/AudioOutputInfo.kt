package io.github.realeo1704.volumemixershizuku.data.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** An output device advertised by the audio HAL (see AudioDeviceInfo.TYPE_*). */
@Parcelize
data class AudioOutputInfo(
    val id: Int,
    val type: Int,
    val name: String,
    /** HAL address, e.g. the MAC address of a Bluetooth device. */
    val address: String = "",
) : Parcelable {
    /** AudioDeviceInfo.TYPE_REMOTE_SUBMIX: the virtual submix used by audio policies. */
    val isVirtual: Boolean
        get() = type == 25
}
