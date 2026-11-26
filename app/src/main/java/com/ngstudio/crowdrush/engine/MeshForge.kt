package com.ngstudio.crowdrush.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Affine 3x4 transform used while building meshes.
 * Row-major: [m00 m01 m02 tx; m10 m11 m12 ty; m20 m21 m22 tz]
 */
class Xf(
    @JvmField val m: FloatArray = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)
) {
    fun copy() = Xf(m.copyOf())

    fun mul(o: Xf): Xf {
        val r = FloatArray(12)
        for (row in 0 until 3) {
            for (col in 0 until 4) {
                var s = 0f
                for (k in 0 until 3) s += m[row * 4 + k] * o.m[k * 4 + col]
                if (col == 3) s += m[row * 4 + 3]
                r[row * 4 + col] = s
            }
        }
        return Xf(r)
    }

    fun point(x: Float, y: Float, z: Float, out: FloatArray) {
        out[0] = m[0] * x + m[1] * y + m[2] * z + m[3]
        out[1] = m[4] * x + m[5] * y + m[6] * z + m[7]
        out[2] = m[8] * x + m[9] * y + m[10] * z + m[11]
    }

    /** Transforms a normal (uses the inverse-transpose approximation for uniform/axis scales). */
    fun normal(x: Float, y: Float, z: Float, out: FloatArray) {
        // inverse transpose of the 3x3 part
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[4]; val e = m[5]; val f = m[6]
        val g = m[8]; val h = m[9]; val i = m[10]
        val c00 = e * i - f * h; val c01 = -(d * i - f * g); val c02 = d * h - e * g
        val c10 = -(b * i - c * h); val c11 = a * i - c * g; val c12 = -(a * h - b * g)
        val c20 = b * f - c * e; val c21 = -(a * f - c * d); val c22 = a * e - b * d
        var nx = c00 * x + c01 * y + c02 * z
        var ny = c10 * x + c11 * y + c12 * z
        var nz = c20 * x + c21 * y + c22 * z
        val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-8f)
        nx /= l; ny /= l; nz /= l
        out[0] = nx; out[1] = ny; out[2] = nz
    }

    companion object {
        fun identity() = Xf()
        fun t(x: Float, y: Float, z: Float) = Xf(floatArrayOf(1f, 0f, 0f, x, 0f, 1f, 0f, y, 0f, 0f, 1f, z))
        fun s(x: Float, y: Float = x, z: Float = x) = Xf(floatArrayOf(x, 0f, 0f, 0f, 0f, y, 0f, 0f, 0f, 0f, z, 0f))
        fun rx(a: Float): Xf { val c = cos(a); val s = sin(a); return Xf(floatArrayOf(1f, 0f, 0f, 0f, 0f, c, -s, 0f, 0f, s, c, 0f)) }
        fun ry(a: Float): Xf { val c = cos(a); val s = sin(a); return Xf(floatArrayOf(c, 0f, s, 0f, 0f, 1f, 0f, 0f, -s, 0f, c, 0f)) }
        fun rz(a: Float): Xf { val c = cos(a); val s = sin(a); return Xf(floatArrayOf(c, -s, 0f, 0f, s, c, 0f, 0f, 0f, 0f, 1f, 0f)) }
        /** Translate then rotate (Y,X,Z order) then scale: T * Ry * Rx * Rz * S */
        fun trs(tx: Float, ty: Float, tz: Float, rotY: Float = 0f, rotX: Float = 0f, rotZ: Float = 0f, sx: Float = 1f, sy: Float = sx, sz: Float = sx): Xf =
            t(tx, ty, tz).mul(ry(rotY)).mul(rx(rotX)).mul(rz(rotZ)).mul(s(sx, sy, sz))
    }
}

