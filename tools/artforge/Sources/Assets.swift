// ArtForge — asset recipes: each function builds a scene, renders a high-res master and returns it.

import AppKit
import SceneKit
import simd

/// Renders a stage framed on a bounding sphere, then crops to visible content.
func shoot(_ st: Stage, target: V3, radius: Double, yaw: Double, pitch: Double, px: Int, aspect: Double = 1,
           margin: Double = 0.035) -> CGImage {
    let fov = st.opts.fov * .pi / 180
    let d = radius * 1.3 / sin(fov / 2)
    st.look(at: target, yaw: yaw, pitch: pitch, distance: d)
    let img = st.render(Int(Double(px) * aspect * 1.3), Int(Double(px) * 1.3))
    return autoCropped(img, margin: margin)
}

/// Draws 2D accents (sparkles, motion lines) over a master; `fn` gets the context and size.
func decorate(_ img: CGImage, pad: Double = 0, _ fn: (CGContext, CGSize) -> Void) -> CGImage {
    let p = Int(Double(max(img.width, img.height)) * pad)
    let w = img.width + 2 * p, h = img.height + 2 * p
    return draw(w, h) { c in
        c.draw(img, in: CGRect(x: p, y: p, width: img.width, height: img.height))
        fn(c, CGSize(width: w, height: h))
    }
}

func wobbleSpec() -> CharSpec {
    var s = CharSpec()
    s.glasses = true
    s.bowTie = true
    s.mouth = .openSmile
    return s
}

// MARK: Professor Wobble

func artWobble() -> CGImage {
    var s = wobbleSpec()
    s.lean = -0.03
    s.lookX = 0.1
    s.arms = [ArmSpec(side: 1, elevation: 58, forward: 12, attach: 0.4, length: 0.32, r0: 0.066, r1: 0.09),
              ArmSpec(side: -1, elevation: -50, forward: 18, attach: 0.33, length: 0.27)]
    let st = Stage()
    st.add(makeCharacter(s))
    st.add(contactShadow(rx: 0.62, rz: 0.5, alpha: 0.75, at: V3(0.05, 0, -0.02)))
    let img = shoot(st, target: V3(0.05, 0.55, 0), radius: 0.85, yaw: 16, pitch: 11, px: 1900)
    // little wave motion arcs beside the raised hand
    return decorate(img, pad: 0.04) { c, sz in
        let w = sz.width, h = sz.height
        c.setLineCap(.round)
        for (i, r) in [0.07, 0.105].enumerated() {
            let center = CGPoint(x: w * 0.86, y: h * 0.62)
            c.setStrokeColor(Pal.white.cg(0.9 - Double(i) * 0.25))
            c.setLineWidth(w * 0.012)
            c.addArc(center: center, radius: w * r, startAngle: 0.15, endAngle: 0.95, clockwise: false)
            c.strokePath()
        }
    }
}

func artWobbleCheer() -> CGImage {
    var s = wobbleSpec()
    s.squash = 1.08
    s.eyes = .happyClosed
    s.mouth = .bigOpen
    s.arms = [ArmSpec(side: 1, elevation: 62, forward: 8, attach: 0.42, length: 0.33, r0: 0.066, r1: 0.09),
              ArmSpec(side: -1, elevation: 62, forward: 8, attach: 0.42, length: 0.33, r0: 0.066, r1: 0.09)]
    let st = Stage()
    let ch = makeCharacter(s)
    ch.simdPosition = SIMD3<Float>(0, 0.2, 0)
    st.add(ch)
    st.add(contactShadow(rx: 0.48, rz: 0.38, alpha: 0.55, at: V3(0.03, 0, -0.02)))
    let img = shoot(st, target: V3(0, 0.72, 0), radius: 0.95, yaw: 10, pitch: 10, px: 1900)
    return decorate(img, pad: 0.05) { c, sz in
        let w = sz.width, h = sz.height
        var rng = RNG(7)
        let spots: [(Double, Double, Double)] = [(0.1, 0.8, 0.05), (0.9, 0.84, 0.06), (0.06, 0.45, 0.035), (0.94, 0.5, 0.04), (0.5, 0.97, 0.03)]
        for (x, y, s) in spots {
            drawSparkle(c, at: CGPoint(x: w * x, y: h * y), size: w * s, color: Pal.white, glow: Pal.gold)
        }
        // confetti bits
        let cols = [Pal.gold, Pal.pink, Pal.sky, Pal.lime, Pal.violet]
        for i in 0..<14 {
            let x = rng.next(), y = 0.55 + rng.next() * 0.42
            if x > 0.2 && x < 0.8 && y < 0.9 { continue }
            c.saveGState()
            c.translateBy(x: w * x, y: h * y)
            c.rotate(by: rng.range(0, 3.14))
            c.setFillColor(cols[i % cols.count].cg)
            let r = CGRect(x: -w * 0.012, y: -w * 0.006, width: w * 0.024, height: w * 0.012)
            c.addPath(CGPath(roundedRect: r, cornerWidth: w * 0.004, cornerHeight: w * 0.004, transform: nil))
            c.fillPath()
            c.restoreGState()
        }
    }
}

