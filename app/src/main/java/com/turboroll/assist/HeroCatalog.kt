package com.turboroll.assist

/** Season 8 roster transcribed from the user's MCGG_Season_8_Hero_Database.xlsx. */
data class CatalogHero(
    val name: String,
    val cost: Int,
    val faction: String,
    val role: String,
    val secondaryRole: String = "",
    val skill: String = "",
    val damageType: String = "",
    val description: String = "",
    val shopAvailable: Boolean = true
)

object HeroCatalog {
    private val builtIn: List<CatalogHero> = listOf(
        CatalogHero("Angela",1,"Dawnbringer","Scavenger", skill="Love Energy", damageType="Magic", description="Fires energy at the target, dealing magic damage."),
        CatalogHero("Cici",1,"Starbelle","Weapon Master", skill="Yo-Yo Blitz", damageType="Physical", description="Strikes the nearest enemy twice with her yoyo, dealing physical damage per hit."),
        CatalogHero("Grock",1,"Titan","Defender", skill="Power of Nature", damageType="Physical", description="Deals physical damage, stuns for 0.6s, and grants himself a shield. Passive: Grants Hybrid DEF to himself and adjacent left/right allies."),
        CatalogHero("Jawhead",1,"SPECTRE","Bruiser", skill="Ejector", damageType="Physical", description="Enhances next basic attack to deal physical damage and knock the target airborne."),
        CatalogHero("Leo",1,"Frostrider","Swiftblade", skill="Fang Fortress", damageType="Physical", description="Bites the current target for physical damage and gains a 12% Max HP shield for 4s."),
        CatalogHero("Uranus",1,"Mistbender","Dauntless", skill="Ionic Edge", damageType="Magic", description="Releases energy around himself and gains a shield for several seconds."),
        CatalogHero("Vale",1,"Echomancer","Mage", skill="Windblade", damageType="Magic", description="Unleashes two wind blades to the left and right of the target area, dealing magic damage."),
        CatalogHero("Wendy",1,"FAIRY TAIL","Deadeye", skill="Sky Dragon's Roar", damageType="Physical", description="Fires a Wind Blast at the target, dealing physical damage and stunning for 0.5s."),
        CatalogHero("Barbiel",2,"Frostrider","Defender", skill="Quaking Stomp", damageType="Physical", description="Stomps the ground to deal AoE physical damage and stun enemies."),
        CatalogHero("Bruno",2,"Titan","Deadeye", skill="Volley Shot", damageType="Physical", description="Empowers his next basic attack with an energy ball that deals physical damage and slows the target."),
        CatalogHero("Harley",2,"Echomancer","Phasewarper", skill="Poker Trick", damageType="Magic", description="Rapidly throws cards forward, dealing magic damage."),
        CatalogHero("Hylos",2,"Shadeweaver","Defender", skill="Law and Order", damageType="Magic", description="Deals magic damage to the target and grants himself a shield."),
        CatalogHero("Juvia",2,"FAIRY TAIL","Stargazer", skill="Water Nebula", damageType="Magic", description="Summons water streams dealing magic damage and reducing target Attack Speed (with FAIRY TAIL active)."),
        CatalogHero("Lapu-Lapu",2,"Dawnbringer","Dauntless","Weapon Master", "Justice Blades", "Physical", "Throws two boomerangs toward the target, each dealing physical damage."),
        CatalogHero("Masha",2,"Dragonslayer","Bruiser", skill="Wild Power", damageType="Physical", description="Deals physical damage to the current target and adjacent enemies."),
        CatalogHero("Miya",2,"Starbelle","Deadeye", skill="Arrow Eclipse", damageType="Physical", description="Empowers basic attacks to split and hit multiple targets with physical damage."),
        CatalogHero("Selena",2,"Echomancer","Stargazer", skill="Abyssal Devil", damageType="Magic", description="Summons an Abyssal Devil to bite the target for magic damage."),
        CatalogHero("Yi Sun-shin",2,"SPECTRE","Swiftblade", skill="Blood Floods", damageType="Physical", description="Slashes rapidly with his glaive, dealing physical damage."),
        CatalogHero("Zhuxin",2,"Starbelle","Mage", skill="Lantern Flare", damageType="Magic", description="Summons a Spirit Lantern to deal magic damage to enemies."),
        CatalogHero("Aldous",3,"Mistbender","Bruiser", skill="Contract: Soul Steal", damageType="Physical", description="Releases energy to empower his next basic attack with heavy physical damage."),
        CatalogHero("Edith",3,"Starbelle","Defender", skill="Earth Shatter", damageType="Physical", description="Knocks enemies airborne in a wide frontal area and deals physical damage."),
        CatalogHero("Erza",3,"FAIRY TAIL","Weapon Master", skill="Heaven's Wheel Armor", damageType="Physical", description="Briefly becomes untargetable, gaining Physical ATK, Attack Speed, and a shield."),
        CatalogHero("Helcurt",3,"Titan","Scavenger", skill="Deadly Stinger", damageType="Physical", description="Gains +50% Attack Speed and fires five stingers dealing physical damage."),
        CatalogHero("Hilda",3,"SPECTRE","Bruiser", skill="Power of Wildness", damageType="Physical", description="Cleaves the target and surrounding enemies for AoE physical damage."),
        CatalogHero("Irithel",3,"Frostrider","Deadeye", skill="Heavy Crossbow", damageType="Physical", description="Switches to her heavy crossbow to fire explosive physical AoE bolts."),
        CatalogHero("Johnson",3,"Echomancer","Dauntless", skill="Impact Wrench", damageType="Magic", description="Hurls a wrench dealing magic damage and gains a 15% Max HP shield."),
        CatalogHero("Kadita",3,"Shadeweaver","Mage","Phasewarper", "Ocean Ode", "Magic", "Transforms into a mermaid and summons ocean waves that sweep enemies for magic damage."),
        CatalogHero("Karina",3,"Dawnbringer","Swiftblade", skill="Dance of Death", damageType="Magic", description="Slashes surrounding enemies, dealing magic damage."),
        CatalogHero("Kupa",3,"Frostrider","Bruiser", skill="Rending Bite", damageType="Physical", description="Bites the target for physical damage and gains bonus Attack Speed."),
        CatalogHero("Mathilda",3,"SPECTRE","Stargazer", skill="Guiding Wind", damageType="Support", description="Grants bonus Attack Speed to herself and 2 nearby allies for several seconds."),
        CatalogHero("Valir",3,"Dragonslayer","Stargazer", skill="Burst Fireball", damageType="Magic", description="Launches a fireball toward the densest cluster of enemies, dealing AoE magic damage."),
        CatalogHero("Argus",4,"Titan","Weapon Master", skill="Demonic Slash", damageType="Physical", description="Empowers basic attacks and unleashes a double slash dealing physical damage twice."),
        CatalogHero("Atlas",4,"SPECTRE","Defender", skill="Fatal Links", damageType="Magic", description="Leaps and slams the ground, dealing AoE magic damage."),
        CatalogHero("Eudora",4,"Dawnbringer","Stargazer", skill="Thunder's Wrath", damageType="Magic", description="Calls down lightning to deal high single-target/splash magic damage."),
        CatalogHero("Gray",4,"FAIRY TAIL","Swiftblade", skill="Ice-Make: Sword", damageType="Physical", description="Locks onto all targets within attack range and deals AoE physical damage."),
        CatalogHero("Kimmy",4,"Dragonslayer","Deadeye", skill="Traction Pulse", damageType="Magic", description="Fires an explosive energy pulse that deals AoE magic damage."),
        CatalogHero("Leomord",4,"Frostrider","Weapon Master", skill="Phantom Steed", damageType="Physical", description="Swings his sword in a circular arc, dealing physical damage to surrounding enemies."),
        CatalogHero("Ling",4,"Dragonslayer","Swiftblade", skill="Tempest of Blades", damageType="Physical", description="Leaps into the air and lands with a sword shockwave, dealing AoE physical damage."),
        CatalogHero("Lolita",4,"Starbelle","Dauntless", skill="Noumenon Blast", damageType="Physical", description="Charges energy and slams the ground for AoE physical damage and stun."),
        CatalogHero("Lucy",4,"FAIRY TAIL","Mage", skill="Open, Gate of the Golden Bull", damageType="Magic", description="Summons Taurus onto the densest enemy cluster, dealing AoE magic damage."),
        CatalogHero("Pharsa",4,"Titan","Mage", skill="Feathered Air Strike", damageType="Magic", description="Ascends into the air for 4s, firing up to 4 magic damage barrages at the largest enemy cluster."),
        CatalogHero("Sora",4,"Echomancer","Scavenger", skill="Sky Strike", damageType="Physical", description="Leaps into the air and strikes the target area three times."),
        CatalogHero("Yu Zhong",4,"Dawnbringer","Bruiser", skill="Dragon Soul", damageType="Physical", description="Unleashes three Dragon Soul strikes dealing physical damage, with the final hit dealing bonus damage."),
        CatalogHero("Balmond",5,"Titan","Dauntless", skill="Lethal Counter", damageType="Physical", description="Slams his axe forward for AoE physical damage and gains a shield."),
        CatalogHero("Fanny",5,"Starbelle","Swiftblade", skill="Steel Cable", damageType="Physical", description="Fires cables to zip across the board, dealing physical damage to enemies in her path."),
        CatalogHero("Melissa",5,"Shadeweaver","Deadeye", skill="Go Away!", damageType="Physical", description="Summons Muddles to link enemies and transfer physical damage across targets."),
        CatalogHero("Nana",5,"Mistbender","Stargazer", skill="Magic Boomerang", damageType="Magic", description="Hurls a giant boomerang that deals magic damage going out and returning."),
        CatalogHero("Natsu",5,"FAIRY TAIL","Bruiser", skill="Fire Dragon's Roar", damageType="Physical / True", description="Blasts fire forward for physical damage and enters Enhanced Mode (Circle Strike faster + bonus True Damage per Elemental Mark)."),
        CatalogHero("Popol",5,"Frostrider","Phasewarper", skill="Icefield Strike", damageType="Physical", description="Throws 5 spears at the target, dealing physical damage and freezing them for 1s."),
        CatalogHero("Terizla",5,"Dawnbringer","Defender", skill="Penalty Zone", damageType="Physical", description="Leaps to the densest enemy cluster within 3 tiles, dealing AoE physical damage and knocking enemies airborne."),
        CatalogHero("Thamuz",5,"Echomancer","Weapon Master", skill="Cauterant Inferno", damageType="Physical", description="Leaps into the largest enemy cluster/backline to deal heavy AoE damage."),
        CatalogHero("Valentina",5,"SPECTRE","Mage", skill="Arcane Shade", damageType="Magic", description="Dashes to a safe spot, leaves a shadow clone, and fires 6 magic missiles at nearby enemies."),
        CatalogHero("Alpha (Summon)",7,"SPECTRE","Special", skill="Force of Beta", damageType="Physical / True", description="Unlocked and summoned exclusively via 6 SPECTRE synergy once Valentina reaches 2-Star.", shopAvailable=false)
    )