/** Simple colour holder (linear-ish sRGB floats). */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    fun scale(k: Float) = Rgb(r * k, g * k, b * k)
    fun mix(o: Rgb, t: Float) = Rgb(r + (o.r - r) * t, g + (o.g - g) * t, b + (o.b - b) * t)

    /** Rotates the hue by [deg] degrees (YIQ rotation, keeps brightness). */
    fun hueShift(deg: Float): Rgb {
        if (deg == 0f) return this
        val a = Math.toRadians(deg.toDouble())
        val c = kotlin.math.cos(a).toFloat(); val s = kotlin.math.sin(a).toFloat()
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        val i = 0.596f * r - 0.274f * g - 0.322f * b
        val q = 0.211f * r - 0.523f * g + 0.312f * b
        val i2 = i * c - q * s; val q2 = i * s + q * c
        return Rgb((y + 0.956f * i2 + 0.621f * q2).coerceIn(0f, 1f), (y - 0.272f * i2 - 0.647f * q2).coerceIn(0f, 1f), (y - 1.106f * i2 + 1.703f * q2).coerceIn(0f, 1f))
    }

    /** Scales saturation around the luminance (k < 1 greys out, k > 1 punches up). */
    fun saturate(k: Float): Rgb {
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        return Rgb((y + (r - y) * k).coerceIn(0f, 1f), (y + (g - y) * k).coerceIn(0f, 1f), (y + (b - y) * k).coerceIn(0f, 1f))
    }

    companion object {
        fun hex(v: Long): Rgb = Rgb(((v shr 16) and 0xFF) / 255f, ((v shr 8) and 0xFF) / 255f, (v and 0xFF) / 255f)
        val WHITE = Rgb(1f, 1f, 1f)
        val BLACK = Rgb(0f, 0f, 0f)
    }
}

/** CPU-side mesh data. Vertex layout: pos3, nrm3, col4 (rgb + tint mask), aux2 (emissive, sway). */
class MeshData(@JvmField val vertices: FloatArray, @JvmField val indices: IntArray) {
    val vertexCount get() = vertices.size / STRIDE
    val triangleCount get() = indices.size / 3

    companion object {
        const val STRIDE = 12
    }
}

/**
 * Procedural mesh builder ("MeshForge"). Everything visible in the game is built from these primitives
 * at load time, so the APK carries no model files.
 */
class MeshForge {
    private var v = FloatArray(4096)
    private var vn = 0
    private var idx = IntArray(4096)
    private var inN = 0
    private val stack = ArrayList<Xf>().apply { add(Xf.identity()) }
    private val tp = FloatArray(3)
    private val tn = FloatArray(3)

    // Current paint state
    var color: Rgb = Rgb.WHITE
    var tintMask = 0f
    var emissive = 0f
    var sway = 0f

    val vertexCount get() = vn / MeshData.STRIDE

    fun paint(c: Rgb, mask: Float = 0f, emi: Float = 0f): MeshForge { color = c; tintMask = mask; emissive = emi; return this }

    fun push(x: Xf): MeshForge { stack.add(stack.last().mul(x)); return this }
    fun pop(): MeshForge { if (stack.size > 1) stack.removeAt(stack.size - 1); return this }
    inline fun with(x: Xf, block: MeshForge.() -> Unit): MeshForge { push(x); block(); pop(); return this }

    fun vertex(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, c: Rgb = color): Int {
        val top = stack.last()
        top.point(px, py, pz, tp)
        top.normal(nx, ny, nz, tn)
        ensureV(MeshData.STRIDE)
        val o = vn
        v[o] = tp[0]; v[o + 1] = tp[1]; v[o + 2] = tp[2]
        v[o + 3] = tn[0]; v[o + 4] = tn[1]; v[o + 5] = tn[2]
        v[o + 6] = c.r; v[o + 7] = c.g; v[o + 8] = c.b; v[o + 9] = tintMask
        v[o + 10] = emissive; v[o + 11] = sway
        vn += MeshData.STRIDE
        return o / MeshData.STRIDE
    }

    fun tri(a: Int, b: Int, c: Int) {
        ensureI(3)
        idx[inN] = a; idx[inN + 1] = b; idx[inN + 2] = c
        inN += 3
    }

    fun quad(a: Int, b: Int, c: Int, d: Int) { tri(a, b, c); tri(a, c, d) }

    private fun ensureV(n: Int) { if (vn + n > v.size) v = v.copyOf(max(v.size * 2, vn + n)) }
    private fun ensureI(n: Int) { if (inN + n > idx.size) idx = idx.copyOf(max(idx.size * 2, inN + n)) }

    fun build(): MeshData = MeshData(v.copyOf(vn), idx.copyOf(inN))

    fun append(other: MeshData, xf: Xf = Xf.identity()) {
        val base = vertexCount
        val s = MeshData.STRIDE
        val n = other.vertexCount
        push(xf)
        val top = stack.last()
        for (i in 0 until n) {
            val o = i * s
            top.point(other.vertices[o], other.vertices[o + 1], other.vertices[o + 2], tp)
            top.normal(other.vertices[o + 3], other.vertices[o + 4], other.vertices[o + 5], tn)
            ensureV(s)
            val w = vn
            v[w] = tp[0]; v[w + 1] = tp[1]; v[w + 2] = tp[2]
            v[w + 3] = tn[0]; v[w + 4] = tn[1]; v[w + 5] = tn[2]
            for (k in 6 until s) v[w + k] = other.vertices[o + k]
            vn += s
        }
        pop()
        ensureI(other.indices.size)
        for (k in other.indices.indices) idx[inN + k] = other.indices[k] + base
        inN += other.indices.size
    }

