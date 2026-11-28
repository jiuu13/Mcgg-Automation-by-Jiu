package com.turboroll.assist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/** User-labeled local image templates used to identify shop hero portraits. */
object HeroTemplateStore {
    private const val PREFS = "hero_recognition_templates"
    private const val KEY_TEMPLATES = "templates_json"
    private const val TEMPLATE_DIR = "hero_templates"
    private const val KEY_BUNDLED_VERSION = "bundled_template_database_version"
    private const val BUNDLED_DATABASE_VERSION = 1

    data class Template(
        val id: String,
        val name: String,
        val cost: Int,
        val fileName: String
    )

    fun all(context: Context): List<Template> {
        ensureBundledTemplates(context)
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TEMPLATES, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(Template(
                        item.optString("id"),
                        item.optString("name"),
                        item.optInt("cost", 0),
                        item.optString("file")
                    ))
                }
            }.filter { it.name.isNotBlank() && it.cost in 1..5 && templateFile(context, it).exists() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Seeds the built-in Season 8 shop-card samples on first use. Existing user-labelled
     * templates are preserved; bundled samples are appended by stable ID and copied into
     * the app-private template folder so the same matching path is used for both sources.
     */
    private fun ensureBundledTemplates(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_BUNDLED_VERSION, 0) >= BUNDLED_DATABASE_VERSION) return
        runCatching {
            val manifestText = context.assets.open("hero_templates/manifest.json")
                .bufferedReader().use { it.readText() }
            val bundled = JSONObject(manifestText).optJSONArray("templates") ?: JSONArray()
            val records = JSONArray(prefs.getString(KEY_TEMPLATES, "[]") ?: "[]")
            val existingIds = mutableSetOf<String>()
            for (i in 0 until records.length()) {
                records.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(existingIds::add)
            }
            val directory = File(context.filesDir, TEMPLATE_DIR).apply { mkdirs() }
            var copiedAny = false
            for (i in 0 until bundled.length()) {
                val item = bundled.optJSONObject(i) ?: continue
                val id = item.optString("id")
                val name = item.optString("name").trim()
                val cost = item.optInt("cost", 0)
                val assetPath = item.optString("asset")
                val sourceFileName = item.optString("file")
                if (id.isBlank() || id in existingIds || name.isBlank() || cost !in 1..5 || assetPath.isBlank() || sourceFileName.isBlank()) continue
                val fileName = "bundled_${sourceFileName.substringAfterLast('/')}"
                val output = File(directory, fileName)
                try {
                    context.assets.open(assetPath).use { input ->
                        FileOutputStream(output).use { stream -> input.copyTo(stream) }
                    }
                    records.put(JSONObject().apply {
                        put("id", id)
                        put("name", name)
                        put("cost", cost)
                        put("file", fileName)
                    })
                    existingIds.add(id)
                    copiedAny = true
                } catch (_: Exception) {
                    output.delete()
                }
            }
            if (copiedAny || !prefs.contains(KEY_TEMPLATES)) {
                prefs.edit().putString(KEY_TEMPLATES, records.toString()).apply()
            }
            prefs.edit().putInt(KEY_BUNDLED_VERSION, BUNDLED_DATABASE_VERSION).apply()
        }
    }

    fun save(context: Context, name: String, cost: Int, source: Bitmap): Template? {
        val cleanName = name.trim()
        if (cleanName.isBlank() || cost !in 1..5 || source.width < 8 || source.height < 8) return null
        val id = "${System.currentTimeMillis()}_${(0..9999).random()}"
        val fileName = "$id.png"
        val directory = File(context.filesDir, TEMPLATE_DIR).apply { mkdirs() }
        val output = File(directory, fileName)
        return try {
            val normalized = normalize(source, 128, 198)
            FileOutputStream(output).use { normalized.compress(Bitmap.CompressFormat.PNG, 100, it) }
            normalized.recycle()
            val record = Template(id, cleanName, cost, fileName)
            persist(context, all(context) + record)
            record
        } catch (_: Exception) {
            output.delete()
            null
        }
    }

    fun save(context: Context, name: String, cost: Int, sourceFile: File): Template? {
        val bitmap = BitmapFactory.decodeFile(sourceFile.absolutePath) ?: return null
        return try { save(context, name, cost, bitmap) } finally { bitmap.recycle() }
    }

    fun delete(context: Context, id: String) {
        val current = all(context)
        val removed = current.firstOrNull { it.id == id }
        if (removed != null) templateFile(context, removed).delete()
        persist(context, current.filterNot { it.id == id })
    }

    fun templateBitmap(context: Context, template: Template): Bitmap? =
        BitmapFactory.decodeFile(templateFile(context, template).absolutePath)

    fun templateForName(context: Context, name: String): Template? = all(context).firstOrNull { it.name.equals(name, true) }

    fun templateFileForName(context: Context, name: String): File? = templateForName(context, name)?.let { templateFile(context, it) }

    private fun templateFile(context: Context, template: Template): File =
        File(File(context.filesDir, TEMPLATE_DIR), template.fileName)

    private fun persist(context: Context, templates: List<Template>) {
        val array = JSONArray()
        templates.forEach { template ->
            array.put(JSONObject().apply {
                put("id", template.id)
                put("name", template.name)
                put("cost", template.cost)
                put("file", template.fileName)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TEMPLATES, array.toString()).apply()
    }

    private fun normalize(source: Bitmap, width: Int, height: Int): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }
}

