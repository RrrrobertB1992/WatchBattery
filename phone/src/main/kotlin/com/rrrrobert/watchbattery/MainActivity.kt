package com.rrrrobert.watchbattery

import androidx.appcompat.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.content.SharedPreferences
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.Button
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MainActivity : AppCompatActivity() {
    private companion object { const val REQ_BT = 7; const val REQ_ASSOC = 8; const val REQ_NOTIF = 9 }
    private lateinit var tvStatus: TextView
    private lateinit var tvAge: TextView
    private lateinit var tvOpacity: TextView
    private lateinit var sbMid: SeekBar
    private lateinit var sbLow: SeekBar
    private val dp get() = resources.displayMetrics.density

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> runOnUiThread { showState() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setupTabs()
        tvStatus = findViewById(R.id.tvStatus)
        tvAge = findViewById(R.id.tvAge)
        tvOpacity = findViewById(R.id.tvOpacity)

        findViewById<Button>(R.id.btnRefresh).setOnClickListener {
            Scheduler.refreshNow(this)
            Toast.makeText(this, "Asking the watch…", Toast.LENGTH_SHORT).show()
        }

        val chipMinutes = mapOf(R.id.chip15 to 15, R.id.chip30 to 30, R.id.chip60 to 60, R.id.chip120 to 120, R.id.chip240 to 240)
        val chips = findViewById<ChipGroup>(R.id.chipsInterval)
        chips.check(chipMinutes.entries.firstOrNull { it.value == Prefs.intervalMinutes(this) }?.key ?: R.id.chip15)
        chips.setOnCheckedStateChangeListener { _, ids ->
            val m = chipMinutes[ids.firstOrNull()] ?: return@setOnCheckedStateChangeListener
            if (m == Prefs.intervalMinutes(this)) return@setOnCheckedStateChangeListener
            Prefs.setIntervalMinutes(this, m)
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

        setupDevices()
        setupColors()
        setupHistory()

        val live = findViewById<CompoundButton>(R.id.cbLive)
        live.isChecked = Prefs.liveUpdates(this)
        live.setOnCheckedChangeListener { _, checked ->
            Prefs.setLiveUpdates(this, checked)
            if (checked && android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
            ) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), REQ_NOTIF)
            LiveUpdateService.sync(this)
        }
        LiveUpdateService.sync(this)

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

    // ---- Tabs and live preview ----

    /** The tab being shown. Kept here because the nav bar only updates its own selection after the listener returns. */
    private var currentTab = R.id.nav_devices

    private fun setupTabs() {
        val nav = findViewById<BottomNavigationView>(R.id.bottomNav)
        val panes = mapOf(
            R.id.nav_devices to R.id.paneDevices, R.id.nav_history to R.id.paneHistory, R.id.nav_look to R.id.paneLook,
            R.id.nav_colors to R.id.paneColors, R.id.nav_updates to R.id.paneUpdates,
        )
        nav.setOnItemSelectedListener { item ->
            currentTab = item.itemId
            panes.forEach { (menuId, paneId) -> findViewById<View>(paneId).visibility = if (menuId == item.itemId) View.VISIBLE else View.GONE }
            findViewById<View>(R.id.scroll).scrollTo(0, 0)
            if (item.itemId == R.id.nav_history) updateHistory()
            updatePreview()
            true
        }
    }

    /** Draws the widget (same renderer) in the preview box, always with all three devices; ones switched off are faded. */
    private fun updatePreview() {
        val styling = currentTab == R.id.nav_look || currentTab == R.id.nav_colors
        // Hidden still shows a small preview on Look and Colors, where you need to see your changes.
        val size = Prefs.previewSize(this).let { if (it == "hidden" && styling) "small" else it }
        val frame = findViewById<View>(R.id.previewFrame)
        frame.visibility = if (size == "hidden") View.GONE else View.VISIBLE
        val pad = ((if (size == "small") 8 else 20) * dp).toInt()
        frame.setPadding(pad, pad, pad, pad)
        val scale = if (size == "small") 0.55f else 1f
        val wDp = 96 * 3   // always all three; devices switched off are faded
        val holder = findViewById<FrameLayout>(R.id.previewHolder)
        holder.layoutParams = (holder.layoutParams as FrameLayout.LayoutParams).apply {
            width = (wDp * scale * dp).toInt()
            height = (116 * scale * dp).toInt()
        }
        findViewById<ImageView>(R.id.widget_image).setImageBitmap(WidgetRenderer.render(this, wDp * 4, 116 * 4, showAll = true))
        findViewById<ImageView>(R.id.widget_bg).imageAlpha = Prefs.bgAlpha(this) * 255 / 100
    }

    // ---- Which batteries, and the style ----

    private fun setupDevices() {
        val watch = findViewById<CompoundButton>(R.id.cbShowWatch)
        val phone = findViewById<CompoundButton>(R.id.cbShowPhone)
        watch.isChecked = Prefs.showWatch(this)
        phone.isChecked = Prefs.showPhone(this)
        val headset = findViewById<CompoundButton>(R.id.cbShowHeadset)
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

        val btIcons = mapOf(
            R.id.chipBtHeadphones to "headphones", R.id.chipBtSpeaker to "speaker", R.id.chipBtEarbuds to "earbuds",
            R.id.chipBtController to "controller", R.id.chipBtGeneric to "generic",
        )
        val btChips = findViewById<MaterialButtonToggleGroup>(R.id.chipsBtIcon)
        val d = resources.displayMetrics.density
        val tint = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(
                com.google.android.material.color.MaterialColors.getColor(btChips, com.google.android.material.R.attr.colorOnSecondaryContainer),
                com.google.android.material.color.MaterialColors.getColor(btChips, com.google.android.material.R.attr.colorOnSurface),
            ),
        )
        for ((id, kind) in btIcons) {
            val btn = findViewById<com.google.android.material.button.MaterialButton>(id)
            val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
            WidgetRenderer.drawBluetoothIcon(android.graphics.Canvas(b), 60f, 60f, 120f * 2.4f, Color.WHITE, kind)
            btn.icon = android.graphics.drawable.BitmapDrawable(resources, b)
            btn.iconTint = tint
            btn.iconSize = (30 * d).toInt()
        }
        btChips.check(btIcons.entries.firstOrNull { it.value == Prefs.btIcon(this) }?.key ?: R.id.chipBtHeadphones)
        btChips.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val kind = btIcons[id] ?: return@addOnButtonCheckedListener
            Prefs.setBtIcon(this, kind)
            BatteryWidgetProvider.updateAll(this)
        }

        val previewSize = findViewById<MaterialButtonToggleGroup>(R.id.rgPreviewSize)
        previewSize.check(when (Prefs.previewSize(this)) { "small" -> R.id.btnPreviewSmall; "hidden" -> R.id.btnPreviewHidden; else -> R.id.btnPreviewFull })
        previewSize.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            Prefs.setPreviewSize(this, when (id) { R.id.btnPreviewSmall -> "small"; R.id.btnPreviewHidden -> "hidden"; else -> "full" })
        }

        val style = findViewById<MaterialButtonToggleGroup>(R.id.rgStyle)
        style.check(if (Prefs.style(this) == "fill") R.id.btnFill else R.id.btnRing)
        style.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            Prefs.setStyle(this, if (id == R.id.btnFill) "fill" else "ring")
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
        MaterialAlertDialogBuilder(this)
            .setTitle("Choose a Bluetooth device")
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
            if (!ok) Toast.makeText(this, "Could not set up instant updates. Make sure the device is on and connected, then choose it again.", Toast.LENGTH_LONG).show()
            showHeadsetStatus()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_BT && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) chooseHeadset()
        else if (requestCode == REQ_BT) Toast.makeText(this, "Bluetooth permission is needed to read the device battery.", Toast.LENGTH_LONG).show()
    }

    private fun showHeadsetStatus() {
        val name = Prefs.headsetName(this)
        val address = Prefs.headsetAddress(this)
        findViewById<TextView>(R.id.tvHeadset).text = when {
            name == null -> "None chosen yet"
            !HeadphoneBattery.hasPermission(this) -> "$name (Bluetooth permission needed)"
            else -> {
                val level = address?.let { HeadphoneBattery.level(this, it) }
                if (level != null) "$name \u00b7 $level%" else "$name \u00b7 not connected"
            }
        }
        val instant = if (address != null && HeadsetPresence.isAssociated(this, address)) "on"
            else "not set up (tap Change and choose the device again)"
        val event = Prefs.lastBluetoothEvent(this) ?: "none yet"
        findViewById<TextView>(R.id.tvDiag).text = "Instant Bluetooth updates: $instant\nLast Bluetooth event: $event"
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
        val iconBox = findViewById<CompoundButton>(R.id.cbIconColor)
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
        dialog = MaterialAlertDialogBuilder(this)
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

    // ---- History tab ----

    private var historyDevice = "watch"
    private var historyRange = R.id.range12h

    private fun setupHistory() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.historyDevice)
        group.check(R.id.histWatch)
        group.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            historyDevice = when (id) { R.id.histPhone -> "phone"; R.id.histHeadset -> "headset"; else -> "watch" }
            findViewById<TextView>(R.id.tvHistPick).text = "Touch the graph to see the level at a time"
            updateHistory()
        }
        val range = findViewById<MaterialButtonToggleGroup>(R.id.historyRange)
        range.check(R.id.range12h)
        range.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            historyRange = id
            findViewById<TextView>(R.id.tvHistPick).text = "Touch the graph to see the level at a time"
            updateHistory()
        }
        findViewById<HistoryChartView>(R.id.historyChart).onSelect = { time, level ->
            val tv = findViewById<TextView>(R.id.tvHistPick)
            if (time == null) tv.text = "Touch the graph to see the level at a time"
            else {
                val day = if (DateUtils.isToday(time)) "Today" else if (DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS)) "Yesterday" else ""
                val clock = android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(time))
                val head = if (day.isEmpty()) clock else "$day $clock"
                tv.text = if (level == null) "$head \u00b7 no reading" else "$head \u00b7 ${level.first}%" + if (level.second) " (charging)" else ""
            }
        }
    }

    private var usageExpanded = false

    private fun updateUsage() {
        val card = findViewById<View>(R.id.cardUsage)
        card.visibility = if (historyDevice == "watch") View.VISIBLE else View.GONE
        if (historyDevice != "watch") return
        val sub = findViewById<TextView>(R.id.tvUsageSub)
        val rows = findViewById<LinearLayout>(R.id.usageRows)
        val note = findViewById<TextView>(R.id.tvUsageNote)
        rows.removeAllViews()
        val u = Prefs.usage(this)
        if (u == null || u.capacity <= 0f) {
            sub.text = "No data yet"
            note.text = "The watch needs a one-time permission to share this. On a computer with adb connected to the watch, run:\n" +
                "adb shell pm grant com.rrrrobert.watchbattery android.permission.DUMP\n" +
                "adb shell pm grant com.rrrrobert.watchbattery android.permission.PACKAGE_USAGE_STATS\n" +
                "The list then arrives within about an hour (or when you refresh)."
            return
        }
        val used = if (u.drain > 0f) u.drain / u.capacity * 100f else 0f
        sub.text = "Since the watch's last charge" + if (used > 0f) String.format(" \u00b7 about %.0f%% used in total", used) else ""
        val top = u.mah.maxOrNull()?.takeIf { it > 0f } ?: 1f
        val dp = resources.displayMetrics.density
        val accent = com.google.android.material.color.MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary)
        val track = com.google.android.material.color.MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurfaceVariant)
        val collapsedCount = 5
        val more = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnUsageMore)
        val canExpand = u.names.size > collapsedCount
        more.visibility = if (canExpand) View.VISIBLE else View.GONE
        more.text = if (usageExpanded) "Show fewer" else "Show all ${u.names.size}"
        more.setOnClickListener { usageExpanded = !usageExpanded; updateUsage() }
        val max = if (usageExpanded || !canExpand) u.names.size else collapsedCount
        for (i in 0 until max) {
            val pct = u.mah[i] / u.capacity * 100f
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, (6 * dp).toInt(), 0, 0) }
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            line.addView(TextView(this).apply {
                text = u.names[i]; setTextAppearance(R.style.RowTitle)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            line.addView(TextView(this).apply {
                text = if (pct < 0.1f) "<0.1%" else String.format("%.1f%%", pct); setTextAppearance(R.style.RowTitle)
            })
            val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                this.max = 1000
                progress = (u.mah[i] / top * 1000f).toInt().coerceIn(0, 1000)
                progressTintList = android.content.res.ColorStateList.valueOf(accent)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(track)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (6 * dp).toInt()).apply { topMargin = (4 * dp).toInt() }
            }
            row.addView(line); row.addView(bar)
            rows.addView(row)
        }
        val age = DateUtils.getRelativeTimeSpanString(u.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
        note.text = "Estimated by the watch itself, as a share of its battery. Updated $age. " +
            "These are rough: they cover only part of the total drain (the display and the link to the phone are not split out per app)."
    }

    private fun updateHistory() {
        updateUsage()
        val now = System.currentTimeMillis()
        val hour = DateUtils.HOUR_IN_MILLIS
        val all = History.load(this, historyDevice)
        fun rate(from: Long) = History.drainRate(all, from, now)?.let { String.format("%.1f %%/h", it) } ?: "not enough data"
        findViewById<TextView>(R.id.tvRate3).text = rate(now - 3 * hour)
        findViewById<TextView>(R.id.tvRate12).text = rate(now - 12 * hour)
        findViewById<TextView>(R.id.tvRate24).text = rate(now - 24 * hour)
        val charged = History.lastChargeTime(all)
        findViewById<TextView>(R.id.tvRateCharge).text =
            if (charged == null) "no charge in the log" else rate(charged)
        val r3 = History.drainRate(all, now - 3 * hour, now)
        val last = all.lastOrNull()
        fun span(ms: Long): String {
            val m = ms / DateUtils.MINUTE_IN_MILLIS
            return when {
                m >= 48 * 60 -> "${m / (24 * 60)} d ${m % (24 * 60) / 60} h"
                m >= 60 -> "${m / 60} h ${m % 60} m"
                else -> "$m m"
            }
        }
        val lines = ArrayList<String>()
        if (last?.charging == true) {
            val cr = History.chargeRate(all)
            lines += when {
                last.percent >= 100 -> "Fully charged."
                cr != null -> "Charging now \u00b7 about ${span(((100 - last.percent) / cr * 3_600_000).toLong())} to full."
                else -> "Charging now."
            }
        } else {
            if (r3 != null && r3 > 0.1 && last != null) {
                val h = last.percent / r3
                lines += "About ${if (h >= 48) "${(h / 24).toInt()} days" else String.format("%.0f hours", h)} left at the last 3 hours' rate."
            }
            val avg = (charged?.let { History.drainRate(all, it, now) } ?: History.drainRate(all, now - 24 * hour, now))
            if (avg != null && avg > 0.1) {
                val life = 100 / avg
                lines += "A full charge lasts about ${if (life >= 48) "${(life / 24).toInt()} days" else String.format("%.0f hours", life)} at the average since the last charge."
            }
            val lc = History.lastCharge(all)
            if (lc != null && last != null) {
                lines += "Off the charger for ${span(now - lc.t)} \u00b7 used ${maxOf(0, lc.percent - last.percent)}%."
            }
        }
        findViewById<TextView>(R.id.tvLeft).text = lines.joinToString("\n")
        val chart = findViewById<HistoryChartView>(R.id.historyChart)
        val (hours, stepMin, title) = when (historyRange) {
            R.id.range12h -> Triple(12L, 15L, "LAST 12 HOURS")
            R.id.range3d -> Triple(72L, 60L, "LAST 3 DAYS")
            R.id.range7d -> Triple(168L, 180L, "LAST 7 DAYS")
            else -> Triple(24L, 15L, "LAST 24 HOURS")
        }
        findViewById<TextView>(R.id.tvHistTitle).text = title
        chart.setRange(hours * hour, stepMin * DateUtils.MINUTE_IN_MILLIS)
        chart.setData(all)
        findViewById<TextView>(R.id.tvHistNote).text =
            if (all.isEmpty()) "No readings yet. History builds up as the widget updates, about every 15 minutes, and is kept for a week."
            else "Lines break where the app had no reading for a while. Charging stretches use a different color."
    }

    private fun showState() {
        if (findViewById<View>(R.id.paneHistory).visibility == View.VISIBLE) updateHistory()
        showHeadsetStatus()
        updatePreview()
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
