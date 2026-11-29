package com.ngstudio.crowdrush.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Particle shapes understood by PART_FS. */
object Shape {
    const val DOT = 0f
    const val DROP = 1f
    const val SPARK = 2f
    const val CONFETTI = 3f
    const val RING = 4f
    const val SMOKE = 5f
    const val COIN = 6f
    const val GLOW = 7f
    const val BAR = 8f
}

/**
 * CPU particle system (struct of arrays). Two output batches: alpha-blended and additive.
 * Also handles one-frame sprites (glows) and ground decals.
 */
class ParticleField(private val cap: Int = 2600) {
    private val x = FloatArray(cap); private val y = FloatArray(cap); private val z = FloatArray(cap)
    private val vx = FloatArray(cap); private val vy = FloatArray(cap); private val vz = FloatArray(cap)
    private val life = FloatArray(cap); private val maxLife = FloatArray(cap)
    private val size0 = FloatArray(cap); private val size1 = FloatArray(cap)
    private val r = FloatArray(cap); private val g = FloatArray(cap); private val b = FloatArray(cap); private val a = FloatArray(cap)
    private val shape = FloatArray(cap); private val rot = FloatArray(cap); private val spin = FloatArray(cap)
    private val grav = FloatArray(cap); private val drag = FloatArray(cap); private val additive = BooleanArray(cap)
    private val stretch = FloatArray(cap)
    var n = 0; private set
    private val rng = java.util.Random(99)

    fun clear() { n = 0 }

    fun rand() = rng.nextFloat()

    fun spawn(
        px: Float, py: Float, pz: Float, pvx: Float, pvy: Float, pvz: Float, lifeS: Float,
        s0: Float, s1: Float, c: Rgb, alpha: Float = 1f, shp: Float = Shape.DOT, gravity: Float = 0f,
        dragK: Float = 0f, add: Boolean = false, spinV: Float = 0f, str: Float = 0f
    ) {
        if (n >= cap) return
        val i = n++
        x[i] = px; y[i] = py; z[i] = pz; vx[i] = pvx; vy[i] = pvy; vz[i] = pvz
        life[i] = lifeS; maxLife[i] = lifeS; size0[i] = s0; size1[i] = s1
        r[i] = c.r; g[i] = c.g; b[i] = c.b; a[i] = alpha; shape[i] = shp
        rot[i] = rng.nextFloat() * 6.28f; spin[i] = spinV; grav[i] = gravity; drag[i] = dragK; additive[i] = add; stretch[i] = str
    }

    /** Burst of particles in a hemisphere. */
    fun burst(px: Float, py: Float, pz: Float, count: Int, speed: Float, lifeS: Float, s0: Float, s1: Float, c: Rgb,
              shp: Float = Shape.DROP, gravity: Float = -9f, add: Boolean = false, up: Float = 0.6f, alpha: Float = 1f, spinV: Float = 0f) {
        for (k in 0 until count) {
            val th = rng.nextFloat() * 2f * PI.toFloat()
            val sp = speed * (0.4f + rng.nextFloat() * 0.8f)
            val upv = speed * (up * (0.5f + rng.nextFloat()))
            spawn(px, py, pz, cos(th) * sp, upv, sin(th) * sp, lifeS * (0.7f + rng.nextFloat() * 0.6f), s0, s1, c, alpha, shp, gravity, 1.2f, add, spinV * (rng.nextFloat() - 0.5f))
        }
    }

    fun update(dt: Float) {
        var i = 0
        while (i < n) {
            life[i] -= dt
            if (life[i] <= 0f) {
                val l = n - 1
                if (i != l) copy(l, i)
                n--
                continue
            }
            vy[i] += grav[i] * dt
            val k = max(0f, 1f - drag[i] * dt)
            vx[i] *= k; vy[i] *= k; vz[i] *= k
            x[i] += vx[i] * dt; y[i] += vy[i] * dt; z[i] += vz[i] * dt
            if (y[i] < 0.03f && grav[i] < 0f) { y[i] = 0.03f; vy[i] = -vy[i] * 0.3f; vx[i] *= 0.6f; vz[i] *= 0.6f }
            rot[i] += spin[i] * dt
            i++
        }
    }