    // ---------------------------------------------------------------- primitives

    /** Ellipsoid centred at (cx,cy,cz). */
    fun ellipsoid(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, segU: Int = 16, segV: Int = 10,
                  vMin: Float = 0f, vMax: Float = 1f) {
        val base = vertexCount
        for (j in 0..segV) {
            val tv = vMin + (vMax - vMin) * j / segV
            val phi = (tv * PI).toFloat() // 0 top .. PI bottom
            val sy = cos(phi); val sr = sin(phi)
            for (i in 0..segU) {
                val th = (i.toFloat() / segU * 2f * PI).toFloat()
                val dx = sr * cos(th); val dz = sr * sin(th)
                val px = dx * rx; val py = sy * ry; val pz = dz * rz
                vertex(cx + px, cy + py, cz + pz, px / (rx * rx), py / (ry * ry), pz / (rz * rz))
            }
        }
        val row = segU + 1
        for (j in 0 until segV) for (i in 0 until segU) {
            val a = base + j * row + i
            val b = a + row
            quad(a, a + 1, b + 1, b)
        }
    }

    fun sphere(cx: Float, cy: Float, cz: Float, r: Float, segU: Int = 14, segV: Int = 9) = ellipsoid(cx, cy, cz, r, r, r, segU, segV)

    /**
     * Lathe: revolves a profile of (radius, y) points around the Y axis. Profile must go from bottom to top.
     * Normals are computed from the profile tangents so curved silhouettes stay smooth.
     */
    fun lathe(profile: FloatArray, seg: Int = 18, capBottom: Boolean = false, capTop: Boolean = false, rz: Float = 1f) {
        val n = profile.size / 2
        val base = vertexCount
        for (k in 0 until n) {
            val r = profile[k * 2]; val y = profile[k * 2 + 1]
            val kp = max(0, k - 1); val kn = min(n - 1, k + 1)
            val dr = profile[kn * 2] - profile[kp * 2]
            val dy = profile[kn * 2 + 1] - profile[kp * 2 + 1]
            // outward normal of the profile curve (perpendicular to tangent)
            var nr = dy; var ny = -dr
            val l = sqrt(nr * nr + ny * ny).coerceAtLeast(1e-6f)
            nr /= l; ny /= l
            for (i in 0..seg) {
                val th = (i.toFloat() / seg * 2f * PI).toFloat()
                val c = cos(th); val s = sin(th)
                vertex(r * c, y, r * s * rz, nr * c, ny, nr * s / rz)
            }
        }
        val row = seg + 1
        for (k in 0 until n - 1) for (i in 0 until seg) {
            val a = base + k * row + i
            val b = a + row
            quad(a, b, b + 1, a + 1)
        }
        if (capBottom) disc(profile[0], profile[1], seg, down = true, rz = rz)
        if (capTop) disc(profile[(n - 1) * 2], profile[(n - 1) * 2 + 1], seg, down = false, rz = rz)
    }

    fun disc(r: Float, y: Float, seg: Int, down: Boolean, rz: Float = 1f) {
        val ny = if (down) -1f else 1f
        val c0 = vertex(0f, y, 0f, 0f, ny, 0f)
        val base = vertexCount
        for (i in 0..seg) {
            val th = (i.toFloat() / seg * 2f * PI).toFloat()
            vertex(r * cos(th), y, r * sin(th) * rz, 0f, ny, 0f)
        }
        for (i in 0 until seg) if (down) tri(c0, base + i, base + i + 1) else tri(c0, base + i + 1, base + i)
    }

    fun cylinder(r: Float, y0: Float, y1: Float, seg: Int = 16, caps: Boolean = true) =
        lathe(floatArrayOf(r, y0, r, y1), seg, caps, caps)

    fun cone(r: Float, y0: Float, y1: Float, seg: Int = 16, cap: Boolean = true) {
        lathe(floatArrayOf(r, y0, r * 0.5f, (y0 + y1) * 0.5f, 0.001f, y1), seg, cap, false)
    }

