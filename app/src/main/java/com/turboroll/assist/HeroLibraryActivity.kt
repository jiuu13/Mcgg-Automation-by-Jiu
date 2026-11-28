package com.turboroll.assist

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/** Offline hero reference library. Records are user-editable and stored only on-device. */
class HeroLibraryActivity : Activity() {
    private val navy = Color.rgb(16, 29, 65)
    private val panel = Color.rgb(34, 57, 96)
    private val panel2 = Color.rgb(42, 72, 112)
    private val cyan = Color.rgb(76, 203, 239)
    private val gold = Color.rgb(245, 194, 83)
    private val white = Color.rgb(241, 246, 255)
    private val muted = Color.rgb(183, 204, 228)

    private val roles = listOf("Bruiser", "Dauntless", "Deadeye", "Defender", "Mage", "Phasewarper", "Scavenger", "Stargazer", "Swiftblade", "Weapon Master")
    private val factions = listOf("Shadeweaver", "Titan", "Echomancer", "FAIRY TAIL", "SPECTRE", "Frostrider", "Starbelle", "Dragonslayer", "Mistbender", "Dawnbringer")
    private var selectedCost = 0
    private var selectedRole = "All"
    private var selectedFaction = "All"
    private var page = "library"
    private lateinit var content: LinearLayout
    private lateinit var libraryTab: Button
    private lateinit var galleryTab: Button

    data class Hero(
        val id: Long,
        val name: String,
        val cost: Int,
        val role: String,
        val faction: String,
        val owned: Int = -1,
        val total: Int = -1,
        val skill: String = "",
        val description: String = ""
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        seedSeason8Heroes()
        buildScreen()
    }

    private fun seedSeason8Heroes() {
        val prefs = getSharedPreferences("hero_library_local", MODE_PRIVATE)
        val current = loadHeroes().toMutableList()
        HeroCatalog.all.forEach { item ->
            val existingIndex = current.indexOfFirst { it.name.equals(item.name, ignoreCase = true) }
            if (existingIndex < 0) {
                current.add(Hero(
                    item.name.hashCode().toLong(), item.name, item.cost, item.role, item.faction,
                    -1, -1, item.skill, item.description
                ))
            } else {
                val old = current[existingIndex]
                current[existingIndex] = old.copy(
                    cost = item.cost,
                    role = old.role.ifBlank { item.role },
                    faction = old.faction.ifBlank { item.faction },
                    skill = old.skill.ifBlank { item.skill },
                    description = old.description.ifBlank { item.description }
                )
            }
        }
        // Merge rather than replace, preserving locally edited records and the Hilda detail entry.
        saveHeroes(current)
        prefs.edit().putBoolean("season8_catalog_seeded", true).apply()
    }

