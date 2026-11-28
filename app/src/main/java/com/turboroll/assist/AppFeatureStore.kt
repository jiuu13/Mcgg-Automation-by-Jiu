package com.turboroll.assist

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Configuration switches and geometry used by the adaptive scanner and floating control. */
object FeaturePrefs {
    private const val FILE = "turboroll_feature_settings"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    const val SPEED_SLOW = "slow"
    const val SPEED_BALANCED = "balanced"
    const val SPEED_FAST = "fast"

    fun speed(c: Context): String = p(c).getString("speed_mode", SPEED_BALANCED) ?: SPEED_BALANCED
    fun setSpeed(c: Context, v: String) { p(c).edit().putString("speed_mode", v.takeIf { it in setOf(SPEED_SLOW, SPEED_BALANCED, SPEED_FAST) } ?: SPEED_BALANCED).apply() }
    fun scanInterval(c: Context): Long = when (speed(c)) { SPEED_SLOW -> 2600L; SPEED_FAST -> 900L; else -> 1500L }
    fun actionDelay(c: Context): Long = when (speed(c)) { SPEED_SLOW -> 2300L; SPEED_FAST -> 1000L; else -> 1500L }
    fun overlayVisible(c: Context) = p(c).getBoolean("overlay_visible", true)
    fun setOverlayVisible(c: Context, v: Boolean) { p(c).edit().putBoolean("overlay_visible", v).apply() }
    fun overlayExpanded(c: Context) = p(c).getBoolean("overlay_expanded", true)
    fun setOverlayExpanded(c: Context, v: Boolean) { p(c).edit().putBoolean("overlay_expanded", v).apply() }
    fun overlayAlpha(c: Context) = p(c).getInt("overlay_alpha", 92).coerceIn(35, 100)
    fun setOverlayAlpha(c: Context, v: Int) { p(c).edit().putInt("overlay_alpha", v.coerceIn(35, 100)).apply() }
    fun overlayScale(c: Context) = p(c).getInt("overlay_scale", 100).coerceIn(70, 135)
    fun setOverlayScale(c: Context, v: Int) { p(c).edit().putInt("overlay_scale", v.coerceIn(70, 135)).apply() }
    fun overlayX(c: Context) = p(c).getInt("overlay_x", 12)
    fun overlayY(c: Context) = p(c).getInt("overlay_y", 180)
    fun setOverlayPosition(c: Context, x: Int, y: Int) { p(c).edit().putInt("overlay_x", x.coerceAtLeast(0)).putInt("overlay_y", y.coerceAtLeast(0)).apply() }
    fun autoResume(c: Context) = p(c).getBoolean("auto_resume", true)
    fun setAutoResume(c: Context, v: Boolean) { p(c).edit().putBoolean("auto_resume", v).apply() }
    fun lastSeason(c: Context) = p(c).getInt("last_detected_season", -1)
    fun setLastSeason(c: Context, v: Int) { p(c).edit().putInt("last_detected_season", v).apply() }
    fun layoutJson(c: Context, landscape: Boolean): String {
        val key = if (landscape) "shop_slot_regions_landscape" else "shop_slot_regions_portrait"
        return p(c).getString(key, p(c).getString("shop_slot_regions", "")) ?: ""
    }
    fun setLayoutJson(c: Context, v: String, landscape: Boolean) {
        val key = if (landscape) "shop_slot_regions_landscape" else "shop_slot_regions_portrait"
        p(c).edit().putString(key, v).apply()
    }
    fun favoritesJson(c: Context) = p(c).getString("hero_favorites", "[]") ?: "[]"
    fun setFavorites(c: Context, names: Set<String>) { p(c).edit().putString("hero_favorites", JSONArray(names.sorted()).toString()).apply() }
    fun heroOrderJson(c: Context) = p(c).getString("hero_custom_order", "[]") ?: "[]"
    fun setHeroOrder(c: Context, names: List<String>) { p(c).edit().putString("hero_custom_order", JSONArray(names.distinct()).toString()).apply() }
    fun favorites(c: Context): Set<String> = runCatching { val a = JSONArray(favoritesJson(c)); (0 until a.length()).map { a.optString(it) }.toSet() }.getOrDefault(emptySet())
    fun heroOrder(c: Context): List<String> = runCatching { val a = JSONArray(heroOrderJson(c)); (0 until a.length()).map { a.optString(it) } }.getOrDefault(emptyList())
    fun setFavorite(c: Context, name: String, enabled: Boolean) { val values = favorites(c).toMutableSet(); if (enabled) values.add(name) else values.remove(name); setFavorites(c, values) }
}

