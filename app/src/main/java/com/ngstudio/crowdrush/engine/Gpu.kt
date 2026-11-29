package com.ngstudio.crowdrush.engine

import android.opengl.GLES30.*
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.ShortBuffer

private const val TAG = "RushGpu"

/** Compiled GLSL program with a cached uniform lookup. */
class GlProgram(vs: String, fs: String, val name: String) {
    val id: Int
    private val uniforms = HashMap<String, Int>()

    init {
        val v = compile(GL_VERTEX_SHADER, vs)
        val f = compile(GL_FRAGMENT_SHADER, fs)
        id = glCreateProgram()
        glAttachShader(id, v)
        glAttachShader(id, f)
        glLinkProgram(id)
        val st = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, st, 0)
        if (st[0] == 0) {
            val log = glGetProgramInfoLog(id)
            Log.e(TAG, "Link failed for $name: $log")
            throw IllegalStateException("Program $name link failed: $log")
        }
        glDeleteShader(v)
        glDeleteShader(f)
    }

    private fun compile(type: Int, src: String): Int {
        val s = glCreateShader(type)
        glShaderSource(s, src)
        glCompileShader(s)
        val st = IntArray(1)
        glGetShaderiv(s, GL_COMPILE_STATUS, st, 0)
        if (st[0] == 0) {
            val log = glGetShaderInfoLog(s)
            Log.e(TAG, "Compile failed for $name: $log")
            throw IllegalStateException("Shader $name compile failed: $log")
        }
        return s
    }

    fun use() = glUseProgram(id)
    fun u(n: String): Int = uniforms.getOrPut(n) { glGetUniformLocation(id, n) }
    fun set1f(n: String, a: Float) = glUniform1f(u(n), a)
    fun set1i(n: String, a: Int) = glUniform1i(u(n), a)
    fun set2f(n: String, a: Float, b: Float) = glUniform2f(u(n), a, b)
    fun set3f(n: String, a: Float, b: Float, c: Float) = glUniform3f(u(n), a, b, c)
    fun set3f(n: String, c: Rgb) = glUniform3f(u(n), c.r, c.g, c.b)
    fun set4f(n: String, a: Float, b: Float, c: Float, d: Float) = glUniform4f(u(n), a, b, c, d)
    fun setMat4(n: String, m: FloatArray) = glUniformMatrix4fv(u(n), 1, false, m, 0)
}

object BufferUtil {
    fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fun ints(n: Int): IntBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
    fun shorts(n: Int): ShortBuffer = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
}

/** Static mesh uploaded to the GPU (vertex + index buffers), or registered with Godot when [Gfx.godot]. */
class GpuMesh(data: MeshData) {
    val vbo: Int
    val ibo: Int
    val indexCount = data.indices.size
    val use32: Boolean = data.vertexCount > 65535
    val triangles = data.triangleCount
    /** Mesh id on the Godot side (0 in classic GL mode). */
    val godotId: Int

    init {
        if (Gfx.godot) {
            vbo = 0; ibo = 0
            godotId = GodotMeshes.register(data)
        } else {
            godotId = 0
            val ids = IntArray(2)
            glGenBuffers(2, ids, 0)
            vbo = ids[0]; ibo = ids[1]
            val fb = BufferUtil.floats(data.vertices.size).put(data.vertices).also { it.position(0) }
            glBindBuffer(GL_ARRAY_BUFFER, vbo)
            glBufferData(GL_ARRAY_BUFFER, data.vertices.size * 4, fb, GL_STATIC_DRAW)
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo)
            if (use32) {
                val ib = BufferUtil.ints(data.indices.size).put(data.indices).also { it.position(0) }
                glBufferData(GL_ELEMENT_ARRAY_BUFFER, data.indices.size * 4, ib, GL_STATIC_DRAW)
            } else {
                val sb = BufferUtil.shorts(data.indices.size)
                for (i in data.indices) sb.put(i.toShort())
                sb.position(0)
                glBufferData(GL_ELEMENT_ARRAY_BUFFER, data.indices.size * 2, sb, GL_STATIC_DRAW)
            }
            glBindBuffer(GL_ARRAY_BUFFER, 0)
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, 0)
        }
    }

    /** Binds the per-vertex attributes (locations 0..3) to the currently bound VAO. */
    fun bindVertexAttribs() {
        if (Gfx.godot) return
        glBindBuffer(GL_ARRAY_BUFFER, vbo)
        val stride = MeshData.STRIDE * 4
        glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0)
        glEnableVertexAttribArray(1); glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 12)
        glEnableVertexAttribArray(2); glVertexAttribPointer(2, 4, GL_FLOAT, false, stride, 24)
        glEnableVertexAttribArray(3); glVertexAttribPointer(3, 2, GL_FLOAT, false, stride, 40)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo)
    }

    fun drawInstanced(count: Int) {
        if (Gfx.godot) return
        glDrawElementsInstanced(GL_TRIANGLES, indexCount, if (use32) GL_UNSIGNED_INT else GL_UNSIGNED_SHORT, 0, count)
    }

    fun delete() {
        if (Gfx.godot) { GodotMeshes.free(godotId); return }
        glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
    }
}

/**
 * A mesh plus a dynamic per-instance buffer. [floatsPerInstance] floats are split into vec4 attributes
 * starting at location 4. Fill with [put] each frame, then [draw].
 */
