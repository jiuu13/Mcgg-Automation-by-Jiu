package com.turboroll.assist

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/** Live log and compact per-session statistics. History is reset when a new automation session begins. */
class ActivityLogActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var rootView: LinearLayout
    private var shellCreated = false
    private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val refreshRunnable = object : Runnable { override fun run() { if (::content.isInitialized) render(); refreshHandler.postDelayed(this, 1000L) } }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); render() }
    override fun onResume() { super.onResume(); refreshHandler.removeCallbacks(refreshRunnable); refreshHandler.post(refreshRunnable) }
    override fun onPause() { refreshHandler.removeCallbacks(refreshRunnable); super.onPause() }
    private fun render() {
        if (!shellCreated) {
            rootView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)); setBackgroundColor(0xFF101820.toInt()) }
            rootView.addView(text("SESSION ACTIVITY", 11f, 0xFF73D8B2.toInt(), true))
            rootView.addView(text("Current session only · previous statistics are replaced when a new automation run starts.", 12f, 0xFFB0BEC8.toInt(), false), top(6))
            val scroll = ScrollView(this)
            content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(content); rootView.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12) })
            rootView.addView(Button(this).apply { text = "Back"; setOnClickListener { finish() } }, top(8))
            setContentView(rootView)
            shellCreated = true
        }
        content.removeAllViews()
        val s = SessionStore.stats(this)
        val duration = s.optLong("durationMs") / 1000
        content.addView(text(if (s.optBoolean("active")) "RUNNING · ${duration / 60}m ${duration % 60}s" else "SESSION SUMMARY · ${duration / 60}m ${duration % 60}s", 16f, 0xFFFFFFFF.toInt(), true))
        content.addView(text("Purchase taps completed: ${s.optInt("purchases")}   ·   Reroll taps: ${s.optInt("rerolls")}   ·   Gold spent: ${s.optInt("goldSpent")}", 13f, 0xFF73D8B2.toInt(), true), top(8))
        content.addView(text("Skipped/uncertain: ${s.optInt("skipped")}   ·   Recognition errors: ${s.optInt("recognitionErrors")}\nInterruptions: ${s.optInt("interruptions")}   ·   Recoveries: ${s.optInt("recoveries")}", 12f, 0xFFB0BEC8.toInt(), false), top(6))
        content.addView(text("PURCHASE TAPS BY HERO", 11f, 0xFF73D8B2.toInt(), true), top(14))
        val heroes = s.optJSONObject("heroes") ?: JSONObject()
        if (heroes.length() == 0) content.addView(text("No purchases recorded yet.", 12f, 0xFFB0BEC8.toInt(), false), top(4))
        else heroes.keys().asSequence().sorted().forEach { name -> content.addView(text("$name  ·  ${heroes.optInt(name)} tap(s)", 13f, 0xFFFFFFFF.toInt(), false), top(3)) }
        content.addView(text("TIMELINE", 11f, 0xFF73D8B2.toInt(), true), top(16))
        content.addView(text("Purchase and reroll counts record completed Android touch gestures. The game itself is not queried for hidden state, so verify gold/shop changes in-game when validating a purchase.", 10f, 0xFFB0BEC8.toInt(), false), top(4))
        val events = SessionStore.events(this)
        if (events.length() == 0) content.addView(text("No session events.", 12f, 0xFFB0BEC8.toInt(), false), top(4))
        for (i in events.length() - 1 downTo 0) {
            val event = events.optJSONObject(i) ?: continue
            val time = java.text.DateFormat.getTimeInstance().format(java.util.Date(event.optLong("time")))
            content.addView(text("$time  ·  ${event.optString("type")}\n${event.optString("detail")}", 12f, 0xFFEAF2F5.toInt(), false), top(7))
        }
    }
    private fun text(v: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text = v; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD) }
    private fun top(v: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(v) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