func artWobbleSad() -> CGImage {
    var s = wobbleSpec()
    s.squash = 0.86
    s.leanZ = 0.03
    s.lid = 0.3
    s.lidTilt = 16
    s.browTilt = -20
    s.browLift = 0.05
    s.lookY = 0.15
    s.pupil = 1.08
    s.mouth = .gentle
    s.sweat = true
    s.arms = [ArmSpec(side: 1, elevation: 32, forward: 30, attach: 0.34, length: 0.27, r0: 0.064, r1: 0.092),
              ArmSpec(side: -1, elevation: -62, forward: 12, attach: 0.3, length: 0.25)]
    let st = Stage()
    st.add(makeCharacter(s))
    st.add(contactShadow(rx: 0.68, rz: 0.54, alpha: 0.75, at: V3(0.05, 0, -0.02)))
    return shoot(st, target: V3(0.03, 0.48, 0), radius: 0.85, yaw: 14, pitch: 11, px: 1900)
}

// MARK: Jelly squad

func jellySquadNode(count: Int = 7, seed: UInt64 = 3) -> SCNNode {
    let g = SCNNode()
    struct Slot { var x: Double; var z: Double; var h: Double; var yaw: Double }
    let slots: [Slot] = [
        Slot(x: -1.55, z: -0.15, h: 0.86, yaw: 22), Slot(x: -0.72, z: -0.75, h: 0.98, yaw: 10),
        Slot(x: 0.15, z: -0.95, h: 1.1, yaw: 0), Slot(x: 1.02, z: -0.7, h: 0.95, yaw: -10),
        Slot(x: 1.8, z: -0.1, h: 0.84, yaw: -22), Slot(x: -0.55, z: 0.35, h: 0.76, yaw: 12),
        Slot(x: 0.72, z: 0.4, h: 0.8, yaw: -12), Slot(x: 0.08, z: 0.05, h: 0.7, yaw: 0),
    ]
    let looks: [(EyeStyle, MouthStyle, [ArmSpec], Double, Double)] = [
        (.open, .openSmile, [ArmSpec(side: -1, elevation: 55, forward: 10)], 0.0, -0.04),
        (.happyClosed, .bigOpen, [ArmSpec(side: 1, elevation: 60, forward: 5), ArmSpec(side: -1, elevation: 60, forward: 5)], 0.18, 0.0),
        (.open, .bigOpen, [ArmSpec(side: 1, elevation: 50, forward: 15)], 0.0, 0.0),
        (.winkRight, .openSmile, [ArmSpec(side: 1, elevation: 45, forward: 20)], 0.0, 0.03),
        (.open, .smile, [ArmSpec(side: 1, elevation: 58, forward: 10)], 0.12, 0.05),
        (.open, .openSmile, [ArmSpec(side: -1, elevation: -40, forward: 30), ArmSpec(side: 1, elevation: -40, forward: 30)], 0.0, 0.0),
        (.happyClosed, .openSmile, [ArmSpec(side: 1, elevation: -35, forward: 30), ArmSpec(side: -1, elevation: 40, forward: 20)], 0.0, -0.03),
        (.open, .openSmile, [], 0.0, 0.0),
    ]
    var rng = RNG(seed)
    for i in 0..<count {
        let sl = slots[i]
        let lk = looks[i % looks.count]
        var s = CharSpec()
        s.height = sl.h
        s.eyes = lk.0
        s.mouth = lk.1
        s.arms = lk.2
        s.lean = lk.4
        s.hue = rng.range(-0.5, 0.5)
        s.lookX = rng.range(-0.3, 0.3)
        s.lookY = rng.range(-0.1, 0.25)
        s.squash = rng.range(0.94, 1.06)
        let c = makeCharacter(s)
        c.simdPosition = f3(V3(sl.x, lk.3, sl.z))
        c.eulerAngles.y = CGFloat(sl.yaw * .pi / 180)
        g.addChildNode(c)
        g.addChildNode(contactShadow(rx: 0.6 * sl.h, rz: 0.48 * sl.h, alpha: lk.3 > 0 ? 0.5 : 0.7, at: V3(sl.x + 0.04, 0, sl.z - 0.02)))
    }
    return g
}