    private fun copy(f: Int, t: Int) {
        x[t] = x[f]; y[t] = y[f]; z[t] = z[f]; vx[t] = vx[f]; vy[t] = vy[f]; vz[t] = vz[f]
        life[t] = life[f]; maxLife[t] = maxLife[f]; size0[t] = size0[f]; size1[t] = size1[f]
        r[t] = r[f]; g[t] = g[f]; b[t] = b[f]; a[t] = a[f]; shape[t] = shape[f]; rot[t] = rot[f]; spin[t] = spin[f]
        grav[t] = grav[f]; drag[t] = drag[f]; additive[t] = additive[f]; stretch[t] = stretch[f]
    }

    /** Writes particles into the two batches (12 floats each: pos+size, colour, params). */
    fun emit(alphaBatch: InstanceBatch, addBatch: InstanceBatch) {
        for (i in 0 until n) {
            val t = 1f - life[i] / maxLife[i]
            val s = size0[i] + (size1[i] - size0[i]) * t
            val fade = if (t > 0.7f) (1f - t) / 0.3f else 1f
            val bt = if (additive[i]) addBatch else alphaBatch
            val o = bt.slot()
            val d = bt.data
            d[o] = x[i]; d[o + 1] = y[i]; d[o + 2] = z[i]; d[o + 3] = s
            d[o + 4] = r[i]; d[o + 5] = g[i]; d[o + 6] = b[i]; d[o + 7] = a[i] * fade
            d[o + 8] = shape[i]; d[o + 9] = rot[i]; d[o + 10] = stretch[i]; d[o + 11] = t
        }
    }

    companion object {
        /** Billboard HP bar [width]×[height] world units, [fill] 0..1, drawn in the alpha batch. */
        fun bar(batch: InstanceBatch, px: Float, py: Float, pz: Float, width: Float, height: Float, fill: Float, c: Rgb, alpha: Float = 1f) {
            val o = batch.slot()
            val d = batch.data
            d[o] = px; d[o + 1] = py; d[o + 2] = pz; d[o + 3] = height * 0.5f
            d[o + 4] = c.r; d[o + 5] = c.g; d[o + 6] = c.b; d[o + 7] = alpha
            d[o + 8] = Shape.BAR; d[o + 9] = (Math.PI / 2).toFloat(); d[o + 10] = width / height - 1f; d[o + 11] = fill.coerceIn(0f, 1f)
        }

        fun sprite(batch: InstanceBatch, px: Float, py: Float, pz: Float, size: Float, c: Rgb, alpha: Float, shp: Float = Shape.GLOW, rotation: Float = 0f) {
            val o = batch.slot()
            val d = batch.data
            d[o] = px; d[o + 1] = py; d[o + 2] = pz; d[o + 3] = size
            d[o + 4] = c.r; d[o + 5] = c.g; d[o + 6] = c.b; d[o + 7] = alpha
            d[o + 8] = shp; d[o + 9] = rotation; d[o + 10] = 0f; d[o + 11] = 0f
        }
    }
}

/** Ground decals: shadows (persistent per frame) and splats (fading over time). */
class DecalField(private val cap: Int = 260) {
    private val x = FloatArray(cap); private val z = FloatArray(cap); private val size = FloatArray(cap)
    private val life = FloatArray(cap); private val maxLife = FloatArray(cap); private val rot = FloatArray(cap)
    private val col = Array(cap) { Rgb.WHITE }; private val seed = FloatArray(cap); private val shape = FloatArray(cap)
    private val grow = FloatArray(cap)
    private var n = 0
    private var next = 0
    private val rng = java.util.Random(5)

    fun clear() { n = 0; next = 0 }

    fun splat(px: Float, pz: Float, s: Float, c: Rgb, lifeS: Float = 2.5f, shp: Float = 1f, growTo: Float = 1f) {
        val i = if (n < cap) n++ else { next = (next + 1) % cap; next }
        x[i] = px; z[i] = pz; size[i] = s; life[i] = lifeS; maxLife[i] = lifeS; rot[i] = rng.nextFloat() * 6.28f
        col[i] = c; seed[i] = rng.nextFloat(); shape[i] = shp; grow[i] = growTo
    }

