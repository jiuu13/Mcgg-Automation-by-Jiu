package com.turboroll.assist

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import android.graphics.PixelFormat
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Surface
import android.view.Display
import android.view.WindowManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.content.pm.ServiceInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * User-consented, local-only screen capture. The capture session stays visible as an
 * Android foreground-service notification. User-requested scans and the active Auto Buy
 * loop request frames; processing and gold OCR remain local to this device.
 */
class ShopCaptureService : Service() {
    companion object {
        const val ACTION_START = "com.turboroll.assist.capture.START"
        const val ACTION_SCAN_NOW = "com.turboroll.assist.capture.SCAN_NOW"
        const val ACTION_STOP = "com.turboroll.assist.capture.STOP"
        const val ACTION_AUTO_BUY_START = "com.turboroll.assist.capture.AUTO_BUY_START"
        const val ACTION_AUTO_BUY_STOP = "com.turboroll.assist.capture.AUTO_BUY_STOP"
        const val ACTION_GAME_FOREGROUND_CHANGED = "com.turboroll.assist.capture.GAME_FOREGROUND_CHANGED"
        const val ACTION_REVIEW_DECISION = "com.turboroll.assist.capture.REVIEW_DECISION"
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val NOTIFICATION_ID = 7314
        private const val CHANNEL_ID = "shop_screen_capture"
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    @Volatile private var scanPending = false
    @Volatile private var autoBuyEnabled = false
    private var previousLineupSignature: String? = null
    private var lastAutoRollSignature: String? = null
    private val attemptedSlots = mutableSetOf<Int>()
    private var lastAutoActionAt = 0L
    private var autoRerollsUsed = 0
    @Volatile private var autoBuyPaused = false
    @Volatile private var gameForeground = false
    private val reviewOverrides = mutableMapOf<String, String>()
    private val skippedReviewFingerprints = mutableSetOf<String>()
    private var currentPauseReason = ""
    private var actionWaitUntil = 0L
    private var waitingForGold = false
    private var receiverRegistered = false

    private data class RecognizedSlot(
        val source: ShopRecognitionEngine.SlotResult,
        val imageName: String?,
        val imageConfidence: Int,
        val ocrName: String?,
        val ocrConfidence: Int,
        val heroName: String?,
        val confidence: Int,
        val conflict: Boolean
    )
    private val textRecognizerLazy = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val textRecognizer by textRecognizerLazy

    private val autoScanRunnable = object : Runnable {
        override fun run() {
            if (!autoBuyEnabled) return
            val now = System.currentTimeMillis()
            val remaining = actionWaitUntil - now
            if (remaining > 0) {
                captureHandler?.postDelayed(this, minOf(remaining, FeaturePrefs.scanInterval(this@ShopCaptureService)))
                return
            }
            scanPending = true
            val interval = if (waitingForGold) maxOf(3200L, FeaturePrefs.scanInterval(this@ShopCaptureService) * 2) else FeaturePrefs.scanInterval(this@ShopCaptureService)
            captureHandler?.postDelayed(this, interval)
        }
    }
    private var screenWidth = 0
    private var screenHeight = 0
    private var densityDpi = 0
    private var displayListener: DisplayManager.DisplayListener? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_SCAN_NOW -> {
                    if (projection == null) {
                        showToast("Enable screen recognition in MCGG Automation first")
                    } else {
                        scanPending = true
                        updateNotification("Waiting for the next game frame · shop scan requested")
                    }
                }
                ACTION_AUTO_BUY_START -> startAutoBuy()
                ACTION_AUTO_BUY_STOP -> stopAutoBuy("Auto Buy stopped")
                ACTION_GAME_FOREGROUND_CHANGED -> {
                    gameForeground = intent.getBooleanExtra("foreground", false)
                    getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("target_game_foreground", gameForeground).apply()
                    if (!gameForeground && autoBuyEnabled) pauseAutomation("Game is not in the foreground")
                    else if (gameForeground && autoBuyEnabled) { scanPending = true; updateNotification("Game detected · verifying shop before resuming") }
                }
                ACTION_REVIEW_DECISION -> handleReviewDecision(intent)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        captureThread = HandlerThread("MCGG AutomationScreenCapture").also { it.start() }
        captureHandler = Handler(captureThread!!.looper)
        gameForeground = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("target_game_foreground", false)
        val filter = IntentFilter().apply {
            addAction(ACTION_SCAN_NOW)
            addAction(ACTION_AUTO_BUY_START)
            addAction(ACTION_AUTO_BUY_STOP)
            addAction(ACTION_GAME_FOREGROUND_CHANGED)
            addAction(ACTION_REVIEW_DECISION)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(scanReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopSelf()
            }
            ACTION_SCAN_NOW -> {
                scanPending = projection != null
                if (!scanPending) showToast("Screen recognition is not enabled")
            }
            ACTION_AUTO_BUY_START -> startAutoBuy()
            ACTION_AUTO_BUY_STOP -> stopAutoBuy("Auto Buy stopped")
            ACTION_START -> startCaptureFromConsent(intent)
        }
        return START_NOT_STICKY
    }