func artJellySquad() -> CGImage {
    let st = Stage()
    st.add(jellySquadNode())
    return shoot(st, target: V3(0.12, 0.55, -0.3), radius: 1.45, yaw: 0, pitch: 13, px: 1500, aspect: 1.6)
}

// MARK: Grumplings

func grumpSpec(_ variant: Int) -> CharSpec {
    var s = CharSpec()
    s.breed = .grumpling
    s.horns = true
    s.blush = true
    s.browTilt = 26
    s.lid = 0.34
    s.lidTilt = -24
    s.mouthScale = 1.2
    s.mouth = .grumble
    s.arms = [ArmSpec(side: 1, elevation: -18, forward: 35, attach: 0.3, length: 0.24, r0: 0.06, r1: 0.085),
              ArmSpec(side: -1, elevation: -18, forward: 35, attach: 0.3, length: 0.24, r0: 0.06, r1: 0.085)]
    switch variant {
    case 1: s.mouth = .frown; s.arms[0].elevation = 50; s.arms[0].forward = 10; s.lookX = 0.2
    case 2: s.browTilt = 32; s.mouth = .grumble; s.mouthScale = 1.15; s.arms[1].elevation = 45; s.arms[1].forward = 10
    case 3: s.mouth = .frown; s.lookX = -0.25; s.squash = 0.92
    case 4: s.mouth = .grumble; s.arms[0].elevation = 55; s.arms[1].elevation = 55; s.arms[0].forward = 5; s.arms[1].forward = 5
    default: break
    }
    return s
}

func artGrumpling() -> CGImage {
    let st = Stage()
    st.add(makeCharacter(grumpSpec(0)))
    st.add(contactShadow(rx: 0.66, rz: 0.52, alpha: 0.75, at: V3(0.05, 0, -0.02)))
    return shoot(st, target: V3(0.02, 0.45, 0), radius: 0.75, yaw: -8, pitch: 11, px: 1500)
}

func grumpSquadNode() -> SCNNode {
    let g = SCNNode()
    let slots: [(Double, Double, Double, Double, Int)] = [
        (-1.25, -0.1, 0.92, 18, 1), (-0.42, -0.7, 1.05, 6, 2), (0.5, -0.65, 1.0, -6, 4),
        (1.3, -0.05, 0.9, -18, 3), (0.05, 0.3, 0.86, 0, 0),
    ]
    for (x, z, h, yaw, v) in slots {
        var s = grumpSpec(v)
        s.height = h
        let c = makeCharacter(s)
        c.simdPosition = f3(V3(x, 0, z))
        c.eulerAngles.y = CGFloat(yaw * .pi / 180)
        g.addChildNode(c)
        g.addChildNode(contactShadow(rx: 0.66 * h, rz: 0.52 * h, alpha: 0.7, at: V3(x + 0.04, 0, z - 0.02)))
    }
    return g
}

func artGrumpSquad() -> CGImage {
    let st = Stage()
    st.add(grumpSquadNode())
    return shoot(st, target: V3(0.02, 0.45, -0.2), radius: 1.2, yaw: 0, pitch: 13, px: 1400, aspect: 1.6)
}

// MARK: Gumball Blaster

func artBlaster() -> CGImage {
    let st = Stage()
    st.add(makeBlaster())
    st.add(contactShadow(rx: 1.15, rz: 0.95, alpha: 0.6, at: V3(0.05, 0, 0)))
    for sx in [-1.0, 1.0] { for sz in [-1.0, 1.0] {
        st.add(contactShadow(rx: 0.2, rz: 0.28, alpha: 0.8, at: V3(sx * 0.76, 0, sz * 0.43)))
    } }
    return shoot(st, target: V3(0, 1.05, 0.15), radius: 1.35, yaw: 38, pitch: 14, px: 1700)
}

