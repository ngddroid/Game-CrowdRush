// ArtForge — app icon layers, legacy/store icons and the Play feature graphic.

import AppKit
import SceneKit
import simd

// MARK: - Sunburst background

func sunburst(_ w: Int, _ h: Int, center: CGPoint? = nil, rays: Int = 18, rayAlpha: Double = 0.26, inner: RGB = RGB(0xFF5FB0),
              mid: RGB = RGB(0xB52FD8), outer: RGB = Pal.purpleDeep, spin: Double = 0.0, glowScale: Double = 1) -> CGImage {
    draw(w, h, opaque: true) { c in
        let ctr = center ?? CGPoint(x: Double(w) / 2, y: Double(h) / 2)
        let R = CGFloat(hypot(Double(max(ctr.x, CGFloat(w) - ctr.x)), Double(max(ctr.y, CGFloat(h) - ctr.y))))
        let g = gradient([(0, inner.cg), (0.38 * glowScale, mid.cg), (1, outer.cg)])
        c.drawRadialGradient(g, startCenter: ctr, startRadius: 0, endCenter: ctr, endRadius: R, options: [.drawsAfterEndLocation])
        // gold rays fading outward
        let rayLayer = draw(w, h) { r in
            for i in 0..<rays {
                let a0 = spin + Double(i) * 2 * .pi / Double(rays)
                let a1 = a0 + .pi / Double(rays) * 0.92
                let p = CGMutablePath()
                p.move(to: ctr)
                p.addLine(to: CGPoint(x: ctr.x + cos(a0) * R * 1.5, y: ctr.y + sin(a0) * R * 1.5))
                p.addLine(to: CGPoint(x: ctr.x + cos(a1) * R * 1.5, y: ctr.y + sin(a1) * R * 1.5))
                p.closeSubpath()
                r.addPath(p)
            }
            r.clip()
            r.drawRadialGradient(gradient([(0, Pal.gold.cg(rayAlpha * 1.5)), (0.45, Pal.gold.cg(rayAlpha)), (1, Pal.orange.cg(rayAlpha * 0.25))]),
                                 startCenter: ctr, startRadius: 0, endCenter: ctr, endRadius: R, options: [.drawsAfterEndLocation])
        }
        c.draw(rayLayer, in: CGRect(x: 0, y: 0, width: w, height: h))
        // hot center glow
        c.radialGlow(center: ctr, radius: R * 0.42 * CGFloat(glowScale), color: RGB(0xFFD6F0), alpha: 0.45, falloff: [1, 0.5, 0.15, 0])
        // vignette
        c.drawRadialGradient(gradient([(0, Pal.night.cg(0)), (0.7, Pal.night.cg(0)), (1, Pal.night.cg(0.45))]),
                             startCenter: ctr, startRadius: 0, endCenter: ctr, endRadius: R, options: [.drawsAfterEndLocation])
    }
}

// MARK: - Icon foreground (3D)

