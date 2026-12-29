package com.privacywatchdog.app.shizuku

import android.content.Context
import android.os.RemoteException
import androidx.annotation.Keep
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Hardened Shizuku UserService running in UID 2000 (shell) or UID 0 (root).
 *
 * Security guarantees:
 *  - No arbitrary shell command execution; no `sh -c` invocation.
 *  - Only 4 allowlisted operations using direct ProcessBuilder argument arrays.
 *  - Strict validation of package names, appops names, modes, and standby buckets.
 */
class WatchdogShellService : IWatchdogShellService.Stub {

    @Keep
    constructor()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context)

    override fun destroy() {
        exitProcess(0)
    }

    @Throws(RemoteException::class)
    override fun dumpsysAppOps(op: String): String {
        if (op !in ALLOWED_OPS) {
            return errorJson("Rejected disallowed appop")
        }
        return runArgv(listOf("dumpsys", "appops", "--op", op))
    }

    @Throws(RemoteException::class)
    override fun dumpsysActivityProcesses(): String {
        return runArgv(listOf("dumpsys", "activity", "processes"))
    }

    @Throws(RemoteException::class)
    override fun setAppOpMode(packageName: String, op: String, mode: String): String {
        if (!SAFE_PACKAGE_REGEX.matches(packageName)) {
            return errorJson("Invalid package name")
        }
        if (op !in ALLOWED_OPS) {
            return errorJson("Rejected disallowed appop")
        }
        if (mode !in ALLOWED_APPOP_MODES) {
            return errorJson("Rejected disallowed mode")
        }
        return runArgv(listOf("cmd", "appops", "set", packageName, op, mode))
    }

    @Throws(RemoteException::class)
    override fun setStandbyBucket(packageName: String, bucket: String): String {
        if (!SAFE_PACKAGE_REGEX.matches(packageName)) {
            return errorJson("Invalid package name")
        }
        if (bucket !in ALLOWED_BUCKETS) {
            return errorJson("Rejected disallowed standby bucket")
        }
        return runArgv(listOf("am", "set-standby-bucket", packageName, bucket))
    }

    private fun runArgv(argv: List<String>): String {
        val result = JSONObject()
        return try {
            val process = ProcessBuilder(argv)
                .redirectErrorStream(false)
                .start()

            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            val stdoutThread = Thread {
                runCatching {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            stdoutBuilder.append(line).append('\n')
                        }
                    }
                }
            }.apply { isDaemon = true; start() }

            val stderrThread = Thread {
                runCatching {
                    BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            stderrBuilder.append(line).append('\n')
                        }
                    }
                }
            }.apply { isDaemon = true; start() }

            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                result.put("exitCode", -1)
                result.put("stdout", stdoutBuilder.toString().trim())
                result.put("stderr", "Timed out after ${TIMEOUT_SECONDS}s")
            } else {
                stdoutThread.join(1_000)
                stderrThread.join(1_000)
                result.put("exitCode", process.exitValue())
                result.put("stdout", stdoutBuilder.toString().trim())
                result.put("stderr", stderrBuilder.toString().trim())
            }
            result.toString()
        } catch (e: Exception) {
            errorJson(e.message ?: "Process execution failed")
        }
    }

    private fun errorJson(message: String): String {
        return JSONObject()
            .put("exitCode", -2)
            .put("stdout", "")
            .put("stderr", message)
            .toString()
    }

    companion object {
        private const val TIMEOUT_SECONDS = 15L
        private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")
        private val ALLOWED_OPS = setOf("CAMERA", "RECORD_AUDIO", "FINE_LOCATION", "COARSE_LOCATION")
        private val ALLOWED_APPOP_MODES = setOf("ignore", "default")
        private val ALLOWED_BUCKETS = setOf("restricted", "active")
    }
}
