// SoundForge - synthesized instruments (melodic voices + drum kit). Shared by music and SFX.

import Foundation

/// A note renderer: (frequency Hz, gate seconds, velocity 0...1, timbre param 0...1, rng) -> mono buffer.
typealias Synth = (Double, Double, Double, Double, inout RNG) -> Buf

// MARK: - Mallets, bells, plucked

func marimbaNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let d1 = clamp(0.5 * sqrt(220.0 / f), 0.10, 0.85)
    var out = modal(f, [Partial(1.0, 1.0, d1),
                        Partial(3.93, 0.20 + 0.18 * vel, d1 * 0.20),
                        Partial(9.24, 0.04 + 0.05 * vel, d1 * 0.06)],
                    dur: d1 * 6.0 + 0.03, attack: 0.0012)
    let fk = min(f * 2.5, 4500.0)
    let knock = svf(noise(0.012, seed: rng.next(), amp: { t in percEnv(t, 0.0002, 0.0018) }), .bp, fc: { _ in fk }, q: 1.2)
    mixInto(&out, knock, at: 0, gain: 0.18 + 0.1 * vel)
    return out
}

func kalimbaNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let d1 = clamp(0.9 * sqrt(330.0 / f), 0.25, 1.5)
    var out = modal(f, [Partial(1.0, 1.0, d1),
                        Partial(2.0, 0.05, d1 * 0.3),
                        Partial(5.92, 0.10 + 0.08 * vel, 0.10),
                        Partial(14.1, 0.03, 0.025)],
                    dur: d1 * 5.5, attack: 0.0015, pitchDrop: 0.006, pitchTau: 0.012)
    let thumb = biquad(noise(0.02, seed: rng.next(), amp: { t in percEnv(t, 0.0005, 0.004) }), .lp, 1400)
    mixInto(&out, thumb, at: 0, gain: 0.15)
    return out
}

func glockNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let d = clamp(1.1 * sqrt(1000.0 / f), 0.35, 1.4)
    var out = modal(f, [Partial(1.0, 1.0, d),
                        Partial(2.76, 0.30, d * 0.3),
                        Partial(5.40, 0.09, d * 0.12),
                        Partial(8.93, 0.035, d * 0.05)],
                    dur: d * 5.0, attack: 0.0008)
    let click = biquad(noise(0.01, seed: rng.next(), amp: { t in percEnv(t, 0.0002, 0.0007) }), .hp, 4000)
    mixInto(&out, click, at: 0, gain: 0.05)
    return out
}

func fmBellNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let d = clamp(0.9 * sqrt(800.0 / f), 0.3, 1.6)
    let idx0 = 1.0 + 1.4 * vel
    var out = fmTone(d * 5.0, fc: { _ in f }, ratio: 2.0,
                     index: { t in idx0 * exp(-t / (d * 0.22)) + 0.12 },
                     amp: { t in percEnv(t, 0.001, d) })
    let f2 = f * 2.0 * cents(3)
    let sh = tone(d * 4.0, freq: { _ in f2 }, amp: { t in percEnv(t, 0.001, d * 0.4) * 0.16 })
    mixInto(&out, sh, at: 0)
    return out
}

func steelNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let d = clamp(0.55 * sqrt(500.0 / f), 0.25, 0.9)
    var out = modal(f, [Partial(1.0, 1.0, d),
                        Partial(2.0, 0.50, d * 0.75),
                        Partial(2.006, 0.14, d * 0.7),
                        Partial(3.0, 0.20, d * 0.45),
                        Partial(4.02, 0.10, d * 0.3),
                        Partial(5.04, 0.04, d * 0.2)],
                    dur: d * 5.0, attack: 0.002, pitchDrop: 0.004, pitchTau: 0.02)
    let th = biquad(noise(0.025, seed: rng.next(), amp: { t in percEnv(t, 0.0006, 0.005) }), .lp, 900)
    mixInto(&out, th, at: 0, gain: 0.22)
    return out
}

func harpNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let d = clamp(1.0 * sqrt(400.0 / f), 0.25, 1.4)
    var parts: [Partial] = []
    for h in 1...7 {
        let hd = Double(h)
        let amp = pow(hd, -1.6) * (h == 1 ? 1.0 : 0.8)
        parts.append(Partial(hd * (1.0 + 0.0004 * hd * hd), amp, d / (1.0 + 0.5 * (hd - 1.0))))
    }
    return modal(f, parts, dur: d * 5.0, attack: 0.0015)
}

