// ArtForge — jellies, Professor Wobble and grumplings.

import AppKit
import SceneKit
import simd

enum Breed { case jelly, grumpling }
enum MouthStyle { case smile, openSmile, bigOpen, gentle, frown, grumble, none }
enum EyeStyle { case open, happyClosed, winkLeft, winkRight }

struct ArmSpec {
    var side: Double            // +1 = screen right (+x), -1 = screen left
    var elevation: Double       // degrees: -70 hanging, 0 horizontal, 70 raised
    var forward: Double = 15    // degrees toward the camera
    var attach: Double = 0.36   // attach height (fraction of body height)
    var length: Double = 0.30
    var r0: Double = 0.065
    var r1: Double = 0.085
}

struct CharSpec {
    var breed: Breed = .jelly
    var height: Double = 1.0
    var squash: Double = 1.0
    var lean: Double = 0
    var leanZ: Double = 0
    var eyes: EyeStyle = .open
    var lookX = 0.0, lookY = 0.0
    var pupil: Double = 1.0
    var lid: Double = 0
    var lidTilt: Double = 0
    var mouth: MouthStyle = .smile
    var mouthScale: Double = 1
    var browTilt: Double? = nil     // + = angry (inner down), - = worried (inner up)
    var browLift: Double = 0
    var glasses = false
    var bowTie = false
    var blush = true
    var arms: [ArmSpec] = []
    var horns = false
    var sweat = false
    var hue: Double = 0             // small color variation (-1..1)
}

struct BreedLook {
    var base: RGB, shade: RGB, glow: RGB, rim: RGB
    var mouthDark: RGB, tongue: RGB, blush: RGB
    var W: Double, H: Double, hb: Double, botN: Double, topN: Double, taper: Double, taperStart: Double
    var eyeR: V3, eyeX: Double, eyeY: Double, mouthY: Double, blushX: Double, blushY: Double

    static func of(_ b: Breed, hue: Double = 0) -> BreedLook {
        switch b {
        case .jelly:
            let base = hue >= 0 ? Pal.mint.mix(RGB(0x3FE0E6), hue * 0.6) : Pal.mint.mix(RGB(0x5AF0B0), -hue * 0.6)
            return BreedLook(base: base, shade: Pal.mintShade, glow: RGB(0x6BFFE4), rim: Pal.mintHi,
                             mouthDark: RGB(0x3A0F45), tongue: RGB(0xFF6FA0), blush: RGB(0xFF5FA8),
                             W: 0.52, H: 1.0, hb: 0.27, botN: 3.4, topN: 2.6, taper: 0.12, taperStart: 0.3,
                             eyeR: V3(0.105, 0.135, 0.07), eyeX: 0.138, eyeY: 0.60, mouthY: 0.405,
                             blushX: 0.272, blushY: 0.445)
        case .grumpling:
            return BreedLook(base: Pal.coral, shade: Pal.coralShade, glow: RGB(0xFFB59C), rim: RGB(0xFFD6C4),
                             mouthDark: Pal.brow, tongue: RGB(0xE8456B), blush: RGB(0xE83A3A),
                             W: 0.53, H: 0.84, hb: 0.38, botN: 2.7, topN: 2.1, taper: 0.06, taperStart: 0.45,
                             eyeR: V3(0.088, 0.096, 0.06), eyeX: 0.13, eyeY: 0.53, mouthY: 0.34,
                             blushX: 0.29, blushY: 0.39)
        }
    }

    func profile() -> (Double) -> (Double, Double) {
        let W = self.W, H = self.H, hb = self.hb * H, ht = H - self.hb * H
        let botN = self.botN, topN = self.topN, taper = self.taper, ts = self.taperStart
        return { v in
            let th = -Double.pi / 2 + Double.pi * v
            let s = sin(th), c = max(0, cos(th))
            var r: Double, y: Double
            if s < 0 { r = pow(c, 2 / botN); y = -hb * pow(-s, 2 / botN) } else { r = pow(c, 2 / topN); y = ht * pow(s, 2 / topN) }
            let t = (y + hb) / H
            r *= W * (1 - taper * smoothstep(ts, 1.0, t))
            r *= 1 + 0.035 * exp(-pow((t - 0.28) / 0.16, 2))
            return (r, y + hb)
        }
    }
}

