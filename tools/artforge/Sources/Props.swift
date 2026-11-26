// ArtForge — props: Gumball Blaster, Grump Fort, Power Hoop, chests, coins.

import AppKit
import CoreText
import SceneKit
import simd

// MARK: - Shared materials

enum Mats {
    static func gold() -> SCNMaterial { let m = Mat.pbr(Pal.gold, rough: 0.26, metal: 0.5, coat: 1, coatRough: 0.06, emission: Pal.orange, emissionK: 0.06); m.name = "gold"; return m }
    static func goldDark() -> SCNMaterial { Mat.pbr(Pal.orange, rough: 0.3, metal: 0.5, coat: 1, coatRough: 0.08) }
    static func candyPink(_ tex: CGImage? = nil) -> SCNMaterial {
        let m = Mat.pbr(Pal.pink, rough: 0.3, coat: 1, coatRough: 0.04)
        if let t = tex { m.diffuse.contents = t }
        return m
    }
    static func rubber() -> SCNMaterial { Mat.pbr(RGB(0x2E1560), rough: 0.5, coat: 0.5, coatRough: 0.2) }
}

func torus(_ ring: Double, _ pipe: Double, _ m: SCNMaterial) -> SCNNode {
    let t = SCNTorus(ringRadius: CGFloat(ring), pipeRadius: CGFloat(pipe))
    t.ringSegmentCount = 96
    t.pipeSegmentCount = 32
    return node(t, m)
}

func sphereNode(_ r: Double, _ m: SCNMaterial, at p: V3 = .zero) -> SCNNode {
    let s = SCNSphere(radius: CGFloat(r))
    s.segmentCount = 64
    return node(s, m, at: p)
}

/// Rounded disc (axis = local Y): superellipse profile, radius r, thickness t; larger n = flatter faces.
func roundedDisc(r: Double, t: Double, n: Double = 5) -> Surface {
    lathe { v in
        let th = -Double.pi / 2 + Double.pi * v
        let s = sin(th), c = max(0, cos(th))
        return (r * pow(c, 2 / n), t / 2 * (s < 0 ? -1 : 1) * pow(abs(s), 2 / n))
    }
}

// MARK: - Gumball Blaster

func blasterBodyTexture() -> CGImage {
    // UV: u around (front = 0.5), v bottom -> top (row 0 = top). Lighter candy band with white dots.
    let w = 2048, h = 1024
    return draw(w, h, opaque: true) { c in
        c.setFillColor(Pal.pink.cg); c.fill(CGRect(x: 0, y: 0, width: w, height: h))
        // band between v = 0.36 .. 0.62 (CG y = v * h)
        let band = CGRect(x: 0, y: Double(h) * 0.36, width: Double(w), height: Double(h) * 0.26)
        c.setFillColor(RGB(0xFF7DBE).cg); c.fill(band)
        c.setFillColor(Pal.white.cg)
        let cols = 22
        for i in 0..<cols {
            for j in 0..<2 {
                let x = (Double(i) + (j == 0 ? 0.25 : 0.75)) / Double(cols) * Double(w)
                let y = band.minY + band.height * (j == 0 ? 0.32 : 0.68)
                c.fillEllipse(in: CGRect(x: x - 16, y: y - 22, width: 32, height: 44))
            }
        }
    }
}

