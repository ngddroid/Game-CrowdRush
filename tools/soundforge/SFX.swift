// SoundForge - all sound effects. Each function returns a raw mono buffer; finalizeSFX() is applied later.

import Foundation

// MARK: - SFX building blocks

func expGlide(_ f0: Double, _ f1: Double, _ tau: Double) -> (Double) -> Double {
    return { t in f1 + (f0 - f1) * exp(-t / tau) }
}

func logSweep(_ f0: Double, _ f1: Double, _ dur: Double) -> (Double) -> Double {
    return { t in f0 * pow(f1 / f0, clamp(t / dur, 0, 1)) }
}

func norm(_ x: Buf, _ peak: Double = 1.0) -> Buf {
    let p = peakOf(x)
    return p > 0 ? x.map { $0 * peak / p } : x
}

/// Bubble / pop: a sine chirp rising by `rise` (ratio) with an exponential decay.
func bubble(_ f0: Double, rise: Double, riseTau: Double, tau: Double, att: Double = 0.0012,
            harm: [Double] = [1.0, 0.1, 0.03]) -> Buf {
    return tone(att + tau * 6.0, freq: { t in f0 * (1.0 + (rise - 1.0) * (1.0 - exp(-t / riseTau))) },
                amp: { t in percEnv(t, att, tau) }, harmonics: harm)
}

/// Resonant ping excited by a tiny noise burst (wood / plastic / metal clicks).
func resClick(_ f: Double, q: Double, seed: UInt64, burst: Double = 0.0006, dur: Double = 0.06) -> Buf {
    let ex = noise(dur, seed: seed, amp: { t in percEnv(t, 0.0001, burst) })
    return svf(ex, .bp, fc: { _ in f }, q: q, every: 1 << 30)
}

/// Glass-like inharmonic modal ping.
func glassPing(_ f: Double, tau: Double, bright: Double = 1.0) -> Buf {
    return modal(f, [Partial(1.0, 1.0, tau), Partial(2.32, 0.45 * bright, tau * 0.6),
                     Partial(4.25, 0.2 * bright, tau * 0.35), Partial(6.63, 0.08 * bright, tau * 0.2)],
                 dur: tau * 6.0 + 0.01, attack: 0.0006)
}

/// Candy chime: FM bell body plus a little glockenspiel sparkle.
func chime(_ f: Double, tau: Double, index: Double = 1.2, ratio: Double = 2.0) -> Buf {
    var a = fmTone(tau * 6.0, fc: { _ in f }, ratio: ratio,
                   index: { t in index * exp(-t / (tau * 0.35)) + 0.05 },
                   amp: { t in percEnv(t, 0.0008, tau) })
    let b = modal(f, [Partial(2.76, 0.22, tau * 0.4), Partial(5.4, 0.07, tau * 0.2)], dur: tau * 5.0, attack: 0.0006)
    mixInto(&a, b, at: 0)
    return a
}

/// Coin: bright metallic strike with a beating shimmer partial.
func coinDing(_ f: Double, tau: Double = 0.12, seed: UInt64) -> Buf {
    var out = modal(f, [Partial(1.0, 1.0, tau), Partial(1.0035, 0.5, tau * 0.9), Partial(2.0, 0.3, tau * 0.55),
                        Partial(2.76, 0.18, tau * 0.35), Partial(4.1, 0.08, tau * 0.2)],
                    dur: tau * 6.0, attack: 0.0004)
    let tick = biquad(noise(0.01, seed: seed, amp: { t in percEnv(t, 0.0001, 0.0005) }), .hp, 5000)
    mixInto(&out, norm(tick, 0.35), at: 0)
    return out
}

func gemTone(_ f: Double, tau: Double) -> Buf {
    var a = fmTone(tau * 6.0, fc: { _ in f }, ratio: 3.0, index: { t in 1.0 * exp(-t / (tau * 0.3)) + 0.1 },
                   amp: { t in percEnv(t, 0.0006, tau) })
    mixInto(&a, glassPing(f * 2.0, tau: tau * 0.5, bright: 0.4), at: 0, gain: 0.3)
    let s = tone(tau * 6.0, freq: { _ in f }, amp: { t in percEnv(t, 0.002, tau * 1.3) * (0.8 + 0.2 * sin(TAU * 14.0 * t)) })
    mixInto(&a, s, at: 0, gain: 0.35)
    return a
}

/// Sparkle dust: many tiny high sine pings at random times.
func sparkles(count: Int, from t0: Double, to t1: Double, fLo: Double, fHi: Double, tau: Double,
              seed: UInt64, decayOver: Double = 0) -> Buf {
    var r = RNG(seed)
    var out = zeros(nsamp(t1 + tau * 6.0))
    for _ in 0..<count {
        let t = r.range(t0, t1)
        let f = r.logRange(fLo, fHi)
        let tv = tau * r.range(0.7, 1.3)
        var a = r.range(0.4, 1.0)
        if decayOver > 0 { a *= exp(-(t - t0) / decayOver) }
        let p = tone(tv * 6.0, freq: { _ in f }, amp: { tt in percEnv(tt, 0.0008, tv) })
        mixAt(&out, p, t, a)
    }
    return out
}

/// Band-passed noise with a moving centre frequency.
func whooshNoise(_ dur: Double, f: (Double) -> Double, env: (Double) -> Double, q: Double, seed: UInt64,
                 color: NoiseColor = .pink) -> Buf {
    let n = noise(dur, seed: seed, color: color, amp: env)
    return norm(svf(n, .bp, fc: f, q: q))
}

/// Random short filtered noise grains (crunch / crackle / debris / rattle).
func grains(count: Int, from t0: Double, to t1: Double, seed: UInt64, fLo: Double, fHi: Double, q: Double,
            len: (Double, Double), density: Double = 0, ampDecay: Double = 0) -> Buf {
    var r = RNG(seed)
    var out = zeros(nsamp(t1 + 0.05))
    for _ in 0..<count {
        var u = r.uni()
        if density > 0 { u = pow(u, 1.0 + density) }
        let t = t0 + (t1 - t0) * u
        let L = r.range(len.0, len.1)
        let fc = r.logRange(fLo, fHi)
        let g = norm(svf(noise(L * 4.0 + 0.005, seed: r.next(), amp: { tt in percEnv(tt, 0.0002, L) }), .bp,
                         fc: { _ in fc }, q: q, every: 1 << 30))
        var a = r.range(0.3, 1.0)
        if ampDecay > 0 { a *= exp(-(t - t0) / ampDecay) }
        mixAt(&out, g, t, a)
    }
    return out
}

func hornVoice(_ f: Double, gate: Double, bend: Double, seed: UInt64) -> Buf {
    let n = nsamp(gate + 0.25)
    var out = zeros(n)
    var r = RNG(seed)
    var s1 = Saw(phase: r.uni()), s2 = Saw(phase: r.uni()), pu = Pulse(phase: r.uni())
    var lp = SVF(), form = SVF(900, 2.0)
    for i in 0..<n {
        let t = Double(i) / SR
        let b = semis(bend * smoothstep(gate * 0.55, gate + 0.05, t))
        let ff = f * cents(-60 * exp(-t / 0.025)) * b * (1.0 + 0.004 * sin(TAU * 6.0 * t))
        let x = 0.45 * s1.next(ff) + 0.45 * s2.next(ff * cents(7)) + 0.35 * pu.next(ff, 0.4)
        let amp = adsr(t, a: 0.012, d: 0.1, s: 0.85, r: 0.04, gate: gate)
        if i % 8 == 0 { lp.set(clamp(ff * (2.0 + 5.0 * amp), 200, 9000), 1.1) }
        let y = lp.lp(x)
        out[i] = tanh(1.6 * (y + 0.6 * form.bp(y))) * amp
    }
    return out
}

// MARK: - Gameplay