// MARK: - Subtractive synth voices

func pluckNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let n = nsamp(gate + 0.45)
    var out = zeros(n)
    var s1 = Saw(phase: rng.uni()), s2 = Saw(phase: rng.uni()), sq = Pulse(phase: rng.uni())
    let d1 = cents(-7 + rng.bi()), d2 = cents(7 + rng.bi())
    var flt = SVF()
    let bright = 2.0 + 10.0 * p
    for i in 0..<n {
        let t = Double(i) / SR
        if i % 8 == 0 { flt.set(min(f * (1.2 + bright * exp(-t / 0.09)), 14000), 0.9) }
        let x = 0.5 * s1.next(f * d1) + 0.5 * s2.next(f * d2) + 0.25 * sq.next(f * 0.5, 0.5)
        let env = adsr(t, a: 0.002, d: 0.18, s: 0.15, r: 0.06, gate: gate)
        out[i] = flt.lp(x) * env
    }
    return out
}

func leadSquareNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let rel = 0.09
    let n = nsamp(gate + rel * 6)
    var out = zeros(n)
    var pu = Pulse(phase: 0), sw = Saw(phase: rng.uni()), sub = Sine()
    var flt = SVF()
    let vph = rng.uni()
    for i in 0..<n {
        let t = Double(i) / SR
        let vibDepth = 0.12 * smoothstep(0.15, 0.4, t)
        let ff = f * semis(vibDepth * sin(TAU * (5.6 * t + vph))) * cents(-25 * exp(-t / 0.02))
        let pw = 0.5 + 0.12 * sin(TAU * 0.9 * t)
        let x = 0.6 * pu.next(ff, pw) + 0.35 * sw.next(ff * cents(6)) + 0.25 * sub.next(ff)
        if i % 8 == 0 { flt.set(min(ff * (3.0 + 6.0 * vel * exp(-t / 0.12)) + 1200, 12000), 1.0) }
        let env = adsr(t, a: 0.004, d: 0.22, s: 0.72, r: rel, gate: gate)
        out[i] = tanh(1.4 * flt.lp(x)) * env
    }
    return out
}

func leadSawNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let rel = 0.12
    let n = nsamp(gate + rel * 6)
    var out = zeros(n)
    var s1 = Saw(phase: rng.uni()), s2 = Saw(phase: rng.uni()), s3 = Saw(phase: rng.uni())
    var sub = Pulse(phase: rng.uni())
    var flt = SVF()
    let vph = rng.uni()
    let c1 = cents(-9), c3 = cents(9)
    for i in 0..<n {
        let t = Double(i) / SR
        let vib = semis(0.1 * smoothstep(0.2, 0.45, t) * sin(TAU * (5.2 * t + vph)))
        let ff = f * vib
        let x = 0.4 * s1.next(ff * c1) + 0.45 * s2.next(ff) + 0.4 * s3.next(ff * c3) + 0.18 * sub.next(ff * 0.5, 0.5)
        if i % 8 == 0 { flt.set(min(ff * 3.5 + 1500 + 3500 * vel * exp(-t / 0.15), 13000), 0.9) }
        let env = adsr(t, a: 0.006, d: 0.3, s: 0.75, r: rel, gate: gate)
        out[i] = tanh(1.2 * flt.lp(x)) * env * 0.8
    }
    return out
}

func brassNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let rel = 0.12
    let n = nsamp(gate + rel * 6)
    var out = zeros(n)
    var s1 = Saw(phase: rng.uni()), s2 = Saw(phase: rng.uni()), s3 = Saw(phase: rng.uni())
    var pu = Pulse(phase: rng.uni())
    var flt = SVF()
    let vph = rng.uni()
    let c1 = cents(-8 + rng.bi()), c3 = cents(7 + rng.bi())
    for i in 0..<n {
        let t = Double(i) / SR
        let scoop = cents(-45 * exp(-t / 0.035))
        let vib = semis(0.1 * smoothstep(0.18, 0.4, t) * sin(TAU * (5.2 * t + vph)))
        let ff = f * scoop * vib
        let x = 0.4 * s1.next(ff * c1) + 0.4 * s2.next(ff) + 0.4 * s3.next(ff * c3) + 0.3 * pu.next(ff, 0.42)
        let envA = t < 0.03 ? t / 0.03 : 0.55 + 0.45 * exp(-(t - 0.03) / 0.18)
        let amp = adsr(t, a: 0.018, d: 0.25, s: 0.82, r: rel, gate: gate)
        if i % 8 == 0 { flt.set(clamp(ff * (1.2 + (2.5 + 5.0 * vel) * envA * (0.4 + 0.6 * amp)), 300, 12000), 0.8) }
        out[i] = tanh(1.3 * flt.lp(x)) * amp * 0.85
    }
    return out
}