func makeBlaster(withJellies: Bool = true, withDome: Bool = true, withCarriage: Bool = true, barrelScale: Double = 1, barrelPitch: Double = -0.16, seed: UInt64 = 11) -> SCNNode {
    let root = SCNNode()
    let gold = Mats.gold()
    let pinkTex = Mats.candyPink(blasterBodyTexture())
    let pink = Mats.candyPink()
    let rubber = Mats.rubber()
    let chassisMat = Mat.pbr(RGB(0x3B1C7A), rough: 0.35, coat: 1, coatRough: 0.1)

    if withCarriage {
    // chassis slab
    let chassis = superellipsoid(a: 0.78, b: 0.13, c: 0.62, n: 5)
    root.addChildNode(node(chassis.geometry(nu: 96, nv: 48), chassisMat, at: V3(0, 0.42, 0)))

    // wheels (axis along x)
    for sx in [-1.0, 1.0] {
        for sz in [-1.0, 1.0] {
            let wheel = SCNNode()
            wheel.simdPosition = f3(V3(sx * 0.74, 0.31, sz * 0.43))
            let tire = torus(0.2, 0.115, rubber)
            tire.eulerAngles.z = .pi / 2
            wheel.addChildNode(tire)
            let hub = node(roundedDisc(r: 0.185, t: 0.27, n: 5).geometry(nu: 64, nv: 32), gold)
            hub.eulerAngles.z = .pi / 2
            wheel.addChildNode(hub)
            let cap = sphereNode(0.08, pink, at: V3(sx * 0.13, 0, 0))
            cap.scale = SCNVector3(0.6, 1, 1)
            wheel.addChildNode(cap)
            for k in 0..<5 {
                let a = Double(k) / 5 * 2 * .pi
                wheel.addChildNode(sphereNode(0.024, Mats.goldDark(), at: V3(sx * 0.135, 0.13 * sin(a), 0.13 * cos(a))))
            }
            root.addChildNode(wheel)
        }
    }
    }

    // candy body: rounded drum
    let body = lathe { v in
        let th = -Double.pi / 2 + Double.pi * v
        let s = sin(th), c = max(0, cos(th))
        let r = 0.6 * pow(c, 2 / 3.6) * (1 - 0.06 * max(0, s))
        let y = 0.42 * (s < 0 ? -1 : 1) * pow(abs(s), 2 / 3.6)
        return (r, y)
    }
    root.addChildNode(node(body.geometry(nu: 128, nv: 64), pinkTex, at: V3(0, 0.98, 0)))
    // gold trim rings
    root.addChildNode(torus(0.56, 0.05, gold).at(V3(0, 0.66, 0)))
    let topRing = torus(0.47, 0.06, gold).at(V3(0, 1.38, 0))
    root.addChildNode(topRing)

    // glass dome with jellies
    let domeY = 1.72, domeR = 0.5
    if withDome {
        let dome = sphereNode(domeR, Mat.glass(alpha: 0.1, edgeAlpha: 0.7), at: V3(0, domeY, 0))
        dome.renderingOrder = 10
        root.addChildNode(dome)
        root.addChildNode(sphereNode(0.07, gold, at: V3(0, domeY + domeR + 0.03, 0)))
        root.addChildNode(torus(0.06, 0.025, gold).at(V3(0, domeY + domeR - 0.005, 0)))
    }
    if withJellies && withDome {
        var rng = RNG(seed)
        var placed: [V3] = []
        var tries = 0
        while placed.count < 15 && tries < 4000 {
            tries += 1
            let h = rng.range(0.19, 0.25)
            let p = V3(rng.range(-0.36, 0.36), rng.range(1.36, 1.85), rng.range(-0.36, 0.36))
            let c = p + V3(0, h * 0.5, 0)
            if simd_length(c - V3(0, domeY, 0)) > domeR - h * 0.62 { continue }
            if placed.contains(where: { simd_length($0 - p) < 0.2 }) { continue }
            placed.append(p)
        }
        placed.sort { $0.y < $1.y }
        for (i, p) in placed.enumerated() {
            var s = CharSpec()
            s.height = 0.22
            s.eyes = [.open, .happyClosed, .open, .winkLeft][i % 4]
            s.mouth = [.openSmile, .smile, .bigOpen][i % 3]
            s.hue = rng.range(-0.6, 0.6)
            s.lookX = rng.range(-0.5, 0.5)
            let j = makeCharacter(s)
            j.simdPosition = f3(p)
            j.eulerAngles = SCNVector3(rng.range(-0.4, 0.4), rng.range(-0.7, 0.7), rng.range(-0.5, 0.5))
            root.addChildNode(j)
        }
    }

    // barrel / chute pointing forward (+Z), tilted up slightly
    let barrel = SCNNode()
    barrel.simdPosition = f3(V3(0, 0.98, 0.35))
    barrel.eulerAngles.x = CGFloat(barrelPitch)
    let bl = 0.5 * barrelScale, br = 0.31 * barrelScale
    let tube = SCNTube(innerRadius: CGFloat(br * 0.78), outerRadius: CGFloat(br), height: CGFloat(bl))
    tube.radialSegmentCount = 96
    let tubeNode = node(tube, pink)
    tube.materials = [pink, Mat.pbr(RGB(0x16062A), rough: 0.85), pink, pink]
    tubeNode.eulerAngles.x = .pi / 2
    tubeNode.simdPosition = f3(V3(0, 0, bl / 2))
    barrel.addChildNode(tubeNode)
    // flared muzzle ring + inner darkness
    barrel.addChildNode(torus(br * 0.98, br * 0.2, gold).at(V3(0, 0, bl)).euler(.pi / 2, 0, 0))
    barrel.addChildNode(torus(br * 1.0, br * 0.12, gold).at(V3(0, 0, bl * 0.45)).euler(.pi / 2, 0, 0))
    let inner = SCNNode(geometry: SCNCylinder(radius: CGFloat(br * 0.8), height: 0.01))
    inner.geometry?.materials = [Mat.pbr(RGB(0x0E0420), rough: 0.9)]
    inner.eulerAngles.x = .pi / 2
    inner.simdPosition = f3(V3(0, 0, bl * 0.55))
    barrel.addChildNode(inner)
    root.addChildNode(barrel)

    // gumball-machine crank on the right side
    if withCarriage {
    let crank = SCNNode()
    crank.simdPosition = f3(V3(0.6, 1.0, 0.05))
    let plate = node(roundedDisc(r: 0.13, t: 0.06, n: 4).geometry(nu: 48, nv: 24), gold)
    plate.eulerAngles.z = .pi / 2
    crank.addChildNode(plate)
    let arm = node(SCNCapsule(capRadius: 0.035, height: 0.26), gold, at: V3(0.05, 0.08, 0))
    arm.eulerAngles.x = 0
    crank.addChildNode(arm)
    crank.addChildNode(sphereNode(0.06, pink, at: V3(0.08, 0.2, 0)))
    root.addChildNode(crank)
    }
    return root
}

// MARK: - Grump Fort

func roofTileTexture() -> CGImage {
    let w = 1024, h = 1024
    return draw(w, h, opaque: true) { c in
        c.setFillColor(Pal.purpleDeep.cg); c.fill(CGRect(x: 0, y: 0, width: w, height: h))
        let rows = 9, cols = 14
        let rh = Double(h) / Double(rows), cw = Double(w) / Double(cols)
        // draw from the bottom of the texture (cone base) upward so upper rows overlap lower ones
        for r in 0..<rows {
            let y0 = Double(r) * rh
            let off = r % 2 == 0 ? 0 : cw / 2
            for k in -1...cols {
                let x0 = Double(k) * cw + off
                let p = CGMutablePath()
                p.move(to: CGPoint(x: x0, y: y0 + rh * 1.25))
                p.addLine(to: CGPoint(x: x0, y: y0 + cw * 0.5))
                p.addArc(center: CGPoint(x: x0 + cw / 2, y: y0 + cw * 0.5), radius: cw / 2, startAngle: .pi, endAngle: 0, clockwise: false)
                p.addLine(to: CGPoint(x: x0 + cw, y: y0 + rh * 1.25))
                p.closeSubpath()
                c.saveGState()
                c.addPath(p); c.clip()
                let g = gradient([(0, Pal.purple.cg), (0.45, Pal.violet.cg), (1, RGB(0x9C7BFF).cg)])
                c.drawLinearGradient(g, start: CGPoint(x: 0, y: y0), end: CGPoint(x: 0, y: y0 + rh * 1.25), options: [])
                c.restoreGState()
                c.addPath(p)
                c.setStrokeColor(Pal.purpleDeep.cg)
                c.setLineWidth(5)
                c.strokePath()
            }
        }
    }
}

