package com.rrrrobert.watchbattery

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/** Shows what UsageProbe found, as plain text you can read on the watch. */
class UsageTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (28 * dp).toInt()
        val text = TextView(this).apply { textSize = 11f; setPadding(pad, pad, pad, pad * 2); this.text = "Checking…" }
        setContentView(ScrollView(this).apply { addView(text) })
        thread {
            val result = UsageProbe.run(applicationContext)
            runOnUiThread { text.text = result }
        }
    }
}