/// Muted horn with a vocal "wah" filter (resonant low-pass opening then closing).
func wahHornNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let rel = 0.15
    let n = nsamp(gate + rel * 6)
    var out = zeros(n)
    var s1 = Saw(phase: rng.uni()), s2 = Saw(phase: rng.uni()), pu = Pulse(phase: rng.uni())
    var flt = SVF(), form = SVF()
    let vph = rng.uni()
    for i in 0..<n {
        let t = Double(i) / SR
        // long notes (p > 0.5) get a wide sad vibrato and a gentle droop at the end
        let vibAmt = p > 0.5 ? 0.28 * smoothstep(0.25, 0.6, t) : 0.06
        let droop = p > 0.5 ? -1.0 * smoothstep(gate * 0.55, gate + 0.1, t) : 0.0
        let ff = f * semis(vibAmt * sin(TAU * (5.0 * t + vph)) + droop) * cents(-35 * exp(-t / 0.04))
        let x = 0.5 * s1.next(ff) + 0.5 * s2.next(ff * cents(5)) + 0.25 * pu.next(ff, 0.3)
        // wah contour: closed -> open (80 ms) -> half closed
        let open = smoothstep(0.0, 0.08, t) * (0.45 + 0.55 * exp(-max(0, t - 0.08) / (p > 0.5 ? 0.35 : 0.12)))
        if i % 8 == 0 {
            flt.set(clamp(380 + 2000 * open, 200, 6000), 2.6)
            form.set(1100, 1.2)
        }
        let y = flt.lp(x)
        let amp = adsr(t, a: 0.03, d: 0.3, s: 0.8, r: rel, gate: gate)
        out[i] = tanh(1.2 * (y + 0.25 * form.bp(y))) * amp
    }
    return out
}

func padNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let att = 0.22, rel = 0.45
    let n = nsamp(gate + rel * 5.5)
    var out = zeros(n)
    var saws = [Saw(phase: rng.uni()), Saw(phase: rng.uni()), Saw(phase: rng.uni())]
    var dets: [Double] = []
    for v in 0..<3 { dets.append(cents((Double(v) - 1.0) * 11.0 + rng.bi() * 2.5)) }
    var tri = Tri(phase: rng.uni())
    var flt = SVF()
    let lph = rng.uni()
    let baseCut = 600.0 + 2900.0 * p
    for i in 0..<n {
        let t = Double(i) / SR
        if i % 16 == 0 { flt.set(min(baseCut * (1.0 + 0.18 * sin(TAU * (0.15 * t + lph))), 9000), 0.75) }
        var x = 0.0
        for v in 0..<3 { x += saws[v].next(f * dets[v]) }
        x = x / 3.0 * 0.8 + 0.35 * tri.next(f)
        out[i] = flt.lp(x) * adsr(t, a: att, d: 0.8, s: 0.85, r: rel, gate: gate)
    }
    return out
}

func fluteNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let rel = 0.12
    let n = nsamp(gate + rel * 6)
    var out = zeros(n)
    var ph = 0.0
    var nz = RNG(rng.next())
    var breath = SVF(f * 2.0, 2.0)
    let vph = rng.uni()
    for i in 0..<n {
        let t = Double(i) / SR
        let vib = semis(0.08 * smoothstep(0.2, 0.5, t) * sin(TAU * (5.0 * t + vph)))
        let ff = f * vib
        let s = sin(TAU * ph) + 0.16 * sin(TAU * 2 * ph) + 0.05 * sin(TAU * 3 * ph)
        ph += ff / SR; if ph >= 1 { ph -= 1 }
        let amp = adsr(t, a: 0.06, d: 0.4, s: 0.85, r: rel, gate: gate)
        let chiff = percEnv(t, 0.002, 0.02)
        let b = breath.bp(nz.bi()) * (0.08 * amp + 0.25 * chiff)
        out[i] = s * amp * 0.8 + b
    }
    return out
}