func flagNode(length L: Double = 0.8, height H: Double = 0.52, color: RGB = Pal.coral) -> SCNNode {
    let s = Surface { u, v in
        let x = u * L
        let y = (v - 0.5) * H * (1 - 0.35 * u)
        let z = 0.1 * sin(u * Double.pi * 2.0) * u + 0.025 * sin(v * 3)
        return V3(x, y, z)
    }
    let m = Mat.pbr(color, rough: 0.45, coat: 0.4)
    m.isDoubleSided = true
    let g = s.geometry(nu: 40, nv: 16)
    return node(g, m)
}

func makeFort(seed: UInt64 = 5) -> SCNNode {
    let root = SCNNode()
    var rng = RNG(seed)
    let coralStones = [RGB(0xEE6646), RGB(0xE35A3E), RGB(0xF2775A), RGB(0xDB5238)].map { Mat.pbr($0, rough: 0.5, coat: 0.35, coatRough: 0.2) }
    let maroonStones = [RGB(0xB5392C), RGB(0xA33025), RGB(0xC2452F), RGB(0x962A22)].map { Mat.pbr($0, rough: 0.5, coat: 0.35, coatRough: 0.2) }
    let trimStone = Mat.pbr(RGB(0xFF9A72), rough: 0.45, coat: 0.4, coatRough: 0.2)
    let dark = Mat.pbr(RGB(0x1A0A2E), rough: 0.8)
    let gold = Mats.gold()

    func block(_ w: Double, _ h: Double, _ d: Double, _ m: SCNMaterial, at p: V3, chamfer: Double = 0.06) -> SCNNode {
        let b = SCNBox(width: CGFloat(w), height: CGFloat(h), length: CGFloat(d), chamferRadius: CGFloat(min(chamfer, min(w, h) * 0.4)))
        b.chamferSegmentCount = 4
        return node(b, m, at: p)
    }

    // --- main wall
    let wallW = 4.7, wallH = 3.1, wallD = 0.8, course = 0.345
    let courses = Int(wallH / course)
    let archW = 1.6, archBase = 0.0, archSpring = 1.0
    let archR = archW / 2
    func insideArch(_ x: Double, _ y0: Double, _ y1: Double, _ w: Double) -> Bool {
        // true if a block spanning [x - w/2, x + w/2] x [y0, y1] intersects the gate opening (+ frame)
        let r = archR + 0.16
        let xl = x - w / 2, xr = x + w / 2
        if xr < -r || xl > r { return false }
        if y0 > archSpring + r { return false }
        if y1 <= archSpring { return true }
        let nearest = max(xl, min(0, xr))
        return y0 < archSpring + sqrt(max(0, r * r - nearest * nearest))
    }
    for k in 0..<courses {
        let y = Double(k) * course + course / 2
        var x = -wallW / 2 - (k % 2 == 0 ? 0 : 0.28)
        while x < wallW / 2 {
            let bw = rng.range(0.5, 0.78)
            let cx = x + bw / 2
            let x0 = max(-wallW / 2, x), x1 = min(wallW / 2, x + bw)
            let w = x1 - x0
            if w > 0.12 && !insideArch((x0 + x1) / 2, y - course / 2, y + course / 2, w) {
                let m = coralStones[Int(rng.next() * 4) % 4]
                root.addChildNode(block(w - 0.03, course - 0.03, wallD + rng.range(-0.03, 0.03), m,
                                        at: V3((x0 + x1) / 2, y, rng.range(-0.015, 0.02))))
            }
            _ = cx
            x += bw
        }
    }
    // core behind the wall (hides gaps)
    root.addChildNode(block(wallW - 0.1, wallH - 0.05, wallD - 0.14, maroonStones[3], at: V3(0, wallH / 2, -0.01)))
    // merlons
    for i in 0..<6 {
        let x = -1.85 + Double(i) * 0.74
        root.addChildNode(block(0.48, 0.42, wallD * 0.92, coralStones[i % 4], at: V3(x, wallH + 0.2, 0), chamfer: 0.08))
    }
    // walkway lip
    root.addChildNode(block(wallW + 0.1, 0.12, wallD + 0.12, maroonStones[0], at: V3(0, wallH - 0.02, 0), chamfer: 0.05))

    // --- gate mouth: dark opening, stone frame, portcullis with teeth
    let mouthPath = NSBezierPath()
    mouthPath.move(to: NSPoint(x: -archR, y: archBase))
    mouthPath.line(to: NSPoint(x: -archR, y: archSpring))
    mouthPath.appendArc(withCenter: NSPoint(x: 0, y: archSpring), radius: CGFloat(archR), startAngle: 180, endAngle: 0, clockwise: true)
    mouthPath.line(to: NSPoint(x: archR, y: archBase))
    mouthPath.close()
    mouthPath.flatness = 0.002
    let mouth = SCNShape(path: mouthPath, extrusionDepth: 0.3)
    root.addChildNode(node(mouth, dark, at: V3(0, 0, wallD / 2 - 0.26)))
    // voussoirs
    let nv = 9
    for i in 0..<nv {
        let a = Double.pi * (Double(i) + 0.5) / Double(nv)
        let rr = archR + 0.11
        let b = block(0.24, 0.3, wallD + 0.1, i == nv / 2 ? trimStone : coralStones[i % 4], at: V3(rr * cos(a), archSpring + rr * sin(a), 0.03), chamfer: 0.06)
        b.eulerAngles.z = CGFloat(a - Double.pi / 2)
        if i == nv / 2 { b.scale = SCNVector3(1.35, 1.25, 1.05) }
        root.addChildNode(b)
    }
    for side in [-1.0, 1.0] {
        for j in 0..<3 {
            let y = 0.17 + Double(j) * 0.32
            root.addChildNode(block(0.26, 0.29, wallD + 0.1, coralStones[(j + 1) % 4], at: V3(side * (archR + 0.12), y, 0.03)))
        }
    }
    // portcullis (raised halfway) with tooth spikes
    let iron = Mats.gold()
    let toothMat = Mat.pbr(RGB(0xFFF3E6), rough: 0.3, coat: 1)
    let gateBottom = 0.72
    let barXs = stride(from: -0.6, through: 0.601, by: 0.2).map { $0 }
    for x in barXs {
        let top = archSpring + sqrt(max(0, archR * archR - x * x)) - 0.02
        let h = top - gateBottom
        let bar = node(SCNCylinder(radius: 0.04, height: CGFloat(h)), iron, at: V3(x, gateBottom + h / 2, wallD / 2 - 0.04))
        root.addChildNode(bar)
        // tooth
        let tooth = SCNCone(topRadius: 0.015, bottomRadius: 0.095, height: 0.3)
        let t = node(tooth, toothMat, at: V3(x, gateBottom - 0.11, wallD / 2 - 0.04))
        t.eulerAngles.z = .pi
        root.addChildNode(t)
    }
    for y in [gateBottom + 0.05, gateBottom + 0.42] {
        let w = 2 * sqrt(max(0, archR * archR - max(0, y - archSpring) * max(0, y - archSpring))) - 0.06
        let hb = node(SCNCapsule(capRadius: 0.038, height: CGFloat(w)), iron, at: V3(0, y, wallD / 2 - 0.02))
        hb.eulerAngles.z = .pi / 2
        root.addChildNode(hb)
    }
    // bottom fangs
    for side in [-1.0, 1.0] {
        let f = node(SCNCone(topRadius: 0.012, bottomRadius: 0.11, height: 0.3), toothMat, at: V3(side * 0.42, 0.14, wallD / 2 - 0.02))
        root.addChildNode(f)
    }

    // --- angry window eyes: stone frame, dark recess, glowing iris with a dark pupil, slanted stone brows
    let glowMat = Mat.emissive(RGB(0xFFB43C))
    let glowCore = Mat.emissive(RGB(0xFFE88A))
    let pupilMat = Mat.pbr(RGB(0x220B2E), rough: 0.3, coat: 1)
    for side in [-1.0, 1.0] {
        let cx = side * 0.98, cy = 2.2
        func eyePath(_ s: Double) -> NSBezierPath {
            // inner corner low (angry); outer corner high; rounded bottom
            let p = NSBezierPath()
            let w = 0.46 * s
            p.move(to: NSPoint(x: -side * w, y: 0.02 * s))
            p.curve(to: NSPoint(x: side * w, y: 0.06 * s), controlPoint1: NSPoint(x: -side * w * 0.8, y: -0.36 * s), controlPoint2: NSPoint(x: side * w * 0.9, y: -0.34 * s))
            p.line(to: NSPoint(x: side * w * 0.98, y: 0.3 * s))
            p.line(to: NSPoint(x: -side * w * 0.95, y: 0.08 * s))
            p.close()
            p.flatness = 0.002
            return p
        }
        let frame = SCNShape(path: eyePath(1.22), extrusionDepth: 0.14)
        frame.chamferRadius = 0.045
        root.addChildNode(node(frame, maroonStones[1], at: V3(cx, cy, wallD / 2 + 0.02)))
        let recess = SCNShape(path: eyePath(1.0), extrusionDepth: 0.06)
        root.addChildNode(node(recess, dark, at: V3(cx, cy, wallD / 2 + 0.07)))
        let iris = sphereNode(0.2, glowMat, at: V3(cx - side * 0.04, cy - 0.03, wallD / 2 + 0.1))
        iris.scale = SCNVector3(1.15, 0.95, 0.18)
        root.addChildNode(iris)
        let core = sphereNode(0.13, glowCore, at: V3(cx - side * 0.04, cy - 0.02, wallD / 2 + 0.115))
        core.scale = SCNVector3(1.1, 0.95, 0.15)
        root.addChildNode(core)
        let pupil = sphereNode(0.075, pupilMat, at: V3(cx - side * 0.09, cy - 0.06, wallD / 2 + 0.13))
        pupil.scale = SCNVector3(1, 1.1, 0.35)
        root.addChildNode(pupil)
        // occluding upper part keeps the angry slant crisp: re-draw frame top as a lid stone
        let brow = block(1.2, 0.24, 0.34, maroonStones[2], at: V3(cx + side * 0.02, cy + 0.5, wallD / 2 + 0.1), chamfer: 0.09)
        brow.eulerAngles.z = CGFloat(side * 0.38)
        root.addChildNode(brow)
    }

    // --- towers
    let roofTex = roofTileTexture()
    for side in [-1.0, 1.0] {
        let tx = side * 2.75, tz = -0.1, R = 0.92
        let tower = SCNNode()
        tower.simdPosition = f3(V3(tx, 0, tz))
        let tCourses = 10, th = 0.4
        for k in 0..<tCourses {
            let n = 12
            for i in 0..<n {
                let a = (Double(i) + (k % 2 == 0 ? 0 : 0.5)) / Double(n) * 2 * .pi
                let m = (k + i) % 5 == 0 ? coralStones[i % 4] : maroonStones[(i + k) % 4]
                let b = block(2 * .pi * R / Double(n) - 0.035, th - 0.035, 0.42, m,
                              at: V3((R - 0.19 + rng.range(-0.01, 0.015)) * sin(a), Double(k) * th + th / 2, (R - 0.19) * cos(a)), chamfer: 0.07)
                b.eulerAngles.y = CGFloat(a)
                tower.addChildNode(b)
            }
        }
        let core = SCNCylinder(radius: CGFloat(R - 0.2), height: CGFloat(Double(tCourses) * th))
        tower.addChildNode(node(core, maroonStones[3], at: V3(0, Double(tCourses) * th / 2, 0)))
        // corbel ring
        let topY = Double(tCourses) * th
        let n2 = 14
        for i in 0..<n2 {
            let a = Double(i) / Double(n2) * 2 * .pi
            let b = block(2 * .pi * (R + 0.12) / Double(n2) - 0.03, 0.3, 0.46, coralStones[i % 4],
                          at: V3((R - 0.08) * sin(a), topY + 0.15, (R - 0.08) * cos(a)), chamfer: 0.07)
            b.eulerAngles.y = CGFloat(a)
            tower.addChildNode(b)
        }
        // roof
        let cone = SCNCone(topRadius: 0, bottomRadius: 1.24, height: 1.75)
        cone.radialSegmentCount = 96
        let roofMat = Mat.pbr(Pal.white, rough: 0.35, coat: 1, coatRough: 0.08)
        roofMat.diffuse.contents = roofTex
        roofMat.diffuse.wrapS = .repeat
        roofMat.diffuse.contentsTransform = SCNMatrix4MakeScale(1, 1, 1)
        let roof = node(cone, roofMat, at: V3(0, topY + 0.3 + 0.875, 0))
        tower.addChildNode(roof)
        tower.addChildNode(torus(1.18, 0.085, Mat.pbr(Pal.purple, rough: 0.3, coat: 1)).at(V3(0, topY + 0.33, 0)))
        // finial + flag
        let tipY = topY + 0.3 + 1.75
        tower.addChildNode(sphereNode(0.11, gold, at: V3(0, tipY - 0.02, 0)))
        let pole = node(SCNCylinder(radius: 0.03, height: 0.95), gold, at: V3(0, tipY + 0.45, 0))
        tower.addChildNode(pole)
        tower.addChildNode(sphereNode(0.05, gold, at: V3(0, tipY + 0.94, 0)))
        let flag = flagNode()
        flag.simdPosition = f3(V3(0.02, tipY + 0.64, 0))
        flag.eulerAngles.y = CGFloat(side > 0 ? -0.5 : -0.3)
        tower.addChildNode(flag)
        // tower window (glowing slit)
        let win = NSBezierPath()
        win.move(to: NSPoint(x: -0.13, y: -0.22))
        win.line(to: NSPoint(x: 0.13, y: -0.22))
        win.line(to: NSPoint(x: 0.13, y: 0.08))
        win.appendArc(withCenter: NSPoint(x: 0, y: 0.08), radius: 0.13, startAngle: 0, endAngle: 180)
        win.close()
        win.flatness = 0.002
        let wa = side * 0.55
        let wnode = node(SCNShape(path: win, extrusionDepth: 0.1), glowMat, at: V3(R * sin(wa) * 0.99, 2.45, R * cos(wa) * 0.99))
        wnode.eulerAngles.y = CGFloat(wa)
        tower.addChildNode(wnode)
        let wframe = SCNShape(path: win, extrusionDepth: 0.06)
        let wf = node(wframe, maroonStones[1], at: V3(R * sin(wa) * 0.985, 2.45, R * cos(wa) * 0.985))
        wf.scale = SCNVector3(1.4, 1.3, 1)
        wf.eulerAngles.y = CGFloat(wa)
        tower.addChildNode(wf)
        root.addChildNode(tower)
    }

    return root
}

