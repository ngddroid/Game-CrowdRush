// ArtForge — SceneKit helpers: parametric geometry, materials, studio lighting, offscreen rendering.

import AppKit
import Foundation
import Metal
import SceneKit
import simd

typealias V3 = SIMD3<Double>

@inline(__always) func scn(_ v: V3) -> SCNVector3 { SCNVector3(CGFloat(v.x), CGFloat(v.y), CGFloat(v.z)) }
@inline(__always) func f3(_ v: V3) -> SIMD3<Float> { SIMD3<Float>(Float(v.x), Float(v.y), Float(v.z)) }

let mtlDevice: MTLDevice = MTLCreateSystemDefaultDevice()!

// MARK: - Parametric surfaces

/// A parametric surface (u wraps around, v runs pole to pole). Front of the surface faces +Z at u = 0.5.
struct Surface {
    var f: (Double, Double) -> V3
    func p(_ u: Double, _ v: Double) -> V3 { f(u, v) }
    func normal(_ u: Double, _ v: Double) -> V3 {
        let e = 1e-4
        let vv = min(max(v, 2e-4), 1 - 2e-4)
        let du = f(u + e, vv) - f(u - e, vv)
        let dv = f(u, min(1, vv + e)) - f(u, max(0, vv - e))
        let n = simd_cross(du, dv)
        let l = simd_length(n)
        return l > 1e-12 ? n / l : V3(0, v < 0.5 ? -1 : 1, 0)
    }

    func geometry(nu: Int = 128, nv: Int = 96, u0: Double = 0, u1: Double = 1, v0: Double = 0, v1: Double = 1,
                  flipNormals: Bool = false) -> SCNGeometry {
        var verts: [SCNVector3] = []
        var norms: [SCNVector3] = []
        var uvs: [CGPoint] = []
        verts.reserveCapacity((nu + 1) * (nv + 1))
        for j in 0...nv {
            let v = v0 + (v1 - v0) * Double(j) / Double(nv)
            for i in 0...nu {
                let u = u0 + (u1 - u0) * Double(i) / Double(nu)
                verts.append(scn(p(u, v)))
                var n = normal(u, v)
                if flipNormals { n = -n }
                norms.append(scn(n))
                uvs.append(CGPoint(x: u, y: 1 - v))
            }
        }
        var idx: [UInt32] = []
        idx.reserveCapacity(nu * nv * 6)
        let row = nu + 1
        for j in 0..<nv {
            for i in 0..<nu {
                let a = UInt32(j * row + i), b = UInt32(j * row + i + 1)
                let c = UInt32((j + 1) * row + i + 1), d = UInt32((j + 1) * row + i)
                if flipNormals { idx += [a, c, b, a, d, c] } else { idx += [a, b, c, a, c, d] }
            }
        }
        let g = SCNGeometry(sources: [SCNGeometrySource(vertices: verts), SCNGeometrySource(normals: norms),
                                      SCNGeometrySource(textureCoordinates: uvs)],
                            elements: [SCNGeometryElement(indices: idx, primitiveType: .triangles)])
        return g
    }

    /// Finds the front-facing surface point whose orthographic front projection is (x, y).
    func frontPoint(x: Double, y: Double, uRange: ClosedRange<Double> = 0.2...0.8) -> (u: Double, v: Double, p: V3, n: V3) {
        var best = (u: 0.5, v: 0.5, d: Double.infinity)
        var uLo = uRange.lowerBound, uHi = uRange.upperBound, vLo = 0.0, vHi = 1.0
        for _ in 0..<4 {
            let steps = 60
            for a in 0...steps {
                let u = uLo + (uHi - uLo) * Double(a) / Double(steps)
                for b in 0...steps {
                    let v = vLo + (vHi - vLo) * Double(b) / Double(steps)
                    let q = p(u, v)
                    if normal(u, v).z <= 0 { continue }
                    let d = (q.x - x) * (q.x - x) + (q.y - y) * (q.y - y)
                    if d < best.d { best = (u, v, d) }
                }
            }
            let su = (uHi - uLo) / 10, sv = (vHi - vLo) / 10
            uLo = best.u - su; uHi = best.u + su; vLo = max(0, best.v - sv); vHi = min(1, best.v + sv)
        }
        return (best.u, best.v, p(best.u, best.v), normal(best.u, best.v))
    }
}