/** Five shop capture rectangles, each stored as normalized x,y,width,height percentages. */
object ShopLayoutStore {
    data class Region(val x: Float, val y: Float, val width: Float, val height: Float) {
        fun valid() = x >= 0f && y >= 0f && width > 0f && height > 0f && x + width <= 100.1f && y + height <= 100.1f
    }
    fun regions(c: Context, frameWidth: Int, frameHeight: Int): List<Region> {
        val isLandscape = frameWidth >= frameHeight
        val raw = FeaturePrefs.layoutJson(c, isLandscape)
        if (raw.isNotBlank()) {
            val parsed = runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { i ->
                    val o = array.optJSONObject(i) ?: return@mapNotNull null
                    Region(o.optDouble("x").toFloat(), o.optDouble("y").toFloat(), o.optDouble("w").toFloat(), o.optDouble("h").toFloat())
                }
            }.getOrDefault(emptyList())
            if (parsed.size == 5 && parsed.all { it.valid() }) return parsed
        }
        // Landscape defaults measured from the supplied 1852×1032 recording:
        // portrait boxes start at x=270,545,820,1095,1370; y=155; size=195×300 px.
        // Percentages preserve the same geometry at other landscape resolutions.
        if (isLandscape) {
            val starts = floatArrayOf(270f, 545f, 820f, 1095f, 1370f)
            val xPercent = 195f / 1852f * 100f
            val yPercent = 155f / 1032f * 100f
            val hPercent = 300f / 1032f * 100f
            return starts.map { Region(it / 1852f * 100f, yPercent, xPercent, hPercent) }
        }
        // Portrait values are provisional until a portrait-mode game recording is supplied.
        val centers = floatArrayOf(.105f, .302f, .500f, .698f, .895f)
        val top = .655f
        val height = .285f
        val width = .18f
        return centers.map { Region((it - width / 2f) * 100f, top * 100f, width * 100f, height * 100f) }
    }
    fun setRegions(c: Context, regions: List<Region>, landscape: Boolean): Boolean {
        if (regions.size != 5 || regions.any { !it.valid() }) return false
        val json = JSONArray()
        regions.forEach { r -> json.put(JSONObject().put("x", r.x).put("y", r.y).put("w", r.width).put("h", r.height)) }
        FeaturePrefs.setLayoutJson(c, json.toString(), landscape)
        return true
    }
    fun clear(c: Context) {
        FeaturePrefs.setLayoutJson(c, "", true)
        FeaturePrefs.setLayoutJson(c, "", false)
    }
}