// MARK: - Generic sweeps

/// Tube swept along a path P(u) lying in a plane with normal `axis`. `wide` stretches the tube along the axis.
func sweep(_ P: @escaping (Double) -> V3, axis: V3, r: Double, wide: Double = 1) -> Surface {
    Surface { u, v in
        let c = P(u)
        let e = 1e-3
        let T = simd_normalize(P(u + e) - P(u - e))
        let N = simd_normalize(simd_cross(T, axis))
        let b = 2 * Double.pi * v
        return c + (N * cos(b) + axis * (sin(b) * wide)) * r
    }
}

func sp(_ x: Double, _ e: Double) -> Double { (x < 0 ? -1 : 1) * pow(abs(x), 2 / e) }

// MARK: - Power Hoop

func filmTexture() -> CGImage {
    draw(512, 512) { c in
        c.radialGlow(center: CGPoint(x: 256, y: 256), radius: 250, color: RGB(0x45E6FF), alpha: 0.5, falloff: [0.18, 0.22, 0.34, 0.6, 1.0])
        c.addEllipse(in: CGRect(x: 6, y: 6, width: 500, height: 500)); c.clip()
        c.setStrokeColor(RGB(0xC8FFFF).cg(0.22))
        c.setLineWidth(2)
        for y in stride(from: 0, to: 512, by: 9) {
            c.move(to: CGPoint(x: 0, y: y)); c.addLine(to: CGPoint(x: 512, y: y))
        }
        c.strokePath()
        for (r, a) in [(170.0, 0.25), (215.0, 0.18)] {
            c.setStrokeColor(RGB(0xE0FFFF).cg(a))
            c.setLineWidth(3)
            c.strokeEllipse(in: CGRect(x: 256 - r, y: 256 - r, width: 2 * r, height: 2 * r))
        }
    }
}

