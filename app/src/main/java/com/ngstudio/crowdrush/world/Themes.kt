package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.Rgb

/** Ground shader patterns (must match GROUND_FS). */
object Pattern {
    const val NOISE = 0
    const val TILES = 1
    const val SAND = 2
    const val SNOW = 3
    const val BRICKS = 4
    const val METAL = 5
    const val GRASS = 6
    const val WATER = 7
    const val LAVA = 8
    const val STRIPES = 9
    const val NEON = 10
}

enum class PropSet { CANDY, FROST, JUNGLE, LAVA, NEON, MUSHROOM, TOY, CLOUD, MOON, PIRATE }
enum class Ambient { PETALS, SNOW, LEAVES, EMBERS, SPARKS, SPORES, CONFETTI, SPARKLES, STARS, BUBBLES }

/** Full look of an arena theme. */
data class ThemeSpec(
    val id: Int,
    val name: String,
    val skyTop: Rgb,
    val skyBottom: Rgb,
    val fog: Rgb,
    val sun: Rgb,
    val ambSky: Rgb,
    val ambGround: Rgb,
    val rim: Rgb,
    val trackPattern: Int,
    val trackA: Rgb,
    val trackB: Rgb,
    val trackSide: Rgb,
    val trim: Rgb,
    val terrainPattern: Int,
    val terrainA: Rgb,
    val terrainB: Rgb,
    val liquidPattern: Int,
    val liquidA: Rgb,
    val liquidB: Rgb,
    val props: PropSet,
    val ambient: Ambient,
    val musicFamily: Int,
    val uiAccent: Long,
    val starCost: Int,
    val coinCost: Int,
) {
    /**
     * World variant (0..51): time of day (v % 4: day, sunset, midnight, storm) × colour mood (v / 4, 13 moods).
     * Together with the 10 base themes this gives [Worlds.COUNT] = 520 distinct named worlds.
     */
    fun variant(v: Int): ThemeSpec {
        val vv = v.mod(Worlds.VARIANTS)
        val tod = timeOfDay(vv % 4)
        val mood = Worlds.MOODS[vv / 4]
        val ground = { c: Rgb -> c.hueShift(mood.hue).saturate(mood.sat).scale(mood.light).let { Rgb(it.r.coerceIn(0f, 1f), it.g.coerceIn(0f, 1f), it.b.coerceIn(0f, 1f)) } }
        val air = { c: Rgb -> c.hueShift(mood.skyHue).saturate(0.5f + mood.sat * 0.5f) }
        return tod.copy(
            name = Worlds.name(id, vv),
            skyTop = air(tod.skyTop), skyBottom = air(tod.skyBottom), fog = air(tod.fog),
            trackA = ground(tod.trackA), trackB = ground(tod.trackB), trackSide = ground(tod.trackSide), trim = tod.trim.hueShift(mood.hue * 0.6f),
            terrainA = ground(tod.terrainA), terrainB = ground(tod.terrainB),
            liquidA = tod.liquidA.hueShift(mood.skyHue), liquidB = tod.liquidB.hueShift(mood.skyHue),
            uiAccent = accentOf(Worlds.MOODS[vv / 4], uiAccent),
        )
    }

    private fun accentOf(m: Worlds.Mood, base: Long): Long {
        if (m.hue == 0f) return base
        val c = Rgb.hex(base and 0xFFFFFF).hueShift(m.hue)
        return 0xFF000000L or ((c.r * 255).toLong() shl 16) or ((c.g * 255).toLong() shl 8) or (c.b * 255).toLong()
    }

    private fun timeOfDay(v: Int): ThemeSpec = when (v % 4) {
        1 -> copy(
            skyTop = skyTop.mix(Rgb.hex(0xFF8A5B), 0.35f), skyBottom = skyBottom.mix(Rgb.hex(0xFFD28A), 0.4f),
            fog = fog.mix(Rgb.hex(0xFFC9A0), 0.35f), sun = sun.mix(Rgb.hex(0xFFB070), 0.4f),
            ambSky = ambSky.mix(Rgb.hex(0xFFB38A), 0.25f), rim = rim.mix(Rgb.hex(0xFFD0A0), 0.4f),
        )
        2 -> copy(
            skyTop = skyTop.mix(Rgb.hex(0x060818), 0.55f), skyBottom = skyBottom.mix(Rgb.hex(0x3A2E6E), 0.5f),
            fog = fog.mix(Rgb.hex(0x6E5BB8), 0.35f), sun = sun.mix(Rgb.hex(0xB8B0FF), 0.35f).scale(0.92f),
            ambSky = ambSky.mix(Rgb.hex(0x7A6BD8), 0.3f), ambGround = ambGround.scale(0.85f), rim = rim.mix(Rgb.hex(0x9FD8FF), 0.4f),
        )
        3 -> copy(
            skyTop = skyTop.mix(Rgb.hex(0x0E2A2E), 0.4f), skyBottom = skyBottom.mix(Rgb.hex(0x4A8A8A), 0.45f),
            fog = fog.mix(Rgb.hex(0x1E3A3E), 0.4f), sun = sun.mix(Rgb.hex(0xD8F4FF), 0.3f),
            ambSky = ambSky.mix(Rgb.hex(0x6AA8B0), 0.3f), rim = rim.mix(Rgb.hex(0xA8F0FF), 0.4f),
        )
        else -> this
    }
}