/** Current-session-only diagnostic log and statistics. Starting a new run replaces the prior run. */
object SessionStore {
    private const val FILE = "turboroll_session"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    @Synchronized fun start(c: Context) {
        p(c).edit().clear().putLong("started_at", System.currentTimeMillis()).putBoolean("active", true)
            .putString("events", "[]").putString("heroes", "{}").apply()
        event(c, "SESSION", "Automation session started")
    }
    @Synchronized fun finish(c: Context, reason: String) {
        val prefs = p(c)
        if (!prefs.getBoolean("active", false)) return
        event(c, "STOP", reason)
        prefs.edit().putBoolean("active", false).putLong("ended_at", System.currentTimeMillis()).apply()
    }
    fun active(c: Context) = p(c).getBoolean("active", false)
    @Synchronized fun event(c: Context, type: String, detail: String) {
        val prefs = p(c)
        val array = runCatching { JSONArray(prefs.getString("events", "[]")) }.getOrDefault(JSONArray())
        array.put(JSONObject().put("time", System.currentTimeMillis()).put("type", type).put("detail", detail.take(500)))
        while (array.length() > 500) array.remove(0)
        prefs.edit().putString("events", array.toString()).apply()
    }
    @Synchronized fun purchased(c: Context, hero: String, cost: Int) {
        val prefs = p(c); val heroes = runCatching { JSONObject(prefs.getString("heroes", "{}")) }.getOrDefault(JSONObject())
        heroes.put(hero, heroes.optInt(hero, 0) + 1)
        prefs.edit().putInt("purchases", prefs.getInt("purchases", 0) + 1)
            .putInt("gold_spent", prefs.getInt("gold_spent", 0) + max(0, cost)).putString("heroes", heroes.toString()).apply()
        event(c, "BUY_TAP", "$hero purchase tap completed · $cost gold · game transaction not independently verified")
    }
    @Synchronized fun rerolled(c: Context, cost: Int) {
        val prefs = p(c); prefs.edit().putInt("rerolls", prefs.getInt("rerolls", 0) + 1)
            .putInt("gold_spent", prefs.getInt("gold_spent", 0) + max(0, cost)).apply()
        event(c, "REROLL_TAP", "Reroll tap completed · $cost gold")
    }
    fun skipped(c: Context, detail: String) { p(c).edit().putInt("skipped", p(c).getInt("skipped", 0) + 1).apply(); event(c, "SKIP", detail) }
    fun recognitionError(c: Context, detail: String) { p(c).edit().putInt("recognition_errors", p(c).getInt("recognition_errors", 0) + 1).apply(); event(c, "RECOGNITION", detail) }
    fun interruption(c: Context, detail: String) { p(c).edit().putInt("interruptions", p(c).getInt("interruptions", 0) + 1).apply(); event(c, "PAUSE", detail) }
    fun recovered(c: Context, detail: String) { p(c).edit().putInt("recoveries", p(c).getInt("recoveries", 0) + 1).apply(); event(c, "RESUME", detail) }
    fun stats(c: Context): JSONObject {
        val prefs = p(c); val start = prefs.getLong("started_at", 0L)
        val end = if (prefs.getBoolean("active", false)) System.currentTimeMillis() else prefs.getLong("ended_at", System.currentTimeMillis())
        return JSONObject().put("startedAt", start).put("durationMs", if (start > 0) max(0, end - start) else 0)
            .put("active", prefs.getBoolean("active", false)).put("purchases", prefs.getInt("purchases", 0))
            .put("rerolls", prefs.getInt("rerolls", 0)).put("goldSpent", prefs.getInt("gold_spent", 0))
            .put("skipped", prefs.getInt("skipped", 0)).put("recognitionErrors", prefs.getInt("recognition_errors", 0))
            .put("interruptions", prefs.getInt("interruptions", 0)).put("recoveries", prefs.getInt("recoveries", 0))
            .put("heroes", runCatching { JSONObject(prefs.getString("heroes", "{}")) }.getOrDefault(JSONObject()))
    }
    fun events(c: Context): JSONArray = runCatching { JSONArray(p(c).getString("events", "[]")) }.getOrDefault(JSONArray())
}

