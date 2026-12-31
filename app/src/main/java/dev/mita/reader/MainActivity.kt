package dev.mita.reader

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var performance: TextView
    private lateinit var instruction: TextView
    private val muted = 0xff49636b.toInt()

    override fun onResume() {
        super.onResume()
        performance.text = LocalVision.lastCheck.orEmpty()
        performance.visibility = if (LocalVision.lastCheck == null) View.GONE else View.VISIBLE
        val enabled = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
        status.text = if (enabled) "Ready to read" else "Turn on the reader"
        instruction.text = if (enabled)
            "Tap the house, then choose Read or Voice."
        else "In Accessibility, open Installed apps, choose MITA Reader and turn it on."
    }

    private fun openVoiceSettings() {
        // Samsung and stock Android commonly expose this settings page.
        val intent = Intent("com.android.settings.TTS_SETTINGS").setPackage("com.android.settings")
        try {
            startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Some Android builds have no public shortcut.
        } catch (_: SecurityException) {
            // The manufacturer can restrict direct access.
        }
        Toast.makeText(this, "Search phone Settings for Text-to-speech", Toast.LENGTH_LONG).show()
    }

    private fun LinearLayout.card(color: Int, body: LinearLayout.() -> Unit) {
        addView(column().apply {
            background = rounded(color, 26)
            val pad = dp(20)
            setPadding(pad, pad, pad, pad)
            body()
        })
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.decorView.setBackgroundColor(PAPER)
        val preferences = getSharedPreferences(PREFS, MODE_PRIVATE)
        val page = column().apply {
            addView(row().apply {
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.reader_icon)
                }, dp(40), dp(40))
                gap(10)
                flex(label("MITA Reader", 22, INK, true))
                addView(label("OFFLINE", 11, SEA, true).apply {
                    letterSpacing = 0.1f
                    background = rounded(0xffdaf6eb.toInt())
                    setPadding(dp(12), dp(7), dp(12), dp(7))
                })
            })
            gap(26)
            card(INK) {
                addView(label("ACCESSIBILITY", 12, MINT, true).apply { letterSpacing = 0.12f })
                gap(12)
                status = label("", 28, Color.WHITE, true)
                status.isAccessibilityHeading = true
                addView(status)
                gap(10)
                instruction = label("", 16, PAPER)
                addView(instruction)
                gap(18)
                addView(pill(getString(R.string.open_settings), MINT, INK) {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                })
            }
            gap(14)
            card(Color.WHITE) {
                val mode = label("", 15, muted)
                fun explain(all: Boolean) {
                    mode.text = if (all)
                        "Tap the bubble in a browser, social feed, message or email. Only the open app is read. Some pages hide their text."
                    else "ChatGPT only. Turn this on to read in other apps with the same bubble."
                }
                val toggle = Switch(context).apply {
                    setText(R.string.across)
                    setTextColor(INK)
                    textSize = 18f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    minimumHeight = dp(48)
                    isChecked = preferences.getBoolean(ENABLED, false)
                    explain(isChecked)
                    setOnCheckedChangeListener { _, value ->
                        preferences.edit().putBoolean(ENABLED, value).apply()
                        explain(value)
                    }
                }
                addView(toggle)
                gap(4)
                addView(mode)
            }
            gap(14)
            card(Color.WHITE) {
                addView(label("Reading voice", 18, INK, true).apply { isAccessibilityHeading = true })
                gap(6)
                addView(label("Compare the voices on your phone. Choose a preferred engine with an offline English voice. This changes the phone’s default for other apps too.", 15, muted))
                gap(12)
                addView(pill("Open voice settings", SEA, Color.WHITE, ::openVoiceSettings))
            }
            gap(22)
            addView(label("Using the bubble", 19, INK, true).apply { isAccessibilityHeading = true })
            gap(10)
            addView(label("Drag it to move. Choose Read from here to scroll, or Select section to tap a target. Keep the app open until listening starts, or tap Stop & listen to hear what’s ready.", 16, muted))
            gap(10)
            addView(label("Use the slider to jump between paragraphs. Minimize with − and end with ×. Turn off MITA Reader in Accessibility to remove the bubble.", 16, muted))
            gap(18)
            addView(label("Offline commands and images", 18, INK, true))
            gap(6)
            addView(label("Voice listens for one command. Try “Read this response”. If your phone has no offline English recognition, use Read instead.", 15, muted))
            gap(6)
            addView(label("Tap an image in Select section for its description. On Android 14 or later, Check can look for printed words or a likely subject in an unlabeled image.", 15, muted))
            performance = label("", 14, muted)
            addView(performance)
            gap(18)
            addView(label("Privacy", 18, INK, true))
            gap(6)
            addView(label("Accessibility lets MITA inspect the current app and swipe. Only Check requests a temporary app-window screenshot. Only the selected area goes to local recognition. MITA keeps no recordings, screenshots or reading history. Avoid sensitive screens.", 15, muted))
            gap(24)
        }
        val scroll = ScrollView(this).apply {
            addView(page)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val pad = dp(20)
                view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
    }
}