func makeHoop(label: String = "\u{00D7}3", textYaw: Double = 0) -> SCNNode {
    let root = SCNNode()
    let ring = SCNNode()
    ring.simdPosition = f3(V3(0, 1.35, 0))
    root.addChildNode(ring)
    let core = torus(1.0, 0.05, Mat.emissive(RGB(0xE8FFFF)))
    core.eulerAngles.x = .pi / 2
    ring.addChildNode(core)
    let tubeMat = Mat.unlit(RGB(0x10D0FF), alpha: 0.55)
    let tube = torus(1.0, 0.12, tubeMat)
    tube.eulerAngles.x = .pi / 2
    ring.addChildNode(tube)
    let inner = torus(0.84, 0.022, Mat.emissive(RGB(0x8FF8FF)))
    inner.eulerAngles.x = .pi / 2
    ring.addChildNode(inner)
    // emitter clamps
    let clampMat = Mat.pbr(Pal.purple, rough: 0.3, coat: 1)
    for k in 0..<4 {
        let a = Double.pi / 4 + Double(k) * Double.pi / 2
        let cl = SCNNode()
        cl.simdPosition = f3(V3(cos(a), sin(a), 0))
        let body = node(roundedDisc(r: 0.17, t: 0.22, n: 4).geometry(nu: 48, nv: 24), clampMat)
        cl.addChildNode(body)
        cl.addChildNode(torus(0.17, 0.03, Mats.gold()).at(V3(0, 0.1, 0)))
        cl.addChildNode(torus(0.17, 0.03, Mats.gold()).at(V3(0, -0.1, 0)))
        orientY(cl, V3(-sin(a), cos(a), 0))
        ring.addChildNode(cl)
    }
    // holographic film
    let film = SCNPlane(width: 1.9, height: 1.9)
    let fm = SCNMaterial()
    fm.lightingModel = .constant
    fm.diffuse.contents = filmTexture()
    fm.isDoubleSided = true
    fm.blendMode = .add
    fm.writesToDepthBuffer = false
    film.materials = [fm]
    let fn = SCNNode(geometry: film)
    fn.renderingOrder = 5
    ring.addChildNode(fn)
    // hologram label
    let font = gameFont("lilita_one.ttf", size: 1.0)
    let text = SCNText(string: NSAttributedString(string: label, attributes: [.font: font as NSFont]), extrusionDepth: 0.06)
    text.flatness = 0.004
    text.chamferRadius = 0.015
    let tm = Mat.emissive(RGB(0xF2FFFF))
    text.materials = [tm]
    let tn = SCNNode(geometry: text)
    let (mn, mx) = tn.boundingBox
    tn.pivot = SCNMatrix4MakeTranslation((mn.x + mx.x) / 2, (mn.y + mx.y) / 2, 0)
    let tw = Double(mx.x - mn.x)
    tn.scale = SCNVector3(1.05 / tw, 1.05 / tw, 1.05 / tw)
    let holder = SCNNode()
    holder.addChildNode(tn)
    holder.eulerAngles.y = CGFloat(textYaw)
    holder.simdPosition = SIMD3<Float>(0, 0.02, 0.04)
    ring.addChildNode(holder)
    // floor glow pool
    let pool = SCNPlane(width: 3.0, height: 1.6)
    let pm = SCNMaterial()
    pm.lightingModel = .constant
    pm.diffuse.contents = draw(256, 256) { c in
        c.radialGlow(center: CGPoint(x: 128, y: 128), radius: 128, color: RGB(0x3DE8FF), alpha: 0.7, falloff: [1, 0.55, 0.22, 0.06, 0])
    }
    pm.blendMode = .alpha
    pm.writesToDepthBuffer = false
    pool.materials = [pm]
    let pn = SCNNode(geometry: pool)
    pn.eulerAngles.x = -.pi / 2
    pn.simdPosition = SIMD3<Float>(0, 0.002, 0)
    root.addChildNode(pn)
    return root
}