    /**
     * Rounded box centred at origin of the current transform with half extents (hx,hy,hz) and corner radius r.
     * Each face is a grid whose rounding zones are spaced by tan() so the bevel looks circular.
     */
    fun roundedBox(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, r: Float, m: Int = 2) {
        val rr = min(r, min(hx, min(hy, hz)) * 0.999f)
        fun axis(h: Float): FloatArray {
            val out = ArrayList<Float>()
            for (k in 0..m) { // -h .. -(h-r)
                val phi = (PI / 4 * (m - k) / m).toFloat()
                out.add(-(h - rr) - rr * tan(phi))
            }
            for (k in 0..m) {
                val phi = (PI / 4 * k / m).toFloat()
                out.add((h - rr) + rr * tan(phi))
            }
            return out.toFloatArray()
        }
        val ax = axis(hx); val ay = axis(hy); val az = axis(hz)
        // faces: normal axis index, sign
        for (face in 0 until 6) {
            val ni = face / 2
            val sgn = if (face % 2 == 0) 1f else -1f
            val ui = (ni + 1) % 3; val vi = (ni + 2) % 3
            val us = when (ui) { 0 -> ax; 1 -> ay; else -> az }
            val vs = when (vi) { 0 -> ax; 1 -> ay; else -> az }
            val hn = when (ni) { 0 -> hx; 1 -> hy; else -> hz }
            val base = vertexCount
            val p = FloatArray(3)
            for (j in vs.indices) for (i in us.indices) {
                p[ni] = sgn * hn; p[ui] = us[i]; p[vi] = vs[j]
                val ix = p[0].coerceIn(-(hx - rr), hx - rr)
                val iy = p[1].coerceIn(-(hy - rr), hy - rr)
                val iz = p[2].coerceIn(-(hz - rr), hz - rr)
                var dx = p[0] - ix; var dy = p[1] - iy; var dz = p[2] - iz
                val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
                dx /= l; dy /= l; dz /= l
                vertex(cx + ix + dx * rr, cy + iy + dy * rr, cz + iz + dz * rr, dx, dy, dz)
            }
            val row = us.size
            for (j in 0 until vs.size - 1) for (i in 0 until us.size - 1) {
                val a = base + j * row + i
                val b = a + row
                // winding depends on face orientation so normals face outward
                if (sgn > 0) quad(a, a + 1, b + 1, b) else quad(a, b, b + 1, a + 1)
            }
        }
    }

    /** Torus in the XY plane (facing Z), arc from a0 to a1 (radians, 0 = +X, counter-clockwise). */
    fun torus(cx: Float, cy: Float, cz: Float, major: Float, minor: Float, segMajor: Int = 24, segMinor: Int = 10,
              a0: Float = 0f, a1: Float = (2 * PI).toFloat()) {
        val base = vertexCount
        for (i in 0..segMajor) {
            val a = a0 + (a1 - a0) * i / segMajor
            val ca = cos(a); val sa = sin(a)
            for (j in 0..segMinor) {
                val b = (j.toFloat() / segMinor * 2f * PI).toFloat()
                val cb = cos(b); val sb = sin(b)
                val nx = ca * cb; val ny = sa * cb; val nz = sb
                vertex(cx + (major + minor * cb) * ca, cy + (major + minor * cb) * sa, cz + minor * sb, nx, ny, nz)
            }
        }
        val row = segMinor + 1
        for (i in 0 until segMajor) for (j in 0 until segMinor) {
            val a = base + i * row + j
            val b = a + row
            quad(a, b, b + 1, a + 1)
        }
    }

