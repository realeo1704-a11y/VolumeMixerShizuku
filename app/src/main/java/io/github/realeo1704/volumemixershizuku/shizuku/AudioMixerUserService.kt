package io.github.realeo1704.volumemixershizuku.shizuku

import android.annotation.SuppressLint
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiopolicy.AudioMix
import android.media.audiopolicy.AudioMixingRule
import android.media.audiopolicy.AudioPolicy
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.util.Log
import io.github.realeo1704.volumemixershizuku.BuildConfig
import io.github.realeo1704.volumemixershizuku.IAudioMixerService
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Runs inside Shizuku as UID 2000 (shell). It deliberately has no Android Service declaration:
 * Shizuku loads this exact class through app_process and exposes its binder.
 *
 * The first public constructor is the one used by recent Shizuku versions, which inject a package
 * Context. The no-arg fallback keeps compatibility with older Shizuku builds.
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

    /**
     * UID -> "type/address" of the output chosen by the user. The address matters: two Bluetooth
     * sinks share TYPE_BLUETOOTH_A2DP and must stay distinguishable.
     */
    private val routeByUid = LinkedHashMap<Int, String>()
    private val routeAppliers = HashMap<Int, UidRouteApplier>()

    /** Foreground package per UID, from UsageStats. Used only for UIDs without media playback. */
    private val foregroundPackages = HashMap<Int, String>()
    private var lastBackgroundPackages = System.currentTimeMillis()

    @Volatile private var focusPolicy: AudioPolicy? = null
    @Volatile private var focusLooper: Looper? = null
    @Volatile private var focusException: String? = null
    @Volatile private var lastFocusEvent: String? = null
    private var lastMediaOutput: Pair<Int, String> = 0 to ""
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    init {
        // UserService has no hidden-API enforcement, but this also protects devices
        // where an OEM/root manager keeps the process classified as an app.
        runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
            .onFailure { Log.w(TAG, "HiddenApiBypass init failed", it) }
    }

    private var clientToken: IBinder? = null
    private var idleShutdown: Runnable? = null

    /**
     * The app hands over a binder that dies with it.
     *
     * The service runs in Shizuku daemon mode, so losing that binder must not tear the audio state
     * down: routes and the focus policy keep working while the user listens in another app. The
     * process stops by itself only when the app is gone and nothing is pinned, or when Shizuku
     * unbinds it.
     */
    @Synchronized
    override fun attachClient(token: IBinder?) {
        if (token == null) return
        idleShutdown?.let {
            mainHandler.removeCallbacks(it)
            idleShutdown = null
        }
        if (clientToken === token) return
        clientToken = token
        runCatching {
                token.linkToDeath(
                    {
                        Log.i(TAG, "Client died, keeping routes alive")
                        onClientGone()
                    },
                    0)
            }
            .onFailure { Log.w(TAG, "Cannot watch the client binder", it) }
    }

    @Synchronized
    private fun onClientGone() {
        clientToken = null
        if (routeAppliers.isEmpty() && focusPolicy == null) scheduleIdleShutdown()
    }

    /** Releases an idle shell process the app forgot about, without touching audio state. */
    private fun scheduleIdleShutdown() {
        idleShutdown?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            synchronized(this) {
                if (clientToken == null && routeAppliers.isEmpty() && focusPolicy == null) {
                    Log.i(TAG, "No client and no audio state left, releasing the shell process")
                    shutdown()
                }
            }
        }
        idleShutdown = task
        mainHandler.postDelayed(task, IDLE_SHUTDOWN_MS)
    }

    @Synchronized
    private fun shutdown() {
        runCatching {
                routeAppliers.values.forEach { it.release() }
                routeAppliers.clear()
                routingPolicy?.let { runCatching { unregisterPolicy(it) } }
                focusPolicy?.let { runCatching { unregisterPolicy(it) } }
            }
            .onFailure { Log.w(TAG, "Cleanup failed", it) }
        Runtime.getRuntime().halt(0)
    }

    // ---------------------------------------------------------------------
    // Playback sessions and per-app volume
    // ---------------------------------------------------------------------

    @Synchronized
    override fun getSessions(): List<AudioSessionInfo> {
        enforceCaller()
        val configs =
            try {
                audioManager.activePlaybackConfigurations
            } catch (t: Throwable) {
                throw IllegalStateException(
                    "AudioService playback query failed: ${t.describeFailure()}", t)
            }

        val outputs =
            runCatching {
                    audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).associateBy { it.id }
                }
                .getOrDefault(emptyMap())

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
            if (!isPlaying && (playerState != PLAYER_STATE_PAUSED || playerId !in playedPlayers))
                continue

            val pid = config.callInt("getClientPid", "mClientPid")
            val targetVolume = volumeByUid[uid] ?: DEFAULT_VOLUME
            val proxy = config.callNoArg("getPlayerProxy")
            val controllable = proxy != null

            if (controllable && playerId >= 0 && lastAppliedByPlayer[playerId] != targetVolume) {
                // Do not touch the default multiplier: it lets players keep their own
                // in-app volume when the user never moved the slider of this app.
                if (targetVolume != DEFAULT_VOLUME && setProxyVolume(proxy, targetVolume)) {
                    lastAppliedByPlayer[playerId] = targetVolume
                }
            }

            val device = config.deviceDetails(outputs)
            val packageName = packageManager.getPackagesForUid(uid)?.firstOrNull() ?: "uid:$uid"

            sessions +=
                AudioSessionInfo(
                    isOwnProcess = uid == Process.myUid(),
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
                // The service's own silent route tracks must never be touched.
                if (uid == Process.myUid()) continue
                val playerId = config.callInt("getPlayerInterfaceId", "mPlayerIId")
                val proxy = config.callNoArg("getPlayerProxy") ?: continue
                if (setProxyVolume(proxy, target)) {
                    if (playerId >= 0) lastAppliedByPlayer[playerId] = target
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not apply volume for uid=$uid", t)
            throw IllegalStateException(
                "Volume update failed for UID $uid: ${t.describeFailure()}", t)
        }
    }

    @Synchronized
    override fun getUidVolume(uid: Int): Float {
        enforceCaller()
        return volumeByUid[uid] ?: DEFAULT_VOLUME
    }

    override fun getCapabilities(): Int {
        enforceCaller()
        return CAP_PER_APP_VOLUME or CAP_PER_APP_ROUTING or CAP_SIMULTANEOUS_PLAYBACK
    }

    @Synchronized
    override fun getOutputs(): List<AudioOutputInfo> {
        enforceCaller()
        return try {
            audioManager
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                // Only sinks a policy mix can host are routing targets: telephony, remote
                // submix and echo reference devices cannot be moved by a uid affinity.
                .filter { it.isRoutableSink() }
                .distinctBy { it.id }
                .sortedBy { it.id }
                .map {
                    AudioOutputInfo(
                        id = it.id,
                        type = it.type,
                        name = it.outputDisplayName(),
                        address = runCatching { it.address }.getOrDefault(""),
                    )
                }
        } catch (t: Throwable) {
            throw IllegalStateException("Output enumeration failed: ${t.describeFailure()}", t)
        }
    }

    // ---------------------------------------------------------------------
    // Per-app output routing
    // ---------------------------------------------------------------------

    /**
     * Moves one app to another output device.
     *
     * Two framework mechanisms are combined, both usable by the shell UID because it holds
     * MODIFY_AUDIO_ROUTING:
     * 1. A dynamic AudioPolicy exposing one re-rendering mix per output device, so that every
     *    device is a valid target, plus AudioPolicy.setUidDeviceAffinity, the only per-UID routing
     *    primitive of Android. The affinity works by excluding the UID from the mixes routed to the
     *    other devices.
     * 2. A dedicated AudioTrack whose preferred device is the selected output, so that the player
     *    created while the affinity is active is bound to that device.
     *
     * The second player can only be created while the target app has no media player, which is why
     * the UI asks the user to toggle playback before applying a route.
     */
    @Synchronized
    override fun setUidRoute(
        uid: Int,
        deviceType: Int,
        deviceAddress: String?,
        volume: Float,
    ): RouteStatusInfo {
        enforceCaller()
        require(uid > 0) { "Invalid UID" }
        require(uid != Process.myUid()) { "The shell service cannot route itself" }

        val device =
            findOutput(deviceType, deviceAddress.orEmpty())
                ?: return run {
                    Log.w(TAG, "Output $deviceType/$deviceAddress is not connected")
                    failedRoute(ROUTE_UNSUPPORTED, "Device $deviceType is not available")
                }

        val deviceKey = "${device.type}/${device.address}"
        val current = routeByUid[uid]
        if (current == deviceKey) return describeRoute(uid)

        // A sink plugged in after the policy was built has no mix yet, so the policy is
        // rebuilt: this is what makes a Bluetooth speaker picked mid-session routable.
        // The rebuild re-registers every other app's affinity as well, so mixing two
        // routes on two outputs does not drop the first one.
        val policy =
            ensureRoutingPolicy(force = (device.type to device.address) !in routingKeys)
                ?: return failedRoute(
                    ROUTE_UNSUPPORTED, lastRouteError ?: "Audio policy unavailable")

        val applier =
            UidRouteApplier(
                uid = uid,
                device = device,
                audioManager = audioManager,
                initialPolicy = policy,
                volume = volume.coerceIn(0f, 1f),
            )
        if (!applier.prepare(hasPlayer = hasMediaPlayer(uid))) {
            applier.release()
            return failedRoute(ROUTE_FAILED, applier.error ?: "Route preparation failed")
        }
        if (!applier.bind()) {
            applier.release()
            return failedRoute(ROUTE_FAILED, applier.error ?: "Device binding failed")
        }

        // Replacing a live route: drop the affinity first, then release the silent track,
        // otherwise the app would fall back to the system route for a moment.
        routeAppliers.remove(uid)?.release()
        routeAppliers[uid] = applier
        routeByUid[uid] = deviceKey
        // A player that is already running keeps its track: restart it so the output is
        // picked up now instead of at the next manual pause/play.
        val restarted = runCatching { restartPlayback(uid, useGlobalKeys = false) }.getOrDefault(false)
        Log.i(
            TAG,
            "Route uid=$uid -> ${device.outputDisplayName()} (${device.type}/${device.address}) restarted=$restarted")
        Log.i(TAG, "Policy status after affinity: ${policy.status}")
        return describeRoute(uid)
    }

    @Synchronized
    override fun clearUidRoute(uid: Int): RouteStatusInfo {
        enforceCaller()
        routeAppliers.remove(uid)?.release()
        routeByUid.remove(uid)
        return describeRoute(uid)
    }

    /**
     * A route chosen while the app already has a player is only honoured by the *next*
     * AudioTrack: pause, wait for the old track to disappear, play again. The app's own
     * media session is used when it exposes one, otherwise the global media keys.
     */
    @Synchronized
    override fun restartUidPlayback(uid: Int): RouteStatusInfo {
        enforceCaller()
        require(uid > 0) { "Invalid UID" }
        val restarted = runCatching { restartPlayback(uid, useGlobalKeys = true) }.getOrDefault(false)
        Log.i(TAG, "Restart playback uid=$uid -> $restarted")
        val status = describeRoute(uid)
        return if (restarted) {
            status
        } else {
            status.copy(note = "Avvia la riproduzione nell'app e riprova")
        }
    }

    @Synchronized
    override fun getRouteStatus(): List<RouteStatusInfo> {
        enforceCaller()
        val configs =
            runCatching { audioManager.activePlaybackConfigurations }.getOrNull() ?: emptyList()
        val mediaUids =
            configs
                .mapNotNull {
                    if (!it.isMediaPlayback()) {
                        null
                    } else {
                        it.callInt("getClientUid", "mClientUid").takeIf { id -> id > 0 }
                    }
                }
                .toSet()
        lastMediaOutput = currentMediaOutput()

        return routeByUid.keys.sorted().map { describeRoute(it) }
    }

    @Synchronized
    override fun setSimultaneousPlayback(enabled: Boolean): String {
        enforceCaller()
        if (!enabled) {
            val policy = focusPolicy ?: return "Focus policy was not active"
            focusPolicy = null
            return runCatching {
                    unregisterPolicy(policy)
                    "Focus policy unregistered"
                }
                .getOrElse { "Unregister failed: ${it.describeFailure()}" }
        }
        if (focusPolicy != null) return "Focus policy already active"

        val error = registerFocusPolicy()
        return error ?: "Focus policy active"
    }

    override fun getSimultaneousPlayback(): Boolean = focusPolicy != null

    /** Numeric equivalent of AudioManager.SUCCESS (hidden? no: it is public). */
    private fun registerPolicy(policy: AudioPolicy): Int =
        callHidden("registerAudioPolicy", audioManager, policy) as? Int ?: REGISTER_FAILED

    private fun unregisterPolicy(policy: AudioPolicy) {
        callHidden("unregisterAudioPolicy", audioManager, policy)
    }

    /**
     * Calls a hidden instance method of AudioManager by name.
     *
     * The method is located by name and arity instead of by exact descriptor: OEM ROMs occasionally
     * change or remove the trailing AudioPolicy parameter, and a name-based lookup keeps working as
     * long as one overload accepts the same argument count.
     */
    private fun callHidden(name: String, receiver: Any, vararg args: Any?): Any? {
        val method =
            findHidden(receiver.javaClass, name, args.size)
                ?: throw NoSuchMethodException("AudioManager.$name/$" + "{args.size}")
        method.isAccessible = true
        return method.invoke(receiver, *args)
    }

    private fun findHidden(type: Class<*>, name: String, arity: Int): Method? {
        var current: Class<*>? = type
        while (current != null) {
            current.declaredMethods
                .firstOrNull { it.name == name && it.parameterTypes.size == arity }
                ?.let {
                    return it
                }
            current = current.superclass
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Routing helpers
    // ---------------------------------------------------------------------

    @Volatile private var lastRouteError: String? = null
    private var routingPolicy: AudioPolicy? = null
    /** (type, address) of every sink the current policy holds a mix for. */
    private var routingKeys: Set<Pair<Int, String>> = emptySet()

    /**
     * Pauses and resumes the app so it drops the current AudioTrack and creates a new
     * one: a route is honoured only by the player that starts *after* it is applied.
     *
     * The app's own media session is targeted when the shell process can build a
     * MediaSessionManager. When it cannot (the process has no framework bootstrap),
     * `cmd media_session` is used instead, which acts on the session the system deems
     * active: safe for the manual button, and for the automatic case only when the app
     * is the only one playing.
     */
    private fun restartPlayback(uid: Int, useGlobalKeys: Boolean): Boolean {
        val controllers = runCatching { playingControllers(uid) }.getOrNull().orEmpty()
        if (controllers.isNotEmpty()) {
            controllers.forEach { controller ->
                runCatching { controller.transportControls.pause() }
            }
            Thread.sleep(TRACK_REBUILD_DELAY_MS)
            controllers.forEach { controller ->
                runCatching { controller.transportControls.play() }
            }
            return true
        }
        if (!useGlobalKeys && !isSolePlayer(uid)) return false
        if (!dispatchShellMediaKey("pause")) return false
        Thread.sleep(TRACK_REBUILD_DELAY_MS)
        dispatchShellMediaKey("play")
        return true
    }

    /**
     * Playing sessions owned by the packages of [uid]. `getActiveSessions(null)` needs
     * MEDIA_CONTENT_CONTROL, which the shell UID holds. The MediaSessionManager itself
     * cannot always be built in a Shizuku process: callers fall back to the shell command.
     */
    private fun playingControllers(uid: Int): List<MediaController> {
        val manager =
            context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return emptyList()
        val packages = packageManager.getPackagesForUid(uid)?.toSet().orEmpty()
        if (packages.isEmpty()) return emptyList()
        return manager.getActiveSessions(null).filter { controller ->
            controller.packageName in packages &&
                controller.playbackState?.state == PlaybackState.STATE_PLAYING
        }
    }
    /** True when [uid] is the only app with a media player that is running right now. */
    private fun isSolePlayer(uid: Int): Boolean {
        val configs =
            runCatching { audioManager.activePlaybackConfigurations }.getOrNull() ?: return false
        val playing =
            configs.filter { config ->
                config.isMediaPlayback() &&
                    config.callInt("getPlayerState", "mPlayerState") == PLAYER_STATE_STARTED
            }
        return playing.size == 1 && playing.first().callInt("getClientUid", "mClientUid") == uid
    }

    /** Media keys through the shell command: no framework bootstrap required. */
    private fun dispatchShellMediaKey(key: String): Boolean =
        runCatching {
                val process =
                    ProcessBuilder("/system/bin/cmd", "media_session", "dispatch", key)
                        .redirectErrorStream(true)
                        .start()
                process.waitFor(2, TimeUnit.SECONDS)
                true
            }
            .onFailure { Log.w(TAG, "Media key $key failed", it) }
            .getOrDefault(false)

    private fun findOutput(type: Int, address: String): AudioDeviceInfo? {
        val devices =
            runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
                .getOrDefault(emptyArray())
        return devices.firstOrNull {
            it.isRoutableSink() && it.type == type && (address.isBlank() || it.address == address)
        } ?: devices.firstOrNull { it.isRoutableSink() && it.type == type }
    }

    /** One re-rendering mix per output: Android only routes UIDs to devices served by a mix. */
    private fun ensureRoutingPolicy(force: Boolean = false): AudioPolicy? {
        val existing = routingPolicy
        if (!force && existing != null && existing.status == AudioPolicy.POLICY_STATUS_REGISTERED)
            return existing
        if (force && existing != null && existing.status == AudioPolicy.POLICY_STATUS_REGISTERED) {
            runCatching { unregisterPolicy(existing) }
                .onFailure { Log.w(TAG, "Old routing policy could not be unregistered", it) }
        }
        routingPolicy = null
        lastRouteError = null

        val devices =
            runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
                .getOrElse {
                    lastRouteError = "Output enumeration failed: ${it.describeFailure()}"
                    return null
                }
        val sinks =
            devices
                .filter { it.isRoutableSink() }
                .distinctBy { it.type to it.address }
                .sortedBy { it.id }
                .take(MAX_ROUTABLE_DEVICES)
        if (sinks.isEmpty()) {
            lastRouteError = "No routable output advertised by the audio HAL"
            return null
        }

        val mixes =
            sinks.mapNotNull { device ->
                runCatching {
                        val ruleBuilder = AudioMixingRule.Builder()
                        val mediaAttributes =
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
                        ruleBuilder.addRule(
                            mediaAttributes, AudioMixingRule.RULE_MATCH_ATTRIBUTE_USAGE)
                        val gameAttributes =
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()
                        ruleBuilder.addRule(
                            gameAttributes, AudioMixingRule.RULE_MATCH_ATTRIBUTE_USAGE)
                        val mixingRule = ruleBuilder.build()
                        val format =
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(MIX_SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build()
                        val mixBuilder = AudioMix.Builder(mixingRule)
                        mixBuilder.setFormat(format)
                        mixBuilder.setRouteFlags(AudioMix.ROUTE_FLAG_RENDER)
                        mixBuilder.setDevice(device)
                        mixBuilder.build()
                    }
                    .onFailure {
                        Log.w(TAG, "Mix for ${device.outputDisplayName()} not supported", it)
                    }
                    .getOrNull()
            }
        if (mixes.isEmpty()) {
            lastRouteError = "No output accepts a dynamic audio mix"
            return null
        }

        val policy =
            runCatching {
                    val builder = AudioPolicy.Builder(context)
                    builder.setLooper(Looper.getMainLooper())
                    mixes.forEach { builder.addMix(it) }
                    builder.build()
                }
                .getOrElse {
                    lastRouteError = "Policy build failed: ${it.describeFailure()}"
                    return null
                }

        val status =
            runCatching { registerPolicy(policy) }
                .getOrElse {
                    lastRouteError = "Policy registration failed: ${it.describeFailure()}"
                    return null
                }
        if (status != REGISTER_OK) {
            lastRouteError = "registerAudioPolicy returned $status"
            return null
        }
        Log.i(TAG, "Routing policy registered with ${mixes.size} mixes")
        routingKeys = sinks.map { it.type to it.address }.toSet()
        routingPolicy = policy
        // The new policy owns new mixes: every existing route is re-registered on it and
        // gets its silent track back, otherwise the app routed first would fall back to
        // the system output as soon as a second device is added.
        routeAppliers.values.forEach { it.rebind(policy) }
        return policy
    }

    private fun registerFocusPolicy(): String? {
        focusException = null
        val looper = Looper.getMainLooper()
        val policy =
            runCatching {
                    val builder = AudioPolicy.Builder(context)
                    builder.setLooper(looper)
                    builder.setIsAudioFocusPolicy(true)
                    builder.setAudioPolicyFocusListener(AutoGrantFocusListener())
                    builder.build()
                }
                .getOrElse {
                    focusException = "Focus policy build failed: ${it.describeFailure()}"
                    return focusException
                }
        val status =
            runCatching { registerPolicy(policy) }
                .getOrElse {
                    focusException = "Focus policy registration failed: ${it.describeFailure()}"
                    return focusException
                }
        if (status != REGISTER_OK) {
            focusException = "Focus policy rejected by AudioService ($status)"
            return focusException
        }
        focusLooper = looper
        focusPolicy = policy
        Log.i(TAG, "Focus policy registered")
        return null
    }

    /** Output Android would pick for media right now, best effort and never throwing. */
    private fun currentMediaOutput(): Pair<Int, String> =
        runCatching {
                val attributes =
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                val device =
                    runCatching {
                            callHidden("getDevicesForAttributes", audioManager, attributes)
                                as? List<*>
                        }
                        .getOrNull()
                        ?.firstOrNull()
                if (device is AudioDeviceAttributes)
                    return@runCatching device.type to device.address
                if (device is AudioDeviceInfo) return@runCatching device.type to device.address

                val legacyMask =
                    findHidden(audioManager.javaClass, "getDevicesForStream", 1)
                        ?.invoke(audioManager, AudioManager.STREAM_MUSIC) as? Int ?: 0
                val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val match =
                    outputs.firstOrNull {
                        it.type != AudioDeviceInfo.TYPE_REMOTE_SUBMIX &&
                            deviceMask(it.type) and legacyMask != 0
                    }
                if (match != null) match.type to match.address else 0 to ""
            }
            .getOrDefault(0 to "")

    private fun foregroundTargets(mediaUids: Set<Int>): Set<Int> {
        val now = System.currentTimeMillis()
        if (now - lastBackgroundPackages > BACKGROUND_REFRESH_MS) {
            lastBackgroundPackages = now
            val stats =
                context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                    ?: return emptySet()
            val windowStart = now - (BACKGROUND_WINDOW_MIN / 60) * 60_000L
            foregroundPackages.clear()
            runCatching {
                    stats
                        .queryUsageStats(UsageStatsManager.INTERVAL_DAILY, windowStart, now)
                        .orEmpty()
                        .filter { it.lastTimeUsed >= windowStart }
                        .groupBy { it.packageName }
                        .forEach { (packageName, entries) ->
                            val uid = uidForPackage(packageName)
                            val lastUsed = entries.maxOf { it.lastTimeUsed }
                            if (uid > 0 &&
                                (foregroundPackages[uid] == null ||
                                    lastUsed > now - BACKGROUND_WINDOW_MIN * 60_000L)) {
                                foregroundPackages[uid] = packageName
                            }
                        }
                }
                .onFailure { Log.w(TAG, "UsageStats query failed", it) }
        }
        return foregroundPackages.keys.filter { it != Process.myUid() && it !in mediaUids }.toSet()
    }

    private fun uidForPackage(packageName: String): Int =
        runCatching { packageManager.getApplicationInfo(packageName, 0).uid }.getOrDefault(0)

    /** Grants every media focus request: this is what keeps two players alive at once. */
    private inner class AutoGrantFocusListener : AudioPolicy.AudioPolicyFocusListener() {
        override fun onAudioFocusRequest(afi: AudioFocusInfo, requestResult: Int) {
            lastFocusEvent = "request ${afi.packageName}"
            if (afi.uid == Process.myUid()) return
            mainHandler.post { grant(afi) }
        }

        private fun grant(afi: AudioFocusInfo) {
            val active = focusPolicy ?: return
            val granted =
                runCatching {
                        callHidden(
                            "setFocusRequestResult",
                            audioManager,
                            afi,
                            AudioManager.AUDIOFOCUS_REQUEST_GRANTED,
                            active)
                    }
                    .onFailure { focusException = "setFocusRequestResult: ${it.describeFailure()}" }
                    .getOrNull() as? Int
            if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                runCatching {
                        callHidden(
                            "dispatchFocusChange",
                            audioManager,
                            afi,
                            AudioManager.AUDIOFOCUS_GAIN,
                            active)
                    }
                    .onFailure {
                        focusException = "dispatchAudioFocusChange: ${it.describeFailure()}"
                    }
            }
        }

        override fun onAudioFocusAbandon(afi: AudioFocusInfo) {
            lastFocusEvent = "abandon ${afi.packageName}"
        }
    }

    private fun hasMediaPlayer(uid: Int): Boolean =
        runCatching {
                audioManager.activePlaybackConfigurations.any {
                    it.callInt("getClientUid", "mClientUid") == uid &&
                        it.callInt("getPlayerState", "mPlayerState") != PLAYER_STATE_RELEASED
                }
            }
            .getOrDefault(false)

    private fun describeRoute(uid: Int): RouteStatusInfo {
        val applier = routeAppliers[uid]
        val packages = packageManager.getPackagesForUid(uid)
        val packageName = packages?.firstOrNull() ?: "uid:$uid"
        val label =
            packages?.firstOrNull()?.let { name ->
                runCatching {
                        packageManager
                            .getApplicationLabel(packageManager.getApplicationInfo(name, 0))
                            .toString()
                    }
                    .getOrDefault(name)
            } ?: "UID $uid"

        val hasPlayer = hasMediaPlayer(uid)
        val target = applier?.let { findOutput(it.deviceType, it.deviceAddress) }
        lastMediaOutput = currentMediaOutput()

        val state =
            when {
                applier == null && routeByUid[uid] != null -> ROUTE_FAILED
                applier == null -> ROUTE_OK
                // A media player that already exists keeps its own track: the pinning track can
                // only be honoured after the app pauses and starts playback again.
                hasPlayer && applier.pinnedWhilePlayerExisted -> ROUTE_PENDING_MEDIA
                else -> ROUTE_ACTIVE
            }
        val note =
            when (state) {
                ROUTE_PENDING_MEDIA -> "Pause and play again in this app to move it"
                ROUTE_ACTIVE -> "Pinned to the selected output"
                ROUTE_FAILED -> lastRouteError ?: "The route could not be applied"
                else -> ""
            }
        return RouteStatusInfo(
            uid = uid,
            packageName = packageName,
            label = label,
            state = state,
            currentDeviceType = lastMediaOutput.first,
            currentDeviceName = lastMediaOutput.second,
            targetDeviceType = target?.type ?: 0,
            targetDeviceName = target?.outputDisplayName().orEmpty(),
            targetDeviceAddress = target?.address.orEmpty(),
            needsRestart = state == ROUTE_PENDING_MEDIA || state == ROUTE_PENDING_SEPARATE_TRACK,
            note = note,
        )
    }

    private fun failedRoute(state: Int, message: String): RouteStatusInfo {
        lastRouteError = message
        return RouteStatusInfo(
            uid = 0,
            packageName = "",
            label = "",
            state = state,
            currentDeviceType = lastMediaOutput.first,
            currentDeviceName = lastMediaOutput.second,
            targetDeviceType = 0,
            targetDeviceName = "",
            targetDeviceAddress = "",
            needsRestart = state == ROUTE_FAILED,
            note = message,
        )
    }

    override fun getDiagnostics(): String {
        enforceCaller()
        val activeCount =
            runCatching { audioManager.activePlaybackConfigurations.size }
                .fold({ it.toString() }, { "${it.javaClass.simpleName}: ${it.message}" })
        val outputCount =
            runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).size }
                .fold({ it.toString() }, { "${it.javaClass.simpleName}: ${it.message}" })
        val usageStats =
            runCatching {
                    packageManager.checkPermission(
                        "android.permission.PACKAGE_USAGE_STATS", context.packageName)
                }
                .getOrDefault(-1)
        val statuses =
            runCatching {
                    audioManager.activePlaybackConfigurations
                        .filter { it.isMediaPlayback() }
                        .groupBy { it.callInt("getClientUid", "mClientUid") }
                        .entries
                        .joinToString("\n") { (id, configs) ->
                            "  uid $id: ${configs.size} player(s), state ${configs.joinToString { c -> c.callInt("getPlayerState", "mPlayerState").toString() }}"
                        }
                }
                .getOrElse { "  ${it.describeFailure()}" }

        return buildString {
            appendLine("VolumeMixerShizuku UserService")
            appendLine("Service version: $SERVICE_VERSION")
            appendLine("Process UID: ${Process.myUid()}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Context package: ${runCatching { context.packageName }.getOrDefault("?")}")
            appendLine("Active playback configurations: $activeCount")
            appendLine(
                "Media playback configurations: " +
                    runCatching {
                            audioManager.activePlaybackConfigurations.count { it.isMediaPlayback() }
                        }
                        .getOrDefault(-1),
            )
            appendLine("Output devices: $outputCount")
            appendLine("UIDs with custom volume: ${volumeByUid.size}")
            appendLine("Capabilities: ${getCapabilities()}")
            appendLine(
                "Routing policy: ${routingPolicy?.status ?: "none"} ${lastRouteError.orEmpty()}")
            appendLine(
                "Routed UIDs: ${routeByUid.entries.joinToString { "${it.key}->${it.value}" }}")
            appendLine(
                "Focus policy: ${if (focusPolicy == null) "off" else "on"} ${focusException.orEmpty()}")
            appendLine("Last focus event: ${lastFocusEvent.orEmpty()}")
            appendLine("Usage access: $usageStats (0 granted)")
            appendLine("Media output: ${lastMediaOutput.second} (${lastMediaOutput.first})")
            appendLine("Routes:")
            append(statuses)
        }
    }

    /**
     * State of one routed UID: the audio policy affinity plus the silent AudioTrack that pins the
     * app's next media player to the chosen device.
     */
    /**
     * State of one routed UID: the audio-policy affinity that makes the re-rendering mix of the
     * chosen device match this app, plus a silent player that keeps that mix alive.
     *
     * An AudioMix only exists while at least one player is routed into it, so the silent track is
     * what makes the route real: it is started once and then never restarted, because stopping it
     * would tear the mix down again.
     */
    private class UidRouteApplier(
        val uid: Int,
        val device: AudioDeviceInfo,
        private val audioManager: AudioManager,
        initialPolicy: AudioPolicy,
        private val volume: Float,
    ) {
        val deviceType: Int
            get() = device.type

        val deviceAddress: String
            get() = device.address

        /** True when a media player of the app was already alive while we pinned it. */
        var pinnedWhilePlayerExisted: Boolean = false
            private set

        var error: String? = null
            private set

        private var track: AudioTrack? = null
        private var affinitySet = false

        /** The policy currently holding the affinity; it changes when sinks come and go. */
        private var activePolicy: AudioPolicy = initialPolicy

        /**
         * Moves this route onto a rebuilt policy. The old mixes died with the old policy, so the
         * silent track is created again: a mix without players is dropped by AudioPolicyService and
         * the affinity would only apply to the next player.
         */
        fun rebind(next: AudioPolicy) {
            activePolicy = next
            releaseTrack()
            if (affinitySet) {
                affinitySet =
                    runCatching { activePolicy.setUidDeviceAffinity(uid, listOf(device)) }
                        .onFailure { error = "Re-affinity failed: ${it.describeFailure()}" }
                        .getOrDefault(false)
            }
            if (affinitySet) bind()
        }

        /** Keeps this UID out of the system route and inside the mix of the chosen device. */
        fun prepare(hasPlayer: Boolean): Boolean {
            pinnedWhilePlayerExisted = hasPlayer
            val devices = ArrayList<AudioDeviceInfo>(1).apply { add(device) }
            if (affinitySet) return true
            val ok =
                runCatching { activePolicy.setUidDeviceAffinity(uid, devices) }
                    .getOrElse {
                        error = "setUidDeviceAffinity failed: ${it.describeFailure()}"
                        false
                    }
            affinitySet = ok
            if (!ok && error == null)
                error = "setUidDeviceAffinity rejected ${device.outputDisplayName()}"
            return ok
        }

        /** Silent player whose presence keeps the device mix registered in AudioFlinger. */
        fun bind(): Boolean {
            if (!affinitySet) return false
            releaseTrack()
            val format =
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(MIX_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            val attributes =
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            val created =
                runCatching {
                        AudioTrack.Builder()
                            .setAudioFormat(format)
                            .setAudioAttributes(attributes)
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .setBufferSizeInBytes(MIX_SAMPLE_RATE)
                            .build()
                    }
                    .getOrElse {
                        error = "AudioTrack creation failed: ${it.describeFailure()}"
                        return false
                    }
            val accepted = runCatching { created.setPreferredDevice(device) }.getOrDefault(false)
            if (!accepted) {
                runCatching { created.release() }
                error = "setPreferredDevice rejected ${device.outputDisplayName()}"
                return false
            }
            val started =
                runCatching {
                        created.setVolume(volume)
                        created.play()
                    }
                    .isSuccess
            if (!started) {
                error = "AudioTrack start failed"
                runCatching { created.release() }
                return false
            }
            val owner = created
            runCatching { owner.setVolume(volume) }
                .onFailure { Log.w(TAG, "Silent track volume rejected", it) }
            track = owner
            return true
        }

        fun updateVolume(newVolume: Float) {
            runCatching { track?.setVolume(newVolume) }
                .onFailure { Log.w(TAG, "Silent track volume update failed", it) }
        }

        private fun releaseTrack() {
            val owner = track ?: return
            runCatching { owner.pause() }
            runCatching { owner.flush() }
            runCatching { owner.release() }
            track = null
        }

        fun release() {
            releaseTrack()
            if (affinitySet) {
                runCatching { activePolicy.removeUidDeviceAffinity(uid) }
                affinitySet = false
            }
        }
    }

    /** Bitmask of a single device type, mirroring AudioSystem.DEVICE_OUT_* (best effort). */
    private fun deviceMask(type: Int): Int =
        when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 0x2
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> 0x1
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> 0x4
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 0x8
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 0x10
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 0x80
            AudioDeviceInfo.TYPE_HDMI -> 0x100
            AudioDeviceInfo.TYPE_USB_DEVICE -> 0x4000
            AudioDeviceInfo.TYPE_USB_HEADSET -> 0x4000
            AudioDeviceInfo.TYPE_HEARING_AID -> 0x8000000
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> 0x2000000
            AudioDeviceInfo.TYPE_BLE_HEADSET -> 0x4000000
            else -> 0
        }

    /** Hidden constructor of AudioDeviceAttributes: usable because hidden APIs are exempted. */
    private fun Any.isMediaPlayback(): Boolean {
        val attributes = callNoArg("getAudioAttributes") as? AudioAttributes ?: return true
        return attributes.usage == AudioAttributes.USAGE_MEDIA ||
            attributes.usage == AudioAttributes.USAGE_GAME
    }

    private fun setProxyVolume(proxy: Any, volume: Float): Boolean {
        val method =
            proxy.javaClass.methods.firstOrNull { candidate: Method ->
                candidate.name == "setVolume" &&
                    candidate.parameterCount == 1 &&
                    (candidate.parameterTypes[0] == Float::class.javaPrimitiveType ||
                        candidate.parameterTypes[0] == Float::class.java)
            }
                ?: run {
                    Log.w(TAG, "No setVolume(float) on ${proxy.javaClass.name}")
                    return false
                }

        return runCatching {
                method.isAccessible = true
                method.invoke(proxy, volume)
                true
            }
            .onFailure { Log.w(TAG, "PlayerProxy.setVolume failed", it) }
            .getOrDefault(false)
    }

    private fun Any.callNoArg(methodName: String): Any? {
        val method =
            javaClass.methods.firstOrNull { it.name == methodName && it.parameterCount == 0 }
                ?: return null
        return runCatching {
                method.isAccessible = true
                method.invoke(this)
            }
            .getOrNull()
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
        if (info != null) return info.id to info.outputDisplayName()

        val id =
            runCatching {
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
                }
                .getOrNull() ?: 0

        return id to (outputs[id]?.outputDisplayName().orEmpty())
    }

    private fun enforceCaller() {
        val caller = Binder.getCallingUid()
        if (caller == Process.myUid()) return
        val packages = runCatching { packageManager.getPackagesForUid(caller) }.getOrNull()
        if (packages?.contains(BuildConfig.APPLICATION_ID) != true) {
            throw SecurityException("Caller UID $caller is not ${BuildConfig.APPLICATION_ID}")
        }
    }

    private fun createSystemContext(): Context {
        val activityThreadClass = Class.forName("android.app.ActivityThread")
        val activityThread = activityThreadClass.getMethod("systemMain").invoke(null)
        return activityThreadClass.getMethod("getSystemContext").invoke(activityThread) as Context
    }

    private companion object {
        const val TAG = "VolumeMixerUserService"
        const val SERVICE_VERSION = 3
        const val DEFAULT_VOLUME = 1f
        const val PLAYER_STATE_RELEASED = 0
        const val PLAYER_STATE_PAUSED = 3
        const val PLAYER_STATE_STARTED = 2
        const val PLAYER_UID_INVALID = -1

    /** Time for the app to drop its old AudioTrack before playback is restarted. */
    private const val TRACK_REBUILD_DELAY_MS = 450L
        const val CAP_PER_APP_VOLUME = 1
        const val CAP_PER_APP_ROUTING = 1 shl 1
        const val CAP_SIMULTANEOUS_PLAYBACK = 1 shl 2

        const val ROUTE_OK = 0
        const val ROUTE_ACTIVE = 1
        const val ROUTE_PENDING_MEDIA = 2
        const val ROUTE_PENDING_SEPARATE_TRACK = 3
        const val ROUTE_UNSUPPORTED = 4
        const val ROUTE_FAILED = 5

        const val MIX_SAMPLE_RATE = 48_000
        const val MAX_ROUTABLE_DEVICES = 12
        const val BACKGROUND_REFRESH_MS = 20_000L
        const val BACKGROUND_WINDOW_MIN = 60L

        /** Time an unused daemon process waits for the app before exiting by itself. */
        const val IDLE_SHUTDOWN_MS = 10 * 60_000L

        /** AudioManager.SUCCESS / AudioManager.ERROR are @hide in the public SDK. */
        const val REGISTER_OK = 0
        const val REGISTER_FAILED = -1
    }
}