// MARK: - Chest, coins, gems

func plankTexture(base: RGB, groove: RGB, vertical: Bool) -> CGImage {
    let w = 1024, h = 1024
    return draw(w, h, opaque: true) { c in
        c.setFillColor(base.cg); c.fill(CGRect(x: 0, y: 0, width: w, height: h))
        var rng = RNG(21)
        // grain streaks
        for _ in 0..<70 {
            let p = rng.next() * Double(vertical ? w : h)
            let len = rng.range(80, 400), o = rng.next() * Double(vertical ? h : w)
            c.setStrokeColor(base.scaled(rng.range(0.86, 1.08)).cg(0.5))
            c.setLineWidth(CGFloat(rng.range(2, 6)))
            if vertical { c.move(to: CGPoint(x: p, y: o)); c.addLine(to: CGPoint(x: p, y: o + len)) }
            else { c.move(to: CGPoint(x: o, y: p)); c.addLine(to: CGPoint(x: o + len, y: p)) }
            c.strokePath()
        }
        // plank grooves with a light bevel
        let n = vertical ? 12 : 6
        for i in 0...n {
            let t = Double(i) / Double(n) * Double(vertical ? w : h)
            c.setStrokeColor(groove.cg); c.setLineWidth(10)
            if vertical { c.move(to: CGPoint(x: t, y: 0)); c.addLine(to: CGPoint(x: t, y: Double(h))) }
            else { c.move(to: CGPoint(x: 0, y: t)); c.addLine(to: CGPoint(x: Double(w), y: t)) }
            c.strokePath()
            c.setStrokeColor(base.mix(Pal.white, 0.25).cg(0.6)); c.setLineWidth(4)
            if vertical { c.move(to: CGPoint(x: t + 9, y: 0)); c.addLine(to: CGPoint(x: t + 9, y: Double(h))) }
            else { c.move(to: CGPoint(x: 0, y: t - 9)); c.addLine(to: CGPoint(x: Double(w), y: t - 9)) }
            c.strokePath()
        }
    }
}

/// Faceted gem (flat shaded), axis +Z, girdle radius r.
func gemNode(r: Double, color: RGB, glow: Double = 0.35, facets: Int = 8) -> SCNNode {
    var verts: [SCNVector3] = [], norms: [SCNVector3] = [], idx: [UInt32] = []
    func tri(_ a: V3, _ b: V3, _ c: V3) {
        let n = simd_normalize(simd_cross(b - a, c - a))
        for p in [a, b, c] { verts.append(scn(p)); norms.append(scn(n)); idx.append(UInt32(idx.count)) }
    }
    let crownH = r * 0.42, tableR = r * 0.55, pav = r * 0.75
    for i in 0..<facets {
        let a0 = Double(i) / Double(facets) * 2 * .pi, a1 = Double(i + 1) / Double(facets) * 2 * .pi
        let g0 = V3(r * cos(a0), r * sin(a0), 0), g1 = V3(r * cos(a1), r * sin(a1), 0)
        let t0 = V3(tableR * cos(a0), tableR * sin(a0), crownH), t1 = V3(tableR * cos(a1), tableR * sin(a1), crownH)
        tri(g0, g1, t1); tri(g0, t1, t0)            // crown
        tri(V3(0, 0, crownH), t0, t1)                // table
        tri(g1, g0, V3(0, 0, -pav))                  // pavilion
    }
    let g = SCNGeometry(sources: [SCNGeometrySource(vertices: verts), SCNGeometrySource(normals: norms)],
                        elements: [SCNGeometryElement(indices: idx, primitiveType: .triangles)])
    let m = Mat.pbr(color, rough: 0.08, coat: 1, coatRough: 0.02, emission: color, emissionK: glow)
    return node(g, m)
}