/** Five fixed shop slots based on the user-provided landscape reference screenshot. */
object ShopRecognitionEngine {
    data class Match(
        val template: HeroTemplateStore.Template?,
        val confidence: Int,
        val ambiguous: Boolean
    )

    data class SlotResult(
        val slot: Int,
        val image: Bitmap,
        val ocrImage: Bitmap,
        val match: Match,
        val fingerprint: String
    )

    // Measured from the five actual portrait rectangles in the user's 1852×1032 video.
    private val centers = floatArrayOf(0.1984f, 0.3469f, 0.4954f, 0.6439f, 0.7924f)
    private const val SLOT_WIDTH = 0.1053f
    private const val SLOT_TOP = 0.1502f
    private const val SLOT_BOTTOM = 0.4409f
    private const val SLOT_TAP_Y = 0.3100f

    /** Normalized tap location for a card, based on the supplied landscape shop screenshot. */
    fun slotTapPoint(context: Context, slot: Int): Pair<Float, Float>? {
        val region = ShopLayoutStore.regions(context, context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels).getOrNull(slot - 1) ?: return null
        val configuredY = AppPrefs.coordinate(context, AppPrefs.SHOP_CARD_TAP_Y)
        val isLandscape = context.resources.displayMetrics.widthPixels >= context.resources.displayMetrics.heightPixels
        val tapY = if (isLandscape && configuredY in 5f..70f) configuredY / 100f else (region.y + region.height * 0.55f) / 100f
        return ((region.x + region.width / 2f) / 100f) to tapY
    }

    /**
     * Conservative shop-open guard based on the gold reroll control visible at the
     * right side of the supplied reference screenshot. If this anchor is missing,
     * Auto Buy stops instead of tapping the reroll coordinate on another game screen.
     */
    fun isShopOpen(screenshot: Bitmap): Boolean {
        if (screenshot.width < 300 || screenshot.height < 200) return false
        val landscape = screenshot.width >= screenshot.height
        val regions = if (landscape) listOf(floatArrayOf(.87f,.40f,.98f,.60f))
            else listOf(floatArrayOf(.76f,.68f,.99f,.98f), floatArrayOf(.70f,.75f,.99f,.99f))
        return regions.any { r ->
            val left = (r[0] * screenshot.width).toInt().coerceIn(0, screenshot.width - 1)
            val right = (r[2] * screenshot.width).toInt().coerceIn(left + 1, screenshot.width)
            val top = (r[1] * screenshot.height).toInt().coerceIn(0, screenshot.height - 1)
            val bottom = (r[3] * screenshot.height).toInt().coerceIn(top + 1, screenshot.height)
            var samples = 0; var goldPixels = 0; var y = top
            while (y < bottom) { var x = left; while (x < right) {
                val color = screenshot.getPixel(x, y); val red = android.graphics.Color.red(color); val green = android.graphics.Color.green(color); val blue = android.graphics.Color.blue(color)
                if (red > 150 && green > 90 && red > green * 1.10 && green > blue * 1.20 && blue < 180) goldPixels++
                samples++; x += 3
            }; y += 3 }
            samples > 0 && goldPixels.toFloat() / samples >= 0.055f
        }
    }

