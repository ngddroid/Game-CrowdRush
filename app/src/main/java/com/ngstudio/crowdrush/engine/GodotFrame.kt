package com.ngstudio.crowdrush.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Selects the render backend. [godot] is set once at start-up, before any GPU object is created:
 * true  → frames are recorded for the Godot renderer (godot/render/game.gd), no GL call is made from Kotlin;
 * false → the classic GLES 3 renderer draws directly.
 */
object Gfx {
    @Volatile var godot = false
    val frame = GodotFrame()
}

/**
 * Records one frame for the Godot renderer. Used only on Godot's main-loop thread (the "render thread").
 *
 * Header ([HEADER] floats) — globals read by game.gd `_apply_header`:
 *  1 mode · 2-4 eye · 5-7 target · 8 fov · 9 near · 10 far · 11-13 sun dir · 14-16 sun colour
 *  17-19 sky ambient · 20-22 ground ambient · 23-25 rim · 26-28 fog colour (all sRGB) · 29-31 fog near/far/max
 *  32-34 sky top · 35-37 sky bottom · 38-40 sky glow (sRGB) · 41 stars · 42 time · 43 quality · 44 shadows on
 *  45 command count · 46 blob-shadow multiplier · 47 MSAA on · 48 active · 49 shadow strength · 50-52 text outline
 *
 * Commands ([STRIDE] floats each, after the header): 0 kind · 1 batch id · 2 mesh id · 3 instance count ·
 *  5 data slot · 6.. material (lit: gloss, sss, alpha, edge, no-cull, casts shadow; ground: pattern, colA, colB;
 *  flat/particles: additive).
 *
 * Instanced commands carry their instances in [slotData] as Godot MultiMesh 3D rows:
 * transform (3 rows × 4) + colour (4) + custom (4) = 20 floats per instance.
 */
class GodotFrame {
    var header = FloatArray(HEADER + STRIDE * 96); private set
    var cmdCount = 0; private set
    private var slots = arrayOfNulls<FloatArray>(256)

    // ---- draw state (set by RenderKit)
    @JvmField var kind = K_LIT
    @JvmField var gloss = 0.15f
    @JvmField var sss = 0f
    @JvmField var alpha = 1f
    @JvmField var edge = 0f
    @JvmField var noCull = false
    @JvmField var castShadow = true
    @JvmField var pattern = 0
    @JvmField var colA: Rgb = Rgb.WHITE
    @JvmField var colB: Rgb = Rgb.WHITE
    @JvmField var additive = false

    // ---- frame-wide settings (set by RushEngine)
    @JvmField var quality = 2
    @JvmField var active = true
    @JvmField var shadows = true
    /** Multisample anti-aliasing (costs ~10 fps on Mali-G57 MP1, so only on an explicit High setting). */
    @JvmField var msaa = false

    fun begin(mode: Int) {
        cmdCount = 0
        header[1] = mode.toFloat()
        header[45] = 0f
        // sensible defaults if a scene does not set them
        kind = K_LIT; gloss = 0.15f; sss = 0f; alpha = 1f; edge = 0f; noCull = false; castShadow = true; additive = false
    }

    fun end(): FloatArray {
        val h = header
        h[0] = MAGIC
        h[43] = quality.toFloat()
        h[44] = if (shadows) 1f else 0f
        h[45] = cmdCount.toFloat()
        h[46] = if (shadows) 0.45f else 1f
        h[47] = if (msaa) 1f else 0f
        h[48] = if (active) 1f else 0f
        h[49] = 0.78f
        return h
    }

    fun camera(c: Camera) {
        val h = header
        h[2] = c.viewEyeX; h[3] = c.viewEyeY; h[4] = c.viewEyeZ
        h[5] = c.viewTgtX; h[6] = c.viewTgtY; h[7] = c.viewTgtZ
        h[8] = c.fov; h[9] = Camera.NEAR; h[10] = Camera.FAR
    }

