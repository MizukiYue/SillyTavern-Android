package com.printyuhuan.sillytavern

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class LauncherActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var statusText: TextView
    private lateinit var detailText: TextView
    private lateinit var lastLogText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private lateinit var openButton: Button

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FullscreenMode.apply(this)
        requestNotificationPermission()
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        FullscreenMode.apply(this)
        handler.post(refreshRunnable)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            FullscreenMode.apply(this)
        }
    }

    override fun onPause() {
        handler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(Color.rgb(247, 247, 242))
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(this).apply {
            text = "SillyTavern"
            textSize = 28f
            setTextColor(Color.rgb(25, 34, 36))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        titleRow.addView(Button(this).apply {
            text = "About"
            setOnClickListener { openAbout() }
        })
        root.addView(titleRow)

        statusText = TextView(this).apply {
            textSize = 20f
            setTextColor(Color.rgb(15, 118, 110))
            setPadding(0, dp(24), 0, dp(4))
        }
        root.addView(statusText)

        detailText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(68, 76, 79))
        }
        root.addView(detailText)

        progress = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
            setPadding(0, dp(12), 0, dp(12))
        }
        root.addView(progress)

        startButton = Button(this).apply {
            text = "Start service"
            setOnClickListener { NodeService.start(this@LauncherActivity) }
        }
        stopButton = Button(this).apply {
            text = "Stop service"
            setOnClickListener { NodeService.stop(this@LauncherActivity) }
        }
        openButton = Button(this).apply {
            text = "Open SillyTavern"
            setOnClickListener { startActivity(Intent(this@LauncherActivity, WebViewActivity::class.java)) }
        }

        root.addView(startButton, wideButtonParams())
        root.addView(stopButton, wideButtonParams())
        root.addView(openButton, wideButtonParams())

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, 0)
        }
        tools.addView(Button(this).apply {
            text = "Edit config.yaml"
            setOnClickListener { startActivity(Intent(this@LauncherActivity, ConfigActivity::class.java)) }
        }, wideButtonParams())
        tools.addView(Button(this).apply {
            text = "View logs"
            setOnClickListener { startActivity(Intent(this@LauncherActivity, LogActivity::class.java)) }
        }, wideButtonParams())
        tools.addView(Button(this).apply {
            text = "Repair runtime assets"
            setOnClickListener { repairRuntime() }
        }, wideButtonParams())
        tools.addView(Button(this).apply {
            text = "Battery settings"
            setOnClickListener { openBatterySettings() }
        }, wideButtonParams())
        root.addView(tools)

        lastLogText = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(75, 85, 99))
            setPadding(0, dp(16), 0, 0)
        }
        root.addView(lastLogText)

        setContentView(ScrollView(this).apply { addView(root) })
        refreshUi()
    }

    private fun refreshUi() {
        val state = NodeService.state
        val url = RuntimePaths.url(this)
        statusText.text = "Status: ${state.name.lowercase(Locale.US)}"
        detailText.text = buildString {
            append(url)
            val started = NodeService.startedAtMillis
            if (started > 0) {
                append("\nUptime: ")
                append(formatDuration(System.currentTimeMillis() - started))
            }
        }
        lastLogText.text = NodeService.lastLogLine
        progress.visibility = if (state == NodeState.STARTING || state == NodeState.STOPPING) View.VISIBLE else View.GONE
        startButton.isEnabled = state == NodeState.STOPPED || state == NodeState.ERROR
        stopButton.isEnabled = state == NodeState.STARTING || state == NodeState.RUNNING || state == NodeState.ERROR
        openButton.isEnabled = state == NodeState.RUNNING
        statusText.setTextColor(
            when (state) {
                NodeState.RUNNING -> Color.rgb(22, 101, 52)
                NodeState.ERROR -> Color.rgb(185, 28, 28)
                NodeState.STARTING, NodeState.STOPPING -> Color.rgb(180, 83, 9)
                NodeState.STOPPED -> Color.rgb(75, 85, 99)
            },
        )
    }

    private fun repairRuntime() {
        progress.visibility = View.VISIBLE
        Thread {
            try {
                RuntimeInstaller.repair(this) { NodeService.appendLog(it) }
                runOnUiThread { Toast.makeText(this, "Runtime assets repaired", Toast.LENGTH_SHORT).show() }
            } catch (error: Throwable) {
                runOnUiThread { Toast.makeText(this, error.message ?: "Repair failed", Toast.LENGTH_LONG).show() }
            } finally {
                runOnUiThread { progress.visibility = View.GONE }
            }
        }.start()
    }

    private fun openAbout() {
        val message = "Source: https://github.com/print-yuhuan/SillyTavern\nLicense: AGPL-3.0\nUpstream: SillyTavern 1.18.0"
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun openBatterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (_: Throwable) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    private fun wideButtonParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(8) }
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
