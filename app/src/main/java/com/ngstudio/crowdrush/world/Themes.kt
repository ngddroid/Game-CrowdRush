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
     * World variant (0..51): time of day (v % 4: day, golden hour, morning, noon) × colour mood (v / 4, 13 moods).
     * Together with the 10 base themes this gives [Worlds.COUNT] = 520 distinct named worlds.
     *
     * Readability rule (like the genre leaders: bright sun, light sand-coloured play area, saturated units):
     * every variant is a daylight scene and the track stays light and neutral, so troops and enemies always pop.
     * Moods recolour terrain, sky and props; the track only gets a faint tint and is lifted into a bright band.
     */
    fun variant(v: Int): ThemeSpec {
        val vv = v.mod(Worlds.VARIANTS)
        val tod = timeOfDay(vv % 4)
        val mood = Worlds.MOODS[vv / 4]
        val ground = { c: Rgb -> clamp01(c.hueShift(mood.hue).saturate(mood.sat).scale(mood.light)) }
        val track = { c: Rgb -> Readability.track(c.hueShift(mood.hue * 0.25f).saturate(0.65f + 0.2f * mood.sat)) }
        val air = { c: Rgb -> Readability.sky(c.hueShift(mood.skyHue).saturate(0.6f + mood.sat * 0.4f)) }
        return tod.copy(
            name = Worlds.name(id, vv),
            skyTop = air(tod.skyTop), skyBottom = air(tod.skyBottom), fog = air(tod.fog),
            trackA = track(tod.trackA), trackB = track(tod.trackB), trackSide = ground(tod.trackSide), trim = tod.trim.hueShift(mood.hue * 0.6f),
            terrainA = Readability.terrain(ground(tod.terrainA)), terrainB = Readability.terrain(ground(tod.terrainB)),
            liquidA = Readability.terrain(tod.liquidA.hueShift(mood.skyHue)), liquidB = clamp01(tod.liquidB.hueShift(mood.skyHue)),
            uiAccent = accentOf(Worlds.MOODS[vv / 4], uiAccent),
        )
    }

    private fun clamp01(c: Rgb) = Rgb(c.r.coerceIn(0f, 1f), c.g.coerceIn(0f, 1f), c.b.coerceIn(0f, 1f))

    private fun accentOf(m: Worlds.Mood, base: Long): Long {
        if (m.hue == 0f) return base
        val c = Rgb.hex(base and 0xFFFFFF).hueShift(m.hue)
        return 0xFF000000L or ((c.r * 255).toLong() shl 16) or ((c.g * 255).toLong() shl 8) or (c.b * 255).toLong()
    }

    /** All four times of day are bright daylight; they only shift warmth and saturation. */
    private fun timeOfDay(v: Int): ThemeSpec = when (v % 4) {
        1 -> copy( // golden hour: warm, low sun, still bright
            skyTop = skyTop.mix(Rgb.hex(0xFF9A6B), 0.2f), skyBottom = skyBottom.mix(Rgb.hex(0xFFD8A0), 0.3f),
            fog = fog.mix(Rgb.hex(0xFFD8B8), 0.25f), sun = sun.mix(Rgb.hex(0xFFC890), 0.3f),
            ambSky = ambSky.mix(Rgb.hex(0xFFC8A8), 0.15f), rim = rim.mix(Rgb.hex(0xFFD8B0), 0.3f),
        )
        2 -> copy( // fresh morning: cooler, crisp
            skyTop = skyTop.mix(Rgb.hex(0x5AB4FF), 0.25f), skyBottom = skyBottom.mix(Rgb.hex(0xE8F4FF), 0.3f),
            fog = fog.mix(Rgb.hex(0xE8F2FF), 0.25f), sun = sun.mix(Rgb.hex(0xF4F8FF), 0.35f),
            ambSky = ambSky.mix(Rgb.hex(0xD0E6FF), 0.25f), rim = rim.mix(Rgb.hex(0xE0F2FF), 0.3f),
        )
        3 -> copy( // tropical noon: punchier colours, high sun
            skyTop = skyTop.saturate(1.15f), skyBottom = skyBottom.mix(Rgb.WHITE, 0.15f),
            sun = sun.mix(Rgb.hex(0xFFFAEE), 0.4f), ambSky = ambSky.mix(Rgb.WHITE, 0.1f),
        )
        else -> this
    }
}