func sfxFirePlop() -> Buf {
    var out = zeros(nsamp(0.08))
    let body = tone(0.075, freq: expGlide(560, 330, 0.018), amp: { t in percEnv(t, 0.0025, 0.016) }, harmonics: [1.0, 0.12, 0.03])
    let thump = tone(0.06, freq: expGlide(180, 115, 0.02), amp: { t in percEnv(t, 0.002, 0.012) })
    let puff = svf(noise(0.05, seed: 11, color: .pink, amp: { t in percEnv(t, 0.001, 0.007) }), .lp,
                   fc: { t in 500 + 2000 * exp(-t / 0.015) }, q: 0.8)
    mixInto(&out, body, at: 0, gain: 1.0)
    mixInto(&out, thump, at: 0, gain: 0.45)
    mixInto(&out, norm(puff), at: 0, gain: 0.12)
    return biquad(out, .lp, 5000)
}

func sfxJellyPop(_ v: Int) -> Buf {
    var r = RNG(UInt64(100 + v * 17))
    let base = [430.0, 540.0, 370.0][v] * (1.0 + 0.03 * r.bi())
    var out = zeros(nsamp(0.2))
    let main = bubble(base, rise: [2.6, 2.3, 2.9][v], riseTau: [0.022, 0.018, 0.028][v], tau: [0.028, 0.022, 0.034][v])
    mixInto(&out, main, at: 0, gain: 1.0)
    let sf = 2400.0 + 400.0 * Double(v)
    let snap = norm(svf(noise(0.02, seed: r.next(), amp: { t in percEnv(t, 0.0002, 0.0018) }), .bp, fc: { _ in sf }, q: 1.3))
    mixInto(&out, snap, at: 0, gain: 0.35)
    let squish = norm(svf(noise(0.08, seed: r.next(), color: .pink, amp: { t in percEnv(t, 0.002, 0.018) }), .lp,
                          fc: { t in 400 + 1800 * exp(-t / 0.02) }, q: 1.6))
    mixInto(&out, biquad(squish, .hp, 180), at: 0, gain: [0.22, 0.15, 0.32][v])
    let nDrops = [2, 3, 2][v]
    var t = 0.035
    for _ in 0..<nDrops {
        let f = r.range(950, 1700) * (v == 1 ? 1.15 : 1.0)
        let drop = bubble(f, rise: 1.6, riseTau: 0.008, tau: r.range(0.008, 0.013), att: 0.0008, harm: [1.0, 0.05])
        mixAt(&out, drop, t, r.range(0.22, 0.38))
        t += r.range(0.022, 0.035)
    }
    if v == 2 {
        mixAt(&out, bubble(base * 1.45, rise: 2.2, riseTau: 0.016, tau: 0.02), 0.045, 0.55)
    }
    return reverbMono(out, room: 0.35, damp: 0.6, wet: 0.12, size: 0.5, tail: 0.08)
}

func sfxGrumpPop(_ v: Int) -> Buf {
    var r = RNG(UInt64(200 + v * 31))
    let base = [165.0, 195.0][v] * (1.0 + 0.02 * r.bi())
    let body = tone(0.17, freq: { t in base * (0.75 + 0.85 * exp(-t / 0.035)) * (1.0 + 0.06 * exp(-t / 0.06) * sin(TAU * 24.0 * t)) },
                    amp: { t in percEnv(t, 0.002, 0.045) }, harmonics: [1.0, 0.5, 0.33, 0.25, 0.2, 0.16, 0.12, 0.1])
    var out = norm(svf(body, .lp, fc: { t in 280 + 2600 * exp(-t / 0.03) }, q: 3.2))
    let sq = norm(svf(noise(0.12, seed: r.next(), color: .pink, amp: { t in percEnv(t, 0.001, 0.03) }), .bp,
                      fc: { t in 330 + 1700 * exp(-t / 0.025) }, q: 4.0))
    mixInto(&out, sq, at: 0, gain: 0.45)
    let th = tone(0.1, freq: expGlide(130, 70, 0.03), amp: { t in percEnv(t, 0.0015, 0.03) })
    mixInto(&out, th, at: 0, gain: 0.6)
    let snap = norm(svf(noise(0.02, seed: r.next(), amp: { t in percEnv(t, 0.0002, 0.0015) }), .bp, fc: { _ in 1500 }, q: 1.2))
    mixInto(&out, snap, at: 0, gain: 0.3)
    if v == 1 {
        let b2 = tone(0.09, freq: { t in base * 0.8 * (1.0 + 0.5 * exp(-t / 0.02)) }, amp: { t in percEnv(t, 0.002, 0.025) },
                      harmonics: [1.0, 0.4, 0.2, 0.1])
        mixAt(&out, norm(svf(b2, .lp, fc: { t in 300 + 1500 * exp(-t / 0.02) }, q: 2.5)), 0.06, 0.5)
    } else {
        mixAt(&out, bubble(700, rise: 1.5, riseTau: 0.01, tau: 0.012), 0.05, 0.25)
    }
    return saturate(reverbMono(out, room: 0.3, damp: 0.6, wet: 0.1, size: 0.5, tail: 0.06), drive: 1.4)
}

func sfxHoopPass() -> Buf {
    var out = zeros(nsamp(0.3))
    mixAt(&out, chime(1046.5, tau: 0.11, index: 1.3), 0.0, 0.8)
    mixAt(&out, chime(1568.0, tau: 0.13, index: 1.1), 0.028, 0.75)
    mixAt(&out, tone(0.2, freq: { _ in 3136 }, amp: { t in percEnv(t, 0.001, 0.025) }), 0.03, 0.12)
    mixAt(&out, sparkles(count: 6, from: 0.02, to: 0.15, fLo: 3500, fHi: 6500, tau: 0.012, seed: 401), 0, 0.12)
    let air = norm(biquad(noise(0.15, seed: 402, amp: { t in bellEnv(t, 0, 0.03, 0.15) }), .hp, 5000))
    mixAt(&out, air, 0, 0.04)
    return reverbMono(out, room: 0.5, damp: 0.5, wet: 0.2, size: 0.7, tail: 0.15)
}

func sfxMultiplyBurst() -> Buf {
    var out = zeros(nsamp(0.55))
    mixAt(&out, bubble(480, rise: 2.7, riseTau: 0.02, tau: 0.03), 0, 0.7)
    let wh = whooshNoise(0.45, f: logSweep(500, 5000, 0.35), env: { t in bellEnv(t, 0, 0.12, 0.45) }, q: 1.5, seed: 411)
    mixAt(&out, wh, 0, 0.35)
    let notes = [1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0, 2349.3]
    for (i, f) in notes.enumerated() {
        mixAt(&out, chime(f * cents(Double(i % 2) * 3), tau: 0.08, index: 0.8), 0.04 + Double(i) * 0.04, 0.45 + 0.05 * Double(i))
    }
    mixAt(&out, sparkles(count: 14, from: 0.1, to: 0.45, fLo: 3500, fHi: 7500, tau: 0.015, seed: 412), 0, 0.15)
    return reverbMono(out, room: 0.6, damp: 0.5, wet: 0.25, size: 0.8, tail: 0.25)
}

func sfxBumperHit() -> Buf {
    var out = zeros(nsamp(0.28))
    mixAt(&out, norm(biquad(noise(0.01, seed: 421, amp: { t in percEnv(t, 0.0001, 0.0012) }), .hp, 2000)), 0, 0.4)
    let boing = tone(0.26, freq: { t in 240 * (1.0 + 0.45 * exp(-t / 0.012)) * (1.0 + 0.22 * exp(-t / 0.07) * sin(TAU * 17.0 * t)) },
                     amp: { t in percEnv(t, 0.001, 0.08) }, harmonics: [1.0, 0.3, 0.12, 0.05])
    mixAt(&out, boing, 0, 0.9)
    let ping = fmTone(0.2, fc: { _ in 880 }, ratio: 1.41, index: { t in 2.0 * exp(-t / 0.02) }, amp: { t in percEnv(t, 0.0005, 0.045) })
    mixAt(&out, ping, 0, 0.35)
    mixAt(&out, tone(0.1, freq: expGlide(150, 90, 0.02), amp: { t in percEnv(t, 0.001, 0.025) }), 0, 0.5)
    return reverbMono(out, room: 0.4, damp: 0.5, wet: 0.12, size: 0.6, tail: 0.1)
}