func arpNote(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let n = nsamp(gate + 0.25)
    var out = zeros(n)
    var pu = Pulse(phase: rng.uni()), sw = Saw(phase: rng.uni())
    var flt = SVF()
    let pw = 0.28 + 0.1 * rng.uni()
    for i in 0..<n {
        let t = Double(i) / SR
        if i % 8 == 0 { flt.set(min(400 + f + (900 + 5000 * p) * exp(-t / 0.06), 13000), 1.6) }
        let x = 0.6 * pu.next(f, pw) + 0.4 * sw.next(f * cents(5))
        out[i] = flt.lp(x) * adsr(t, a: 0.0015, d: 0.09, s: 0.25, r: 0.03, gate: gate)
    }
    return out
}

// MARK: - Bass

enum BassStyle { case round, tropical, drive, synth, boss }

func bassSynth(_ style: BassStyle) -> Synth {
    return { f, gate, vel, p, rng in
        let rel = 0.05
        let n = nsamp(gate + rel * 6)
        var out = zeros(n)
        var s1 = Saw(phase: rng.uni()), s2 = Saw(phase: rng.uni())
        var pu = Pulse(phase: rng.uni())
        var sub = Sine(), tri = Tri(phase: 0.25)
        var flt = SVF()
        var ph2 = 0.0
        for i in 0..<n {
            let t = Double(i) / SR
            var y = 0.0
            switch style {
            case .round:
                let ff = f * cents(10 * exp(-t / 0.015))
                let s = sub.next(ff) + 0.3 * tri.next(ff) + 0.12 * sin(TAU * ph2)
                ph2 += 2 * ff / SR; if ph2 >= 1 { ph2 -= 1 }
                if i == 0 { flt.set(1500, 0.7) }
                y = tanh(1.3 * flt.lp(s)) * adsr(t, a: 0.004, d: 0.35, s: 0.55, r: rel, gate: gate)
            case .tropical:
                let ff = f * (1.0 + 0.06 * exp(-t / 0.01))
                let s = sub.next(ff) + 0.35 * tri.next(ff)
                if i == 0 { flt.set(1200, 0.7) }
                y = tanh(1.5 * flt.lp(s)) * adsr(t, a: 0.003, d: 0.2, s: 0.32, r: 0.04, gate: gate)
            case .drive:
                let x = 0.5 * s1.next(f * cents(-4)) + 0.5 * s2.next(f * cents(4))
                if i % 8 == 0 { flt.set(180 + f * 2 + 1400 * vel * exp(-t / 0.07), 1.2) }
                y = tanh(1.6 * (flt.lp(x) + 0.7 * sub.next(f))) * adsr(t, a: 0.002, d: 0.15, s: 0.7, r: 0.03, gate: gate)
            case .synth:
                let x = 0.55 * pu.next(f, 0.35) + 0.45 * s1.next(f)
                if i % 8 == 0 { flt.set(200 + f * 1.5 + 2200 * vel * exp(-t / 0.06), 2.2) }
                y = tanh(1.4 * (flt.lp(x) + 0.5 * sub.next(f))) * adsr(t, a: 0.002, d: 0.12, s: 0.65, r: 0.03, gate: gate)
            case .boss:
                let x = 0.5 * s1.next(f * cents(-8)) + 0.5 * s2.next(f * cents(8))
                if i % 8 == 0 { flt.set(150 + f * 1.5 + 1800 * vel * exp(-t / 0.05), 1.4) }
                y = tanh(2.5 * (flt.lp(x) * 0.8 + 0.8 * sub.next(f))) * 0.7 * adsr(t, a: 0.002, d: 0.1, s: 0.75, r: 0.025, gate: gate)
            }
            out[i] = y
        }
        return out
    }
}

// MARK: - Drums

enum KickStyle { case soft, round, punchy, boss }