/** Colour guards that keep the play area readable whatever the mood (see [ThemeSpec.variant]). */
object Readability {
    fun lum(c: Rgb) = 0.299f * c.r + 0.587f * c.g + 0.114f * c.b

    private fun lift(c: Rgb, min: Float, max: Float): Rgb {
        val l = lum(c).coerceAtLeast(0.001f)
        val target = l.coerceIn(min, max)
        if (target == l) return clampRgb(c)
        // scale toward the target; blend toward white when scaling alone would clip
        val k = target / l
        val s = Rgb(c.r * k, c.g * k, c.b * k)
        val over = maxOf(s.r, s.g, s.b) - 1f
        return clampRgb(if (over > 0f) s.mix(Rgb.WHITE, (over / (over + 1f)).coerceIn(0f, 1f)) else s)
    }

    private fun clampRgb(c: Rgb) = Rgb(c.r.coerceIn(0f, 1f), c.g.coerceIn(0f, 1f), c.b.coerceIn(0f, 1f))

    /**
     * Track: mid-light (luminance 0.50–0.68 before lighting, which brightens it ~25 %) and only mildly saturated, never violet like the enemy troops.
     * Not white either: the player's squad is mostly white and must stand out against the ground.
     */
    fun track(c: Rgb): Rgb {
        var t = lift(c, 0.5f, 0.68f)
        val max = maxOf(t.r, t.g, t.b); val min = minOf(t.r, t.g, t.b)
        val sat = if (max <= 0f) 0f else (max - min) / max
        if (sat > 0.32f) t = t.saturate(0.32f / sat)
        // purple-ish (blue and red both above green) → pull toward neutral so enemies never blend in
        if (t.b > t.g + 0.04f && t.r > t.g + 0.02f) t = t.mix(Rgb(lum(t), lum(t), lum(t)), 0.6f)
        return clampRgb(t)
    }

    /** Terrain and water around the track: never darker than a mid tone. */
    fun terrain(c: Rgb): Rgb = lift(c, 0.34f, 0.9f)

    /** Sky colours: daylight only (no black or night skies). */
    fun sky(c: Rgb): Rgb = lift(c, 0.36f, 0.95f)
}

object Themes {
    private fun c(v: Long) = Rgb.hex(v)