/// Surface of revolution from a profile (v -> (radius, y)), with an optional per-vertex deform.
func lathe(_ profile: @escaping (Double) -> (Double, Double), deform: ((V3) -> V3)? = nil) -> Surface {
    Surface { u, v in
        let (r, y) = profile(min(max(v, 0), 1))
        let phi = 2 * Double.pi * (u - 0.5)
        let q = V3(r * sin(phi), y, r * cos(phi))
        return deform?(q) ?? q
    }
}

/// Superellipsoid with exponent n (2 = ellipsoid, larger = boxier).
func superellipsoid(a: Double, b: Double, c: Double, n: Double, nTop: Double? = nil) -> Surface {
    Surface { u, v in
        let th = -Double.pi / 2 + Double.pi * min(max(v, 0), 1)
        let phi = 2 * Double.pi * (u - 0.5)
        func sp(_ x: Double, _ e: Double) -> Double { (x < 0 ? -1 : 1) * pow(abs(x), 2 / e) }
        let ne = (th > 0 ? (nTop ?? n) : n)
        let ct = sp(cos(th), ne), st = sp(sin(th), ne)
        return V3(a * ct * sp(sin(phi), n), b * st, c * ct * sp(cos(phi), n))
    }
}

// MARK: - Node helpers

func node(_ g: SCNGeometry, _ m: SCNMaterial, at p: V3 = .zero) -> SCNNode {
    g.materials = [m]
    let n = SCNNode(geometry: g)
    n.simdPosition = f3(p)
    return n
}

/// Orients a node so that its local +Y points along `axis`.
func orientY(_ n: SCNNode, _ axis: V3, ref: V3 = V3(0, 0, 1)) {
    let y = simd_normalize(axis)
    var x = simd_cross(y, ref)
    if simd_length(x) < 1e-6 { x = simd_cross(y, V3(1, 0, 0)) }
    x = simd_normalize(x)
    let z = simd_cross(x, y)
    n.simdOrientation = simd_quatf(simd_float3x3(f3(x), f3(y), f3(z)))
}

/// Orients a node so that its local +Z points along `forward` with local +Y as close to `up` as possible.
func orient(_ n: SCNNode, forward: V3, up: V3 = V3(0, 1, 0)) {
    let z = simd_normalize(forward)
    var x = simd_cross(up, z)
    if simd_length(x) < 1e-6 { x = V3(1, 0, 0) }
    x = simd_normalize(x)
    let y = simd_cross(z, x)
    let m = simd_float3x3(f3(x), f3(y), f3(z))
    n.simdOrientation = simd_quatf(m)
}

func group(_ children: [SCNNode], at p: V3 = .zero) -> SCNNode {
    let g = SCNNode()
    children.forEach { g.addChildNode($0) }
    g.simdPosition = f3(p)
    return g
}

extension SCNNode {
    @discardableResult func at(_ p: V3) -> SCNNode { simdPosition = f3(p); return self }
    @discardableResult func scaled(_ s: V3) -> SCNNode { simdScale = f3(s); return self }
    @discardableResult func scaled(_ s: Double) -> SCNNode { simdScale = SIMD3<Float>(repeating: Float(s)); return self }
    @discardableResult func euler(_ x: Double, _ y: Double, _ z: Double) -> SCNNode {
        eulerAngles = SCNVector3(CGFloat(x), CGFloat(y), CGFloat(z)); return self
    }
    @discardableResult func add(_ c: SCNNode) -> SCNNode { addChildNode(c); return self }
    func setCastsShadow(_ v: Bool) {
        castsShadow = v
        childNodes.forEach { $0.setCastsShadow(v) }
    }
}

// MARK: - Materials

enum Mat {
    static func pbr(_ c: RGB, rough: Double = 0.35, metal: Double = 0, coat: Double = 0, coatRough: Double = 0.05,
                    emission: RGB? = nil, emissionK: Double = 1) -> SCNMaterial {
        let m = SCNMaterial()
        m.lightingModel = .physicallyBased
        m.diffuse.contents = c.ns
        m.roughness.contents = NSNumber(value: rough)
        m.metalness.contents = NSNumber(value: metal)
        if coat > 0 {
            m.clearCoat.contents = NSNumber(value: coat)
            m.clearCoatRoughness.contents = NSNumber(value: coatRough)
        }
        if let e = emission {
            m.emission.contents = e.ns
            m.emission.intensity = CGFloat(emissionK)
        }
        return m
    }