    fun scan(context: Context, screenshot: Bitmap): List<SlotResult> {
        val templates = HeroTemplateStore.all(context).mapNotNull { template ->
            val bitmap = HeroTemplateStore.templateBitmap(context, template) ?: return@mapNotNull null
            val hash = hashPair(bitmap)
            bitmap.recycle()
            Triple(template, hash.first, hash.second)
        }
        val regions = ShopLayoutStore.regions(context, screenshot.width, screenshot.height)
        return regions.mapIndexed { index, region ->
            val left = (region.x * screenshot.width / 100f).toInt().coerceIn(0, screenshot.width - 1)
            val right = ((region.x + region.width) * screenshot.width / 100f).toInt().coerceIn(left + 1, screenshot.width)
            val top = (region.y * screenshot.height / 100f).toInt().coerceIn(0, screenshot.height - 1)
            val bottom = ((region.y + region.height) * screenshot.height / 100f).toInt().coerceIn(top + 1, screenshot.height)
            val crop = Bitmap.createBitmap(screenshot, left, top, right - left, bottom - top)
            // Hero names are printed directly below each shop portrait in landscape.
            // OCR reads that name strip separately so text does not contaminate image matching.
            val landscape = screenshot.width >= screenshot.height
            val labelTopPercent = region.y + region.height
            val labelHeightPercent = 6.3f
            val labelTop = (labelTopPercent * screenshot.height / 100f).toInt().coerceIn(0, screenshot.height - 1)
            val labelBottom = ((labelTopPercent + labelHeightPercent) * screenshot.height / 100f).toInt().coerceIn(labelTop + 1, screenshot.height)
            val ocrCrop = if (landscape && labelBottom > labelTop + 8) {
                Bitmap.createBitmap(screenshot, left, labelTop, right - left, labelBottom - labelTop)
            } else {
                crop.copy(Bitmap.Config.ARGB_8888, false)
            }
            val queryHash = hashPair(crop)
            // Several samples may belong to one hero. Collapse those first so a second
            // sample of the same hero cannot make an otherwise good match look ambiguous.
            val ranked = templates.map { candidate ->
                val dHashDistance = java.lang.Long.bitCount(queryHash.first xor candidate.second)
                val aHashDistance = java.lang.Long.bitCount(queryHash.second xor candidate.third)
                val distance = (dHashDistance * 0.55f + aHashDistance * 0.45f)
                candidate.first to distance
            }.groupBy { it.first.name.trim().lowercase() }
                .map { (_, samples) -> samples.minBy { it.second } }
                .sortedBy { it.second }
            val best = ranked.firstOrNull()
            val second = ranked.getOrNull(1)
            val confidence = if (best == null) 0 else (100f * (1f - best.second / 64f)).toInt().coerceIn(0, 100)
            val margin = if (best == null || second == null) 64f else second.second - best.second
            val accepted = best != null && confidence >= 82 && margin >= 3.5f
            val match = Match(
                if (accepted) best?.first else null,
                confidence,
                best != null && confidence >= 82 && margin < 3.5f
            )
            val fingerprint = java.lang.Long.toHexString(queryHash.first) + ":" +
                java.lang.Long.toHexString(queryHash.second)
            SlotResult(index + 1, crop, ocrCrop, match, fingerprint)
        }
    }

    private fun hashPair(bitmap: Bitmap): Pair<Long, Long> {
        val gray = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val pixels = IntArray(9 * 8)
        gray.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        gray.recycle()
        var differenceHash = 0L
        var averageHash = 0L
        val luminance = IntArray(64)
        var total = 0L
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val color = pixels[y * 9 + x]
                val value = ((android.graphics.Color.red(color) * 299 +
                    android.graphics.Color.green(color) * 587 +
                    android.graphics.Color.blue(color) * 114) / 1000)
                luminance[y * 8 + x] = value
                total += value
                if (x < 8) {
                    val nextColor = pixels[y * 9 + x + 1]
                    val nextValue = ((android.graphics.Color.red(nextColor) * 299 +
                        android.graphics.Color.green(nextColor) * 587 +
                        android.graphics.Color.blue(nextColor) * 114) / 1000)
                    differenceHash = (differenceHash shl 1) or if (value > nextValue) 1L else 0L
                }
            }
        }
        val average = total / 64L
        luminance.forEach { value -> averageHash = (averageHash shl 1) or if (value >= average) 1L else 0L }
        return differenceHash to averageHash
    }
}
