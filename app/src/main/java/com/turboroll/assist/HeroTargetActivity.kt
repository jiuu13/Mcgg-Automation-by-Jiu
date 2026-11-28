package com.turboroll.assist

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Multi-select list of shop heroes to buy; only selected names can trigger purchase taps. */
class HeroTargetActivity : Activity() {
    private val bg = Color.rgb(13, 23, 49)
    private val panel = Color.rgb(27, 47, 82)
    private val panel2 = Color.rgb(39, 66, 108)
    private val cyan = Color.rgb(82, 205, 239)
    private val gold = Color.rgb(246, 196, 83)
    private val white = Color.rgb(242, 246, 255)
    private val muted = Color.rgb(181, 202, 227)
    private var selected = mutableSetOf<String>()
    private var selectedCost = 0
    private var query = ""
    private var favoritesOnly = false
    private lateinit var list: LinearLayout
    private lateinit var count: TextView
    private lateinit var search: EditText
    private lateinit var maxRerolls: EditText
    private lateinit var goldStop: EditText
    private lateinit var rerollCost: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selected = TargetHeroStore.selected(this).toMutableSet()
        window.statusBarColor = bg
        window.navigationBarColor = bg
        build()
    }

    private fun build() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(button("‹", cyan) { finish() }.apply { minWidth = dp(44) })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        titles.addView(text("AUTOMATIC BUY TARGETS", 10f, cyan, true))
        titles.addView(text("Choose heroes to buy", 23f, white, true))
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("Save", gold) { saveAndClose() })
        root.addView(header)

        val summary = card()
        count = text("${selected.size} heroes selected", 16f, gold, true)
        summary.addView(count)
        summary.addView(text("The buyer purchases only selected recognized heroes. Board capacity is not used as an app-side stop condition; the live gold threshold stops buying and rerolling.", 12f, muted, false), top(6))
        summary.addView(text("Stop when current gold is at or below", 11f, muted, true), top(12))
        goldStop = EditText(this).apply {
            setText(AppPrefs.goldStopThreshold(this@HeroTargetActivity).toString())
            hint = "0–999 gold"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(white); setHintTextColor(muted); textSize = 14f
            setPadding(dp(12), dp(7), dp(12), dp(7)); background = rounded(panel2, 9)
        }
        summary.addView(goldStop, LinearLayout.LayoutParams(dp(112), dp(42)).apply { topMargin = dp(5) })
        summary.addView(text("0 means continue until the game shows zero gold. The current gold amount is read from the OCR region configured on the main screen.", 11f, muted, false), top(4))
        summary.addView(text("Reroll cost (gold)", 11f, muted, true), top(10))
        rerollCost = EditText(this).apply {
            setText(AppPrefs.rerollCost(this@HeroTargetActivity).toString())
            hint = "1–10"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(white); setHintTextColor(muted); textSize = 14f
            setPadding(dp(12), dp(7), dp(12), dp(7)); background = rounded(panel2, 9)
        }
        summary.addView(rerollCost, LinearLayout.LayoutParams(dp(112), dp(42)).apply { topMargin = dp(5) })
        summary.addView(text("Auto Buy will not reroll if the detected gold is below this amount.", 11f, muted, false), top(4))
        summary.addView(text("Maximum rerolls per Auto Buy run (backup safety limit)", 11f, muted, true), top(12))
        maxRerolls = EditText(this).apply {
            setText(AppPrefs.maxAutoBuyRerolls(this@HeroTargetActivity).toString())
            hint = "1–5000"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(white); setHintTextColor(muted); textSize = 14f
            setPadding(dp(12), dp(7), dp(12), dp(7)); background = rounded(panel2, 9)
        }
        summary.addView(maxRerolls, LinearLayout.LayoutParams(dp(112), dp(42)).apply { topMargin = dp(5) })
        root.addView(summary, top(12))

        search = EditText(this).apply {
            hint = "Search hero name"
            setTextColor(white); setHintTextColor(muted); textSize = 14f
            setSingleLine(true); setPadding(dp(12), dp(8), dp(12), dp(8)); background = rounded(panel2, 10)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { query = s?.toString().orEmpty(); renderList() }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        root.addView(search, top(10))

        val costScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val costs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0,1,2,3,4,5).forEach { cost ->
            val title = if (cost == 0) "All costs" else "$cost gold"
            costs.addView(button(title, if (selectedCost == cost) cyan else panel2) {
                selectedCost = cost; renderList()
            }.apply { setTextColor(if (selectedCost == cost) bg else white) },
                LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(6) })
        }
        costScroll.addView(costs)
        root.addView(costScroll, top(10))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Select All", panel2) { selected.addAll(HeroCatalog.shopHeroes.map { it.name }); renderList() }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) })
        actions.addView(button("Clear All", panel2) { selected.clear(); renderList() }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) })
        actions.addView(button("Favorites", if (favoritesOnly) cyan else panel2) { favoritesOnly = !favoritesOnly; renderList() }, LinearLayout.LayoutParams(0, dp(40), 1f))
        root.addView(actions, top(8))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(16)) }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(text("Recognition quality: saved shop-card image samples improve matching for each selected hero. OCR can also identify readable hero names, but it may not work on every card or screen layout. The loaded Season ${HeroCatalog.season} roster supplies names and costs, not shop artwork.", 11f, muted, false), top(8))
        setContentView(root)
        renderList()
    }

    private fun renderList() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val favorites = FeaturePrefs.favorites(this)
        val savedOrder = FeaturePrefs.heroOrder(this)
        val orderMap = savedOrder.withIndex().associate { it.value.lowercase() to it.index }
        val heroes = HeroCatalog.shopHeroes.filter {
            (!favoritesOnly || favorites.any { name -> name.equals(it.name, true) }) &&
                (selectedCost == 0 || it.cost == selectedCost) &&
                (query.isBlank() || it.name.contains(query, ignoreCase = true) || it.faction.contains(query, ignoreCase = true) || it.role.contains(query, ignoreCase = true))
        }.sortedWith(compareBy<CatalogHero> { orderMap[it.name.lowercase()] ?: Int.MAX_VALUE }.thenBy { it.cost }.thenBy { it.name })
        list.addView(text("${heroes.size} heroes · grid view · selected heroes stay saved between sessions", 11f, muted, true), top(2))
        val grid = android.widget.GridLayout(this).apply { columnCount = 2; useDefaultMargins = false; alignmentMode = android.widget.GridLayout.ALIGN_BOUNDS }
        heroes.forEachIndexed { index, hero ->
            val chosen = selected.any { it.equals(hero.name, true) }
            val favorite = favorites.any { it.equals(hero.name, true) }
            val templateFile = HeroTemplateStore.templateFileForName(this, hero.name)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = rounded(if (chosen) Color.rgb(38, 76, 104) else panel, 11)
            }
            val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val check = CheckBox(this).apply {
                isChecked = chosen
                buttonTintList = android.content.res.ColorStateList.valueOf(if (isChecked) cyan else muted)
                setOnCheckedChangeListener { _, checked -> if (checked) selected.add(hero.name) else selected.removeAll { it.equals(hero.name, true) }; updateCount(); card.background = rounded(if (checked) Color.rgb(38,76,104) else panel, 11) }
            }
            headerRow.addView(check, LinearLayout.LayoutParams(0, dp(32), 1f))
            headerRow.addView(button(if (favorite) "★" else "☆", if (favorite) gold else panel2) { FeaturePrefs.setFavorite(this, hero.name, !favorite); renderList() }.apply { minWidth = dp(36) })
            card.addView(headerRow)
            val portrait = android.widget.ImageView(this).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.rgb(17, 28, 39))
                if (templateFile?.exists() == true) setImageBitmap(android.graphics.BitmapFactory.decodeFile(templateFile.absolutePath))
                else setImageResource(android.R.drawable.ic_menu_gallery)
            }
            card.addView(portrait, LinearLayout.LayoutParams(dp(82), dp(76)).apply { topMargin = dp(4) })
            card.addView(text(hero.name, 13f, white, true).apply { gravity = Gravity.CENTER; maxLines = 2 }, top(5))
            val orderControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            orderControls.addView(button("↑", panel2) { moveHero(hero.name, -1) }.apply { minWidth = dp(42) })
            orderControls.addView(button("↓", panel2) { moveHero(hero.name, 1) }.apply { minWidth = dp(42) })
            card.addView(orderControls, top(3))
            card.setOnClickListener { check.isChecked = !check.isChecked }
            val params = android.widget.GridLayout.LayoutParams().apply {
                width = 0; height = dp(230); columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                setMargins(dp(3), dp(4), dp(3), dp(4))
            }
            grid.addView(card, params)
        }
        list.addView(grid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        updateCount()
    }

    private fun moveHero(name: String, delta: Int) {
        val names = FeaturePrefs.heroOrder(this).ifEmpty { HeroCatalog.shopHeroes.map { it.name } }.toMutableList()
        val index = names.indexOfFirst { it.equals(name, true) }.let { if (it >= 0) it else names.size }
        if (index !in names.indices) return
        val target = (index + delta).coerceIn(0, names.lastIndex)
        if (target == index) return
        val item = names.removeAt(index); names.add(target, item)
        FeaturePrefs.setHeroOrder(this, names); renderList()
    }

    private fun selectVisible(checked: Boolean) {
        val visible = HeroCatalog.shopHeroes.filter {
            (!favoritesOnly || FeaturePrefs.favorites(this).any { name -> name.equals(it.name, true) }) &&
                (selectedCost == 0 || it.cost == selectedCost) &&
                (query.isBlank() || it.name.contains(query, true) || it.faction.contains(query, true) || it.role.contains(query, true))
        }
        if (checked) selected.addAll(visible.map { it.name })
        else selected.removeAll(visible.map { it.name }.toSet())
        renderList()
    }

    private fun updateCount() {
        if (::count.isInitialized) count.text = "${selected.size} heroes selected"
    }

    private fun saveAndClose() {
        saveSettings()
        Toast.makeText(this, "${selected.size} target heroes saved", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun saveSettings() {
        TargetHeroStore.save(this, selected)
        maxRerolls.text.toString().toIntOrNull()?.let { AppPrefs.setMaxAutoBuyRerolls(this, it) }
        goldStop.text.toString().toIntOrNull()?.let { AppPrefs.setGoldStopThreshold(this, it) }
        rerollCost.text.toString().toIntOrNull()?.let { AppPrefs.setRerollCost(this, it) }
    }

    override fun onPause() {
        saveSettings()
        ProfileStore.saveActive(this)
        super.onPause()
    }

    private fun card() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = rounded(panel, 13) }
    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun button(caption: String, color: Int, action: () -> Unit) = Button(this).apply {
        text = caption; isAllCaps = false; textSize = 12f; setTextColor(if (color == cyan || color == gold) bg else white)
        background = rounded(color, 9); setPadding(dp(8), dp(4), dp(8), dp(4)); setOnClickListener { action() }
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun top(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
