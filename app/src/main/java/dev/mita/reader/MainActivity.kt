package dev.mita.reader

import android.app.Activity
import android.content.Intent
import android.graphics.Insets
import android.os.Bundle
import android.provider.Settings
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val gap = (resources.displayMetrics.density * 24).toInt()
        fun label(value: String, size: Float = 17f) {
            column.addView(TextView(this).apply {
                text = value
                textSize = size
                setTextColor(0xff183040.toInt())
                setPadding(0, 0, 0, gap)
            })
        }
        label("MITA Reader", 30f)
        label("ChatGPT extraction test  ·  M0.2", 20f)
        label("Android accessibility access lets MITA inspect windows and perform gestures. MITA uses short upward swipes when precise scrolling is unavailable. Scan reads only the active ChatGPT conversation area, starting where you are. This experiment can miss text or include earlier lines. Use a public test answer only.")
        label("Nothing is saved or uploaded by MITA. Listen passes the result to your installed speech engine using an offline English voice. For this test, use airplane mode after loading the answer.")
        label("1. Open Accessibility → Installed apps → MITA Reader and enable it. The Scan button stays on screen. Turn off the same switch after testing.")
        column.addView(Button(this).apply {
            setText(R.string.open_settings)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        label("\n2. Open a finished ChatGPT answer full screen. Hide the keyboard. Tap Scan and let the phone scroll without touching it.")
        label("3. Check the result. Listen tests speech, even after switching apps. Close clears the result. Cancel discards a scan. An end indication still needs your comparison.")
        setContentView(ScrollView(this).apply {
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                val safe: Insets = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(gap + safe.left, gap + safe.top, gap + safe.right, gap + safe.bottom)
                insets
            }
        })
    }
}