// MARK: - Face texture (projection painted onto the body UVs)

func paintFaceTexture(_ spec: CharSpec, _ look: BreedLook, profile: (Double) -> (Double, Double), mono: Bool = false) -> CGImage {
    // mono = true paints a flat white body with black features (for the themed-icon pass)
    var look = look
    if mono { look.mouthDark = RGB(0x000000); look.tongue = RGB(0x808080); look.base = Pal.white; look.shade = Pal.white; look.glow = Pal.white }
    // Canvas in object units (front orthographic projection of the undeformed body).
    let x0 = -0.75, y0 = -0.05, span = 1.5, s = 1600.0
    let cw = Int(span * s)
    let canvas = makeContext(cw, cw)
    canvas.translateBy(x: CGFloat(-x0 * s), y: CGFloat(-y0 * s))
    canvas.scaleBy(x: CGFloat(s), y: CGFloat(s))

    let my = look.mouthY, ms = spec.mouthScale
    func fillPath(_ p: CGPath, _ c: RGB) { canvas.addPath(p); canvas.setFillColor(c.cg); canvas.fillPath() }

    // Blush
    if spec.blush && !mono {
        for sx in [-1.0, 1.0] {
            let c = CGPoint(x: sx * look.blushX, y: look.blushY)
            canvas.saveGState()
            canvas.translateBy(x: c.x, y: c.y)
            canvas.scaleBy(x: 1, y: 0.6)
            canvas.radialGlow(center: .zero, radius: 0.075, color: look.blush, alpha: 0.9, falloff: [1, 0.9, 0.55, 0])
            canvas.restoreGState()
        }
    }

    // Mouth
    switch spec.mouth {
    case .smile, .gentle:
        let w = (spec.mouth == .smile ? 0.075 : 0.055) * ms, d = (spec.mouth == .smile ? 0.045 : 0.028) * ms
        let p = CGMutablePath()
        p.move(to: CGPoint(x: -w, y: my + d * 0.35))
        p.addQuadCurve(to: CGPoint(x: w, y: my + d * 0.35), control: CGPoint(x: 0, y: my - d * 1.6))
        canvas.addPath(p)
        canvas.setLineWidth(0.022 * ms)
        canvas.setLineCap(.round)
        canvas.setStrokeColor(look.mouthDark.cg)
        canvas.strokePath()
    case .openSmile, .bigOpen:
        let big = spec.mouth == .bigOpen
        let w = (big ? 0.125 : 0.085) * ms, d = (big ? 0.15 : 0.085) * ms
        let top = my + d * 0.3
        let p = CGMutablePath()
        p.move(to: CGPoint(x: -w, y: top))
        p.addQuadCurve(to: CGPoint(x: w, y: top), control: CGPoint(x: 0, y: top - d * 0.25))
        p.addCurve(to: CGPoint(x: 0, y: top - d), control1: CGPoint(x: w * 1.02, y: top - d * 0.55), control2: CGPoint(x: w * 0.6, y: top - d))
        p.addCurve(to: CGPoint(x: -w, y: top), control1: CGPoint(x: -w * 0.6, y: top - d), control2: CGPoint(x: -w * 1.02, y: top - d * 0.55))
        p.closeSubpath()
        fillPath(p, look.mouthDark)
        canvas.saveGState()
        canvas.addPath(p); canvas.clip()
        // tongue
        canvas.fillEllipse(center: CGPoint(x: w * 0.12, y: top - d * 0.98), rx: w * 0.62, ry: d * 0.48, color: look.tongue.cg)
        canvas.fillEllipse(center: CGPoint(x: w * 0.12, y: top - d * 0.98), rx: w * 0.62, ry: d * 0.48, color: RGB(0xFF9CC0).cg(0.0))
        // upper teeth strip
        if big {
            let t = CGMutablePath()
            t.addRoundedRect(in: CGRect(x: -w * 0.62, y: top - d * 0.2, width: w * 1.24, height: d * 0.22), cornerWidth: d * 0.08, cornerHeight: d * 0.08)
            fillPath(t, RGB(0xFFF6FA))
        }
        canvas.restoreGState()
        // lip line
        canvas.addPath(p)
        canvas.setLineWidth(0.01 * ms)
        canvas.setLineJoin(.round)
        canvas.setStrokeColor(look.mouthDark.scaled(0.8).cg)
        canvas.strokePath()
    case .frown:
        let w = 0.07 * ms, d = 0.04 * ms
        let p = CGMutablePath()
        p.move(to: CGPoint(x: -w, y: my - d * 0.5))
        p.addQuadCurve(to: CGPoint(x: w, y: my - d * 0.5), control: CGPoint(x: 0, y: my + d * 1.5))
        canvas.addPath(p)
        canvas.setLineWidth(0.026 * ms)
        canvas.setLineCap(.round)
        canvas.setStrokeColor(look.mouthDark.cg)
        canvas.strokePath()
    case .grumble:
        // grumpy pout: a wide downturned mouth with a little tooth poking up
        let w = 0.1 * ms, d = 0.06 * ms
        let p = CGMutablePath()
        p.move(to: CGPoint(x: -w, y: my - d * 0.55))
        p.addCurve(to: CGPoint(x: w, y: my - d * 0.55), control1: CGPoint(x: -w * 0.5, y: my + d * 1.1), control2: CGPoint(x: w * 0.5, y: my + d * 1.1))
        p.addCurve(to: CGPoint(x: -w, y: my - d * 0.55), control1: CGPoint(x: w * 0.45, y: my + d * 0.25), control2: CGPoint(x: -w * 0.45, y: my + d * 0.25))
        p.closeSubpath()
        fillPath(p, look.mouthDark)
        canvas.saveGState(); canvas.addPath(p); canvas.clip()
        let t = CGMutablePath()
        t.move(to: CGPoint(x: w * 0.18, y: my - d * 0.2))
        t.addLine(to: CGPoint(x: w * 0.42, y: my - d * 0.2))
        t.addLine(to: CGPoint(x: w * 0.31, y: my + d * 0.55))
        t.closeSubpath()
        fillPath(t, RGB(0xFFF4EC))
        canvas.restoreGState()
    case .none: break
    }

    // Painted closed eyes
    func happyEye(_ sx: Double) {
        let c = CGPoint(x: sx * look.eyeX, y: look.eyeY - 0.02)
        let w = look.eyeR.x * 0.95, h = look.eyeR.y * 0.55
        let p = CGMutablePath()
        p.move(to: CGPoint(x: c.x - w, y: c.y - h * 0.35))
        p.addQuadCurve(to: CGPoint(x: c.x + w, y: c.y - h * 0.35), control: CGPoint(x: c.x, y: c.y + h * 1.6))
        canvas.addPath(p)
        canvas.setLineWidth(0.042)
        canvas.setLineCap(.round)
        canvas.setStrokeColor(look.mouthDark.scaled(0.7).cg)
        canvas.strokePath()
    }
    switch spec.eyes {
    case .happyClosed: happyEye(-1); happyEye(1)
    case .winkLeft: happyEye(-1)
    case .winkRight: happyEye(1)
    case .open: break
    }

    let face = Pixels(canvas.makeImage()!)

    // Body texture: u = azimuth (front at 0.5), v = pole to pole (row 0 = top pole).
    let tw = 4096, th = 2048
    let tex = Pixels(w: tw, h: th)
    for row in 0..<th {
        let v = 1 - (Double(row) + 0.5) / Double(th)
        let (r, y) = profile(v)
        let t = clamp01(y / look.H)
        // subtle vertical tone: slightly brighter crown, slightly deeper base
        let baseCol = look.base.mix(look.shade, 0.16 * (1 - smoothstep(0.0, 0.45, t))).mix(look.glow, 0.03 * smoothstep(0.55, 1.0, t))
        for col in 0..<tw {
            let u = (Double(col) + 0.5) / Double(tw)
            var cr = baseCol.r, cg = baseCol.g, cb = baseCol.b
            let du = abs(u - 0.5)
            if du < 0.3 {
                let phi = 2 * Double.pi * (u - 0.5)
                let x = r * sin(phi)
                let px = Int((x - x0) * s), py = cw - 1 - Int((y - y0) * s)
                if px >= 0 && px < cw && py >= 0 && py < cw {
                    let i = (py * cw + px) * 4
                    let a = Double(face.data[i + 3]) / 255 * (1 - smoothstep(0.2, 0.28, du))
                    if a > 0 {
                        let fa = Double(face.data[i + 3]) / 255
                        let fr = Double(face.data[i]) / 255 / fa, fg = Double(face.data[i + 1]) / 255 / fa, fb = Double(face.data[i + 2]) / 255 / fa
                        cr = cr + (fr - cr) * a; cg = cg + (fg - cg) * a; cb = cb + (fb - cb) * a
                    }
                }
            }
            let i = (row * tw + col) * 4
            tex.data[i] = UInt8(clamp01(cr) * 255); tex.data[i + 1] = UInt8(clamp01(cg) * 255)
            tex.data[i + 2] = UInt8(clamp01(cb) * 255); tex.data[i + 3] = 255
        }
    }
    return tex.image()
}