func sfxFortHit() -> Buf {
    var out = zeros(nsamp(0.22))
    mixAt(&out, tone(0.22, freq: expGlide(130, 48, 0.04), amp: { t in percEnv(t, 0.001, 0.07) }), 0, 1.0)
    mixAt(&out, tone(0.12, freq: expGlide(260, 160, 0.02), amp: { t in percEnv(t, 0.001, 0.03) }, harmonics: [1.0, 0.3]), 0, 0.4)
    let crunch = norm(grains(count: 22, from: 0.0, to: 0.09, seed: 431, fLo: 900, fHi: 3500, q: 2.0, len: (0.0015, 0.005), density: 1.5, ampDecay: 0.05))
    mixAt(&out, crunch, 0, 0.45)
    let dust = norm(biquad(noise(0.15, seed: 432, color: .pink, amp: { t in percEnv(t, 0.001, 0.04) }), .lp, 2500))
    mixAt(&out, dust, 0, 0.3)
    return saturate(out, drive: 1.6)
}

func sfxFortCrack() -> Buf {
    var out = zeros(nsamp(0.42))
    mixAt(&out, norm(biquad(noise(0.02, seed: 441, amp: { t in percEnv(t, 0.0001, 0.003) }), .hp, 1500)), 0, 0.8)
    mixAt(&out, norm(resClick(2200, q: 8, seed: 442, dur: 0.05)), 0, 0.4)
    var r = RNG(443)
    var t = 0.004
    var cr = zeros(nsamp(0.42))
    while t < 0.36 {
        let a = exp(-t / 0.15) * r.range(0.3, 1.0)
        let g = norm(resClick(r.logRange(700, 4200), q: r.range(5, 12), seed: r.next(), burst: 0.0004, dur: 0.03))
        mixAt(&cr, g, t, a)
        t += -log(max(r.uni(), 1e-4)) * (0.006 + 0.03 * t)
    }
    mixAt(&out, norm(cr), 0, 0.7)
    mixAt(&out, norm(biquad(noise(0.4, seed: 444, color: .brown, amp: { t in percEnv(t, 0.01, 0.12) }), .lp, 500)), 0, 0.4)
    mixAt(&out, tone(0.2, freq: expGlide(180, 90, 0.04), amp: { t in percEnv(t, 0.001, 0.05) }), 0, 0.45)
    return biquad(out, .lp, 9000)
}

func sfxFortCollapse() -> Buf {
    let D = 2.0
    var out = zeros(nsamp(D + 0.3))
    mixAt(&out, saturate(tone(1.4, freq: expGlide(90, 32, 0.15), amp: { t in percEnv(t, 0.002, 0.4) }), drive: 1.6), 0, 1.0)
    mixAt(&out, norm(biquad(noise(0.03, seed: 451, amp: { t in percEnv(t, 0.0001, 0.004) }), .hp, 1200)), 0, 0.6)
    var r = RNG(452)
    let mph = r.uni()
    let rumble = norm(biquad(noise(1.8, seed: 453, color: .brown, amp: { t in
        percEnv(t, 0.03, 0.6) * (0.7 + 0.3 * sin(TAU * (5.5 * t + mph)) * sin(TAU * 1.3 * t))
    }), .lp, 180))
    mixAt(&out, rumble, 0, 0.6)
    var deb = zeros(nsamp(D))
    for _ in 0..<55 {
        let t = 0.05 + 1.45 * pow(r.uni(), 1.6)
        let a = exp(-t / 0.6) * r.range(0.3, 1.0)
        let f0 = r.range(160, 480)
        let chunk = tone(0.12, freq: expGlide(f0 * 1.4, f0, 0.01), amp: { tt in percEnv(tt, 0.0008, 0.025) }, harmonics: [1.0, 0.3])
        mixAt(&deb, chunk, t, a * 0.6)
        mixAt(&deb, norm(resClick(r.logRange(900, 3500), q: 4, seed: r.next(), burst: 0.0008, dur: 0.03)), t, a * 0.35)
    }
    mixAt(&out, norm(deb), 0, 0.55)
    let pent = [1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0, 2349.3, 2637.0]
    for (i, f) in pent.enumerated() { mixAt(&out, chime(f, tau: 0.22, index: 0.7), 1.0 + Double(i) * 0.07, 0.3) }
    mixAt(&out, sparkles(count: 16, from: 1.0, to: 1.8, fLo: 3000, fHi: 7000, tau: 0.02, seed: 454), 0, 0.14)
    let wet = reverbMono(out, room: 0.7, damp: 0.5, wet: 0.25, size: 0.9, tail: 0.3)
    return truncated(wet, D, fade: 0.15)
}

func sfxHeroReady() -> Buf {
    var out = zeros(nsamp(0.8))
    let n = nsamp(0.5)
    var riser = zeros(n)
    var s1 = Saw(), s2 = Saw(phase: 0.3)
    var flt = SVF()
    for i in 0..<n {
        let t = Double(i) / SR
        let f = 220.0 * pow(4.0, t / 0.5)
        if i % 8 == 0 { flt.set(600.0 * pow(10.0, t / 0.5), 1.2) }
        let fade = t > 0.42 ? max(0.0, 1.0 - (t - 0.42) / 0.08) : 1.0
        riser[i] = flt.lp(0.5 * s1.next(f * cents(-8)) + 0.5 * s2.next(f * cents(8))) * smoothstep(0, 0.4, t) * fade
    }
    mixAt(&out, norm(riser), 0, 0.22)
    let arp = [523.25, 659.25, 783.99, 1046.5, 1318.5, 1568.0]
    for (i, f) in arp.enumerated() { mixAt(&out, chime(f, tau: 0.16, index: 1.2), Double(i) * 0.055, 0.5 + 0.08 * Double(i)) }
    var sh = zeros(nsamp(0.5))
    for f in [1046.5, 1318.5, 1568.0, 2093.0] { mixInto(&sh, glassPing(f, tau: 0.3, bright: 0.6), at: 0, gain: 0.3) }
    sh = applyEnv(sh, { t in 1.0 - 0.35 * (0.5 + 0.5 * sin(TAU * 12.0 * t)) })
    mixAt(&out, sh, 0.33, 0.8)
    mixAt(&out, sparkles(count: 14, from: 0.1, to: 0.6, fLo: 3000, fHi: 7000, tau: 0.018, seed: 461), 0, 0.15)
    return reverbMono(out, room: 0.7, damp: 0.45, wet: 0.3, size: 0.9, tail: 0.3)
}

func sfxHeroLaunch() -> Buf {
    var out = zeros(nsamp(0.65))
    let wh = whooshNoise(0.55, f: { t in t < 0.22 ? 300 * pow(10.0, t / 0.22) : 3000 * pow(0.27, (t - 0.22) / 0.33) },
                         env: { t in bellEnv(t, 0, 0.2, 0.55) }, q: 1.2, seed: 471)
    mixAt(&out, wh, 0, 0.6)
    mixAt(&out, norm(biquad(noise(0.5, seed: 472, amp: { t in bellEnv(t, 0, 0.18, 0.45) }), .hp, 4000)), 0, 0.08)
    let boing = tone(0.5, freq: { t in 170 * (1.0 + 1.3 * (1.0 - exp(-t / 0.05))) * (1.0 + 0.16 * exp(-t / 0.12) * sin(TAU * 11.0 * t)) },
                     amp: { t in percEnv(t, 0.002, 0.16) }, harmonics: [1.0, 0.4, 0.15, 0.05])
    mixAt(&out, boing, 0.02, 0.75)
    mixAt(&out, tone(0.25, freq: expGlide(110, 50, 0.05), amp: { t in percEnv(t, 0.001, 0.06) }), 0, 0.8)
    return reverbMono(out, room: 0.45, damp: 0.5, wet: 0.15, size: 0.7, tail: 0.15)
}