    // Bright daylight battlefields with light, neutral tracks: the gold squad and the enemy colours pop on every map.
    val all: List<ThemeSpec> = listOf(
        // World 1: warm golden-hour island path with a turquoise sea (spec C2)
        ThemeSpec(0, "Golden Isles", c(0x3A86DA), c(0xFFD49A), c(0xF2D8B0), c(0xFFEFD0), c(0xB4D2F4), c(0x8A6E4E), c(0xFFE4B8),
            Pattern.SAND, c(0xF2D394), c(0xDDB06C), c(0xA8743E), c(0xFFC21A),
            Pattern.GRASS, c(0x62C251), c(0x4AA642), Pattern.WATER, c(0x34D8DE), c(0x1290B8),
            PropSet.PIRATE, Ambient.SPARKLES, 0, 0xFFFFC94D, 0, 0),
        ThemeSpec(1, "Frosty Peaks", c(0x4A9BE8), c(0xDCEEFF), c(0xD2E4F4), c(0xFFF8EE), c(0xBCDAFF), c(0x8A9CBA), c(0xE8F6FF),
            Pattern.SNOW, c(0xEAF2FA), c(0xCCDCEC), c(0x7F98B8), c(0x3FC8F0),
            Pattern.SNOW, c(0xF2F7FC), c(0xD4E2EE), Pattern.WATER, c(0x46C2E6), c(0x1C86C0),
            PropSet.FROST, Ambient.SNOW, 1, 0xFF7CD8FF, 30, 2500),
        ThemeSpec(2, "Jungle Ruins", c(0x3FA2DA), c(0xFFE6B4), c(0xE8E2C4), c(0xFFF2D4), c(0xBCDCCA), c(0x7C6C4A), c(0xFFEAB8),
            Pattern.BRICKS, c(0xDECCA2), c(0xC6B286), c(0x8A7450), c(0xE9C46A),
            Pattern.GRASS, c(0x6CC44C), c(0x52A83E), Pattern.WATER, c(0x32C8B6), c(0x14908A),
            PropSet.JUNGLE, Ambient.LEAVES, 2, 0xFF5BE38A, 80, 6000),
        ThemeSpec(3, "Lava Forge", c(0x4C92D2), c(0xFFCC96), c(0xF2D4B6), c(0xFFEACC), c(0xDCC0B0), c(0x7C5C4A), c(0xFFD4A4),
            Pattern.METAL, c(0xCEC2BA), c(0xB4A89E), c(0x6A4A40), c(0xFFB347),
            Pattern.NOISE, c(0xB09080), c(0x947666), Pattern.LAVA, c(0xFFB82E), c(0xE0481C),
            PropSet.LAVA, Ambient.EMBERS, 0, 0xFFFF7A2F, 150, 12000),
        ThemeSpec(4, "Neon City", c(0x5E80F2), c(0xF2CCF8), c(0xE4DAF8), c(0xFFF6FF), c(0xCACCFF), c(0x8C8AB2), c(0xE2F8FF),
            Pattern.TILES, c(0xDADFEA), c(0xC2CADA), c(0x5A6688), c(0x2EE6FF),
            Pattern.TILES, c(0xBEC2E2), c(0xAAAED6), Pattern.WATER, c(0x52ACF2), c(0x2A70DA),
            PropSet.NEON, Ambient.SPARKS, 2, 0xFF2EE6FF, 250, 20000),
        ThemeSpec(5, "Mushroom Grove", c(0x6AAAF2), c(0xFFDCF2), c(0xF2E2F2), c(0xFFF6F8), c(0xDACAF2), c(0x8C7C6C), c(0xFFE2F4),
            Pattern.STRIPES, c(0xEAD6BE), c(0xDAC2A6), c(0x9A7A60), c(0xFFB8E8),
            Pattern.GRASS, c(0x7CCC5C), c(0x60B04A), Pattern.WATER, c(0x5CBAF2), c(0x2C7ACA),
            PropSet.MUSHROOM, Ambient.SPORES, 1, 0xFFE86BFF, 400, 30000),
        ThemeSpec(6, "Steel Factory", c(0x4A92DA), c(0xFFE8C4), c(0xEAE2D4), c(0xFFF6E4), c(0xCCD2DA), c(0x7C766A), c(0xFFEAC4),
            Pattern.METAL, c(0xC8D0DC), c(0xAEB8C8), c(0xE0533F), c(0xFFD166),
            Pattern.TILES, c(0xA0ACBE), c(0x8A96AA), Pattern.STRIPES, c(0x32BC9E), c(0x2090A2),
            PropSet.TOY, Ambient.CONFETTI, 2, 0xFFFFC94D, 600, 42000),
        ThemeSpec(7, "Sky Fortress", c(0x3E8EF2), c(0xFFE6CC), c(0xEAEEF8), c(0xFFF8EC), c(0xD2DEFF), c(0x8E8AAA), c(0xFFEACC),
            Pattern.STRIPES, c(0xECE8F4), c(0xD8D4E6), c(0xE8B04A), c(0xFFE7A8),
            Pattern.NOISE, c(0xF4F6FF), c(0xDCE2F4), Pattern.NOISE, c(0xD2DAF2), c(0xBAC6EA),
            PropSet.CLOUD, Ambient.SPARKLES, 1, 0xFFFFD34D, 850, 60000),
        ThemeSpec(8, "Moon Base", c(0x4A62C8), c(0xB8B4F0), c(0xC4C4EA), c(0xFFFFFF), c(0xC0C8F2), c(0x7680A4), c(0xCCEEFF),
            Pattern.METAL, c(0xD0D4DE), c(0xB6BCCA), c(0x4A5068), c(0x6BF4FF),
            Pattern.NOISE, c(0xBCC0CC), c(0xA2A6B4), Pattern.NOISE, c(0xA8ACBC), c(0x8C90A2),
            PropSet.MOON, Ambient.STARS, 2, 0xFF6BF4FF, 1150, 80000),
        ThemeSpec(9, "Pirate Cove", c(0x3A9CE8), c(0xFFDAAC), c(0xF2E2CA), c(0xFFF2DA), c(0xBCDAF2), c(0x8A765A), c(0xFFE2BC),
            Pattern.BRICKS, c(0xDABA90), c(0xC6A274), c(0x7A5634), c(0xF2C46B),
            Pattern.SAND, c(0xF2D8A2), c(0xDCC08A), Pattern.WATER, c(0x30D4DA), c(0x1088B2),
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

/** 520 named worlds: 10 base battlefields × 4 daylight times × 13 colour moods. Every level picks one at random. */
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
        Mood("Pastel", 0f, 10f, 0.8f, 1.04f),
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
