package com.turboroll.assist

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.InputStreamReader

/** Create, rename, duplicate, load, delete, import and export local configuration profiles. */
class ProfileManagerActivity : Activity() {
    private lateinit var list: LinearLayout
    private var pendingExport: String? = null
    companion object { private const val EXPORT_REQ = 9910; private const val IMPORT_REQ = 9911 }

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); render() }
    override fun onResume() { super.onResume(); if (::list.isInitialized) render() }

    private fun render() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)); setBackgroundColor(0xFF101820.toInt()) }
        root.addView(text("CONFIGURATION PROFILES", 11f, 0xFF73D8B2.toInt(), true))
        root.addView(text("Save targets, calibration, automation speed and overlay settings together. Learned hero-card templates and session history remain separate.", 13f, 0xFFB0BEC8.toInt(), false), lpTop(8))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Create profile") { createProfile() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        actions.addView(button("Import JSON") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE), IMPORT_REQ) }, LinearLayout.LayoutParams(0, dp(44), 1f))
        root.addView(actions, lpTop(12))
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12) })
        root.addView(button("Back") { finish() }, lpTop(8))
        setContentView(root)
        list.removeAllViews()
        val profiles = ProfileStore.all(this)
        if (profiles.isEmpty()) list.addView(text("No profiles saved yet. Create one to save the current setup.", 14f, 0xFFFFFFFF.toInt(), false))
        profiles.forEach { profile ->
            val active = profile.id == ProfileStore.activeId(this)
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12)); setBackgroundColor(0xFF1A2A35.toInt()) }
            card.addView(text(profile.name + if (active) "  ·  ACTIVE" else "", 16f, if (active) 0xFF73D8B2.toInt() else 0xFFFFFFFF.toInt(), true))
            card.addView(text("Updated ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(profile.updatedAt))}", 11f, 0xFFB0BEC8.toInt(), false), lpTop(4))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button("Load") { load(profile.id) }, weighted())
            row.addView(button("Save") { ProfileStore.saveCurrent(this@ProfileManagerActivity, profile.id, profile.name); render() }, weighted())
            row.addView(button("More") { more(profile.id) }, weighted())
            card.addView(row, lpTop(8)); list.addView(card, lpTop(8))
        }
    }

    private fun load(id: String) {
        val p = ProfileStore.byId(this, id) ?: return
        val running = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("auto_buy_active", false) || AppPrefs.autoRoll(this) || SessionStore.active(this)
        val apply = {
            if (running) {
                sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_STOP).setPackage(packageName))
                sendBroadcast(Intent(AutomationAccessibilityService.ACTION_STOP_ALL).setPackage(packageName))
                SessionStore.finish(this, "Stopped because profile '${p.name}' was loaded")
            }
            ProfileStore.apply(this, p)
            sendBroadcast(Intent(AutomationAccessibilityService.ACTION_REBUILD_OVERLAY).setPackage(packageName))
            Toast.makeText(this, "Loaded ${p.name}. Start automation manually when ready.", Toast.LENGTH_LONG).show()
            finish()
        }
        if (running) AlertDialog.Builder(this).setTitle("Stop automation and switch profile?")
            .setMessage("Loading a different profile will stop automation immediately. You must start it again manually.")
            .setNegativeButton("Cancel", null).setPositiveButton("Stop and load") { _, _ -> apply() }.show()
        else apply()
    }

    private fun more(id: String) {
        val p = ProfileStore.byId(this, id) ?: return
        val items = arrayOf("Rename", "Duplicate", "Export JSON", "Delete")
        AlertDialog.Builder(this).setTitle(p.name).setItems(items) { _, which -> when (which) {
            0 -> nameDialog("Rename profile", p.name) { ProfileStore.rename(this, id, it); render() }
            1 -> nameDialog("Duplicate profile", "${p.name} copy") { ProfileStore.duplicate(this, id, it); render() }
            2 -> { pendingExport = ProfileStore.export(p); startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "${p.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json"), EXPORT_REQ) }
            3 -> AlertDialog.Builder(this).setTitle("Delete profile?").setMessage("${p.name} will be removed from this device.").setNegativeButton("Cancel", null).setPositiveButton("Delete") { _, _ -> ProfileStore.delete(this, id); render() }.show()
        } }.show()
    }

    private fun createProfile() = nameDialog("Create profile", "My setup") { ProfileStore.create(this, it); render() }
    private fun nameDialog(title: String, initial: String, done: (String) -> Unit) {
        val input = EditText(this).apply { setText(initial); setSingleLine(true) }
        AlertDialog.Builder(this).setTitle(title).setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ -> done(input.text.toString()) }.show()
    }

    @Deprecated("SAF callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data); if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            when (requestCode) {
                EXPORT_REQ -> {
                    val content = pendingExport ?: return
                    contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                    pendingExport = null; Toast.makeText(this, "Profile exported", Toast.LENGTH_SHORT).show()
                }
                IMPORT_REQ -> {
                    val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read selected file")
                    val imported = ProfileStore.import(this, content) ?: error("Invalid profile JSON")
                    Toast.makeText(this, "Imported ${imported.name}. Load it when ready.", Toast.LENGTH_LONG).show(); render()
                }
            }
        } catch (e: Exception) { Toast.makeText(this, "File operation failed: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private fun text(v: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text = v; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD) }
    private fun button(v: String, click: () -> Unit) = Button(this).apply { text = v; isAllCaps = false; textSize = 12f; setOnClickListener { click() } }
    private fun weighted() = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) }
    private fun lpTop(v: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(v) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
