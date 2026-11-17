package com.patronhubdevs.securephone.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** DEBUG builds only. Plain Android views on purpose: no Hilt, Compose, Room or Keystore, so it works even when those fail. */
class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra(DebugLogging.EXTRA_TRACE)
            ?: File(filesDir, DebugLogging.CRASH_FILE).takeIf { it.isFile }?.readText()
            ?: "No crash has been recorded yet."
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()

        val title = TextView(this).apply { text = "Secure Phone crash report (debug build)"; textSize = 18f; setTextColor(Color.WHITE); setPadding(px(12), px(40), px(12), px(8)) }
        val body = TextView(this).apply {
            text = trace; typeface = Typeface.MONOSPACE; textSize = 11f; setTextColor(Color.WHITE); setTextIsSelectable(true); setPadding(px(12), px(8), px(12), px(24))
        }
        val copy = Button(this).apply {
            text = "Copy"
            setOnClickListener {
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Secure Phone crash", trace))
                Toast.makeText(this@CrashReportActivity, "Copied", Toast.LENGTH_SHORT).show()
            }
        }
        val share = Button(this).apply {
            text = "Share"
            setOnClickListener { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, trace), "Share crash report")) }
        }
        val close = Button(this).apply { text = "Close"; setOnClickListener { finish() } }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            listOf(copy, share, close).forEach { addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
        }
        val scroll = ScrollView(this).apply { addView(body) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK)
            addView(title); addView(buttons)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }
}