// MARK: Grump Fort

func artFort() -> CGImage {
    var o = StageOptions()
    o.fov = 24
    let st = Stage(o)
    st.add(makeFort())
    st.add(contactShadow(rx: 4.3, rz: 1.7, alpha: 0.6, at: V3(0.1, 0, 0.1)))
    return shoot(st, target: V3(0, 2.1, 0), radius: 3.8, yaw: 16, pitch: 11, px: 1800)
}

// MARK: Power Hoop

func artHoop() -> CGImage {
    let st = Stage()
    let yaw = 26.0
    st.add(makeHoop(textYaw: yaw * .pi / 180 * 0.6))
    let img = shoot(st, target: V3(0, 1.3, 0), radius: 1.45, yaw: yaw, pitch: 8, px: 1500, margin: 0.02)
    let glowing = bloom(img, threshold: 0.8, strength: 0.85, radii: [0.008, 0.025, 0.06], tint: RGB(0x22D8FF), pad: 0.06)
    return decorate(glowing) { c, sz in
        var rng = RNG(4)
        for _ in 0..<12 {
            let a = rng.range(0, 6.28), r = rng.range(0.36, 0.47)
            let p = CGPoint(x: sz.width * (0.5 + cos(a) * r * 0.85), y: sz.height * (0.56 + sin(a) * r))
            drawSparkle(c, at: p, size: sz.width * rng.range(0.012, 0.026), color: RGB(0xE8FFFF), glow: RGB(0x3DE8FF), alpha: rng.range(0.6, 1))
        }
    }
}

// MARK: Chests

func artChest(open: Bool) -> CGImage {
    let st = Stage()
    st.add(makeChest(open: open))
    st.add(contactShadow(rx: 1.0, rz: 0.72, alpha: 0.7, at: V3(0.04, 0, 0)))
    let img = shoot(st, target: V3(0, open ? 0.85 : 0.55, 0.1), radius: open ? 1.3 : 1.0, yaw: 24, pitch: 18, px: 1500)
    if !open {
        return bloom(img, threshold: 0.9, strength: 0.7, radii: [0.006, 0.02], pad: 0.03)
    }
    // golden glow: rays behind, bloom, sparkles
    let glowing = bloom(img, threshold: 0.9, strength: 0.6, radii: [0.006, 0.02, 0.05], pad: 0.03)
    let w = glowing.width, h = glowing.height
    let rays = draw(w, h) { c in
        let ctr = CGPoint(x: Double(w) * 0.5, y: Double(h) * 0.52)
        c.radialGlow(center: ctr, radius: CGFloat(Double(w) * 0.55), color: Pal.gold, alpha: 0.55, falloff: [1, 0.6, 0.25, 0.08, 0])
        for i in 0..<9 {
            let a = Double.pi * (0.12 + 0.76 * Double(i) / 8.0)
            let spread = 0.07
            let len = Double(w) * (i % 2 == 0 ? 0.62 : 0.5)
            let p = CGMutablePath()
            p.move(to: ctr)
            p.addLine(to: CGPoint(x: ctr.x + cos(a - spread) * len, y: ctr.y + sin(a - spread) * len))
            p.addLine(to: CGPoint(x: ctr.x + cos(a + spread) * len, y: ctr.y + sin(a + spread) * len))
            p.closeSubpath()
            c.saveGState()
            c.addPath(p); c.clip()
            c.radialGlow(center: ctr, radius: CGFloat(len), color: RGB(0xFFE9A0), alpha: 0.75, falloff: [1, 0.6, 0.2, 0])
            c.restoreGState()
        }
    }
    let softRays = blurred(rays, Double(w) * 0.004)
    return draw(w, h) { c in
        let r = CGRect(x: 0, y: 0, width: w, height: h)
        c.draw(softRays, in: r)
        c.draw(glowing, in: r)
        var rng = RNG(12)
        for _ in 0..<10 {
            let p = CGPoint(x: Double(w) * rng.range(0.12, 0.88), y: Double(h) * rng.range(0.55, 0.95))
            drawSparkle(c, at: p, size: CGFloat(Double(w) * rng.range(0.014, 0.03)), color: Pal.white, glow: Pal.gold, alpha: rng.range(0.7, 1))
        }
    }
}
