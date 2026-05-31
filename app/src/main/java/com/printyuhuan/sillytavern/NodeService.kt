package com.printyuhuan.sillytavern

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class NodeState {
    STOPPED,
    STARTING,
    RUNNING,
    STOPPING,
    ERROR,
}

class NodeService : Service() {
    private val executor = Executors.newSingleThreadExecutor()
    private val stopping = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        logFile = RuntimePaths.logFile(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopNode()
            else -> startNode()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopNode()
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun startNode() {
        if (state == NodeState.STARTING || state == NodeState.RUNNING) {
            updateNotification()
            return
        }

        stopping.set(false)
        state = NodeState.STARTING
        startedAtMillis = 0L
        appendLog("Starting SillyTavern service")
        startForegroundCompat()

        executor.execute {
            try {
                RuntimeInstaller.ensureInstalled(this) { appendLog(it) }
                ConfigStore.ensureConfig(this)

                val nodeBin = File(applicationInfo.nativeLibraryDir, "libnode.so")
                require(nodeBin.isFile) {
                    "Missing ${nodeBin.absolutePath}. The APK must include app/src/main/jniLibs/arm64-v8a/libnode.so"
                }
                val nativeLibraryDir = nodeBin.parentFile?.absolutePath.orEmpty()
                val cxxRuntime = File(nativeLibraryDir, "libc++_shared.so")
                require(cxxRuntime.isFile) {
                    "Missing ${cxxRuntime.absolutePath}. The APK must include app/src/main/jniLibs/arm64-v8a/libc++_shared.so"
                }

                val runtime = RuntimePaths.runtimeDir(this)
                val dataRoot = RuntimePaths.dataDir(this)
                val config = RuntimePaths.configFile(this)
                val port = ConfigStore.readPort(this)

                val args = listOf(
                    nodeBin.absolutePath,
                    "server.js",
                    "--configPath",
                    config.absolutePath,
                    "--dataRoot",
                    dataRoot.absolutePath,
                    "--port",
                    port.toString(),
                    "--browserLaunchEnabled=false",
                    "--enableIPv4=true",
                    "--enableIPv6=false",
                )

                appendLog("Executing: ${args.joinToString(" ")}")
                val builder = ProcessBuilder(args)
                    .directory(runtime)
                    .redirectErrorStream(true)

                builder.environment().apply {
                    val inheritedPath = get("PATH").orEmpty()
                    val inheritedLibraryPath = get("LD_LIBRARY_PATH").orEmpty()
                    put("HOME", filesDir.absolutePath)
                    put("TMPDIR", cacheDir.absolutePath)
                    put(
                        "PATH",
                        listOf(nativeLibraryDir, inheritedPath)
                            .filter { it.isNotBlank() }
                            .joinToString(":"),
                    )
                    put(
                        "LD_LIBRARY_PATH",
                        listOf(nativeLibraryDir, inheritedLibraryPath)
                            .filter { it.isNotBlank() }
                            .joinToString(":"),
                    )
                    put("SILLYTAVERN_ANDROID", "1")
                    put("NO_COLOR", "1")
                }

                process = builder.start()
                Thread({ streamLogs(process!!) }, "sillytavern-node-log").start()

                if (waitForHealth(port)) {
                    state = NodeState.RUNNING
                    startedAtMillis = System.currentTimeMillis()
                    appendLog("SillyTavern is running at http://127.0.0.1:$port")
                    updateNotification()
                } else {
                    appendLog("Health check timed out; keeping process attached for logs")
                    state = NodeState.ERROR
                    updateNotification()
                }

                val exitCode = process?.waitFor()
                if (!stopping.get()) {
                    state = if (exitCode == 0) NodeState.STOPPED else NodeState.ERROR
                    appendLog("Node process exited with code $exitCode")
                }
            } catch (error: Throwable) {
                state = NodeState.ERROR
                appendLog("Startup failed: ${error.message}")
            } finally {
                if (state != NodeState.RUNNING && state != NodeState.ERROR) {
                    state = NodeState.STOPPED
                }
                if (state == NodeState.STOPPED) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    updateNotification()
                }
            }
        }
    }

    private fun stopNode() {
        if (state == NodeState.STOPPED) {
            stopSelf()
            return
        }

        stopping.set(true)
        state = NodeState.STOPPING
        appendLog("Stopping SillyTavern service")
        updateNotification()

        val runningProcess = process
        if (runningProcess != null) {
            try {
                runningProcess.destroy()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runningProcess.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
                }
                if (runningProcess.isAlive) {
                    runningProcess.destroyForcibly()
                }
            } catch (error: Throwable) {
                appendLog("Stop failed: ${error.message}")
            }
        }

        process = null
        startedAtMillis = 0L
        state = NodeState.STOPPED
        appendLog("Service stopped")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun streamLogs(process: Process) {
        process.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { appendLog(it) }
        }
    }

    private fun waitForHealth(port: Int): Boolean {
        val deadline = System.currentTimeMillis() + Duration.ofSeconds(90).toMillis()
        while (System.currentTimeMillis() < deadline && !stopping.get()) {
            try {
                val connection = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
                connection.connectTimeout = 1000
                connection.readTimeout = 1000
                connection.instanceFollowRedirects = true
                val code = connection.responseCode
                connection.disconnect()
                if (code in 200..499) return true
            } catch (_: Throwable) {
                Thread.sleep(1000)
            }
        }
        return false
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, LauncherActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, NodeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SillyTavern")
            .setContentText("${state.name.lowercase()} ${RuntimePaths.url(this)}")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentIntent(openIntent)
            .setOngoing(state == NodeState.STARTING || state == NodeState.RUNNING)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SillyTavern service",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_START = "com.printyuhuan.sillytavern.START"
        const val ACTION_STOP = "com.printyuhuan.sillytavern.STOP"
        private const val CHANNEL_ID = "sillytavern-node"
        private const val NOTIFICATION_ID = 8000

        @Volatile var state: NodeState = NodeState.STOPPED
            private set
        @Volatile var startedAtMillis: Long = 0L
            private set
        @Volatile var lastLogLine: String = ""
            private set
        @Volatile private var process: Process? = null
        @Volatile private var logFile: File? = null

        fun appendLog(message: String) {
            val line = "[${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}] $message"
            lastLogLine = line
            try {
                logFile?.parentFile?.mkdirs()
                logFile?.appendText(line + "\n")
            } catch (_: Throwable) {
                // Logging must never crash service startup.
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, NodeService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, NodeService::class.java).setAction(ACTION_STOP))
        }
    }
}