object Themes {
    private fun c(v: Long) = Rgb.hex(v)

    // Dusk / night palettes: deep skies and dark tracks so the gold squad and violet enemies pop.
    val all: List<ThemeSpec> = listOf(
        // World 1: warm golden-hour island path with a turquoise sea (spec C2)
        ThemeSpec(0, "Golden Isles", c(0x2E6FC9), c(0xFFC98A), c(0xF2D3A8), c(0xFFEBC8), c(0xA8C8F0), c(0x8A6A4A), c(0xFFE0B0),
            Pattern.SAND, c(0xF0CF8C), c(0xD9A862), c(0xA8743E), c(0xFFC21A),
            Pattern.GRASS, c(0x5DBB4E), c(0x469E3D), Pattern.WATER, c(0x2ED3D9), c(0x0E86B0),
            PropSet.PIRATE, Ambient.SPARKLES, 0, 0xFFFFC94D, 0, 0),
        ThemeSpec(1, "Frosty Peaks", c(0x0B1838), c(0x4A78AE), c(0x24395E), c(0xE6F0FF), c(0x93B4E6), c(0x3A4A6E), c(0xBFE6FF),
            Pattern.SNOW, c(0xB9CBE0), c(0x93A9C6), c(0x2E4466), c(0x7CF7FF),
            Pattern.SNOW, c(0xA9BEDA), c(0x8299BA), Pattern.WATER, c(0x1C4E78), c(0x0B2A48),
            PropSet.FROST, Ambient.SNOW, 1, 0xFF7CD8FF, 30, 2500),
        ThemeSpec(2, "Jungle Ruins", c(0x0B2628), c(0xD69A55), c(0x22403A), c(0xFFE7C0), c(0x86C2A6), c(0x2E3A24), c(0xFFE2A8),
            Pattern.BRICKS, c(0x6A6150), c(0x52493B), c(0x3A3326), c(0xE9C46A),
            Pattern.GRASS, c(0x2C7A3E), c(0x1F5A2E), Pattern.WATER, c(0x147A72), c(0x0A4A47),
            PropSet.JUNGLE, Ambient.LEAVES, 2, 0xFF5BE38A, 80, 6000),
        ThemeSpec(3, "Lava Forge", c(0x1A0C16), c(0xD9572E), c(0x4A1E22), c(0xFFC48A), c(0x7A4A66), c(0x40201A), c(0xFFB070),
            Pattern.METAL, c(0x4A4048), c(0x352D35), c(0x251C24), c(0xFFB347),
            Pattern.NOISE, c(0x3A2630), c(0x22161C), Pattern.LAVA, c(0xFFB02E), c(0xB8240F),
            PropSet.LAVA, Ambient.EMBERS, 0, 0xFFFF7A2F, 150, 12000),
        ThemeSpec(4, "Neon City", c(0x05061A), c(0x2A1A66), c(0x15123A), c(0xD8DCFF), c(0x6A6CD8), c(0x1A1840), c(0x6BF4FF),
            Pattern.NEON, c(0x0F1222), c(0x2EE6FF), c(0x141832), c(0x2EE6FF),
            Pattern.NEON, c(0x0A0C1C), c(0xFF4FD8), Pattern.WATER, c(0x16184A), c(0x2C2C8A),
            PropSet.NEON, Ambient.SPARKS, 2, 0xFF2EE6FF, 250, 20000),
        ThemeSpec(5, "Mushroom Grove", c(0x120C2A), c(0x6A4A8A), c(0x2A2246), c(0xFFE6F2), c(0x9A8AD0), c(0x2E2A3E), c(0xFFC8F0),
            Pattern.STRIPES, c(0x4C4038), c(0x3C322C), c(0x2A221E), c(0xFFD2F4),
            Pattern.GRASS, c(0x2E6A40), c(0x22543A), Pattern.WATER, c(0x24548A), c(0x112E5A),
            PropSet.MUSHROOM, Ambient.SPORES, 1, 0xFFE86BFF, 400, 30000),
        ThemeSpec(6, "Steel Factory", c(0x1A1712), c(0xC9873A), c(0x3A3024), c(0xFFF0D6), c(0xB8A888), c(0x3A3226), c(0xFFE0A8),
            Pattern.METAL, c(0x58627A), c(0x434C62), c(0xE0533F), c(0xFFD166),
            Pattern.TILES, c(0x3A4458), c(0x2A3244), Pattern.STRIPES, c(0x0B6E5A), c(0x0A4E6E),
            PropSet.TOY, Ambient.CONFETTI, 2, 0xFFFFC94D, 600, 42000),
        ThemeSpec(7, "Sky Fortress", c(0x161E4C), c(0xF0A05A), c(0x4A4466), c(0xFFF0D8), c(0xA8AEE0), c(0x4A4060), c(0xFFD8A8),
            Pattern.STRIPES, c(0x3C4262), c(0x4A5276), c(0xE8B04A), c(0xFFE7A8),
            Pattern.NOISE, c(0x5E6890), c(0x46506E), Pattern.NOISE, c(0x6A74A0), c(0x525C88),
            PropSet.CLOUD, Ambient.SPARKLES, 1, 0xFFFFD34D, 850, 60000),
        ThemeSpec(8, "Moon Base", c(0x03050F), c(0x1E2858), c(0x10162E), c(0xE6EEFF), c(0x6070B0), c(0x22263A), c(0x9FD8FF),
            Pattern.METAL, c(0x5E6578), c(0x454C5E), c(0x2E3448), c(0x6BF4FF),
            Pattern.NOISE, c(0x6A6F82), c(0x4A4E60), Pattern.NOISE, c(0x5A5E72), c(0x3E4254),
            PropSet.MOON, Ambient.STARS, 2, 0xFF6BF4FF, 1150, 80000),
        ThemeSpec(9, "Pirate Cove", c(0x081A30), c(0xD9714A), c(0x1E3248), c(0xFFE8C8), c(0x88B0D0), c(0x3A3024), c(0xFFD2A0),
            Pattern.BRICKS, c(0x6B4A30), c(0x55391F), c(0x3A2614), c(0xF2C46B),
            Pattern.SAND, c(0x8A7550), c(0x6E5C3E), Pattern.WATER, c(0x0E5A7A), c(0x07324A),
            PropSet.PIRATE, Ambient.BUBBLES, 0, 0xFF3FD0F0, 1500, 100000),
    )

