package com.printyuhuan.sillytavern

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class ConfigActivity : Activity() {
    private lateinit var portEdit: EditText
    private lateinit var listenCheck: CheckBox
    private lateinit var whitelistCheck: CheckBox
    private lateinit var basicAuthCheck: CheckBox
    private lateinit var userEdit: EditText
    private lateinit var passwordEdit: EditText
    private lateinit var rawEdit: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FullscreenMode.apply(this)
        ConfigStore.ensureConfig(this)
        buildUi()
        loadConfig()
    }

    override fun onResume() {
        super.onResume()
        FullscreenMode.apply(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            FullscreenMode.apply(this)
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        root.addView(TextView(this).apply {
            text = "config.yaml"
            textSize = 24f
        })

        portEdit = labeledEdit(root, "Port", InputType.TYPE_CLASS_NUMBER)
        listenCheck = labeledCheck(root, "Allow LAN access")
        whitelistCheck = labeledCheck(root, "Whitelist mode")
        basicAuthCheck = labeledCheck(root, "Basic auth")
        userEdit = labeledEdit(root, "Basic auth username", InputType.TYPE_CLASS_TEXT)
        passwordEdit = labeledEdit(root, "Basic auth password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        root.addView(Button(this).apply {
            text = "Save common settings"
            setOnClickListener { saveCommon() }
        }, buttonParams())

        root.addView(TextView(this).apply {
            text = "Raw YAML"
            textSize = 18f
            setPadding(0, dp(20), 0, dp(6))
        })
        rawEdit = EditText(this).apply {
            minLines = 16
            gravity = Gravity.TOP or Gravity.START
            typeface = Typeface.MONOSPACE
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setHorizontallyScrolling(true)
        }
        root.addView(rawEdit)

        root.addView(Button(this).apply {
            text = "Save raw YAML"
            setOnClickListener { saveRaw() }
        }, buttonParams())
        root.addView(Button(this).apply {
            text = "Restore default config"
            setOnClickListener {
                ConfigStore.writeDefault(this@ConfigActivity)
                loadConfig()
                Toast.makeText(this@ConfigActivity, "Default config restored", Toast.LENGTH_SHORT).show()
            }
        }, buttonParams())

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun loadConfig() {
        val common = ConfigStore.readCommon(this)
        portEdit.setText(common.port.toString())
        listenCheck.isChecked = common.listen
        whitelistCheck.isChecked = common.whitelistMode
        basicAuthCheck.isChecked = common.basicAuthMode
        userEdit.setText(common.basicAuthUser)
        passwordEdit.setText(common.basicAuthPassword)
        rawEdit.setText(ConfigStore.readRaw(this))
    }

    private fun saveCommon() {
        try {
            val config = CommonConfig(
                port = portEdit.text.toString().toInt(),
                listen = listenCheck.isChecked,
                whitelistMode = whitelistCheck.isChecked,
                basicAuthMode = basicAuthCheck.isChecked,
                basicAuthUser = userEdit.text.toString(),
                basicAuthPassword = passwordEdit.text.toString(),
            )
            ConfigStore.saveCommon(this, config)
            rawEdit.setText(ConfigStore.readRaw(this))
            Toast.makeText(this, "Saved. Restart service to apply changes.", Toast.LENGTH_LONG).show()
        } catch (error: Throwable) {
            Toast.makeText(this, error.message ?: "Save failed", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveRaw() {
        try {
            ConfigStore.writeRaw(this, rawEdit.text.toString())
            loadConfig()
            Toast.makeText(this, "Saved. Restart service to apply changes.", Toast.LENGTH_LONG).show()
        } catch (error: Throwable) {
            Toast.makeText(this, error.message ?: "Invalid config", Toast.LENGTH_LONG).show()
        }
    }

    private fun labeledEdit(parent: LinearLayout, label: String, inputType: Int): EditText {
        parent.addView(TextView(this).apply {
            text = label
            setPadding(0, dp(12), 0, 0)
        })
        return EditText(this).apply {
            this.inputType = inputType
            parent.addView(this)
        }
    }

    private fun labeledCheck(parent: LinearLayout, label: String): CheckBox {
        return CheckBox(this).apply {
            text = label
            parent.addView(this)
        }
    }

    private fun buttonParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(8) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
