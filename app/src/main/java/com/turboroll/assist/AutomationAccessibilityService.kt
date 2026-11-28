package com.turboroll.assist

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Local accessibility gesture service. It does not retrieve window nodes or OCR the game.
 * Gestures are allowed only while the configured target package is in the foreground.
 */
class AutomationAccessibilityService : AccessibilityService() {
    companion object {
        const val TARGET_PACKAGE = "com.mobilechess.gp"
        const val ACTION_START_ROLL = "com.turboroll.assist.START_ROLL"
        const val ACTION_STOP_ROLL = "com.turboroll.assist.STOP_ROLL"
        const val ACTION_DEPLOY = "com.turboroll.assist.DEPLOY"
        const val ACTION_SELL = "com.turboroll.assist.SELL"
        const val ACTION_BUY_SLOT = "com.turboroll.assist.BUY_SLOT"
        const val ACTION_TAP_ROLL = "com.turboroll.assist.TAP_ROLL"
        const val ACTION_SELL_ALL = "com.turboroll.assist.SELL_ALL"
        const val ACTION_STOP_SELL_ALL = "com.turboroll.assist.STOP_SELL_ALL"
        const val ACTION_STOP_ALL = "com.turboroll.assist.STOP_ALL"
        const val ACTION_REFRESH_OVERLAY = "com.turboroll.assist.REFRESH_OVERLAY"
        const val ACTION_REBUILD_OVERLAY = "com.turboroll.assist.REBUILD_OVERLAY"
        const val ACTION_REVIEW_REQUIRED = "com.turboroll.assist.REVIEW_REQUIRED"
        const val ACTION_REVIEW_DECISION = "com.turboroll.assist.REVIEW_DECISION"
        const val ACTION_CANCEL_AUTOMATION_GESTURE = "com.turboroll.assist.CANCEL_AUTOMATION_GESTURE"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var targetForeground = false
    private var overlay: View? = null
    private var windowManager: WindowManager? = null
    private var receiverRegistered = false
    @Volatile private var sellAllActive = false
    // Android cannot retract a GestureDescription after the system has accepted it.
    // This epoch invalidates completion callbacks and prevents queued logic from
    // treating an already-dispatched gesture as a confirmed purchase/reroll after Stop.
    @Volatile private var automationGestureEpoch = 0L
    private var sellAllPoints: List<Pair<Float, Float>> = emptyList()
    private var sellAllIndex = 0
    private var sellAllStage = 0

    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_START_ROLL -> startRollLoop()
                ACTION_STOP_ROLL -> stopRollLoop()
                ACTION_STOP_ALL -> {
                    stopRollLoop()
                    stopSellAll("All automation stopped")
                    cancelGesture()
                    sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_STOP).setPackage(packageName))
                }
                ACTION_CANCEL_AUTOMATION_GESTURE -> cancelGesture()
                ACTION_DEPLOY -> deployOnce()
                ACTION_SELL -> sellOnce()
                ACTION_SELL_ALL -> startSellAll()
                ACTION_STOP_SELL_ALL -> stopSellAll("Auto Sell stopped")
                ACTION_REFRESH_OVERLAY -> updateOverlayVisibility()
                ACTION_REBUILD_OVERLAY -> { hideOverlay(); updateOverlayVisibility() }
                ACTION_REVIEW_REQUIRED -> showRecognitionReview(intent)
                ACTION_REVIEW_DECISION -> sendBroadcast(Intent(ShopCaptureService.ACTION_REVIEW_DECISION).setPackage(packageName).putExtras(intent))
                ACTION_BUY_SLOT -> buyShopSlot(intent.getIntExtra("slot", 0), intent.getStringExtra("hero_name") ?: "Unknown", intent.getIntExtra("hero_cost", 0))
                ACTION_TAP_ROLL -> tapRollOnce(intent.getIntExtra("reroll_cost", AppPrefs.rerollCost(this@AutomationAccessibilityService)))
            }
        }
    }

    private val rollRunnable = object : Runnable {
        override fun run() {
            if (!targetForeground || !AppPrefs.autoRoll(this@AutomationAccessibilityService)) return
            if (AppPrefs.hasPair(this@AutomationAccessibilityService, AppPrefs.ROLL_X, AppPrefs.ROLL_Y)) {
                val (x, y) = screenPoint(AppPrefs.ROLL_X, AppPrefs.ROLL_Y)
                tap(x, y)
            } else {
                showToast("Set the roll button coordinates first")
                AppPrefs.setAutoRoll(this@AutomationAccessibilityService, false)
                refreshOverlay()
                return
            }
            handler.postDelayed(this, AppPrefs.rollInterval(this@AutomationAccessibilityService))
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(ACTION_START_ROLL)
            addAction(ACTION_STOP_ROLL)
            addAction(ACTION_DEPLOY)
            addAction(ACTION_SELL)
            addAction(ACTION_BUY_SLOT)
            addAction(ACTION_TAP_ROLL)
            addAction(ACTION_SELL_ALL)
            addAction(ACTION_STOP_SELL_ALL)
            addAction(ACTION_STOP_ALL)
            addAction(ACTION_CANCEL_AUTOMATION_GESTURE)
            addAction(ACTION_REFRESH_OVERLAY)
            addAction(ACTION_REBUILD_OVERLAY)
            addAction(ACTION_REVIEW_REQUIRED)
            addAction(ACTION_REVIEW_DECISION)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(commandReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerLegacyReceiver(filter)
        }
        receiverRegistered = true
        targetForeground = rootInActiveWindow?.packageName?.toString() == TARGET_PACKAGE
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("target_game_foreground", targetForeground).apply()
        sendBroadcast(Intent(ShopCaptureService.ACTION_GAME_FOREGROUND_CHANGED).setPackage(packageName).putExtra("foreground", targetForeground))
        if (targetForeground) maybeStartPendingAutomation()
        updateOverlayVisibility()
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyReceiver(filter: IntentFilter) {
        registerReceiver(commandReceiver, filter)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        val isTarget = pkg == TARGET_PACKAGE
        if (isTarget != targetForeground) {
            targetForeground = isTarget
            updateOverlayVisibility()
            sendBroadcast(Intent(ShopCaptureService.ACTION_GAME_FOREGROUND_CHANGED).setPackage(packageName).putExtra("foreground", targetForeground))
            if (targetForeground) maybeStartPendingAutomation()
            if (!targetForeground) {
                stopRollLoop()
                stopSellAll("Auto Sell stopped · game left foreground")
                // Auto Buy is paused by the capture service; it is not discarded and can
                // resume only after the game and shop are reliably detected again.
            } else if (AppPrefs.autoRoll(this)) startRollLoop()
        }
    }

    private fun maybeStartPendingAutomation() {
        val prefs = getSharedPreferences("shop_scan_results", MODE_PRIVATE)
        if (prefs.getBoolean("pending_auto_start", false) && prefs.getBoolean("capture_active", false)) {
            prefs.edit().putBoolean("pending_auto_start", false).apply()
            handler.post { sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_START).setPackage(packageName)) }
        }
    }

    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_DOWN && FeaturePrefs.overlayExpanded(this)) {
            collapseOverlay()
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() {
        stopRollLoop()
        stopSellAll("Auto Sell interrupted")
        sendBroadcast(Intent(ShopCaptureService.ACTION_GAME_FOREGROUND_CHANGED).setPackage(packageName).putExtra("foreground", false))
        hideOverlay()
    }

    override fun onDestroy() {
        stopRollLoop()
        stopSellAll("Auto Sell stopped")
        hideOverlay()
        if (receiverRegistered) {
            try { unregisterReceiver(commandReceiver) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private var overlayParams: WindowManager.LayoutParams? = null
    private var draggingStartX = 0
    private var draggingStartY = 0
    private var draggingRawX = 0f
    private var draggingRawY = 0f

    private fun updateOverlayVisibility() {
        if (targetForeground && FeaturePrefs.overlayVisible(this)) showOverlay() else hideOverlay()
    }

    private fun showOverlay() {
        if (overlay != null) { refreshOverlay(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        if (FeaturePrefs.overlayExpanded(this)) buildExpandedOverlay() else buildBubbleOverlay()
    }

    private fun baseOverlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = dp(FeaturePrefs.overlayX(this@AutomationAccessibilityService))
        y = dp(FeaturePrefs.overlayY(this@AutomationAccessibilityService))
    }

    private fun buildBubbleOverlay() {
        val bubble = TextView(this).apply {
            text = "TR"; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); maxLines = 3
            background = rounded(statusColor(), 28)
            alpha = FeaturePrefs.overlayAlpha(this@AutomationAccessibilityService) / 100f
            setOnTouchListener { view, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> { draggingStartX = overlayParams?.x ?: 0; draggingStartY = overlayParams?.y ?: 0; draggingRawX = event.rawX; draggingRawY = event.rawY; true }
                    android.view.MotionEvent.ACTION_MOVE -> { overlayParams?.let { it.x = (draggingStartX + event.rawX - draggingRawX).toInt(); it.y = (draggingStartY + event.rawY - draggingRawY).toInt(); windowManager?.updateViewLayout(view, it) }; true }
                    android.view.MotionEvent.ACTION_UP -> { val moved = kotlin.math.abs(event.rawX - draggingRawX) + kotlin.math.abs(event.rawY - draggingRawY); FeaturePrefs.setOverlayPosition(this@AutomationAccessibilityService, overlayParams?.x?.let { it / resources.displayMetrics.density }?.toInt() ?: 12, overlayParams?.y?.let { it / resources.displayMetrics.density }?.toInt() ?: 180); if (moved < dp(10)) expandOverlay(); true }
                    else -> true
                }
            }
        }
        val scale = FeaturePrefs.overlayScale(this) / 100f
        val size = (dp(72) * scale).toInt()
        overlayParams = baseOverlayParams((dp(92) * scale).toInt(), size)
        try { windowManager?.addView(bubble, overlayParams); overlay = bubble; refreshOverlay() } catch (_: Exception) { overlay = null }
    }

    private fun buildExpandedOverlay() {
        val scale = FeaturePrefs.overlayScale(this) / 100f
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(Color.argb((255 * FeaturePrefs.overlayAlpha(this@AutomationAccessibilityService) / 100f).toInt(), 18, 29, 37), 14)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(this).apply { text = "MCGG AUTOMATION BY JIU"; textSize = 11f * scale; setTextColor(Color.rgb(115,216,178)); setPadding(0, dp(4), 0, dp(4)) }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(controlButton("—", Color.rgb(90,110,122)) { collapseOverlay() })
        header.addView(controlButton("×", Color.rgb(230,112,112)) { FeaturePrefs.setOverlayVisible(this, false); hideOverlay() })
        root.addView(header)
        title.setOnTouchListener { _, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> { draggingStartX = overlayParams?.x ?: 0; draggingStartY = overlayParams?.y ?: 0; draggingRawX = event.rawX; draggingRawY = event.rawY; true }
                android.view.MotionEvent.ACTION_MOVE -> { overlayParams?.let { it.x = (draggingStartX + event.rawX - draggingRawX).toInt(); it.y = (draggingStartY + event.rawY - draggingRawY).toInt(); windowManager?.updateViewLayout(root, it) }; true }
                android.view.MotionEvent.ACTION_UP -> { FeaturePrefs.setOverlayPosition(this, overlayParams?.x?.let { (it / resources.displayMetrics.density).toInt() } ?: 12, overlayParams?.y?.let { (it / resources.displayMetrics.density).toInt() } ?: 180); true }
                else -> true
            }
        }
        val status = TextView(this).apply { tag = "status"; textSize = 11f * scale; setTextColor(Color.WHITE); setPadding(0, dp(4), 0, dp(7)) }
        root.addView(status)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(controlButton("Start", Color.rgb(115,216,178)) {
            if (!ensureTargetForeground()) return@controlButton
            AppPrefs.setAutoRoll(this, false); stopRollLoop(); sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_START).setPackage(packageName)); refreshOverlay()
        })
        row.addView(controlButton("Stop", Color.rgb(230,112,112)) {
            AppPrefs.setAutoRoll(this, false); stopRollLoop(); stopSellAll("Auto Sell stopped")
            sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_STOP).setPackage(packageName)); refreshOverlay()
        })
        row.addView(controlButton("Sell", Color.rgb(241,177,110)) { startSellAll() })
        root.addView(row)
        root.addView(controlButton("Scan Shop", Color.rgb(91,211,237)) { if (ensureTargetForeground()) sendBroadcast(Intent(ShopCaptureService.ACTION_SCAN_NOW).setPackage(packageName)) }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(5) } })
        val slotSummary = TextView(this).apply { tag = "slots"; textSize = 10f * scale; setTextColor(Color.LTGRAY); setPadding(0, dp(6), 0, dp(2)); maxLines = 5 }
        root.addView(slotSummary)
        root.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_OUTSIDE) { collapseOverlay(); true } else false
        }
        val params = baseOverlayParams((dp(276) * scale).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
        overlayParams = params
        try { windowManager?.addView(root, params); overlay = root; refreshOverlay() } catch (_: Exception) { overlay = null }
    }

    private fun expandOverlay() { FeaturePrefs.setOverlayExpanded(this, true); hideOverlay(); if (targetForeground && FeaturePrefs.overlayVisible(this)) buildExpandedOverlay() }
    private fun collapseOverlay() { FeaturePrefs.setOverlayExpanded(this, false); hideOverlay(); if (targetForeground && FeaturePrefs.overlayVisible(this)) buildBubbleOverlay() }

    private fun hideOverlay() {
        val current = overlay ?: return
        try { windowManager?.removeView(current) } catch (_: Exception) { }
        overlay = null; overlayParams = null
    }

    private fun statusColor(): Int {
        val prefs = getSharedPreferences("shop_scan_results", MODE_PRIVATE)
        return when (prefs.getString("automation_state", "STOPPED")) {
            "REVIEW", "PAUSED" -> Color.rgb(239, 151, 68)
            "BUYING" -> Color.rgb(65, 200, 220)
            "REROLLING" -> Color.rgb(160, 112, 230)
            "WAITING" -> Color.rgb(238, 196, 75)
            "SCANNING" -> Color.rgb(75, 145, 220)
            "ERROR" -> Color.rgb(225, 78, 78)
            "RUNNING" -> Color.rgb(80, 190, 110)
            else -> if (AppPrefs.autoRoll(this)) Color.rgb(75, 145, 220) else Color.rgb(100, 112, 122)
        }
    }

    private fun refreshOverlay() {
        val current = overlay ?: return
        if (!FeaturePrefs.overlayExpanded(this)) {
            (current as? TextView)?.apply {
                background = rounded(statusColor(), 18)
                val prefs = getSharedPreferences("shop_scan_results", MODE_PRIVATE)
                val state = (prefs.getString("automation_state", "STOPPED") ?: "STOPPED").take(5)
                val stats = SessionStore.stats(this@AutomationAccessibilityService)
                val selected = TargetHeroStore.selected(this@AutomationAccessibilityService).firstOrNull() ?: "No target"
                text = "TR · $state\n$selected\nBUY ${stats.optInt("purchases")}"
                alpha = FeaturePrefs.overlayAlpha(this@AutomationAccessibilityService) / 100f
            }
            return
        }
        val status = current.findViewWithTag<TextView>("status")
        val prefs = getSharedPreferences("shop_scan_results", MODE_PRIVATE)
        val state = prefs.getString("automation_state", "STOPPED") ?: "STOPPED"
        status?.text = when (state) {
            "REVIEW" -> "MANUAL REVIEW REQUIRED · automation paused"
            "PAUSED" -> "PAUSED · ${prefs.getString("pause_reason", "waiting for game")}" 
            "RUNNING" -> "RUNNING · Auto Scan + Buy + Reroll"
            "SCANNING" -> "SCANNING · recognizing five shop slots"
            "BUYING" -> "BUYING · waiting for game confirmation"
            "REROLLING" -> "REROLLING · waiting for new shop"
            "WAITING" -> "WAITING · gold or game update"
            "ERROR" -> "ERROR · check activity log"
            else -> "STOPPED · ready"
        }
        status?.setTextColor(statusColor())
        val slotsView = current.findViewWithTag<TextView>("slots")
        val raw = prefs.getString("last_scan", null)
        slotsView?.text = runCatching {
            val arr = JSONObject(raw ?: "{}").optJSONArray("slots") ?: JSONArray()
            (0 until arr.length()).joinToString("\n") { i ->
                val o = arr.getJSONObject(i)
                val name = o.optString("name").ifBlank { "Unrecognized" }
                val target = TargetHeroStore.selected(this@AutomationAccessibilityService).any { it.equals(name, true) }
                val state = when { o.optBoolean("ambiguous") -> "REVIEW"; target -> "TARGET"; o.optBoolean("recognized") -> "SKIP"; else -> "UNKNOWN" }
                "${o.optInt("slot")}. $name · ${o.optInt("confidence")}% · $state"
            }
        }.getOrDefault("No shop scan recorded yet")
    }

    private fun showRecognitionReview(intent: Intent) {
        if (!FeaturePrefs.overlayVisible(this)) FeaturePrefs.setOverlayVisible(this, true)
        if (!FeaturePrefs.overlayExpanded(this)) expandOverlay()
        if (overlay == null && targetForeground) buildExpandedOverlay()
        val current = overlay as? LinearLayout ?: return
        val review = current.findViewWithTag<LinearLayout>("review_panel")
        review?.let { current.removeView(it) }
        val slot = intent.getIntExtra("slot", 0); val imageName = intent.getStringExtra("image_name") ?: "Unknown"; val ocrName = intent.getStringExtra("ocr_name") ?: "Unknown"
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "review_panel"; setPadding(dp(8), dp(8), dp(8), dp(8)); background = rounded(Color.rgb(75,54,28), 10) }
        val previewFile = java.io.File(java.io.File(cacheDir, "shop_scan_slots"), "slot_${slot}.jpg")
        if (previewFile.exists()) {
            val preview = android.widget.ImageView(this).apply { setImageBitmap(android.graphics.BitmapFactory.decodeFile(previewFile.absolutePath)); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }
            panel.addView(preview, LinearLayout.LayoutParams(-1, dp(72)))
        }
        panel.addView(TextView(this).apply { text = "Recognition conflict · Slot $slot\nImage match: $imageName\nOCR match: $ocrName"; setTextColor(Color.WHITE); textSize = 11f })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(controlButton("Confirm Hero", Color.rgb(115,216,178)) { chooseReviewHero(slot) })
        row.addView(controlButton("Skip", Color.rgb(120,130,140)) { reviewDecision("skip") })
        panel.addView(row)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(controlButton("Retry", Color.rgb(220,180,80)) { reviewDecision("retry") })
        row2.addView(controlButton("Recalibrate", Color.rgb(185,145,220)) {
            reviewDecision("retry")
            startActivity(Intent(this@AutomationAccessibilityService, ShopScannerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        panel.addView(row2)
        current.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        refreshOverlay()
    }

    private fun chooseReviewHero(slot: Int) {
        val heroes = HeroCatalog.shopHeroes.map { it.name }.toTypedArray()
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Confirm hero in shop slot $slot")
            .setItems(heroes) { _, index -> reviewDecision("manual", heroes.getOrNull(index)) }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        dialog.show()
    }

    private fun reviewDecision(decision: String, selectedName: String? = null) {
        val data = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getString("review_payload", "{}")
        val payload = runCatching { org.json.JSONObject(data) }.getOrDefault(org.json.JSONObject())
        sendBroadcast(Intent(ShopCaptureService.ACTION_REVIEW_DECISION).setPackage(packageName)
            .putExtra("decision", decision).putExtra("slot", payload.optInt("slot", 0))
            .putExtra("image_name", payload.optString("image_name")).putExtra("ocr_name", payload.optString("ocr_name"))
            .putExtra("selected_name", selectedName ?: ""))
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("review_pending", false).apply()
        (overlay as? LinearLayout)?.findViewWithTag<LinearLayout>("review_panel")?.let { (overlay as LinearLayout).removeView(it) }
        refreshOverlay()
    }

    private fun startRollLoop() {
        if (!targetForeground) {
            AppPrefs.setAutoRoll(this, true)
            showToast("Auto roll is armed. Open the target game to start.")
            return
        }
        if (!AppPrefs.hasPair(this, AppPrefs.ROLL_X, AppPrefs.ROLL_Y)) {
            AppPrefs.setAutoRoll(this, false)
            showToast("Set the roll button coordinates in the app first")
            refreshOverlay()
            return
        }
        AppPrefs.setAutoRoll(this, true)
        handler.removeCallbacks(rollRunnable)
        handler.post(rollRunnable)
        refreshOverlay()
    }

    private fun stopRollLoop() {
        handler.removeCallbacks(rollRunnable)
        AppPrefs.setAutoRoll(this, false)
        refreshOverlay()
    }

    /** Invalidates pending action callbacks; a touch already dispatched to Android may finish. */
    private fun cancelGesture() {
        automationGestureEpoch += 1L
        handler.removeCallbacks(rollRunnable)
        handler.removeCallbacks(sellAllRunnable)
    }

    private fun deployOnce() {
        if (!ensureTargetForeground()) return
        if (!AppPrefs.hasPair(this, AppPrefs.DEPLOY_FROM_X, AppPrefs.DEPLOY_FROM_Y) ||
            !AppPrefs.hasPair(this, AppPrefs.DEPLOY_TO_X, AppPrefs.DEPLOY_TO_Y)) {
            showToast("Set both deploy coordinates first")
            return
        }
        val (fromX, fromY) = screenPoint(AppPrefs.DEPLOY_FROM_X, AppPrefs.DEPLOY_FROM_Y)
        val (toX, toY) = screenPoint(AppPrefs.DEPLOY_TO_X, AppPrefs.DEPLOY_TO_Y)
        drag(fromX, fromY, toX, toY)
    }

    private fun sellOnce() {
        if (!ensureTargetForeground()) return
        if (!AppPrefs.hasPair(this, AppPrefs.SELL_X, AppPrefs.SELL_Y)) {
            showToast("Set the sell button coordinates first")
            return
        }
        val (x, y) = screenPoint(AppPrefs.SELL_X, AppPrefs.SELL_Y)
        tap(x, y)
    }

    private val sellAllRunnable = object : Runnable {
        override fun run() {
            if (!sellAllActive) return
            if (!targetForeground) {
                stopSellAll("Auto Sell stopped · game left foreground")
                return
            }
            if (sellAllIndex >= sellAllPoints.size) {
                stopSellAll("Auto Sell finished · attempted ${sellAllPoints.size} configured slots")
                return
            }
            if (!AppPrefs.hasPair(this@AutomationAccessibilityService, AppPrefs.SELL_X, AppPrefs.SELL_Y)) {
                stopSellAll("Auto Sell stopped · configure the sell button/drop zone first")
                return
            }

            val source = sellAllPoints[sellAllIndex]
            val metrics = resources.displayMetrics
            val fromX = (metrics.widthPixels * source.first / 100f).coerceIn(0f, metrics.widthPixels - 1f)
            val fromY = (metrics.heightPixels * source.second / 100f).coerceIn(0f, metrics.heightPixels - 1f)
            val (sellX, sellY) = screenPoint(AppPrefs.SELL_X, AppPrefs.SELL_Y)

            if (AppPrefs.sellMode(this@AutomationAccessibilityService) == AppPrefs.SELL_MODE_DRAG_TO_ZONE) {
                drag(fromX, fromY, sellX, sellY)
                sellAllIndex++
                handler.postDelayed(this, 750L)
            } else if (sellAllStage == 0) {
                // Select a unit, then let the game's contextual sell control appear.
                tap(fromX, fromY)
                sellAllStage = 1
                handler.postDelayed(this, 400L)
            } else {
                tap(sellX, sellY)
                sellAllStage = 0
                sellAllIndex++
                handler.postDelayed(this, 750L)
            }
            refreshOverlay()
        }
    }

    private fun startSellAll() {
        if (!ensureTargetForeground()) return
        val points = AppPrefs.sellSlotPoints(this)
        if (points.isEmpty()) {
            showToast("Configure board tile centers (up to 21) in MCGG Automation first")
            return
        }
        if (points.size > AppPrefs.BOARD_SLOT_COUNT) {
            showToast("Auto Sell accepts at most 21 board tile positions (7 × 3)")
            return
        }
        if (!AppPrefs.hasPair(this, AppPrefs.SELL_X, AppPrefs.SELL_Y)) {
            showToast("Configure the sell button/drop zone coordinates first")
            return
        }
        if (sellAllActive) {
            showToast("Auto Sell is already running")
            return
        }
        AppPrefs.setAutoRoll(this, false)
        stopRollLoop()
        sendBroadcast(Intent(ShopCaptureService.ACTION_AUTO_BUY_STOP).setPackage(packageName))
        cancelGesture()
        sellAllPoints = points
        sellAllIndex = 0
        sellAllStage = 0
        sellAllActive = true
        handler.removeCallbacks(sellAllRunnable)
        handler.post(sellAllRunnable)
        showToast("Auto Sell started · ${points.size}/${AppPrefs.BOARD_SLOT_COUNT} board cells")
        refreshOverlay()
    }

    private fun stopSellAll(message: String) {
        val wasActive = sellAllActive
        sellAllActive = false
        sellAllIndex = 0
        sellAllStage = 0
        handler.removeCallbacks(sellAllRunnable)
        if (wasActive) showToast(message)
        refreshOverlay()
    }

    private fun buyShopSlot(slot: Int, heroName: String, heroCost: Int) {
        if (!getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("auto_buy_active", false)) return
        if (!ensureTargetForeground()) return
        val point = ShopRecognitionEngine.slotTapPoint(this, slot)
        if (point == null) { showToast("Invalid shop slot $slot"); return }
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * point.first
        val y = metrics.heightPixels * point.second
        tap(x, y) { completed ->
            if (completed) SessionStore.purchased(this, heroName, heroCost)
            else SessionStore.event(this, "BUY_FAILED", "Purchase gesture cancelled · $heroName · slot $slot")
        }
    }

    private fun tapRollOnce(rerollCost: Int) {
        if (!getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("auto_buy_active", false)) return
        if (!ensureTargetForeground()) return
        if (!AppPrefs.hasPair(this, AppPrefs.ROLL_X, AppPrefs.ROLL_Y)) { showToast("Set the shop reroll button coordinates first"); return }
        val (x, y) = screenPoint(AppPrefs.ROLL_X, AppPrefs.ROLL_Y)
        tap(x, y) { completed -> if (completed) SessionStore.rerolled(this, rerollCost) else SessionStore.event(this, "REROLL_FAILED", "Reroll gesture cancelled") }
    }

    private fun ensureTargetForeground(): Boolean {
        if (!targetForeground) {
            showToast("Open Magic Chess Go Go first")
            return false
        }
        return true
    }

    private fun screenPoint(xKey: String, yKey: String): Pair<Float, Float> {
        val metrics = resources.displayMetrics
        val xPct = AppPrefs.coordinate(this, xKey).coerceIn(0f, 100f) / 100f
        val yPct = AppPrefs.coordinate(this, yKey).coerceIn(0f, 100f) / 100f
        return Pair((metrics.widthPixels * xPct).coerceIn(0f, metrics.widthPixels - 1f),
            (metrics.heightPixels * yPct).coerceIn(0f, metrics.heightPixels - 1f))
    }

    private fun tap(x: Float, y: Float, onResult: ((Boolean) -> Unit)? = null) {
        val dispatchedAtEpoch = automationGestureEpoch
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build()
        val callback = if (onResult == null) null else object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (dispatchedAtEpoch == automationGestureEpoch) onResult.invoke(true)
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (dispatchedAtEpoch == automationGestureEpoch) onResult.invoke(false)
            }
        }
        dispatchGesture(gesture, callback, handler)
    }

    private fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val path = Path().apply {
            moveTo(fromX, fromY)
            lineTo(toX, toY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()
        dispatchGesture(gesture, null, handler)
    }

    private fun controlButton(label: String, color: Int, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        setTextColor(Color.rgb(15, 28, 34))
        background = rounded(color, 9)
        setPadding(dp(5), 0, dp(5), 0)
        minWidth = dp(54)
        minHeight = dp(38)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
            marginEnd = dp(4)
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun showToast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
