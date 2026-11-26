// ArtForge — procedural art generator for Jelly Legion: Crowd Rush.
// Core: colors, image IO, resampling, blurs and 2D compositing helpers.

import AppKit
import CoreGraphics
import CoreImage
import CoreText
import Foundation
import ImageIO
import UniformTypeIdentifiers

let sRGB = CGColorSpace(name: CGColorSpace.sRGB)!
let ciContext = CIContext(options: [.workingColorSpace: CGColorSpace(name: CGColorSpace.linearSRGB)!,
                                    .outputColorSpace: sRGB])

// MARK: - Colors

struct RGB {
    var r: Double, g: Double, b: Double
    init(_ hex: UInt32) {
        r = Double((hex >> 16) & 0xFF) / 255
        g = Double((hex >> 8) & 0xFF) / 255
        b = Double(hex & 0xFF) / 255
    }
    init(r: Double, g: Double, b: Double) { self.r = r; self.g = g; self.b = b }
    var ns: NSColor { NSColor(srgbRed: CGFloat(r), green: CGFloat(g), blue: CGFloat(b), alpha: 1) }
    func ns(_ a: Double) -> NSColor { NSColor(srgbRed: CGFloat(r), green: CGFloat(g), blue: CGFloat(b), alpha: CGFloat(a)) }
    var cg: CGColor { CGColor(colorSpace: sRGB, components: [CGFloat(r), CGFloat(g), CGFloat(b), 1])! }
    func cg(_ a: Double) -> CGColor { CGColor(colorSpace: sRGB, components: [CGFloat(r), CGFloat(g), CGFloat(b), CGFloat(a)])! }
    func mix(_ o: RGB, _ t: Double) -> RGB { RGB(r: r + (o.r - r) * t, g: g + (o.g - g) * t, b: b + (o.b - b) * t) }
    func scaled(_ k: Double) -> RGB { RGB(r: min(1, r * k), g: min(1, g * k), b: min(1, b * k)) }
    static func lin(_ c: Double) -> Double { c <= 0.04045 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4) }
    /// Linear-light components (for shader constants).
    var linear: (Double, Double, Double) { (RGB.lin(r), RGB.lin(g), RGB.lin(b)) }
    var metal: String {
        let l = linear
        return String(format: "float3(%.5f, %.5f, %.5f)", l.0, l.1, l.2)
    }
}

enum Pal {
    static let mint = RGB(0x2FE6C8), mintHi = RGB(0xB8FFF3), mintShade = RGB(0x129E8E)
    static let coral = RGB(0xFF6B4A), coralShade = RGB(0xC73E25)
    static let night = RGB(0x1A0B3D), purpleDeep = RGB(0x2A1257), purple = RGB(0x4B1FA0), violet = RGB(0x7B4DFF)
    static let gold = RGB(0xFFC93C), orange = RGB(0xFF9F1C), pink = RGB(0xFF4FA3), sky = RGB(0x3DB7FF), lime = RGB(0x7CF25B)
    static let brow = RGB(0x3A1A2E), white = RGB(0xFFFFFF), ink = RGB(0x1B0F2E)
}

// MARK: - Bitmap helpers

func makeContext(_ w: Int, _ h: Int, opaque: Bool = false) -> CGContext {
    let info = opaque ? CGImageAlphaInfo.noneSkipLast.rawValue : CGImageAlphaInfo.premultipliedLast.rawValue
    let ctx = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0, space: sRGB, bitmapInfo: info)!
    ctx.interpolationQuality = .high
    ctx.setShouldAntialias(true)
    ctx.setAllowsAntialiasing(true)
    return ctx
}

func draw(_ w: Int, _ h: Int, opaque: Bool = false, _ body: (CGContext) -> Void) -> CGImage {
    let ctx = makeContext(w, h, opaque: opaque)
    body(ctx)
    return ctx.makeImage()!
}

func savePNG(_ img: CGImage, _ path: String) {
    let url = URL(fileURLWithPath: path)
    try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    guard let dest = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil) else {
        fatalError("cannot write \(path)")
    }
    CGImageDestinationAddImage(dest, img, nil)
    CGImageDestinationFinalize(dest)
}

