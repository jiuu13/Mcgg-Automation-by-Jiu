package com.turboroll.assist

import android.content.Context
import android.content.SharedPreferences

/** Local-only preferences. No account, network, billing, or remote entitlement state. */
object AppPrefs {
    private const val FILE = "turboroll_local_settings"
    private const val AUTO_ROLL = "auto_roll_enabled"
    private const val ROLL_INTERVAL = "roll_interval_ms"
    private const val ARENA_LEVEL = "arena_level"
    private const val AUTO_BUY_MAX_REROLLS = "auto_buy_max_rerolls"
    private const val AUTO_BUY_GOLD_STOP = "auto_buy_gold_stop_threshold"
    private const val AUTO_BUY_REROLL_COST = "auto_buy_reroll_cost"
    private const val SELL_SLOT_POINTS = "sell_slot_points"

    // MCGG battle board: 7 columns × 3 rows. Bench positions are not included.
    const val BOARD_COLUMNS = 7
    const val BOARD_ROWS = 3
    const val BOARD_SLOT_COUNT = BOARD_COLUMNS * BOARD_ROWS
    private const val SELL_MODE = "sell_mode"

    const val ROLL_X = "roll_x_pct"
    const val ROLL_Y = "roll_y_pct"
    const val DEPLOY_FROM_X = "deploy_from_x_pct"
    const val DEPLOY_FROM_Y = "deploy_from_y_pct"
    const val DEPLOY_TO_X = "deploy_to_x_pct"
    const val DEPLOY_TO_Y = "deploy_to_y_pct"
    const val SELL_X = "sell_x_pct"
    const val SELL_Y = "sell_y_pct"
    const val SHOP_CARD_TAP_Y = "shop_card_tap_y_pct"
    const val GOLD_REGION_X = "gold_region_x_pct"
    const val GOLD_REGION_Y = "gold_region_y_pct"
    const val GOLD_REGION_W = "gold_region_w_pct"
    const val GOLD_REGION_H = "gold_region_h_pct"

    const val SELL_MODE_SELECT_THEN_TAP = "select_then_tap"
    const val SELL_MODE_DRAG_TO_ZONE = "drag_to_zone"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun autoRoll(context: Context): Boolean = prefs(context).getBoolean(AUTO_ROLL, false)
    fun setAutoRoll(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(AUTO_ROLL, enabled).apply()
    }

    fun rollInterval(context: Context): Long =
        prefs(context).getInt(ROLL_INTERVAL, 350).toLong().coerceIn(100L, 2000L)

    fun setRollInterval(context: Context, value: Int) {
        prefs(context).edit().putInt(ROLL_INTERVAL, value.coerceIn(100, 2000)).apply()
    }

    fun arenaLevel(context: Context): Int = prefs(context).getInt(ARENA_LEVEL, 3).coerceIn(1, 9)
    fun setArenaLevel(context: Context, value: Int) {
        prefs(context).edit().putInt(ARENA_LEVEL, value.coerceIn(1, 9)).apply()
    }

    // The high backup cap prevents a runaway loop if a gold reading is misconfigured.
    // In normal use the live OCR gold threshold should stop Auto Buy first.
    fun maxAutoBuyRerolls(context: Context): Int =
        prefs(context).getInt(AUTO_BUY_MAX_REROLLS, 50).coerceIn(1, 5000)

    fun setMaxAutoBuyRerolls(context: Context, value: Int) {
        prefs(context).edit().putInt(AUTO_BUY_MAX_REROLLS, value.coerceIn(1, 5000)).apply()
    }

    fun goldStopThreshold(context: Context): Int =
        prefs(context).getInt(AUTO_BUY_GOLD_STOP, 0).coerceIn(0, 999)

    fun setGoldStopThreshold(context: Context, value: Int) {
        prefs(context).edit().putInt(AUTO_BUY_GOLD_STOP, value.coerceIn(0, 999)).apply()
    }

    fun rerollCost(context: Context): Int = prefs(context).getInt(AUTO_BUY_REROLL_COST, 2).coerceIn(1, 10)
    fun setRerollCost(context: Context, value: Int) {
        prefs(context).edit().putInt(AUTO_BUY_REROLL_COST, value.coerceIn(1, 10)).apply()
    }

    fun coordinate(context: Context, key: String): Float = prefs(context).getFloat(key, -1f)
    fun setCoordinate(context: Context, key: String, value: Float) {
        prefs(context).edit().putFloat(key, value).apply()
    }

    fun hasPair(context: Context, xKey: String, yKey: String): Boolean =
        coordinate(context, xKey) in 0f..100f && coordinate(context, yKey) in 0f..100f

    fun hasGoldRegion(context: Context): Boolean {
        val x = coordinate(context, GOLD_REGION_X)
        val y = coordinate(context, GOLD_REGION_Y)
        val w = coordinate(context, GOLD_REGION_W)
        val h = coordinate(context, GOLD_REGION_H)
        return x in 0f..100f && y in 0f..100f && w > 0f && h > 0f &&
            w <= 100f && h <= 100f && x + w <= 100.01f && y + h <= 100.01f
    }

    fun sellMode(context: Context): String =
        prefs(context).getString(SELL_MODE, SELL_MODE_SELECT_THEN_TAP) ?: SELL_MODE_SELECT_THEN_TAP

    fun setSellMode(context: Context, value: String) {
        val safe = if (value == SELL_MODE_DRAG_TO_ZONE) SELL_MODE_DRAG_TO_ZONE else SELL_MODE_SELECT_THEN_TAP
        prefs(context).edit().putString(SELL_MODE, safe).apply()
    }

    fun sellSlotText(context: Context): String = prefs(context).getString(SELL_SLOT_POINTS, "") ?: ""
    fun setSellSlotText(context: Context, value: String) {
        prefs(context).edit().putString(SELL_SLOT_POINTS, value).apply()
    }

    /** Parses one x,y percentage pair per board cell; invalid/empty lines are ignored.
     * Coordinates are stored row-major: top row left-to-right, then the next row.
     * The bench is intentionally excluded from the 7 × 3 board map. */
    fun sellSlotPoints(context: Context): List<Pair<Float, Float>> {
        return sellSlotText(context).lineSequence().mapNotNull { line ->
            val parts = line.trim().split(',', ';', ' ', '\t').filter { it.isNotBlank() }
            if (parts.size < 2) return@mapNotNull null
            val x = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val y = parts[1].toFloatOrNull() ?: return@mapNotNull null
            if (x !in 0f..100f || y !in 0f..100f) null else Pair(x, y)
        }.distinct().toList()
    }
}