func coinNode(r: Double = 0.11) -> SCNNode {
    let n = SCNNode()
    n.addChildNode(node(roundedDisc(r: r, t: r * 0.28, n: 6).geometry(nu: 48, nv: 20), Mats.gold()))
    let star = NSBezierPath()
    for i in 0..<10 {
        let a = Double.pi / 2 + Double(i) * Double.pi / 5
        let rr = (i % 2 == 0 ? 0.55 : 0.24) * r
        let p = NSPoint(x: rr * cos(a), y: rr * sin(a))
        if i == 0 { star.move(to: p) } else { star.line(to: p) }
    }
    star.close()
    let s = SCNShape(path: star, extrusionDepth: CGFloat(r * 0.1))
    s.chamferRadius = CGFloat(r * 0.03)
    let sn = node(s, Mats.goldDark(), at: V3(0, r * 0.14, 0))
    sn.eulerAngles.x = -.pi / 2
    n.addChildNode(sn)
    return n
}

func makeChest(open: Bool) -> SCNNode {
    let root = SCNNode()
    let A = 0.74, B = 0.4, C = 0.5      // body half extents
    let bodyY = B                        // body center height
    let woodMat = Mat.pbr(Pal.white, rough: 0.42, coat: 0.7, coatRough: 0.12)
    woodMat.diffuse.contents = bodyPlankTexture(b: B, n: 7, base: RGB(0x6C38D8), groove: RGB(0x2E1270))
    let lidWood = Mat.pbr(Pal.white, rough: 0.42, coat: 0.7, coatRough: 0.12)
    lidWood.diffuse.contents = plankTexture(base: RGB(0x7A46E6), groove: RGB(0x2E1270), vertical: true)
    let innerWood = Mat.pbr(RGB(0x2A1257), rough: 0.7)
    innerWood.isDoubleSided = true
    let gold = Mats.gold()

    // body
    let body = superellipsoid(a: A, b: B, c: C, n: 7)
    let vTop = open ? 0.9 : 1.0
    root.addChildNode(node(body.geometry(nu: 128, nv: 64, v1: vTop), woodMat, at: V3(0, bodyY, 0)))
    if open {
        let innerS = superellipsoid(a: A - 0.07, b: B - 0.03, c: C - 0.07, n: 7)
        root.addChildNode(node(innerS.geometry(nu: 96, nv: 48, v1: 0.93, flipNormals: true), innerWood, at: V3(0, bodyY + 0.01, 0)))
    }
    let topY = bodyY + B * 0.985
    // rim band around the top edge
    let rimPath: (Double) -> V3 = { u in
        let ph = 2 * Double.pi * (u - 0.5)
        return V3((A - 0.05) * sp(sin(ph), 7), 0, (C - 0.035) * sp(cos(ph), 7))
    }
    root.addChildNode(node(sweep(rimPath, axis: V3(0, 1, 0), r: 0.05, wide: 1.25).geometry(nu: 160, nv: 16), gold, at: V3(0, topY - 0.04, 0)))
    root.addChildNode(node(sweep(rimPath, axis: V3(0, 1, 0), r: 0.045, wide: 1.2).geometry(nu: 160, nv: 16), gold, at: V3(0, 0.07, 0)))
    // vertical bands
    for sx in [-1.0, 1.0] {
        let bandPath: (Double) -> V3 = { u in
            let ph = 2 * Double.pi * (u - 0.5)
            return V3(0, (B + 0.012) * sp(sin(ph), 7), (C + 0.012) * sp(cos(ph), 7))
        }
        root.addChildNode(node(sweep(bandPath, axis: V3(1, 0, 0), r: 0.03, wide: 2.2).geometry(nu: 160, nv: 16), gold, at: V3(sx * 0.47, bodyY, 0)))
    }

    // lid (barrel arch); hinge at the back top edge
    let LB = 0.4
    let lidS = Surface { u, v in
        let th = -Double.pi / 2 + Double.pi * v
        let sc = max(0, sp(cos(th), 16)), ex = sp(sin(th), 16)
        let al = Double.pi * (1 - u)
        return V3(A * ex, LB * sc * sin(al), C * sc * cos(al))
    }
    let lid = SCNNode()
    lid.addChildNode(node(lidS.geometry(nu: 96, nv: 96), lidWood))
    let lidInner = Surface { u, v in
        let th = -Double.pi / 2 + Double.pi * v
        let sc = max(0, sp(cos(th), 16)), ex = sp(sin(th), 16)
        let al = Double.pi * (1 - u)
        return V3((A - 0.05) * ex, (LB - 0.05) * sc * sin(al), (C - 0.05) * sc * cos(al))
    }
    lid.addChildNode(node(lidInner.geometry(nu: 64, nv: 64, flipNormals: true), innerWood))
    // lid bottom rim + bands
    lid.addChildNode(node(sweep(rimPath, axis: V3(0, 1, 0), r: 0.05, wide: 1.25).geometry(nu: 160, nv: 16), gold, at: V3(0, 0.035, 0)))
    for sx in [-1.0, 1.0] {
        let arch: (Double) -> V3 = { u in
            let al = Double.pi * (0.04 + 0.92 * (1 - u))
            return V3(0, (LB + 0.014) * max(0, sin(al)) + 0.02, (C + 0.014) * cos(al))
        }
        lid.addChildNode(node(sweep(arch, axis: V3(1, 0, 0), r: 0.03, wide: 2.2).geometry(nu: 96, nv: 16), gold, at: V3(sx * 0.47, 0, 0)))
        for e in [0.0, 1.0] { lid.addChildNode(sphereNode(0.045, gold, at: arch(e) + V3(sx * 0.47, 0, 0))) }
    }
    let hinge = SCNNode()
    hinge.simdPosition = f3(V3(0, topY, -C))
    lid.simdPosition = f3(V3(0, 0, C))
    hinge.addChildNode(lid)
    if open { hinge.eulerAngles.x = -1.95 }
    root.addChildNode(hinge)

    // lock plate + gem (on the body front, overlapping the seam when closed)
    let plate = NSBezierPath()
    plate.move(to: NSPoint(x: -0.15, y: 0.14))
    plate.line(to: NSPoint(x: 0.15, y: 0.14))
    plate.curve(to: NSPoint(x: 0, y: -0.2), controlPoint1: NSPoint(x: 0.17, y: -0.05), controlPoint2: NSPoint(x: 0.08, y: -0.15))
    plate.curve(to: NSPoint(x: -0.15, y: 0.14), controlPoint1: NSPoint(x: -0.08, y: -0.15), controlPoint2: NSPoint(x: -0.17, y: -0.05))
    plate.close()
    plate.flatness = 0.002
    let ps = SCNShape(path: plate, extrusionDepth: 0.06)
    ps.chamferRadius = 0.02
    let lockY = topY - 0.1
    root.addChildNode(node(ps, gold, at: V3(0, lockY, C + 0.02)))
    let gem = gemNode(r: 0.085, color: Pal.mint, glow: 0.55)
    gem.simdPosition = f3(V3(0, lockY + 0.01, C + 0.06))
    root.addChildNode(gem)

    if open {
        // treasure mound, coins and gems spilling over
        let mound = superellipsoid(a: A - 0.1, b: 0.2, c: C - 0.1, n: 3)
        root.addChildNode(node(mound.geometry(nu: 96, nv: 48), Mats.gold(), at: V3(0, topY - 0.02, 0)))
        var rng = RNG(9)
        for _ in 0..<38 {
            let x = rng.range(-A + 0.16, A - 0.16), z = rng.range(-C + 0.16, C - 0.12)
            let h = 0.2 * sqrt(max(0, 1 - pow(abs(x / (A - 0.1)), 3) - pow(abs(z / (C - 0.1)), 3)))
            let cn = coinNode(r: rng.range(0.09, 0.115))
            cn.simdPosition = f3(V3(x, topY - 0.02 + h + 0.01, z))
            cn.eulerAngles = SCNVector3(rng.range(-0.6, 0.6), rng.range(0, 6.28), rng.range(-0.6, 0.6))
            root.addChildNode(cn)
        }
        let gemCols = [Pal.pink, Pal.sky, Pal.lime, Pal.mint, Pal.violet]
        for i in 0..<6 {
            let g = gemNode(r: rng.range(0.07, 0.09), color: gemCols[i % gemCols.count], glow: 0.4)
            g.simdPosition = f3(V3(rng.range(-0.5, 0.5), topY + 0.2 + rng.range(0, 0.05), rng.range(-0.25, 0.3)))
            g.eulerAngles = SCNVector3(rng.range(-1.2, -0.3), rng.range(-0.5, 0.5), rng.range(0, 3))
            root.addChildNode(g)
        }
        // coins spilling down the front and lying on the floor
        let spill: [V3] = [V3(0.55, 0.06, C + 0.25), V3(0.78, 0.02, C + 0.05), V3(-0.62, 0.02, C + 0.18), V3(-0.35, 0.02, C + 0.38)]
        for (i, p) in spill.enumerated() {
            let cn = coinNode()
            cn.simdPosition = f3(p + V3(0, 0.02, 0))
            cn.eulerAngles = SCNVector3(i == 0 ? 0.9 : 0.05, Double(i), i == 0 ? 0.3 : 0.0)
            root.addChildNode(cn)
        }
        // coins popping out
        let fly: [(V3, V3)] = [(V3(-0.45, 1.55, 0.1), V3(1.1, 0.3, 0.4)), (V3(0.35, 1.75, 0.05), V3(0.9, 0.8, -0.5)),
                                (V3(0.05, 1.35, 0.25), V3(1.3, 0.2, 0.1)), (V3(-0.15, 1.95, -0.1), V3(0.6, 1.2, 0.9))]
        for (p, e) in fly {
            let cn = coinNode(r: 0.12)
            cn.simdPosition = f3(p)
            cn.eulerAngles = scn(e)
            root.addChildNode(cn)
        }
        // warm light from the treasure
        let l = SCNLight()
        l.type = .omni
        l.color = RGB(0xFFD27A).ns
        l.intensity = 60
        l.attenuationStartDistance = 0.3
        l.attenuationEndDistance = 1.6
        let ln = SCNNode()
        ln.light = l
        ln.simdPosition = f3(V3(0, topY + 0.45, 0.25))
        root.addChildNode(ln)
    }
    return root
}

