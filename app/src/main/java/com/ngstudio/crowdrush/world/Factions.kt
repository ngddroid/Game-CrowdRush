package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.Rgb

/** Silhouette of a faction's towers and keep roof. */
enum class RoofStyle { SPIRE, CRENEL, ICE, ONION, SPIKE, PAGODA, BONE, DISH, NEST, CANDY }

/**
 * Head gear worn by a faction's troops (enemy grunts, armored units and brutes).
 * Rule: no faction wears white/near-white on the head or body — the player's default squad is white.
 */
enum class TroopGear { HORNS, PLUME, HOOD, TURBAN, FLAME_HORNS, KASA, SKULL, VISOR, BANDANA, GUMDROP }

/**
 * A rival army: its citadel (palette + architecture) and its troops (uniform + head gear).
 * Purely visual — every faction fights with the same rules, so balance stays calibrated by the bot tests.
 * Not persisted: the faction of a level is derived from the level number ([Factions.forLevel]).
 */
data class Faction(
    val id: Int,
    val name: String,
    val motto: String,
    // citadel
    val wall: Rgb, val stone: Rgb, val roofColor: Rgb, val dark: Rgb, val glow: Rgb, val accent: Rgb,
    val roof: RoofStyle, val squareTowers: Boolean,
    // troops
    val suit: Rgb, val helmet: Rgb, val pants: Rgb, val skin: Rgb, val eye: Rgb, val gear: TroopGear, val gearColor: Rgb,
    /** HUD / UI colour (ARGB). */
    val ui: Long,
)

object Factions {
    private fun c(v: Long) = Rgb.hex(v)

    /** Append-only order is not required (not saved), but keep ids equal to list indices. */
    val all: List<Faction> = listOf(
        Faction(0, "Grump Legion", "Grumpy, purple and proud",
            wall = c(0x6E4BB0), stone = c(0x52398A), roofColor = c(0x9A3BFF), dark = c(0x2A1F40), glow = c(0xFF4FD8), accent = c(0xFFC93C),
            roof = RoofStyle.SPIRE, squareTowers = false,
            suit = c(0x8B3BFF), helmet = c(0x3E1690), pants = c(0x24123F), skin = c(0x3A2458), eye = c(0xFF4FD8), gear = TroopGear.HORNS, gearColor = c(0xF2B84A),
            ui = 0xFF8B3BFF),
        Faction(1, "Iron Crowns", "Steel walls, red banners",
            wall = c(0x9AA0AE), stone = c(0x6E7482), roofColor = c(0xC8283A), dark = c(0x343844), glow = c(0xFFB347), accent = c(0xFFD166),
            roof = RoofStyle.CRENEL, squareTowers = true,
            suit = c(0xC8283A), helmet = c(0x7A8294), pants = c(0x2A2E3A), skin = c(0xF0C09A), eye = c(0x1B1030), gear = TroopGear.PLUME, gearColor = c(0xFFD166),
            ui = 0xFFE0353F),
        Faction(2, "Frost Clan", "Born in the blizzard",
            wall = c(0xBFE6F8), stone = c(0x86BCE2), roofColor = c(0x2A5FC8), dark = c(0x2C4670), glow = c(0x7CF7FF), accent = c(0xFFFFFF),
            roof = RoofStyle.ICE, squareTowers = false,
            suit = c(0x2456C8), helmet = c(0x173E96), pants = c(0x14244A), skin = c(0xF2D2C0), eye = c(0x10224A), gear = TroopGear.HOOD, gearColor = c(0x4F9BE6),
            ui = 0xFF3D8BFF),
        Faction(3, "Sand Sultans", "Gold, domes and desert steel",
            wall = c(0xE2BC7E), stone = c(0xC49A5A), roofColor = c(0x14A89A), dark = c(0x6A4A2A), glow = c(0xFFD34D), accent = c(0xFFC93C),
            roof = RoofStyle.ONION, squareTowers = false,
            suit = c(0x0F9C90), helmet = c(0xF08A24), pants = c(0x2A3A44), skin = c(0xC8885A), eye = c(0x1B1030), gear = TroopGear.TURBAN, gearColor = c(0xF59A2E),
            ui = 0xFF14B8A8),
        Faction(4, "Ember Horde", "Forged in the volcano",
            wall = c(0x46404A), stone = c(0x2E2A32), roofColor = c(0xE8501C), dark = c(0x1C181E), glow = c(0xFF7A1A), accent = c(0xFFB347),
            roof = RoofStyle.SPIKE, squareTowers = true,
            suit = c(0xE8501C), helmet = c(0x2A2428), pants = c(0x2A1A16), skin = c(0x8A3A22), eye = c(0xFFD34D), gear = TroopGear.FLAME_HORNS, gearColor = c(0xFFB347),
            ui = 0xFFFF6A1F),
        Faction(5, "Jade Dynasty", "Patience of the jade dragon",
            wall = c(0xC83A32), stone = c(0x8E2420), roofColor = c(0x1E9A62), dark = c(0x3A1A16), glow = c(0xFFD34D), accent = c(0xFFC93C),
            roof = RoofStyle.PAGODA, squareTowers = true,
            suit = c(0x1E9A62), helmet = c(0xE8C878), pants = c(0x1E2A24), skin = c(0xF2CBA0), eye = c(0x1B1030), gear = TroopGear.KASA, gearColor = c(0xE8C878),
            ui = 0xFF22B36E),
        Faction(6, "Bone Raiders", "Rattle the bones!",
            wall = c(0xE8DCC0), stone = c(0xB8A888), roofColor = c(0x4A5A2A), dark = c(0x2E2A20), glow = c(0x8CFF4F), accent = c(0xD8C8A0),
            roof = RoofStyle.BONE, squareTowers = false,
            suit = c(0x3E6A22), helmet = c(0xC9B27A), pants = c(0x22261A), skin = c(0xC9B27A), eye = c(0x8CFF4F), gear = TroopGear.SKULL, gearColor = c(0xCDB67E),
            ui = 0xFF6FB83A),
        Faction(7, "Neon Syndicate", "Run the grid",
            wall = c(0x505872), stone = c(0x3A4058), roofColor = c(0xFF3FB8), dark = c(0x22263A), glow = c(0x2EE6FF), accent = c(0x2EE6FF),
            roof = RoofStyle.DISH, squareTowers = true,
            suit = c(0x3A4062), helmet = c(0x1E2236), pants = c(0x181B2A), skin = c(0xD8B8A0), eye = c(0x2EE6FF), gear = TroopGear.VISOR, gearColor = c(0x2EE6FF),
            ui = 0xFF2EC8FF),
        Faction(8, "Pirate Brethren", "Plunder before breakfast",
            wall = c(0x9A6438), stone = c(0x6E4426), roofColor = c(0xD83A2E), dark = c(0x3A2616), glow = c(0xFFC93C), accent = c(0xF2E6C8),
            roof = RoofStyle.NEST, squareTowers = false,
            suit = c(0xD83A2E), helmet = c(0x1E1A24), pants = c(0x2A3444), skin = c(0xE8B088), eye = c(0x1B1030), gear = TroopGear.BANDANA, gearColor = c(0x1E1A24),
            ui = 0xFFE24A36),
        Faction(9, "Candy Kingdom", "Sweet face, sour army",
            wall = c(0xFFB8D8), stone = c(0xF28AB8), roofColor = c(0x6FE0C8), dark = c(0x8A3A60), glow = c(0xFF4FD8), accent = c(0xFFF4E0),
            roof = RoofStyle.CANDY, squareTowers = false,
            suit = c(0xE83E8C), helmet = c(0x6FE0C8), pants = c(0x5A2A48), skin = c(0xC88A5A), eye = c(0x1B1030), gear = TroopGear.GUMDROP, gearColor = c(0x6FE0C8),
            ui = 0xFFFF5FA8),
    )