// MARK: - Builder

/// Builds a character with its base center at the origin, facing +Z.
func makeCharacter(_ spec: CharSpec) -> SCNNode {
    let look = BreedLook.of(spec.breed, hue: spec.hue)
    let profile = look.profile()
    let H = look.H
    let sq = spec.squash, inv = 1 / sqrt(sq)
    let lean = spec.lean, leanZ = spec.leanZ
    let deform: (V3) -> V3 = { q in
        let t = q.y / H
        var p = V3(q.x * inv, q.y * sq, q.z * inv)
        p.x += lean * H * t * t
        p.z += leanZ * H * t * t
        return p
    }
    let base = lathe(profile)
    let body = lathe(profile, deform: deform)
    let root = SCNNode()

    let tex = paintFaceTexture(spec, look, profile: profile)
    let skin = Mat.jelly(base: look.base, shade: look.shade, glow: look.glow, rim: look.rim, texture: tex)
    skin.setValue(paintFaceTexture(spec, look, profile: profile, mono: true), forKey: "monoTexture")
    let plainSkin = Mat.jelly(base: look.base, shade: look.shade, glow: look.glow, rim: look.rim)
    root.addChildNode(node(body.geometry(nu: 160, nv: 120), skin))

    let white = Mat.pbr(RGB(0xFDFDFF), rough: 0.25, coat: 1, coatRough: 0.03, emission: RGB(0xFFFFFF), emissionK: 0.06)
    white.name = "eyewhite"
    let pupilMat = Mat.pbr(RGB(0x160C26), rough: 0.18, coat: 1, coatRough: 0.02)
    pupilMat.name = "ink"
    let shine = Mat.emissive(Pal.white)
    shine.name = "shine"
    let browMat = Mat.pbr(spec.breed == .grumpling ? Pal.brow : RGB(0x2E1446), rough: 0.35, coat: 0.6)
    browMat.name = "ink"

    func place(_ x: Double, _ y: Double) -> (p: V3, n: V3, u: Double, v: Double) {
        let f = base.frontPoint(x: x, y: y)
        return (body.p(f.u, f.v), body.normal(f.u, f.v), f.u, f.v)
    }

    // Eyes
    var eyeNodes: [(SCNNode, Double)] = []
    let er = look.eyeR
    for side in [-1.0, 1.0] {
        let painted = spec.eyes == .happyClosed || (spec.eyes == .winkLeft && side < 0) || (spec.eyes == .winkRight && side > 0)
        let at = place(side * look.eyeX, look.eyeY)
        let eye = SCNNode()
        eye.simdPosition = f3(at.p - at.n * er.z * 0.42)
        orient(eye, forward: at.n)
        root.addChildNode(eye)
        eyeNodes.append((eye, side))
        if painted { continue }
        eye.addChildNode(node(SCNSphere(radius: 1), white).scaled(er))
        // pupil
        let pr = er.x * 0.62 * spec.pupil
        let lx = spec.lookX * er.x * 0.32, ly = spec.lookY * er.y * 0.3 - er.y * 0.06
        let zf = er.z * sqrt(max(0.05, 1 - pow(lx / er.x, 2) - pow(ly / er.y, 2)))
        let pupil = node(SCNSphere(radius: 1), pupilMat, at: V3(lx, ly, zf - pr * 0.22)).scaled(V3(pr, pr * 1.12, pr * 0.42))
        eye.addChildNode(pupil)
        let s1 = node(SCNSphere(radius: pr * 0.30), shine, at: V3(lx - pr * 0.34, ly + pr * 0.42, zf + pr * 0.16))
        let s2 = node(SCNSphere(radius: pr * 0.13), shine, at: V3(lx + pr * 0.38, ly - pr * 0.40, zf + pr * 0.14))
        eye.addChildNode(s1); eye.addChildNode(s2)
        // upper lid
        if spec.lid > 0.01 {
            let cut = 1 - 2 * spec.lid
            let v0 = (asin(max(-1, min(1, cut))) + Double.pi / 2) / Double.pi
            let lidSurf = superellipsoid(a: er.x * 1.07, b: er.y * 1.07, c: er.z * 1.18, n: 2)
            let lidMat = plainSkin.copy() as! SCNMaterial
            lidMat.isDoubleSided = true
            let lid = node(lidSurf.geometry(nu: 64, nv: 32, v0: v0, v1: 1), lidMat)
            lid.simdPosition = SIMD3<Float>(0, 0, Float(er.z * 0.05))
            lid.eulerAngles.z = CGFloat(-side * spec.lidTilt * .pi / 180)
            eye.addChildNode(lid)
        }
    }

    // Brows
    if let tilt = spec.browTilt {
        let grump = spec.breed == .grumpling
        for side in [-1.0, 1.0] {
            let by = look.eyeY + er.y * (grump ? 0.72 : 1.18) + spec.browLift
            let at = place(side * look.eyeX * (grump ? 0.95 : 1.0), by)
            let holder = SCNNode()
            holder.simdPosition = f3(at.p + at.n * (grump ? 0.035 : 0.012))
            orient(holder, forward: at.n)
            let cap = SCNCapsule(capRadius: grump ? 0.034 : 0.02, height: grump ? 0.21 : 0.13)
            let b = node(cap, browMat)
            b.eulerAngles.z = CGFloat(.pi / 2 + side * tilt * .pi / 180)
            holder.addChildNode(b)
            root.addChildNode(holder)
        }
    }

    // Glasses
    if spec.glasses {
        let frame = Mat.pbr(RGB(0x14101C), rough: 0.22, metal: 0.3, coat: 1)
        frame.name = "ink"
        let R = er.y * 1.12
        var inner: [V3] = [], outer: [V3] = []
        for (eye, side) in eyeNodes {
            let ring = node(SCNTorus(ringRadius: R, pipeRadius: 0.0145), frame, at: V3(0, -0.004, er.z * 0.78))
            (ring.geometry as? SCNTorus)?.ringSegmentCount = 96
            (ring.geometry as? SCNTorus)?.pipeSegmentCount = 24
            ring.eulerAngles.x = .pi / 2
            eye.addChildNode(ring)
            // lens: barely-there unlit tint plus a cartoon glint (PBR glass would haze the eyes)
            let lensMat = Mat.unlit(RGB(0xE8FFFF), alpha: 0.07)
            lensMat.name = "glass"
            let disc = SCNCylinder(radius: CGFloat(R * 0.98), height: 0.002)
            disc.radialSegmentCount = 64
            let lens = node(disc, lensMat, at: V3(0, -0.004, er.z * 0.86))
            lens.eulerAngles.x = .pi / 2
            eye.addChildNode(lens)
            let glintMat = Mat.unlit(Pal.white, alpha: 0.6)
            glintMat.name = "glass"
            for (k, (len, off)) in [(0.5, 0.0), (0.22, 0.2)].enumerated() {
                let bar = SCNCapsule(capRadius: CGFloat(R * (k == 0 ? 0.075 : 0.06)), height: CGFloat(R * len))
                let gn = node(bar, glintMat, at: V3(-R * (0.5 - off * 0.55) , R * (0.42 + off * 0.42), er.z * 0.86 + 0.004))
                gn.scale = SCNVector3(1, 1, 0.15)
                gn.eulerAngles.z = -0.75
                eye.addChildNode(gn)
            }
            let t = eye.simdWorldTransform
            func w(_ p: V3) -> V3 { let r = t * SIMD4<Float>(Float(p.x), Float(p.y), Float(p.z), 1); return V3(Double(r.x), Double(r.y), Double(r.z)) }
            inner.append(w(V3(-side * R, R * 0.12, er.z * 0.78)))
            outer.append(w(V3(side * R, R * 0.12, er.z * 0.78)))
        }
        // bridge
        let a = inner[0], b = inner[1]
        let mid = (a + b) / 2 + V3(0, 0.012, 0.01)
        for (p, q) in [(a, mid), (mid, b)] {
            let seg = node(SCNCapsule(capRadius: 0.0125, height: simd_length(q - p) + 0.025), frame, at: (p + q) / 2)
            orientY(seg, q - p)
            root.addChildNode(seg)
        }
        // temples hug the head surface from the rim's outer edge toward the ear
        for (i, o) in outer.enumerated() {
            let side = i == 0 ? -1.0 : 1.0
            let f = base.frontPoint(x: side * look.eyeX * 1.9, y: look.eyeY + 0.03)
            var pts: [V3] = [o]
            let steps = 8
            for k in 1...steps {
                let u = f.u + (0.5 + side * 0.24 - f.u) * Double(k) / Double(steps)
                pts.append(body.p(u, f.v) + body.normal(u, f.v) * 0.014)
            }
            for k in 0..<(pts.count - 1) {
                let a = pts[k], b = pts[k + 1]
                let seg = node(SCNCapsule(capRadius: 0.011, height: simd_length(b - a) + 0.022), frame, at: (a + b) / 2)
                orientY(seg, b - a)
                root.addChildNode(seg)
            }
        }
    }

    // Bow tie
    if spec.bowTie {
        let at = place(0, 0.235)
        let bow = SCNNode()
        bow.simdPosition = f3(at.p + at.n * 0.01)
        orient(bow, forward: at.n)
        let satin = Mat.pbr(Pal.violet, rough: 0.3, coat: 1, coatRough: 0.08)
        satin.name = "bow"
        let knotMat = Mat.pbr(Pal.purple.mix(Pal.violet, 0.4), rough: 0.3, coat: 1)
        knotMat.name = "bow"
        for side in [-1.0, 1.0] {
            let p = NSBezierPath()
            p.move(to: NSPoint(x: 0, y: 0.022))
            p.curve(to: NSPoint(x: side * 0.125, y: 0.07), controlPoint1: NSPoint(x: side * 0.05, y: 0.05), controlPoint2: NSPoint(x: side * 0.09, y: 0.085))
            p.curve(to: NSPoint(x: side * 0.125, y: -0.07), controlPoint1: NSPoint(x: side * 0.155, y: 0.03), controlPoint2: NSPoint(x: side * 0.155, y: -0.03))
            p.curve(to: NSPoint(x: 0, y: -0.022), controlPoint1: NSPoint(x: side * 0.09, y: -0.085), controlPoint2: NSPoint(x: side * 0.05, y: -0.05))
            p.close()
            p.flatness = 0.002
            let shp = SCNShape(path: p, extrusionDepth: 0.045)
            shp.chamferRadius = 0.018
            let wing = node(shp, satin)
            wing.eulerAngles.y = CGFloat(side * 0.25)
            bow.addChildNode(wing)
        }
        let knot = SCNBox(width: 0.06, height: 0.07, length: 0.07, chamferRadius: 0.026)
        bow.addChildNode(node(knot, knotMat, at: V3(0, 0, 0.012)))
        root.addChildNode(bow)
    }

    // Arms
    for a in spec.arms {
        // find v at attach height on the base profile
        var bestV = 0.5, bestD = Double.infinity
        for i in 0...400 {
            let v = Double(i) / 400
            let d = abs(profile(v).1 - a.attach * H)
            if d < bestD && v > 0.15 && v < 0.9 { bestD = d; bestV = v }
        }
        let u = 0.5 + a.side * 0.225
        let p = body.p(u, bestV), n = body.normal(u, bestV)
        let e = a.elevation * .pi / 180, fw = a.forward * .pi / 180
        let dir = V3(a.side * cos(e) * cos(fw), sin(e), cos(e) * sin(fw))
        let r0 = a.r0, r1 = a.r1, L = a.length
        let arm = lathe({ v in
            let th = -Double.pi / 2 + Double.pi * v
            let s = sin(th), c = max(0, cos(th))
            let t = (s + 1) / 2
            let r = (r0 + (r1 - r0) * smoothstep(0.1, 0.9, t)) * pow(c, 0.85)
            return (r, L * t)
        })
        let an = node(arm.geometry(nu: 48, nv: 40), plainSkin)
        an.simdPosition = f3(p - n * r0 * 0.9)
        orientY(an, dir)
        root.addChildNode(an)
    }

    // Horns
    if spec.horns {
        let hornMat = Mat.jelly(base: Pal.coralShade.mix(Pal.coral, 0.25), shade: RGB(0x8E2416), glow: RGB(0xFF9A7A), rim: RGB(0xFFC2A8), glowK: 0.15)
        for side in [-1.0, 1.0] {
            let u = 0.5 + side * 0.07, v = 0.84
            let p = body.p(u, v), n = body.normal(u, v)
            let horn = lathe({ v in
                // nubby rounded cone: wide base, soft dome tip
                let th = -Double.pi / 2 + Double.pi * v
                let s = sin(th), c = max(0, cos(th))
                let t = (s + 1) / 2
                let r = 0.062 * pow(c, 0.9) * (1 - 0.55 * t)
                return (r, 0.105 * t)
            })
            let hn = node(horn.geometry(nu: 40, nv: 30), hornMat)
            hn.simdPosition = f3(p - n * 0.02)
            orientY(hn, simd_normalize(n + V3(side * 0.35, 0.4, 0)))
            root.addChildNode(hn)
        }
    }

    // Sweat drop
    if spec.sweat {
        let drop = lathe({ v in
            let th = -Double.pi / 2 + Double.pi * v
            let s = sin(th), c = max(0, cos(th))
            let r = c * (1 - 0.85 * smoothstep(-0.1, 1.0, s)) * 0.05
            return (r, (s > 0 ? s * 0.11 : s * 0.05))
        })
        let m = Mat.pbr(RGB(0x9FE8FF), rough: 0.05, coat: 1, emission: RGB(0x3DB7FF), emissionK: 0.25)
        let at = place(look.W * 0.62, look.eyeY + 0.2)
        let d = node(drop.geometry(nu: 40, nv: 30), m)
        d.simdPosition = f3(at.p + at.n * 0.07 + V3(0.03, 0, 0))
        d.eulerAngles.z = 0.25
        root.addChildNode(d)
    }

    root.scale = SCNVector3(spec.height, spec.height, spec.height)
    return root
}
