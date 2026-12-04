package com.rrrrobert.watchbattery

import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.Button
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var tvStatus: TextView
    private lateinit var tvAge: TextView
    private lateinit var tvOpacity: TextView

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> runOnUiThread { showState() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvStatus = findViewById(R.id.tvStatus)
        tvAge = findViewById(R.id.tvAge)
        tvOpacity = findViewById(R.id.tvOpacity)

        findViewById<Button>(R.id.btnRefresh).setOnClickListener {
            Scheduler.refreshNow(this)
            Toast.makeText(this, "Asking the watch…", Toast.LENGTH_SHORT).show()
        }

        val group = findViewById<RadioGroup>(R.id.rgInterval)
        val current = Prefs.intervalMinutes(this)
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child.tag.toString().toInt() == current) group.check(child.id)
        }
        group.setOnCheckedChangeListener { g, id ->
            val minutes = g.findViewById<View>(id)?.tag?.toString()?.toIntOrNull() ?: return@setOnCheckedChangeListener
            Prefs.setIntervalMinutes(this, minutes)
            Scheduler.reschedule(this)
            BatteryWidgetProvider.updateAll(this)
        }

        val bar = findViewById<SeekBar>(R.id.sbOpacity)
        bar.progress = Prefs.bgAlpha(this)
        showOpacity(bar.progress)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                showOpacity(progress)
                if (fromUser) {
                    Prefs.setBgAlpha(this@MainActivity, progress)
                    BatteryWidgetProvider.updateAll(this@MainActivity)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })

        Scheduler.ensure(this)
    }

    override fun onStart() {
        super.onStart()
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(listener)
        showState()
    }

    override fun onStop() {
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(listener)
        super.onStop()
    }

    private fun showOpacity(p: Int) {
        tvOpacity.text = "Widget background: $p%"
    }

    private fun showState() {
        val s = Prefs.state(this)
        if (s == null) {
            tvStatus.text = "No reading yet"
            tvAge.text = "Open the watch app once, then tap Refresh now."
        } else {
            tvStatus.text = "Watch: ${s.percent}%" + if (s.charging) " (charging)" else ""
            tvAge.text = "Updated " + DateUtils.getRelativeTimeSpanString(
                s.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
            )
        }
    }
}