/// Horizontal planks laid out in real height for a superellipsoid body (v -> y is non-linear).
func bodyPlankTexture(b: Double, n: Double, planks: Int = 4, base: RGB, groove: RGB) -> CGImage {
    let w = 1024, h = 2048
    let p = Pixels(w: w, h: h)
    let ph = 2 * b / Double(planks)
    var rng = RNG(33)
    var streaks: [(Double, Double, Double, Double)] = []
    for _ in 0..<160 { streaks.append((rng.next(), rng.range(0.05, 0.35), rng.next(), rng.range(0.85, 1.1))) }
    for row in 0..<h {
        let v = 1 - (Double(row) + 0.5) / Double(h)
        let th = -Double.pi / 2 + Double.pi * v
        let y = b * sp(sin(th), n) + b
        let local = y.truncatingRemainder(dividingBy: ph)
        let dEdge = min(local, ph - local)
        var col = base
        if dEdge < 0.012 { col = groove }
        else if local < 0.03 { col = base.mix(Pal.white, 0.18) }          // lit bevel just above a groove
        else if ph - local < 0.03 { col = base.scaled(0.85) }             // shaded bevel below the next groove
        for x in 0..<w {
            var c = col
            if dEdge >= 0.012 {
                for s in streaks where abs(s.2 * 2 * b - y) < 0.004 {
                    let u = Double(x) / Double(w)
                    if u > s.0 && u < s.0 + s.1 { c = c.scaled(s.3) }
                }
            }
            let i = (row * w + x) * 4
            p.data[i] = UInt8(clamp01(c.r) * 255); p.data[i + 1] = UInt8(clamp01(c.g) * 255)
            p.data[i + 2] = UInt8(clamp01(c.b) * 255); p.data[i + 3] = 255
        }
    }
    return p.image()
}
