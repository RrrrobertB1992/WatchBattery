package com.rrrrobert.watchbattery

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.content.SharedPreferences
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private companion object { const val REQ_BT = 7; const val REQ_ASSOC = 8 }
    private lateinit var tvStatus: TextView
    private lateinit var tvAge: TextView
    private lateinit var tvOpacity: TextView
    private lateinit var sbMid: SeekBar
    private lateinit var sbLow: SeekBar
    private val dp get() = resources.displayMetrics.density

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

        val labels = listOf("15 minutes", "30 minutes", "1 hour", "2 hours", "4 hours")
        val minutes = listOf(15, 30, 60, 120, 240)
        val spinner = findViewById<Spinner>(R.id.spInterval)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        spinner.setSelection(minutes.indexOf(Prefs.intervalMinutes(this)).coerceAtLeast(0), false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                if (minutes[position] == Prefs.intervalMinutes(this@MainActivity)) return
                Prefs.setIntervalMinutes(this@MainActivity, minutes[position])
                Scheduler.reschedule(this@MainActivity)
                BatteryWidgetProvider.updateAll(this@MainActivity)
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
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

        setupDevices()
        setupColors()

        Scheduler.ensure(this)
    }

    override fun onStart() {
        super.onStart()
        Prefs.headsetAddress(this)?.let { if (Prefs.showHeadset(this) && HeadsetPresence.isAssociated(this, it)) HeadsetPresence.startObserving(this, it) }
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(listener)
        showState()
    }

    override fun onStop() {
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(listener)
        super.onStop()
    }

    // ---- Which batteries, and the style ----

    private fun setupDevices() {
        val watch = findViewById<CheckBox>(R.id.cbShowWatch)
        val phone = findViewById<CheckBox>(R.id.cbShowPhone)
        watch.isChecked = Prefs.showWatch(this)
        phone.isChecked = Prefs.showPhone(this)
        val headset = findViewById<CheckBox>(R.id.cbShowHeadset)
        headset.isChecked = Prefs.showHeadset(this)
        // At least one has to stay on, otherwise the widget would be empty.
        watch.setOnCheckedChangeListener { _, checked ->
            if (!checked && !phone.isChecked && !headset.isChecked) { watch.isChecked = true; return@setOnCheckedChangeListener }
            Prefs.setShowWatch(this, checked)
            BatteryWidgetProvider.updateAll(this)
        }
        phone.setOnCheckedChangeListener { _, checked ->
            if (!checked && !watch.isChecked && !headset.isChecked) { phone.isChecked = true; return@setOnCheckedChangeListener }
            Prefs.setShowPhone(this, checked)
            BatteryWidgetProvider.updateAll(this)
        }
        headset.setOnCheckedChangeListener { _, checked ->
            if (!checked && !watch.isChecked && !phone.isChecked) { headset.isChecked = true; return@setOnCheckedChangeListener }
            Prefs.setShowHeadset(this, checked)
            if (checked && Prefs.headsetAddress(this) == null) chooseHeadset()
            BatteryWidgetProvider.updateAll(this)
            showHeadsetStatus()
        }
        findViewById<Button>(R.id.btnPickHeadset).setOnClickListener { chooseHeadset() }

        val style = findViewById<RadioGroup>(R.id.rgStyle)
        style.check(if (Prefs.style(this) == "fill") R.id.rbFill else R.id.rbRing)
        style.setOnCheckedChangeListener { _, id ->
            Prefs.setStyle(this, if (id == R.id.rbFill) "fill" else "ring")
            BatteryWidgetProvider.updateAll(this)
        }
    }

    private fun chooseHeadset() {
        if (!HeadphoneBattery.hasPermission(this)) {
            requestPermissions(arrayOf("android.permission.BLUETOOTH_CONNECT"), REQ_BT)
            return
        }
        val devices = HeadphoneBattery.pairedDevices(this)
        if (devices.isEmpty()) {
            Toast.makeText(this, "No paired Bluetooth devices found.", Toast.LENGTH_SHORT).show()
            return
        }
        val names = devices.map { it.name ?: it.address }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose headphones")
            .setItems(names) { _, i ->
                Prefs.setHeadset(this, devices[i].address, names[i])
                BatteryWidgetProvider.updateAll(this)
                setupPresence(devices[i].address)
                showHeadsetStatus()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Links the app with the headset so the system wakes it when the headset connects or disconnects. */
    private fun setupPresence(address: String) {
        if (!HeadsetPresence.supported) {
            Toast.makeText(this, "Instant updates on connect need Android 13 or newer.", Toast.LENGTH_LONG).show()
            return
        }
        if (HeadsetPresence.isAssociated(this, address)) {
            HeadsetPresence.startObserving(this, address)
            showHeadsetStatus()
            return
        }
        HeadsetPresence.associate(this, address, REQ_ASSOC) { ok ->
            if (!ok) Toast.makeText(this, "Could not set up instant updates. Make sure the headphones are on and connected, then choose them again.", Toast.LENGTH_LONG).show()
            showHeadsetStatus()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_BT && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) chooseHeadset()
        else if (requestCode == REQ_BT) Toast.makeText(this, "Bluetooth permission is needed to read the headphone battery.", Toast.LENGTH_LONG).show()
    }

    private fun showHeadsetStatus() {
        val name = Prefs.headsetName(this)
        val address = Prefs.headsetAddress(this)
        findViewById<TextView>(R.id.tvHeadset).text = when {
            name == null -> "None chosen"
            !HeadphoneBattery.hasPermission(this) -> "$name (Bluetooth permission needed)"
            else -> {
                val level = address?.let { HeadphoneBattery.level(this, it) }
                if (level != null) "$name: $level%" else "$name: not connected"
            }
        }
        val instant = if (address != null && HeadsetPresence.isAssociated(this, address)) "on"
            else "not set up (tap Change and choose the headphones again)"
        val event = Prefs.lastBluetoothEvent(this) ?: "none yet"
        findViewById<TextView>(R.id.tvDiag).text = "Troubleshooting\nInstant headphone updates: $instant\nLast Bluetooth event: $event"
    }

    // ---- Colors and thresholds ----

    private fun setupColors() {
        sbMid = findViewById(R.id.sbMid)
        sbLow = findViewById(R.id.sbLow)
        sbMid.progress = Prefs.midThreshold(this)
        sbLow.progress = Prefs.lowThreshold(this)

        sbMid.setOnSeekBarChangeListener(onUserChange { p ->
            Prefs.setMidThreshold(this, p)
            if (Prefs.lowThreshold(this) >= p) {
                Prefs.setLowThreshold(this, p - 1)
                sbLow.progress = p - 1
            }
            colorsChanged()
        })
        sbLow.setOnSeekBarChangeListener(onUserChange { p ->
            Prefs.setLowThreshold(this, p)
            if (Prefs.midThreshold(this) <= p) {
                Prefs.setMidThreshold(this, p + 1)
                sbMid.progress = p + 1
            }
            colorsChanged()
        })

        findViewById<Button>(R.id.btnHigh).setOnClickListener {
            pickColor("Normal color", Prefs.colorHigh(this)) { Prefs.setColorHigh(this, it); colorsChanged() }
        }
        findViewById<Button>(R.id.btnMid).setOnClickListener {
            pickColor("Medium color", Prefs.colorMid(this)) { Prefs.setColorMid(this, it); colorsChanged() }
        }
        findViewById<Button>(R.id.btnLow).setOnClickListener {
            pickColor("Low color", Prefs.colorLow(this)) { Prefs.setColorLow(this, it); colorsChanged() }
        }
        findViewById<Button>(R.id.btnResetColors).setOnClickListener {
            Prefs.resetColors(this)
            colorsChanged()
        }
        val iconBox = findViewById<CheckBox>(R.id.cbIconColor)
        iconBox.isChecked = Prefs.iconMatchesRing(this)
        iconBox.setOnCheckedChangeListener { _, checked ->
            Prefs.setIconMatchesRing(this, checked)
            BatteryWidgetProvider.updateAll(this)
        }
        showColors()
    }

    private fun colorsChanged() {
        showColors()
        BatteryWidgetProvider.updateAll(this)
    }

    private fun showColors() {
        val mid = Prefs.midThreshold(this)
        val low = Prefs.lowThreshold(this)
        findViewById<TextView>(R.id.tvMidThreshold).text = "Medium color at or below: $mid%"
        findViewById<TextView>(R.id.tvLowThreshold).text = "Low color at or below: $low%"
        findViewById<TextView>(R.id.tvHighLabel).text = "Normal (above $mid%)"
        findViewById<TextView>(R.id.tvMidLabel).text = "Medium (${low + 1}% to $mid%)"
        findViewById<TextView>(R.id.tvLowLabel).text = "Low ($low% and below)"
        findViewById<View>(R.id.swHigh).background = swatch(Prefs.colorHigh(this))
        findViewById<View>(R.id.swMid).background = swatch(Prefs.colorMid(this))
        findViewById<View>(R.id.swLow).background = swatch(Prefs.colorLow(this))
    }

    private fun swatch(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 8 * dp
        setColor(color)
        setStroke((1 * dp).toInt(), Color.argb(90, 128, 128, 128))
    }

    private fun onUserChange(action: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
            if (fromUser) action(progress)
        }
        override fun onStartTrackingTouch(sb: SeekBar) {}
        override fun onStopTrackingTouch(sb: SeekBar) {}
    }

    private val palette = listOf(
        "#00C853", "#76FF03", "#00BFA5", "#00B8D4", "#2979FF",
        "#304FFE", "#7C4DFF", "#D500F9", "#FF4081", "#F44336",
        "#FF6D00", "#FFB300", "#FFEA00", "#FFFFFF", "#B0BEC5",
    ).map { Color.parseColor(it) }

    private fun pickColor(title: String, current: Int, onPick: (Int) -> Unit) {
        val pad = (16 * dp).toInt()
        val m = (4 * dp).toInt()
        val size = (44 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, 0)
        }
        val grid = GridLayout(this).apply { columnCount = 5 }
        var dialog: AlertDialog? = null
        for (color in palette) {
            val v = View(this)
            v.background = swatch(color)
            val lp = GridLayout.LayoutParams()
            lp.width = size
            lp.height = size
            lp.setMargins(m, m, m, m)
            v.layoutParams = lp
            v.setOnClickListener {
                onPick(color)
                dialog?.dismiss()
            }
            grid.addView(v)
        }
        val hex = EditText(this).apply {
            hint = "Custom, like #3399FF"
            setSingleLine()
            setText(String.format("#%06X", current and 0xFFFFFF))
        }
        root.addView(grid)
        root.addView(hex)
        dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(root)
            .setPositiveButton("Use custom") { _, _ ->
                try {
                    onPick(Color.parseColor(hex.text.toString().trim()))
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, "Not a valid color. Use a form like #3399FF.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog?.show()
    }

    private fun showOpacity(p: Int) {
        tvOpacity.text = "Background opacity: $p%"
    }

    private fun showState() {
        showHeadsetStatus()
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