func sfxHeroExplode() -> Buf {
    var out = zeros(nsamp(1.0))
    mixAt(&out, saturate(tone(0.8, freq: expGlide(150, 38, 0.06), amp: { t in percEnv(t, 0.001, 0.25) }), drive: 2.0), 0, 1.0)
    let blast = norm(svf(noise(0.8, seed: 481, amp: { t in percEnv(t, 0.002, 0.16) }), .lp, fc: { t in 250 + 6500 * exp(-t / 0.1) }, q: 0.8))
    mixAt(&out, blast, 0, 0.7)
    let poof = norm(svf(noise(0.7, seed: 482, color: .pink, amp: { t in percEnv(t, 0.02, 0.22) }), .bp, fc: { t in 700 - 300 * t }, q: 0.7))
    mixAt(&out, poof, 0, 0.4)
    mixAt(&out, norm(grains(count: 25, from: 0.03, to: 0.4, seed: 483, fLo: 1200, fHi: 4000, q: 3, len: (0.001, 0.004), density: 1, ampDecay: 0.15)), 0, 0.25)
    var r = RNG(484)
    for _ in 0..<4 {
        let t = r.range(0.12, 0.45)
        mixAt(&out, bubble(r.range(400, 800), rise: 2.2, riseTau: 0.02, tau: 0.025), t, r.range(0.2, 0.32))
    }
    let pent = [1318.5, 1568.0, 1760.0, 2093.0, 2637.0]
    for i in 0..<6 { mixAt(&out, chime(pent[r.int(pent.count)], tau: 0.1, index: 0.8), 0.3 + Double(i) * 0.08, 0.12) }
    return reverbMono(out, room: 0.65, damp: 0.5, wet: 0.2, size: 0.9, tail: 0.25)
}

func sfxFreeze() -> Buf {
    var out = zeros(nsamp(0.75))
    var r = RNG(491)
    let set = [1318.5, 1480.0, 1661.2, 1975.5, 2217.5, 2489.0, 2637.0, 2960.0]
    for i in 0..<14 {
        let t = 0.35 * pow(Double(i) / 13.0, 1.3) + r.range(0, 0.02)
        let f = set[r.int(set.count)]
        let tau = r.range(0.15, 0.32)
        let g = fmTone(tau * 5.0, fc: { _ in f }, ratio: 3.01, index: { tt in 0.9 * exp(-tt / 0.05) + 0.1 }, amp: { tt in percEnv(tt, 0.0008, tau) })
        mixAt(&out, g, t, r.range(0.2, 0.45))
    }
    let shimmer = norm(biquad(biquad(noise(0.7, seed: 492, amp: { t in percEnv(t, 0.15, 0.25) * (0.75 + 0.25 * sin(TAU * 9.0 * t)) }), .hp, 6000), .lp, 11000))
    mixAt(&out, shimmer, 0, 0.07)
    mixAt(&out, norm(grains(count: 18, from: 0.0, to: 0.5, seed: 493, fLo: 4000, fHi: 8000, q: 4, len: (0.0005, 0.0015))), 0, 0.12)
    mixAt(&out, tone(0.3, freq: expGlide(240, 110, 0.06), amp: { t in percEnv(t, 0.002, 0.07) }, harmonics: [1.0, 0.2]), 0, 0.35)
    mixAt(&out, tone(0.55, freq: logSweep(3200, 1600, 0.5), amp: { t in bellEnv(t, 0, 0.1, 0.55) }), 0, 0.05)
    return reverbMono(out, room: 0.82, damp: 0.35, wet: 0.35, size: 1.0, tail: 0.3)
}

func sfxShieldHit() -> Buf {
    var out = zeros(nsamp(0.22))
    mixAt(&out, tone(0.12, freq: expGlide(320, 170, 0.02), amp: { t in percEnv(t, 0.001, 0.035) }, harmonics: [1.0, 0.15]), 0, 0.8)
    let tap = fmTone(0.2, fc: { _ in 1250 }, ratio: 2.41, index: { t in 1.5 * exp(-t / 0.015) + 0.1 }, amp: { t in percEnv(t, 0.0005, 0.05) })
    mixAt(&out, tap, 0, 0.45)
    mixAt(&out, glassPing(2980, tau: 0.035, bright: 0.5), 0.002, 0.18)
    mixAt(&out, bubble(520, rise: 1.8, riseTau: 0.02, tau: 0.03), 0.01, 0.35)
    return reverbMono(out, room: 0.45, damp: 0.4, wet: 0.15, size: 0.6, tail: 0.1)
}

func sfxShieldBreak() -> Buf {
    var out = zeros(nsamp(0.95))
    mixAt(&out, norm(biquad(noise(0.02, seed: 501, amp: { t in percEnv(t, 0.0001, 0.004) }), .hp, 2500)), 0, 0.6)
    var r = RNG(502)
    let ratios = [2.41, 3.17, 1.73]
    for _ in 0..<30 {
        let t = 0.6 * pow(r.uni(), 1.8)
        let f = r.logRange(1800, 6000)
        let tau = r.range(0.03, 0.11)
        let rt = ratios[r.int(3)]
        let a = exp(-t / 0.3) * r.range(0.3, 1.0)
        let s = fmTone(tau * 6.0, fc: { _ in f }, ratio: rt, index: { tt in exp(-tt / (tau * 0.3)) + 0.1 }, amp: { tt in percEnv(tt, 0.0004, tau) })
        mixAt(&out, s, t, a * 0.35)
    }
    for _ in 0..<6 {
        let t = r.range(0.02, 0.4)
        mixAt(&out, bubble(r.range(500, 1300), rise: 1.9, riseTau: 0.015, tau: 0.02), t, r.range(0.2, 0.35))
    }
    let defl = tone(0.4, freq: { t in 700 * pow(0.3, t / 0.35) * (1.0 + 0.04 * sin(TAU * 14.0 * t)) },
                    amp: { t in bellEnv(t, 0, 0.04, 0.4) }, harmonics: [1.0, 0.2])
    mixAt(&out, defl, 0.02, 0.25)
    mixAt(&out, norm(biquad(noise(0.4, seed: 503, amp: { t in percEnv(t, 0.0005, 0.1) }), .bp, 4000, q: 0.8)), 0, 0.25)
    return reverbMono(out, room: 0.72, damp: 0.4, wet: 0.3, size: 0.9, tail: 0.3)
}

func sfxFeverStart() -> Buf {
    var out = zeros(nsamp(1.05))
    var rng = RNG(511)
    let pent = [0, 2, 4, 7, 9]
    var notes: [Double] = []
    for o in 0..<3 { for p in pent { notes.append(mtof(Double(72 + o * 12 + p))) } }
    notes = Array(notes.prefix(13))
    for (i, f) in notes.enumerated() {
        let t = 0.55 * Double(i) / Double(notes.count)
        mixAt(&out, harpNote(f, 0.2, 0.8, 0.5, &rng), t, 0.42)
    }
    let n = nsamp(0.62)
    var riser = zeros(n)
    var s1 = Saw(phase: 0.1), s2 = Saw(phase: 0.6), s3 = Saw(phase: 0.35)
    var flt = SVF()
    for i in 0..<n {
        let t = Double(i) / SR
        let f = 200.0 * pow(8.0, t / 0.6)
        if i % 8 == 0 { flt.set(500.0 * pow(10.0, t / 0.6), 1.0) }
        let x = (s1.next(f * cents(-10)) + s2.next(f) + s3.next(f * cents(10))) / 3.0
        let fade = t > 0.56 ? max(0.0, 1.0 - (t - 0.56) / 0.06) : 1.0
        riser[i] = flt.lp(x) * smoothstep(0, 0.5, t) * fade
    }
    mixAt(&out, norm(riser), 0, 0.16)
    for f in [1046.5, 1318.5, 1568.0, 2093.0] { mixAt(&out, chime(f, tau: 0.3, index: 0.9), 0.58, 0.3) }
    mixAt(&out, sparkles(count: 22, from: 0.2, to: 0.95, fLo: 3000, fHi: 7500, tau: 0.02, seed: 512), 0, 0.15)
    let rainbow = norm(biquad(noise(0.7, seed: 513, amp: { t in bellEnv(t, 0, 0.25, 0.7) * (0.7 + 0.3 * sin(TAU * 10.0 * t)) }), .hp, 5000))
    mixAt(&out, rainbow, 0.3, 0.05)
    let wet = reverbMono(out, room: 0.75, damp: 0.45, wet: 0.3, size: 0.9, tail: 0.3)
    return truncated(wet, 1.0, fade: 0.12)
}

