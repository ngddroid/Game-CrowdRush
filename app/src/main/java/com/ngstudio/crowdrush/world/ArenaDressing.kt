package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Xf
import com.ngstudio.crowdrush.levels.Geo
import com.ngstudio.crowdrush.levels.LevelBlueprint
import com.ngstudio.crowdrush.levels.PropKind
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Static geometry for one level: built once at load and drawn with a handful of draw calls. */
class ArenaDressing(
    val trackTop: MeshData,      // ground shader, track pattern
    val terrain: MeshData,       // ground shader, terrain pattern
    val liquid: MeshData,        // ground shader, liquid pattern
    val staticLit: MeshData,     // lit shader: curbs, rails, walls, pillars, pipes, scenery
    val zStart: Float,
    val zEnd: Float,
) {
    /** A slice of [staticLit] covering [zMin]..[zMax]; only slices near the camera are drawn. */
    class Chunk(val zMin: Float, val zMax: Float, val mesh: MeshData)

    /** [staticLit] split into z slices of [CHUNK] metres (by triangle centre; bounds are the real vertex extents). */
    val chunks: List<Chunk> by lazy { split(staticLit) }

    companion object {
        const val CHUNK = 14f

        fun split(m: MeshData): List<Chunk> {
            val s = MeshData.STRIDE
            val buckets = HashMap<Int, ArrayList<Int>>()
            val idx = m.indices
            for (t in 0 until idx.size / 3) {
                val a = idx[t * 3]; val b = idx[t * 3 + 1]; val c = idx[t * 3 + 2]
                val zc = (m.vertices[a * s + 2] + m.vertices[b * s + 2] + m.vertices[c * s + 2]) / 3f
                buckets.getOrPut(kotlin.math.floor(zc / CHUNK).toInt()) { ArrayList() }.add(t)
            }
            val out = ArrayList<Chunk>()
            for ((_, tris) in buckets.toSortedMap()) {
                val remap = HashMap<Int, Int>()
                val verts = ArrayList<Float>(tris.size * 3 * s)
                val ind = IntArray(tris.size * 3)
                var zMin = Float.MAX_VALUE; var zMax = -Float.MAX_VALUE
                for ((k, t) in tris.withIndex()) for (j in 0 until 3) {
                    val v = idx[t * 3 + j]
                    val nv = remap.getOrPut(v) {
                        val z = m.vertices[v * s + 2]
                        if (z < zMin) zMin = z
                        if (z > zMax) zMax = z
                        for (q in 0 until s) verts.add(m.vertices[v * s + q])
                        remap.size
                    }
                    ind[k * 3 + j] = nv
                }
                out.add(Chunk(zMin, zMax, MeshData(verts.toFloatArray(), ind)))
            }
            return out
        }

        const val HALF = 5.3f
        const val CHANNEL_OUT = 9.2f

        fun stageOrigin(i: Int) = -i * Geo.STAGE_SPACING

        fun build(bp: LevelBlueprint, theme: ThemeSpec, compact: Boolean = false): ArenaDressing {
            val zStart = 10f
            val zEnd = stageOrigin(bp.stages.size - 1) + Geo.FORT_Z - 22f
            val rng = java.util.Random(bp.number * 7919L + theme.id)

            // ---- track top (subdivided for vertex fog/AO)
            val top = MeshForge()
            top.paint(Rgb.WHITE)
            val segs = ((zStart - zEnd) / 3f).toInt().coerceAtLeast(4)
            top.groundQuad(-HALF, zStart, HALF, zEnd, 0f, 4, segs)
            // darken near the edges (baked AO): rebuild colours by |x|
            val trackTop = top.build().also { m ->
                val s = MeshData.STRIDE
                for (i in 0 until m.vertexCount) {
                    val x = kotlin.math.abs(m.vertices[i * s])
                    val k = if (x > HALF - 0.8f) 0.82f + 0.18f * ((HALF - x) / 0.8f).coerceIn(0f, 1f) else 1f
                    m.vertices[i * s + 6] *= k; m.vertices[i * s + 7] *= k; m.vertices[i * s + 8] *= k
                }
            }

            // ---- terrain banks
            val ter = MeshForge()
            ter.paint(Rgb.WHITE)
            for (side in floatArrayOf(-1f, 1f)) {
                val x0 = side * CHANNEL_OUT; val x1 = side * 70f
                ter.groundQuad(minOf(x0, x1), zStart + 30f, maxOf(x0, x1), zEnd - 40f, 0.05f, 6, segs / 2 + 4)
                // sloped bank into the channel
                ter.paint(Rgb(0.82f, 0.82f, 0.82f))
                val b = ter.vertexCount
                val zs = floatArrayOf(zStart + 30f, zEnd - 40f)
                for (z in zs) {
                    ter.vertex(side * (CHANNEL_OUT - 0.7f), -0.8f, z, -side * 0.5f, 0.85f, 0f)
                    ter.vertex(side * CHANNEL_OUT, 0.05f, z, -side * 0.5f, 0.85f, 0f)
                }
                if (side > 0) ter.quad(b, b + 1, b + 3, b + 2) else ter.quad(b, b + 2, b + 3, b + 1)
                ter.paint(Rgb.WHITE)
            }
            // far ground behind the last fort
            ter.groundQuad(-70f, zEnd - 40f, 70f, zEnd - 140f, 0.05f, 4, 4)

            // ---- liquid channels (aux.x = edge factor for foam near the track wall)
            val liq = MeshForge()
            liq.paint(Rgb.WHITE)
            for (side in floatArrayOf(-1f, 1f)) {
                for (k in 0 until segs) {
                    val za = zStart + 30f - (zStart + 30f - (zEnd - 40f)) * k / segs
                    val zb = zStart + 30f - (zStart + 30f - (zEnd - 40f)) * (k + 1) / segs
                    val xs = floatArrayOf(side * 5.55f, side * 6.4f, side * (CHANNEL_OUT - 0.4f))
                    val edge = floatArrayOf(1f, 0.55f, 0f)
                    val b = liq.vertexCount
                    for (j in 0 until 3) { liq.emissive = edge[j]; liq.vertex(xs[j], -0.55f, za, 0f, 1f, 0f) }
                    for (j in 0 until 3) { liq.emissive = edge[j]; liq.vertex(xs[j], -0.55f, zb, 0f, 1f, 0f) }
                    for (j in 0 until 2) {
                        val a = b + j; val c = b + 3 + j
                        if (side > 0) liq.quad(a, c, c + 1, a + 1) else liq.quad(a, a + 1, c + 1, c)
                    }
                }
            }
            liq.emissive = 0f

            // ---- static lit geometry
            val f = MeshForge()
            // track edges (spec C2 v2): natural themes get soft sand/earth banks with grass tufts and shells,
            // tech themes (metal / neon / tiles) keep a stone lip with a glowing trim and lamps
            val natural = theme.trackPattern != Pattern.METAL && theme.trackPattern != Pattern.NEON && theme.trackPattern != Pattern.TILES
            val lip = theme.trackSide.mix(theme.trackA, 0.35f)
            for (side in floatArrayOf(-1f, 1f)) {
                f.paint(theme.trackSide.scale(0.8f))
                val len = zStart - zEnd
                f.roundedBox(side * 5.48f, -0.75f, (zStart + zEnd) / 2, 0.2f, 0.78f, len / 2, 0.08f, 1)
                if (natural) {
                    // bumpy berm of overlapping flattened mounds, darker toward the outside
                    var z = zStart
                    while (z > zEnd) {
                        val r = 0.55f + rng.nextFloat() * 0.35f
                        val c = theme.trackA.mix(theme.trackSide, 0.25f + rng.nextFloat() * 0.25f)
                        f.paint(c)
                        val g0 = f.vertexCount
                        f.ellipsoid(side * (5.55f + rng.nextFloat() * 0.15f), 0f, z, r, 0.3f + rng.nextFloat() * 0.15f, r * 1.25f, 10, 5, 0f, 0.5f)
                        f.gradientY(0f, 0.4f, 0.82f, 1.05f, g0)
                        if (!compact && rng.nextFloat() < 0.45f) { // grass tuft
                            f.paint(theme.terrainA.scale(0.9f + rng.nextFloat() * 0.25f))
                            val t0 = f.vertexCount
                            val tx = side * (5.35f + rng.nextFloat() * 0.4f); val tz = z + (rng.nextFloat() - 0.5f) * 0.8f
                            for (n in 0 until 5) {
                                val a = n / 5f * 6.28f
                                f.with(Xf.t(tx + kotlin.math.cos(a) * 0.08f, 0.18f, tz + kotlin.math.sin(a) * 0.08f).mul(Xf.rz(kotlin.math.cos(a) * 0.5f)).mul(Xf.rx(kotlin.math.sin(a) * 0.5f))) { cone(0.05f, 0f, 0.34f + rng.nextFloat() * 0.2f, 4, cap = false) }
                            }
                            f.swayByHeight(0.18f, 0.7f, 0.08f, t0)
                        }
                        if (!compact && rng.nextFloat() < 0.18f) { // shell / small stone on the bank
                            f.paint(if (rng.nextFloat() < 0.5f) Rgb.hex(0xF6E7DA) else theme.trackSide.mix(Rgb.WHITE, 0.3f))
                            f.ellipsoid(side * (5.0f + rng.nextFloat() * 0.3f), 0.05f, z + rng.nextFloat(), 0.12f, 0.07f, 0.1f, 6, 3, 0f, 0.5f)
                        }
                        z -= 0.8f + rng.nextFloat() * 0.5f
                    }
                } else {
                    var z = zStart
                    var k = 0
                    while (z > zEnd) {
                        val l = minOf(3f, z - zEnd)
                        f.paint(lip.scale(0.92f + 0.12f * ((k * 7) % 3) / 2f))
                        f.roundedBox(side * 5.5f, 0.1f, z - l / 2, 0.3f, 0.19f, l / 2 - 0.03f, 0.12f, 1)
                        f.paint(theme.trim, emi = 0.55f)
                        f.roundedBox(side * 5.5f, 0.3f, z - l / 2, 0.06f, 0.02f, l / 2 - 0.25f, 0.015f, 1)
                        if (k % 2 == 0) {
                            f.paint(theme.trackSide.scale(0.7f))
                            f.with(Xf.t(side * 5.62f, 0f, z - 0.2f)) { cylinder(0.06f, 0.25f, 0.85f, 6) }
                            f.paint(theme.trim, emi = 1.0f)
                            f.sphere(side * 5.62f, 0.92f, z - 0.2f, 0.11f, 8, 5)
                        }
                        z -= 3f; k++
                    }
                }
            }
            // per stage: rail, walls, pillars, pipes, conveyors, saw rails
            for ((si, st) in bp.stages.withIndex()) {
                val oz = stageOrigin(si)
                // cannon rail: glowing bar across the track with gold end posts (spec C5)
                f.paint(Rgb.hex(0x2B3142))
                f.roundedBox(0f, 0.05f, oz + 0.3f, 5.2f, 0.05f, 0.16f, 0.04f, 1)
                f.paint(Rgb.hex(0xDDEBFF), emi = 0.45f)
                f.with(Xf.t(0f, 0.16f, oz + 0.3f).mul(Xf.rz(PI.toFloat() / 2))) { cylinder(0.075f, -5.1f, 5.1f, 10, true) }
                f.paint(Pal.GOLD, emi = 0.25f)
                for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 5.15f, 0f, oz + 0.3f)) { cylinder(0.16f, 0f, 0.4f, 12, true); sphere(0f, 0.45f, 0f, 0.12f, 8, 5) }
                // grump citadel curtain wall behind the target (fort and boss stages)
                if (st.fort != null || st.boss != null) f.with(Xf.t(0f, 0f, oz + Geo.FORT_Z - 2.75f)) { Models.citadelWall(this, Factions.forLevel(bp.number)) }
                // pebbles and shells scattered on the track
                val pebbleCols = listOf(theme.trackA.scale(0.72f), theme.trackB.scale(0.8f), theme.trim.mix(theme.trackA, 0.5f), Rgb.hex(0xF4EEE6), theme.trackSide.mix(Rgb.WHITE, 0.2f))
                for (k in 0 until (if (compact) 0 else 44)) {
                    val px = rng.nextFloat() * 9.6f - 4.8f
                    val pz = oz + 3f - rng.nextFloat() * (-Geo.FORT_Z + 1f)
                    val r = 0.06f + rng.nextFloat() * 0.1f
                    f.paint(pebbleCols[k % pebbleCols.size])
                    f.ellipsoid(px, 0.015f, pz, r, r * 0.42f, r * (0.7f + rng.nextFloat() * 0.5f), 6, 3, 0f, 0.5f)
                }
                for (p in st.props) {
                    when (p.kind) {
                        PropKind.WALL -> wall(f, p.x, oz + p.z, p.x2, oz + p.z2, theme)
                        PropKind.PILLAR -> f.with(Xf.t(p.x, 0f, oz + p.z).mul(Xf.s(p.r / 1.12f, 1f, p.r / 1.12f))) { append(pillarMesh) }
                        PropKind.PIPE -> pipe(f, p.x, oz + p.z, p.x2, oz + p.z2)
                        PropKind.CONVEYOR -> conveyor(f, p.x, oz + p.z, p.r, p.r2, p.power)
                        PropKind.SAW -> {
                            f.paint(Rgb.hex(0x3A2E50))
                            f.roundedBox((p.x + p.x2) / 2, 0.04f, oz + p.z, kotlin.math.abs(p.x2 - p.x) / 2 + 0.6f, 0.04f, 0.12f, 0.03f, 1)
                        }
                        PropKind.GOO -> {} // drawn as animated decal
                        else -> {}
                    }
                }
            }
            // rocky islets hugging the track edges, so the frame is busy at every height (spec C2)
            val rockCol = theme.trackSide.mix(Rgb.hex(0x9A948C), 0.45f)
            var ez = zStart + 4f
            var alt = 0
            while (ez > zEnd - 10f) {
                for (side in floatArrayOf(-1f, 1f)) {
                    if ((alt + (if (side > 0) 1 else 0)) % 2 == 0 || rng.nextFloat() < 0.35f) {
                        val x = side * (6.3f + rng.nextFloat() * 1.6f)
                        val zz = ez + rng.nextFloat() * 2f
                        val big = 0.9f + rng.nextFloat() * 0.9f
                        f.paint(rockCol.scale(0.85f + rng.nextFloat() * 0.25f))
                        f.rock(x, -0.35f, zz, big, rng.nextInt(10000), 0.8f, 0.3f)
                        f.paint(rockCol.scale(0.75f))
                        f.rock(x + side * 0.9f, -0.45f, zz - 0.8f, big * 0.7f, rng.nextInt(10000), 0.7f, 0.3f)
                        if (rng.nextFloat() < (if (compact) 0.3f else 0.6f)) {
                            f.push(Xf.trs(x + side * 0.2f, 0.25f, zz, rotY = rng.nextFloat() * 6.28f, sx = 0.75f + rng.nextFloat() * 0.35f))
                            Scenery.build(f, theme.props, if (rng.nextFloat() < 0.55f) 0 else rng.nextInt(Scenery.kinds(theme.props)), rng)
                            f.pop()
                        }
                    }
                }
                ez -= 4.2f; alt++
            }
            // scenery props on the banks
            val set = theme.props
            val kinds = Scenery.kinds(set)
            var z = zStart + 18f
            val step = if (compact) 3.2f else 2.3f
            while (z > zEnd - 30f) {
                for (side in floatArrayOf(-1f, 1f)) {
                    if (rng.nextFloat() < 0.82f) {
                        val x = side * (CHANNEL_OUT + 0.6f + rng.nextFloat() * (if (rng.nextFloat() < 0.75f) 3.5f else 12f))
                        val sc = 0.75f + rng.nextFloat() * 0.75f
                        f.push(Xf.trs(x, 0.05f, z + rng.nextFloat() * 1.5f, rotY = rng.nextFloat() * 6.28f, sx = sc))
                        Scenery.build(f, set, rng.nextInt(kinds), rng)
                        f.pop()
                    }
                }
                z -= step
            }
            return ArenaDressing(trackTop, ter.build(), liq.build(), f.build(), zStart, zEnd)
        }

        private val pillarMesh by lazy { Models.pillar() }

        private fun wall(f: MeshForge, x1: Float, z1: Float, x2: Float, z2: Float, theme: ThemeSpec) {
            val dx = x2 - x1; val dz = z2 - z1
            val len = sqrt(dx * dx + dz * dz)
            val yaw = atan2(dx, dz) // rotate local z axis to the wall direction
            f.push(Xf.trs((x1 + x2) / 2, 0f, (z1 + z2) / 2, rotY = yaw))
            // lane wall: solid stone/wood body, darker cap and a thin glowing trim strip
            f.paint(theme.trackSide.mix(theme.trackA, 0.3f))
            val g0 = f.vertexCount
            f.roundedBox(0f, 0.34f, 0f, 0.17f, 0.34f, len / 2 + 0.17f, 0.1f, 2)
            f.gradientY(0f, 0.68f, 0.75f, 1.05f, g0)
            f.paint(theme.trackSide.scale(0.8f))
            f.roundedBox(0f, 0.7f, 0f, 0.2f, 0.05f, len / 2 + 0.2f, 0.04f, 1)
            f.paint(theme.trim, emi = 0.6f)
            f.roundedBox(0f, 0.755f, 0f, 0.045f, 0.012f, len / 2 + 0.05f, 0.01f, 1)
            f.pop()
        }

        private fun pipe(f: MeshForge, x1: Float, z1: Float, x2: Float, z2: Float) {
            // steel transport tube with glowing gold bands, arching from mouth to exit
            val n = 14
            val pts = FloatArray((n + 1) * 3)
            for (i in 0..n) {
                val t = i / n.toFloat()
                pts[i * 3] = x1 + (x2 - x1) * t
                pts[i * 3 + 1] = 0.6f + sin(t * PI.toFloat()) * 2.2f
                pts[i * 3 + 2] = z1 + (z2 - z1) * t
            }
            for (i in 0 until n) {
                if (i % 3 == 0) f.paint(Pal.TEAM, emi = 0.45f) else f.paint(Rgb.hex(0x5A6480), emi = 0.02f)
                f.tube(pts.copyOfRange(i * 3, i * 3 + 6), 0.55f, 14)
            }
            // supports
            f.paint(Rgb.hex(0x2E3448))
            for (t in floatArrayOf(0.25f, 0.5f, 0.75f)) {
                val x = x1 + (x2 - x1) * t; val z = z1 + (z2 - z1) * t
                val h = 0.6f + sin(t * PI.toFloat()) * 2.2f
                f.with(Xf.t(x, 0f, z)) { cylinder(0.1f, 0f, max(0.1f, h - 0.4f), 6) }
            }
            // mouth & exit collars facing down the pipe
            for ((x, z) in listOf(x1 to z1, x2 to z2)) {
                f.paint(Pal.GOLD, emi = 0.25f)
                f.with(Xf.t(x, 0.6f, z).mul(Xf.rx(0f))) { torus(0f, 0f, 0f, 0.62f, 0.12f, 18, 6) }
                f.paint(Rgb.hex(0x1B1030))
                f.with(Xf.t(x, 0.6f, z + 0.02f)) { wallQuad(-0.5f, -0.5f, 0.5f, 0.5f, 0f) }
            }
        }

        private fun conveyor(f: MeshForge, cx: Float, cz: Float, hx: Float, hz: Float, vel: Float) {
            f.paint(Rgb.hex(0x2E2A44))
            f.roundedBox(cx, 0.03f, cz, hx, 0.03f, hz, 0.02f, 1)
            f.paint(Rgb.hex(0xFFD166), emi = 0.4f)
            val dir = if (vel >= 0f) 1f else -1f
            var x = cx - hx + 0.5f
            while (x < cx + hx - 0.3f) {
                for (s in floatArrayOf(-1f, 1f)) {
                    f.with(Xf.t(x, 0.07f, cz + s * hz * 0.3f).mul(Xf.ry(dir * (PI.toFloat() / 2 - 0.6f * s)))) { roundedBox(0f, 0f, 0f, 0.05f, 0.015f, 0.28f, 0.01f, 1) }
                }
                x += 0.9f
            }
        }
    }
}