    /** How strong the night sky starfield is for a theme (dark skies only). */
    fun stars(t: ThemeSpec): Float {
        val top = t.skyTop
        val lum = top.r * 0.3f + top.g * 0.59f + top.b * 0.11f
        return ((0.16f - lum) / 0.1f).coerceIn(0f, 1f)
    }

    fun get(id: Int, variant: Int = 0): ThemeSpec = all[id.mod(all.size)].variant(variant)
}

/** 520 named worlds: 10 base battlefields × 4 times of day × 13 colour moods. Every level picks one at random. */
object Worlds {
    const val VARIANTS = 52
    const val COUNT = 10 * VARIANTS

    class Mood(val word: String, val hue: Float, val skyHue: Float, val sat: Float, val light: Float = 1f)

    val MOODS = listOf(
        Mood("", 0f, 0f, 1f),
        Mood("Amber", 18f, 10f, 1.15f),
        Mood("Jade", 95f, 35f, 1.0f),
        Mood("Crimson", -35f, -20f, 1.15f),
        Mood("Azure", 185f, 20f, 1.0f),
        Mood("Violet", 245f, 30f, 1.05f),
        Mood("Copper", 12f, -10f, 0.9f, 0.95f),
        Mood("Frost", 170f, 0f, 0.6f, 1.05f),
        Mood("Ember", -20f, -35f, 1.25f),
        Mood("Coral", -55f, 15f, 1.1f),
        Mood("Shadow", 0f, 0f, 0.45f, 0.8f),
        Mood("Sunlit", 24f, 25f, 1.08f, 0.97f),
        Mood("Mystic", 280f, 60f, 1.2f),
    )