func sfxBossRoar() -> Buf {
    let D = 1.5
    let n = nsamp(D)
    var r = RNG(521)
    var saw = Saw(), sub = Sine()
    var pink = PinkNoise()
    var f1 = SVF(), f2 = SVF(), f3 = SVF()
    var jit = 0.0
    var out = zeros(n)
    for i in 0..<n {
        let t = Double(i) / SR
        jit = jit * 0.999 + 0.04 * r.bi()
        let contour = 1.0 + 0.35 * smoothstep(0, 0.3, t) - 0.45 * smoothstep(0.6, 1.4, t)
        let wobble = 1.0 + 0.06 * smoothstep(1.05, 1.2, t) * sin(TAU * 7.0 * t)
        let f0 = 78.0 * contour * wobble * (1.0 + jit * 0.02)
        let growl = 1.0 + 0.35 * sin(TAU * 27.0 * t + 2.0 * sin(TAU * 3.1 * t))
        let src = (saw.next(f0) * 0.8 + sub.next(f0 * 0.5) * 0.5) * growl + pink.next(r.bi()) * 0.6
        let a = smoothstep(0.05, 0.45, t), u = smoothstep(0.8, 1.4, t)
        let F1 = lerp(lerp(450, 730, a), 325, u)
        let F2 = lerp(lerp(800, 1090, a), 700, u)
        let F3 = lerp(lerp(2830, 2440, a), 2530, u)
        if i % 8 == 0 { f1.set(F1, 6); f2.set(F2, 7); f3.set(F3, 8) }
        let y = f1.bp(src) + f2.bp(src) * 0.6 + f3.bp(src) * 0.25 + src * 0.05
        let env = smoothstep(0, 0.08, t) * (1.0 - smoothstep(1.15, 1.48, t)) * (0.85 + 0.15 * smoothstep(0.1, 0.5, t))
        out[i] = y * env
    }
    out = norm(saturate(norm(out), drive: 2.0))
    let subw = tone(D, freq: { t in 55.0 * (1.0 + 0.3 * smoothstep(0, 0.3, t) - 0.4 * smoothstep(0.6, 1.4, t)) },
                    amp: { t in smoothstep(0, 0.1, t) * (1.0 - smoothstep(1.1, 1.45, t)) })
    mixInto(&out, subw, at: 0, gain: 0.18)
    let wet = reverbMono(out, room: 0.6, damp: 0.5, wet: 0.2, size: 0.9, tail: 0.2)
    return truncated(wet, 1.5, fade: 0.08)
}

func sfxBossStomp() -> Buf {
    var out = zeros(nsamp(0.65))
    mixAt(&out, saturate(tone(0.6, freq: expGlide(78, 32, 0.12), amp: { t in percEnv(t, 0.002, 0.22) }), drive: 1.6), 0, 1.0)
    mixAt(&out, norm(biquad(noise(0.05, seed: 531, amp: { t in percEnv(t, 0.0002, 0.006) }), .lp, 3000)), 0, 0.5)
    mixAt(&out, tone(0.15, freq: expGlide(170, 80, 0.02), amp: { t in percEnv(t, 0.001, 0.025) }), 0, 0.55)
    mixAt(&out, norm(grains(count: 45, from: 0.03, to: 0.5, seed: 532, fLo: 2000, fHi: 5000, q: 3, len: (0.0008, 0.003), density: 0.8, ampDecay: 0.15)), 0, 0.18)
    var r = RNG(533)
    for _ in 0..<10 {
        let t = r.range(0.05, 0.4)
        let f = r.range(1500, 3000)
        mixAt(&out, tone(0.03, freq: { _ in f }, amp: { tt in percEnv(tt, 0.0003, 0.005) }), t, r.range(0.05, 0.12) * exp(-t / 0.2))
    }
    mixAt(&out, norm(biquad(noise(0.6, seed: 534, color: .brown, amp: { t in percEnv(t, 0.005, 0.18) }), .lp, 120)), 0, 0.4)
    return reverbMono(out, room: 0.5, damp: 0.6, wet: 0.12, size: 0.8, tail: 0.1)
}

func sfxWaveHorn() -> Buf {
    var out = zeros(nsamp(0.7))
    for (k, m) in [57.0, 64.0, 69.0].enumerated() {
        mixAt(&out, hornVoice(mtof(m), gate: 0.17, bend: 0, seed: 541 + UInt64(k)), 0, 0.35)
    }
    for (k, m) in [58.0, 65.0, 70.0].enumerated() {
        mixAt(&out, hornVoice(mtof(m), gate: 0.27, bend: -2, seed: 551 + UInt64(k)), 0.24, 0.4)
    }
    return reverbMono(out, room: 0.5, damp: 0.5, wet: 0.18, size: 0.8, tail: 0.15)
}

func sfxCountdownTick() -> Buf {
    var out = modal(1150, [Partial(1.0, 1.0, 0.03), Partial(2.43, 0.35, 0.018), Partial(4.4, 0.12, 0.01), Partial(0.52, 0.2, 0.025)],
                    dur: 0.12, attack: 0.0003)
    mixInto(&out, norm(biquad(noise(0.005, seed: 561, amp: { t in percEnv(t, 0.0001, 0.0004) }), .hp, 3000)), at: 0, gain: 0.25)
    return biquad(out, .lp, 8000)
}

func sfxGoHorn() -> Buf {
    var out = zeros(nsamp(0.6))
    var rng = RNG(571)
    for m in [48.0, 60.0, 64.0, 67.0, 72.0, 76.0, 79.0] { mixAt(&out, brassNote(mtof(m), 0.26, 0.95, 0.5, &rng), 0, 0.28) }
    mixAt(&out, kickSample(.punchy, seed: 572), 0, 0.5)
    mixAt(&out, norm(biquad(noise(0.25, seed: 573, amp: { t in percEnv(t, 0.0005, 0.07) }), .hp, 1800)), 0, 0.18)
    mixAt(&out, chime(2093, tau: 0.12, index: 1.0), 0.02, 0.15)
    let wet = reverbMono(out, room: 0.6, damp: 0.45, wet: 0.22, size: 0.9, tail: 0.2)
    return truncated(wet, 0.5, fade: 0.1)
}

func sfxWhoosh() -> Buf {
    let D = 0.4
    let env: (Double) -> Double = { t in bellEnv(t, 0, 0.17, D) }
    var out = whooshNoise(D, f: { t in t < 0.17 ? 250 * pow(7.2, t / 0.17) : 1800 * pow(0.33, (t - 0.17) / 0.23) }, env: env, q: 1.6, seed: 581)
    mixInto(&out, norm(biquad(noise(D, seed: 582, amp: env), .hp, 3000)), at: 0, gain: 0.12)
    let c = whooshNoise(D, f: { t in t < 0.17 ? 600 * pow(7.2, t / 0.17) : 4300 * pow(0.33, (t - 0.17) / 0.23) }, env: env, q: 3.0, seed: 583)
    mixInto(&out, c, at: 0, gain: 0.3)
    return out
}

// MARK: - Results / fanfares

func sfxStageClear() -> Buf {
    var out = zeros(nsamp(1.6))
    var rng = RNG(591)
    let seq: [(Double, Double, [Double])] = [(0.0, 0.1, [72]), (0.12, 0.1, [76]), (0.24, 0.1, [79]), (0.36, 0.2, [84]),
                                             (0.62, 0.08, [79]), (0.74, 0.55, [72, 76, 79, 84])]
    for (t, g, ms) in seq {
        for m in ms {
            mixAt(&out, brassNote(mtof(m), g, 0.9, 0.5, &rng), t, 0.32)
            mixAt(&out, glockNote(mtof(m + 12), g, 0.8, 0.5, &rng), t, 0.16)
        }
    }
    mixAt(&out, brassNote(mtof(48), 0.55, 0.9, 0.5, &rng), 0.74, 0.3)
    let sn = snareSample(seed: 592)
    for t in [0.0, 0.12, 0.24, 0.36] { mixAt(&out, sn, t, 0.15) }
    mixAt(&out, kickSample(.round, seed: 593), 0.74, 0.5)
    mixAt(&out, crashSample(seed: 594), 0.74, 0.12)
    mixAt(&out, sparkles(count: 16, from: 0.8, to: 1.35, fLo: 3000, fHi: 7000, tau: 0.02, seed: 595), 0, 0.12)
    let wet = reverbMono(out, room: 0.7, damp: 0.45, wet: 0.25, size: 0.9, tail: 0.3)
    return truncated(wet, 1.5, fade: 0.15)
}

