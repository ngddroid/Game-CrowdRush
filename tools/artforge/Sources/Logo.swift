// ArtForge — "JELLY LEGION / CROWD RUSH" title logo built from Lilita One glyph outlines.

import AppKit
import CoreText

struct PlacedGlyph {
    var path: CGPath          // glyph outline in its local coordinates (baseline at y = 0, centered on x)
    var transform: CGAffineTransform
    var capHeight: CGFloat
    var width: CGFloat
}

/// Lays a word out on an upward arc. Returns glyphs with transforms into canvas space.
func arcLayout(_ text: String, font: CTFont, center: CGPoint, radius: CGFloat, tracking: CGFloat = 0,
               jitter: Bool = true, seed: UInt64 = 1) -> [PlacedGlyph] {
    let chars = Array(text.utf16)
    var glyphs = [CGGlyph](repeating: 0, count: chars.count)
    CTFontGetGlyphsForCharacters(font, chars, &glyphs, chars.count)
    var adv = [CGSize](repeating: .zero, count: chars.count)
    CTFontGetAdvancesForGlyphs(font, .horizontal, glyphs, &adv, chars.count)
    let cap = CTFontGetCapHeight(font)
    let total = adv.reduce(0) { $0 + $1.width } + tracking * CGFloat(max(0, chars.count - 1))
    var rng = RNG(seed)
    var x: CGFloat = -total / 2
    var out: [PlacedGlyph] = []
    for (i, g) in glyphs.enumerated() {
        let w = adv[i].width
        let cx = x + w / 2
        x += w + tracking
        guard let raw = CTFontCreatePathForGlyph(font, g, nil) else { continue }
        var center0 = CGAffineTransform(translationX: -w / 2, y: 0)
        let local = raw.copy(using: &center0)!
        let theta = cx / radius
        let bounce = jitter ? CGFloat(rng.range(-0.025, 0.025)) * cap : 0
        let tilt = jitter ? CGFloat(rng.range(-0.045, 0.045)) : 0
        let px = center.x + radius * sin(theta)
        let py = center.y - radius * (1 - cos(theta)) + bounce
        let t = CGAffineTransform(translationX: px, y: py).rotated(by: -theta + tilt)
        out.append(PlacedGlyph(path: local, transform: t, capHeight: cap, width: w))
    }
    return out
}

func combinedPath(_ gs: [PlacedGlyph]) -> CGPath {
    let p = CGMutablePath()
    for g in gs { p.addPath(g.path, transform: g.transform) }
    return p
}

