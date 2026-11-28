package com.turboroll.assist

import android.content.Context
import org.json.JSONArray

/** Locally saved list of heroes that the user explicitly wants the buyer to purchase. */
object TargetHeroStore {
    private const val PREFS = "turboroll_target_buy"
    private const val KEY_TARGETS = "selected_heroes"

    fun selected(context: Context): Set<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TARGETS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            val names = linkedSetOf<String>()
            for (i in 0 until array.length()) {
                val name = array.optString(i).trim()
                if (name.isNotBlank()) names.add(name)
            }
            names
        } catch (_: Exception) { emptySet() }
    }

    fun save(context: Context, names: Set<String>) {
        val array = JSONArray()
        names.sortedBy { it.lowercase() }.forEach { array.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TARGETS, array.toString()).apply()
    }

    fun isSelected(context: Context, name: String): Boolean =
        selected(context).any { it.equals(name, ignoreCase = true) }
}
