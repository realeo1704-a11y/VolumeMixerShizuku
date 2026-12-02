package io.github.realeo1704.volumemixershizuku.data

import android.content.Context

/** Stores the last volume selected per Android UID. UID is stable for an installed package. */
class VolumePreferences(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("per_app_volumes", Context.MODE_PRIVATE)

    fun loadAll(): Map<Int, Float> = buildMap {
        for ((key, value) in prefs.all) {
            if (!key.startsWith(KEY_PREFIX) || value !is Float) continue
            val uid = key.removePrefix(KEY_PREFIX).toIntOrNull() ?: continue
            put(uid, value.coerceIn(0f, 1f))
        }
    }

    fun set(uid: Int, volume: Float) {
        prefs.edit().putFloat(KEY_PREFIX + uid, volume.coerceIn(0f, 1f)).apply()
    }

    private companion object {
        const val KEY_PREFIX = "uid_"
    }
}