/// Chunky candy lettering: drop shadow, extrusion, thick outline, gradient face, bevel and gloss.
func drawCandyText(_ c: CGContext, _ gs: [PlacedGlyph], face: [(Double, CGColor)], bevel: RGB,
                   outline: CGFloat, extrude: CGFloat, outlineColor: RGB = Pal.purpleDeep, extrudeColor: RGB = Pal.night,
                   gloss: Double = 0.5) {
    let P = combinedPath(gs)
    let box = P.boundingBoxOfPath

    // drop shadow (soft)
    let shadow = draw(c.width, c.height) { s in
        s.translateBy(x: 0, y: -extrude - outline * 0.6)
        s.addPath(P); s.setLineWidth(outline * 2); s.setLineJoin(.round)
        s.setStrokeColor(Pal.night.cg(0.55)); s.setFillColor(Pal.night.cg(0.55))
        s.drawPath(using: .fillStroke)
    }
    c.saveGState(); c.setAlpha(0.8)
    c.draw(blurred(shadow, Double(outline) * 0.9), in: CGRect(x: 0, y: 0, width: c.width, height: c.height))
    c.restoreGState()

    // extrusion block
    c.setLineJoin(.round)
    let steps = Int(extrude)
    for d in stride(from: steps, through: 1, by: -1) {
        c.saveGState()
        c.translateBy(x: 0, y: -CGFloat(d))
        c.addPath(P); c.setLineWidth(outline * 2)
        let t = Double(d) / Double(max(1, steps))
        let col = extrudeColor.mix(outlineColor, 0.35 * (1 - t))
        c.setStrokeColor(col.cg); c.setFillColor(col.cg)
        c.drawPath(using: .fillStroke)
        c.restoreGState()
    }
    // outline
    c.addPath(P); c.setLineWidth(outline * 2)
    c.setStrokeColor(outlineColor.cg); c.setFillColor(outlineColor.cg)
    c.drawPath(using: .fillStroke)
    // thin light rim on the outline top for a lacquered edge
    c.saveGState()
    c.translateBy(x: 0, y: outline * 0.28)
    c.addPath(P); c.setLineWidth(outline * 0.9)
    c.setStrokeColor(outlineColor.mix(Pal.violet, 0.55).cg(0.9))
    c.strokePath()
    c.restoreGState()
    c.addPath(P); c.setLineWidth(outline * 1.2)
    c.setStrokeColor(outlineColor.cg)
    c.strokePath()

    // face bevel (darker underside of the face)
    c.saveGState()
    c.addPath(P); c.clip()
    c.setFillColor(bevel.cg)
    c.fill(box.insetBy(dx: -outline * 3, dy: -outline * 3))
    c.restoreGState()
    // face gradient, nudged up to expose the bevel at the bottom
    let lift = outline * 0.42
    c.saveGState()
    var up = CGAffineTransform(translationX: 0, y: lift)
    let faceP = P.copy(using: &up)!
    c.addPath(P); c.clip()
    c.addPath(faceP); c.clip()
    c.drawLinearGradient(gradient(face), start: CGPoint(x: 0, y: box.maxY), end: CGPoint(x: 0, y: box.minY), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
    c.restoreGState()

    // gloss band on the upper part of every glyph + a small shine dot
    for g in gs {
        c.saveGState()
        c.concatenate(g.transform)
        c.translateBy(x: 0, y: lift)
        c.addPath(g.path); c.clip()
        let cap = g.capHeight
        let gl = CGMutablePath()
        gl.move(to: CGPoint(x: -g.width, y: cap * 0.6))
        gl.addQuadCurve(to: CGPoint(x: g.width, y: cap * 0.66), control: CGPoint(x: 0, y: cap * 0.5))
        gl.addLine(to: CGPoint(x: g.width, y: cap * 1.5))
        gl.addLine(to: CGPoint(x: -g.width, y: cap * 1.5))
        gl.closeSubpath()
        c.addPath(gl); c.clip()
        c.drawLinearGradient(gradient([(0, Pal.white.cg(gloss)), (1, Pal.white.cg(gloss * 0.15))]),
                             start: CGPoint(x: 0, y: cap * 1.02), end: CGPoint(x: 0, y: cap * 0.55), options: [])
        c.restoreGState()
        c.saveGState()
        c.concatenate(g.transform)
        c.translateBy(x: 0, y: lift)
        c.addPath(g.path); c.clip()
        c.fillEllipse(center: CGPoint(x: -g.width * 0.24, y: cap * 0.86), rx: cap * 0.055, ry: cap * 0.035, color: Pal.white.cg(0.95))
        c.restoreGState()
    }
}

/// Gold ribbon banner along an upward arc with folded tails and arced text.
func drawRibbon(_ c: CGContext, text: String, center: CGPoint, radius: CGFloat, width: CGFloat, height: CGFloat, outline: CGFloat) {
    func arcBand(_ x0: CGFloat, _ x1: CGFloat, _ r0: CGFloat, _ r1: CGFloat, dy: CGFloat = 0) -> CGPath {
        // band between radii (r0 outer top, r1 inner bottom) for horizontal span x0..x1 measured along the arc
        let p = CGMutablePath()
        let cy = center.y - radius + dy
        let a0 = CGFloat.pi / 2 - x0 / radius, a1 = CGFloat.pi / 2 - x1 / radius
        p.addArc(center: CGPoint(x: center.x, y: cy), radius: r0, startAngle: a0, endAngle: a1, clockwise: true)
        p.addArc(center: CGPoint(x: center.x, y: cy), radius: r1, startAngle: a1, endAngle: a0, clockwise: false)
        p.closeSubpath()
        return p
    }
    let half = width / 2
    let rTop = radius + height / 2, rBot = radius - height / 2
    let gold = gradient([(0, RGB(0xFFF0A8).cg), (0.35, Pal.gold.cg), (1, Pal.orange.cg)])
    let tailCol = RGB(0xE8860F), foldCol = RGB(0xA85400)
    c.setLineJoin(.round)

    // tails (behind), lowered and pointing outward with a V notch
    for s in [-1.0, 1.0] {
        let sx = CGFloat(s)
        let cy = center.y - radius
        func pt(_ along: CGFloat, _ r: CGFloat, drop: CGFloat) -> CGPoint {
            let a = CGFloat.pi / 2 - along / radius
            return CGPoint(x: center.x + cos(a) * r, y: cy + sin(a) * r - drop)
        }
        let inner = half - height * 0.35, outer = half + height * 1.05, drop = height * 0.38
        let p = CGMutablePath()
        p.move(to: pt(sx * inner, rTop, drop: drop))
        p.addLine(to: pt(sx * outer, rTop, drop: drop))
        p.addLine(to: pt(sx * (outer - height * 0.42), radius, drop: drop))
        p.addLine(to: pt(sx * outer, rBot, drop: drop))
        p.addLine(to: pt(sx * inner, rBot, drop: drop))
        p.closeSubpath()
        c.addPath(p); c.setLineWidth(outline * 2); c.setStrokeColor(Pal.purpleDeep.cg); c.strokePath()
        c.saveGState(); c.addPath(p); c.clip()
        c.drawLinearGradient(gradient([(0, tailCol.mix(Pal.gold, 0.3).cg), (1, tailCol.scaled(0.85).cg)]),
                             start: CGPoint(x: 0, y: center.y + height), end: CGPoint(x: 0, y: center.y - height * 1.5), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
        c.restoreGState()
        // fold triangle connecting tail to band
        let f = CGMutablePath()
        f.move(to: pt(sx * (half - height * 0.02), rBot, drop: 0))
        f.addLine(to: pt(sx * (half - height * 0.35), rBot, drop: drop))
        f.addLine(to: pt(sx * (half - height * 0.02), rBot, drop: drop))
        f.closeSubpath()
        c.addPath(f); c.setLineWidth(outline * 1.2); c.setStrokeColor(Pal.purpleDeep.cg); c.setFillColor(foldCol.cg)
        c.drawPath(using: .fillStroke)
    }
    // main band
    let band = arcBand(-half, half, rTop, rBot)
    // drop shadow under band
    c.saveGState()
    c.translateBy(x: 0, y: -outline * 1.4)
    c.addPath(band); c.setLineWidth(outline * 2); c.setStrokeColor(Pal.night.cg); c.setFillColor(Pal.night.cg)
    c.drawPath(using: .fillStroke)
    c.restoreGState()
    c.addPath(band); c.setLineWidth(outline * 2); c.setStrokeColor(Pal.purpleDeep.cg); c.strokePath()
    c.saveGState(); c.addPath(band); c.clip()
    c.drawLinearGradient(gold, start: CGPoint(x: 0, y: center.y + height * 0.55), end: CGPoint(x: 0, y: center.y - height * 0.6), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
    // gloss stripe & bottom shade
    c.addPath(arcBand(-half, half, rTop - height * 0.08, rTop - height * 0.3))
    c.setFillColor(Pal.white.cg(0.35)); c.fillPath()
    c.addPath(arcBand(-half, half, rBot + height * 0.12, rBot - 2))
    c.setFillColor(RGB(0xD9700A).cg(0.45)); c.fillPath()
    // stitched edges
    c.setLineDash(phase: 0, lengths: [height * 0.12, height * 0.08])
    c.setLineWidth(max(2, outline * 0.35))
    c.setStrokeColor(RGB(0xB86200).cg(0.6))
    for r in [rTop - height * 0.1, rBot + height * 0.1] {
        c.addArc(center: CGPoint(x: center.x, y: center.y - radius), radius: r,
                 startAngle: .pi / 2 + (half - height * 0.15) / radius, endAngle: .pi / 2 - (half - height * 0.15) / radius, clockwise: true)
        c.strokePath()
    }
    c.setLineDash(phase: 0, lengths: [])
    c.restoreGState()

    // text on the band
    let fsize = height * 0.66
    let font = gameFont("lilita_one.ttf", size: fsize)
    let cap = CTFontGetCapHeight(font)
    let gs = arcLayout(text, font: font, center: CGPoint(x: center.x, y: center.y - cap / 2 + height * 0.04), radius: radius,
                       tracking: fsize * 0.06, jitter: false)
    drawCandyText(c, gs, face: [(0, Pal.white.cg), (1, RGB(0xF4ECFF).cg)], bevel: RGB(0xC9B6FF),
                  outline: outline * 0.62, extrude: outline * 0.55, gloss: 0.0)
}

func artLogo() -> CGImage {
    let W = 2600, H = 1800
    let img = draw(W, H) { c in
        let titleFont = gameFont("lilita_one.ttf", size: 470)
        let cap = CTFontGetCapHeight(titleFont)
        let cx = CGFloat(W) / 2
        let line1 = arcLayout("JELLY", font: titleFont, center: CGPoint(x: cx, y: 1060), radius: 2600, tracking: 14, seed: 4)
        let line2 = arcLayout("LEGION", font: titleFont, center: CGPoint(x: cx, y: 1060 - cap * 1.08), radius: 2900, tracking: 14, seed: 9)
        let face: [(Double, CGColor)] = [(0, RGB(0xD9FFF8).cg), (0.32, RGB(0x6BF7DD).cg), (0.62, Pal.mint.cg), (1, RGB(0x19B8E6).cg)]
        // draw the lower line first so the upper one overlaps it
        drawCandyText(c, line2, face: face, bevel: RGB(0x0D7F8F), outline: 30, extrude: 34)
        drawCandyText(c, line1, face: face, bevel: RGB(0x0D7F8F), outline: 30, extrude: 34)
        // sparkles on the title
        drawSparkle(c, at: CGPoint(x: cx - 700, y: 1060 + cap * 0.95), size: 70, color: Pal.white, glow: Pal.mintHi)
        drawSparkle(c, at: CGPoint(x: cx + 720, y: 1060 - cap * 0.25), size: 52, color: Pal.white, glow: Pal.mintHi)
        // ribbon
        drawRibbon(c, text: "CROWD RUSH", center: CGPoint(x: cx, y: 1060 - cap * 1.08 - 230), radius: 2400, width: 1280, height: 250, outline: 18)
    }
    return autoCropped(img, margin: 0.015)
}