    fun lighting(l: Lighting, time: Float) {
        val h = header
        h[11] = l.sunX; h[12] = l.sunY; h[13] = l.sunZ
        putRaw(14, l.sun); putRaw(17, l.sky); putRaw(20, l.ground); putRaw(23, l.rim); putRaw(26, l.fog)
        h[29] = l.fogNear; h[30] = l.fogFar; h[31] = l.fogMax
        putRaw(32, l.skyTop); putRaw(35, l.skyBottom); putRaw(38, l.glow)
        h[41] = l.stars
        h[42] = time
    }

    fun textOutline(c: Rgb) = putRaw(50, c)

    private fun putRaw(o: Int, c: Rgb) { header[o] = c.r; header[o + 1] = c.g; header[o + 2] = c.b }

    private fun cmd(k: Int, batchId: Int, meshId: Int, count: Int, slot: Int): Int {
        val need = HEADER + (cmdCount + 1) * STRIDE
        if (need > header.size) header = header.copyOf(header.size * 2)
        val o = HEADER + cmdCount * STRIDE
        val h = header
        h[o] = k.toFloat(); h[o + 1] = batchId.toFloat(); h[o + 2] = meshId.toFloat(); h[o + 3] = count.toFloat()
        h[o + 4] = 0f; h[o + 5] = slot.toFloat()
        for (i in 6 until STRIDE) h[o + i] = 0f
        cmdCount++
        return o
    }

    private fun litParams(o: Int) {
        val h = header
        h[o + 6] = gloss; h[o + 7] = sss; h[o + 8] = alpha; h[o + 9] = edge
        h[o + 10] = if (noCull) 1f else 0f; h[o + 11] = if (castShadow && alpha >= 0.999f) 1f else 0f
    }

    /** Pooled instance array for a batch, sized to a power of two instances (stable across frames). */
    private fun slotArray(id: Int, count: Int): FloatArray {
        if (id >= slots.size) slots = slots.copyOf(maxOf(id + 1, slots.size * 2))
        var cap = 16
        while (cap < count) cap = cap shl 1
        val cur = slots[id]
        if (cur != null && cur.size >= cap * INST) return cur
        val a = FloatArray(cap * INST)
        slots[id] = a
        return a
    }

    fun slotData(id: Int): FloatArray = if (id in slots.indices) slots[id] ?: EMPTY else EMPTY

    /** Records an instanced batch with the current draw state. */
    fun recordBatch(b: InstanceBatch) {
        val n = b.count
        if (n == 0) return
        val dst = slotArray(b.id, n)
        val src = b.data
        val k = when (kind) {
            K_FLAT -> { convertFlat(src, n, dst); K_FLAT }
            K_PART -> { convertPart(src, n, dst); K_PART }
            K_TEXT -> { convertText(src, n, dst); K_TEXT }
            else -> { convertLit(src, n, dst); K_LIT }
        }
        val o = cmd(k, b.id, b.mesh.godotId, n, b.id)
        when (k) {
            K_LIT -> litParams(o)
            K_FLAT, K_PART -> header[o + 6] = if (additive) 1f else 0f
            else -> {}
        }
    }

    /** Records a static (non-instanced) mesh: lit scenery or patterned ground, per the current state. */
    fun recordStatic(meshId: Int) {
        if (kind == K_GROUND) {
            val o = cmd(K_GROUND, 0, meshId, 1, 0)
            val h = header
            h[o + 6] = pattern.toFloat()
            h[o + 7] = colA.r; h[o + 8] = colA.g; h[o + 9] = colA.b
            h[o + 10] = colB.r; h[o + 11] = colB.g; h[o + 12] = colB.b
        } else {
            val o = cmd(K_STATIC_LIT, 0, meshId, 1, 0)
            litParams(o)
        }
    }