    /** Tube following a polyline (points as x,y,z triples). */
    fun tube(points: FloatArray, radius: Float, seg: Int = 12, capEnds: Boolean = false) {
        val n = points.size / 3
        if (n < 2) return
        val base = vertexCount
        // initial reference vector
        var refX = 0f; var refY = 1f; var refZ = 0f
        for (k in 0 until n) {
            val kp = max(0, k - 1); val kn = min(n - 1, k + 1)
            var tx = points[kn * 3] - points[kp * 3]
            var ty = points[kn * 3 + 1] - points[kp * 3 + 1]
            var tz = points[kn * 3 + 2] - points[kp * 3 + 2]
            val tl = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-6f)
            tx /= tl; ty /= tl; tz /= tl
            // b = t x ref ; n = b x t
            var bx = ty * refZ - tz * refY; var by = tz * refX - tx * refZ; var bz = tx * refY - ty * refX
            var bl = sqrt(bx * bx + by * by + bz * bz)
            if (bl < 1e-4f) { // ref parallel to tangent, pick another
                refX = 1f; refY = 0f; refZ = 0f
                bx = ty * refZ - tz * refY; by = tz * refX - tx * refZ; bz = tx * refY - ty * refX
                bl = sqrt(bx * bx + by * by + bz * bz)
            }
            bx /= bl; by /= bl; bz /= bl
            val nx = by * tz - bz * ty; val ny = bz * tx - bx * tz; val nz = bx * ty - by * tx
            refX = nx; refY = ny; refZ = nz
            for (i in 0..seg) {
                val a = (i.toFloat() / seg * 2f * PI).toFloat()
                val c = cos(a); val s = sin(a)
                val dx = nx * c + bx * s; val dy = ny * c + by * s; val dz = nz * c + bz * s
                vertex(points[k * 3] + dx * radius, points[k * 3 + 1] + dy * radius, points[k * 3 + 2] + dz * radius, dx, dy, dz)
            }
        }
        val row = seg + 1
        for (k in 0 until n - 1) for (i in 0 until seg) {
            val a = base + k * row + i
            val b = a + row
            quad(a, a + 1, b + 1, b)
        }
    }

    /** Faceted rock (flat shaded, noise displaced icosphere). */
    fun rock(cx: Float, cy: Float, cz: Float, r: Float, seed: Int, squashY: Float = 0.75f, rough: Float = 0.28f) {
        val (pos, faces) = icosphere(1)
        val rng = java.util.Random(seed.toLong())
        val disp = FloatArray(pos.size / 3) { 1f + (rng.nextFloat() - 0.5f) * 2f * rough }
        val p = FloatArray(9)
        for (f in faces.indices step 3) {
            for (k in 0 until 3) {
                val vi = faces[f + k]
                p[k * 3] = pos[vi * 3] * disp[vi] * r
                p[k * 3 + 1] = pos[vi * 3 + 1] * disp[vi] * r * squashY
                p[k * 3 + 2] = pos[vi * 3 + 2] * disp[vi] * r
            }
            val ux = p[3] - p[0]; val uy = p[4] - p[1]; val uz = p[5] - p[2]
            val wx = p[6] - p[0]; val wy = p[7] - p[1]; val wz = p[8] - p[2]
            var nx = uy * wz - uz * wy; var ny = uz * wx - ux * wz; var nz = ux * wy - uy * wx
            val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            nx /= l; ny /= l; nz /= l
            val a = vertex(cx + p[0], cy + p[1], cz + p[2], nx, ny, nz)
            val b = vertex(cx + p[3], cy + p[4], cz + p[5], nx, ny, nz)
            val c = vertex(cx + p[6], cy + p[7], cz + p[8], nx, ny, nz)
            tri(a, b, c)
        }
    }

    /** Flat quad in XZ plane at height y (normal up). */
    fun groundQuad(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, nx: Int = 1, nz: Int = 1) {
        val base = vertexCount
        for (j in 0..nz) for (i in 0..nx) {
            val x = x0 + (x1 - x0) * i / nx
            val z = z0 + (z1 - z0) * j / nz
            vertex(x, y, z, 0f, 1f, 0f)
        }
        val row = nx + 1
        for (j in 0 until nz) for (i in 0 until nx) {
            val a = base + j * row + i
            val b = a + row
            // counter-clockwise when viewed from +Y
            if (z1 > z0) quad(a, b, b + 1, a + 1) else quad(a, a + 1, b + 1, b)
        }
    }

    /** Vertical billboard-friendly quad in XY plane facing +Z. */
    fun wallQuad(x0: Float, y0: Float, x1: Float, y1: Float, z: Float) {
        val a = vertex(x0, y0, z, 0f, 0f, 1f)
        val b = vertex(x1, y0, z, 0f, 0f, 1f)
        val c = vertex(x1, y1, z, 0f, 0f, 1f)
        val d = vertex(x0, y1, z, 0f, 0f, 1f)
        quad(a, b, c, d)
    }

    /** Overwrites the colour of one vertex. */
    fun recolor(vertex: Int, c: Rgb) {
        val o = vertex * MeshData.STRIDE
        v[o + 6] = c.r; v[o + 7] = c.g; v[o + 8] = c.b
    }

    /** Reads a vertex position component (0 = x, 1 = y, 2 = z). */
    fun pos(vertex: Int, axis: Int): Float = v[vertex * MeshData.STRIDE + axis]

    /** Sets sway weight from local x distance (for flags / cloth) on vertices since [fromVertex]. */
    fun swayByX(fromVertex: Int, x0: Float, x1: Float, amount: Float) {
        val s = MeshData.STRIDE
        for (i in fromVertex until vertexCount) {
            val o = i * s
            val t = ((v[o] - x0) / (x1 - x0)).coerceIn(0f, 1f)
            v[o + 11] = t * amount
        }
    }

    /** Darkens vertices close to the ground for a cheap baked ambient-occlusion look. */
    fun bakeGroundAO(y0: Float, y1: Float, dark: Float, fromVertex: Int = 0) {
        val s = MeshData.STRIDE
        for (i in fromVertex until vertexCount) {
            val o = i * s
            val y = v[o + 1]
            val t = ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)
            val k = dark + (1f - dark) * (t * t * (3 - 2 * t))
            v[o + 6] *= k; v[o + 7] *= k; v[o + 8] *= k
        }
    }

    /** Applies a vertical gradient multiplier (bottom k0 -> top k1) to vertices added since [fromVertex]. */
    fun gradientY(y0: Float, y1: Float, k0: Float, k1: Float, fromVertex: Int) {
        val s = MeshData.STRIDE
        for (i in fromVertex until vertexCount) {
            val o = i * s
            val t = ((v[o + 1] - y0) / (y1 - y0)).coerceIn(0f, 1f)
            val k = k0 + (k1 - k0) * t
            v[o + 6] *= k; v[o + 7] *= k; v[o + 8] *= k
        }
    }

    /** Sets sway weight proportional to height for vertices since [fromVertex]. */
    fun swayByHeight(y0: Float, y1: Float, amount: Float, fromVertex: Int) {
        val s = MeshData.STRIDE
        for (i in fromVertex until vertexCount) {
            val o = i * s
            val t = ((v[o + 1] - y0) / (y1 - y0)).coerceIn(0f, 1f)
            v[o + 11] = t * t * amount
        }
    }

    companion object {
        private val icoCache = HashMap<Int, Pair<FloatArray, IntArray>>()

        fun icosphere(sub: Int): Pair<FloatArray, IntArray> = icoCache.getOrPut(sub) {
            val t = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
            val verts = arrayListOf(
                floatArrayOf(-1f, t, 0f), floatArrayOf(1f, t, 0f), floatArrayOf(-1f, -t, 0f), floatArrayOf(1f, -t, 0f),
                floatArrayOf(0f, -1f, t), floatArrayOf(0f, 1f, t), floatArrayOf(0f, -1f, -t), floatArrayOf(0f, 1f, -t),
                floatArrayOf(t, 0f, -1f), floatArrayOf(t, 0f, 1f), floatArrayOf(-t, 0f, -1f), floatArrayOf(-t, 0f, 1f)
            ).map { val l = sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]); floatArrayOf(it[0] / l, it[1] / l, it[2] / l) }.toMutableList()
            var faces = intArrayOf(
                0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8,
                3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1
            )
            repeat(sub) {
                val mid = HashMap<Long, Int>()
                fun m(a: Int, b: Int): Int {
                    val key = if (a < b) (a.toLong() shl 32) or b.toLong() else (b.toLong() shl 32) or a.toLong()
                    return mid.getOrPut(key) {
                        val pa = verts[a]; val pb = verts[b]
                        val x = (pa[0] + pb[0]) / 2; val y = (pa[1] + pb[1]) / 2; val z = (pa[2] + pb[2]) / 2
                        val l = sqrt(x * x + y * y + z * z)
                        verts.add(floatArrayOf(x / l, y / l, z / l)); verts.size - 1
                    }
                }
                val nf = ArrayList<Int>()
                for (f in faces.indices step 3) {
                    val a = faces[f]; val b = faces[f + 1]; val c = faces[f + 2]
                    val ab = m(a, b); val bc = m(b, c); val ca = m(c, a)
                    nf.addAll(listOf(a, ab, ca, b, bc, ab, c, ca, bc, ab, bc, ca))
                }
                faces = nf.toIntArray()
            }
            val pos = FloatArray(verts.size * 3)
            verts.forEachIndexed { i, p -> pos[i * 3] = p[0]; pos[i * 3 + 1] = p[1]; pos[i * 3 + 2] = p[2] }
            pos to faces
        }

        @Suppress("unused")
        fun angleOf(dx: Float, dz: Float): Float = if (abs(dx) < 1e-6f && abs(dz) < 1e-6f) 0f else atan(dx / dz)
    }
}
