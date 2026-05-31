package com.printyuhuan.sillytavern

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class LogActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var logText: TextView

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FullscreenMode.apply(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(Button(this).apply {
            text = "Refresh"
            setOnClickListener { refresh() }
        })
        logText = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
            gravity = Gravity.START
            setTextIsSelectable(true)
        }
        root.addView(logText)
        setContentView(ScrollView(this).apply { addView(root) })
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

    private fun refresh() {
        val file = RuntimePaths.logFile(this)
        logText.text = if (file.exists()) file.readText().takeLast(120_000) else "No logs yet."
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
