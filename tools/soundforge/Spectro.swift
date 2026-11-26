// SoundForge - debug spectrogram + waveform PNG renderer (for visual QA of the synthesized audio).

import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers

/// In-place iterative radix-2 complex FFT.
func fft(_ re: inout [Double], _ im: inout [Double]) {
    let n = re.count
    var j = 0
    for i in 1..<n {
        var bit = n >> 1
        while j & bit != 0 { j ^= bit; bit >>= 1 }
        j ^= bit
        if i < j { re.swapAt(i, j); im.swapAt(i, j) }
    }
    var len = 2
    while len <= n {
        let ang = -TAU / Double(len)
        let wr = cos(ang), wi = sin(ang)
        var i = 0
        while i < n {
            var cr = 1.0, ci = 0.0
            for k in 0..<(len / 2) {
                let a = i + k, b = i + k + len / 2
                let tr = re[b] * cr - im[b] * ci
                let ti = re[b] * ci + im[b] * cr
                re[b] = re[a] - tr; im[b] = im[a] - ti
                re[a] += tr; im[a] += ti
                let ncr = cr * wr - ci * wi
                ci = cr * wi + ci * wr; cr = ncr
            }
            i += len
        }
        len <<= 1
    }
}

func colorRamp(_ x: Double) -> (UInt8, UInt8, UInt8) {
    // dark purple -> magenta -> orange -> pale yellow
    let stops: [(Double, Double, Double, Double)] = [(0, 0.02, 0.01, 0.06), (0.3, 0.32, 0.05, 0.45),
                                                       (0.6, 0.85, 0.25, 0.3), (0.85, 0.99, 0.65, 0.2), (1.0, 1.0, 0.97, 0.75)]
    let v = clamp(x, 0, 1)
    var k = 0
    while k < stops.count - 2 && v > stops[k + 1].0 { k += 1 }
    let a = stops[k], b = stops[k + 1]
    let t = (v - a.0) / (b.0 - a.0)
    return (UInt8(255 * lerp(a.1, b.1, t)), UInt8(255 * lerp(a.2, b.2, t)), UInt8(255 * lerp(a.3, b.3, t)))
}

func writeSpectrogram(_ input: [Float], to path: String, width wIn: Int = 1000, height: Int = 300) {
    let width = min(wIn, max(200, input.count / 4))
    let wave = 90
    let H = height + wave
    var px = [UInt8](repeating: 20, count: width * H * 4)
    let n = input.count < 22050 ? 512 : (input.count < 66150 ? 1024 : 2048)
    let x = [Float](repeating: 0, count: n / 2) + input + [Float](repeating: 0, count: n / 2)
    let hop = max(1, (x.count - n) / width)
    let win = (0..<n).map { 0.5 - 0.5 * cos(TAU * Double($0) / Double(n - 1)) }
    let fLo = 30.0, fHi = 20000.0
    for col in 0..<width {
        let start = col * hop
        var re = [Double](repeating: 0, count: n), im = [Double](repeating: 0, count: n)
        for i in 0..<n where start + i < x.count { re[i] = Double(x[start + i]) * win[i] }
        fft(&re, &im)
        for row in 0..<height {
            let f0 = fLo * pow(fHi / fLo, Double(row) / Double(height))
            let f1 = fLo * pow(fHi / fLo, Double(row + 1) / Double(height))
            let b0 = max(1, Int(f0 / SR * Double(n))), b1 = max(b0, Int(f1 / SR * Double(n)))
            var m = 0.0
            for b in b0...min(b1, n / 2 - 1) { m = max(m, re[b] * re[b] + im[b] * im[b]) }
            let db = 10 * log10(m / Double(n) + 1e-12)
            let (r, g, bl) = colorRamp((db + 75) / 75)
            let y = wave + (height - 1 - row)
            let o = (y * width + col) * 4
            px[o] = r; px[o + 1] = g; px[o + 2] = bl; px[o + 3] = 255
        }
        // waveform peak strip
        var pk: Float = 0
        let c0 = start + n / 2
        for i in c0..<min(x.count, c0 + max(hop, 1)) { pk = max(pk, abs(x[i])) }
        let hgt = Int(Double(pk) * Double(wave / 2 - 2))
        for y in (wave / 2 - hgt)...(wave / 2 + hgt) {
            let o = (y * width + col) * 4
            px[o] = 120; px[o + 1] = 220; px[o + 2] = 210; px[o + 3] = 255
        }
    }
    // 1 kHz / 5 kHz / 10 kHz guide ticks
    for f in [100.0, 1000.0, 5000.0, 10000.0] {
        let row = Int(log(f / fLo) / log(fHi / fLo) * Double(height))
        let y = wave + (height - 1 - row)
        for c in 0..<12 { let o = (y * width + c) * 4; px[o] = 255; px[o + 1] = 255; px[o + 2] = 255; px[o + 3] = 255 }
    }
    let cs = CGColorSpaceCreateDeviceRGB()
    guard let ctx = CGContext(data: &px, width: width, height: H, bitsPerComponent: 8, bytesPerRow: width * 4, space: cs,
                              bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue),
          let img = ctx.makeImage(),
          let dest = CGImageDestinationCreateWithURL(URL(fileURLWithPath: path) as CFURL, UTType.png.identifier as CFString, 1, nil)
    else { print("spectrogram failed for \(path)"); return }
    CGImageDestinationAddImage(dest, img, nil)
    CGImageDestinationFinalize(dest)
}