/** Multi-profile local configuration snapshots. Profiles are independent of learned image templates. */
object ProfileStore {
    data class Profile(val id: String, val name: String, val updatedAt: Long, val payload: JSONObject)
    private const val FILE = "turboroll_profiles"
    private const val KEY = "profiles"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun read(c: Context): MutableList<Profile> = runCatching {
        val a = JSONArray(p(c).getString(KEY, "[]")); mutableListOf<Profile>().apply {
            for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; add(Profile(o.optString("id"), o.optString("name"), o.optLong("updatedAt"), o.optJSONObject("payload") ?: JSONObject())) }
        }
    }.getOrDefault(mutableListOf())
    private fun write(c: Context, list: List<Profile>) {
        val a = JSONArray(); list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("updatedAt", it.updatedAt).put("payload", it.payload)) }
        p(c).edit().putString(KEY, a.toString()).apply()
    }
    fun all(c: Context) = read(c).sortedBy { it.name.lowercase() }
    fun activeId(c: Context) = p(c).getString("active_profile", "") ?: ""
    fun saveActive(c: Context) {
        val id = activeId(c); if (id.isBlank()) return
        val current = byId(c, id) ?: return
        saveCurrent(c, current.id, current.name)
    }
    fun saveCurrent(c: Context, id: String, name: String): Boolean {
        val list = read(c); val idx = list.indexOfFirst { it.id == id }
        val profile = Profile(if (id.isBlank()) UUID.randomUUID().toString() else id, name.trim().ifBlank { "Default" }, System.currentTimeMillis(), snapshot(c))
        if (idx >= 0) list[idx] = profile else list.add(profile)
        write(c, list); p(c).edit().putString("active_profile", profile.id).apply(); return true
    }
    fun create(c: Context, name: String): Profile {
        val profile = Profile(UUID.randomUUID().toString(), name.trim().ifBlank { "New profile" }, System.currentTimeMillis(), snapshot(c))
        val list = read(c); list.add(profile); write(c, list); p(c).edit().putString("active_profile", profile.id).apply(); return profile
    }
    fun duplicate(c: Context, id: String, name: String): Profile? {
        val source = read(c).firstOrNull { it.id == id } ?: return null
        val copy = Profile(UUID.randomUUID().toString(), name.trim().ifBlank { "${source.name} copy" }, System.currentTimeMillis(), JSONObject(source.payload.toString()))
        val list = read(c); list.add(copy); write(c, list); return copy
    }
    fun rename(c: Context, id: String, name: String) { val list = read(c); val i = list.indexOfFirst { it.id == id }; if (i >= 0) { list[i] = list[i].copy(name = name.trim().ifBlank { list[i].name }, updatedAt = System.currentTimeMillis()); write(c, list) } }
    fun delete(c: Context, id: String) { write(c, read(c).filterNot { it.id == id }); if (activeId(c) == id) p(c).edit().remove("active_profile").apply() }
    fun byId(c: Context, id: String) = read(c).firstOrNull { it.id == id }
    fun snapshot(c: Context): JSONObject {
        val settings = JSONObject(); AppPrefs.prefs(c).all.forEach { (k, v) -> when (v) { is String -> settings.put(k, v); is Boolean -> settings.put(k, v); is Int -> settings.put(k, v); is Long -> settings.put(k, v); is Float -> settings.put(k, v.toDouble()); is Set<*> -> settings.put(k, JSONArray(v.toList())) } }
        val features = JSONObject(); c.getSharedPreferences("turboroll_feature_settings", Context.MODE_PRIVATE).all.forEach { (k, v) -> when (v) { is String -> features.put(k, v); is Boolean -> features.put(k, v); is Int -> features.put(k, v); is Long -> features.put(k, v); is Float -> features.put(k, v.toDouble()) } }
        return JSONObject().put("settings", settings).put("features", features).put("targets", JSONArray(TargetHeroStore.selected(c).toList()))
    }
    fun apply(c: Context, profile: Profile) {
        val settings = profile.payload.optJSONObject("settings") ?: JSONObject()
        val appEditor = AppPrefs.prefs(c).edit().clear()
        settings.keys().forEach { key -> val v = settings.opt(key); when (v) { is String -> appEditor.putString(key, v); is Boolean -> appEditor.putBoolean(key, v); is Int -> appEditor.putInt(key, v); is Long -> appEditor.putLong(key, v); is Double -> appEditor.putFloat(key, v.toFloat()) } }
        appEditor.apply()
        val features = profile.payload.optJSONObject("features") ?: JSONObject(); val featureEditor = c.getSharedPreferences("turboroll_feature_settings", Context.MODE_PRIVATE).edit().clear()
        features.keys().forEach { key -> val v = features.opt(key); when (v) { is String -> featureEditor.putString(key, v); is Boolean -> featureEditor.putBoolean(key, v); is Int -> featureEditor.putInt(key, v); is Long -> featureEditor.putLong(key, v); is Double -> featureEditor.putFloat(key, v.toFloat()) } }
        featureEditor.apply()
        val targets = profile.payload.optJSONArray("targets") ?: JSONArray(); TargetHeroStore.save(c, (0 until targets.length()).map { targets.optString(it) }.toSet())
        p(c).edit().putString("active_profile", profile.id).apply()
    }
    fun import(c: Context, json: String): Profile? = runCatching {
        val o = JSONObject(json); require(o.optInt("schema", 0) == 1)
        val payload = o.optJSONObject("payload") ?: error("Missing payload")
        require(payload.optJSONObject("settings") != null && payload.optJSONArray("targets") != null)
        val profile = Profile(UUID.randomUUID().toString(), o.optString("name", "Imported profile"), System.currentTimeMillis(), payload)
        val list = read(c); list.add(profile); write(c, list); profile
    }.getOrNull()
    fun export(profile: Profile): String = JSONObject().put("schema", 1).put("name", profile.name).put("payload", profile.payload).toString(2)
}

