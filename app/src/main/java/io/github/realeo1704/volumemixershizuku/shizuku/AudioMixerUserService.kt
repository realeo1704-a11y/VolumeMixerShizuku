package io.github.realeo1704.volumemixershizuku.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.Process
import android.util.Log
import io.github.realeo1704.volumemixershizuku.BuildConfig
import io.github.realeo1704.volumemixershizuku.IAudioMixerService
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Method

/**
 * Runs inside Shizuku as UID 2000 (shell). It deliberately has no Android Service
 * declaration: Shizuku loads this exact class through app_process and exposes its binder.
 *
 * The first public constructor is the one used by recent Shizuku versions, which inject
 * a package Context. The no-arg fallback keeps compatibility with older Shizuku builds.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
class AudioMixerUserService(private val injectedContext: Context?) : IAudioMixerService.Stub() {

    constructor() : this(null)

    private val context: Context by lazy { injectedContext ?: createSystemContext() }
    private val packageManager: PackageManager by lazy { context.packageManager }
    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: throw IllegalStateException("AudioManager unavailable")
    }

    private val volumeByUid = HashMap<Int, Float>()
    private val lastAppliedByPlayer = HashMap<Int, Float>()
    private val playedPlayers = HashSet<Int>()

    init {
        // UserService has no hidden-API enforcement, but this also protects devices
        // where an OEM/root manager keeps the process classified as an app.
        runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
            .onFailure { Log.w(TAG, "HiddenApiBypass init failed", it) }
    }

    @Synchronized
    override fun getSessions(): List<AudioSessionInfo> {
        enforceCaller()
        val configs = try {
            audioManager.activePlaybackConfigurations
        } catch (t: Throwable) {
            throw IllegalStateException("AudioService playback query failed: ${t.describe()}", t)
        }

        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).associateBy { it.id }
        }.getOrDefault(emptyMap())

        val sessions = ArrayList<AudioSessionInfo>(configs.size)
        for (config in configs) {
            val uid = config.callInt("getClientUid", "mClientUid")
            if (uid <= 0) continue

            val playerState = config.callInt("getPlayerState", "mPlayerState")
            if (playerState == PLAYER_STATE_RELEASED) continue
            if (!config.isMediaPlayback()) continue

            val playerId = config.callInt("getPlayerInterfaceId", "mPlayerIId")
            val isPlaying = playerState == PLAYER_STATE_STARTED
            if (isPlaying) playedPlayers += playerId
            // Idle/stopped players are leftovers. Keep paused only after actual playback.
            if (!isPlaying && (playerState != PLAYER_STATE_PAUSED || playerId !in playedPlayers)) continue

            val pid = config.callInt("getClientPid", "mClientPid")
            val targetVolume = volumeByUid[uid] ?: DEFAULT_VOLUME
            val proxy = config.callNoArg("getPlayerProxy")
            val controllable = proxy != null

            if (controllable && playerId >= 0 && lastAppliedByPlayer[playerId] != targetVolume) {
                // Do not touch the default multiplier: it lets players keep their own
                // in-app volume when the user never moved this app’s slider.
                if (targetVolume != DEFAULT_VOLUME && setProxyVolume(proxy, targetVolume)) {
                    lastAppliedByPlayer[playerId] = targetVolume
                }
            }

            val device = config.deviceDetails(outputs)
            val packageName = packageManager.getPackagesForUid(uid)
                ?.firstOrNull()
                ?: "uid:$uid"

            sessions += AudioSessionInfo(
                uid = uid,
                pid = pid,
                playerId = playerId,
                packageName = packageName,
                playerState = playerState,
                deviceId = device.first,
                deviceName = device.second,
                isPlaying = isPlaying,
                volumeControllable = controllable,
            )
        }
        return sessions
    }

    @Synchronized
    override fun setUidVolume(uid: Int, volume: Float) {
        enforceCaller()
        require(uid > 0) { "Invalid UID" }
        val target = volume.coerceIn(0f, 1f)
        volumeByUid[uid] = target

        try {
            val configs = audioManager.activePlaybackConfigurations
            for (config in configs) {
                if (config.callInt("getClientUid", "mClientUid") != uid) continue
                val playerId = config.callInt("getPlayerInterfaceId", "mPlayerIId")
                val proxy = config.callNoArg("getPlayerProxy") ?: continue
                if (setProxyVolume(proxy, target)) {
                    if (playerId >= 0) lastAppliedByPlayer[playerId] = target
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not apply volume for uid=$uid", t)
            throw IllegalStateException("Volume update failed for UID $uid: ${t.describe()}", t)
        }
    }

    @Synchronized
    override fun getUidVolume(uid: Int): Float {
        enforceCaller()
        return volumeByUid[uid] ?: DEFAULT_VOLUME
    }

    override fun getCapabilities(): Int {
        enforceCaller()
        return CAP_PER_APP_VOLUME
    }

    @Synchronized
    override fun getOutputs(): List<AudioOutputInfo> {
        enforceCaller()
        return try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .distinctBy { it.id }
                .sortedBy { it.id }
                .map { AudioOutputInfo(id = it.id, type = it.type, name = it.displayName()) }
        } catch (t: Throwable) {
            throw IllegalStateException("Output enumeration failed: ${t.describe()}", t)
        }
    }

    override fun getDiagnostics(): String {
        enforceCaller()
        val activeCount = runCatching { audioManager.activePlaybackConfigurations.size }
            .fold({ it.toString() }, { "${it.javaClass.simpleName}: ${it.message}" })
        val outputCount = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).size
        }.fold({ it.toString() }, { "${it.javaClass.simpleName}: ${it.message}" })

        return buildString {
            appendLine("VolumeMixerShizuku UserService")
            appendLine("Service version: $SERVICE_VERSION")
            appendLine("Process UID: ${Process.myUid()}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Context package: ${runCatching { context.packageName }.getOrDefault("?")}")
            appendLine("Active playback configurations: $activeCount")
        appendLine("Media playback configurations: ${runCatching { audioManager.activePlaybackConfigurations.count { it.isMediaPlayback() } }.getOrDefault(-1)}")
            appendLine("Output devices: $outputCount")
            appendLine("UIDs with custom volume: ${volumeByUid.size}")
            appendLine("Capabilities: ${getCapabilities()}")
            append("Per-app routing: unsupported by stock AudioService")
        }
    }

    private fun enforceCaller() {
        val caller = Binder.getCallingUid()
        if (caller == Process.myUid()) return
        val packages = runCatching { packageManager.getPackagesForUid(caller) }.getOrNull()
        if (packages?.contains(BuildConfig.APPLICATION_ID) != true) {
            throw SecurityException("Caller UID $caller is not ${BuildConfig.APPLICATION_ID}")
        }
    }

    private fun Any.isMediaPlayback(): Boolean {
        val attributes = callNoArg("getAudioAttributes") as? AudioAttributes ?: return true
        return attributes.usage == AudioAttributes.USAGE_MEDIA ||
            attributes.usage == AudioAttributes.USAGE_GAME
    }

    private fun setProxyVolume(proxy: Any, volume: Float): Boolean {
        val method = proxy.javaClass.methods.firstOrNull { candidate: Method ->
            candidate.name == "setVolume" &&
                candidate.parameterCount == 1 &&
                (candidate.parameterTypes[0] == Float::class.javaPrimitiveType ||
                    candidate.parameterTypes[0] == Float::class.java)
        } ?: run {
            Log.w(TAG, "No setVolume(float) on ${proxy.javaClass.name}")
            return false
        }

        return runCatching {
            method.isAccessible = true
            method.invoke(proxy, volume)
            true
        }.onFailure {
            Log.w(TAG, "PlayerProxy.setVolume failed", it)
        }.getOrDefault(false)
    }

    private fun Any.callNoArg(methodName: String): Any? {
        val method = javaClass.methods.firstOrNull {
            it.name == methodName && it.parameterCount == 0
        } ?: return null
        return runCatching {
            method.isAccessible = true
            method.invoke(this)
        }.getOrNull()
    }

    private fun Any.callInt(methodName: String, fieldName: String): Int {
        val fromMethod = callNoArg(methodName) as? Int
        if (fromMethod != null) return fromMethod

        var type: Class<*>? = javaClass
        while (type != null) {
            try {
                val field = type.getDeclaredField(fieldName)
                field.isAccessible = true
                return field.get(this) as? Int ?: PLAYER_UID_INVALID
            } catch (_: NoSuchFieldException) {
                type = type.superclass
            } catch (_: Throwable) {
                break
            }
        }
        return PLAYER_UID_INVALID
    }

    private fun Any.deviceDetails(outputs: Map<Int, AudioDeviceInfo>): Pair<Int, String> {
        val info = runCatching { callNoArg("getAudioDeviceInfo") as? AudioDeviceInfo }.getOrNull()
        if (info != null) return info.id to info.displayName()

        val id = runCatching {
            var type: Class<*>? = javaClass
            var value: Int? = null
            while (type != null && value == null) {
                try {
                    val field = type.getDeclaredField("mDeviceId")
                    field.isAccessible = true
                    value = field.getInt(this)
                } catch (_: NoSuchFieldException) {
                    type = type.superclass
                }
            }
            value
        }.getOrNull() ?: 0

        return id to (outputs[id]?.displayName().orEmpty())
    }

    private fun AudioDeviceInfo.displayName(): String {
        val product = productName?.toString()?.trim()
            ?.takeUnless { it.isEmpty() || it == "null" }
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

    private fun Throwable.describe(): String = buildString {
        append(javaClass.simpleName)
        message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
    }

    private fun createSystemContext(): Context {
        val activityThreadClass = Class.forName("android.app.ActivityThread")
        val activityThread = activityThreadClass.getMethod("systemMain").invoke(null)
        return activityThreadClass.getMethod("getSystemContext").invoke(activityThread) as Context
    }

    private companion object {
        const val TAG = "VolumeMixerUserService"
        const val SERVICE_VERSION = 1
        const val DEFAULT_VOLUME = 1f
        const val PLAYER_STATE_RELEASED = 0
    const val PLAYER_STATE_PAUSED = 3
        const val PLAYER_STATE_STARTED = 2
        const val PLAYER_UID_INVALID = -1
        const val CAP_PER_APP_VOLUME = 1
    }
}