    companion object {
        const val MAGIC = 7f
        const val HEADER = 64
        const val STRIDE = 16
        const val INST = 20
        const val K_LIT = 1
        const val K_STATIC_LIT = 2
        const val K_GROUND = 3
        const val K_FLAT = 4
        const val K_PART = 5
        const val K_TEXT = 6
        private val EMPTY = FloatArray(0)

        fun lin(c: Float): Float = c * (c * (c * 0.305306011f + 0.682171111f) + 0.012522878f)

        /** LitInstance (pos+scale, quat, scale+flash, tint, anim) → transform + tint + (phase, amp, type+flash, emi). */
        fun convertLit(src: FloatArray, n: Int, dst: FloatArray) {
            var s = 0
            var d = 0
            for (i in 0 until n) {
                val sc = src[s + 3]
                val qx = src[s + 4]; val qy = src[s + 5]; val qz = src[s + 6]; val qw = src[s + 7]
                val sx = src[s + 8] * sc; val sy = src[s + 9] * sc; val sz = src[s + 10] * sc
                val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
                val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
                val wx = qw * qx; val wy = qw * qy; val wz = qw * qz
                dst[d] = (1f - 2f * (yy + zz)) * sx; dst[d + 1] = 2f * (xy - wz) * sy; dst[d + 2] = 2f * (xz + wy) * sz; dst[d + 3] = src[s]
                dst[d + 4] = 2f * (xy + wz) * sx; dst[d + 5] = (1f - 2f * (xx + zz)) * sy; dst[d + 6] = 2f * (yz - wx) * sz; dst[d + 7] = src[s + 1]
                dst[d + 8] = 2f * (xz - wy) * sx; dst[d + 9] = 2f * (yz + wx) * sy; dst[d + 10] = (1f - 2f * (xx + yy)) * sz; dst[d + 11] = src[s + 2]
                dst[d + 12] = src[s + 12]; dst[d + 13] = src[s + 13]; dst[d + 14] = src[s + 14]; dst[d + 15] = src[s + 15]
                val flash = src[s + 11].coerceIn(0f, 0.98f)
                dst[d + 16] = src[s + 16]; dst[d + 17] = src[s + 17]; dst[d + 18] = kotlin.math.floor(src[s + 18]) + flash; dst[d + 19] = src[s + 19]
                s += 20; d += INST
            }
        }

        /** Flat decal (pos+rot, size+shape+seed, rgba) → yaw/size transform + rgba + (shape, seed). */
        fun convertFlat(src: FloatArray, n: Int, dst: FloatArray) {
            var s = 0
            var d = 0
            for (i in 0 until n) {
                val c = kotlin.math.cos(src[s + 3]); val sn = kotlin.math.sin(src[s + 3])
                val sx = src[s + 4]; val sz = src[s + 5]
                dst[d] = c * sx; dst[d + 1] = 0f; dst[d + 2] = -sn * sz; dst[d + 3] = src[s]
                dst[d + 4] = 0f; dst[d + 5] = 1f; dst[d + 6] = 0f; dst[d + 7] = src[s + 1]
                dst[d + 8] = sn * sx; dst[d + 9] = 0f; dst[d + 10] = c * sz; dst[d + 11] = src[s + 2]
                dst[d + 12] = src[s + 8]; dst[d + 13] = src[s + 9]; dst[d + 14] = src[s + 10]; dst[d + 15] = src[s + 11]
                dst[d + 16] = src[s + 6]; dst[d + 17] = src[s + 7]; dst[d + 18] = 0f; dst[d + 19] = 0f
                s += 12; d += INST
            }
        }

        /** Particle (pos+size, rgba, shape/rot/stretch/extra) → translation + size + rgba + params. */
        fun convertPart(src: FloatArray, n: Int, dst: FloatArray) {
            var s = 0
            var d = 0
            for (i in 0 until n) {
                val sz = src[s + 3]
                dst[d] = sz; dst[d + 1] = 0f; dst[d + 2] = 0f; dst[d + 3] = src[s]
                dst[d + 4] = 0f; dst[d + 5] = sz; dst[d + 6] = 0f; dst[d + 7] = src[s + 1]
                dst[d + 8] = 0f; dst[d + 9] = 0f; dst[d + 10] = sz; dst[d + 11] = src[s + 2]
                dst[d + 12] = src[s + 4]; dst[d + 13] = src[s + 5]; dst[d + 14] = src[s + 6]; dst[d + 15] = src[s + 7]
                dst[d + 16] = src[s + 8]; dst[d + 17] = src[s + 9]; dst[d + 18] = src[s + 10]; dst[d + 19] = src[s + 11]
                s += 12; d += INST
            }
        }

        /** Glyph (pos+size, uv, rgba, offset) → raw rows (pos+size, offset) + rgba + uv rect. */
        fun convertText(src: FloatArray, n: Int, dst: FloatArray) {
            var s = 0
            var d = 0
            for (i in 0 until n) {
                dst[d] = src[s]; dst[d + 1] = src[s + 1]; dst[d + 2] = src[s + 2]; dst[d + 3] = src[s + 3]
                dst[d + 4] = src[s + 12]; dst[d + 5] = src[s + 13]; dst[d + 6] = src[s + 14]; dst[d + 7] = src[s + 15]
                dst[d + 8] = 0f; dst[d + 9] = 0f; dst[d + 10] = 1f; dst[d + 11] = 0f
                dst[d + 12] = src[s + 8]; dst[d + 13] = src[s + 9]; dst[d + 14] = src[s + 10]; dst[d + 15] = src[s + 11]
                dst[d + 16] = src[s + 4]; dst[d + 17] = src[s + 5]; dst[d + 18] = src[s + 6]; dst[d + 19] = src[s + 7]
                s += 16; d += INST
            }
        }
    }
}