    fun get(id: Int): Faction = all[id.mod(all.size)]

    /**
     * Two disjoint pools: odd levels fight on even-numbered battlefields and even levels on odd ones
     * ([Worlds.forLevel]), so drawing odd levels from [POOL_ODD] and even levels from [POOL_EVEN]
     * guarantees two neighbouring levels never face the same rival — without any chain through earlier levels.
     */
    private val POOL_ODD = intArrayOf(0, 1, 8, 5, 7)
    private val POOL_EVEN = intArrayOf(2, 4, 3, 9, 6)

    /** Rivals that fit each base battlefield (Themes.all index); all from that battlefield's pool. */
    private val BY_THEME = arrayOf(
        intArrayOf(8, 0, 1),   // Golden Isles   (odd levels)
        intArrayOf(2, 6),      // Frosty Peaks   (even levels)
        intArrayOf(5, 0, 8),   // Jungle Ruins
        intArrayOf(4, 6),      // Lava Forge
        intArrayOf(7, 1, 0),   // Neon City
        intArrayOf(9, 6, 2),   // Mushroom Grove
        intArrayOf(1, 7),      // Steel Factory
        intArrayOf(9, 3, 2),   // Sky Fortress
        intArrayOf(7, 1, 5),   // Moon Base
        intArrayOf(3, 6, 4),   // Pirate Cove
    )

    /** First level at which each faction can appear (new rivals are introduced gradually, all by level 20). */
    private val INTRO_LEVEL = intArrayOf(1, 5, 4, 12, 8, 13, 20, 17, 9, 16)

    /** Deterministic rival for a level: themed to its battlefield, never the same as the previous level. */
    fun forLevel(level: Int): Faction = get(idForLevel(level))

    fun idForLevel(level: Int): Int {
        if (level <= 3) return 0
        val theme = Worlds.forLevel(level) % 10
        val themed = BY_THEME[theme].filter { INTRO_LEVEL[it] <= level }
        val options = themed.ifEmpty { (if (level % 2 == 1) POOL_ODD else POOL_EVEN).filter { INTRO_LEVEL[it] <= level } }
        if (options.isEmpty()) return 0
        return options[mix(level) % options.size]
    }

    /** True on the first level where this faction appears (shows the "new rival" card). */
    fun isIntro(level: Int): Boolean {
        val id = idForLevel(level)
        if (level < INTRO_LEVEL[id]) return false
        for (l in 1 until level) if (idForLevel(l) == id) return false
        return true
    }

    private fun mix(v: Int): Int {
        var x = v.toLong() * 0x9E3779B1L + 0x632BE5ABL
        x = (x xor (x ushr 15)) * 0x2C1B3C6DL
        x = x xor (x ushr 13)
        return ((x xor (x ushr 16)) and 0x7FFFFFFF).toInt()
    }
}