    @Volatile private var remoteOverride: List<CatalogHero>? = null
    @Volatile var season: Int = 8
        private set
    val all: List<CatalogHero> get() = remoteOverride ?: builtIn
    val shopHeroes: List<CatalogHero> get() = all.filter { it.shopAvailable && it.cost in 1..5 }
    fun byName(name: String): CatalogHero? = all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    /** Stable JSON representation used to back up the shipped roster before the first update. */
    fun databaseJson(): String {
        val root = org.json.JSONObject().put("schema", 1).put("season", season)
        val heroes = org.json.JSONArray()
        all.forEach { h -> heroes.put(org.json.JSONObject()
            .put("name", h.name).put("cost", h.cost).put("faction", h.faction)
            .put("role", h.role).put("secondaryRole", h.secondaryRole).put("skill", h.skill)
            .put("damageType", h.damageType).put("description", h.description).put("shopAvailable", h.shopAvailable)) }
        return root.put("heroes", heroes).toString()
    }

    fun setRemoteOverride(raw: String) {
        val root = org.json.JSONObject(raw)
        require(root.optInt("schema", 0) == 1)
        val parsedSeason = root.optInt("season", -1)
        require(parsedSeason in 1..99) { "Invalid or missing season" }
        val array = root.getJSONArray("heroes")
        val parsed = ArrayList<CatalogHero>(array.length())
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val cost = item.getInt("cost")
            val shopAvailable = item.optBoolean("shopAvailable", true)
            require(if (shopAvailable) cost in 1..5 else cost in 1..7)
            parsed.add(CatalogHero(
                name = item.getString("name").trim(),
                cost = cost,
                faction = item.optString("faction", "Unknown"),
                role = item.optString("role", "Unknown"),
                secondaryRole = item.optString("secondaryRole", ""),
                skill = item.optString("skill", ""),
                damageType = item.optString("damageType", ""),
                description = item.optString("description", ""),
                shopAvailable = shopAvailable
            ))
        }
        require(parsed.isNotEmpty() && parsed.map { it.name.lowercase() }.distinct().size == parsed.size)
        remoteOverride = parsed
        season = parsedSeason
    }
}