/// Renders the icon hero scene twice from the same camera: full color, and a flat material-ID pass for the
/// themed (monochrome) icon. Both are cropped with the same rectangle.
func iconRenders() -> (color: CGImage, mono: CGImage) {
    var o = StageOptions()
    o.fov = 30
    let st = Stage(o)
    let pitchUp = 42.0 * .pi / 180
    let blaster = makeBlaster(withJellies: false, withDome: false, withCarriage: false, barrelScale: 1.75, barrelPitch: -pitchUp)
    st.add(blaster)
    // barrel mouth in world space
    let bl = 0.5 * 1.75
    let axis = V3(0, sin(pitchUp), cos(pitchUp))
    let mouth = V3(0, 0.98, 0.35) + axis * bl

    var s = wobbleSpec()
    s.height = 1.08
    s.squash = 0.98
    s.mouth = .bigOpen
    s.mouthScale = 1.0
    s.pupil = 1.12
    s.lookY = -0.05
    s.arms = [ArmSpec(side: 1, elevation: 45, forward: 25, attach: 0.42, length: 0.34, r0: 0.075, r1: 0.105),
              ArmSpec(side: -1, elevation: 45, forward: 25, attach: 0.42, length: 0.34, r0: 0.075, r1: 0.105)]
    let hero = makeCharacter(s)
    hero.simdPosition = f3(mouth - axis * 0.34)
    hero.eulerAngles.x = 0.14
    st.add(hero)

    // little jellies flying out, kept close so the composition stays round
    let flyers: [(V3, V3, Double, EyeStyle)] = [
        (mouth + V3(-0.66, 0.98, -0.1), V3(0.2, 0.3, 0.5), 0.32, .happyClosed),
        (mouth + V3(0.7, 1.08, -0.2), V3(0.1, -0.4, -0.45), 0.3, .open),
        (mouth + V3(-0.72, -0.12, 0.3), V3(0.3, 0.5, 0.45), 0.25, .winkRight),
    ]
    for (i, f) in flyers.enumerated() {
        var js = CharSpec()
        js.height = f.2
        js.eyes = f.3
        js.mouth = .openSmile
        js.hue = [0.4, -0.4, 0.1][i]
        js.arms = [ArmSpec(side: 1, elevation: 50, forward: 10), ArmSpec(side: -1, elevation: 50, forward: 10)]
        let j = makeCharacter(js)
        j.simdPosition = f3(f.0)
        j.eulerAngles = scn(f.1)
        st.add(j)
    }
    let target = mouth + V3(0, 0.45, 0)
    let fov = st.opts.fov * .pi / 180
    st.look(at: target, yaw: 6, pitch: 8, distance: 1.55 * 1.3 / sin(fov / 2))
    let color = st.render(2600, 2600)
    applyMonoMaterials(st.root)
    st.scene.lightingEnvironment.contents = nil
    let mono = st.render(2600, 2600)
    let b = alphaBounds(color)
    let m = Double(max(b.width, b.height)) * 0.01
    let r = b.insetBy(dx: -m, dy: -m).integral
    return (color.cropping(to: r)!, mono.cropping(to: r)!)
}

/// Replaces every material with an unlit flat value by its tag: jelly -> its mono face texture,
/// eye whites / shines -> white, ink -> black, glass -> hidden, everything else -> mid grey.
func applyMonoMaterials(_ n: SCNNode) {
    if let g = n.geometry {
        g.materials = g.materials.map { old in
            let m = SCNMaterial()
            m.lightingModel = .constant
            switch old.name ?? "" {
            case "jelly": m.diffuse.contents = old.value(forKey: "monoTexture") ?? NSColor.white
            case "eyewhite", "shine": m.diffuse.contents = NSColor.white
            case "ink": m.diffuse.contents = NSColor.black
            case "glass": m.transparency = 0; m.writesToDepthBuffer = false
            case "bow": m.diffuse.contents = NSColor(white: 0.45, alpha: 1)
            default: m.diffuse.contents = NSColor(white: 0.55, alpha: 1)
            }
            return m
        }
    }
    n.childNodes.forEach { applyMonoMaterials($0) }
}

/// Places artwork centered on a square canvas so it fits inside `fraction` of the side.
func fitOnCanvas(_ art: CGImage, size: Int, fraction: Double, offsetY: Double = 0) -> CGImage {
    let maxSide = Double(size) * fraction
    let k = min(maxSide / Double(art.width), maxSide / Double(art.height))
    let w = Double(art.width) * k, h = Double(art.height) * k
    let scaled = resized(art, Int(w.rounded()), Int(h.rounded()))
    return draw(size, size) { c in
        c.draw(scaled, in: CGRect(x: (Double(size) - w) / 2, y: (Double(size) - h) / 2 + offsetY * Double(size), width: w, height: h))
    }
}

/// Scales and centers artwork so every visible pixel lies inside a circle of `radiusFraction` * size
/// around the canvas center (the adaptive-icon safe zone). Returns a function so several layers share it.
func circleFit(_ art: CGImage, size: Int, radiusFraction: Double, threshold: UInt8 = 24) -> (CGImage) -> CGImage {
    let p = Pixels(art)
    let b = alphaBounds(art, threshold: threshold)
    let cx = Double(b.midX), cy = Double(b.midY)
    var maxD = 1.0
    for y in Int(b.minY)..<Int(b.maxY) {
        for x in Int(b.minX)..<Int(b.maxX) where p.alpha(x, y) > threshold {
            let d = hypot(Double(x) - cx, Double(y) - cy)
            if d > maxD { maxD = d }
        }
    }
    let k = radiusFraction * Double(size) / maxD
    return { img in
        let w = Double(img.width) * k, h = Double(img.height) * k
        let scaled = resized(img, Int(w.rounded()), Int(h.rounded()))
        // place so the content center (cx, cy in top-left coords) lands on the canvas center
        let ox = Double(size) / 2 - cx * k
        let oyTop = Double(size) / 2 - cy * k
        return draw(size, size) { c in
            c.draw(scaled, in: CGRect(x: ox, y: Double(size) - oyTop - h, width: w, height: h))
        }
    }
}