func loadPNG(_ path: String) -> CGImage {
    let url = URL(fileURLWithPath: path)
    guard let src = CGImageSourceCreateWithURL(url as CFURL, nil),
          let img = CGImageSourceCreateImageAtIndex(src, 0, nil) else { fatalError("cannot read \(path)") }
    return img
}

/// Drops the alpha channel (for store graphics that must be opaque).
func flattened(_ img: CGImage, background: RGB? = nil) -> CGImage {
    draw(img.width, img.height, opaque: true) { c in
        if let bg = background { c.setFillColor(bg.cg); c.fill(CGRect(x: 0, y: 0, width: img.width, height: img.height)) }
        c.draw(img, in: CGRect(x: 0, y: 0, width: img.width, height: img.height))
    }
}

/// High quality downscale: repeated halving followed by a final resample.
func resized(_ img: CGImage, _ w: Int, _ h: Int, opaque: Bool = false) -> CGImage {
    var cur = img
    while cur.width / 2 >= w && cur.height / 2 >= h && cur.width / 2 > 0 {
        let c = cur
        cur = draw(c.width / 2, c.height / 2, opaque: opaque) { ctx in
            ctx.draw(c, in: CGRect(x: 0, y: 0, width: c.width / 2, height: c.height / 2))
        }
    }
    let c = cur
    return draw(w, h, opaque: opaque) { ctx in ctx.draw(c, in: CGRect(x: 0, y: 0, width: w, height: h)) }
}

func resized(_ img: CGImage, width w: Int) -> CGImage {
    let h = Int((Double(img.height) * Double(w) / Double(img.width)).rounded())
    return resized(img, w, h)
}

func resized(_ img: CGImage, height h: Int) -> CGImage {
    let w = Int((Double(img.width) * Double(h) / Double(img.height)).rounded())
    return resized(img, w, h)
}

/// Gaussian blur that keeps the canvas size (content is expected to have transparent margins).
func blurred(_ img: CGImage, _ sigma: Double) -> CGImage {
    let ci = CIImage(cgImage: img)
    let out = ci.clampedToExtent().applyingGaussianBlur(sigma: sigma).cropped(to: ci.extent)
    return ciContext.createCGImage(out, from: ci.extent, format: .RGBA8, colorSpace: sRGB)!
}

