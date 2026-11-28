package com.turboroll.assist

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File

/** Screen capture setup, shop scan results, and user-guided template enrollment. */
class ShopScannerActivity : Activity() {
    private val navy = Color.rgb(13, 25, 48)
    private val panel = Color.rgb(29, 49, 78)
    private val cyan = Color.rgb(91, 211, 237)
    private val gold = Color.rgb(245, 194, 83)
    private val white = Color.rgb(241, 246, 255)
    private val muted = Color.rgb(177, 197, 221)
    private lateinit var content: LinearLayout

    companion object { private const val REQUEST_CAPTURE_PERMISSION = 8712 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized) render()
    }

    private fun render() {
        val scroll = ScrollView(this).apply { setBackgroundColor(navy); isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(28))
        }
        scroll.addView(content)
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heading.addView(actionButton("‹ Back", cyan) { finish() })
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        titleBox.addView(label("LOCAL IMAGE RECOGNITION", 10f, cyan, true))
        titleBox.addView(label("Shop Hero Scanner", 24f, white, true))
        heading.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(heading)

        val scanPrefs = getSharedPreferences("shop_scan_results", MODE_PRIVATE)
        val active = scanPrefs.getBoolean("capture_active", false)
        val lastGold = scanPrefs.getInt("last_gold_amount", -1)
        val setup = card()
        setup.addView(label("SCREEN CAPTURE", 11f, muted, true))
        setup.addView(label(if (active) "Screen sharing is enabled" else "Screen sharing is not enabled", 17f, if (active) cyan else white, true), top(8))
        setup.addView(label("Enable Android's screen-share permission once. Return to Magic Chess Go Go, open the shop, then tap Scan Shop in the MCGG Automation floating controls. Captures are processed locally and are not uploaded.", 12f, muted, false), top(6))
        setup.addView(label(if (lastGold >= 0) "Last detected gold: $lastGold" else "Last detected gold: not available yet · set the gold OCR region on the main screen and run Scan Shop", 12f, if (lastGold >= 0) cyan else gold, true), top(8))
        setup.addView(actionButton(if (active) "Screen recognition already active" else "Enable screen recognition", cyan) {
            if (active) Toast.makeText(this, "Screen capture is already active. Stop it before requesting a new Android consent session.", Toast.LENGTH_LONG).show()
            else requestScreenCapture()
        }.apply { isEnabled = !active }, top(12))
        setup.addView(actionButton("Open Magic Chess Go Go", cyan) { openTargetGame() }, top(8))
        setup.addView(actionButton("Stop screen recognition", gold) { stopCapture() }, top(8))
        content.addView(setup, top(14))

        val targets = TargetHeroStore.selected(this)
        val learnedNames = HeroTemplateStore.all(this).map { it.name.lowercase() }.toSet()
        val missingTargets = targets.filterNot { it.lowercase() in learnedNames }
        val targetCard = card()
        targetCard.addView(label("AUTO BUY TARGET READINESS", 11f, muted, true))
        targetCard.addView(label("${targets.size} selected · ${targets.size - missingTargets.size} with shop image samples", 16f, white, true), top(7))
        targetCard.addView(label(
            if (targets.isEmpty()) "No target heroes selected yet. Choose a few heroes before starting Auto Buy."
            else if (missingTargets.isEmpty()) "All selected targets have saved shop-card samples. OCR is still used to cross-check readable names."
            else "Recommended image samples still needed for: ${missingTargets.joinToString(", ")}. OCR may recognize readable names, but samples improve reliability. Scan each hero when it appears, label it, and save the sample.",
            12f, if (missingTargets.isEmpty() && targets.isNotEmpty()) cyan else muted, false
        ), top(6))
        targetCard.addView(actionButton("Choose target heroes", gold) { startActivity(Intent(this, HeroTargetActivity::class.java)) }, top(10))
        content.addView(targetCard, top(12))

        val templates = HeroTemplateStore.all(this)
        val templateCard = card()
        templateCard.addView(label("LEARNED HERO TEMPLATES", 11f, muted, true))
        templateCard.addView(label("${templates.size} saved image template${if (templates.size == 1) "" else "s"}", 17f, white, true), top(8))
        templateCard.addView(label("The Season 8 image templates are loaded automatically. In landscape, image matching reads the portrait and OCR reads the hero-name strip immediately below it. If you recalibrate, mark only the card artwork rectangle; keep the name strip directly below the box. You can still add manual samples for heroes with different visual effects or skins. Unknown or close matches remain unclassified.", 12f, muted, false), top(6))
        content.addView(templateCard, top(12))

        content.addView(label("LATEST SHOP SCAN", 11f, muted, true), top(18))
        val resultCard = card()
        val rawScan = getSharedPreferences("shop_scan_results", MODE_PRIVATE).getString("last_scan", null)
        if (rawScan.isNullOrBlank()) {
            resultCard.addView(label("No shop scan yet", 17f, white, true))
            resultCard.addView(label("Open the game shop and use Scan Shop from the in-game floating controls.", 12f, muted, false), top(6))
        } else {
            try {
                val scan = JSONObject(rawScan)
                resultCard.addView(label("${scan.optInt("recognized")}/${scan.optInt("total", 5)} recognized · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(scan.optLong("timestamp"))) }", 14f, cyan, true))
                val slots = scan.optJSONArray("slots")
                if (slots != null) {
                    for (i in 0 until slots.length()) {
                        val slot = slots.optJSONObject(i) ?: continue
                        addSlotResult(resultCard, slot)
                    }
                }
            } catch (_: Exception) {
                resultCard.addView(label("The last scan record could not be read. Capture again.", 13f, muted, false))
            }
        }
        content.addView(resultCard, top(8))

        content.addView(label("SAVED TEMPLATES", 11f, muted, true), top(18))
        val savedCard = card()
        if (templates.isEmpty()) {
            savedCard.addView(label("No templates saved yet", 14f, white, true))
        } else {
            templates.forEach { template ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                row.addView(label("${template.name}  ·  ${template.cost}-cost", 13f, white, true), LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(actionButton("Delete", gold) {
                    HeroTemplateStore.delete(this, template.id)
                    render()
                })
                savedCard.addView(row, top(6))
            }
        }
        content.addView(savedCard, top(8))

        content.addView(label("RECOGNITION NOTES", 11f, muted, true), top(18))
        content.addView(label("• Shop recognition combines learned card-image templates with OCR of hero names. Conflicting high-confidence results pause automation for manual Confirm / Skip / Retry / Recalibrate review.\n• Gold is read locally from the configured gold-number rectangle. An unreadable gold result causes a wait and rescan, never an assumed zero balance.\n• Auto Buy purchases all confidently recognized selected copies that are affordable. An unaffordable target keeps the current shop open; rerolling happens only when no eligible selected target remains.\n• Automation verifies the game, shop and active database season before actions. Unexpected screens, connection loss or an unreadable season pause the engine; it resumes after reliable shop verification.\n• Auto Sell All remains a separate manual action. Configure board tile centers and the sell interaction, then supervise the game-specific tap/drag behavior.\n• Screen sharing remains visible through Android's indicator and foreground notification. Android 14 requires consent for each new capture session.", 12f, muted, false), top(7))
        setContentView(scroll)
    }

    private fun addSlotResult(parent: LinearLayout, slot: JSONObject) {
        val number = slot.optInt("slot", 0)
        val imageFileName = slot.optString("image")
        val imageFile = File(File(cacheDir, "shop_scan_slots"), imageFileName)
        val matched = slot.optBoolean("recognized", false)
        val ambiguous = slot.optBoolean("ambiguous", false)
        val name = slot.optString("name")
        val cost = slot.optInt("cost", 0)
        val confidence = slot.optInt("confidence", 0)
        val imageName = slot.optString("imageName")
        val ocrName = slot.optString("ocrName")
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(9))
        }
        val preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.rgb(12, 20, 36))
            if (imageFile.exists()) setImageBitmap(BitmapFactory.decodeFile(imageFile.absolutePath))
        }
        row.addView(preview, LinearLayout.LayoutParams(dp(74), dp(104)))
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        info.addView(label("SHOP SLOT $number", 10f, muted, true))
        val title = when {
            matched -> "$name · $cost-cost"
            ambiguous -> "Ambiguous match"
            else -> "Not recognized"
        }
        info.addView(label(title, 15f, if (matched) cyan else white, true), top(4))
        info.addView(label("Combined confidence: $confidence%", 11f, muted, false), top(3))
        if (imageName.isNotBlank() || ocrName.isNotBlank()) info.addView(label("Image: ${imageName.ifBlank { "—" }} · OCR: ${ocrName.ifBlank { "—" }}", 10f, muted, false), top(2))
        info.addView(actionButton(if (matched) "Add sample / relabel" else "Label this hero", cyan) {
            if (!imageFile.exists()) {
                Toast.makeText(this, "Slot image is no longer available. Scan again.", Toast.LENGTH_SHORT).show()
            } else showTemplateDialog(imageFile, if (matched) name else "", if (matched) cost else 1)
        }, top(6))
        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        parent.addView(row)
        val divider = View(this).apply { setBackgroundColor(Color.argb(60, 180, 205, 232)) }
        parent.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))
    }

    private fun showTemplateDialog(imageFile: File, suggestedName: String, suggestedCost: Int) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(8)) }
        val knownCosts = knownHeroCosts()
        val knownNames = knownCosts.keys.sorted()
        val costLabel = label("Hero cost", 12f, muted, true)
        val cost = Spinner(this)
        cost.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("1", "2", "3", "4", "5"))
        cost.setSelection((suggestedCost - 1).coerceIn(0, 4))
        val name = AutoCompleteTextView(this).apply {
            hint = "Hero name"
            setText(suggestedName)
            setTextColor(white)
            setHintTextColor(muted)
            setSingleLine(true)
            threshold = 1
            setAdapter(ArrayAdapter(this@ShopScannerActivity, android.R.layout.simple_dropdown_item_1line, knownNames))
            setOnItemClickListener { _, _, position, _ ->
                val picked = knownNames.getOrNull(position)
                val pickedCost = picked?.let { knownCosts[it] }
                if (pickedCost != null) cost.setSelection((pickedCost - 1).coerceIn(0, 4))
            }
        }
        box.addView(label("Save this shop portrait as a recognition template. Known names from Hero Library are suggested below.", 12f, muted, false))
        box.addView(name, top(8))
        box.addView(costLabel, top(8))
        box.addView(cost, top(4))
        AlertDialog.Builder(this)
            .setTitle("Label hero in slot")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save template", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val heroName = name.text.toString().trim()
                        val heroCost = (cost.selectedItem?.toString() ?: "0").toIntOrNull() ?: 0
                        if (heroName.isBlank() || heroCost !in 1..5) {
                            name.error = "Enter a hero name"
                            return@setOnClickListener
                        }
                        val saved = HeroTemplateStore.save(this, heroName, heroCost, imageFile)
                        if (saved == null) {
                            Toast.makeText(this, "Could not save this template", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "Template saved for $heroName", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            render()
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun knownHeroCosts(): Map<String, Int> =
        HeroCatalog.shopHeroes.associate { it.name to it.cost }

    private fun requestScreenCapture() {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE_PERMISSION)
        } catch (_: Exception) {
            Toast.makeText(this, "Screen capture permission is unavailable on this device", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Android result callback retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CAPTURE_PERMISSION) return
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen recognition permission was cancelled", Toast.LENGTH_SHORT).show()
            return
        }
        val serviceIntent = Intent(this, ShopCaptureService::class.java).apply {
            action = ShopCaptureService.ACTION_START
            putExtra(ShopCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ShopCaptureService.EXTRA_RESULT_DATA, data)
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
            Toast.makeText(this, "Screen sharing enabled. Return to the game and use Scan Shop.", Toast.LENGTH_LONG).show()
            render()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not start capture service: ${e.message ?: "unknown error"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopCapture() {
        stopService(Intent(this, ShopCaptureService::class.java))
        getSharedPreferences("shop_scan_results", MODE_PRIVATE).edit().putBoolean("capture_active", false).apply()
        Toast.makeText(this, "Screen recognition stopped", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun openTargetGame() {
        val launch = packageManager.getLaunchIntentForPackage(AutomationAccessibilityService.TARGET_PACKAGE)
        if (launch == null) Toast.makeText(this, "Magic Chess Go Go was not found", Toast.LENGTH_SHORT).show()
        else startActivity(launch)
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = rounded(panel, 14)
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun actionButton(value: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = value
        textSize = 12f
        isAllCaps = false
        setTextColor(navy)
        background = rounded(color, 10)
        setOnClickListener { onClick() }
    }

    private fun rounded(color: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun top(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