    fun update(dt: Float) {
        var i = 0
        while (i < n) {
            life[i] -= dt
            if (life[i] <= 0f) {
                val l = n - 1
                if (i != l) { x[i] = x[l]; z[i] = z[l]; size[i] = size[l]; life[i] = life[l]; maxLife[i] = maxLife[l]; rot[i] = rot[l]; col[i] = col[l]; seed[i] = seed[l]; shape[i] = shape[l]; grow[i] = grow[l] }
                n--
                continue
            }
            i++
        }
    }

    fun emit(batch: InstanceBatch) {
        for (i in 0 until n) {
            val t = 1f - life[i] / maxLife[i]
            val a = if (t < 0.6f) 0.85f else 0.85f * (1f - (t - 0.6f) / 0.4f)
            val s = size[i] * (1f + (grow[i] - 1f) * t)
            put(batch, x[i], 0.025f + i * 0.0002f, z[i], rot[i], s, s, shape[i], seed[i], col[i], a)
        }
    }

    companion object {
        /** Flat instance (12 floats): pos(x,y,z,rot) size(sx,sz,shape,seed) colour(rgba). */
        fun put(b: InstanceBatch, px: Float, py: Float, pz: Float, rotation: Float, sx: Float, sz: Float, shp: Float, sd: Float, c: Rgb, alpha: Float) {
            val o = b.slot()
            val d = b.data
            d[o] = px; d[o + 1] = py; d[o + 2] = pz; d[o + 3] = rotation
            d[o + 4] = sx; d[o + 5] = sz; d[o + 6] = shp; d[o + 7] = sd
            d[o + 8] = c.r; d[o + 9] = c.g; d[o + 10] = c.b; d[o + 11] = alpha
        }
    }
}

/** Perspective camera with smoothing and screen shake. */
class Camera {
    companion object {
        const val NEAR = 0.5f
        const val FAR = 220f
    }
    val view = FloatArray(16)
    val proj = FloatArray(16)
    val vp = FloatArray(16)
    var eyeX = 0f; var eyeY = 20f; var eyeZ = 10f
    var tgtX = 0f; var tgtY = 0f; var tgtZ = -12f
    var fov = 48f
    var aspect = 0.45f
    val right = FloatArray(3)
    val up = FloatArray(3)
    /** Eye and target actually used this frame (after screen shake). */
    var viewEyeX = 0f; var viewEyeY = 0f; var viewEyeZ = 0f
    var viewTgtX = 0f; var viewTgtY = 0f; var viewTgtZ = 0f
    private var shake = 0f
    private var shakeT = 0f

    fun addShake(amount: Float) { shake = max(shake, amount) }

    fun update(dt: Float) {
        shakeT += dt * 38f
        shake = max(0f, shake - dt * 2.2f)
        val sx = sin(shakeT) * shake * 0.35f
        val sy = cos(shakeT * 1.3f) * shake * 0.25f
        viewEyeX = eyeX + sx; viewEyeY = eyeY + sy; viewEyeZ = eyeZ
        viewTgtX = tgtX + sx * 0.5f; viewTgtY = tgtY; viewTgtZ = tgtZ
        android.opengl.Matrix.setLookAtM(view, 0, viewEyeX, viewEyeY, viewEyeZ, viewTgtX, viewTgtY, viewTgtZ, 0f, 1f, 0f)
        android.opengl.Matrix.perspectiveM(proj, 0, fov, aspect, NEAR, FAR)
        android.opengl.Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        // camera basis from view matrix rows (column-major storage)
        right[0] = view[0]; right[1] = view[4]; right[2] = view[8]
        up[0] = view[1]; up[1] = view[5]; up[2] = view[9]
    }

    private val pv = FloatArray(4)
    private val pr = FloatArray(4)

    /** Projects a world point to normalised screen coords (0..1, y down). Returns false if behind. */
    fun project(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        val v = pv; v[0] = x; v[1] = y; v[2] = z; v[3] = 1f
        val r = pr
        android.opengl.Matrix.multiplyMV(r, 0, vp, 0, v, 0)
        if (r[3] <= 0f) return false
        out[0] = (r[0] / r[3]) * 0.5f + 0.5f
        out[1] = 1f - ((r[1] / r[3]) * 0.5f + 0.5f)
        return true
    }
}