/// Raw RGBA access (premultiplied).
final class Pixels {
    let w: Int, h: Int
    var data: [UInt8]
    init(_ img: CGImage) {
        w = img.width; h = img.height
        data = [UInt8](repeating: 0, count: w * h * 4)
        data.withUnsafeMutableBytes { buf in
            let ctx = CGContext(data: buf.baseAddress, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                                space: sRGB, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
            ctx.draw(img, in: CGRect(x: 0, y: 0, width: w, height: h))
        }
    }
    init(w: Int, h: Int) { self.w = w; self.h = h; data = [UInt8](repeating: 0, count: w * h * 4) }
    @inline(__always) func alpha(_ x: Int, _ y: Int) -> UInt8 { data[(y * w + x) * 4 + 3] }
    func image() -> CGImage {
        var copy = data
        return copy.withUnsafeMutableBytes { buf in
            let ctx = CGContext(data: buf.baseAddress, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                                space: sRGB, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
            return ctx.makeImage()!
        }
    }
}

/// Bounding box (in top-left pixel coordinates) of pixels with alpha above a threshold.
func alphaBounds(_ img: CGImage, threshold: UInt8 = 6) -> CGRect {
    let p = Pixels(img)
    var minX = p.w, minY = p.h, maxX = -1, maxY = -1
    for y in 0..<p.h {
        var row = false
        for x in 0..<p.w where p.alpha(x, y) > threshold {
            row = true
            if x < minX { minX = x }
            if x > maxX { maxX = x }
        }
        if row { if y < minY { minY = y }; maxY = y }
    }
    if maxX < 0 { return .zero }
    return CGRect(x: minX, y: minY, width: maxX - minX + 1, height: maxY - minY + 1)
}

/// Crops to visible content plus a margin (fraction of the larger side), transparent padding allowed.
func autoCropped(_ img: CGImage, margin: Double = 0.03, threshold: UInt8 = 6) -> CGImage {
    let b = alphaBounds(img, threshold: threshold)
    let m = Double(max(b.width, b.height)) * margin
    let w = Int(b.width + 2 * m), h = Int(b.height + 2 * m)
    return draw(w, h) { c in
        // bounds are top-left based; CG is bottom-left.
        let ox = -b.minX + m
        let oy = -(Double(img.height) - b.maxY) + m
        c.draw(img, in: CGRect(x: ox, y: oy, width: Double(img.width), height: Double(img.height)))
    }
}

/// Solid-color silhouette of an image (alpha preserved).
func tinted(_ img: CGImage, _ color: RGB, alpha: Double = 1) -> CGImage {
    draw(img.width, img.height) { c in
        let r = CGRect(x: 0, y: 0, width: img.width, height: img.height)
        c.clip(to: r, mask: img)
        c.setFillColor(color.cg(alpha))
        c.fill(r)
    }
}

/// Pads an image with transparent margins.
func padded(_ img: CGImage, _ pad: Int) -> CGImage {
    draw(img.width + 2 * pad, img.height + 2 * pad) { c in
        c.draw(img, in: CGRect(x: pad, y: pad, width: img.width, height: img.height))
    }
}

extension CGContext {
    func fillEllipse(center: CGPoint, rx: CGFloat, ry: CGFloat, color: CGColor) {
        setFillColor(color)
        fillEllipse(in: CGRect(x: center.x - rx, y: center.y - ry, width: 2 * rx, height: 2 * ry))
    }
    func radialGlow(center: CGPoint, radius: CGFloat, color: RGB, alpha: Double, falloff: [Double] = [1, 0.45, 0]) {
        var cols: [CGColor] = []
        var locs: [CGFloat] = []
        for (i, f) in falloff.enumerated() {
            cols.append(color.cg(alpha * f))
            locs.append(CGFloat(i) / CGFloat(falloff.count - 1))
        }
        let g = CGGradient(colorsSpace: sRGB, colors: cols as CFArray, locations: locs)!
        drawRadialGradient(g, startCenter: center, startRadius: 0, endCenter: center, endRadius: radius, options: [])
    }
}

func gradient(_ stops: [(Double, CGColor)]) -> CGGradient {
    CGGradient(colorsSpace: sRGB, colors: stops.map { $0.1 } as CFArray, locations: stops.map { CGFloat($0.0) })!
}

/// Four-pointed sparkle star path.
func sparklePath(center: CGPoint, size: CGFloat, thin: CGFloat = 0.22, rotation: CGFloat = 0) -> CGPath {
    let p = CGMutablePath()
    let n = 4
    for i in 0..<(n * 2) {
        let a = rotation + CGFloat(i) * .pi / CGFloat(n) + .pi / 2
        let r = i % 2 == 0 ? size : size * thin
        let pt = CGPoint(x: center.x + cos(a) * r, y: center.y + sin(a) * r)
        if i == 0 { p.move(to: pt) } else {
            // curve inward for a soft star
            let prevA = rotation + CGFloat(i - 1) * .pi / CGFloat(n) + .pi / 2
            let midA = (a + prevA) / 2
            let cr = size * thin * 0.55
            p.addQuadCurve(to: pt, control: CGPoint(x: center.x + cos(midA) * cr, y: center.y + sin(midA) * cr))
        }
    }
    let a0 = rotation + .pi / 2
    let midA = a0 - .pi / CGFloat(n * 2)
    p.addQuadCurve(to: CGPoint(x: center.x + cos(a0) * size, y: center.y + sin(a0) * size),
                   control: CGPoint(x: center.x + cos(midA) * size * thin * 0.55, y: center.y + sin(midA) * size * thin * 0.55))
    p.closeSubpath()
    return p
}

func drawSparkle(_ c: CGContext, at p: CGPoint, size: CGFloat, color: RGB = Pal.white, glow: RGB? = nil, alpha: Double = 1) {
    if let g = glow {
        c.radialGlow(center: p, radius: size * 1.4, color: g, alpha: 0.55 * alpha)
    }
    c.addPath(sparklePath(center: p, size: size))
    c.setFillColor(color.cg(alpha))
    c.fillPath()
}

/// Simple deterministic RNG so every run produces identical art.
struct RNG {
    var s: UInt64
    init(_ seed: UInt64) { s = seed &* 0x9E3779B97F4A7C15 | 1 }
    mutating func next() -> Double {
        s ^= s << 13; s ^= s >> 7; s ^= s << 17
        return Double(s % 1_000_000) / 1_000_000
    }
    mutating func range(_ a: Double, _ b: Double) -> Double { a + (b - a) * next() }
}

func smoothstep(_ a: Double, _ b: Double, _ x: Double) -> Double {
    let t = max(0, min(1, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)
}

func clamp01(_ x: Double) -> Double { max(0, min(1, x)) }

func log(_ s: String) { FileHandle.standardError.write((s + "\n").data(using: .utf8)!) }

// MARK: - Bloom & glow

/// Extracts bright pixels (luma above `threshold`), blurs them at several radii and composites the glow
/// under and over the image. Works on transparent images: the halo carries its own alpha.
func bloom(_ img: CGImage, threshold: Double = 0.72, strength: Double = 1.0, radii: [Double] = [0.006, 0.02, 0.05],
           tint: RGB? = nil, pad: Double = 0.08, mask: ((Int, Int, Int, Int) -> Double)? = nil) -> CGImage {
    let base = padded(img, Int(Double(max(img.width, img.height)) * pad))
    let p = Pixels(base)
    let src = Pixels(w: p.w, h: p.h)
    for y in 0..<p.h {
        for x in 0..<p.w {
            let i = (y * p.w + x) * 4
            let a = Double(p.data[i + 3]) / 255
            if a < 0.05 { continue }
            let r = Double(p.data[i]) / 255 / a, g = Double(p.data[i + 1]) / 255 / a, b = Double(p.data[i + 2]) / 255 / a
            let l = 0.3 * r + 0.55 * g + 0.15 * b
            var k = smoothstep(threshold, min(1, threshold + 0.2), max(l, max(r, max(g, b)) * 0.92)) * a
            if let m = mask { k *= m(x, y, p.w, p.h) }
            if k <= 0 { continue }
            var cr = r, cg = g, cb = b
            if let t = tint { cr = t.r; cg = t.g; cb = t.b }
            src.data[i] = UInt8(clamp01(cr * k) * 255); src.data[i + 1] = UInt8(clamp01(cg * k) * 255)
            src.data[i + 2] = UInt8(clamp01(cb * k) * 255); src.data[i + 3] = UInt8(clamp01(k) * 255)
        }
    }
    let srcImg = src.image()
    let size = Double(max(p.w, p.h))
    let glows = radii.map { blurred(srcImg, $0 * size) }
    return draw(p.w, p.h) { c in
        let r = CGRect(x: 0, y: 0, width: p.w, height: p.h)
        // halo under
        for g in glows { c.setAlpha(CGFloat(min(1, 0.9 * strength))); c.draw(g, in: r) }
        c.setAlpha(1)
        c.draw(base, in: r)
        // light bloom over
        c.setBlendMode(.plusLighter)
        c.setAlpha(CGFloat(0.35 * strength))
        for g in glows.prefix(2) { c.draw(g, in: r) }
        c.setBlendMode(.normal)
        c.setAlpha(1)
    }
}

// MARK: - Fonts

nonisolated(unsafe) var fontDescriptorCache: [String: CTFontDescriptor] = [:]
func gameFont(_ file: String, size: CGFloat) -> CTFont {
    if let d = fontDescriptorCache[file] { return CTFontCreateWithFontDescriptor(d, size, nil) }
    let url = URL(fileURLWithPath: "\(projectRoot)/app/src/main/res/font/\(file)")
    guard let descs = CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor], let d = descs.first else {
        fatalError("cannot load font \(url.path)")
    }
    CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
    fontDescriptorCache[file] = d
    return CTFontCreateWithFontDescriptor(d, size, nil)
}

/// Rounds premultiplied RGB to 7 bits (alpha untouched). After compositing the error is at most 1/255,
/// which is invisible, but it shrinks PNG files by roughly 15%.
func quantized7(_ img: CGImage) -> CGImage {
    let p = Pixels(img)
    for i in stride(from: 0, to: p.data.count, by: 4) {
        let a = Int(p.data[i + 3])
        if a == 0 { p.data[i] = 0; p.data[i + 1] = 0; p.data[i + 2] = 0; continue }
        for k in 0..<3 { p.data[i + k] = UInt8(min(a, min(255, (Int(p.data[i + k]) + 1) & ~1))) }
    }
    return p.image()
}