/// Themed-icon monochrome from the flat material-ID pass: body = opaque, props = half, features = cut out.
func monochrome(_ pass: CGImage) -> CGImage {
    let p = Pixels(pass)
    let out = Pixels(w: p.w, h: p.h)
    for i in stride(from: 0, to: p.data.count, by: 4) {
        let a = Double(p.data[i + 3]) / 255
        if a < 0.01 { continue }
        let l = (0.3 * Double(p.data[i]) + 0.59 * Double(p.data[i + 1]) + 0.11 * Double(p.data[i + 2])) / 255 / a
        let k = a * (0.55 * smoothstep(0.18, 0.3, l) + 0.45 * smoothstep(0.7, 0.85, l))
        let v = UInt8(clamp01(k) * 255)
        out.data[i] = v; out.data[i + 1] = v; out.data[i + 2] = v; out.data[i + 3] = v
    }
    return out.image()
}

func roundedMask(_ img: CGImage, cornerFraction: Double?) -> CGImage {
    let w = img.width, h = img.height
    return draw(w, h) { c in
        let r = CGRect(x: 0, y: 0, width: w, height: h)
        if let f = cornerFraction {
            c.addPath(CGPath(roundedRect: r, cornerWidth: CGFloat(Double(w) * f), cornerHeight: CGFloat(Double(h) * f), transform: nil))
        } else {
            c.addEllipse(in: r)
        }
        c.clip()
        c.draw(img, in: r)
    }
}

func centerCrop(_ img: CGImage, fraction: Double) -> CGImage {
    let s = Int(Double(img.width) * fraction)
    let o = (img.width - s) / 2
    return img.cropping(to: CGRect(x: o, y: o, width: s, height: s))!
}