    private val BASE_WORD = listOf("Golden", "Frosty", "Jungle", "Lava", "Neon", "Mushroom", "Steel", "Sky", "Moon", "Pirate")
    private val NOUNS = listOf(
        listOf("Isles", "Atoll", "Lagoon", "Reef"), listOf("Peaks", "Glacier", "Tundra", "Icefall"),
        listOf("Ruins", "Temple", "Canopy", "Wilds"), listOf("Forge", "Caldera", "Inferno", "Crater"),
        listOf("City", "Grid", "Arcade", "Skyline"), listOf("Grove", "Hollow", "Glade", "Bog"),
        listOf("Factory", "Foundry", "Works", "Yard"), listOf("Fortress", "Citadel", "Heights", "Spire"),
        listOf("Base", "Outpost", "Basin", "Orbit"), listOf("Cove", "Harbor", "Bay", "Wreck"),
    )
    private val TIME = listOf("", "Sunset", "Midnight", "Storm")

    fun name(base: Int, variant: Int): String {
        val b = base.mod(10); val v = variant.mod(VARIANTS)
        val mood = MOODS[v / 4]
        val adj = if (mood.word.isEmpty()) BASE_WORD[b] else mood.word
        return "$adj ${NOUNS[b][v % 4]}"
    }

    fun spec(world: Int): ThemeSpec = Themes.get(world.mod(10), world.mod(COUNT) / 10)

    /** Pseudo-random world for a level (stable on every device); level 1 is always the classic Golden Isles. */
    fun forLevel(level: Int): Int {
        if (level <= 1) return 0
        // odd levels draw from the odd bases and even levels from the even ones, so two neighbouring
        // levels never share a battlefield type, without any chain through earlier levels
        val base = (hash(level) % 5) * 2 + ((level + 1) and 1) // odd levels → even bases (level 1 = base 0)
        val variant = hash(level * 7 + 3) % VARIANTS
        return variant * 10 + base
    }

    private fun hash(level: Int): Int {
        var x = level.toLong() * 0x9E3779B1L + 0x7F4A7C15L
        x = (x xor (x ushr 15)) * 0x2C1B3C6DL
        x = x xor (x ushr 12)
        x = (x xor (x ushr 7)) * 0x297A2D39L
        return ((x xor (x ushr 16)) and 0x7FFFFFFF).toInt() % COUNT
    }
}