/** Fuzzy matching of OCR text to the currently loaded shop-hero roster. */
object HeroOcrMatcher {
    data class Result(val name: String?, val confidence: Int, val rawText: String)
    fun match(text: String): Result {
        val candidates = text.lineSequence().map { normalize(it) }.filter { it.isNotBlank() }.toList()
            .ifEmpty { listOf(normalize(text)) }
        if (candidates.all { it.isBlank() }) return Result(null, 0, text)
        val ranked = HeroCatalog.shopHeroes.map { hero ->
            val name = normalize(hero.name)
            val score = candidates.maxOfOrNull { line ->
                when {
                    line.contains(name) -> 100
                    line.length < 3 -> 0
                    else -> {
                        val windowLengths = (name.length - 2..name.length + 2).filter { it in 3..line.length }
                        val samples = windowLengths.flatMap { size -> (0..(line.length - size)).map { line.substring(it, it + size) } }
                        val compared = (samples + line).maxOfOrNull { candidate ->
                            100 - editDistance(candidate.take(64), name) * 100 / max(1, max(candidate.length, name.length))
                        } ?: 0
                        compared
                    }
                }
            } ?: 0
            hero to score.coerceIn(0, 100)
        }.sortedByDescending { it.second }
        val best = ranked.firstOrNull() ?: return Result(null, 0, text)
        val margin = best.second - (ranked.getOrNull(1)?.second ?: 0)
        return if (best.second >= 82 && (best.second == 100 || margin >= 10)) Result(best.first.name, best.second, text) else Result(null, best.second, text)
    }
    private fun normalize(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")
    private fun editDistance(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val cur = IntArray(b.length + 1); cur[0] = i + 1
            for (j in b.indices) cur[j + 1] = min(min(cur[j] + 1, prev[j + 1] + 1), prev[j] + if (a[i] == b[j]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }
}

object SeasonRecognition {
    data class Result(val season: Int?, val text: String)
    fun detect(text: String): Result {
        val normalized = text.replace('\n', ' ').replace(Regex("\\s+"), " ")
        val season = Regex("(?i)season\\s*[:#-]?\\s*(\\d{1,2})").find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Regex("(?i)\\bS\\s*(\\d{1,2})\\b").find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return Result(season, normalized.take(300))
    }
}

/** Automatic GitHub-release database updater. A release asset named hero-database.json is required. */
object HeroDatabaseUpdater {
    private const val REPO = "jiuu13/Mcgg-Automation-test"
    private const val ACTIVE = "hero_database_active.json"
    private const val BACKUP = "hero_database_backup.json"
    private const val PENDING = "hero_database_pending.json"
    private val executor = Executors.newSingleThreadExecutor()

    fun initialize(c: Context) {
        val active = File(c.filesDir, ACTIVE)
        if (active.exists()) runCatching { active.readText() }.getOrNull()?.let { HeroCatalog.setRemoteOverride(it) }
    }
    fun check(c: Context, callback: ((String) -> Unit)? = null) = checkInternal(c, false, callback)
    fun checkNow(c: Context, callback: ((String) -> Unit)? = null) = checkInternal(c, true, callback)

    private fun checkInternal(c: Context, force: Boolean, callback: ((String) -> Unit)?) {
        val prefs = c.getSharedPreferences("hero_database_updates", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("last_check", 0L) < 24L * 60 * 60 * 1000) {
            callback?.invoke("Hero database check is up to date · next automatic check within 24 hours")
            return
        }
        prefs.edit().putLong("last_check", now).apply()
        executor.execute {
            val result = runCatching {
                val api = URL("https://api.github.com/repos/$REPO/releases/latest")
                val conn = api.openConnection() as HttpURLConnection
                conn.connectTimeout = 9000; conn.readTimeout = 12000; conn.setRequestProperty("Accept", "application/vnd.github+json"); conn.setRequestProperty("User-Agent", "MCGG AutomationAssist")
                val release = conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }; conn.disconnect()
                val tag = release.optString("tag_name")
                if (tag.isNotBlank() && tag == prefs.getString("installed_tag", "")) return@runCatching "Hero database is already current · $tag"
                val assets = release.optJSONArray("assets") ?: JSONArray()
                var assetUrl = ""; var digest = ""
                for (i in 0 until assets.length()) { val a = assets.optJSONObject(i) ?: continue; if (a.optString("name") == "hero-database.json") { assetUrl = a.optString("browser_download_url"); digest = a.optString("digest"); break } }
                if (assetUrl.isBlank()) return@runCatching "Update check complete · no hero-database.json release asset"
                val dataConn = URL(assetUrl).openConnection() as HttpURLConnection; dataConn.connectTimeout = 9000; dataConn.readTimeout = 20000
                val bytes = dataConn.inputStream.use { it.readBytes() }; dataConn.disconnect()
                val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                if (digest.startsWith("sha256:") && !digest.removePrefix("sha256:").equals(sha, true)) error("Database checksum verification failed")
                val json = String(bytes, Charsets.UTF_8); validateDatabase(json)
                val pending = File(c.filesDir, PENDING)
                val activeSession = SessionStore.active(c) || c.getSharedPreferences("shop_scan_results", Context.MODE_PRIVATE).getBoolean("auto_buy_active", false)
                if (activeSession) {
                    pending.writeBytes(bytes)
                    prefs.edit().putString("pending_tag", release.optString("tag_name")).apply()
                    "Hero database update available · queued for the next safe scan boundary"
                } else {
                    install(c, json, bytes)
                    prefs.edit().putString("installed_tag", release.optString("tag_name")).putLong("installed_at", System.currentTimeMillis()).apply()
                    "Hero database updated · ${release.optString("tag_name")}" 
                }
            }.getOrElse {
                prefs.edit().putLong("last_check", System.currentTimeMillis() - 23L * 60 * 60 * 1000).apply()
                "Hero database update check failed · ${it.message ?: "network error"}"
            }
            SessionStore.event(c, "DATABASE", result)
            callback?.invoke(result)
        }
    }
    fun applyPendingIfSafe(c: Context): Boolean {
        val pending = File(c.filesDir, PENDING); if (!pending.exists()) return false
        return runCatching {
            val bytes = pending.readBytes(); val json = String(bytes, Charsets.UTF_8); validateDatabase(json)
            install(c, json, bytes); pending.delete()
            val prefs = c.getSharedPreferences("hero_database_updates", Context.MODE_PRIVATE)
            val tag = prefs.getString("pending_tag", "available") ?: "available"
            prefs.edit().putString("installed_tag", tag).putLong("installed_at", System.currentTimeMillis()).remove("pending_tag").apply()
            SessionStore.event(c, "DATABASE", "Queued database update applied at safe scan boundary · $tag")
            true
        }.getOrDefault(false)
    }

    private fun install(c: Context, json: String, bytes: ByteArray) {
        val active = File(c.filesDir, ACTIVE); val backup = File(c.filesDir, BACKUP)
        if (active.exists()) active.copyTo(backup, overwrite = true)
        else backup.writeText(HeroCatalog.databaseJson())
        val temp = File(c.filesDir, "$ACTIVE.tmp"); temp.writeBytes(bytes)
        if (!temp.renameTo(active)) { temp.copyTo(active, overwrite = true); temp.delete() }
        HeroCatalog.setRemoteOverride(json)
    }

    fun rollback(c: Context): Boolean {
        val backup = File(c.filesDir, BACKUP)
        if (!backup.exists()) return false
        val bytes = runCatching { backup.readBytes() }.getOrNull() ?: return false
        val json = String(bytes, Charsets.UTF_8)
        if (!runCatching { validateDatabase(json) }.isSuccess) return false
        val activeSession = SessionStore.active(c) || c.getSharedPreferences("shop_scan_results", Context.MODE_PRIVATE).getBoolean("auto_buy_active", false)
        return runCatching {
            if (activeSession) {
                File(c.filesDir, PENDING).writeBytes(bytes)
                c.getSharedPreferences("hero_database_updates", Context.MODE_PRIVATE).edit().putString("pending_tag", "rollback").apply()
                SessionStore.event(c, "DATABASE", "Rollback queued · will apply at next safe scan boundary")
            } else install(c, json, bytes)
            true
        }.getOrDefault(false)
    }
    private fun validateDatabase(raw: String) {
        val o = JSONObject(raw); require(o.optInt("schema", 0) == 1) { "Unsupported database schema" }
        val a = o.optJSONArray("heroes") ?: error("Missing heroes list"); require(a.length() in 1..300)
        val names = mutableSetOf<String>()
        require(o.optInt("season", -1) in 1..99) { "Missing or invalid season" }
        for (i in 0 until a.length()) {
            val h = a.getJSONObject(i); val name = h.optString("name").trim(); val cost = h.optInt("cost")
            val shopAvailable = h.optBoolean("shopAvailable", true)
            require(name.isNotBlank() && names.add(name.lowercase()))
            require(if (shopAvailable) cost in 1..5 else cost in 1..7)
        }
    }
}
