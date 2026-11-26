// SoundForge - DSP core: oscillators, noise, envelopes, filters, reverb, delay, buffers, WAV I/O.
// Everything here is synthesized from first principles; no samples are used anywhere.

import Foundation

let SR: Double = 44100.0
let SRI: Int = 44100
let TAU: Double = 2.0 * Double.pi

typealias Buf = [Double]

// MARK: - Math helpers

@inline(__always) func clamp(_ x: Double, _ lo: Double, _ hi: Double) -> Double {
    return x < lo ? lo : (x > hi ? hi : x)
}
@inline(__always) func mtof(_ m: Double) -> Double { return 440.0 * pow(2.0, (m - 69.0) / 12.0) }
@inline(__always) func cents(_ c: Double) -> Double { return pow(2.0, c / 1200.0) }
@inline(__always) func semis(_ s: Double) -> Double { return pow(2.0, s / 12.0) }
@inline(__always) func dbg(_ db: Double) -> Double { return pow(10.0, db / 20.0) }
@inline(__always) func nsamp(_ sec: Double) -> Int { return max(1, Int((sec * SR).rounded())) }
@inline(__always) func soff(_ sec: Double) -> Int { return max(0, Int((sec * SR).rounded())) }
@inline(__always) func smoothstep(_ e0: Double, _ e1: Double, _ x: Double) -> Double {
    let t = clamp((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)
}
@inline(__always) func lerp(_ a: Double, _ b: Double, _ t: Double) -> Double { return a + (b - a) * t }

// MARK: - Deterministic RNG (xorshift64*)

struct RNG {
    var s: UInt64
    init(_ seed: UInt64) {
        s = (seed &+ 0x9E3779B97F4A7C15) &* 0xBF58476D1CE4E5B9
        if s == 0 { s = 0x1234567 }
        for _ in 0..<4 { _ = next() }
    }
    @inline(__always) mutating func next() -> UInt64 {
        s ^= s >> 12; s ^= s << 25; s ^= s >> 27
        return s &* 2685821657736338717
    }
    @inline(__always) mutating func uni() -> Double { return Double(next() >> 11) / 9007199254740992.0 }
    @inline(__always) mutating func bi() -> Double { return uni() * 2.0 - 1.0 }
    @inline(__always) mutating func range(_ a: Double, _ b: Double) -> Double { return a + (b - a) * uni() }
    @inline(__always) mutating func int(_ n: Int) -> Int { return n <= 1 ? 0 : Int(next() % UInt64(n)) }
    mutating func logRange(_ a: Double, _ b: Double) -> Double { return a * pow(b / a, uni()) }
    mutating func gauss() -> Double {
        let u1 = max(uni(), 1e-12), u2 = uni()
        return sqrt(-2.0 * log(u1)) * cos(TAU * u2)
    }
}

// MARK: - Envelopes

/// Raised-cosine attack followed by exponential decay with time-constant `tau`.
@inline(__always) func percEnv(_ t: Double, _ att: Double, _ tau: Double) -> Double {
    if t < 0 { return 0 }
    if t < att { return 0.5 - 0.5 * cos(Double.pi * t / att) }
    return exp(-(t - att) / tau)
}

@inline(__always) func adsrLevel(_ t: Double, _ a: Double, _ d: Double, _ s: Double) -> Double {
    if t < a { let x = t / a; return x * (2.0 - x) }   // slightly convex attack
    return s + (1.0 - s) * exp(-(t - a) / d)
}

/// ADSR with exponential decay/release (d and r are time constants). Release starts at `gate`.
@inline(__always) func adsr(_ t: Double, a: Double, d: Double, s: Double, r: Double, gate: Double) -> Double {
    if t < 0 { return 0 }
    if t < gate { return adsrLevel(t, a, d, s) }
    return adsrLevel(gate, a, d, s) * exp(-(t - gate) / r)
}

/// Smooth bell-shaped envelope (rise to peak at `peak`, fall to zero at `end`).
@inline(__always) func bellEnv(_ t: Double, _ start: Double, _ peak: Double, _ end: Double) -> Double {
    if t <= start || t >= end { return 0 }
    if t < peak { let x = (t - start) / (peak - start); return 0.5 - 0.5 * cos(Double.pi * x) }
    let x = (t - peak) / (end - peak)
    return 0.5 + 0.5 * cos(Double.pi * x)
}

// MARK: - Oscillators

@inline(__always) func polyBlep(_ t: Double, _ dt: Double) -> Double {
    if t < dt { let x = t / dt; return x + x - x * x - 1.0 }
    if t > 1.0 - dt { let x = (t - 1.0) / dt; return x * x + x + x + 1.0 }
    return 0.0
}

struct Saw {
    var p: Double
    init(phase: Double = 0) { p = phase - floor(phase) }
    @inline(__always) mutating func next(_ f: Double) -> Double {
        let dt = min(abs(f) / SR, 0.45)
        var y = 2.0 * p - 1.0
        y -= polyBlep(p, dt)
        p += dt
        if p >= 1.0 { p -= 1.0 }
        return y
    }
}

struct Pulse {
    var p: Double
    init(phase: Double = 0) { p = phase - floor(phase) }
    @inline(__always) mutating func next(_ f: Double, _ pw: Double = 0.5) -> Double {
        let dt = min(abs(f) / SR, 0.45)
        var y = p < pw ? 1.0 : -1.0
        y += polyBlep(p, dt)
        var q = p - pw
        if q < 0 { q += 1.0 }
        y -= polyBlep(q, dt)
        p += dt
        if p >= 1.0 { p -= 1.0 }
        return y
    }
}

struct Sine {
    var p: Double
    init(phase: Double = 0) { p = phase }
    @inline(__always) mutating func next(_ f: Double) -> Double {
        let y = sin(TAU * p)
        p += f / SR
        if p >= 1.0 { p -= floor(p) }
        return y
    }
}

struct Tri {
    var p: Double
    init(phase: Double = 0) { p = phase }
    @inline(__always) mutating func next(_ f: Double) -> Double {
        let y = 1.0 - 4.0 * abs(p - 0.5)
        p += f / SR
        if p >= 1.0 { p -= floor(p) }
        return y
    }
}

// MARK: - Noise

struct PinkNoise {
    var b0 = 0.0, b1 = 0.0, b2 = 0.0, b3 = 0.0, b4 = 0.0, b5 = 0.0, b6 = 0.0
    @inline(__always) mutating func next(_ w: Double) -> Double {
        b0 = 0.99886 * b0 + w * 0.0555179
        b1 = 0.99332 * b1 + w * 0.0750759
        b2 = 0.96900 * b2 + w * 0.1538520
        b3 = 0.86650 * b3 + w * 0.3104856
        b4 = 0.55000 * b4 + w * 0.5329522
        b5 = -0.7616 * b5 - w * 0.0168980
        let out = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362
        b6 = w * 0.115926
        return out * 0.11
    }
}

struct BrownNoise {
    var y = 0.0
    @inline(__always) mutating func next(_ w: Double) -> Double {
        y = (y + 0.02 * w) / 1.02
        return y * 3.5
    }
}

enum NoiseColor { case white, pink, brown }

// MARK: - Filters

/// Topology-preserving state-variable filter (Simper). Stable under fast modulation.
struct SVF {
    var ic1 = 0.0, ic2 = 0.0
    var a1 = 0.0, a2 = 0.0, a3 = 0.0, k = 1.0
    init() {}
    init(_ fc: Double, _ q: Double) { set(fc, q) }
    @inline(__always) mutating func set(_ fc: Double, _ q: Double) {
        let f = clamp(fc, 8.0, SR * 0.45)
        let g = tan(Double.pi * f / SR)
        k = 1.0 / max(q, 0.05)
        a1 = 1.0 / (1.0 + g * (g + k))
        a2 = g * a1
        a3 = g * a2
    }
    /// returns (low, band, high)
    @inline(__always) mutating func tick(_ v0: Double) -> (Double, Double, Double) {
        let v3 = v0 - ic2
        let v1 = a1 * ic1 + a2 * v3
        let v2 = ic2 + a2 * ic1 + a3 * v3
        ic1 = 2.0 * v1 - ic1
        ic2 = 2.0 * v2 - ic2
        return (v2, v1, v0 - k * v1 - v2)
    }
    @inline(__always) mutating func lp(_ x: Double) -> Double { return tick(x).0 }
    @inline(__always) mutating func bp(_ x: Double) -> Double { return tick(x).1 }
    @inline(__always) mutating func hp(_ x: Double) -> Double { return tick(x).2 }
}

struct Biquad {
    enum Kind { case lp, hp, bp, notch, peak, lowShelf, highShelf }
    var b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0
    var z1 = 0.0, z2 = 0.0
    init() {}
    init(_ k: Kind, _ fc: Double, q: Double = 0.7071, gainDB: Double = 0) { set(k, fc, q: q, gainDB: gainDB) }
    mutating func set(_ k: Kind, _ fc: Double, q: Double = 0.7071, gainDB: Double = 0) {
        let f = clamp(fc, 5.0, SR * 0.49)
        let w0 = TAU * f / SR
        let cw = cos(w0), sw = sin(w0)
        let alpha = sw / (2.0 * q)
        let A = pow(10.0, gainDB / 40.0)
        var nb0 = 0.0, nb1 = 0.0, nb2 = 0.0, na0 = 1.0, na1 = 0.0, na2 = 0.0
        switch k {
        case .lp:
            nb0 = (1 - cw) / 2; nb1 = 1 - cw; nb2 = (1 - cw) / 2
            na0 = 1 + alpha; na1 = -2 * cw; na2 = 1 - alpha
        case .hp:
            nb0 = (1 + cw) / 2; nb1 = -(1 + cw); nb2 = (1 + cw) / 2
            na0 = 1 + alpha; na1 = -2 * cw; na2 = 1 - alpha
        case .bp:
            nb0 = alpha; nb1 = 0; nb2 = -alpha
            na0 = 1 + alpha; na1 = -2 * cw; na2 = 1 - alpha
        case .notch:
            nb0 = 1; nb1 = -2 * cw; nb2 = 1
            na0 = 1 + alpha; na1 = -2 * cw; na2 = 1 - alpha
        case .peak:
            nb0 = 1 + alpha * A; nb1 = -2 * cw; nb2 = 1 - alpha * A
            na0 = 1 + alpha / A; na1 = -2 * cw; na2 = 1 - alpha / A
        case .lowShelf:
            let sq = 2 * sqrt(A) * alpha
            nb0 = A * ((A + 1) - (A - 1) * cw + sq)
            nb1 = 2 * A * ((A - 1) - (A + 1) * cw)
            nb2 = A * ((A + 1) - (A - 1) * cw - sq)
            na0 = (A + 1) + (A - 1) * cw + sq
            na1 = -2 * ((A - 1) + (A + 1) * cw)
            na2 = (A + 1) + (A - 1) * cw - sq
        case .highShelf:
            let sq = 2 * sqrt(A) * alpha
            nb0 = A * ((A + 1) + (A - 1) * cw + sq)
            nb1 = -2 * A * ((A - 1) + (A + 1) * cw)
            nb2 = A * ((A + 1) + (A - 1) * cw - sq)
            na0 = (A + 1) - (A - 1) * cw + sq
            na1 = 2 * ((A - 1) - (A + 1) * cw)
            na2 = (A + 1) - (A - 1) * cw - sq
        }
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0
    }
    @inline(__always) mutating func process(_ x: Double) -> Double {
        let y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

struct OnePole {
    var y = 0.0
    var a = 0.0
    init(_ fc: Double) { a = exp(-TAU * fc / SR) }
    @inline(__always) mutating func lp(_ x: Double) -> Double { y = x * (1.0 - a) + y * a; return y }
    @inline(__always) mutating func hp(_ x: Double) -> Double { return x - lp(x) }
}

// MARK: - Freeverb-style reverb (8 combs + 4 allpasses per side)

final class CombF {
    var buf: [Double]; var idx = 0; var store = 0.0
    var fb: Double; var damp1: Double; var damp2: Double
    init(_ n: Int, fb: Double, damp: Double) {
        buf = [Double](repeating: 0, count: n); self.fb = fb; damp1 = damp; damp2 = 1 - damp
    }
    @inline(__always) func process(_ x: Double) -> Double {
        let out = buf[idx]
        store = out * damp2 + store * damp1
        buf[idx] = x + store * fb
        idx += 1; if idx >= buf.count { idx = 0 }
        return out
    }
}

final class AllpassF {
    var buf: [Double]; var idx = 0; let fb = 0.5
    init(_ n: Int) { buf = [Double](repeating: 0, count: n) }
    @inline(__always) func process(_ x: Double) -> Double {
        let b = buf[idx]
        buf[idx] = x + b * fb
        idx += 1; if idx >= buf.count { idx = 0 }
        return b - x
    }
}

final class Freeverb {
    var cl: [CombF] = [], cr: [CombF] = [], al: [AllpassF] = [], ar: [AllpassF] = []
    var preHP_L = Biquad(.hp, 220), preHP_R = Biquad(.hp, 220)
    var preLP_L = Biquad(.lp, 7500), preLP_R = Biquad(.lp, 7500)
    var preDelay: [Double]; var pdIdx = 0
    /// room 0...1 (decay), damp 0...1 (high damping), size scales delay lengths
    init(room: Double, damp: Double, size: Double = 1.0, preDelayMs: Double = 12, hp: Double = 220, lp: Double = 7500) {
        let combT = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617]
        let apT = [556, 441, 341, 225]
        let fb = room * 0.28 + 0.7
        let d = damp * 0.4
        for t in combT {
            let n = max(16, Int(Double(t) * size))
            cl.append(CombF(n, fb: fb, damp: d))
            cr.append(CombF(n + Int(23 * size), fb: fb, damp: d))
        }
        for t in apT {
            let n = max(8, Int(Double(t) * size))
            al.append(AllpassF(n)); ar.append(AllpassF(n + Int(23 * size)))
        }
        preHP_L = Biquad(.hp, hp); preHP_R = Biquad(.hp, hp)
        preLP_L = Biquad(.lp, lp); preLP_R = Biquad(.lp, lp)
        preDelay = [Double](repeating: 0, count: max(1, Int(preDelayMs * 0.001 * SR)) * 2)
    }
    @inline(__always) func process(_ inL: Double, _ inR: Double) -> (Double, Double) {
        // pre-delay (interleaved ring buffer)
        let pdL = preDelay[pdIdx * 2], pdR = preDelay[pdIdx * 2 + 1]
        preDelay[pdIdx * 2] = inL; preDelay[pdIdx * 2 + 1] = inR
        pdIdx += 1; if pdIdx * 2 >= preDelay.count { pdIdx = 0 }
        let xl = preLP_L.process(preHP_L.process(pdL))
        let xr = preLP_R.process(preHP_R.process(pdR))
        let input = (xl + xr) * 0.015
        var ol = 0.0, or = 0.0
        for c in cl { ol += c.process(input) }
        for c in cr { or += c.process(input) }
        for a in al { ol = a.process(ol) }
        for a in ar { or = a.process(or) }
        return (ol * 3.0, or * 3.0)
    }
}

/// Mono reverb convenience for SFX: returns dry + wet, extended by `tail` seconds.
func reverbMono(_ x: Buf, room: Double, damp: Double = 0.5, wet: Double, size: Double = 1.0,
                tail: Double = 0.6, preDelayMs: Double = 8, hp: Double = 300, lp: Double = 8000) -> Buf {
    let n = x.count + nsamp(tail)
    var out = zeros(n)
    let rv = Freeverb(room: room, damp: damp, size: size, preDelayMs: preDelayMs, hp: hp, lp: lp)
    for i in 0..<n {
        let s = i < x.count ? x[i] : 0.0
        let (l, r) = rv.process(s, s)
        out[i] = s + (l + r) * 0.5 * wet
    }
    return out
}

// MARK: - Ping-pong delay

final class PingPong {
    var bl: [Double], br: [Double]; var idx = 0
    let fb: Double
    var lpL: OnePole, lpR: OnePole, hpL: OnePole, hpR: OnePole
    init(delaySamples: Int, feedback: Double, damp: Double = 4500) {
        bl = [Double](repeating: 0, count: max(1, delaySamples))
        br = [Double](repeating: 0, count: max(1, delaySamples))
        fb = feedback
        lpL = OnePole(damp); lpR = OnePole(damp); hpL = OnePole(180); hpR = OnePole(180)
    }
    @inline(__always) func process(_ inL: Double, _ inR: Double) -> (Double, Double) {
        let outL = bl[idx], outR = br[idx]
        let mono = (inL + inR) * 0.5
        bl[idx] = hpL.hp(lpL.lp(mono + outR * fb))
        br[idx] = hpR.hp(lpR.lp(outL))
        idx += 1; if idx >= bl.count { idx = 0 }
        return (outL, outR)
    }
}

// MARK: - Buffer helpers

func zeros(_ n: Int) -> Buf { return [Double](repeating: 0, count: max(0, n)) }

func mixInto(_ dst: inout Buf, _ src: Buf, at offset: Int, gain: Double = 1.0) {
    if src.isEmpty { return }
    let off = max(0, offset)
    let need = off + src.count
    if need > dst.count { dst.append(contentsOf: [Double](repeating: 0, count: need - dst.count)) }
    dst.withUnsafeMutableBufferPointer { d in
        src.withUnsafeBufferPointer { s in
            for i in 0..<s.count { d[off + i] += s[i] * gain }
        }
    }
}

/// Mix at a time in seconds.
func mixAt(_ dst: inout Buf, _ src: Buf, _ sec: Double, _ gain: Double = 1.0) {
    mixInto(&dst, src, at: soff(sec), gain: gain)
}

func peakOf(_ x: Buf) -> Double {
    var p = 0.0
    for v in x { let a = abs(v); if a > p { p = a } }
    return p
}

func scaled(_ x: Buf, _ g: Double) -> Buf { return x.map { $0 * g } }

func saturate(_ x: Buf, drive: Double) -> Buf {
    let norm = 1.0 / tanh(drive)
    return x.map { tanh($0 * drive) * norm }
}

func applyEnv(_ x: Buf, _ env: (Double) -> Double) -> Buf {
    var y = x
    for i in 0..<y.count { y[i] *= env(Double(i) / SR) }
    return y
}

func biquad(_ x: Buf, _ k: Biquad.Kind, _ fc: Double, q: Double = 0.7071, gainDB: Double = 0) -> Buf {
    var f = Biquad(k, fc, q: q, gainDB: gainDB)
    var y = x
    for i in 0..<y.count { y[i] = f.process(y[i]) }
    return y
}

enum FType { case lp, bp, hp }

/// Time-varying state-variable filter. `fc` is evaluated every `every` samples.
func svf(_ x: Buf, _ type: FType, fc: (Double) -> Double, q: Double, every: Int = 4) -> Buf {
    var f = SVF()
    var y = x
    for i in 0..<y.count {
        if i % every == 0 { f.set(fc(Double(i) / SR), q) }
        let (l, b, h) = f.tick(y[i])
        switch type {
        case .lp: y[i] = l
        case .bp: y[i] = b
        case .hp: y[i] = h
        }
    }
    return y
}

func truncated(_ x: Buf, _ sec: Double, fade: Double = 0.03) -> Buf {
    let n = min(x.count, nsamp(sec))
    var y = Array(x[0..<n])
    let fo = min(n, nsamp(fade))
    for i in 0..<fo {
        let g = 0.5 - 0.5 * cos(Double.pi * Double(i) / Double(fo))
        y[n - 1 - i] *= g
    }
    return y
}

// MARK: - Generators

/// Phase-continuous additive tone with time-varying frequency and amplitude.
/// harmonics[k] is the amplitude of harmonic k+1. Harmonics above ~19 kHz are skipped.
func tone(_ dur: Double, freq: (Double) -> Double, amp: (Double) -> Double,
          harmonics: [Double] = [1.0], phase: Double = 0) -> Buf {
    let n = nsamp(dur)
    var out = zeros(n)
    var ph = phase
    for i in 0..<n {
        let t = Double(i) / SR
        let f = freq(t)
        var s = 0.0
        for h in 0..<harmonics.count {
            let a = harmonics[h]
            if a == 0 { continue }
            let hf = Double(h + 1)
            if f * hf > 19000 { break }
            s += a * sin(TAU * ph * hf)
        }
        out[i] = s * amp(t)
        ph += f / SR
        if ph >= 1.0 { ph -= floor(ph) }
    }
    return out
}

func noise(_ dur: Double, seed: UInt64, color: NoiseColor = .white, amp: (Double) -> Double) -> Buf {
    let n = nsamp(dur)
    var out = zeros(n)
    var r = RNG(seed)
    var pink = PinkNoise(); var brown = BrownNoise()
    for i in 0..<n {
        let w = r.bi()
        var s: Double
        switch color {
        case .white: s = w
        case .pink: s = pink.next(w)
        case .brown: s = brown.next(w)
        }
        out[i] = s * amp(Double(i) / SR)
    }
    return out
}

/// Two-operator FM tone: sin(2pi*fc*t + I(t) * sin(2pi*fc*ratio*t)).
func fmTone(_ dur: Double, fc: (Double) -> Double, ratio: Double, index: (Double) -> Double,
            amp: (Double) -> Double, feedback: Double = 0) -> Buf {
    let n = nsamp(dur)
    var out = zeros(n)
    var pc = 0.0, pm = 0.0, last = 0.0
    for i in 0..<n {
        let t = Double(i) / SR
        let f = fc(t)
        let m = sin(TAU * pm + feedback * last)
        last = m
        out[i] = sin(TAU * pc + index(t) * m) * amp(t)
        pc += f / SR; if pc >= 1 { pc -= floor(pc) }
        pm += f * ratio / SR; if pm >= 1 { pm -= floor(pm) }
    }
    return out
}

struct Partial {
    var ratio: Double; var amp: Double; var decay: Double
    init(_ r: Double, _ a: Double, _ d: Double) { ratio = r; amp = a; decay = d }
}

/// Modal (sum of exponentially decaying sinusoids) struck-object model.
func modal(_ f: Double, _ partials: [Partial], dur: Double, attack: Double = 0.0008,
           pitchDrop: Double = 0, pitchTau: Double = 0.01) -> Buf {
    let n = nsamp(dur)
    var out = zeros(n)
    var phases = [Double](repeating: 0, count: partials.count)
    for i in 0..<n {
        let t = Double(i) / SR
        let bend = pitchDrop == 0 ? 1.0 : (1.0 + pitchDrop * exp(-t / pitchTau))
        var s = 0.0
        for k in 0..<partials.count {
            let p = partials[k]
            let fk = f * p.ratio * bend
            if fk > 19000 { continue }
            s += p.amp * exp(-t / p.decay) * sin(TAU * phases[k])
            phases[k] += fk / SR
            if phases[k] >= 1 { phases[k] -= floor(phases[k]) }
        }
        let a = t < attack ? (0.5 - 0.5 * cos(Double.pi * t / attack)) : 1.0
        out[i] = s * a
    }
    return out
}

// MARK: - SFX finishing

/// DC/rumble removal, gentle top-end rolloff, silence trim, click-free fades, peak normalize.
func finalizeSFX(_ xin: Buf, peakDB: Double = -1.0, fadeIn: Double = 0.002, fadeOut: Double = 0.004,
                 maxLen: Double? = nil, hp: Double = 28, lp: Double = 15500) -> Buf {
    var x = biquad(xin, .hp, hp, q: 0.7071)
    x = biquad(x, .lp, lp, q: 0.7071)
    let pk = peakOf(x)
    if pk <= 0 { return x }
    let th = pk * dbg(-62)
    var s = 0
    while s < x.count - 1 && abs(x[s]) < th { s += 1 }
    var e = x.count - 1
    while e > s && abs(x[e]) < th { e -= 1 }
    x = Array(x[s...e])
    if let m = maxLen, x.count > nsamp(m) {
        x = truncated(x, m, fade: min(0.05, m * 0.15))
    }
    let fi = min(x.count, nsamp(fadeIn)), fo = min(x.count, nsamp(fadeOut))
    for i in 0..<fi { x[i] *= 0.5 - 0.5 * cos(Double.pi * Double(i) / Double(fi)) }
    for i in 0..<fo { x[x.count - 1 - i] *= 0.5 - 0.5 * cos(Double.pi * Double(i) / Double(fo)) }
    let p2 = peakOf(x)
    let g = dbg(peakDB) / p2
    return x.map { $0 * g }
}

// MARK: - WAV I/O

func writeWAV16(_ path: String, _ chans: [Buf], dither: Bool, seed: UInt64 = 1) throws {
    let nch = chans.count
    let n = chans[0].count
    var data = Data(capacity: 44 + n * nch * 2)
    func u32(_ v: UInt32) { var le = v.littleEndian; withUnsafeBytes(of: &le) { data.append(contentsOf: $0) } }
    func u16(_ v: UInt16) { var le = v.littleEndian; withUnsafeBytes(of: &le) { data.append(contentsOf: $0) } }
    data.append(contentsOf: Array("RIFF".utf8)); u32(UInt32(36 + n * nch * 2))
    data.append(contentsOf: Array("WAVE".utf8))
    data.append(contentsOf: Array("fmt ".utf8)); u32(16); u16(1); u16(UInt16(nch))
    u32(UInt32(SRI)); u32(UInt32(SRI * nch * 2)); u16(UInt16(nch * 2)); u16(16)
    data.append(contentsOf: Array("data".utf8)); u32(UInt32(n * nch * 2))
    var pcm = [Int16](repeating: 0, count: n * nch)
    var r = RNG(seed)
    for i in 0..<n {
        for c in 0..<nch {
            var v = chans[c][i] * 32767.0
            if dither { v += (r.uni() - r.uni()) }
            pcm[i * nch + c] = Int16(clamp(v.rounded(), -32768, 32767))
        }
    }
    pcm.withUnsafeBytes { data.append(contentsOf: $0) }
    try data.write(to: URL(fileURLWithPath: path))
}

struct WavInfo { var channels: Int; var sampleRate: Int; var frames: Int; var data: [[Float]] }

/// Minimal WAV reader (PCM16 / PCM24 / Float32, incl. WAVE_FORMAT_EXTENSIBLE).
func readWAV(_ path: String) -> WavInfo? {
    guard let d = FileManager.default.contents(atPath: path), d.count > 12 else { return nil }
    let bytes = [UInt8](d)
    func u16(_ o: Int) -> Int { return Int(bytes[o]) | (Int(bytes[o + 1]) << 8) }
    func u32(_ o: Int) -> Int { return u16(o) | (u16(o + 2) << 16) }
    guard String(bytes: bytes[0..<4], encoding: .ascii) == "RIFF" else { return nil }
    var pos = 12
    var fmtTag = 1, nch = 1, sr = 44100, bits = 16
    var dataOff = -1, dataLen = 0
    while pos + 8 <= bytes.count {
        let id = String(bytes: bytes[pos..<pos + 4], encoding: .ascii) ?? ""
        let len = u32(pos + 4)
        if id == "fmt " {
            fmtTag = u16(pos + 8); nch = u16(pos + 10); sr = u32(pos + 12); bits = u16(pos + 22)
            if fmtTag == 0xFFFE && len >= 40 { fmtTag = u16(pos + 8 + 24) }
        } else if id == "data" {
            dataOff = pos + 8; dataLen = min(len, bytes.count - dataOff)
        }
        pos += 8 + len + (len & 1)
    }
    guard dataOff >= 0 else { return nil }
    let bps = bits / 8
    let frames = dataLen / (bps * nch)
    var out = [[Float]](repeating: [Float](repeating: 0, count: frames), count: nch)
    for i in 0..<frames {
        for c in 0..<nch {
            let o = dataOff + (i * nch + c) * bps
            var v: Float = 0
            if fmtTag == 3 && bits == 32 {
                let u = UInt32(bytes[o]) | (UInt32(bytes[o + 1]) << 8) | (UInt32(bytes[o + 2]) << 16) | (UInt32(bytes[o + 3]) << 24)
                v = Float(bitPattern: u)
            } else if bits == 16 {
                v = Float(Int16(bitPattern: UInt16(u16(o)))) / 32768.0
            } else if bits == 24 {
                var iv = Int(bytes[o]) | (Int(bytes[o + 1]) << 8) | (Int(bytes[o + 2]) << 16)
                if iv & 0x800000 != 0 { iv -= 0x1000000 }
                v = Float(iv) / 8388608.0
            }
            out[c][i] = v
        }
    }
    return WavInfo(channels: nch, sampleRate: sr, frames: frames, data: out)
}
