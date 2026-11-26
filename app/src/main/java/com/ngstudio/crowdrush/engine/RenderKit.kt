package com.ngstudio.crowdrush.engine

import android.opengl.GLES30.*

/** Scene lighting / atmosphere. */
class Lighting {
    var sunX = -0.45f; var sunY = 0.8f; var sunZ = 0.4f
    var sun = Rgb(1f, 0.97f, 0.9f)
    var sky = Rgb(0.7f, 0.8f, 1f)
    var ground = Rgb(0.45f, 0.4f, 0.5f)
    var rim = Rgb(1f, 0.95f, 1f)
    var fog = Rgb(1f, 0.9f, 0.95f)
    var fogNear = 30f; var fogFar = 110f; var fogMax = 0.85f
    var skyTop = Rgb(0.5f, 0.75f, 1f)
    var skyBottom = Rgb(1f, 0.9f, 0.95f)
    var glow = Rgb(0.25f, 0.2f, 0.1f)
    /** 0 = no stars, 1 = full starfield in the upper sky. */
    var stars = 0f

    fun normalizeSun() {
        val l = kotlin.math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ)
        sunX /= l; sunY /= l; sunZ /= l
    }
}

/** A static mesh drawn without instancing (ground shader) or as a single identity instance (lit shader). */
class StaticDraw(val mesh: GpuMesh) {
    private val vao: Int
    init {
        val a = IntArray(1)
        glGenVertexArrays(1, a, 0); vao = a[0]
        glBindVertexArray(vao)
        mesh.bindVertexAttribs()
        // identity instance attributes as constants for the lit shader
        glBindVertexArray(0)
    }

    fun draw() {
        glBindVertexArray(vao)
        // constant instance attributes (locations 4..8) when used with the lit program
        glVertexAttrib4f(4, 0f, 0f, 0f, 1f)
        glVertexAttrib4f(5, 0f, 0f, 0f, 1f)
        glVertexAttrib4f(6, 1f, 1f, 1f, 0f)
        glVertexAttrib4f(7, 1f, 1f, 1f, 0f)
        glVertexAttrib4f(8, 0f, 1f, 4f, 0f)
        glDrawElements(GL_TRIANGLES, mesh.indexCount, if (mesh.use32) GL_UNSIGNED_INT else GL_UNSIGNED_SHORT, 0)
        glBindVertexArray(0)
    }

    fun delete() { glDeleteVertexArrays(1, intArrayOf(vao), 0); mesh.delete() }
}

/** Shared GPU programs and helpers. Created on the GL thread. */
class RenderKit(val text: TextAtlas) {
    val lit = GlProgram(Shaders.LIT_VS, Shaders.LIT_FS, "lit")
    val ground = GlProgram(Shaders.GROUND_VS, Shaders.GROUND_FS, "ground")
    val flat = GlProgram(Shaders.FLAT_VS, Shaders.FLAT_FS, "flat")
    val part = GlProgram(Shaders.PART_VS, Shaders.PART_FS, "part")
    val textProg = GlProgram(Shaders.TEXT_VS, Shaders.TEXT_FS, "text")
    val skyProg = GlProgram(Shaders.SKY_VS, Shaders.SKY_FS, "sky")
    val quad = GpuMesh(com.ngstudio.crowdrush.world.Models.unitQuadXZ())
    private val skyMesh: GpuMesh
    private val skyVao: Int
    var time = 0f

    init {
        // fullscreen triangle pair in XY (clip space)
        val f = MeshForge()
        val a = f.vertex(-1f, -1f, 0f, 0f, 0f, 1f); val b = f.vertex(1f, -1f, 0f, 0f, 0f, 1f)
        val c = f.vertex(1f, 1f, 0f, 0f, 0f, 1f); val d = f.vertex(-1f, 1f, 0f, 0f, 0f, 1f)
        f.quad(a, b, c, d)
        skyMesh = GpuMesh(f.build())
        val ids = IntArray(1)
        glGenVertexArrays(1, ids, 0); skyVao = ids[0]
        glBindVertexArray(skyVao); skyMesh.bindVertexAttribs(); glBindVertexArray(0)
    }

    fun newLit(mesh: GpuMesh, cap: Int = 16) = InstanceBatch(mesh, LitInstance.FLOATS, cap)
    fun newFlat(cap: Int = 256) = InstanceBatch(quad, 12, cap)
    fun newParticles(cap: Int = 1024) = InstanceBatch(quad, 12, cap)
    fun newText(cap: Int = 256) = InstanceBatch(quad, 16, cap)