func sfxWinFanfare() -> Buf {
    var out = zeros(nsamp(3.3))
    var rng = RNG(601)
    func brass(_ ms: [Double], _ t: Double, _ gate: Double, _ g: Double, _ v: Double = 0.9, into o: inout Buf, _ r: inout RNG) {
        for m in ms { mixAt(&o, brassNote(mtof(m), gate, v, 0.5, &r), t, g) }
    }
    func bells(_ ms: [Double], _ t: Double, _ gate: Double, _ g: Double, into o: inout Buf, _ r: inout RNG) {
        for m in ms { mixAt(&o, glockNote(mtof(m), gate, 0.8, 0.5, &r), t, g) }
    }
    let snares = variants(4, 602) { snareSample(seed: $0, pitch: 210, snappy: 1.0, decay: 0.09) }
    // pickups G-G-G
    for (i, t) in [0.0, 0.1, 0.2].enumerated() {
        brass([67, 55], t, 0.075, 0.5, 0.95, into: &out, &rng)
        bells([79], t, 0.07, 0.2, into: &out, &rng)
        mixAt(&out, snares[i % 4], t, 0.2)
    }
    // C major hit
    brass([48, 60, 64, 67, 72], 0.3, 0.32, 0.2, into: &out, &rng)
    bells([84, 88], 0.3, 0.3, 0.12, into: &out, &rng)
    mixAt(&out, kickSample(.round, seed: 603), 0.3, 0.45)
    mixAt(&out, tomSample(80, seed: 604), 0.3, 0.3)
    // D E F run over F chord
    brass([53, 57, 60], 0.7, 0.34, 0.14, 0.7, into: &out, &rng)
    for (i, m) in [74.0, 76.0, 77.0].enumerated() {
        let t = 0.7 + Double(i) * 0.12
        brass([m], t, 0.1, 0.3, into: &out, &rng)
        bells([m + 12], t, 0.1, 0.12, into: &out, &rng)
    }
    // long G over G chord with drum roll
    brass([79], 1.08, 0.95, 0.32, into: &out, &rng)
    brass([55, 59, 62, 67], 1.08, 0.95, 0.14, 0.75, into: &out, &rng)
    bells([91], 1.08, 0.5, 0.12, into: &out, &rng)
    var t = 1.12
    var k = 0
    while t < 2.08 {
        let x = (t - 1.12) / 0.96
        mixAt(&out, snares[k % 4], t, 0.05 + 0.17 * x * x)
        t += 0.032; k += 1
    }
    // final big C chord + bells + sparkle shower
    brass([48, 55, 60, 64, 67, 72, 76, 79], 2.1, 0.55, 0.16, into: &out, &rng)
    bells([84, 88, 91, 96], 2.1, 0.6, 0.14, into: &out, &rng)
    mixAt(&out, kickSample(.punchy, seed: 605), 2.1, 0.55)
    mixAt(&out, tomSample(70, seed: 606), 2.1, 0.35)
    mixAt(&out, crashSample(seed: 607), 2.1, 0.16)
    mixAt(&out, sparkles(count: 30, from: 2.15, to: 2.85, fLo: 3000, fHi: 7500, tau: 0.022, seed: 608, decayOver: 0.6), 0, 0.16)
    for (i, f) in [2093.0, 2349.3, 2637.0, 3136.0, 3520.0].enumerated() {
        mixAt(&out, chime(f, tau: 0.15, index: 0.7), 2.25 + Double(i) * 0.06, 0.12)
    }
    let wet = reverbMono(out, room: 0.75, damp: 0.45, wet: 0.25, size: 1.0, tail: 0.4)
    return truncated(wet, 3.0, fade: 0.25)
}

func sfxLoseJingle() -> Buf {
    var out = zeros(nsamp(2.8))
    var rng = RNG(611)
    let notes: [(Double, Double, Double, Double)] = [(0.0, 0.3, 67, 0), (0.42, 0.3, 66, 0), (0.84, 0.3, 65, 0), (1.26, 0.85, 64, 1)]
    for (t, g, m, p) in notes {
        mixAt(&out, wahHornNote(mtof(m), g, 0.8, p, &rng), t, 0.5)
        mixAt(&out, wahHornNote(mtof(m - 12), g, 0.8, p, &rng), t, 0.2)
    }
    for m in [48.0, 55.0, 64.0] { mixAt(&out, padNote(mtof(m), 1.8, 0.6, 0.25, &rng), 0.2, 0.12) }
    mixAt(&out, kalimbaNote(mtof(79), 0.3, 0.6, 0.5, &rng), 2.05, 0.3)
    mixAt(&out, kalimbaNote(mtof(84), 0.3, 0.6, 0.5, &rng), 2.25, 0.25)
    let wet = reverbMono(out, room: 0.7, damp: 0.5, wet: 0.28, size: 0.9, tail: 0.4)
    return truncated(wet, 2.5, fade: 0.2)
}

// MARK: - Rewards

func sfxCoinSingle() -> Buf {
    var out = coinDing(1568, tau: 0.09, seed: 621)
    mixAt(&out, coinDing(3136 * cents(8), tau: 0.04, seed: 622), 0.03, 0.18)
    return reverbMono(out, room: 0.35, damp: 0.5, wet: 0.1, size: 0.5, tail: 0.06)
}

func sfxCoinBurst() -> Buf {
    var out = zeros(nsamp(1.0))
    var r = RNG(631)
    let fs = [1568.0, 1760.0, 1975.5, 2093.0, 2349.3]
    for _ in 0..<20 {
        let t = 0.7 * pow(r.uni(), 1.5)
        let f = fs[r.int(fs.count)] * cents(r.bi() * 15)
        let a = r.range(0.35, 1.0) * exp(-t / 0.5)
        mixAt(&out, coinDing(f, tau: r.range(0.06, 0.11), seed: r.next()), t, a * 0.5)
    }
    mixAt(&out, norm(grains(count: 30, from: 0, to: 0.7, seed: 632, fLo: 5000, fHi: 9000, q: 5, len: (0.001, 0.003), density: 0.5, ampDecay: 0.4)), 0, 0.08)
    return reverbMono(out, room: 0.45, damp: 0.5, wet: 0.18, size: 0.7, tail: 0.15)
}

func sfxGemCollect() -> Buf {
    var out = zeros(nsamp(0.45))
    mixAt(&out, gemTone(1318.5, tau: 0.14), 0, 0.6)
    mixAt(&out, gemTone(1975.5, tau: 0.2), 0.06, 0.6)
    mixAt(&out, sparkles(count: 10, from: 0.05, to: 0.3, fLo: 3500, fHi: 7000, tau: 0.015, seed: 641), 0, 0.15)
    return reverbMono(out, room: 0.6, damp: 0.4, wet: 0.3, size: 0.8, tail: 0.2)
}

func sfxStar(_ n: Int) -> Buf {
    let i0 = n - 1
    let D = [0.4, 0.5, 0.6][i0]
    var out = zeros(nsamp(D + 0.2))
    mixAt(&out, bubble([420.0, 520.0, 640.0][i0], rise: 2.4, riseTau: 0.018, tau: 0.025), 0, 0.6)
    let chords: [[Double]] = [[84], [88, 91], [79, 91, 96, 100]]
    for (i, m) in chords[i0].enumerated() {
        mixAt(&out, chime(mtof(m), tau: 0.12 + 0.05 * Double(n), index: 1.1), 0.015 + 0.012 * Double(i), 0.5)
    }
    mixAt(&out, sparkles(count: [4, 8, 14][i0], from: 0.03, to: D * 0.7, fLo: 3000, fHi: 7000, tau: 0.018, seed: UInt64(650 + n)), 0, 0.15 + 0.03 * Double(n))
    if n >= 2 {
        let wh = whooshNoise(0.3, f: logSweep(800, 5000, 0.25), env: { t in bellEnv(t, 0, 0.08, 0.3) }, q: 1.5, seed: UInt64(660 + n))
        mixAt(&out, wh, 0, 0.1 * Double(n - 1))
    }
    if n == 3 {
        mixAt(&out, tone(0.4, freq: expGlide(110, 55, 0.06), amp: { t in percEnv(t, 0.002, 0.1) }), 0, 0.5)
        var sh = zeros(nsamp(0.5))
        for f in [1568.0, 2093.0, 2637.0] { mixInto(&sh, glassPing(f, tau: 0.25, bright: 0.5), at: 0, gain: 0.3) }
        sh = applyEnv(sh, { t in 1.0 - 0.3 * (0.5 + 0.5 * sin(TAU * 11.0 * t)) })
        mixAt(&out, sh, 0.06, 0.5)
    }
    let wet = reverbMono(out, room: 0.55 + 0.08 * Double(n), damp: 0.45, wet: 0.22 + 0.04 * Double(n), size: 0.8, tail: 0.2)
    return truncated(wet, D, fade: 0.08)
}