    /// Glossy gummy material with fake subsurface: saturated darker edges, inner glow, thin bright rim.
    static func jelly(base: RGB, shade: RGB, glow: RGB, rim: RGB, texture: CGImage? = nil,
                      edge: Double = 0.6, glowK: Double = 0.13, rimK: Double = 0.5, rough: Double = 0.22) -> SCNMaterial {
        let m = SCNMaterial()
        m.lightingModel = .physicallyBased
        m.diffuse.contents = texture ?? base.ns
        m.name = "jelly"
        m.roughness.contents = NSNumber(value: rough)
        m.metalness.contents = NSNumber(value: 0)
        m.clearCoat.contents = NSNumber(value: 1.0)
        m.clearCoatRoughness.contents = NSNumber(value: 0.035)
        m.shaderModifiers = [.surface: """
        float ndv = saturate(dot(_surface.normal, _surface.view));
        float fr = pow(1.0 - ndv, 2.2);
        _surface.diffuse.rgb = mix(_surface.diffuse.rgb, _surface.diffuse.rgb * \(shade.metal) / max(\(base.metal), float3(0.001)), fr * \(edge));
        float lumaK = saturate(dot(_surface.diffuse.rgb, float3(0.2126, 0.7152, 0.0722)) / max(0.001, dot(\(base.metal), float3(0.2126, 0.7152, 0.0722))));
        _surface.emission.rgb += \(glow.metal) * (pow(ndv, 2.0) * \(glowK) * lumaK * lumaK);
        _surface.emission.rgb += \(rim.metal) * (pow(1.0 - ndv, 5.0) * \(rimK) * saturate(dot(_surface.diffuse.rgb, float3(0.3, 0.6, 0.1)) * 3.0));
        """]
        return m
    }

    static func glass(tint: RGB = Pal.white, alpha: Double = 0.18, edgeAlpha: Double = 0.85) -> SCNMaterial {
        let m = SCNMaterial()
        m.name = "glass"
        m.lightingModel = .physicallyBased
        m.diffuse.contents = tint.ns(alpha)
        m.roughness.contents = NSNumber(value: 0.03)
        m.metalness.contents = NSNumber(value: 0)
        m.clearCoat.contents = NSNumber(value: 1)
        m.clearCoatRoughness.contents = NSNumber(value: 0.02)
        m.blendMode = .alpha
        m.transparencyMode = .dualLayer
        m.writesToDepthBuffer = false
        m.isDoubleSided = false
        m.shaderModifiers = [.surface: """
        float ndv = saturate(dot(_surface.normal, _surface.view));
        float fr = pow(1.0 - ndv, 3.0);
        _surface.diffuse.a = mix(\(alpha), \(edgeAlpha), fr);
        _surface.emission.rgb += float3(0.55, 0.75, 0.95) * fr * 0.35;
        """]
        return m
    }

    static func unlit(_ c: RGB, alpha: Double = 1) -> SCNMaterial {
        let m = SCNMaterial()
        m.lightingModel = .constant
        m.diffuse.contents = c.ns(alpha)
        if alpha < 1 { m.blendMode = .alpha; m.writesToDepthBuffer = false }
        return m
    }

    static func emissive(_ c: RGB, k: Double = 1) -> SCNMaterial {
        let m = SCNMaterial()
        m.lightingModel = .constant
        m.diffuse.contents = c.scaled(k).ns
        return m
    }
}

// MARK: - Studio environment

/// HDR equirectangular studio environment (linear float): soft lavender-white dome, purple floor bounce,
/// a very bright softbox upper-left-front (the signature candy highlight) and strip lights for rims.
/// Azimuth 0 faces the default camera (+Z); negative azimuth is screen-left.
struct EnvBox { var az: Double; var el: Double; var hw: Double; var hh: Double; var k: Double; var c: RGB }

nonisolated(unsafe) var envBoxes: [EnvBox] = [
    EnvBox(az: -40, el: 40, hw: 24, hh: 16, k: 9.0, c: RGB(r: 1, g: 0.98, b: 0.95)),     // key softbox, upper-left front
    EnvBox(az: 48, el: 12, hw: 12, hh: 20, k: 2.2, c: RGB(r: 0.92, g: 0.95, b: 1.0)),    // fill right-front
    EnvBox(az: 135, el: 22, hw: 7, hh: 34, k: 5.0, c: RGB(r: 0.85, g: 1.0, b: 1.0)),     // rim strip back-right
    EnvBox(az: -140, el: 28, hw: 7, hh: 30, k: 3.5, c: RGB(r: 1.0, g: 0.9, b: 1.0)),     // rim strip back-left
    EnvBox(az: 0, el: 78, hw: 50, hh: 8, k: 0.6, c: RGB(r: 1, g: 1, b: 1)),              // overhead strip
]