    private fun buildScreen() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(navy)
            setPadding(dp(16), dp(14), dp(16), dp(18))
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = button("‹", cyan) { finish() }.apply { minWidth = dp(44) }
        heading.addView(back)
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        titleBox.addView(label("HERO DATABASE", 11f, cyan, true))
        titleBox.addView(label("Hero Library", 25f, white, true))
        heading.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("＋ Add Hero", gold) { showHeroEditor(null) })
        outer.addView(heading)

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = rounded(Color.rgb(24, 43, 78), 14)
        }
        libraryTab = button("Hero Library", cyan) { page = "library"; refreshContent() }
        galleryTab = button("Gallery Matrix", panel2) { page = "gallery"; refreshContent() }
        tabs.addView(libraryTab, LinearLayout.LayoutParams(0, dp(44), 1f))
        tabs.addView(galleryTab, LinearLayout.LayoutParams(0, dp(44), 1f))
        val tabParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
        outer.addView(tabs, tabParams)

        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, dp(24)) }
        scroll.addView(content)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
        refreshContent()
    }

    private fun refreshContent() {
        content.removeAllViews()
        libraryTab.background = rounded(if (page == "library") cyan else panel2, 12)
        libraryTab.setTextColor(if (page == "library") navy else white)
        galleryTab.background = rounded(if (page == "gallery") cyan else panel2, 12)
        galleryTab.setTextColor(if (page == "gallery") navy else white)
        if (page == "library") buildLibrary() else buildGallery()
    }

    private fun buildLibrary() {
        content.addView(label("COST", 11f, muted, true))
        val costRow = horizontalChoices(listOf("All", "1", "2", "3", "4", "5")) { value ->
            selectedCost = if (value == "All") 0 else value.toInt(); refreshContent()
        }
        content.addView(costRow, top(7))
        content.addView(label("ROLE", 11f, muted, true), top(16))
        content.addView(horizontalChoices(listOf("All") + roles) { selectedRole = it; refreshContent() }, top(7))
        content.addView(label("FACTION", 11f, muted, true), top(14))
        content.addView(horizontalChoices(listOf("All") + factions) { selectedFaction = it; refreshContent() }, top(7))
        content.addView(label("HEROES", 11f, muted, true), top(18))

        val filtered = loadHeroes().filter {
            (selectedCost == 0 || it.cost == selectedCost) &&
                (selectedRole == "All" || it.role == selectedRole) &&
                (selectedFaction == "All" || it.faction == selectedFaction)
        }
        content.addView(label("${filtered.size} saved ${if (filtered.size == 1) "entry" else "entries"}", 12f, muted, false), top(3))
        if (filtered.isEmpty()) {
            val empty = card().apply { gravity = Gravity.CENTER; setPadding(dp(20), dp(28), dp(20), dp(28)) }
            empty.addView(label("No hero entries for these filters yet.", 15f, white, true))
            empty.addView(label("Add a hero and assign its cost, role, faction and collection count. The library stays on this device.", 12f, muted, false), top(8))
            empty.addView(button("＋ Add Hero", gold) { showHeroEditor(null) }, top(14))
            content.addView(empty, top(10))
        } else {
            filtered.forEach { hero ->
                val item = card().apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val avatar = TextView(this).apply {
                    text = hero.name.take(1).uppercase()
                    textSize = 22f; setTypeface(typeface, Typeface.BOLD); setTextColor(navy); gravity = Gravity.CENTER
                    background = rounded(cyan, 50)
                }
                item.addView(avatar, LinearLayout.LayoutParams(dp(52), dp(52)))
                val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
                info.addView(label(hero.name, 17f, white, true))
                val tags = listOf("${hero.cost}-cost", hero.role, hero.faction).filter { it.isNotBlank() }.joinToString("  ·  ")
                info.addView(label(tags, 12f, muted, false), top(4))
                if (hero.owned >= 0 && hero.total > 0) info.addView(label("${hero.owned}/${hero.total}", 13f, gold, true), top(3))
                item.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
                item.addView(button("Details", cyan) { showHeroDetails(hero) })
                content.addView(item, top(8))
            }
        }
        content.addView(label("Active database: Season ${HeroCatalog.season}. The built-in Season 8 roster comes from your supplied workbook (52 shop heroes plus the Alpha special summon); uploaded shop-card artwork must still be sampled for visual automation.", 11f, muted, false), top(16))
    }

    private fun buildGallery() {
        content.addView(label("ROLE × FACTION MATRIX", 11f, muted, true))
        content.addView(label("This matrix uses only the role and faction labels visible in your screenshots. Entries appear after you assign both tags in Add/Edit Hero.", 12f, muted, false), top(6))
        val heroes = loadHeroes()
        val horizontal = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = true }
        val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(panel, 12); setPadding(dp(8), dp(8), dp(8), dp(8)) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(cell("Role / Faction", dp(112), true))
        factions.forEach { header.addView(cell(it, dp(96), true)) }
        table.addView(header)
        roles.forEach { role ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(cell(role, dp(112), true))
            factions.forEach { faction ->
                val matching = heroes.filter { it.role == role && it.faction == faction }
                row.addView(cell(if (matching.isEmpty()) "·" else matching.joinToString("\n") { it.name }, dp(96), false))
            }
            table.addView(row)
        }
        horizontal.addView(table)
        content.addView(horizontal, top(12))
        content.addView(button("＋ Add / update hero records", gold) { showHeroEditor(null) }, top(14))
    }

    private fun showHeroDetails(hero: Hero) {
        if (hero.name.equals("Hilda", true)) {
            val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(8)) }
            body.addView(label("${hero.name}  ·  ${hero.cost}-cost", 19f, white, true))
            body.addView(label("STAR LEVEL ATTRIBUTES", 11f, cyan, true), top(14))
            addStatRow(body, "HP", "3,295", "5,935", "11,210")
            addStatRow(body, "Physical ATK", "135", "205", "275")
            addStatRow(body, "Magic ATK", "135", "205", "275")
            addStatRow(body, "Attack Speed", "0.65", "0.65", "0.65")
            addStatRow(body, "Attack Range", "1", "1", "1")
            addStatRow(body, "Initial Mana Cap", "30", "30", "30")
            addStatRow(body, "Mana Cap", "50", "50", "50")
            body.addView(label("SKILL · ${hero.skill}", 14f, cyan, true), top(16))
            body.addView(label(hero.description, 13f, white, false), top(6))
            body.addView(label("Skill attributes", 12f, muted, true), top(12))
            addStatRow(body, "Physical Bonus", "285%", "285%", "350%")
            addStatRow(body, "Shield", "10%", "10%", "12%")
            val scroll = ScrollView(this).apply { addView(body) }
            AlertDialog.Builder(this).setTitle("Hero Details").setView(scroll)
                .setPositiveButton("Close", null)
                .setNeutralButton("Edit entry") { _, _ -> showHeroEditor(hero) }
                .show()
        } else {
            AlertDialog.Builder(this).setTitle(hero.name)
                .setMessage("Cost: ${hero.cost}\nRole: ${hero.role.ifBlank { "Not assigned" }}\nFaction: ${hero.faction.ifBlank { "Not assigned" }}\nCollection: ${if (hero.owned >= 0 && hero.total > 0) "${hero.owned}/${hero.total}" else "Not entered"}\n\n${hero.skill}\n${hero.description}")
                .setPositiveButton("Close", null)
                .setNeutralButton("Edit") { _, _ -> showHeroEditor(hero) }
                .show()
        }
    }

    private fun addStatRow(parent: LinearLayout, title: String, one: String, two: String, three: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(label(title, 12f, muted, false), LinearLayout.LayoutParams(0, dp(34), 1.5f))
        listOf(one, two, three).forEach { value -> row.addView(label(value, 12f, white, true), LinearLayout.LayoutParams(0, dp(34), 1f)) }
        parent.addView(row)
    }

    private fun showHeroEditor(existing: Hero?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(8)) }
        val name = edit("Hero name", existing?.name.orEmpty())
        val cost = edit("Cost (1–5)", existing?.cost?.toString().orEmpty(), true)
        val role = edit("Role (use a role from the screenshot)", existing?.role.orEmpty())
        val faction = edit("Faction (use a faction from the screenshot)", existing?.faction.orEmpty())
        val owned = edit("Owned count (optional)", if (existing != null && existing.owned >= 0) existing.owned.toString() else "", true)
        val total = edit("Pool / target count (optional)", if (existing != null && existing.total >= 0) existing.total.toString() else "", true)
        val skill = edit("Skill name (optional)", existing?.skill.orEmpty())
        val description = edit("Skill description (optional)", existing?.description.orEmpty())
        listOf(name, cost, role, faction, owned, total, skill, description).forEach { box.addView(it, top(7)) }
        val scroll = ScrollView(this).apply { addView(box) }
        val dialog = AlertDialog.Builder(this).setTitle(if (existing == null) "Add Hero" else "Edit Hero")
            .setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val heroName = name.text.toString().trim()
                val heroCost = cost.text.toString().toIntOrNull()
                if (heroName.isBlank() || heroCost == null || heroCost !in 1..5) {
                    Toast.makeText(this, "Enter a name and cost from 1 to 5", Toast.LENGTH_SHORT).show(); return@setOnClickListener
                }
                val ownCount = owned.text.toString().toIntOrNull() ?: -1
                val totalCount = total.text.toString().toIntOrNull() ?: -1
                val updated = Hero(existing?.id ?: System.currentTimeMillis(), heroName, heroCost!!,
                    role.text.toString().trim(), faction.text.toString().trim(), ownCount, totalCount,
                    skill.text.toString().trim(), description.text.toString().trim())
                val records = loadHeroes().toMutableList()
                records.removeAll { it.id == updated.id }
                records.add(updated)
                saveHeroes(records)
                dialog.dismiss(); refreshContent()
                Toast.makeText(this, "Hero saved locally", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.show()
    }

    private fun edit(hintText: String, value: String, numeric: Boolean = false) = EditText(this).apply {
        hint = hintText; setText(value); setTextColor(white); setHintTextColor(muted); textSize = 14f
        if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
        setSingleLine(hintText != "Skill description (optional)")
        if (hintText == "Skill description (optional)") { minLines = 3; gravity = Gravity.TOP }
        setPadding(dp(12), dp(8), dp(12), dp(8)); background = rounded(panel2, 9)
    }

    private fun loadHeroes(): List<Hero> {
        val raw = getSharedPreferences("hero_library_local", MODE_PRIVATE).getString("heroes_json", "[]") ?: "[]"
        val array = JSONArray(raw)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            Hero(o.optLong("id"), o.optString("name"), o.optInt("cost"), o.optString("role"), o.optString("faction"),
                o.optInt("owned", -1), o.optInt("total", -1), o.optString("skill"), o.optString("description"))
        }
    }

    private fun saveHeroes(heroes: List<Hero>) {
        val array = JSONArray()
        heroes.forEach { h ->
            array.put(JSONObject().put("id", h.id).put("name", h.name).put("cost", h.cost)
                .put("role", h.role).put("faction", h.faction).put("owned", h.owned).put("total", h.total)
                .put("skill", h.skill).put("description", h.description))
        }
        getSharedPreferences("hero_library_local", MODE_PRIVATE).edit().putString("heroes_json", array.toString()).apply()
    }

    private fun horizontalChoices(values: List<String>, action: (String) -> Unit): HorizontalScrollView {
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        values.forEach { value ->
            val isRoleRow = values.contains(roles.first())
            val isFactionRow = values.contains(factions.first())
            val isSelected = when {
                value == "All" && isRoleRow -> selectedRole == "All"
                value == "All" && isFactionRow -> selectedFaction == "All"
                value == "All" -> selectedCost == 0
                value.toIntOrNull() != null -> selectedCost == value.toInt()
                isRoleRow -> selectedRole == value
                else -> selectedFaction == value
            }
            val chip = button(value, if (isSelected) cyan else panel2) { action(value) }.apply {
                setTextColor(if (isSelected) navy else white); textSize = 12f; minHeight = dp(38); minWidth = dp(48)
            }
            row.addView(chip, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(6) })
        }
        scroll.addView(row)
        return scroll
    }

    private fun cell(textValue: String, width: Int, header: Boolean): TextView = TextView(this).apply {
        text = textValue; width.let { layoutParams = LinearLayout.LayoutParams(it, if (header) dp(54) else dp(48)) }
        gravity = Gravity.CENTER; textSize = if (header) 10f else 11f
        setTextColor(if (header) cyan else white); setTypeface(typeface, if (header) Typeface.BOLD else Typeface.NORMAL)
        background = rounded(if (header) panel2 else Color.rgb(39, 65, 103), 4)
        setPadding(dp(3), dp(3), dp(3), dp(3))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = rounded(panel, 14)
    }
    private fun label(textValue: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = textValue; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun button(caption: String, color: Int, action: () -> Unit) = Button(this).apply {
        text = caption; isAllCaps = false; textSize = 12f; setTextColor(if (color == cyan || color == gold) navy else white)
        background = rounded(color, 10); setPadding(dp(8), dp(4), dp(8), dp(4)); setOnClickListener { action() }
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun top(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