    fun drawSky(l: Lighting) {
        glDisable(GL_DEPTH_TEST)
        glDepthMask(false)
        skyProg.use()
        skyProg.set3f("uTop", l.skyTop)
        skyProg.set3f("uBottom", l.skyBottom)
        skyProg.set3f("uGlow", l.glow)
        skyProg.set1f("uStars", l.stars)
        skyProg.set1f("uTime", time)
        glBindVertexArray(skyVao)
        glDrawElements(GL_TRIANGLES, skyMesh.indexCount, GL_UNSIGNED_SHORT, 0)
        glBindVertexArray(0)
        glDepthMask(true)
        glEnable(GL_DEPTH_TEST)
    }

    fun beginLit(cam: Camera, l: Lighting, gloss: Float = 0.2f, sss: Float = 0f, alpha: Float = 1f) {
        lit.use()
        lit.setMat4("uVP", cam.vp)
        lit.set3f("uCam", cam.eyeX, cam.eyeY, cam.eyeZ)
        lit.set1f("uTime", time)
        lit.set3f("uFog", l.fogNear, l.fogFar, l.fogMax)
        lit.set3f("uSunDir", l.sunX, l.sunY, l.sunZ)
        lit.set3f("uSunCol", l.sun)
        lit.set3f("uSky", l.sky)
        lit.set3f("uGround", l.ground)
        lit.set3f("uRim", l.rim)
        lit.set3f("uFogCol", l.fog)
        lit.set1f("uGloss", gloss)
        lit.set1f("uSss", sss)
        lit.set1f("uAlpha", alpha)
        lit.set1f("uEdge", 0f)
    }

    /** [edge] darkens silhouettes (cartoon ink outline) — use ~0.4 for characters, 0 for props. */
    fun litMaterial(gloss: Float, sss: Float, alpha: Float = 1f, edge: Float = 0f) {
        lit.set1f("uGloss", gloss); lit.set1f("uSss", sss); lit.set1f("uAlpha", alpha); lit.set1f("uEdge", edge)
    }

    fun beginGround(cam: Camera, l: Lighting) {
        ground.use()
        ground.setMat4("uVP", cam.vp)
        ground.set3f("uCam", cam.eyeX, cam.eyeY, cam.eyeZ)
        ground.set3f("uFog", l.fogNear, l.fogFar, l.fogMax)
        ground.set3f("uSunDir", l.sunX, l.sunY, l.sunZ)
        ground.set3f("uSunCol", l.sun)
        ground.set3f("uSky", l.sky)
        ground.set3f("uGround", l.ground)
        ground.set3f("uFogCol", l.fog)
        ground.set1f("uTime", time)
        ground.set1f("uAlpha", 1f)
        ground.set3f("uOffset", 0f, 0f, 0f)
    }

    fun groundPattern(pattern: Int, a: Rgb, b: Rgb) {
        ground.set1i("uPattern", pattern)
        ground.set3f("uColA", a)
        ground.set3f("uColB", b)
    }

    fun drawFlat(cam: Camera, batch: InstanceBatch, additive: Boolean = false) {
        if (batch.count == 0) return
        flat.use()
        flat.setMat4("uVP", cam.vp)
        glEnable(GL_BLEND)
        if (additive) glBlendFunc(GL_SRC_ALPHA, GL_ONE) else glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        glDepthMask(false)
        glEnable(GL_POLYGON_OFFSET_FILL)
        glPolygonOffset(-1f, -2f)
        batch.draw()
        glDisable(GL_POLYGON_OFFSET_FILL)
        glDepthMask(true)
        glDisable(GL_BLEND)
    }

    fun drawParticles(cam: Camera, alphaBatch: InstanceBatch, addBatch: InstanceBatch) {
        part.use()
        part.setMat4("uVP", cam.vp)
        part.set3f("uRight", cam.right[0], cam.right[1], cam.right[2])
        part.set3f("uUp", cam.up[0], cam.up[1], cam.up[2])
        glEnable(GL_BLEND)
        glDepthMask(false)
        glDisable(GL_CULL_FACE)
        if (alphaBatch.count > 0) { glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA); alphaBatch.draw() }
        if (addBatch.count > 0) { glBlendFunc(GL_SRC_ALPHA, GL_ONE); addBatch.draw() }
        glEnable(GL_CULL_FACE)
        glDepthMask(true)
        glDisable(GL_BLEND)
    }

    fun drawText(cam: Camera, batch: InstanceBatch, outline: Rgb = Rgb(0.12f, 0.05f, 0.22f)) {
        if (batch.count == 0) return
        textProg.use()
        textProg.setMat4("uVP", cam.vp)
        textProg.set3f("uRight", cam.right[0], cam.right[1], cam.right[2])
        textProg.set3f("uUp", cam.up[0], cam.up[1], cam.up[2])
        textProg.set3f("uOutline", outline)
        textProg.set1i("uTex", 0)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, text.texture)
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        glDisable(GL_DEPTH_TEST)
        glDisable(GL_CULL_FACE)
        batch.draw()
        glEnable(GL_CULL_FACE)
        glEnable(GL_DEPTH_TEST)
        glDisable(GL_BLEND)
    }
}