func studioEnvironment(width: Int = 2048) -> CGImage {
    let w = width, h = width / 2
    var f = [Float](repeating: 1, count: w * h * 4)
    for y in 0..<h {
        let el = 90 - (Double(y) + 0.5) / Double(h) * 180
        for x in 0..<w {
            let az = (Double(x) + 0.5) / Double(w) * 360 - 180
            var col: RGB
            if el > 0 {
                let t = el / 90
                col = RGB(r: 0.20, g: 0.19, b: 0.23).mix(RGB(r: 0.30, g: 0.30, b: 0.33), pow(t, 0.6))
            } else {
                let t = min(1, -el / 45)
                col = RGB(r: 0.16, g: 0.12, b: 0.20).mix(RGB(r: 0.06, g: 0.04, b: 0.10), t)
            }
            var add = RGB(r: 0, g: 0, b: 0)
            for b in envBoxes {
                var daz = abs(az - b.az); if daz > 180 { daz = 360 - daz }
                let dx = daz * cos(el * .pi / 180) / b.hw
                let dy = abs(el - b.el) / b.hh
                let d = pow(pow(dx, 4) + pow(dy, 4), 0.25)
                let k = (1 - smoothstep(0.7, 1.0, d)) * b.k
                if k > 0 { add = RGB(r: add.r + b.c.r * k, g: add.g + b.c.g * k, b: add.b + b.c.b * k) }
            }
            let i = (y * w + x) * 4
            f[i] = Float(col.r + add.r); f[i + 1] = Float(col.g + add.g); f[i + 2] = Float(col.b + add.b); f[i + 3] = 1
        }
    }
    let data = f.withUnsafeBufferPointer { Data(buffer: $0) }
    let provider = CGDataProvider(data: data as CFData)!
    let info = CGBitmapInfo(rawValue: CGBitmapInfo.floatComponents.rawValue | CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Little.rawValue)
    return CGImage(width: w, height: h, bitsPerComponent: 32, bitsPerPixel: 128, bytesPerRow: w * 16,
                   space: CGColorSpace(name: CGColorSpace.extendedLinearSRGB)!, bitmapInfo: info, provider: provider,
                   decode: nil, shouldInterpolate: true, intent: .defaultIntent)!
}

nonisolated(unsafe) var cachedEnv: CGImage?
func environmentImage() -> CGImage {
    if let e = cachedEnv { return e }
    let e = studioEnvironment()
    cachedEnv = e
    return e
}

// MARK: - Stage (scene + lights + camera)

struct StageOptions {
    var keyIntensity: Double = 560
    var fillIntensity: Double = 250
    var rimIntensity: Double = 1300
    var envIntensity: Double = 1.0
    var shadowAlpha: Double = 0.36
    var shadowRadius: Double = 22
    var floorY: Double = 0
    var shadows: Bool = false
    var fov: Double = 26
    var keyDir: V3 = V3(0.42, -0.86, -0.28)       // travels down-right-back => lit from top-left-front
    var rimDir: V3 = V3(-0.6, -0.3, 0.75)       // from back-right-top toward the camera
    var fillDir: V3 = V3(-0.75, -0.15, -0.6)    // from the right-front
    var shadowDir: V3 = V3(0.22, -1, -0.12)
}

final class Stage {
    let scene = SCNScene()
    let root = SCNNode()
    let camera = SCNNode()
    let opts: StageOptions

