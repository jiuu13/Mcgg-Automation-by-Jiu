package com.turboroll.assist

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Automation speed, overlay controls, recovery policy and five-slot manual calibration. */
class SettingsActivity : Activity() {
    private val bg = 0xFF101820.toInt(); private val panel = 0xFF1A2630.toInt(); private val white = 0xFFEFF6F9.toInt(); private val muted = 0xFF9FB0B9.toInt(); private lateinit var regions: EditText
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); render() }
    private fun render() {
        val scroll = android.widget.ScrollView(this).apply { setBackgroundColor(bg) }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }; scroll.addView(root)
        root.addView(text("AUTOMATION SETTINGS", 22f, white, true))
        root.addView(text("Automation is adaptive at every speed. Slower modes allow more time for game animations; Fast mode still waits for screen changes before another action.", 12f, muted, false), top(6))
        val speed = Spinner(this).apply { adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Slow", "Balanced", "Fast")); setSelection(when (FeaturePrefs.speed(this@SettingsActivity)) { FeaturePrefs.SPEED_SLOW -> 0; FeaturePrefs.SPEED_FAST -> 2; else -> 1 }) }
        root.addView(text("Automation speed", 13f, white, true), top(12)); root.addView(speed, top(4))
        val resume = Switch(this).apply { text = "Automatically resume when the shop is verified"; setTextColor(white); isChecked = FeaturePrefs.autoResume(this@SettingsActivity) }
        root.addView(resume, top(12))
        root.addView(text("FLOATING OVERLAY", 11f, 0xFF73D8B2.toInt(), true), top(18))
        val visible = Switch(this).apply { text = "Show floating overlay in game"; setTextColor(white); isChecked = FeaturePrefs.overlayVisible(this@SettingsActivity) }
        root.addView(visible, top(6))
        var alphaLabel = text("Transparency: ${FeaturePrefs.overlayAlpha(this)}%", 12f, muted, false); root.addView(alphaLabel, top(8))
        root.addView(SeekBar(this).apply { max = 65; progress = FeaturePrefs.overlayAlpha(this@SettingsActivity) - 35; setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { alphaLabel.text = "Transparency: ${p + 35}%" }; override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) {} }) }, top(2))
        var scaleLabel = text("Overlay size: ${FeaturePrefs.overlayScale(this)}%", 12f, muted, false); root.addView(scaleLabel, top(8))
        root.addView(SeekBar(this).apply { max = 65; progress = FeaturePrefs.overlayScale(this@SettingsActivity) - 70; setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { scaleLabel.text = "Overlay size: ${p + 70}%" }; override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) {} }) }, top(2))
        root.addView(text("SHOP SLOT CALIBRATION", 11f, 0xFF73D8B2.toInt(), true), top(18))
        root.addView(text("Enter five card rectangles, one per line, as x%,y%,width%,height%. Coordinates are normalized to the captured screen. Clear calibration to return to adaptive landscape/portrait defaults. After saving, run Test Recognition in the scanner before automation.", 12f, muted, false), top(6))
        regions = EditText(this).apply { hint = "x,y,w,h\n... five lines"; setTextColor(white); setHintTextColor(muted); textSize = 12f; minLines = 6; gravity = Gravity.TOP; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE; setPadding(dp(10), dp(8), dp(10), dp(8)); setBackgroundColor(panel); setText(ShopLayoutStore.regions(this@SettingsActivity, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels).takeIf { FeaturePrefs.layoutJson(this@SettingsActivity, resources.displayMetrics.widthPixels >= resources.displayMetrics.heightPixels).isNotBlank() }?.joinToString("\n") { "${it.x},${it.y},${it.width},${it.height}" } ?: "") }
        root.addView(regions, top(8))
        root.addView(Button(this).apply { text = "Test Recognition"; setOnClickListener { startActivity(android.content.Intent(this@SettingsActivity, ShopScannerActivity::class.java)) } }, top(7))
        root.addView(text("DATABASE UPDATES", 11f, 0xFF73D8B2.toInt(), true), top(18))
        root.addView(text("The updater checks GitHub Releases for a hero-database.json asset, verifies a published SHA-256 digest when present, backs up the previous database, then applies updates after a safe validation boundary. A release asset must be published for updates to be available.", 12f, muted, false), top(6))
        root.addView(Button(this).apply { text = "Check for database update"; setOnClickListener { HeroDatabaseUpdater.checkNow(this@SettingsActivity) { msg -> runOnUiThread { Toast.makeText(this@SettingsActivity, msg, Toast.LENGTH_LONG).show() } }; Toast.makeText(this@SettingsActivity, "Update check started", Toast.LENGTH_SHORT).show() } }, top(6))
        root.addView(Button(this).apply { text = "Rollback previous database"; setOnClickListener {
            val active = SessionStore.active(this@SettingsActivity) || getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("auto_buy_active", false)
            val ok = HeroDatabaseUpdater.rollback(this@SettingsActivity)
            val message = when { !ok -> "No valid backup database found"; active -> "Rollback queued · it will apply at the next safe scan boundary"; else -> "Previous database restored" }
            Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_LONG).show()
        } }, top(5))
        root.addView(Button(this).apply { text = "Save settings"; setOnClickListener {
            FeaturePrefs.setSpeed(this@SettingsActivity, when (speed.selectedItemPosition) { 0 -> FeaturePrefs.SPEED_SLOW; 2 -> FeaturePrefs.SPEED_FAST; else -> FeaturePrefs.SPEED_BALANCED })
            FeaturePrefs.setAutoResume(this@SettingsActivity, resume.isChecked); FeaturePrefs.setOverlayVisible(this@SettingsActivity, visible.isChecked)
            // Persist the values rendered by the two sliders (stored in their labels).
            FeaturePrefs.setOverlayAlpha(this@SettingsActivity, alphaLabel.text.toString().substringAfter(": ").substringBefore("%").toIntOrNull() ?: 92)
            FeaturePrefs.setOverlayScale(this@SettingsActivity, scaleLabel.text.toString().substringAfter(": ").substringBefore("%").toIntOrNull() ?: 100)
            val parsed = regions.text.toString().lines().mapNotNull { line -> val a = line.split(',', ';').mapNotNull { it.trim().toFloatOrNull() }; if (a.size == 4) ShopLayoutStore.Region(a[0],a[1],a[2],a[3]) else null }
            if (regions.text.isNotBlank() && !ShopLayoutStore.setRegions(this@SettingsActivity, parsed, resources.displayMetrics.widthPixels >= resources.displayMetrics.heightPixels)) { Toast.makeText(this@SettingsActivity, "Enter exactly five valid rectangles", Toast.LENGTH_LONG).show(); return@setOnClickListener }
            if (regions.text.isBlank()) ShopLayoutStore.clear(this@SettingsActivity)
            ProfileStore.saveActive(this@SettingsActivity)
            sendBroadcast(android.content.Intent(AutomationAccessibilityService.ACTION_REBUILD_OVERLAY).setPackage(packageName))
            Toast.makeText(this@SettingsActivity, "Settings saved", Toast.LENGTH_SHORT).show(); finish()
        } }, top(16))
        root.addView(Button(this).apply { text = "Back"; setOnClickListener { finish() } }, top(6))
        setContentView(scroll)
    }
    private fun text(v: String, s: Float, c: Int, b: Boolean) = TextView(this).apply { text = v; textSize = s; setTextColor(c); if (b) setTypeface(typeface, android.graphics.Typeface.BOLD) }
    private fun top(v: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(v) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