    private fun startCaptureFromConsent(intent: Intent) {
        if (projection != null) {
            updateNotification("Screen sharing is active · use Scan Shop in the game")
            return
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            showToast("Screen capture permission was not provided")
            stopSelf()
            return
        }

        createNotificationChannel()
        val notification = buildNotification("Screen sharing is active · use Scan Shop in the game")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture()
                    stopSelf()
                }
            }, captureHandler)
            initializeVirtualDisplay()
            getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit()
                .putBoolean("capture_active", true).putBoolean("auto_buy_active", false).apply()
        } catch (e: Exception) {
            showToast("Could not start screen recognition: ${e.message ?: "capture error"}")
            stopCapture()
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun initializeVirtualDisplay() {
        val metrics = DisplayMetrics()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        wm.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels.coerceAtLeast(1)
        screenHeight = metrics.heightPixels.coerceAtLeast(1)
        densityDpi = metrics.densityDpi.coerceAtLeast(1)

        imageReader = createImageReader(screenWidth, screenHeight)
        virtualDisplay = projection?.createVirtualDisplay(
            "MCGG AutomationShopRecognition",
            screenWidth,
            screenHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            captureHandler
        )
        val dm = getSystemService(DISPLAY_SERVICE) as DisplayManager
        displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val defaultId = dm.getDisplay(Display.DEFAULT_DISPLAY)?.displayId ?: Display.DEFAULT_DISPLAY
                if (displayId == defaultId) captureHandler?.post { resizeCaptureForCurrentOrientation() }
            }
        }
        dm.registerDisplayListener(displayListener, captureHandler)
    }

    private fun createImageReader(width: Int, height: Int): ImageReader {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        reader.setOnImageAvailableListener({ source ->
            val image = try { source.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
            if (!scanPending) {
                image.close()
                return@setOnImageAvailableListener
            }
            scanPending = false
            val bitmap = try { imageToBitmap(image) } catch (_: Exception) { null }
            image.close()
            if (bitmap == null) {
                showToast("Could not read the captured frame. Try again.")
                updateNotification("Capture failed · use Scan Shop to retry")
                return@setOnImageAvailableListener
            }
            captureHandler?.post {
                try {
                    processFrame(bitmap)
                } catch (e: Exception) {
                    showToast("Could not process the captured shop frame: ${e.message ?: "processing error"}")
                    SessionStore.recognitionError(this, "Frame processing exception: ${e.message ?: "unknown"}")
                    updateNotification("Recognition error · use Scan Shop to retry")
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }, captureHandler)
        return reader
    }

    @Suppress("DEPRECATION")
    private fun resizeCaptureForCurrentOrientation() {
        if (projection == null || virtualDisplay == null) return
        val metrics = DisplayMetrics()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        wm.defaultDisplay.getRealMetrics(metrics)
        val newWidth = metrics.widthPixels.coerceAtLeast(1)
        val newHeight = metrics.heightPixels.coerceAtLeast(1)
        val newDensity = metrics.densityDpi.coerceAtLeast(1)
        if (newWidth == screenWidth && newHeight == screenHeight && newDensity == densityDpi) return
        val oldReader = imageReader
        val newReader = createImageReader(newWidth, newHeight)
        screenWidth = newWidth; screenHeight = newHeight; densityDpi = newDensity
        imageReader = newReader
        virtualDisplay?.resize(newWidth, newHeight, newDensity)
        virtualDisplay?.surface = newReader.surface
        try { oldReader?.setOnImageAvailableListener(null, null); oldReader?.close() } catch (_: Exception) { }
        SessionStore.event(this, "DISPLAY", "Capture resized to ${newWidth}×${newHeight} · orientation/resolution updated")
        updateNotification("Screen orientation updated · scanner layout adjusted")
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = (rowStride - pixelStride * image.width).coerceAtLeast(0)
        val paddedWidth = image.width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        val result = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        padded.recycle()
        return result
    }

    private fun processFrame(screenshot: Bitmap) {
        // Apply a verified roster only between automation actions and outside manual review.
        val pendingReview = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("review_pending", false)
        if ((!autoBuyEnabled || System.currentTimeMillis() >= actionWaitUntil) && !pendingReview) {
            if (HeroDatabaseUpdater.applyPendingIfSafe(this)) alert("Hero database update installed at safe scan boundary")
        }
        if (autoBuyEnabled && pendingReview) return
        if (autoBuyEnabled && !gameForeground) {
            pauseAutomation("Game is not in the foreground")
            return
        }
        val slotResults = try { ShopRecognitionEngine.scan(this, screenshot) } catch (e: Exception) {
            SessionStore.recognitionError(this, "Shop image scan failed: ${e.message ?: "unknown"}")
            showToast("Hero recognition failed: ${e.message ?: "unknown error"}")
            updateNotification("Recognition failed · retrying on the next scan")
            return
        }
        val safeCopy = try { screenshot.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Exception) { null }
        if (safeCopy == null) {
            slotResults.forEach { if (!it.image.isRecycled) it.image.recycle() }
            if (autoBuyEnabled) pauseAutomation("Could not copy captured frame for verification")
            return
        }
        textRecognizer.process(InputImage.fromBitmap(safeCopy, 0))
            .addOnSuccessListener { fullTextResult ->
                val fullText = fullTextResult.text
                val season = SeasonRecognition.detect(fullText)
                val connectionLost = Regex("(?i)(connection\\s*lost|network\\s*(error|unavailable|disconnected)|reconnect|disconnected from server|tap to retry)").containsMatchIn(fullText)
                if (autoBuyEnabled) {
                    when {
                        connectionLost -> { SessionStore.interruption(this, "Network/disconnection screen detected"); pauseAutomation("Game connection lost · waiting for recovery"); releaseSlots(slotResults); safeCopy.recycle(); return@addOnSuccessListener }
                        !gameForeground -> { pauseAutomation("Game is not in the foreground"); releaseSlots(slotResults); safeCopy.recycle(); return@addOnSuccessListener }
                        season.season == null -> { pauseAutomation("Season could not be verified · expected Season ${HeroCatalog.season}"); releaseSlots(slotResults); safeCopy.recycle(); return@addOnSuccessListener }
                        season.season != HeroCatalog.season -> { pauseAutomation("Detected Season ${season.season} · Season ${HeroCatalog.season} database is loaded"); releaseSlots(slotResults); safeCopy.recycle(); return@addOnSuccessListener }
                        !ShopRecognitionEngine.isShopOpen(safeCopy) -> { pauseAutomation("Unexpected game screen · waiting for shop"); releaseSlots(slotResults); safeCopy.recycle(); return@addOnSuccessListener }
                        else -> {
                            FeaturePrefs.setLastSeason(this, season.season)
                            if (autoBuyPaused && FeaturePrefs.autoResume(this) && !getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("review_pending", false)) resumeAutomation("Season ${HeroCatalog.season} and shop verified")
                        }
                    }
                }
                recognizeSlotText(slotResults) { recognized ->
                    completeScan(slotResults, recognized, safeCopy)
                }
            }
            .addOnFailureListener {
                if (autoBuyEnabled) {
                    pauseAutomation("Season/game state could not be verified")
                    releaseSlots(slotResults); safeCopy.recycle()
                } else recognizeSlotText(slotResults) { completeScan(slotResults, it, safeCopy) }
            }
    }

    private fun recognizeSlotText(slots: List<ShopRecognitionEngine.SlotResult>, callback: (List<RecognizedSlot>) -> Unit) {
        if (slots.isEmpty()) { callback(emptyList()); return }
        val output = arrayOfNulls<RecognizedSlot>(slots.size)
        var remaining = slots.size
        slots.forEachIndexed { index, source ->
            textRecognizer.process(InputImage.fromBitmap(source.ocrImage, 0))
                .addOnSuccessListener { ocr ->
                    val ocrResult = HeroOcrMatcher.match(ocr.text)
                    output[index] = buildDecision(source, ocrResult)
                    remaining--
                    if (remaining == 0) callback(output.filterNotNull())
                }
                .addOnFailureListener {
                    output[index] = buildDecision(source, HeroOcrMatcher.Result(null, 0, ""))
                    remaining--
                    if (remaining == 0) callback(output.filterNotNull())
                }
        }
    }

    private fun buildDecision(source: ShopRecognitionEngine.SlotResult, ocr: HeroOcrMatcher.Result): RecognizedSlot {
        val imageName = source.match.template?.name?.takeIf { source.match.confidence >= 82 && !source.match.ambiguous }
        val ocrName = ocr.name?.takeIf { ocr.confidence >= 88 }
        val conflict = imageName != null && ocrName != null && !imageName.equals(ocrName, true)
        val override = reviewOverrides[source.fingerprint]
        val hero = override ?: when {
            conflict -> null
            imageName != null && ocrName != null -> imageName
            imageName != null -> imageName
            ocrName != null && ocr.confidence >= 94 -> ocrName
            else -> null
        }
        val score = when { override != null -> 100; conflict -> minOf(source.match.confidence, ocr.confidence); imageName != null && ocrName != null -> maxOf(source.match.confidence, ocr.confidence); imageName != null -> source.match.confidence; ocrName != null -> ocr.confidence; else -> maxOf(source.match.confidence, ocr.confidence) }
        return RecognizedSlot(source, imageName, source.match.confidence, ocrName, ocr.confidence, hero, score, conflict)
    }

    private fun completeScan(slotResults: List<ShopRecognitionEngine.SlotResult>, recognized: List<RecognizedSlot>, frameCopy: Bitmap) {
        if (autoBuyEnabled && recognized.any { it.conflict && it.source.fingerprint !in skippedReviewFingerprints && reviewOverrides[it.source.fingerprint] == null }) {
            val conflict = recognized.first { it.conflict && it.source.fingerprint !in skippedReviewFingerprints && reviewOverrides[it.source.fingerprint] == null }
            requestRecognitionReview(conflict)
            releaseSlots(slotResults)
            frameCopy.recycle()
            return
        }
        val slotDir = File(cacheDir, "shop_scan_slots").apply { mkdirs() }
        val jsonSlots = JSONArray(); var recognizedCount = 0
        recognized.forEach { item ->
            val result = item.source
            SessionStore.event(this, "RECOGNITION", "Slot ${result.slot}: ${item.heroName ?: "unrecognized"} · confidence ${item.confidence}% · image ${item.imageName ?: "none"} (${item.imageConfidence}%) · OCR ${item.ocrName ?: "none"} (${item.ocrConfidence}%)")
            val fileName = "slot_${result.slot}.jpg"
            val slotFile = File(slotDir, fileName)
            FileOutputStream(slotFile).use { result.image.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            if (item.heroName != null) recognizedCount++ else if (item.imageName != null || item.ocrName != null) SessionStore.skipped(this, "Slot ${result.slot} skipped · image ${item.imageName ?: "none"} ${item.imageConfidence}% / OCR ${item.ocrName ?: "none"} ${item.ocrConfidence}%")
            jsonSlots.put(JSONObject().apply {
                put("slot", result.slot); put("image", fileName)
                put("name", item.heroName ?: ""); put("imageName", item.imageName ?: ""); put("ocrName", item.ocrName ?: "")
                put("cost", HeroCatalog.byName(item.heroName ?: "")?.cost ?: 0)
                put("confidence", item.confidence); put("imageConfidence", item.imageConfidence); put("ocrConfidence", item.ocrConfidence)
                put("ambiguous", item.conflict); put("recognized", item.heroName != null); put("fingerprint", result.fingerprint)
            })
        }
        val scanJson = JSONObject().put("timestamp", System.currentTimeMillis()).put("width", screenWidth).put("height", screenHeight)
            .put("slots", jsonSlots).put("recognized", recognizedCount).put("total", recognized.size).toString()
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putString("last_scan", scanJson).putBoolean("capture_active", true).apply()
        releaseSlots(slotResults)
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putInt("last_gold_amount", -1).apply()
        if (!AppPrefs.hasGoldRegion(this)) {
            frameCopy.recycle()
            if (autoBuyEnabled) pauseAutomation("Configure the gold counter OCR region before Auto Buy")
            else { updateNotification("Last scan: $recognizedCount of 5 recognized · gold region not configured"); showToast("Shop scanned: $recognizedCount of 5 heroes recognized") }
            return
        }
        recognizeGold(frameCopy) { amount ->
            if (amount != null) {
                getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putInt("last_gold_amount", amount)
                    .putLong("last_gold_timestamp", System.currentTimeMillis()).apply()
                SessionStore.event(this, "GOLD", "Gold detected: $amount")
            }
            if (autoBuyEnabled) {
                when {
                    autoBuyPaused -> updateNotification("Automation paused · $currentPauseReason")
                    amount == null -> { SessionStore.event(this, "GOLD", "Gold OCR uncertain · waiting for another scan"); updateNotification("Gold reading unclear · waiting for the next scan") }
                    amount <= AppPrefs.goldStopThreshold(this) -> stopAutoBuy("Gold stop threshold reached · $amount gold (limit ${AppPrefs.goldStopThreshold(this)})")
                    else -> runAutoBuyer(recognized, amount)
                }
            } else {
                val suffix = amount?.let { " · Gold: $it" } ?: " · Gold: unreadable"
                updateNotification("Last scan: $recognizedCount of 5 recognized$suffix · open Mcgg Automation by Jiu for results")
                showToast("Shop scanned: $recognizedCount of 5 heroes recognized$suffix")
            }
        }
        frameCopy.recycle()
    }

    private fun releaseSlots(slots: List<ShopRecognitionEngine.SlotResult>) {
        slots.forEach {
            if (!it.image.isRecycled) it.image.recycle()
            if (!it.ocrImage.isRecycled) it.ocrImage.recycle()
        }
    }

    private fun requestRecognitionReview(item: RecognizedSlot) {
        val slotDir = File(cacheDir, "shop_scan_slots").apply { mkdirs() }
        FileOutputStream(File(slotDir, "slot_${item.source.slot}.jpg")).use { item.source.image.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        autoBuyPaused = true
        currentPauseReason = "Recognition conflict in slot ${item.source.slot}"
        val payload = JSONObject().put("slot", item.source.slot).put("image_name", item.imageName ?: "Unknown")
            .put("ocr_name", item.ocrName ?: "Unknown").put("fingerprint", item.source.fingerprint)
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("review_pending", true)
            .putString("review_payload", payload.toString()).putString("automation_state", "REVIEW").putString("pause_reason", currentPauseReason).apply()
        SessionStore.interruption(this, currentPauseReason)
        sendBroadcast(Intent(AutomationAccessibilityService.ACTION_REVIEW_REQUIRED).setPackage(packageName)
            .putExtra("slot", item.source.slot).putExtra("image_name", item.imageName ?: "Unknown").putExtra("ocr_name", item.ocrName ?: "Unknown"))
        alert("Manual review required · slot ${item.source.slot}")
    }

    private fun handleReviewDecision(intent: Intent) {
        val decision = intent.getStringExtra("decision") ?: "skip"
        val slot = intent.getIntExtra("slot", 0)
        val payload = runCatching { JSONObject(getSharedPreferences("shop_scan_results", MODE_PRIVATE).getString("review_payload", "{}")) }.getOrDefault(JSONObject())
        val imageName = intent.getStringExtra("image_name") ?: payload.optString("image_name")
        val ocrName = intent.getStringExtra("ocr_name") ?: payload.optString("ocr_name")
        val selectedName = intent.getStringExtra("selected_name") ?: ""
        when (decision) {
            "image" -> if (slot > 0 && imageName.isNotBlank()) reviewOverrides[payload.optString("fingerprint")] = imageName
            "ocr" -> if (slot > 0 && ocrName.isNotBlank()) reviewOverrides[payload.optString("fingerprint")] = ocrName
            "manual" -> if (slot > 0 && HeroCatalog.shopHeroes.any { it.name.equals(selectedName, true) }) reviewOverrides[payload.optString("fingerprint")] = selectedName
            "skip" -> payload.optString("fingerprint").takeIf { it.isNotBlank() }?.let { skippedReviewFingerprints.add(it) }
            "retry" -> Unit
        }
        autoBuyPaused = false
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("review_pending", false)
            .putString("automation_state", "RUNNING").putString("pause_reason", "").apply()
        scanPending = true
        if (decision == "skip") waitingForGold = false
        updateNotification(if (decision == "skip") "Ambiguous slot skipped · checking the other shop slots" else "Recognition review completed · verifying current shop")
        alert("Review: ${decision.uppercase()}")
    }

    private fun pauseAutomation(reason: String) {
        if (!autoBuyEnabled) return
        val newlyPaused = !autoBuyPaused
        autoBuyPaused = true; currentPauseReason = reason
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putString("automation_state", "PAUSED").putString("pause_reason", reason).apply()
        if (newlyPaused) { SessionStore.interruption(this, reason); alert("Automation paused · $reason") }
        updateNotification("PAUSED · $reason · monitoring for recovery")
    }

    private fun resumeAutomation(reason: String) {
        autoBuyPaused = false; currentPauseReason = ""
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putString("automation_state", "RUNNING").putString("pause_reason", "").apply()
        SessionStore.recovered(this, reason); alert("Automation resumed · $reason"); updateNotification("AUTO BUY ACTIVE · shop verified")
    }

    private fun alert(message: String) {
        SessionStore.event(this, "ALERT", message)
        sendBroadcast(Intent(AutomationAccessibilityService.ACTION_REFRESH_OVERLAY).setPackage(packageName))
        android.os.Handler(mainLooper).post { android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_LONG).show() }
    }

    /** OCRs only the user-configured gold number rectangle, not the entire game screen. */
    private fun recognizeGold(bitmap: Bitmap, callback: (Int?) -> Unit) {
        val xPct = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_X)
        val yPct = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_Y)
        val wPct = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_W)
        val hPct = AppPrefs.coordinate(this, AppPrefs.GOLD_REGION_H)
        if (!AppPrefs.hasGoldRegion(this)) {
            callback(null)
            return
        }
        val left = (bitmap.width * xPct / 100f).toInt().coerceIn(0, bitmap.width - 1)
        val top = (bitmap.height * yPct / 100f).toInt().coerceIn(0, bitmap.height - 1)
        val width = (bitmap.width * wPct / 100f).toInt().coerceAtLeast(1).coerceAtMost(bitmap.width - left)
        val height = (bitmap.height * hPct / 100f).toInt().coerceAtLeast(1).coerceAtMost(bitmap.height - top)
        val rawCrop = try { Bitmap.createBitmap(bitmap, left, top, width, height) } catch (_: Exception) {
            callback(null)
            return
        }
        val crop = try { rawCrop.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Exception) { null }
        if (rawCrop !== bitmap) rawCrop.recycle()
        if (crop == null) {
            callback(null)
            return
        }
        val input = InputImage.fromBitmap(crop, 0)
        textRecognizer.process(input)
            .addOnSuccessListener { result ->
                val values = result.textBlocks.flatMap { block -> block.lines }
                    .mapNotNull { line -> line.text.replace(",", "").replace(Regex("[^0-9]"), "").toIntOrNull() }
                val amount = values.firstOrNull()?.takeIf { it in 0..9999 }
                crop.recycle()
                callback(amount)
            }
            .addOnFailureListener {
                crop.recycle()
                callback(null)
            }
    }

    private fun startAutoBuy() {
        if (projection == null) { showToast("Enable screen recognition first"); return }
        val targets = TargetHeroStore.selected(this)
        if (targets.isEmpty()) { showToast("Choose at least one target hero in MCGG Automation first"); return }
        if (!AppPrefs.hasPair(this, AppPrefs.ROLL_X, AppPrefs.ROLL_Y)) { showToast("Set the shop reroll button coordinates before Auto Buy"); return }
        if (!AppPrefs.hasGoldRegion(this)) { showToast("Configure the gold counter OCR region on the main screen first"); updateNotification("Auto Buy not started · gold counter region is required"); return }
        sendBroadcast(Intent(AutomationAccessibilityService.ACTION_STOP_SELL_ALL).setPackage(packageName))
        autoBuyEnabled = true; autoBuyPaused = false; waitingForGold = false; gameForeground = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getBoolean("target_game_foreground", false)
        reviewOverrides.clear(); skippedReviewFingerprints.clear(); actionWaitUntil = 0L
        SessionStore.start(this)
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("auto_buy_active", true)
            .putBoolean("review_pending", false).putString("automation_state", "RUNNING").putString("pause_reason", "").apply()
        previousLineupSignature = null; lastAutoRollSignature = null; attemptedSlots.clear(); lastAutoActionAt = 0L; autoRerollsUsed = 0; scanPending = false
        captureHandler?.removeCallbacks(autoScanRunnable)
        captureHandler?.post(autoScanRunnable)
        HeroDatabaseUpdater.check(this) { message -> showToast(message) }
        SessionStore.event(this, "START", "Auto Scan + Auto Buy + Auto Reroll enabled · ${targets.size} targets · reroll cap ${AppPrefs.maxAutoBuyRerolls(this)}")
        updateNotification("RUNNING · Auto Scan + Auto Buy + Auto Reroll · ${targets.size} targets")
        showToast("Automation started. Keep Magic Chess visible; recognition will verify the shop and Season ${HeroCatalog.season} before actions.")
    }

    private fun stopAutoBuy(message: String) {
        val wasActive = autoBuyEnabled
        autoBuyEnabled = false; autoBuyPaused = false; waitingForGold = false
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("auto_buy_active", false)
            .putBoolean("review_pending", false).putString("automation_state", "STOPPED").putString("pause_reason", "").apply()
        captureHandler?.removeCallbacks(autoScanRunnable); scanPending = false; actionWaitUntil = 0L
        previousLineupSignature = null; lastAutoRollSignature = null; attemptedSlots.clear()
        reviewOverrides.clear(); skippedReviewFingerprints.clear()
        sendBroadcast(Intent(AutomationAccessibilityService.ACTION_CANCEL_AUTOMATION_GESTURE).setPackage(packageName))
        if (wasActive) {
            SessionStore.finish(this, message)
            updateNotification(message); alert(message)
        }
    }

    private fun runAutoBuyer(slotResults: List<RecognizedSlot>, currentGold: Int) {
        if (!autoBuyEnabled || autoBuyPaused) return
        val targets = TargetHeroStore.selected(this).map { it.lowercase() }.toSet()
        if (targets.isEmpty()) { stopAutoBuy("Auto Buy stopped · no target heroes selected"); return }
        val signature = slotResults.joinToString("|") { "${it.source.slot}:${it.source.fingerprint}" }
        if (signature != previousLineupSignature) {
            previousLineupSignature = signature; attemptedSlots.clear(); lastAutoRollSignature = null
        }
        val visibleSelectedTargets = slotResults.filter { it.heroName != null && it.heroName.lowercase() in targets && it.confidence >= 88 }
        val candidate = visibleSelectedTargets.filter { item ->
            val hero = HeroCatalog.byName(item.heroName ?: "") ?: return@filter false
            hero.cost <= currentGold && item.source.slot !in attemptedSlots
        }.maxByOrNull { it.confidence }
        val now = System.currentTimeMillis()
        if (now - lastAutoActionAt < FeaturePrefs.actionDelay(this)) return

        if (candidate != null) {
            val name = candidate.heroName ?: return
            val hero = HeroCatalog.byName(name) ?: return
            attemptedSlots.add(candidate.source.slot); lastAutoActionAt = now
            actionWaitUntil = now + FeaturePrefs.actionDelay(this)
            waitingForGold = false
            sendBroadcast(Intent(AutomationAccessibilityService.ACTION_BUY_SLOT).setPackage(packageName)
                .putExtra("slot", candidate.source.slot).putExtra("hero_name", name).putExtra("hero_cost", hero.cost))
            SessionStore.event(this, "BUY_REQUEST", "Purchase tap requested · $name · slot ${candidate.source.slot} · confidence ${candidate.confidence}%")
            updateNotification("Buying $name · slot ${candidate.source.slot} · $currentGold gold")
            alert("Buying $name · slot ${candidate.source.slot}")
            return
        }

        val unaffordableTarget = visibleSelectedTargets.firstOrNull { item ->
            val hero = HeroCatalog.byName(item.heroName ?: "") ?: return@firstOrNull false
            hero.cost > currentGold
        }
        if (unaffordableTarget != null) {
            val heroName = unaffordableTarget.heroName ?: "Selected hero"
            waitingForGold = true
            updateNotification("Waiting for enough gold for $heroName · current $currentGold gold")
            return
        }
        val alreadyAttemptedAffordableTarget = visibleSelectedTargets.any { item ->
            val hero = HeroCatalog.byName(item.heroName ?: "")
            hero != null && hero.cost <= currentGold && item.source.slot in attemptedSlots
        }
        if (alreadyAttemptedAffordableTarget) {
            updateNotification("Purchase tap sent · waiting for shop update before another action")
            return
        }
        waitingForGold = false
        if (lastAutoRollSignature != signature) {
            val rerollCost = AppPrefs.rerollCost(this)
            if (currentGold < rerollCost) { stopAutoBuy("Not enough gold to reroll · $currentGold available, $rerollCost required"); return }
            if (autoRerollsUsed >= AppPrefs.maxAutoBuyRerolls(this)) { stopAutoBuy("Auto Buy stopped · reroll limit reached ($autoRerollsUsed)"); return }
            lastAutoRollSignature = signature; lastAutoActionAt = now; autoRerollsUsed++
            actionWaitUntil = now + (FeaturePrefs.actionDelay(this) * 1.5f).toLong()
            sendBroadcast(Intent(AutomationAccessibilityService.ACTION_TAP_ROLL).setPackage(packageName).putExtra("reroll_cost", rerollCost))
            SessionStore.event(this, "REROLL_REQUEST", "Reroll $autoRerollsUsed/${AppPrefs.maxAutoBuyRerolls(this)} requested · $currentGold gold")
            updateNotification("No selected hero · reroll $autoRerollsUsed/${AppPrefs.maxAutoBuyRerolls(this)} · $currentGold gold")
            alert("Reroll $autoRerollsUsed/${AppPrefs.maxAutoBuyRerolls(this)} · $currentGold gold")
        } else updateNotification("Waiting for shop to refresh · Auto Buy is active")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Shop screen recognition", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Visible screen-capture and automation status, including scanning, buying, rerolling, pauses, and errors"
            }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("MCGG Automation screen recognition")
            .setContentText(message)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification(message: String) {
        val prefs = getSharedPreferences("shop_scan_results", MODE_PRIVATE)
        val lower = message.lowercase()
        val current = prefs.getString("automation_state", "STOPPED") ?: "STOPPED"
        val state = when {
            prefs.getBoolean("review_pending", false) -> "REVIEW"
            lower.contains("paused") || lower.contains("monitoring for recovery") -> "PAUSED"
            lower.contains("buying ") -> "BUYING"
            lower.contains("reroll") && !lower.contains("limit") && !lower.contains("unaffordable") -> "REROLLING"
            lower.contains("waiting") || lower.contains("unclear") || lower.contains("enough gold") -> "WAITING"
            lower.contains("recognition failed") || lower.contains("error") -> "ERROR"
            lower.contains("last scan") || lower.contains("shop recognized") -> if (autoBuyEnabled) "SCANNING" else current
            autoBuyEnabled -> "RUNNING"
            else -> "STOPPED"
        }
        prefs.edit().putString("automation_state", state).apply()
        if (Build.VERSION.SDK_INT >= 26) createNotificationChannel()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, buildNotification(message))
        sendBroadcast(Intent(AutomationAccessibilityService.ACTION_REFRESH_OVERLAY).setPackage(packageName))
    }

    private fun stopCapture() {
        if (autoBuyEnabled) SessionStore.finish(this, "Screen capture stopped")
        autoBuyEnabled = false; autoBuyPaused = false; waitingForGold = false
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("auto_buy_active", false).apply()
        captureHandler?.removeCallbacks(autoScanRunnable)
        scanPending = false
        try {
            val dm = getSystemService(DISPLAY_SERVICE) as DisplayManager
            displayListener?.let { dm.unregisterDisplayListener(it) }
        } catch (_: Exception) { }
        displayListener = null
        try { virtualDisplay?.release() } catch (_: Exception) { }
        virtualDisplay = null
        try { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() } catch (_: Exception) { }
        imageReader = null
        val active = projection
        projection = null
        try { active?.stop() } catch (_: Exception) { }
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("capture_active", false).apply()
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) { }
    }

    private fun showToast(message: String) {
        android.os.Handler(mainLooper).post {
            android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        stopCapture()
        if (receiverRegistered) {
            try { unregisterReceiver(scanReceiver) } catch (_: Exception) { }
            receiverRegistered = false
        }
        if (textRecognizerLazy.isInitialized()) {
            try { textRecognizer.close() } catch (_: Exception) { }
        }
        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