    init(_ o: StageOptions = StageOptions()) {
        opts = o
        scene.rootNode.addChildNode(root)
        scene.background.contents = NSColor.clear
        scene.lightingEnvironment.contents = environmentImage()
        scene.lightingEnvironment.intensity = CGFloat(o.envIntensity)

        func dirLight(_ dir: V3, _ intensity: Double, _ color: RGB, shadow: Bool) -> SCNNode {
            let l = SCNLight()
            l.type = .directional
            l.intensity = CGFloat(intensity)
            l.color = color.ns
            if shadow {
                l.castsShadow = true
                l.shadowMode = .forward
                l.shadowColor = Pal.purpleDeep.ns(o.shadowAlpha)
                l.shadowRadius = CGFloat(o.shadowRadius)
                l.shadowSampleCount = 32
                l.shadowMapSize = CGSize(width: 4096, height: 4096)
                l.shadowBias = 0.02
                l.orthographicScale = 12
                l.automaticallyAdjustsShadowProjection = true
                l.maximumShadowDistance = 60
            }
            let n = SCNNode()
            n.light = l
            orient(n, forward: -dir)  // lights shine along -Z
            return n
        }
        scene.rootNode.addChildNode(dirLight(o.keyDir, o.keyIntensity, RGB(r: 1, g: 0.97, b: 0.92), shadow: false))
        if o.shadows {
            // near-vertical caster: a compact contact-style shadow offset slightly to the lower right
            scene.rootNode.addChildNode(dirLight(o.shadowDir, 1, RGB(r: 1, g: 1, b: 1), shadow: true))
        }
        scene.rootNode.addChildNode(dirLight(o.fillDir, o.fillIntensity, RGB(r: 0.95, g: 0.95, b: 1.0), shadow: false))
        scene.rootNode.addChildNode(dirLight(o.rimDir, o.rimIntensity, RGB(r: 0.92, g: 1.0, b: 0.96), shadow: false))

        if o.shadows {
            let floor = SCNNode(geometry: SCNPlane(width: 80, height: 80))
            let fm = SCNMaterial()
            fm.lightingModel = .shadowOnly
            fm.diffuse.contents = NSColor.white
            floor.geometry?.materials = [fm]
            floor.eulerAngles.x = -.pi / 2
            floor.simdPosition = SIMD3<Float>(0, Float(o.floorY), 0)
            floor.castsShadow = false
            floor.name = "floor"
            scene.rootNode.addChildNode(floor)
        }

        let cam = SCNCamera()
        cam.fieldOfView = CGFloat(o.fov)
        cam.zNear = 0.05
        cam.zFar = 400
        camera.camera = cam
        scene.rootNode.addChildNode(camera)
    }

    func add(_ n: SCNNode) { root.addChildNode(n) }

    /// Points the camera at `target` from spherical angles (degrees) and distance.
    func look(at target: V3, yaw: Double, pitch: Double, distance: Double) {
        let y = yaw * .pi / 180, p = pitch * .pi / 180
        let pos = target + V3(sin(y) * cos(p), sin(p), cos(y) * cos(p)) * distance
        camera.simdPosition = f3(pos)
        orient(camera, forward: pos - target)
    }

    /// Renders with 4x MSAA at the given pixel size (transparent background).
    func render(_ w: Int, _ h: Int) -> CGImage {
        let r = SCNRenderer(device: mtlDevice, options: nil)
        r.scene = scene
        r.pointOfView = camera
        r.autoenablesDefaultLighting = false
        let img = r.snapshot(atTime: 0, with: CGSize(width: w, height: h), antialiasingMode: .multisampling4X)
        var rect = CGRect(x: 0, y: 0, width: w, height: h)
        let cg = img.cgImage(forProposedRect: &rect, context: nil, hints: nil)!
        if cg.width != w || cg.height != h { return resized(cg, w, h) }
        return cg
    }
}

// MARK: - Soft blob shadows (smooth, perspective-correct contact shadows on the floor)

nonisolated(unsafe) var blobTexture: CGImage?
func blobShadow(rx: Double, rz: Double, alpha: Double = 0.5, y: Double = 0.002, core: Double = 0.55) -> SCNNode {
    if blobTexture == nil {
        blobTexture = draw(256, 256) { c in
            c.radialGlow(center: CGPoint(x: 128, y: 128), radius: 128, color: Pal.night, alpha: 1,
                         falloff: [1, 0.92, 0.7, 0.42, 0.2, 0.07, 0])
        }
    }
    let m = SCNMaterial()
    m.lightingModel = .constant
    m.diffuse.contents = blobTexture
    m.transparency = CGFloat(alpha)
    m.blendMode = .alpha
    m.writesToDepthBuffer = false
    let plane = SCNPlane(width: CGFloat(2 * rx), height: CGFloat(2 * rz))
    plane.materials = [m]
    let n = SCNNode(geometry: plane)
    n.eulerAngles.x = -.pi / 2
    n.simdPosition = SIMD3<Float>(0, Float(y), 0)
    n.castsShadow = false
    n.renderingOrder = -10
    _ = core
    return n
}

/// Two-layer contact shadow: a wide soft halo plus a tighter darker core.
func contactShadow(rx: Double, rz: Double, alpha: Double = 0.5, at p: V3 = .zero) -> SCNNode {
    let g = SCNNode()
    g.addChildNode(blobShadow(rx: rx * 1.35, rz: rz * 1.35, alpha: alpha * 0.55, y: 0.001))
    g.addChildNode(blobShadow(rx: rx * 0.85, rz: rz * 0.8, alpha: alpha * 0.8, y: 0.002))
    g.simdPosition = f3(p)
    return g
}
