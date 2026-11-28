package com.turboroll.assist

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Guided explanation for Android 14+ accessibility, notification and MediaProjection setup. */
class SetupWizardActivity : Activity() {
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); render() }
    override fun onResume() { super.onResume(); if (::status.isInitialized) refreshStatus() }
    private fun render() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(20), dp(18), dp(24)); setBackgroundColor(0xFF101820.toInt()) }
        root.addView(TextView(this).apply { text = "GUIDED SETUP"; textSize = 22f; setTextColor(0xFFEFF6F9.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD) })
        root.addView(TextView(this).apply { text = "Mcgg Automation by Jiu needs explicit Android permissions. Nothing is enabled silently."; textSize = 13f; setTextColor(0xFF9FB0B9.toInt()) }, top(6))
        root.addView(TextView(this).apply { text = "1 · Accessibility service\nAllows Mcgg Automation by Jiu to send game taps only while Magic Chess Go Go is in the foreground. It does not read game window nodes. Enable 'Mcgg Automation by Jiu automation' in Android Accessibility settings."; textSize = 13f; setTextColor(0xFFEFF6F9.toInt()) }, top(16))
        root.addView(Button(this).apply { text = "Open Accessibility Settings"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }, top(6))
        root.addView(TextView(this).apply { text = "2 · Screen capture\nAndroid 14 requires a fresh MediaProjection consent for every new capture session. Open the scanner and approve the system screen-sharing dialog. Android's capture indicator remains visible while active."; textSize = 13f; setTextColor(0xFFEFF6F9.toInt()) }, top(16))
        root.addView(Button(this).apply { text = "Open Shop Scanner / Request Screen Capture"; setOnClickListener { startActivity(Intent(this@SetupWizardActivity, ShopScannerActivity::class.java)) } }, top(6))
        root.addView(TextView(this).apply { text = "3 · Notifications\nNotifications show capture and automation status, alerts, pauses, purchases and database-update results. You can deny them, but notification-shade updates will be unavailable."; textSize = 13f; setTextColor(0xFFEFF6F9.toInt()) }, top(16))
        root.addView(Button(this).apply { text = "Open App Notification Settings"; setOnClickListener { startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)) } }, top(6))
        status = TextView(this).apply { textSize = 13f; setTextColor(0xFF73D8B2.toInt()) }; root.addView(status, top(16))
        root.addView(Button(this).apply { text = "Back"; setOnClickListener { finish() } }, top(14))
        setContentView(root); refreshStatus()
    }
    private fun refreshStatus() {
        val mgr = getSystemService(ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        val enabled = mgr.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { it.resolveInfo.serviceInfo.name == AutomationAccessibilityService::class.java.name }
        val capture = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("capture_active", false)
        status.text = "Accessibility: ${if (enabled) "Enabled" else "Not enabled"}\nScreen capture: ${if (capture) "Active" else "Not active · consent required to start"}\nNotification permission: ${if (android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) "Granted" else "Not granted"}"
    }
    private fun top(v: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(v) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