func sfxChestOpen() -> Buf {
    var out = zeros(nsamp(1.3))
    mixAt(&out, norm(resClick(2500, q: 10, seed: 661, dur: 0.04)), 0, 0.45)
    mixAt(&out, tone(0.05, freq: expGlide(500, 300, 0.01), amp: { t in percEnv(t, 0.0005, 0.01) }), 0, 0.3)
    var r = RNG(662)
    var imp = zeros(nsamp(0.5))
    var t = 0.0
    while t < 0.42 {
        let rate = 45 + 70 * sin(Double.pi * t / 0.42) + 15 * r.bi()
        let a = sin(Double.pi * min(1.0, t / 0.42)) * r.range(0.6, 1.0)
        let idx = soff(t)
        if idx < imp.count { imp[idx] += a }
        t += 1.0 / max(20.0, rate)
    }
    var cr = biquad(imp, .bp, 650, q: 6)
    mixInto(&cr, biquad(imp, .bp, 1400, q: 7), at: 0, gain: 0.7)
    mixInto(&cr, biquad(imp, .bp, 2300, q: 8), at: 0, gain: 0.35)
    mixAt(&out, norm(cr), 0.06, 0.4)
    mixAt(&out, tone(0.15, freq: expGlide(150, 90, 0.03), amp: { t in percEnv(t, 0.001, 0.04) }), 0.48, 0.45)
    var sw = zeros(nsamp(0.9))
    var rr = RNG(663)
    for m in [60.0, 64.0, 67.0, 71.0, 74.0, 79.0] { mixInto(&sw, padNote(mtof(m), 0.45, 0.8, 0.8, &rr), at: 0, gain: 0.25) }
    sw = applyEnv(sw, { t in smoothstep(0, 0.4, t) })
    mixAt(&out, norm(sw), 0.4, 0.5)
    for (i, m) in [84.0, 88.0, 91.0, 96.0].enumerated() { mixAt(&out, chime(mtof(m), tau: 0.25, index: 0.9), 0.72 + Double(i) * 0.06, 0.3) }
    mixAt(&out, sparkles(count: 18, from: 0.55, to: 1.1, fLo: 3000, fHi: 7000, tau: 0.02, seed: 664), 0, 0.15)
    let wet = reverbMono(out, room: 0.7, damp: 0.45, wet: 0.28, size: 0.9, tail: 0.3)
    return truncated(wet, 1.2, fade: 0.15)
}

func sfxUnlock() -> Buf {
    var out = zeros(nsamp(0.55))
    mixAt(&out, norm(resClick(3200, q: 12, seed: 671, dur: 0.03)), 0, 0.5)
    mixAt(&out, tone(0.03, freq: expGlide(700, 500, 0.005), amp: { t in percEnv(t, 0.0003, 0.006) }), 0, 0.35)
    mixAt(&out, norm(resClick(2400, q: 10, seed: 672, dur: 0.03)), 0.06, 0.55)
    mixAt(&out, tone(0.04, freq: expGlide(500, 380, 0.006), amp: { t in percEnv(t, 0.0003, 0.008) }), 0.06, 0.45)
    mixAt(&out, chime(783.99, tau: 0.2, index: 1.0), 0.12, 0.5)
    mixAt(&out, chime(1174.66, tau: 0.25, index: 1.0), 0.19, 0.5)
    mixAt(&out, sparkles(count: 6, from: 0.2, to: 0.4, fLo: 3000, fHi: 6000, tau: 0.015, seed: 673), 0, 0.1)
    let wet = reverbMono(out, room: 0.55, damp: 0.45, wet: 0.22, size: 0.8, tail: 0.15)
    return truncated(wet, 0.5, fade: 0.08)
}

func sfxSpinTick() -> Buf {
    var out = norm(resClick(2800, q: 6, seed: 681, burst: 0.0004, dur: 0.045))
    mixInto(&out, norm(resClick(1350, q: 9, seed: 684, burst: 0.0005, dur: 0.045)), at: 0, gain: 0.35)
    mixInto(&out, norm(resClick(660, q: 13, seed: 682, burst: 0.0006, dur: 0.045)), at: 0, gain: 0.4)
    mixInto(&out, norm(biquad(noise(0.003, seed: 683, amp: { t in percEnv(t, 0.0001, 0.0003) }), .hp, 4000)), at: 0, gain: 0.25)
    return out
}

func sfxSpinWin() -> Buf {
    var out = zeros(nsamp(1.3))
    var rng = RNG(691)
    for (i, m) in [72.0, 76.0, 79.0, 84.0, 88.0, 91.0].enumerated() {
        let t = Double(i) * 0.065
        mixAt(&out, marimbaNote(mtof(m), 0.1, 0.9, 0.5, &rng), t, 0.45)
        mixAt(&out, glockNote(mtof(m + 12), 0.1, 0.8, 0.5, &rng), t, 0.18)
    }
    for m in [84.0, 88.0, 91.0, 96.0] { mixAt(&out, glockNote(mtof(m), 0.5, 0.8, 0.5, &rng), 0.45, 0.25) }
    for m in [60.0, 67.0, 72.0] { mixAt(&out, marimbaNote(mtof(m), 0.5, 0.8, 0.5, &rng), 0.45, 0.3) }
    var r = RNG(692)
    for _ in 0..<8 {
        let t = r.range(0.45, 1.0)
        mixAt(&out, coinDing([1568.0, 2093.0, 2349.3][r.int(3)], tau: 0.07, seed: r.next()), t, r.range(0.1, 0.2))
    }
    mixAt(&out, sparkles(count: 14, from: 0.45, to: 1.05, fLo: 3000, fHi: 7000, tau: 0.02, seed: 693), 0, 0.12)
    let wet = reverbMono(out, room: 0.6, damp: 0.45, wet: 0.25, size: 0.8, tail: 0.3)
    return truncated(wet, 1.2, fade: 0.15)
}

func sfxRewardClaim() -> Buf {
    var out = zeros(nsamp(0.9))
    var rng = RNG(701)
    mixAt(&out, bubble(500, rise: 2.4, riseTau: 0.02, tau: 0.03), 0, 0.4)
    mixAt(&out, chime(783.99, tau: 0.12, index: 1.1), 0.0, 0.45)
    mixAt(&out, brassNote(mtof(79), 0.09, 0.8, 0.5, &rng), 0, 0.2)
    for m in [72.0, 76.0, 79.0, 84.0] { mixAt(&out, brassNote(mtof(m), 0.35, 0.85, 0.5, &rng), 0.13, 0.16) }
    for m in [84.0, 88.0, 91.0] { mixAt(&out, chime(mtof(m), tau: 0.25, index: 1.0), 0.13, 0.3) }
    mixAt(&out, sparkles(count: 14, from: 0.15, to: 0.65, fLo: 3000, fHi: 7000, tau: 0.018, seed: 702), 0, 0.15)
    let wet = reverbMono(out, room: 0.6, damp: 0.45, wet: 0.25, size: 0.8, tail: 0.25)
    return truncated(wet, 0.8, fade: 0.12)
}

// MARK: - UI

func sfxUiTap() -> Buf {
    var out = tone(0.06, freq: expGlide(1100, 720, 0.008), amp: { t in percEnv(t, 0.001, 0.011) }, harmonics: [1.0, 0.06])
    mixInto(&out, tone(0.05, freq: expGlide(330, 260, 0.01), amp: { t in percEnv(t, 0.0008, 0.01) }), at: 0, gain: 0.35)
    mixInto(&out, norm(biquad(noise(0.004, seed: 711, amp: { t in percEnv(t, 0.0001, 0.0003) }), .lp, 6000)), at: 0, gain: 0.06)
    return biquad(out, .lp, 7000)
}