func makeIcons(_ fgArt: CGImage, _ monoArt: CGImage) {
    let S = 1728 // 108dp at 16 px/dp
    let place = circleFit(fgArt, size: S, radiusFraction: 0.33)
    let fg = place(fgArt)
    let bg = sunburst(S, S, center: CGPoint(x: Double(S) / 2, y: Double(S) * 0.54), rays: 16, rayAlpha: 0.36)
    let mono = monochrome(place(monoArt))
    savePNG(fg, "\(outDir)/icon_fg_master.png")
    savePNG(bg, "\(outDir)/icon_bg_master.png")
    savePNG(mono, "\(outDir)/icon_mono_master.png")
    let full = draw(S, S, opaque: true) { c in
        c.draw(bg, in: CGRect(x: 0, y: 0, width: S, height: S))
        c.draw(fg, in: CGRect(x: 0, y: 0, width: S, height: S))
    }
    let densities: [(String, Int, Int)] = [("mdpi", 108, 48), ("hdpi", 162, 72), ("xhdpi", 216, 96), ("xxhdpi", 324, 144), ("xxxhdpi", 432, 192)]
    let legacySrc = centerCrop(full, fraction: 68.0 / 108.0)
    for (d, a, l) in densities {
        let dir = "\(resDir)/mipmap-\(d)"
        savePNG(resized(fg, a, a), "\(dir)/ic_launcher_foreground.png")
        savePNG(resized(bg, a, a, opaque: true), "\(dir)/ic_launcher_background.png")
        savePNG(resized(mono, a, a), "\(dir)/ic_launcher_monochrome.png")
        let small = resized(legacySrc, l, l)
        savePNG(roundedMask(small, cornerFraction: 0.22), "\(dir)/ic_launcher.png")
        savePNG(roundedMask(small, cornerFraction: nil), "\(dir)/ic_launcher_round.png")
    }
    // Play Store icon: full bleed, opaque
    savePNG(resized(centerCrop(full, fraction: 74.0 / 108.0), 512, 512, opaque: true), "\(storeDir)/icon_512.png")

    // review sheet: masks at several sizes
    let sheet = draw(1500, 560, opaque: true) { c in
        c.setFillColor(RGB(0x303036).cg); c.fill(CGRect(x: 0, y: 0, width: 1500, height: 560))
        let circ = roundedMask(centerCrop(full, fraction: 72.0 / 108.0), cornerFraction: nil)
        let squircle = roundedMask(centerCrop(full, fraction: 72.0 / 108.0), cornerFraction: 0.3)
        c.draw(circ, in: CGRect(x: 20, y: 140, width: 400, height: 400))
        c.draw(squircle, in: CGRect(x: 440, y: 140, width: 400, height: 400))
        // safe-zone guide on the full canvas
        c.draw(full, in: CGRect(x: 860, y: 140, width: 400, height: 400))
        c.setStrokeColor(Pal.white.cg(0.7)); c.setLineWidth(2)
        c.strokeEllipse(in: CGRect(x: 860 + 200 - 400 * 0.33 / 1.0 * 1.0, y: 340 - 400 * 0.33, width: 400 * 0.66, height: 400 * 0.66))
        var x = 20.0
        for sz in [192, 144, 96, 72, 48] {
            let ic = roundedMask(resized(legacySrc, sz, sz), cornerFraction: 0.22)
            c.draw(ic, in: CGRect(x: x, y: 10, width: Double(sz) * 0.6, height: Double(sz) * 0.6))
            x += Double(sz) * 0.6 + 20
        }
        let l48 = roundedMask(resized(legacySrc, 48, 48), cornerFraction: 0.22)
        c.draw(l48, in: CGRect(x: 1290, y: 10, width: 48, height: 48))
        let m = resized(mono, 192, 192)
        c.setFillColor(RGB(0x5A6B8C).cg); c.fillEllipse(in: CGRect(x: 1280, y: 300, width: 200, height: 200))
        c.draw(m, in: CGRect(x: 1284, y: 304, width: 192, height: 192))
    }
    savePNG(sheet, "\(outDir)/preview_icon.png")
    // 1:1 48 px legacy preview for close inspection
    savePNG(resized(roundedMask(resized(legacySrc, 48, 48), cornerFraction: 0.22), 192, 192), "\(outDir)/preview_icon48_x4.png")
}

// MARK: - Feature graphic

func makeFeatureGraphic(logo: CGImage, jellies: CGImage, grumps: CGImage, fort: CGImage, hoop: CGImage, blaster: CGImage) {
    let W = 2048, H = 1000
    let bg = sunburst(W, H, center: CGPoint(x: Double(W) * 0.5, y: Double(H) * 0.66), rays: 22, rayAlpha: 0.24, glowScale: 1.1)
    func place(_ c: CGContext, _ img: CGImage, cx: Double, bottom: Double, height: Double) {
        let w = Double(img.width) * height / Double(img.height)
        c.draw(resized(img, Int(w), Int(height)), in: CGRect(x: cx - w / 2, y: bottom, width: w, height: height))
    }
    let out = draw(W, H, opaque: true) { c in
        c.draw(bg, in: CGRect(x: 0, y: 0, width: W, height: H))
        // ground glow band
        c.drawLinearGradient(gradient([(0, Pal.night.cg(0.55)), (1, Pal.night.cg(0))]), start: CGPoint(x: 0, y: 0), end: CGPoint(x: 0, y: 330), options: [])
        place(c, fort, cx: 1690, bottom: 150, height: 640)
        place(c, grumps, cx: 1560, bottom: -10, height: 330)
        place(c, hoop, cx: 1040, bottom: 40, height: 300)
        place(c, blaster, cx: 250, bottom: 150, height: 560)
        place(c, jellies, cx: 470, bottom: -10, height: 360)
        place(c, logo, cx: 1010, bottom: 360, height: 600)
    }
    savePNG(resized(out, 1024, 500, opaque: true), "\(storeDir)/feature_graphic.png")
    savePNG(resized(out, 1024, 500, opaque: true), "\(outDir)/preview_feature.png")
}
