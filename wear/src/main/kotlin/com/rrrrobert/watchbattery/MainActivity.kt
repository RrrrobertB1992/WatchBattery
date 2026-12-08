package com.rrrrobert.watchbattery

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.concurrent.thread

/** Tiny status screen. Opening it once also arms the background pushes. */
class MainActivity : Activity() {
    private lateinit var level: TextView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (28 * dp).toInt()

        level = TextView(this).apply { textSize = 34f; gravity = Gravity.CENTER }
        status = TextView(this).apply { textSize = 13f; gravity = Gravity.CENTER; text = "Sending to phone…" }
        val button = Button(this).apply {
            text = "Send now"
            setOnClickListener { send() }
        }
        val usage = Button(this).apply {
            text = "Usage test"
            setOnClickListener { startActivity(android.content.Intent(this@MainActivity, UsageTestActivity::class.java)) }
        }
        setContentView(android.widget.ScrollView(this).apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(pad, pad, pad, pad)
                addView(level)
                addView(status)
                addView(button)
                addView(usage)
            })
        })

        WearScheduler.ensurePeriodic(this)
        send()
    }

    private fun send() {
        status.text = "Sending to phone…"
        thread {
            val sent = BatteryPusher.push(applicationContext)
            runOnUiThread {
                val r = sent ?: BatteryReader.read(this)
                level.text = r?.let { "${it.percent}%" + if (it.charging) " ⚡" else "" } ?: "--"
                status.text = if (sent != null) "Sent to phone" else "Phone not reachable"
            }
        }
    }
}