func kickSample(_ style: KickStyle, seed: UInt64) -> Buf {
    var r = RNG(seed)
    var f0 = 170.0, f1 = 50.0, ptau = 0.032, atau = 0.26, click = 0.2, drive = 1.4
    switch style {
    case .soft: f0 = 150; f1 = 52; ptau = 0.035; atau = 0.22; click = 0.12; drive = 1.2
    case .round: f0 = 170; f1 = 50; ptau = 0.032; atau = 0.26; click = 0.2; drive = 1.4
    case .punchy: f0 = 220; f1 = 48; ptau = 0.028; atau = 0.30; click = 0.35; drive = 1.8
    case .boss: f0 = 200; f1 = 42; ptau = 0.04; atau = 0.36; click = 0.3; drive = 2.2
    }
    f0 *= 1.0 + 0.02 * r.bi()
    let dur = atau * 3.0
    var body = tone(dur, freq: { t in f1 + (f0 - f1) * exp(-t / ptau) }, amp: { t in percEnv(t, 0.0012, atau) })
    var c = noise(0.012, seed: r.next(), amp: { t in percEnv(t, 0.0002, 0.0012) })
    c = biquad(biquad(c, .hp, 1500), .lp, 9000)
    mixInto(&body, c, at: 0, gain: click)
    return truncated(saturate(body, drive: drive), dur, fade: 0.05)
}

func snareSample(seed: UInt64, pitch: Double = 190, snappy: Double = 1.0, decay: Double = 0.13) -> Buf {
    let dur = 0.42
    var out = tone(dur, freq: { t in pitch * (1.0 + 0.25 * exp(-t / 0.012)) }, amp: { t in percEnv(t, 0.0008, 0.05) })
    out = scaled(out, 0.55)
    let t2 = tone(dur, freq: { t in pitch * 1.72 * (1.0 + 0.2 * exp(-t / 0.01)) }, amp: { t in percEnv(t, 0.0008, 0.03) })
    mixInto(&out, t2, at: 0, gain: 0.25)
    var nz = noise(dur, seed: seed, amp: { t in percEnv(t, 0.0005, decay) })
    nz = biquad(biquad(biquad(nz, .hp, 1100), .peak, 4500, q: 1.0, gainDB: 3), .lp, 10000)
    mixInto(&out, nz, at: 0, gain: 0.75 * snappy)
    return truncated(saturate(out, drive: 1.3), dur, fade: 0.05)
}

func clapSample(seed: UInt64) -> Buf {
    var r = RNG(seed)
    let offs = [0.0, 0.008 + r.range(-0.001, 0.001), 0.017 + r.range(-0.0015, 0.0015), 0.027 + r.range(-0.002, 0.002)]
    let dur = 0.4
    var nz = noise(dur, seed: r.next(), amp: { t in
        var e = 0.0
        for k in 0..<3 { e += percEnv(t - offs[k], 0.0004, 0.0045) }
        e += percEnv(t - offs[3], 0.0004, 0.11)
        return e
    })
    nz = biquad(biquad(biquad(nz, .bp, 1250, q: 0.9), .hp, 700), .peak, 2500, q: 1.0, gainDB: 3)
    return truncated(nz, dur, fade: 0.05)
}

func hatSample(seed: UInt64, open: Bool) -> Buf {
    let dur = open ? 0.5 : 0.09
    let tau = open ? 0.16 : 0.022
    let freqs = [205.3, 304.4, 369.6, 522.7, 540.0, 800.0].map { $0 * 1.7 }
    let n = nsamp(dur)
    var r = RNG(seed)
    var osc = freqs.map { _ in Pulse(phase: r.uni()) }
    var out = zeros(n)
    for i in 0..<n {
        var m = 0.0
        for k in 0..<osc.count { m += osc[k].next(freqs[k]) }
        out[i] = 0.55 * r.bi() + 0.45 * m / 6.0
    }
    out = biquad(biquad(out, .hp, 7000, q: 0.8), .lp, 12500)
    out = applyEnv(out, { t in percEnv(t, 0.0005, tau) })
    return truncated(out, dur, fade: 0.02)
}

func shakerSample(seed: UInt64) -> Buf {
    var s = noise(0.12, seed: seed, amp: { t in percEnv(t, 0.006, 0.028) })
    s = biquad(biquad(s, .bp, 5500, q: 1.0), .lp, 10000)
    return s
}

func rimSample(seed: UInt64) -> Buf {
    var out = modal(1650, [Partial(1.0, 1.0, 0.012), Partial(2.62, 0.4, 0.007), Partial(0.31, 0.35, 0.02)], dur: 0.09, attack: 0.0003)
    let c = biquad(noise(0.01, seed: seed, amp: { t in percEnv(t, 0.0001, 0.0008) }), .hp, 2500)
    mixInto(&out, c, at: 0, gain: 0.4)
    return out
}

