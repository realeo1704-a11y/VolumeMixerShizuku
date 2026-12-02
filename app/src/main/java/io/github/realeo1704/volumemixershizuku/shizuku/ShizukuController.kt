package io.github.realeo1704.volumemixershizuku.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.util.Log
import io.github.realeo1704.volumemixershizuku.BuildConfig
import io.github.realeo1704.volumemixershizuku.IAudioMixerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

/**
 * Owns the Shizuku permission flow, the UserService binding and its lifecycle.
 *
 * Must be used from the main thread (Shizuku calls the registered listeners there).
 */
class ShizukuController(private val context: Context) {
    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 4101
        private const val BIND_TIMEOUT_MS = 15_000L
        private const val TAG = "VolumeMixerShizuku"
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow<ShizukuStatus>(ShizukuStatus.Checking)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _service = MutableStateFlow<IAudioMixerService?>(null)
    val service: StateFlow<IAudioMixerService?> = _service.asStateFlow()

    private var binding = false
    private var bindTimeoutJob: Job? = null

    /** Local binder handed to the shell service so it can exit when this process dies. */
    private val clientToken = Binder()

    /** Local binder handed to the shell service so it can exit when this process dies. */
    private val binderReceivedListener =
        Shizuku.OnBinderReceivedListener { if (_service.value == null && !binding) refresh() }

    private val binderDeadListener =
        Shizuku.OnBinderDeadListener {
            bindTimeoutJob?.cancel()
            binding = false
            _service.value = null
            _status.value = ShizukuStatus.NotRunning
        }

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code != REQUEST_CODE) return@OnRequestPermissionResultListener
            if (result == PackageManager.PERMISSION_GRANTED) {
                refresh()
            } else {
                _status.value = ShizukuStatus.PermissionRequired(wasDenied = true)
            }
        }

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                bindTimeoutJob?.cancel()
                binding = false
                if (binder == null) {
                    _status.value =
                        ShizukuStatus.Error(
                            appContext.getString(
                                io.github.realeo1704.volumemixershizuku.R.string.error_bind))
                    return
                }
                val binderService =
                    runCatching { IAudioMixerService.Stub.asInterface(binder) }
                        .getOrElse {
                            Log.e(TAG, "Cannot cast UserService binder", it)
                            _status.value =
                                ShizukuStatus.Error(
                                    appContext.getString(
                                        io.github.realeo1704.volumemixershizuku.R.string
                                            .error_bind))
                            return
                        }
                runCatching { binderService.attachClient(clientToken) }
                    .onFailure { Log.w(TAG, "attachClient failed", it) }
                _service.value = binderService
                val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
                val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
                _status.value = ShizukuStatus.Connected(uid, version)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                bindTimeoutJob?.cancel()
                binding = false
                _service.value = null
                _status.value =
                    ShizukuStatus.Error(
                        appContext.getString(
                            io.github.realeo1704.volumemixershizuku.R.string.error_service))
            }
        }

    private val userServiceArgs =
        Shizuku.UserServiceArgs(
                ComponentName(appContext.packageName, AudioMixerUserService::class.java.name))
            // Daemon mode: Shizuku keeps the shell process alive when this app process dies,
            // which is what makes per-app routing and the focus policy survive leaving the
            // app. Shizuku stops it on unbind, on a version change or when it restarts.
            // The version below is the app versionCode: bumping it recycles a daemon that
            // still runs code from an older install (the routes are restored from prefs).
            .daemon(true)
            .processNameSuffix("audio_mixer")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

    init {
        runCatching { Shizuku.addBinderReceivedListenerSticky(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(permissionListener) }
        refresh()
    }

    /** Re-evaluates installation, binder, permission and service state. */
    fun refresh() {
        if (_service.value != null || binding) return

        if (!isInstalled()) {
            _status.value = ShizukuStatus.NotInstalled
            return
        }

        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            _status.value = ShizukuStatus.NotRunning
            return
        }

        val granted =
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        if (!granted) {
            _status.value = ShizukuStatus.PermissionRequired()
            return
        }

        bindUserService()
    }

    fun requestPermission() {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            _status.value = ShizukuStatus.NotRunning
            openShizukuApp()
            return
        }
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
            .onFailure {
                Log.e(TAG, "requestPermission failed", it)
                _status.value = ShizukuStatus.Error(it.message ?: "Permission request failed")
            }
    }

    fun openShizukuApp() {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(launchIntent) }.onFailure { openDownloadPage() }
        } else {
            openDownloadPage()
        }
    }

    fun openDownloadPage() {
        runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openSetupGuide() {
        runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/guide/setup/"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun isInstalled(): Boolean =
        runCatching {
                appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
                true
            }
            .getOrDefault(false)

    private fun bindUserService() {
        binding = true
        _status.value = ShizukuStatus.Connecting
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (t: Throwable) {
            binding = false
            Log.e(TAG, "bindUserService failed", t)
            _status.value =
                ShizukuStatus.Error(
                    appContext.getString(
                        io.github.realeo1704.volumemixershizuku.R.string.error_bind))
            return
        }

        // Shizuku normally connects within a second. Keep the UI honest if the
        // app_process was killed by an OEM/root manager.
        bindTimeoutJob =
            scope.launch {
                delay(BIND_TIMEOUT_MS)
                if (binding && _service.value == null) {
                    binding = false
                    _status.value =
                        ShizukuStatus.Error(
                            appContext.getString(
                                io.github.realeo1704.volumemixershizuku.R.string.error_bind))
                }
            }
    }
}