/**
 * Meshes waiting to be built on the Godot side. Godot pulls new ids each frame, reads the vertex streams
 * (little-endian byte arrays) and then calls [done] so the CPU copy can be dropped.
 */
object GodotMeshes {
    private var nextId = 1
    private val pending = HashMap<Int, MeshData>()
    private val added = ArrayList<Int>()
    private val freed = ArrayList<Int>()

    @Synchronized fun register(d: MeshData): Int {
        val id = nextId++
        pending[id] = d
        added.add(id)
        return id
    }

    @Synchronized fun free(id: Int) {
        if (id <= 0) return
        pending.remove(id)
        added.remove(id)
        freed.add(id)
    }

    @Synchronized fun takeAdded(): IntArray { val a = added.toIntArray(); added.clear(); return a }
    @Synchronized fun takeFreed(): IntArray { val a = freed.toIntArray(); freed.clear(); return a }
    @Synchronized fun info(id: Int): IntArray { val d = pending[id] ?: return intArrayOf(0, 0); return intArrayOf(d.vertexCount, d.indices.size) }
    @Synchronized fun done(id: Int) { pending.remove(id) }

    /** Stream [k]: 0 positions (vec3), 1 normals (vec3), 2 colour + tint mask (vec4), 3 aux (vec2), 4 indices (int32, clockwise). */
    @Synchronized fun stream(id: Int, k: Int): ByteArray {
        val d = pending[id] ?: return ByteArray(0)
        val v = d.vertices
        val n = d.vertexCount
        val st = MeshData.STRIDE
        return when (k) {
            0, 1 -> {
                val b = buf(n * 12)
                val off = if (k == 0) 0 else 3
                for (i in 0 until n) { val o = i * st + off; b.putFloat(v[o]); b.putFloat(v[o + 1]); b.putFloat(v[o + 2]) }
                b.array()
            }
            2 -> {
                val b = buf(n * 16)
                for (i in 0 until n) { val o = i * st + 6; b.putFloat(v[o]); b.putFloat(v[o + 1]); b.putFloat(v[o + 2]); b.putFloat(v[o + 3]) }
                b.array()
            }
            3 -> {
                val b = buf(n * 8)
                for (i in 0 until n) { val o = i * st + 10; b.putFloat(v[o]); b.putFloat(v[o + 1]) }
                b.array()
            }
            else -> {
                // MeshForge winds front faces counter-clockwise (GL); Godot's front faces are clockwise
                val ix = d.indices
                val b = buf(ix.size * 4)
                var t = 0
                while (t + 2 < ix.size) { b.putInt(ix[t]); b.putInt(ix[t + 2]); b.putInt(ix[t + 1]); t += 3 }
                b.array()
            }
        }
    }

    private fun buf(bytes: Int): ByteBuffer = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
}