func snapSample(seed: UInt64) -> Buf {
    var out = biquad(noise(0.12, seed: seed, amp: { t in percEnv(t, 0.0006, 0.018) }), .bp, 2200, q: 1.6)
    out = scaled(out, 2.0)
    let tn = tone(0.05, freq: { _ in 1800 }, amp: { t in percEnv(t, 0.0005, 0.006) * 0.25 })
    mixInto(&out, tn, at: 0)
    return out
}

func tomSample(_ f: Double, seed: UInt64) -> Buf {
    let dur = 0.6
    var out = tone(dur, freq: { t in f * (1.0 + 0.6 * exp(-t / 0.03)) }, amp: { t in percEnv(t, 0.001, 0.2) }, harmonics: [1.0, 0.15])
    let st = biquad(noise(0.02, seed: seed, amp: { t in percEnv(t, 0.0003, 0.008) }), .lp, 3000)
    mixInto(&out, st, at: 0, gain: 0.3)
    return truncated(saturate(out, drive: 1.3), dur, fade: 0.05)
}

func congaSample(_ f: Double, seed: UInt64, slap: Bool) -> Buf {
    let tau = slap ? 0.07 : 0.13
    var out = modal(f, [Partial(1.0, 1.0, tau), Partial(1.52, 0.25, tau * 0.5), Partial(2.13, 0.1, tau * 0.3)],
                    dur: tau * 5.0, attack: 0.0008, pitchDrop: 0.12, pitchTau: 0.01)
    let sl = biquad(noise(0.03, seed: seed, amp: { t in percEnv(t, 0.0003, 0.006) }), .bp, 1800, q: 1.0)
    mixInto(&out, sl, at: 0, gain: slap ? 0.6 : 0.15)
    return out
}

func crashSample(seed: UInt64) -> Buf {
    let dur = 2.2
    var r = RNG(seed)
    var nz = noise(dur, seed: r.next(), amp: { t in percEnv(t, 0.002, 0.55) })
    nz = biquad(biquad(biquad(nz, .hp, 3000), .peak, 8000, q: 0.8, gainDB: 2), .lp, 11000)
    let freqs = (0..<8).map { _ in r.range(380, 1200) }
    var osc = freqs.map { _ in Pulse(phase: r.uni()) }
    let n = nsamp(dur)
    var metal = zeros(n)
    for i in 0..<n {
        var m = 0.0
        for k in 0..<osc.count { m += osc[k].next(freqs[k] * 3.1) }
        metal[i] = m / 8.0 * percEnv(Double(i) / SR, 0.002, 0.45)
    }
    metal = biquad(biquad(metal, .hp, 4000), .lp, 11000)
    mixInto(&nz, metal, at: 0, gain: 0.45)
    return truncated(nz, dur, fade: 0.2)
}

func boomSample(seed: UInt64) -> Buf {
    var out = tone(1.8, freq: { t in 30.0 + 40.0 * exp(-t / 0.25) }, amp: { t in percEnv(t, 0.002, 0.6) })
    let nz = biquad(noise(0.8, seed: seed, color: .pink, amp: { t in percEnv(t, 0.002, 0.15) }), .lp, 400)
    mixInto(&out, nz, at: 0, gain: 0.3)
    return truncated(saturate(out, drive: 1.5), 1.8, fade: 0.3)
}

/// Noise riser: band-pass sweeps upward over the gate with a growing level.
func riserSynth(_ f: Double, _ gate: Double, _ vel: Double, _ p: Double, _ rng: inout RNG) -> Buf {
    let n = nsamp(gate)
    var out = zeros(n)
    var r = RNG(rng.next())
    var pink = PinkNoise()
    var flt = SVF()
    for i in 0..<n {
        let t = Double(i) / SR
        let x = t / gate
        if i % 8 == 0 { flt.set(250.0 * pow(28.0, x), 1.3) }
        let w = r.bi()
        let s = flt.bp(0.6 * w + 2.0 * pink.next(w))
        let endFade = min(1.0, (gate - t) / 0.015)
        out[i] = s * x * x * endFade
    }
    return out
}
