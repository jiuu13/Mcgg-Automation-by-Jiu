package com.turboroll.assist

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : android.app.Activity() {
    private val bg = Color.rgb(16, 24, 32)
    private val panel = Color.rgb(26, 38, 48)
    private val accent = Color.rgb(115, 216, 178)
    private val primaryText = Color.rgb(239, 246, 249)
    private val mutedText = Color.rgb(159, 176, 185)
    private val fields = linkedMapOf<String, EditText>()
    private lateinit var serviceStatus: TextView
    private lateinit var autoRollSwitch: Switch
    private lateinit var intervalLabel: TextView
    private lateinit var sellSlotsEdit: EditText
    private lateinit var sellModeSpinner: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0
        HeroDatabaseUpdater.initialize(this)
        if (ProfileStore.all(this).isEmpty()) ProfileStore.create(this, "Default")
        HeroDatabaseUpdater.check(this) { message -> runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() } }
        buildScreen()
        requestNotificationPermissionOnFirstLaunch()
    }

    private fun requestNotificationPermissionOnFirstLaunch() {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = getSharedPreferences("turboroll_onboarding", MODE_PRIVATE)
        if (prefs.getBoolean("notification_permission_prompted", false)) return
        prefs.edit().putBoolean("notification_permission_prompted", true).apply()
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        android.app.AlertDialog.Builder(this)
            .setTitle("Allow notifications?")
            .setMessage("Mcgg Automation by Jiu uses notifications to show screen-capture status and automation updates, such as purchases, rerolls, pauses, and errors. You can deny this, but some notification updates may not appear in the notification shade.")
            .setPositiveButton("Continue") { _, _ ->
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7301)
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7301 && grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Notifications are disabled. Some status updates may not appear in the notification shade.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::serviceStatus.isInitialized) updateServiceStatus()
    }

    override fun onPause() { ProfileStore.saveActive(this); super.onPause() }

    private fun buildScreen() {
        fields.clear()
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }
        scroll.addView(root)

        val brandImage = ImageView(this).apply {
            setImageResource(R.drawable.mcgg_automation_brand)
            contentDescription = "Mcgg Automation by Jiu app logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
        }
        root.addView(brandImage, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(236)
        ).apply { bottomMargin = dp(6) })
        root.addView(text("Mcgg Automation by Jiu", 20f, primaryText, true))
        root.addView(text("Magic Chess automation · Built by Jiu", 13f, mutedText, false))
        root.addView(space(18))

        val statusCard = card()
        statusCard.addView(text("ACCESSIBILITY SERVICE", 11f, mutedText, true))
        serviceStatus = text("Checking service…", 16f, primaryText, true)
        statusCard.addView(serviceStatus, marginTop(8))
        statusCard.addView(actionButton("Open accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, marginTop(12))
        root.addView(statusCard)
        root.addView(space(14))

        val launchCard = card()
        launchCard.addView(text("TARGET GAME", 11f, mutedText, true))
        launchCard.addView(text("Magic Chess Go Go", 18f, primaryText, true), marginTop(8))
        launchCard.addView(text("Automation controls appear only while the target game is in the foreground.", 13f, mutedText, false), marginTop(4))
        launchCard.addView(actionButton("Open Magic Chess Go Go") { launchTargetGame() }, marginTop(12))
        root.addView(launchCard)
        root.addView(space(14))

        val heroCard = card()
        heroCard.addView(text("HERO DATABASE", 11f, mutedText, true))
        heroCard.addView(text("Hero Library & Gallery", 18f, primaryText, true), marginTop(8))
        heroCard.addView(text("Browse the active hero roster, filter by cost, role and faction, and review hero skills from your supplied database.", 13f, mutedText, false), marginTop(4))
        heroCard.addView(actionButton("Open Hero Library") {
            startActivity(Intent(this, HeroLibraryActivity::class.java))
        }, marginTop(12))
        root.addView(heroCard)
        root.addView(space(14))

        val targetCard = card()
        targetCard.addView(text("TARGET-BASED AUTO BUY", 11f, mutedText, true))
        targetCard.addView(text("Choose multiple heroes to purchase", 18f, primaryText, true), marginTop(8))
        targetCard.addView(text("Select heroes from the active season roster. Auto Buy acts only on confidently recognized selected heroes and rerolls when no eligible target is available.", 13f, mutedText, false), marginTop(4))
        targetCard.addView(actionButton("Select / edit target heroes") {
            startActivity(Intent(this, HeroTargetActivity::class.java))
        }, marginTop(12))
        root.addView(targetCard)
        root.addView(space(14))

        val recognitionCard = card()
        recognitionCard.addView(text("AUTOMATIC SHOP RECOGNITION", 11f, mutedText, true))
        recognitionCard.addView(text("Learn shop-card images for selected targets", 18f, primaryText, true), marginTop(8))
        recognitionCard.addView(text("Enable screen capture and save one shop-card sample for every selected target. Auto Buy then matches the five shop slots locally.", 13f, mutedText, false), marginTop(4))
        recognitionCard.addView(actionButton("Open Shop Hero Scanner") {
            startActivity(Intent(this, ShopScannerActivity::class.java))
        }, marginTop(12))
        root.addView(recognitionCard)
        root.addView(space(14))

        val automationCard = card()
        automationCard.addView(text("AUTOMATION CONTROL", 11f, mutedText, true))
        automationCard.addView(text("Start the complete engine", 18f, primaryText, true), marginTop(8))
        automationCard.addView(text("One start command enables Auto Scan, selected-hero purchasing, and rerolling. Automation does not depend on the floating panel remaining visible.", 12f, mutedText, false), marginTop(5))
        automationCard.addView(actionButton("Start Automation") { startAutomationFromDashboard() }, marginTop(10))
        automationCard.addView(actionButton("Stop All Automation") {
            AppPrefs.setAutoRoll(this, false)
            sendBroadcast(Intent(AutomationAccessibilityService.ACTION_STOP_ALL).setPackage(packageName))
            sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_STOP).setPackage(packageName))
            Toast.makeText(this, "Stop requested · automation actions cancelled", Toast.LENGTH_SHORT).show()
        }, marginTop(6))
        root.addView(automationCard)
        root.addView(space(14))

        val toolsCard = card()
        toolsCard.addView(text("WORKSPACE", 11f, mutedText, true))
        toolsCard.addView(actionButton("Activity Log & Session Statistics") { startActivity(Intent(this, ActivityLogActivity::class.java)) }, marginTop(8))
        toolsCard.addView(actionButton("Configuration Profiles · Save / Load / Import / Export") { startActivity(Intent(this, ProfileManagerActivity::class.java)) }, marginTop(6))
        toolsCard.addView(actionButton("Automation Settings · Speed / Overlay / Calibration / Updates") { startActivity(Intent(this, SettingsActivity::class.java)) }, marginTop(6))
        toolsCard.addView(actionButton("Guided Permission Setup") { startActivity(Intent(this, SetupWizardActivity::class.java)) }, marginTop(6))
        root.addView(toolsCard)
        root.addView(space(14))

        val autoCard = card()
        autoCard.addView(text("AUTO ROLL", 11f, mutedText, true))
        autoRollSwitch = Switch(this).apply {
            text = "Enable auto roll while the game is active"
            setTextColor(primaryText)
            textSize = 14f
            isChecked = AppPrefs.autoRoll(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                AppPrefs.setAutoRoll(this@MainActivity, checked)
                sendServiceCommand(if (checked) AutomationAccessibilityService.ACTION_START_ROLL else AutomationAccessibilityService.ACTION_STOP_ROLL)
            }
        }
        autoCard.addView(autoRollSwitch, marginTop(8))
        intervalLabel = text("Roll interval: ${AppPrefs.rollInterval(this)} ms", 13f, primaryText, true)
        autoCard.addView(intervalLabel, marginTop(10))
        val seek = SeekBar(this).apply {
            max = 190
            progress = ((AppPrefs.rollInterval(this@MainActivity).toInt() - 100) / 10).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val interval = 100 + progress * 10
                    intervalLabel.text = "Roll interval: $interval ms"
                    if (fromUser) AppPrefs.setRollInterval(this@MainActivity, interval)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        autoCard.addView(seek, marginTop(4))
        autoCard.addView(text("Use a longer interval if taps are being missed. Rolling starts only after you enable it and open the game.", 12f, mutedText, false), marginTop(4))
        root.addView(autoCard)
        root.addView(space(14))

        val configCard = card()
        configCard.addView(text("MANUAL COORDINATE CALIBRATION", 11f, mutedText, true))
        configCard.addView(text("Enter screen positions as percentages (0–100). Coordinates are stored on this device only. Leave a pair blank until you have calibrated it.", 12f, mutedText, false), marginTop(8))
        addCoordinatePair(configCard, "Roll button", AppPrefs.ROLL_X, AppPrefs.ROLL_Y)
        addCoordinatePair(configCard, "Deploy drag start", AppPrefs.DEPLOY_FROM_X, AppPrefs.DEPLOY_FROM_Y)
        addCoordinatePair(configCard, "Deploy drag destination", AppPrefs.DEPLOY_TO_X, AppPrefs.DEPLOY_TO_Y)
        addCoordinatePair(configCard, "Sell button / sell drop zone", AppPrefs.SELL_X, AppPrefs.SELL_Y)
        configCard.addView(text("Shop hero card tap row (Y %)", 13f, primaryText, true), marginTop(14))
        val shopTapY = coordinateEdit(AppPrefs.SHOP_CARD_TAP_Y, "Y %")
        if (AppPrefs.coordinate(this, AppPrefs.SHOP_CARD_TAP_Y) < 0f) shopTapY.setText("26.4")
        configCard.addView(shopTapY, marginTop(6))

        configCard.addView(text("Gold counter OCR region (X, Y, Width, Height %)", 13f, primaryText, true), marginTop(16))
        configCard.addView(text("Draw a tight rectangle around the current gold number. Auto Buy reads this region before buying or rerolling and stops when gold is at or below your threshold.", 12f, mutedText, false), marginTop(4))
        addCoordinateQuad(configCard, AppPrefs.GOLD_REGION_X, AppPrefs.GOLD_REGION_Y, AppPrefs.GOLD_REGION_W, AppPrefs.GOLD_REGION_H)
        configCard.addView(actionButton("Save coordinates") { saveCoordinates() }, marginTop(14))
        root.addView(configCard)
        root.addView(space(14))

        val sellAllCard = card()
        sellAllCard.addView(text("AUTO SELL ALL BOARD HEROES", 11f, mutedText, true))
        sellAllCard.addView(text("Battle board: ${AppPrefs.BOARD_COLUMNS} columns × ${AppPrefs.BOARD_ROWS} rows = ${AppPrefs.BOARD_SLOT_COUNT} cells. Enter one center coordinate per board tile as X%,Y%, in row order: top-left to top-right, then continue row by row. Bench slots are separate and are not included.", 12f, mutedText, false), marginTop(6))
        sellModeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Select unit → tap sell button", "Drag unit → sell zone"))
            setSelection(if (AppPrefs.sellMode(this@MainActivity) == AppPrefs.SELL_MODE_DRAG_TO_ZONE) 1 else 0)
        }
        sellAllCard.addView(text("Sell interaction", 13f, primaryText, true), marginTop(10))
        sellAllCard.addView(sellModeSpinner, marginTop(4))
        sellSlotsEdit = EditText(this).apply {
            hint = "21 board cells — one X%,Y% pair per line\nTop row: left → right\nMiddle row: left → right\nBottom row: left → right"
            setText(AppPrefs.sellSlotText(this@MainActivity))
            setTextColor(primaryText); setHintTextColor(mutedText); textSize = 13f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 6; gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = rounded(Color.rgb(36, 51, 62), 10)
        }
        sellAllCard.addView(sellSlotsEdit, marginTop(8))
        sellAllCard.addView(text("For a full-board pass, configure all 21 tile centers. The automation attempts the configured positions in the order entered; it does not currently detect whether a tile is occupied. A one-cell setup is suitable for calibration. Empty-cell behavior must be checked before attempting all 21. Auto Sell is a separate manual action and does not run automatically during Auto Buy.", 11f, mutedText, false), marginTop(6))
        sellAllCard.addView(actionButton("Save Auto Sell settings") { saveCoordinates() }, marginTop(10))
        root.addView(sellAllCard)
        root.addView(space(14))

        val arenaCard = card()
        arenaCard.addView(text("ARENA SETTING", 11f, mutedText, true))
        val arenaLabel = text("Arena level: ${AppPrefs.arenaLevel(this)}", 14f, primaryText, true)
        arenaCard.addView(arenaLabel, marginTop(8))
        arenaCard.addView(SeekBar(this).apply {
            max = 8
            progress = AppPrefs.arenaLevel(this@MainActivity) - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val level = progress + 1
                    arenaLabel.text = "Arena level: $level"
                    if (fromUser) AppPrefs.setArenaLevel(this@MainActivity, level)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }, marginTop(4))
        root.addView(arenaCard)
        root.addView(space(18))
        root.addView(text("Privacy: no login, subscription, or analytics SDK. Hero recognition and gold-counter OCR are processed locally from Android's user-approved screen capture. The app uses an internet connection only to check the configured GitHub Releases endpoint for optional hero-database updates. The accessibility service sends visible touch gestures and does not read game window nodes.", 12f, mutedText, false))
        setContentView(scroll)
        updateServiceStatus()
    }

    private fun startAutomationFromDashboard() {
        val accessibility = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = accessibility.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.name == AutomationAccessibilityService::class.java.name }
        if (!enabled) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Enable Accessibility first")
                .setMessage("Mcgg Automation by Jiu needs its Accessibility service to send the visible purchase and reroll taps. Enable it in Android Settings, then return here.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open Settings") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .show()
            return
        }
        if (!getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("capture_active", false)) {
            Toast.makeText(this, "Start screen capture first. Android requires fresh consent for each capture session.", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, ShopScannerActivity::class.java))
            return
        }
        val launch = packageManager.getLaunchIntentForPackage(AutomationAccessibilityService.TARGET_PACKAGE)
        if (launch == null) {
            Toast.makeText(this, "Magic Chess Go Go was not found on this device.", Toast.LENGTH_LONG).show()
            return
        }
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("pending_auto_start", true).apply()
        Toast.makeText(this, "Opening Magic Chess. Automation will start as soon as the game is detected.", Toast.LENGTH_LONG).show()
        startActivity(launch)
    }

    private fun addCoordinatePair(container: LinearLayout, label: String, xKey: String, yKey: String) {
        container.addView(text(label, 13f, primaryText, true), marginTop(14))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val x = coordinateEdit(xKey, "X %")
        val y = coordinateEdit(yKey, "Y %")
        row.addView(x, weightedParams())
        row.addView(widthSpace(8))
        row.addView(y, weightedParams())
        container.addView(row, marginTop(6))
    }

    private fun addCoordinateQuad(container: LinearLayout, xKey: String, yKey: String, wKey: String, hKey: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(xKey to "X%", yKey to "Y%", wKey to "W%", hKey to "H%").forEachIndexed { index, pair ->
            if (index > 0) row.addView(widthSpace(5))
            row.addView(coordinateEdit(pair.first, pair.second), LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        container.addView(row, marginTop(6))
    }

    private fun coordinateEdit(key: String, hint: String): EditText {
        val current = AppPrefs.coordinate(this, key)
        val edit = EditText(this).apply {
            this.hint = hint
            setHintTextColor(mutedText)
            setTextColor(primaryText)
            textSize = 14f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.rgb(36, 51, 62), 10)
            if (current >= 0f) setText(String.format(Locale.US, "%.1f", current))
        }
        fields[key] = edit
        return edit
    }

    private fun saveCoordinates() {
        for ((key, field) in fields) {
            val raw = field.text.toString().trim()
            if (raw.isEmpty()) {
                AppPrefs.setCoordinate(this, key, -1f)
                continue
            }
            val value = raw.toFloatOrNull()
            if (value == null || value !in 0f..100f) {
                field.error = "Enter a value from 0 to 100"
                return
            }
            AppPrefs.setCoordinate(this, key, value)
        }
        if (AppPrefs.hasGoldRegion(this)) {
            val x = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_X)
            val y = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_Y)
            val w = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_W)
            val h = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_H)
            if (x + w > 100.01f || y + h > 100.01f) {
                Toast.makeText(this, "Gold OCR region must stay inside the screen", Toast.LENGTH_LONG).show()
                return
            }
        }

        val rawSlots = if (::sellSlotsEdit.isInitialized) sellSlotsEdit.text.toString() else AppPrefs.sellSlotText(this)
        val nonEmptyLines = rawSlots.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (nonEmptyLines.size > AppPrefs.BOARD_SLOT_COUNT) {
            sellSlotsEdit.error = "The battle board has 21 cells (7 × 3). Enter no more than 21 coordinates."
            return
        }
        if (nonEmptyLines.isNotEmpty()) {
            val parsed = nonEmptyLines.map { line ->
                val parts = line.split(',', ';', ' ', '\t').filter { it.isNotBlank() }
                val x = parts.getOrNull(0)?.toFloatOrNull()
                val y = parts.getOrNull(1)?.toFloatOrNull()
                x != null && y != null && x in 0f..100f && y in 0f..100f
            }
            if (parsed.any { !it }) {
                sellSlotsEdit.error = "Use one valid X%,Y% pair per line (0–100)"
                return
            }
        }
        AppPrefs.setSellSlotText(this, rawSlots)
        if (::sellModeSpinner.isInitialized) {
            AppPrefs.setSellMode(this, if (sellModeSpinner.selectedItemPosition == 1) AppPrefs.SELL_MODE_DRAG_TO_ZONE else AppPrefs.SELL_MODE_SELECT_THEN_TAP)
        }
        Toast.makeText(this, "Saved ${nonEmptyLines.size}/${AppPrefs.BOARD_SLOT_COUNT} board tile coordinates", Toast.LENGTH_SHORT).show()
    }

    private fun launchTargetGame() {
        val launch = packageManager.getLaunchIntentForPackage(AutomationAccessibilityService.TARGET_PACKAGE)
        if (launch == null) {
            Toast.makeText(this, "Magic Chess Go Go is not installed", Toast.LENGTH_LONG).show()
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
    }

    private fun updateServiceStatus() {
        val enabled = isAccessibilityServiceEnabled()
        serviceStatus.text = if (enabled) "● Enabled — ready for the target game" else "● Disabled — enable it in Android settings"
        serviceStatus.setTextColor(if (enabled) accent else Color.rgb(255, 183, 102))
        if (::autoRollSwitch.isInitialized && autoRollSwitch.isChecked != AppPrefs.autoRoll(this)) {
            autoRollSwitch.isChecked = AppPrefs.autoRoll(this)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val expected = ComponentName(this, AutomationAccessibilityService::class.java)
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == expected.packageName && it.resolveInfo.serviceInfo.name == expected.className }
    }

    private fun sendServiceCommand(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(panel, 16)
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun actionButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(Color.rgb(12, 29, 25))
        background = rounded(accent, 12)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun space(heightDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(heightDp))
    }

    private fun widthSpace(widthDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
    }

    private fun marginTop(top: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    private fun weightedParams() = LinearLayout.LayoutParams(0, dp(48), 1f)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
