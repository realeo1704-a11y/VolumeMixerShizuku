package io.github.realeo1704.volumemixershizuku.data

import android.content.Context

/**
 * Remembers the output the user pinned for every app, keyed by UID.
 *
 * The shell service keeps its routes while it runs, but it is recreated when Shizuku restarts or
 * when the service version changes. Re-applying what is stored here is what makes the mixer come
 * back as the user left it instead of asking to route everything again.
 */
class RoutePreferences(context: Context) {

    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** UID -> "type/address" of the chosen output. */
    fun loadAll(): Map<Int, String> =
        prefs.all
            .mapNotNull { (key, value) ->
                val uid = key.removePrefix(KEY_PREFIX).toIntOrNull() ?: return@mapNotNull null
                val target = value as? String ?: return@mapNotNull null
                uid to target
            }
            .toMap()

    fun save(uid: Int, type: Int, address: String) {
        prefs.edit().putString(KEY_PREFIX + uid, type.toString() + "/" + address).apply()
    }

    fun remove(uid: Int) {
        prefs.edit().remove(KEY_PREFIX + uid).apply()
    }

    private companion object {
        const val NAME = "app_routes"
        const val KEY_PREFIX = "route_"
    }
}