class InstanceBatch(val mesh: GpuMesh, val floatsPerInstance: Int, initialCapacity: Int = 64) {
    /** Stable id: keys the Godot node and its pooled instance array. */
    val id: Int = nextId.getAndIncrement()
    private val vao: Int
    private val ibuf: Int
    var capacity = initialCapacity; private set
    var data = FloatArray(capacity * floatsPerInstance); private set
    var count = 0; private set
    private var gpuBuffer: FloatBuffer = BufferUtil.floats(if (Gfx.godot) 1 else capacity * floatsPerInstance)
    private var gpuCapacity = capacity

    init {
        if (Gfx.godot) {
            vao = 0; ibuf = 0
        } else {
            val a = IntArray(1)
            glGenVertexArrays(1, a, 0); vao = a[0]
            glGenBuffers(1, a, 0); ibuf = a[0]
            setupGl()
        }
    }

    private fun setupGl() {
        glBindVertexArray(vao)
        mesh.bindVertexAttribs()
        glBindBuffer(GL_ARRAY_BUFFER, ibuf)
        glBufferData(GL_ARRAY_BUFFER, capacity * floatsPerInstance * 4, null, GL_DYNAMIC_DRAW)
        val vec4s = floatsPerInstance / 4
        for (k in 0 until vec4s) {
            val loc = 4 + k
            glEnableVertexAttribArray(loc)
            glVertexAttribPointer(loc, 4, GL_FLOAT, false, floatsPerInstance * 4, k * 16)
            glVertexAttribDivisor(loc, 1)
        }
        glBindVertexArray(0)
        glBindBuffer(GL_ARRAY_BUFFER, 0)
    }

    fun clear() { count = 0 }

    /** Reserve a slot and return the float offset to write [floatsPerInstance] values into [data]. */
    fun slot(): Int {
        if (count >= capacity) {
            capacity *= 2
            data = data.copyOf(capacity * floatsPerInstance)
        }
        val o = count * floatsPerInstance
        count++
        return o
    }

    fun draw() {
        if (count == 0) return
        if (Gfx.godot) { Gfx.frame.recordBatch(this); return }
        val n = count * floatsPerInstance
        glBindBuffer(GL_ARRAY_BUFFER, ibuf)
        if (gpuCapacity < capacity) {
            gpuCapacity = capacity
            gpuBuffer = BufferUtil.floats(capacity * floatsPerInstance)
        }
        gpuBuffer.position(0)
        gpuBuffer.put(data, 0, n)
        gpuBuffer.position(0)
        // orphan then upload to avoid stalls on tile-based GPUs
        glBufferData(GL_ARRAY_BUFFER, gpuCapacity * floatsPerInstance * 4, null, GL_DYNAMIC_DRAW)
        glBufferSubData(GL_ARRAY_BUFFER, 0, n * 4, gpuBuffer)
        glBindVertexArray(vao)
        mesh.drawInstanced(count)
        glBindVertexArray(0)
    }

    companion object {
        private val nextId = java.util.concurrent.atomic.AtomicInteger(1)
    }
}

/**
 * Lit instance writer: 20 floats = pos(x,y,z,scale) quat(x,y,z,w) scl(sx,sy,sz,flash) tint(r,g,b,a) anim(phase,amp,type,emi)
 */
object LitInstance {
    const val FLOATS = 20

    fun put(
        b: InstanceBatch,
        x: Float, y: Float, z: Float, scale: Float = 1f,
        qx: Float = 0f, qy: Float = 0f, qz: Float = 0f, qw: Float = 1f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f, flash: Float = 0f,
        tr: Float = 1f, tg: Float = 1f, tb: Float = 1f, ta: Float = 0f,
        phase: Float = 0f, amp: Float = 0f, type: Float = 0f, emi: Float = 0f
    ) {
        val o = b.slot()
        val d = b.data
        d[o] = x; d[o + 1] = y; d[o + 2] = z; d[o + 3] = scale
        d[o + 4] = qx; d[o + 5] = qy; d[o + 6] = qz; d[o + 7] = qw
        d[o + 8] = sx; d[o + 9] = sy; d[o + 10] = sz; d[o + 11] = flash
        d[o + 12] = tr; d[o + 13] = tg; d[o + 14] = tb; d[o + 15] = ta
        d[o + 16] = phase; d[o + 17] = amp; d[o + 18] = type; d[o + 19] = emi
    }

    /** Yaw-only helper. */
    fun putYaw(
        b: InstanceBatch, x: Float, y: Float, z: Float, scale: Float, yaw: Float,
        tint: Rgb? = null, tintAmt: Float = 0f, flash: Float = 0f,
        phase: Float = 0f, amp: Float = 0f, type: Float = 0f, emi: Float = 0f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ) {
        val h = yaw * 0.5f
        put(
            b, x, y, z, scale, 0f, kotlin.math.sin(h), 0f, kotlin.math.cos(h), sx, sy, sz, flash,
            tint?.r ?: 1f, tint?.g ?: 1f, tint?.b ?: 1f, if (tint == null) 0f else tintAmt, phase, amp, type, emi
        )
    }
}

/** Simple 2D texture upload helper. */
object Tex {
    fun upload(bitmap: android.graphics.Bitmap, mipmaps: Boolean = true): Int {
        val ids = IntArray(1)
        glGenTextures(1, ids, 0)
        glBindTexture(GL_TEXTURE_2D, ids[0])
        android.opengl.GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        if (mipmaps) {
            glGenerateMipmap(GL_TEXTURE_2D)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
        } else {
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        }
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glBindTexture(GL_TEXTURE_2D, 0)
        return ids[0]
    }
}
