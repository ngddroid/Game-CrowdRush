package com.ngstudio.crowdrush.data

import android.content.Context
import android.util.Log
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.Upgrade
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class QuestState(val id: Int, val target: Int, val progress: Int, val claimed: Boolean)

data class Settings(
    val music: Boolean = true,
    val sfx: Boolean = true,
    val haptics: Boolean = true,
    val quality: Int = 0,          // 0 auto, 1 low, 2 high, 3 ultra (Godot: real-time shadows)
    val sensitivity: Float = 1f,
    /** Render engine: 0 = Godot (high quality, default), 1 = Classic GLES renderer. */
    val engine: Int = 0,
    /** Local reminders and push notifications. */
    val notifications: Boolean = true,
)

data class Stats(
    val pops: Long = 0, val grumps: Long = 0, val hoops: Long = 0, val wins: Int = 0, val bosses: Int = 0,
    val coinsEarned: Long = 0, val coinsSpent: Long = 0, val heroes: Int = 0, val perfect: Int = 0, val forts: Int = 0, val plays: Int = 0,
)

/** The whole player profile. Immutable; replaced on every change. */
data class Profile(
    val onboarded: Boolean = false,
    val maxUnlocked: Int = 1,
    val adUnlocked: Set<Int> = emptySet(),
    val stars: ByteArray = ByteArray(Balance.MAX_LEVEL + 1),
    val coins: Long = 150,
    val gems: Int = 10,
    val upgrades: IntArray = IntArray(Upgrade.entries.size),
    val heroLevels: IntArray = intArrayOf(0, -1, -1, -1, -1, -1, -1, -1),
    val hero: Int = 0,
    val cannon: Int = 0,
    val ownedCannons: Set<Int> = setOf(0),
    /** Stock of each [com.ngstudio.crowdrush.sim.PowerUp]. New players get two of each. */
    val powerStock: IntArray = intArrayOf(2, 2, 2, 2),
    val ownedBlasters: Set<Int> = setOf(0),
    val ownedJellies: Set<Int> = setOf(0),
    val ownedTrails: Set<Int> = setOf(0),
    val ownedThemes: Set<Int> = setOf(0),
    val blaster: Int = 0,
    val jelly: Int = 0,
    val trail: Int = 0,
    val theme: Int = -1,
    val dailyDay: Int = 0,
    val dailyLast: Long = -1,
    val spinLast: Long = -1,
    val questDay: Long = -1,
    val quests: List<QuestState> = emptyList(),
    val achievementsClaimed: Set<String> = emptySet(),
    val starChests: Int = 0,
    val lossLevel: Int = 0,
    val lossCount: Int = 0,
    val stats: Stats = Stats(),
    val settings: Settings = Settings(),
) {
    val totalStars: Int get() { var s = 0; for (b in stars) s += b; return s }
    fun starsOf(level: Int): Int = if (level in 1..Balance.MAX_LEVEL) stars[level].toInt() else 0
    fun isUnlocked(level: Int) = level <= maxUnlocked || level in adUnlocked
    fun upgrade(u: Upgrade) = upgrades[u.ordinal]

    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

/** Profile repository: in-memory StateFlow + crash-safe JSON persistence (atomic write with backup). */
class ProfileStore(context: Context) {
    private val file = File(context.filesDir, "profile.json")
    private val backup = File(context.filesDir, "profile.bak")
    private val io = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Profile> = _state
    val value: Profile get() = _state.value

    @Synchronized
    fun update(save: Boolean = true, block: (Profile) -> Profile) {
        val next = block(_state.value)
        _state.value = next
        if (save) persist(next)
    }

    private fun persist(p: Profile) {
        val json = toJson(p).toString()
        io.execute {
            try {
                val tmp = File(file.parentFile, "profile.tmp")
                tmp.writeText(json)
                if (file.exists()) file.copyTo(backup, overwrite = true)
                if (!tmp.renameTo(file)) { file.writeText(json); tmp.delete() }
            } catch (e: Exception) {
                Log.e("ProfileStore", "save failed", e)
            }
        }
    }

    private fun load(): Profile {
        for (f in listOf(file, backup)) {
            try {
                if (f.exists()) return fromJson(JSONObject(f.readText()))
            } catch (e: Exception) {
                Log.e("ProfileStore", "load failed for ${f.name}", e)
            }
        }
        return Profile()
    }

    fun reset() = update { Profile(onboarded = true, settings = it.settings) }

    /** Blocks (up to [timeoutMs]) until pending saves are written. Used before the process exits. */
    fun flush(timeoutMs: Long = 1500) {
        try { io.submit { }.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: Exception) { }
    }

    companion object {
        private fun ints(a: IntArray) = JSONArray().also { j -> a.forEach { j.put(it) } }
        private fun set(s: Set<Int>) = JSONArray().also { j -> s.forEach { j.put(it) } }
        private fun intsOf(j: JSONArray?, def: IntArray): IntArray {
            if (j == null) return def
            val out = def.copyOf()
            for (i in 0 until minOf(j.length(), out.size)) out[i] = j.optInt(i, out[i])
            return out
        }
        private fun setOf(j: JSONArray?, def: Set<Int>): Set<Int> {
            if (j == null) return def
            val s = HashSet<Int>()
            for (i in 0 until j.length()) s.add(j.getInt(i))
            return s
        }

        fun toJson(p: Profile): JSONObject = JSONObject().apply {
            put("v", 1)
            put("onboarded", p.onboarded); put("maxUnlocked", p.maxUnlocked); put("adUnlocked", set(p.adUnlocked))
            val sb = StringBuilder(p.stars.size)
            for (b in p.stars) sb.append(('0' + b.toInt()))
            put("stars", sb.toString())
            put("coins", p.coins); put("gems", p.gems)
            put("upgrades", ints(p.upgrades)); put("heroLevels", ints(p.heroLevels)); put("hero", p.hero)
            put("ownedBlasters", set(p.ownedBlasters)); put("ownedJellies", set(p.ownedJellies)); put("ownedTrails", set(p.ownedTrails)); put("ownedThemes", set(p.ownedThemes))
            put("cannon", p.cannon); put("ownedCannons", set(p.ownedCannons)); put("powerStock", ints(p.powerStock))
            put("blaster", p.blaster); put("jelly", p.jelly); put("trail", p.trail); put("theme", p.theme)
            put("dailyDay", p.dailyDay); put("dailyLast", p.dailyLast); put("spinLast", p.spinLast); put("questDay", p.questDay)
            put("quests", JSONArray().also { j -> p.quests.forEach { q -> j.put(JSONObject().put("id", q.id).put("t", q.target).put("p", q.progress).put("c", q.claimed)) } })
            put("ach", JSONArray().also { j -> p.achievementsClaimed.forEach { j.put(it) } })
            put("starChests", p.starChests); put("lossLevel", p.lossLevel); put("lossCount", p.lossCount)
            val s = p.stats
            put("stats", JSONObject().put("pops", s.pops).put("grumps", s.grumps).put("hoops", s.hoops).put("wins", s.wins).put("bosses", s.bosses)
                .put("earned", s.coinsEarned).put("spent", s.coinsSpent).put("heroes", s.heroes).put("perfect", s.perfect).put("forts", s.forts).put("plays", s.plays))
            val st = p.settings
            put("settings", JSONObject().put("music", st.music).put("sfx", st.sfx).put("haptics", st.haptics).put("quality", st.quality).put("sens", st.sensitivity.toDouble()).put("engine", st.engine).put("notif", st.notifications))
        }

        fun fromJson(o: JSONObject): Profile {
            val d = Profile()
            val starsStr = o.optString("stars", "")
            val stars = ByteArray(Balance.MAX_LEVEL + 1)
            for (i in 0 until minOf(starsStr.length, stars.size)) stars[i] = (starsStr[i] - '0').coerceIn(0, 3).toByte()
            val quests = ArrayList<QuestState>()
            o.optJSONArray("quests")?.let { j -> for (i in 0 until j.length()) { val q = j.getJSONObject(i); quests.add(QuestState(q.getInt("id"), q.getInt("t"), q.getInt("p"), q.getBoolean("c"))) } }
            val ach = HashSet<String>()
            o.optJSONArray("ach")?.let { j -> for (i in 0 until j.length()) ach.add(j.getString(i)) }
            val s = o.optJSONObject("stats") ?: JSONObject()
            val st = o.optJSONObject("settings") ?: JSONObject()
            return Profile(
                onboarded = o.optBoolean("onboarded", false),
                maxUnlocked = o.optInt("maxUnlocked", 1).coerceIn(1, Balance.MAX_LEVEL),
                adUnlocked = setOf(o.optJSONArray("adUnlocked"), emptySet()),
                stars = stars,
                coins = o.optLong("coins", d.coins), gems = o.optInt("gems", d.gems),
                upgrades = intsOf(o.optJSONArray("upgrades"), d.upgrades),
                heroLevels = intsOf(o.optJSONArray("heroLevels"), d.heroLevels),
                hero = o.optInt("hero", 0),
                cannon = o.optInt("cannon", 0),
                ownedCannons = setOf(o.optJSONArray("ownedCannons"), d.ownedCannons),
                powerStock = intsOf(o.optJSONArray("powerStock"), d.powerStock),
                ownedBlasters = setOf(o.optJSONArray("ownedBlasters"), d.ownedBlasters),
                ownedJellies = setOf(o.optJSONArray("ownedJellies"), d.ownedJellies),
                ownedTrails = setOf(o.optJSONArray("ownedTrails"), d.ownedTrails),
                ownedThemes = setOf(o.optJSONArray("ownedThemes"), d.ownedThemes),
                blaster = o.optInt("blaster", 0), jelly = o.optInt("jelly", 0), trail = o.optInt("trail", 0), theme = o.optInt("theme", -1),
                dailyDay = o.optInt("dailyDay", 0), dailyLast = o.optLong("dailyLast", -1), spinLast = o.optLong("spinLast", -1), questDay = o.optLong("questDay", -1),
                quests = quests, achievementsClaimed = ach,
                starChests = o.optInt("starChests", 0), lossLevel = o.optInt("lossLevel", 0), lossCount = o.optInt("lossCount", 0),
                stats = Stats(s.optLong("pops"), s.optLong("grumps"), s.optLong("hoops"), s.optInt("wins"), s.optInt("bosses"), s.optLong("earned"),
                    s.optLong("spent"), s.optInt("heroes"), s.optInt("perfect"), s.optInt("forts"), s.optInt("plays")),
                settings = Settings(st.optBoolean("music", true), st.optBoolean("sfx", true), st.optBoolean("haptics", true), st.optInt("quality", 0), st.optDouble("sens", 1.0).toFloat(), engine = st.optInt("engine", 0), notifications = st.optBoolean("notif", true)),
            )
        }
    }
}
