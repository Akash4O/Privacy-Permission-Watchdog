package com.privacywatchdog.app.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.privacywatchdog.app.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import rikka.shizuku.Shizuku

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

data class ShizukuStatus(
    val isBinderAlive: Boolean = false,
    val isPermissionGranted: Boolean = false,
    val isServiceBound: Boolean = false,
    val uid: Int = -1,
    val lastError: String? = null
) {
    val isReady: Boolean get() = isBinderAlive && isPermissionGranted
}

/**
 * Privilege bridge using Shizuku 13.x's official UserService API.
 * Exposes ONLY strictly validated, allowlisted system operations.
 */
class ShizukuExecutor(private val context: Context) {

    private val _status = MutableStateFlow(ShizukuStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val bindMutex = Mutex()

    @Volatile
    private var shellService: IWatchdogShellService? = null

    @Volatile
    private var bindDeferred: CompletableDeferred<IWatchdogShellService?>? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, WatchdogShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("watchdog_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        bindDeferred?.complete(null)
        bindDeferred = null
        _status.value = ShizukuStatus(
            isBinderAlive = false,
            isPermissionGranted = false,
            isServiceBound = false,
            lastError = "Shizuku service stopped"
        )
    }

    private val requestPermissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                _status.value = _status.value.copy(
                    isPermissionGranted = granted,
                    lastError = if (granted) null else "Shizuku permission denied"
                )
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                val stub = IWatchdogShellService.Stub.asInterface(service)
                shellService = stub
                _status.value = _status.value.copy(isServiceBound = true, lastError = null)
                bindDeferred?.complete(stub)
            } else {
                bindDeferred?.complete(null)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            _status.value = _status.value.copy(isServiceBound = false)
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(requestPermissionResultListener)
        refreshStatus()
    }

    fun refreshStatus(): ShizukuStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = if (alive) {
            runCatching {
                !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1

        val current = ShizukuStatus(
            isBinderAlive = alive,
            isPermissionGranted = granted,
            isServiceBound = shellService?.asBinder()?.pingBinder() == true,
            uid = uid,
            lastError = when {
                !alive -> "Shizuku is not running. Start it via Wireless Debugging."
                !granted -> "Tap Authorize to grant Shizuku permission."
                else -> null
            }
        )
        _status.value = current
        return current
    }

    fun requestPermission(): Boolean {
        val state = refreshStatus()
        if (!state.isBinderAlive) return false
        if (state.isPermissionGranted) return true
        return try {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            true
        } catch (e: Throwable) {
            _status.value = _status.value.copy(lastError = e.message)
            false
        }
    }

    suspend fun dumpsysAppOps(op: String): ShellResult {
        if (op !in ALLOWED_OPS) {
            return ShellResult(-5, "", "Disallowed sensor op")
        }
        return invokeRemote { it.dumpsysAppOps(op) }
    }

    suspend fun dumpsysActivityProcesses(): ShellResult {
        return invokeRemote { it.dumpsysActivityProcesses() }
    }

    suspend fun setAppOpMode(packageName: String, op: String, mode: String): ShellResult {
        if (!SAFE_PACKAGE_REGEX.matches(packageName) || op !in ALLOWED_OPS || mode !in ALLOWED_APPOP_MODES) {
            return ShellResult(-5, "", "Invalid appops argument")
        }
        return invokeRemote { it.setAppOpMode(packageName, op, mode) }
    }

    suspend fun setStandbyBucket(packageName: String, bucket: String): ShellResult {
        if (!SAFE_PACKAGE_REGEX.matches(packageName) || bucket !in ALLOWED_BUCKETS) {
            return ShellResult(-5, "", "Invalid standby bucket argument")
        }
        return invokeRemote { it.setStandbyBucket(packageName, bucket) }
    }

    private suspend fun invokeRemote(block: (IWatchdogShellService) -> String): ShellResult =
        withContext(Dispatchers.IO) {
            val service = ensureServiceBound()
                ?: return@withContext ShellResult(
                    exitCode = -3,
                    stdout = "",
                    stderr = _status.value.lastError ?: "Shizuku service unavailable"
                )
            try {
                val parsed = JSONObject(block(service))
                ShellResult(
                    exitCode = parsed.optInt("exitCode", -1),
                    stdout = parsed.optString("stdout", ""),
                    stderr = parsed.optString("stderr", "")
                )
            } catch (e: Exception) {
                shellService = null
                _status.value = _status.value.copy(
                    isServiceBound = false,
                    lastError = "Shizuku connection reset"
                )
                ShellResult(-4, "", e.message ?: "Remote call failed")
            }
        }

    private suspend fun ensureServiceBound(): IWatchdogShellService? = bindMutex.withLock {
        val existing = shellService
        if (existing != null && existing.asBinder().pingBinder()) {
            return@withLock existing
        }
        if (!refreshStatus().isReady) return@withLock null

        val deferred = CompletableDeferred<IWatchdogShellService?>()
        bindDeferred = deferred

        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (e: Throwable) {
            bindDeferred = null
            _status.value = _status.value.copy(lastError = "Bind failed: ${e.message}")
            return@withLock null
        }

        val bound = withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
        bindDeferred = null
        if (bound == null) {
            _status.value = _status.value.copy(lastError = "Timed out binding Shizuku UserService")
        }
        bound
    }

    fun isSafePackageName(packageName: String): Boolean = SAFE_PACKAGE_REGEX.matches(packageName)

    companion object {
        const val REQUEST_CODE_SHIZUKU = 10042
        private const val BIND_TIMEOUT_MS = 10_000L
        val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")
        val ALLOWED_OPS = setOf("CAMERA", "RECORD_AUDIO", "FINE_LOCATION", "COARSE_LOCATION")
        private val ALLOWED_APPOP_MODES = setOf("ignore", "default")
        private val ALLOWED_BUCKETS = setOf("restricted", "active")
    }
}