func sfxUiBack() -> Buf {
    var out = tone(0.06, freq: expGlide(720, 480, 0.009), amp: { t in percEnv(t, 0.0015, 0.012) }, harmonics: [1.0, 0.05])
    mixInto(&out, tone(0.05, freq: expGlide(240, 190, 0.01), amp: { t in percEnv(t, 0.0012, 0.011) }), at: 0, gain: 0.4)
    return biquad(out, .lp, 5000)
}

func sfxUiOpen() -> Buf {
    var out = zeros(nsamp(0.28))
    mixAt(&out, tone(0.12, freq: { t in 280 + 480 * (1.0 - exp(-t / 0.03)) }, amp: { t in percEnv(t, 0.002, 0.03) }, harmonics: [1.0, 0.1]), 0, 0.8)
    mixAt(&out, whooshNoise(0.2, f: logSweep(600, 3500, 0.18), env: { t in percEnv(t, 0.04, 0.05) }, q: 1.4, seed: 721), 0, 0.28)
    mixAt(&out, chime(2093, tau: 0.045, index: 0.6), 0.09, 0.15)
    mixAt(&out, tone(0.1, freq: { _ in 3136 }, amp: { t in percEnv(t, 0.0008, 0.02) }), 0.11, 0.06)
    return reverbMono(out, room: 0.4, damp: 0.5, wet: 0.14, size: 0.6, tail: 0.08)
}

func sfxUiToggle() -> Buf {
    var out = zeros(nsamp(0.085))
    mixAt(&out, norm(resClick(1900, q: 5, seed: 731, dur: 0.03)), 0, 0.7)
    mixAt(&out, norm(resClick(2600, q: 5, seed: 732, dur: 0.03)), 0.022, 0.45)
    mixAt(&out, tone(0.05, freq: { _ in 900 }, amp: { t in percEnv(t, 0.001, 0.01) }), 0.02, 0.25)
    return biquad(out, .lp, 9000)
}

func sfxUiPurchase() -> Buf {
    var out = zeros(nsamp(0.65))
    mixAt(&out, tone(0.1, freq: expGlide(400, 620, 0.02), amp: { t in percEnv(t, 0.002, 0.025) }), 0, 0.35)
    mixAt(&out, coinDing(1568, tau: 0.09, seed: 741), 0.0, 0.55)
    mixAt(&out, coinDing(2349.3, tau: 0.12, seed: 742), 0.08, 0.5)
    for (i, f) in [2093.0, 2349.3, 2637.0, 3136.0, 3520.0, 4186.0].enumerated() {
        mixAt(&out, tone(0.15, freq: { _ in f }, amp: { t in percEnv(t, 0.0008, 0.03) }), 0.14 + Double(i) * 0.045, 0.12)
    }
    mixAt(&out, sparkles(count: 8, from: 0.15, to: 0.45, fLo: 3500, fHi: 7000, tau: 0.015, seed: 743), 0, 0.1)
    return reverbMono(out, room: 0.55, damp: 0.45, wet: 0.22, size: 0.7, tail: 0.18)
}

func sfxUiError() -> Buf {
    var out = zeros(nsamp(0.26))
    for (t, f) in [(0.0, 294.0), (0.12, 247.0)] {
        let env: (Double) -> Double = { tt in adsr(tt, a: 0.005, d: 0.035, s: 0.35, r: 0.02, gate: 0.07) }
        let tn = tone(0.13, freq: { _ in f }, amp: env, harmonics: [1.0, 0, 0.12, 0, 0.03])
        mixAt(&out, biquad(tn, .lp, 1100), t, 0.7)
        mixAt(&out, tone(0.13, freq: { _ in f / 2 }, amp: env), t, 0.3)
    }
    return out
}

// MARK: - Registry

struct SFXDef { let name: String; let make: () -> Buf; let maxLen: Double? }

let sfxList: [SFXDef] = [
    SFXDef(name: "fire_plop", make: sfxFirePlop, maxLen: 0.07),
    SFXDef(name: "jelly_pop_1", make: { sfxJellyPop(0) }, maxLen: 0.16),
    SFXDef(name: "jelly_pop_2", make: { sfxJellyPop(1) }, maxLen: 0.13),
    SFXDef(name: "jelly_pop_3", make: { sfxJellyPop(2) }, maxLen: 0.18),
    SFXDef(name: "grump_pop_1", make: { sfxGrumpPop(0) }, maxLen: 0.15),
    SFXDef(name: "grump_pop_2", make: { sfxGrumpPop(1) }, maxLen: 0.16),
    SFXDef(name: "hoop_pass", make: sfxHoopPass, maxLen: 0.25),
    SFXDef(name: "multiply_burst", make: sfxMultiplyBurst, maxLen: 0.5),
    SFXDef(name: "bumper_hit", make: sfxBumperHit, maxLen: 0.25),
    SFXDef(name: "fort_hit", make: sfxFortHit, maxLen: 0.2),
    SFXDef(name: "fort_crack", make: sfxFortCrack, maxLen: 0.4),
    SFXDef(name: "fort_collapse", make: sfxFortCollapse, maxLen: 2.0),
    SFXDef(name: "hero_ready", make: sfxHeroReady, maxLen: 0.7),
    SFXDef(name: "hero_launch", make: sfxHeroLaunch, maxLen: 0.6),
    SFXDef(name: "hero_explode", make: sfxHeroExplode, maxLen: 0.9),
    SFXDef(name: "freeze", make: sfxFreeze, maxLen: 0.7),
    SFXDef(name: "shield_hit", make: sfxShieldHit, maxLen: 0.2),
    SFXDef(name: "shield_break", make: sfxShieldBreak, maxLen: 0.9),
    SFXDef(name: "fever_start", make: sfxFeverStart, maxLen: 1.0),
    SFXDef(name: "boss_roar", make: sfxBossRoar, maxLen: 1.5),
    SFXDef(name: "boss_stomp", make: sfxBossStomp, maxLen: 0.6),
    SFXDef(name: "wave_horn", make: sfxWaveHorn, maxLen: 0.6),
    SFXDef(name: "countdown_tick", make: sfxCountdownTick, maxLen: 0.12),
    SFXDef(name: "go_horn", make: sfxGoHorn, maxLen: 0.5),
    SFXDef(name: "whoosh", make: sfxWhoosh, maxLen: 0.4),
    SFXDef(name: "stage_clear", make: sfxStageClear, maxLen: 1.5),
    SFXDef(name: "win_fanfare", make: sfxWinFanfare, maxLen: 3.0),
    SFXDef(name: "lose_jingle", make: sfxLoseJingle, maxLen: 2.5),
    SFXDef(name: "coin_single", make: sfxCoinSingle, maxLen: 0.15),
    SFXDef(name: "coin_burst", make: sfxCoinBurst, maxLen: 0.9),
    SFXDef(name: "gem_collect", make: sfxGemCollect, maxLen: 0.4),
    SFXDef(name: "star_1", make: { sfxStar(1) }, maxLen: 0.4),
    SFXDef(name: "star_2", make: { sfxStar(2) }, maxLen: 0.5),
    SFXDef(name: "star_3", make: { sfxStar(3) }, maxLen: 0.6),
    SFXDef(name: "chest_open", make: sfxChestOpen, maxLen: 1.2),
    SFXDef(name: "unlock", make: sfxUnlock, maxLen: 0.5),
    SFXDef(name: "spin_tick", make: sfxSpinTick, maxLen: 0.04),
    SFXDef(name: "spin_win", make: sfxSpinWin, maxLen: 1.2),
    SFXDef(name: "reward_claim", make: sfxRewardClaim, maxLen: 0.8),
    SFXDef(name: "ui_tap", make: sfxUiTap, maxLen: 0.06),
    SFXDef(name: "ui_back", make: sfxUiBack, maxLen: 0.06),
    SFXDef(name: "ui_open", make: sfxUiOpen, maxLen: 0.25),
    SFXDef(name: "ui_toggle", make: sfxUiToggle, maxLen: 0.08),
    SFXDef(name: "ui_purchase", make: sfxUiPurchase, maxLen: 0.6),
    SFXDef(name: "ui_error", make: sfxUiError, maxLen: 0.25),
]
