package com.ngstudio.crowdrush.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface

/** The glyph atlas pixels for the Godot renderer (pulled once by game.gd). */
object GodotAtlas {
    @Volatile var version = 0; private set
    @Volatile var width = 0; private set
    @Volatile var height = 0; private set
    @Volatile var bytes = ByteArray(0); private set

    fun publish(w: Int, h: Int, rgba: ByteArray) { width = w; height = h; bytes = rgba; version++ }
}

/**
 * Glyph atlas rendered at start-up from the game font. Channels: R = fill mask, G = gloss mask, A = coverage
 * (fill + outline). The text shader colours fill and outline separately so one atlas serves every label.
 */
class TextAtlas(typeface: Typeface) {
    private val chars = "0123456789x×+-−÷%.,:/!?ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val cell = 96
    private val cols = 16
    private val fontPx = 70f
    private val stroke = 13f
    val texture: Int
    private val u0 = FloatArray(chars.length); private val v0 = FloatArray(chars.length)
    private val u1 = FloatArray(chars.length); private val v1 = FloatArray(chars.length)
    private val adv = FloatArray(chars.length)
    private val index = IntArray(0x2300) { -1 }

    init {
        val rows = (chars.length + cols - 1) / cols
        val w = cols * cell; val h = rows * cell
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        val c = Canvas(bmp)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface; textSize = fontPx; style = Paint.Style.STROKE; strokeWidth = stroke
            strokeJoin = Paint.Join.ROUND; color = Color.argb(255, 0, 0, 0); textAlign = Paint.Align.CENTER
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface; textSize = fontPx; style = Paint.Style.FILL; textAlign = Paint.Align.CENTER
        }
        val fm = fill.fontMetrics
        for ((i, ch) in chars.withIndex()) {
            val cx = (i % cols) * cell; val cy = (i / cols) * cell
            val s = ch.toString()
            val baseline = cy + cell / 2f - (fm.ascent + fm.descent) / 2f
            fill.shader = LinearGradient(0f, cy.toFloat() + 10f, 0f, cy + cell / 2f, Color.argb(255, 255, 255, 0), Color.argb(255, 255, 0, 0), Shader.TileMode.CLAMP)
            c.drawText(s, cx + cell / 2f, baseline, outline)
            c.drawText(s, cx + cell / 2f, baseline, fill)
            u0[i] = cx.toFloat() / w; v0[i] = cy.toFloat() / h
            u1[i] = (cx + cell).toFloat() / w; v1[i] = (cy + cell).toFloat() / h
            adv[i] = (fill.measureText(s) + stroke * 0.55f) / fontPx
            if (ch.code < index.size) index[ch.code] = i
        }
        if (Gfx.godot) {
            val bb = java.nio.ByteBuffer.allocate(w * h * 4)
            bmp.copyPixelsToBuffer(bb)
            GodotAtlas.publish(w, h, bb.array())
            texture = 0
        } else texture = Tex.upload(bmp, mipmaps = true)
        bmp.recycle()
    }

    private val cellEm = cell / fontPx

    private fun glyph(ch: Char): Int {
        val c = when (ch) { 'x', 'X' -> '×'; '-' -> '−'; else -> ch.uppercaseChar() }
        return if (c.code < index.size) index[c.code] else -1
    }

    /** Width of a string in em units. */
    fun width(s: CharSequence): Float {
        var w = 0f
        for (ch in s) { if (ch == ' ') { w += 0.3f; continue }; val g = glyph(ch); if (g >= 0) w += adv[g] }
        return w
    }

    /**
     * Adds a centred billboard string. Instance layout (16 floats): pos(x,y,z,size) uv(u0,v0,u1,v1) col(r,g,b,a) off(ox,oy,hw,hh).
     */
    fun add(batch: InstanceBatch, s: CharSequence, x: Float, y: Float, z: Float, size: Float, r: Float, g: Float, b: Float, a: Float = 1f) {
        val total = width(s)
        var pen = -total / 2f
        for (ch in s) {
            if (ch == ' ') { pen += 0.3f; continue }
            val gi = glyph(ch)
            if (gi < 0) continue
            val o = batch.slot()
            val d = batch.data
            d[o] = x; d[o + 1] = y; d[o + 2] = z; d[o + 3] = size
            d[o + 4] = u0[gi]; d[o + 5] = v0[gi]; d[o + 6] = u1[gi]; d[o + 7] = v1[gi]
            d[o + 8] = r; d[o + 9] = g; d[o + 10] = b; d[o + 11] = a
            d[o + 12] = pen + adv[gi] / 2f; d[o + 13] = 0f; d[o + 14] = cellEm / 2f; d[o + 15] = cellEm / 2f
            pen += adv[gi]
        }
    }

    companion object {
        /** Compact number format: 1234 → 1.2K, 15000 → 15K. */
        fun compact(v: Int): String = when {
            v >= 1_000_000 -> trim1(v / 1_000_000f) + "M"
            v >= 10_000 -> (v / 1000).toString() + "K"
            v >= 1000 -> trim1(v / 1000f) + "K"
            else -> v.toString()
        }

        private fun trim1(f: Float): String {
            val t = (f * 10).toInt()
            return if (t % 10 == 0) (t / 10).toString() else "${t / 10}.${t % 10}"
        }
    }
}
