package io.github.realeo1704.volumemixershizuku.shizuku

import android.media.AudioDeviceAttributes
import android.media.AudioDeviceInfo

/*
 * Small helpers shared by the user service and its nested route applier.
 * They live at file scope because nested classes cannot see private members of the
 * enclosing class in Kotlin without qualification.
 */

internal fun Throwable.describeFailure(): String = buildString {
    append(javaClass.simpleName)
    message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
}

internal fun buildDeviceAttributes(type: Int, address: String): AudioDeviceAttributes? =
    runCatching {
            AudioDeviceAttributes::class
                .java
                .getConstructor(Int::class.javaPrimitiveType, String::class.java)
                .newInstance(type, address)
        }
        .getOrNull()

/** Outputs a mix can actually be registered for; virtual/bus devices are excluded. */
internal fun AudioDeviceInfo.isRoutableSink(): Boolean =
    !isSource &&
        type != AudioDeviceInfo.TYPE_REMOTE_SUBMIX &&
        type != AudioDeviceInfo.TYPE_TELEPHONY

internal fun AudioDeviceInfo.outputDisplayName(): String {
    val product = productName?.toString()?.trim()?.takeUnless { it.isEmpty() || it == "null" }
    return when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> product ?: "Bluetooth"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset"
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB audio"
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI"
        else -> product ?: "Output $id"
    }
}
