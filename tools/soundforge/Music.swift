// SoundForge - sequencer, mixer and the five original loop compositions.
//
// Loop seamlessness: every song is rendered on an integer-sample 16th-note grid so the loop is an
// exact number of bars. Everything (notes, delay, reverb) is rendered into loop+tail, then the tail is
// wrapped (added) back onto the loop start, which is exactly what an infinitely repeating loop sounds
// like. Only memoryless processing (soft clip, gain) is applied after the wrap.

import Foundation

struct Ev { var beat: Double; var dur: Double; var midi: Double; var vel: Double; var p: Double }

final class Lane {
    let name: String
    var events: [Ev] = []
    let synth: Synth
    var gain: Double, pan: Double, rev: Double, dly: Double, pump: Double
    var stereo: Bool
    var jitter: Double = 0
    var panSpread: Double = 0
    var gateMul: Double = 1.0
    var targetDB: Double? = nil
    init(_ name: String, _ synth: @escaping Synth, gain: Double, pan: Double, rev: Double, dly: Double, pump: Double, stereo: Bool) {
        self.name = name; self.synth = synth; self.gain = gain; self.pan = pan
        self.rev = rev; self.dly = dly; self.pump = pump; self.stereo = stereo
    }
    func add(_ beat: Double, _ dur: Double, _ midi: Double, _ vel: Double = 0.8, _ p: Double = 0.5) {
        events.append(Ev(beat: beat, dur: dur, midi: midi, vel: vel, p: p))
    }
}

func drumSynth(_ variants: [Buf]) -> Synth {
    return { _, _, _, _, rng in variants[rng.int(variants.count)] }
}

final class Song {
    let name: String
    let bpm: Double
    let bars: Int
    let step: Int          // samples per 16th note
    let loopLen: Int
    let spb: Double        // seconds per beat (exact grid)
    var lanes: [Lane] = []
    var swing = 0.0
    var revRoom = 0.78, revDamp = 0.45, revSize = 1.0, revReturn = 1.0
    var dlyBeats = 0.75, dlyFb = 0.35, dlyReturn = 0.8
    var pumpRelease = 0.55
    var targetRMSdB = -15.5
    let seed: UInt64
    var log: [String] = []

    init(_ name: String, bpm: Double, bars: Int, seed: UInt64) {
        self.name = name; self.bpm = bpm; self.bars = bars; self.seed = seed
        step = Int((SR * 60.0 / bpm / 4.0).rounded())
        loopLen = bars * 16 * step
        spb = Double(step * 4) / SR
    }

    @discardableResult
    /// `db` is the lane's target "active RMS" (level while it is actually playing); the mixer derives the gain.
    func lane(_ name: String, _ synth: @escaping Synth, db: Double, pan: Double = 0, rev: Double = 0,
              dly: Double = 0, pump: Double = 0, stereo: Bool = false) -> Lane {
        let l = Lane(name, synth, gain: 1.0, pan: pan, rev: rev, dly: dly, pump: pump, stereo: stereo)
        l.targetDB = db
        lanes.append(l)
        return l
    }

    /// RMS over the windows in which the lane is audible (within 30 dB of its loudest window).
    func activeRMS(_ l: [Float], _ r: [Float]) -> Double {
        let w = 1024
        var wins: [Double] = []
        var i = 0
        while i + w <= l.count {
            var s = 0.0
            for k in i..<(i + w) { s += 0.5 * Double(l[k] * l[k] + r[k] * r[k]) }
            wins.append(s / Double(w))
            i += w
        }
        guard let mx = wins.max(), mx > 0 else { return 0 }
        let th = mx * 0.001
        let act = wins.filter { $0 > th }
        return sqrt(act.reduce(0, +) / Double(act.count))
    }

    func pos(_ beat: Double) -> Int {
        let st = beat * 4.0
        var s = st * Double(step)
        let k = st.rounded()
        if swing != 0 && abs(st - k) < 1e-6 && Int(k) % 2 != 0 { s += swing * Double(step) }
        return Int(s.rounded())
    }

    @inline(__always) func pumpGain(_ i: Int, _ depth: Double) -> Double {
        let beatLen = step * 4
        let ph = Double(i % beatLen) / Double(beatLen)
        let pa = 0.015
        let duck = ph < pa ? ph / pa : pow(max(0.0, 1.0 - (ph - pa) / pumpRelease), 2.0)
        return 1.0 - depth * duck
    }

    /// Renders the seamless loop. Returns (L, R) of exactly `loopLen` samples, peak at -3 dBFS.
    func render() -> (Buf, Buf) {
        let tail = nsamp(6.0)
        let total = loopLen + tail
        var mixL = [Float](repeating: 0, count: total), mixR = [Float](repeating: 0, count: total)
        var revL = [Float](repeating: 0, count: total), revR = [Float](repeating: 0, count: total)
        var dlyL = [Float](repeating: 0, count: total), dlyR = [Float](repeating: 0, count: total)
        var rng = RNG(seed)
        for lane in lanes {
            var lL = [Float](repeating: 0, count: total), lR = [Float](repeating: 0, count: total)
            for ev in lane.events {
                var start = pos(ev.beat)
                if lane.jitter > 0 { start += Int(rng.bi() * lane.jitter * SR) }
                start = max(0, start)
                if start >= total { continue }
                let f = mtof(ev.midi)
                let gate = ev.dur * spb * lane.gateMul
                var pp = lane.pan
                if lane.panSpread > 0 { pp = clamp(pp + rng.bi() * lane.panSpread, -1, 1) }
                let gl = Float(cos((pp + 1) * Double.pi / 4) * ev.vel)
                let gr = Float(sin((pp + 1) * Double.pi / 4) * ev.vel)
                let a = lane.synth(f, gate, ev.vel, ev.p, &rng)
                let b = lane.stereo ? lane.synth(f, gate, ev.vel, ev.p, &rng) : a
                let n = min(a.count, b.count, total - start)
                for i in 0..<n {
                    lL[start + i] += Float(a[i]) * gl
                    lR[start + i] += Float(b[i]) * gr
                }
            }
            if lane.pump > 0 {
                for i in 0..<total {
                    let g = Float(pumpGain(i, lane.pump))
                    lL[i] *= g; lR[i] *= g
                }
            }
            if let db = lane.targetDB {
                let a = activeRMS(lL, lR)
                lane.gain = a > 0 ? dbg(db) / a : 0
            }
            let g = Float(lane.gain), gRev = Float(lane.gain * lane.rev), gDly = Float(lane.gain * lane.dly)
            var ss = 0.0
            for i in 0..<total {
                let l = lL[i], r = lR[i]
                mixL[i] += l * g; mixR[i] += r * g
                if gRev > 0 { revL[i] += l * gRev; revR[i] += r * gRev }
                if gDly > 0 { dlyL[i] += l * gDly; dlyR[i] += r * gDly }
                ss += Double(l * g * l * g + r * g * r * g)
            }
            let rms = sqrt(ss / Double(2 * loopLen))
            let nm = lane.name.padding(toLength: 11, withPad: " ", startingAt: 0)
            log.append("    " + nm + String(format: " target %5.1f dB  gain %6.3f  loop rms %6.1f dB  (%d notes)",
                                         lane.targetDB ?? 0, lane.gain, 20 * log10(max(rms, 1e-9)), lane.events.count))
        }
        // tempo-synced ping-pong delay (its output also feeds the reverb a little)
        let dl = PingPong(delaySamples: Int((dlyBeats * Double(step * 4)).rounded()), feedback: dlyFb)
        for i in 0..<total {
            let (a, b) = dl.process(Double(dlyL[i]), Double(dlyR[i]))
            mixL[i] += Float(a * dlyReturn); mixR[i] += Float(b * dlyReturn)
            revL[i] += Float(a * 0.3); revR[i] += Float(b * 0.3)
        }
        let rv = Freeverb(room: revRoom, damp: revDamp, size: revSize, preDelayMs: 18, hp: 250, lp: 7000)
        for i in 0..<total {
            let (a, b) = rv.process(Double(revL[i]), Double(revR[i]))
            mixL[i] += Float(a * revReturn); mixR[i] += Float(b * revReturn)
        }
        // master high-pass (LTI, so it is applied before the wrap)
        var hl = Biquad(.hp, 28, q: 0.7071), hr = Biquad(.hp, 28, q: 0.7071)
        var L = zeros(total), R = zeros(total)
        for i in 0..<total {
            L[i] = hl.process(Double(mixL[i])); R[i] = hr.process(Double(mixR[i]))
        }
        // wrap tail onto loop start
        for i in 0..<tail { L[i] += L[loopLen + i]; R[i] += R[loopLen + i] }
        L.removeLast(tail); R.removeLast(tail)
        // loudness, gentle memoryless soft clip, -3 dBFS peak
        var ss = 0.0, pk = 0.0
        for i in 0..<loopLen {
            ss += L[i] * L[i] + R[i] * R[i]
            pk = max(pk, abs(L[i]), abs(R[i]))
        }
        let rms = sqrt(ss / Double(2 * loopLen))
        let g = min(dbg(targetRMSdB) / rms, 1.3 / pk)
        func soft(_ x: Double) -> Double {
            let t = 0.6
            let a = abs(x)
            if a <= t { return x }
            let y = t + (1 - t) * tanh((a - t) / (1 - t))
            return x < 0 ? -y : y
        }
        var pk2 = 0.0
        for i in 0..<loopLen {
            L[i] = soft(L[i] * g); R[i] = soft(R[i] * g)
            pk2 = max(pk2, abs(L[i]), abs(R[i]))
        }
        let ng = dbg(-3.6) / pk2   // ~0.6 dB margin for AAC overshoot -> decoded peak ~ -3 dBFS
        for i in 0..<loopLen { L[i] *= ng; R[i] *= ng }
        log.append(String(format: "    master gain %.2f, pre-clip peak %.2f", g, pk * g))
        return (L, R)
    }
}

// MARK: - Music theory helpers

let noteBase: [Character: Int] = ["C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11]

func noteNum(_ s: String) -> Int? {
    let c = Array(s)
    guard let first = c.first, let b = noteBase[first] else { return nil }
    var i = 1, pc = b
    while i < c.count && (c[i] == "#" || c[i] == "b") { pc += c[i] == "#" ? 1 : -1; i += 1 }
    guard i < c.count, let oct = Int(String(c[i...])) else { return nil }
    return (oct + 1) * 12 + pc
}

struct MelNote { var beat: Double; var dur: Double; var midi: Int }

func parseBar(_ s: String) -> [MelNote] {
    var t = 0.0, lastDur = 1.0
    var out: [MelNote] = []
    for tok in s.split(separator: " ") {
        let parts = tok.split(separator: ":")
        let name = String(parts[0])
        if parts.count > 1, let d = Double(parts[1]) { lastDur = d }
        if name != "r" {
            if let m = noteNum(name) { out.append(MelNote(beat: t, dur: lastDur, midi: m)) }
            else { print("  !! bad note token '\(name)' in: \(s)") }
        }
        t += lastDur
    }
    if !s.isEmpty && abs(t - 4.0) > 1e-6 { print("  !! bar sums to \(t) beats: \(s)") }
    return out
}

struct Chord {
    let root: Int
    let ivs: [Int]
    var pcs: [Int] { return ivs.map { (root + $0) % 12 } }
}

func parseChord(_ s: String) -> Chord {
    let c = Array(s)
    var root = noteBase[c[0]] ?? 0
    var i = 1
    if i < c.count && (c[i] == "#" || c[i] == "b") { root += c[i] == "#" ? 1 : -1; i += 1 }
    let q = i < c.count ? String(c[i...]) : ""
    var ivs: [Int]
    switch q {
    case "m": ivs = [0, 3, 7]
    case "7": ivs = [0, 4, 7, 10]
    case "m7": ivs = [0, 3, 7, 10]
    case "maj7": ivs = [0, 4, 7, 11]
    case "sus4": ivs = [0, 5, 7]
    case "sus2": ivs = [0, 2, 7]
    case "add9": ivs = [0, 4, 7, 14]
    case "dim": ivs = [0, 3, 6]
    default: ivs = [0, 4, 7]
    }
    return Chord(root: (root + 12) % 12, ivs: ivs)
}

/// Close voicing of the chord around `center`, extended upward with octave doublings to `count` notes.
func voicing(_ c: Chord, center: Int, count: Int) -> [Int] {
    let lo = center - 6
    var notes = c.pcs.map { pc in lo + ((pc - lo) % 12 + 12) % 12 }
    notes = Array(Set(notes)).sorted()
    let base = notes.count
    var k = 0
    while notes.count < count { notes.append(notes[k % base] + 12 * (1 + k / base)); k += 1 }
    return Array(notes.prefix(count)).sorted()
}

func bassRoot(_ c: Chord, lo: Int) -> Int { return lo + ((c.root - lo) % 12 + 12) % 12 }

/// Diatonic third below, snapped to the chord when it would clash by a semitone.
func harmonyBelow(_ m: Int, scale: [Int], chord: Chord) -> Int {
    let pc = m % 12
    var cand: Int
    if let idx = scale.firstIndex(of: pc) {
        let idx2 = (idx - 2 + scale.count * 2) % scale.count
        cand = m - ((pc - scale[idx2] + 12) % 12)
    } else {
        cand = m - 3
    }
    let cp = ((cand % 12) + 12) % 12
    for ct in chord.pcs {
        let d = (cp - ct + 12) % 12
        if d == 1 { cand -= 1; break }                       // a semitone above a chord tone: resolve down
        if d == 11 && ct != chord.root { cand += 1; break }  // a semitone under the 3rd/5th: resolve up (maj7 is fine)
    }
    return cand
}

/// Smooth chord-tone counter line (one note every `every` beats).
func counterLine(_ chords: [Chord], bars: [Int], center: Int, every: Double, start: Int) -> [(Double, Double, Int)] {
    var prev = start
    var out: [(Double, Double, Int)] = []
    for b in bars {
        let c = chords[b]
        var t = 0.0
        while t < 4.0 - 1e-9 {
            var best = prev, bestScore = 1e9
            for m in (center - 8)...(center + 8) where c.pcs.contains(m % 12) {
                let score = Double(abs(m - prev)) + (m == prev ? 2.5 : 0)
                if score < bestScore { bestScore = score; best = m }
            }
            out.append((Double(b) * 4 + t, every, best))
            prev = best
            t += every
        }
    }
    return out
}

func accent(_ beatInBar: Double, _ rng: inout RNG) -> Double {
    let fr = beatInBar - floor(beatInBar)
    let a = fr < 1e-6 ? 1.0 : (abs(fr - 0.5) < 1e-6 ? 0.9 : 0.82)
    return a * (1.0 + 0.05 * rng.bi())
}

/// Place a list of one-string-per-bar melodies starting at `startBar`.
func placeMelody(_ lane: Lane, _ bars: [String], startBar: Int, transpose: Int = 0, vel: Double = 0.85,
                 gate: Double = 0.9, p: Double = 0.5, rng: inout RNG,
                 harmony: ((Int, Int) -> Int)? = nil) {
    for (k, s) in bars.enumerated() {
        let bar = startBar + k
        for n in parseBar(s) {
            var m = n.midi
            if let h = harmony { m = h(m, bar) }
            lane.add(Double(bar) * 4 + n.beat, n.dur * gate, Double(m + transpose), vel * accent(n.beat, &rng), p)
        }
    }
}

/// Step pattern: x = hit, X = accent, o = ghost, - = medium, anything else = rest. Length = steps per bar.
func hits(_ lane: Lane, _ bar: Int, _ pat: String, _ vel: Double, _ rng: inout RNG, p: Double = 0.5) {
    let ch = Array(pat)
    let n = Double(ch.count)
    for (k, c) in ch.enumerated() {
        var v = 0.0
        switch c {
        case "x": v = vel
        case "X": v = min(1.0, vel * 1.25)
        case "o": v = vel * 0.45
        case "-": v = vel * 0.7
        default: continue
        }
        v *= 1.0 + 0.06 * rng.bi()
        lane.add(Double(bar) * 4 + 4.0 * Double(k) / n, 0.25, 60, v, p)
    }
}

/// Crescendo roll from `from` to `to` beats (absolute), `div` hits per beat.
func roll(_ lane: Lane, from: Double, to: Double, div: Int, v0: Double, v1: Double, _ rng: inout RNG) {
    let count = Int(((to - from) * Double(div)).rounded())
    for k in 0..<count {
        let x = Double(k) / Double(max(1, count - 1))
        lane.add(from + Double(k) / Double(div), 0.2, 60, lerp(v0, v1, x * x) * (1 + 0.04 * rng.bi()))
    }
}

func variants(_ n: Int, _ seed: UInt64, _ make: (UInt64) -> Buf) -> [Buf] {
    return (0..<n).map { make(seed &+ UInt64($0) &* 7919) }
}

struct Kit {
    var kick: [Buf], snare: [Buf], clap: [Buf], hatC: [Buf], hatO: [Buf], shaker: [Buf]
    var rim: [Buf], snap: [Buf], crash: [Buf], tomL: [Buf], tomM: [Buf], tomH: [Buf]
    var congaL: [Buf], congaH: [Buf], congaS: [Buf], boom: [Buf]
    init(_ kickStyle: KickStyle, seed: UInt64, snarePitch: Double = 190, tomBase: Double = 90) {
        kick = variants(3, seed + 1) { kickSample(kickStyle, seed: $0) }
        snare = variants(4, seed + 2) { snareSample(seed: $0, pitch: snarePitch) }
        clap = variants(4, seed + 3) { clapSample(seed: $0) }
        hatC = variants(6, seed + 4) { hatSample(seed: $0, open: false) }
        hatO = variants(3, seed + 5) { hatSample(seed: $0, open: true) }
        shaker = variants(6, seed + 6) { shakerSample(seed: $0) }
        rim = variants(3, seed + 7) { rimSample(seed: $0) }
        snap = variants(3, seed + 8) { snapSample(seed: $0) }
        crash = variants(2, seed + 9) { crashSample(seed: $0) }
        tomL = variants(2, seed + 10) { tomSample(tomBase, seed: $0) }
        tomM = variants(2, seed + 11) { tomSample(tomBase * 1.33, seed: $0) }
        tomH = variants(2, seed + 12) { tomSample(tomBase * 1.78, seed: $0) }
        congaL = variants(2, seed + 13) { congaSample(190, seed: $0, slap: false) }
        congaH = variants(2, seed + 14) { congaSample(285, seed: $0, slap: false) }
        congaS = variants(2, seed + 15) { congaSample(290, seed: $0, slap: true) }
        boom = variants(1, seed + 16) { boomSample(seed: $0) }
    }
}

// MARK: - music_menu : F major, 100 BPM, 24 bars. Marimba/kalimba, soft pad, light drums.

func buildMenu() -> Song {
    let s = Song("music_menu", bpm: 100, bars: 24, seed: 101)
    s.swing = 0.10; s.revRoom = 0.8; s.dlyBeats = 0.5; s.dlyFb = 0.3; s.targetRMSdB = -16.5
    var rng = RNG(1001)
    let ch = ["F", "Am", "Bb", "C", "F", "Am", "Bb", "C",
              "Dm", "Bb", "F", "C", "Dm", "Bb", "Gm7", "C7",
              "F", "Am", "Bb", "C", "Dm", "Gm7", "Bb", "C"].map(parseChord)
    let melA = ["C5:0.5 F5:0.5 A5:0.5 G5:0.5 F5:1 C5:1",
                "E5:0.5 A5:0.5 C6:0.5 A5:0.5 G5:1.5 r:0.5",
                "F5:0.5 D5:0.5 F5:0.5 Bb5:1 A5:0.5 G5:0.5 F5:0.5",
                "E5:1 G5:0.5 E5:0.5 C5:1.5 r:0.5",
                "C5:0.5 F5:0.5 A5:0.5 G5:0.5 F5:0.5 A5:0.5 C6:1",
                "E6:0.5 D6:0.5 C6:0.5 A5:0.5 C6:1 r:1",
                "D6:0.5 C6:0.5 Bb5:0.5 A5:0.5 G5:0.5 F5:0.5 D5:1",
                "E5:0.5 F5:0.5 G5:1 C5:0.5 E5:0.5 G5:0.5 r:0.5"]
    let melB = ["A5:1.5 F5:0.5 D5:1 F5:1",
                "G5:0.5 F5:0.5 D5:0.5 F5:0.5 Bb5:1.5 r:0.5",
                "A5:1.5 C6:0.5 A5:0.5 G5:0.5 F5:1",
                "G5:1 E5:0.5 C5:0.5 D5:0.5 E5:0.5 G5:1",
                "A5:1.5 F5:0.5 D6:1 C6:1",
                "Bb5:0.5 A5:0.5 G5:0.5 F5:0.5 D5:1 F5:1",
                "G5:0.5 Bb5:0.5 D6:0.5 C6:0.5 Bb5:1 A5:1",
                "G5:1.5 E5:0.5 C5:0.5 D5:0.5 E5:0.5 G5:0.5"]
    let melA2 = Array(melA[0..<4]) + ["F5:0.5 A5:0.5 D6:0.5 C6:0.5 A5:1 F5:1",
                                      "G5:0.5 Bb5:0.5 D6:0.5 F6:0.5 D6:1 Bb5:1",
                                      "A5:0.5 Bb5:0.5 C6:0.5 D6:0.5 C6:0.5 Bb5:0.5 A5:0.5 G5:0.5",
                                      "E5:1 G5:1 C6:1.5 r:0.5"]
    let k = Kit(.soft, seed: 500, snarePitch: 200, tomBase: 110)

    let lead = s.lane("marimba", marimbaNote, db: -16, pan: 0.08, rev: 0.22, dly: 0.12)
    let kal = s.lane("kalimba", kalimbaNote, db: -16, pan: -0.05, rev: 0.25, dly: 0.16)
    let arp = s.lane("kalArp", kalimbaNote, db: -21, pan: -0.45, rev: 0.3, dly: 0.18)
    let marArp = s.lane("marArp", marimbaNote, db: -22, pan: 0.45, rev: 0.25)
    let glock = s.lane("glock", glockNote, db: -25, pan: 0.3, rev: 0.4, dly: 0.15)
    let pad = s.lane("pad", padNote, db: -22, rev: 0.35, pump: 0.25, stereo: true)
    let bass = s.lane("bass", bassSynth(.round), db: -14)
    let kick = s.lane("kick", drumSynth(k.kick), db: -14)
    let rim = s.lane("rim", drumSynth(k.rim), db: -26, pan: 0.15, rev: 0.15)
    let clap = s.lane("clap", drumSynth(k.clap), db: -21, pan: -0.05, rev: 0.22)
    let shk = s.lane("shaker", drumSynth(k.shaker), db: -29, pan: -0.3); shk.jitter = 0.003
    let hatC = s.lane("hatC", drumSynth(k.hatC), db: -31, pan: 0.32); hatC.jitter = 0.002
    let hatO = s.lane("hatO", drumSynth(k.hatO), db: -32, pan: 0.32)
    let toms = s.lane("toms", drumSynth(k.tomM), db: -19, pan: -0.15, rev: 0.15)
    let tomsL = s.lane("tomsL", drumSynth(k.tomL), db: -19, pan: 0.15, rev: 0.15)
    let crash = s.lane("crash", drumSynth(k.crash), db: -27, pan: -0.2, rev: 0.2)

    placeMelody(lead, melA, startBar: 0, vel: 0.85, gate: 1.0, rng: &rng)
    placeMelody(kal, melB, startBar: 8, vel: 0.9, gate: 1.0, rng: &rng)
    placeMelody(lead, melA2, startBar: 16, vel: 0.85, gate: 1.0, rng: &rng)
    placeMelody(glock, melA2, startBar: 16, transpose: 12, vel: 0.5, gate: 1.0, rng: &rng)
    for (b, d, m) in counterLine(ch, bars: Array(8..<16), center: 79, every: 2, start: 81) {
        glock.add(b, d, Double(m), 0.55)
    }
    for bar in 0..<24 {
        let c = ch[bar]
        let b0 = Double(bar * 4)
        // pad
        for m in voicing(c, center: 60, count: 4) { pad.add(b0, 3.95, Double(m), 0.8, bar >= 8 && bar < 16 ? 0.5 : 0.35) }
        // arps
        if bar < 8 || bar >= 16 {
            let v = voicing(c, center: 64, count: 4)
            let pat = [0, 1, 2, 3, 1, 2, 3, 2]
            for (i, idx) in pat.enumerated() where !(bar == 23 && i >= 6) {
                arp.add(b0 + Double(i) * 0.5, 0.5, Double(v[idx]), i % 2 == 0 ? 0.7 : 0.5)
            }
        } else {
            let v = voicing(c, center: 57, count: 4)
            let pat = [0, 2, 1, 2, 0, 2, 1, 3]
            for (i, idx) in pat.enumerated() { marArp.add(b0 + Double(i) * 0.5, 0.5, Double(v[idx]), i % 2 == 0 ? 0.62 : 0.48) }
        }
        // bass
        let R = Double(bassRoot(c, lo: 31))
        let third = Double(c.ivs[1])
        if bar == 23 {
            bass.add(b0, 1.5, R, 0.9); bass.add(b0 + 2, 1.0, R + 7, 0.7)
        } else if bar >= 8 && bar < 16 {
            bass.add(b0, 0.75, R, 0.9); bass.add(b0 + 0.75, 0.25, R, 0.5); bass.add(b0 + 1.5, 0.5, R + 7, 0.6)
            bass.add(b0 + 2, 1.0, R, 0.8); bass.add(b0 + 3, 0.5, R + third, 0.6); bass.add(b0 + 3.5, 0.5, R + 7, 0.6)
        } else {
            bass.add(b0, 1.5, R, 0.9); bass.add(b0 + 1.5, 0.5, R + 7, 0.6); bass.add(b0 + 2, 1.0, R, 0.8)
            bass.add(b0 + 3, 0.5, R + 12, 0.55); bass.add(b0 + 3.5, 0.5, R + 7, 0.6)
        }
        // drums
        let inB = bar >= 8 && bar < 16
        if bar == 23 {
            hits(kick, bar, "x.......x.......", 0.9, &rng)
            hits(shk, bar, "xoxoxoxo........", 0.8, &rng)
            hits(rim, bar, "....x.....x.x.xx", 0.8, &rng)
            continue
        }
        hits(kick, bar, inB ? "x.....x.x......." : "x.......x.x.....", 0.9, &rng)
        hits(shk, bar, "xoxoxoxoxoxoxoxo", 0.8, &rng)
        if bar < 8 {
            hits(rim, bar, bar == 7 ? "....x.......x.xx" : "....x.......x...", 0.8, &rng)
        } else {
            hits(clap, bar, "....x.......x...", 0.85, &rng)
            hits(hatC, bar, "..x...x...x...x.", 0.8, &rng)
            if bar >= 16 && bar % 2 == 1 { hits(hatO, bar, "..............x.", 0.7, &rng) }
        }
        if bar == 15 {
            toms.add(b0 + 3.0, 0.25, 60, 0.7); toms.add(b0 + 3.25, 0.25, 60, 0.75)
            tomsL.add(b0 + 3.5, 0.25, 60, 0.8); tomsL.add(b0 + 3.75, 0.25, 60, 0.9)
        }
        if bar == 0 || bar == 8 || bar == 16 { crash.add(b0, 1, 60, bar == 0 ? 0.5 : 0.7) }
    }
    return s
}

// MARK: - music_game_a : D major, 124 BPM, 32 bars. Candy-pop: driving bass, claps, square-lead hook.

func buildGameA() -> Song {
    let s = Song("music_game_a", bpm: 124, bars: 32, seed: 202)
    s.dlyBeats = 0.75; s.dlyFb = 0.32; s.revRoom = 0.72; s.targetRMSdB = -15.0
    var rng = RNG(2002)
    let A = ["D", "A", "Bm", "G", "D", "A", "G", "A"]
    let ch = (A + A + ["G", "A", "F#m", "Bm", "Em", "G", "A", "A"] + A).map(parseChord)
    let scale = [2, 4, 6, 7, 9, 11, 1].sorted()
    let hook = ["A4:0.5 D5:0.5 r:0.25 D5:0.25 E5:0.5 F#5:0.75 E5:0.25 D5:0.5 B4:0.5",
                "C#5:0.5 E5:0.5 A5:1 r:0.5 G5:0.25 F#5:0.25 E5:1",
                "F#5:0.5 D5:0.5 r:0.25 D5:0.25 E5:0.5 F#5:0.75 A5:0.25 B5:0.5 A5:0.5",
                "G5:1 F#5:0.5 E5:0.5 D5:1 r:1",
                "A4:0.5 D5:0.5 r:0.25 D5:0.25 E5:0.5 F#5:0.75 E5:0.25 D5:0.5 B4:0.5",
                "C#5:0.5 E5:0.5 A5:1 r:0.5 B5:0.25 C#6:0.25 D6:1",
                "B5:0.5 A5:0.5 G5:0.5 F#5:0.5 G5:0.5 A5:0.5 B5:0.5 G5:0.5",
                "A5:1.5 E5:0.5 F#5:0.5 E5:0.5 C#5:1"]
    let hook2 = Array(hook[0..<5]) + [hook[1],
                                      "G5:0.5 B5:0.5 D6:0.5 B5:0.5 A5:0.5 G5:0.5 F#5:0.5 E5:0.5",
                                      "E5:1 A5:1 C#6:1 r:1"]
    let melB = ["B5:1.5 A5:0.5 G5:1 D5:1",
                "E5:1.5 F#5:0.5 E5:1 C#5:1",
                "F#5:1.5 E5:0.5 F#5:1 A5:1",
                "B5:2 A5:1 F#5:1",
                "G5:1.5 F#5:0.5 E5:1 B4:1",
                "D5:1.5 E5:0.5 G5:1 B5:1",
                "A5:0.5 B5:0.5 C#6:0.5 A5:0.5 E5:0.5 F#5:0.5 G5:0.5 A5:0.5",
                "A5:3 r:1"]
    let hook3 = Array(hook[0..<7]) + ["A5:1 C#6:0.5 E6:0.5 r:2"]
    let k = Kit(.punchy, seed: 600, snarePitch: 195, tomBase: 95)

    let lead = s.lane("lead", leadSquareNote, db: -16, pan: 0.0, rev: 0.16, dly: 0.2)
    let harm = s.lane("harmony", leadSquareNote, db: -22, pan: -0.35, rev: 0.2, dly: 0.1)
    let bell = s.lane("bells", fmBellNote, db: -25, pan: 0.35, rev: 0.3, dly: 0.15)
    let pl = s.lane("pluckArp", pluckNote, db: -23, pan: -0.3, rev: 0.15, dly: 0.18, pump: 0.3)
    let pad = s.lane("pad", padNote, db: -22, rev: 0.3, pump: 0.55, stereo: true)
    let bass = s.lane("bass", bassSynth(.drive), db: -14, pump: 0.12)
    let kick = s.lane("kick", drumSynth(k.kick), db: -12)
    let clap = s.lane("clap", drumSynth(k.clap), db: -19, pan: 0.0, rev: 0.18)
    let snare = s.lane("snare", drumSynth(k.snare), db: -23, pan: 0.05, rev: 0.15)
    let hatO = s.lane("hatO", drumSynth(k.hatO), db: -30, pan: 0.28)
    let hatC = s.lane("hatC", drumSynth(k.hatC), db: -29, pan: 0.22); hatC.jitter = 0.002
    let tH = s.lane("tomH", drumSynth(k.tomH), db: -18, pan: -0.25, rev: 0.12)
    let tM = s.lane("tomM", drumSynth(k.tomM), db: -18, pan: 0.0, rev: 0.12)
    let tL = s.lane("tomL", drumSynth(k.tomL), db: -18, pan: 0.25, rev: 0.12)
    let crash = s.lane("crash", drumSynth(k.crash), db: -27, pan: -0.2, rev: 0.2)
    let riser = s.lane("riser", riserSynth, db: -24, rev: 0.3)

    let hfun: (Int, Int) -> Int = { m, bar in harmonyBelow(m, scale: scale, chord: ch[bar]) }
    placeMelody(lead, hook, startBar: 0, vel: 0.85, gate: 0.85, rng: &rng)
    placeMelody(lead, hook2, startBar: 8, vel: 0.88, gate: 0.85, rng: &rng)
    placeMelody(harm, hook2, startBar: 8, vel: 0.8, gate: 0.85, rng: &rng, harmony: hfun)
    placeMelody(lead, melB, startBar: 16, vel: 0.82, gate: 0.95, rng: &rng)
    placeMelody(bell, melB, startBar: 20, transpose: 12, vel: 0.5, gate: 1.0, rng: &rng)
    placeMelody(lead, hook3, startBar: 24, vel: 0.9, gate: 0.85, rng: &rng)
    placeMelody(harm, hook3, startBar: 24, vel: 0.8, gate: 0.85, rng: &rng, harmony: hfun)
    placeMelody(bell, Array(hook3[0..<7]), startBar: 24, transpose: 12, vel: 0.55, gate: 1.0, rng: &rng)
    riser.add(22 * 4, 8, 60, 1.0)

    for bar in 0..<32 {
        let c = ch[bar]
        let b0 = Double(bar * 4)
        let inB = bar >= 16 && bar < 24
        for m in voicing(c, center: 62, count: 4) { pad.add(b0, 3.95, Double(m), 0.8, inB ? 0.6 : 0.42) }
        if (bar >= 8 && bar < 16) || bar >= 24 {
            let v = voicing(c, center: 69, count: 4)
            let pat = [0, 1, 2, 3, 1, 2, 3, 2, 0, 1, 2, 3, 1, 2, 3, 2]
            let pr = 0.25 + 0.6 * Double(bar % 8) / 7.0
            for (i, idx) in pat.enumerated() { pl.add(b0 + Double(i) * 0.25, 0.25, Double(v[idx]), i % 4 == 0 ? 0.75 : 0.55, pr) }
        }
        // bass
        let R = Double(bassRoot(c, lo: 35))
        if bar >= 16 && bar < 20 {
            bass.add(b0, 2, R, 0.85); bass.add(b0 + 2, 1.5, R, 0.75); bass.add(b0 + 3.5, 0.5, R + 12, 0.7)
        } else {
            let offs = [0.0, 0, 12, 0, 0, 0, 12, 7]
            let vels = [0.95, 0.7, 0.85, 0.7, 0.9, 0.7, 0.85, 0.75]
            for i in 0..<8 where !(bar == 23 && i >= 6) { bass.add(b0 + Double(i) * 0.5, 0.4, R + offs[i], vels[i]) }
        }
        // drums
        if [0, 8, 16, 24].contains(bar) { crash.add(b0, 1, 60, 0.8) }
        switch bar {
        case 16, 17:
            hits(clap, bar, "....x.......x...", 0.8, &rng)
            hits(hatC, bar, "x.x.x.x.x.x.x.x.", 0.7, &rng)
        case 18, 19:
            hits(kick, bar, "x.......x.......", 0.85, &rng)
            hits(clap, bar, "....x.......x...", 0.85, &rng)
            hits(hatC, bar, "x.x.x.x.x.x.x.x.", 0.75, &rng)
        case 20, 21:
            hits(kick, bar, "x...x...x...x...", 0.9, &rng)
            hits(clap, bar, "....x.......x...", 0.9, &rng)
            hits(hatO, bar, "..x...x...x...x.", 0.7, &rng)
        case 22:
            hits(kick, bar, "x...x...x...x...", 0.9, &rng)
            roll(snare, from: b0, to: b0 + 4, div: 2, v0: 0.4, v1: 0.7, &rng)
            hits(hatO, bar, "..x...x...x...x.", 0.7, &rng)
        case 23:
            hits(kick, bar, "x...x...x.......", 0.9, &rng)
            roll(snare, from: b0, to: b0 + 3, div: 4, v0: 0.5, v1: 1.0, &rng)
        default:
            hits(kick, bar, "x...x...x...x...", 0.92, &rng)
            hits(hatO, bar, "..x...x...x...x.", 0.7, &rng)
            hits(hatC, bar, bar < 8 ? "x...x...x...x..." : "xoxoxoxoxoxoxoxo", 0.7, &rng)
            if bar == 7 {
                hits(clap, bar, "....x...........", 0.9, &rng)
                roll(snare, from: b0 + 3, to: b0 + 4, div: 4, v0: 0.6, v1: 1.0, &rng)
            } else if bar == 15 || bar == 31 {
                hits(clap, bar, "....x...........", 0.9, &rng)
                tH.add(b0 + 2.0, 0.25, 60, 0.8); tH.add(b0 + 2.25, 0.25, 60, 0.75)
                tM.add(b0 + 2.5, 0.25, 60, 0.85); tM.add(b0 + 2.75, 0.25, 60, 0.8)
                tL.add(b0 + 3.0, 0.25, 60, 0.9); tL.add(b0 + 3.25, 0.25, 60, 0.85)
                snare.add(b0 + 3.5, 0.25, 60, 0.85); snare.add(b0 + 3.75, 0.25, 60, 1.0)
            } else {
                hits(clap, bar, "....x.......x...", 0.9, &rng)
                hits(snare, bar, "....x.......x...", 0.7, &rng)
            }
        }
    }
    return s
}

// MARK: - music_game_b : A major, 116 BPM, 32 bars. Tropical marimba/steel-drum groove, swung.

func buildGameB() -> Song {
    let s = Song("music_game_b", bpm: 116, bars: 32, seed: 303)
    s.swing = 0.14; s.dlyBeats = 0.75; s.dlyFb = 0.3; s.revRoom = 0.75; s.targetRMSdB = -15.5
    s.pumpRelease = 0.6
    var rng = RNG(3003)
    let A = ["F#m", "D", "A", "E", "F#m", "D", "A", "E"]
    let ch = (A + A + ["D", "E", "C#m", "F#m", "D", "E", "A", "E"] + A).map(parseChord)
    let hook = ["C#5:0.75 C#5:0.75 A4:0.5 B4:0.5 C#5:0.5 E5:1",
                "F#5:0.75 E5:0.75 D5:0.5 C#5:0.5 D5:0.5 A4:1",
                "C#5:0.75 C#5:0.75 E5:0.5 F#5:0.5 E5:0.5 C#5:1",
                "B4:0.75 G#4:0.75 B4:0.5 E5:1 r:1",
                "C#5:0.75 C#5:0.75 A4:0.5 B4:0.5 C#5:0.5 F#5:1",
                "A5:0.75 F#5:0.75 E5:0.5 D5:0.5 E5:0.5 F#5:1",
                "E5:0.75 C#5:0.75 A4:0.5 C#5:0.5 E5:0.5 A5:1",
                "G#5:0.75 F#5:0.75 E5:0.5 B4:1 r:1"]
    let hook2 = Array(hook[0..<6]) + ["E5:0.75 C#5:0.75 A4:0.5 C#5:0.5 E5:0.5 A5:0.5 B5:0.5",
                                      "G#5:0.75 B5:0.75 E6:0.5 r:2"]
    let melB = ["F#5:1.5 E5:0.5 D5:0.5 E5:0.5 F#5:1",
                "G#5:1.5 F#5:0.5 E5:0.5 F#5:0.5 G#5:1",
                "E5:0.75 G#5:0.75 C#6:0.5 B5:1 G#5:1",
                "A5:0.75 F#5:0.75 C#5:0.5 E5:1 r:1",
                "F#5:0.5 A5:0.5 D6:0.75 C#6:0.75 A5:0.5 F#5:1",
                "E5:0.5 G#5:0.5 B5:0.75 A5:0.75 G#5:0.5 E5:1",
                "C#6:1 B5:0.5 A5:0.5 E5:1 C#5:1",
                "B4:0.5 C#5:0.5 E5:0.5 G#5:0.5 B5:2"]
    let hook3 = Array(hook[0..<7]) + ["G#5:0.75 F#5:0.75 E5:0.5 r:2"]
    let k = Kit(.round, seed: 700, snarePitch: 210, tomBase: 120)

    let steel = s.lane("steel", steelNote, db: -16, pan: 0.1, rev: 0.22, dly: 0.2)
    let flute = s.lane("flute", fluteNote, db: -18, pan: -0.1, rev: 0.3, dly: 0.15)
    let marL = s.lane("marimbaLd", marimbaNote, db: -22, pan: -0.2, rev: 0.2)
    let glock = s.lane("glock", glockNote, db: -25, pan: 0.35, rev: 0.35)
    let stabs = s.lane("marStabs", marimbaNote, db: -22, pan: -0.3, rev: 0.2, pump: 0.2); stabs.panSpread = 0.15
    let pad = s.lane("pad", padNote, db: -22, rev: 0.3, pump: 0.45, stereo: true)
    let bass = s.lane("bass", bassSynth(.tropical), db: -14)
    let kick = s.lane("kick", drumSynth(k.kick), db: -12)
    let rim = s.lane("rim", drumSynth(k.rim), db: -26, pan: 0.2, rev: 0.12)
    let snap = s.lane("snap", drumSynth(k.snap), db: -22, pan: -0.05, rev: 0.25)
    let shk = s.lane("shaker", drumSynth(k.shaker), db: -29, pan: -0.32); shk.jitter = 0.003
    let cH = s.lane("congaH", drumSynth(k.congaH), db: -22, pan: 0.38, rev: 0.12)
    let cS = s.lane("congaS", drumSynth(k.congaS), db: -24, pan: 0.38, rev: 0.12)
    let cL = s.lane("congaL", drumSynth(k.congaL), db: -22, pan: -0.38, rev: 0.12)
    let hatC = s.lane("hatC", drumSynth(k.hatC), db: -29, pan: 0.25)
    let tM = s.lane("tomM", drumSynth(k.tomM), db: -18, pan: -0.2, rev: 0.12)
    let tL = s.lane("tomL", drumSynth(k.tomL), db: -18, pan: 0.2, rev: 0.12)
    let crash = s.lane("crash", drumSynth(k.crash), db: -27, pan: 0.2, rev: 0.2)
    let riser = s.lane("riser", riserSynth, db: -24, rev: 0.3)

    placeMelody(steel, hook, startBar: 0, vel: 0.88, rng: &rng)
    placeMelody(steel, hook2, startBar: 8, vel: 0.88, rng: &rng)
    placeMelody(marL, hook2, startBar: 8, transpose: -12, vel: 0.7, rng: &rng)
    placeMelody(flute, melB, startBar: 16, vel: 0.8, gate: 0.97, rng: &rng)
    placeMelody(marL, Array(melB[4..<8]), startBar: 20, transpose: -12, vel: 0.65, rng: &rng)
    placeMelody(steel, hook3, startBar: 24, vel: 0.9, rng: &rng)
    placeMelody(glock, Array(hook3[0..<7]), startBar: 24, transpose: 12, vel: 0.45, rng: &rng)
    for (b, d, m) in counterLine(ch, bars: Array(8..<16), center: 76, every: 2, start: 76) {
        flute.add(b, d * 0.95, Double(m), 0.5)
    }
    riser.add(22 * 4, 8, 60, 1.0)

    for bar in 0..<32 {
        let c = ch[bar]
        let b0 = Double(bar * 4)
        let brk = bar >= 16 && bar < 20
        for m in voicing(c, center: 60, count: 4) { pad.add(b0, 3.95, Double(m), 0.8, brk ? 0.45 : 0.3) }
        let v = voicing(c, center: 66, count: 3)
        let stabPat = brk ? "x.......x......." : "..x...x...x...x."
        for (i, ch2) in Array(stabPat).enumerated() where ch2 == "x" {
            for m in v { stabs.add(b0 + Double(i) * 0.25, 0.25, Double(m), brk ? 0.5 : 0.55) }
        }
        let R = Double(bassRoot(c, lo: 33))
        if brk {
            bass.add(b0, 1.4, R, 0.85); bass.add(b0 + 1.5, 0.45, R + 7, 0.6); bass.add(b0 + 2, 1.9, R, 0.75)
        } else {
            let pat: [(Double, Double, Double, Double)] = [(0, 0.7, 0, 0.95), (0.75, 0.7, 0, 0.7), (1.5, 0.45, 12, 0.75),
                                                           (2, 0.7, 0, 0.9), (2.75, 0.7, 7, 0.7), (3.5, 0.45, 12, 0.75)]
            for (o, d, iv, vv) in pat where !(bar == 23 && o >= 3) { bass.add(b0 + o, d, R + iv, vv) }
        }
        // drums
        if [0, 8, 24].contains(bar) { crash.add(b0, 1, 60, 0.75) }
        if bar == 16 { crash.add(b0, 1, 60, 0.5) }
        hits(shk, bar, bar == 31 ? "xoxoxoxoxoxo...." : "xoxoxoxoxoxoxoxo", 0.8, &rng)
        if brk {
            hits(snap, bar, "....x.......x...", 0.75, &rng)
            hits(cH, bar, "..x.......x.....", 0.6, &rng)
            hits(cL, bar, "x.....x.........", 0.6, &rng)
            continue
        }
        hits(kick, bar, bar == 23 ? "x...x...x......." : "x...x...x...x...", 0.9, &rng)
        if bar == 23 {
            roll(snap, from: b0 + 2, to: b0 + 4, div: 4, v0: 0.4, v1: 0.95, &rng)
            hits(cH, bar, "..x...xx........", 0.7, &rng)
            continue
        }
        hits(snap, bar, "....x.......x...", 0.85, &rng)
        if bar >= 8 { hits(rim, bar, "...x..x....x..x.", 0.75, &rng) }
        if bar >= 24 { hits(hatC, bar, "..x...x...x...x.", 0.7, &rng) }
        if bar == 7 || bar == 31 {
            hits(cH, bar, "..x...x...xxx.xx", 0.75, &rng)
            hits(cL, bar, "x.......x...x...", 0.75, &rng)
            hits(cS, bar, "......x.......x.", 0.8, &rng)
        } else if bar == 15 {
            hits(cH, bar, "..x...xx........", 0.7, &rng)
            tM.add(b0 + 2.5, 0.25, 60, 0.8); tM.add(b0 + 2.75, 0.25, 60, 0.75)
            tL.add(b0 + 3.0, 0.25, 60, 0.85); tL.add(b0 + 3.25, 0.25, 60, 0.8); tL.add(b0 + 3.5, 0.25, 60, 0.9)
        } else {
            hits(cH, bar, "..x...xx..x...x.", 0.65, &rng)
            hits(cL, bar, "x.....x...x.....", 0.65, &rng)
            if bar % 2 == 1 { hits(cS, bar, "..............x.", 0.7, &rng) }
        }
    }
    return s
}

// MARK: - music_game_c : E minor, 128 BPM, 32 bars. Arcade synth-pop: arps, saw lead, punchy drums.

func buildGameC() -> Song {
    let s = Song("music_game_c", bpm: 128, bars: 32, seed: 404)
    s.dlyBeats = 0.75; s.dlyFb = 0.36; s.revRoom = 0.75; s.targetRMSdB = -15.0
    var rng = RNG(4004)
    let A = ["Em", "C", "G", "D", "Em", "C", "G", "D"]
    let ch = (A + A + ["Am", "C", "Em", "D", "Am", "C", "B", "B"] + A).map(parseChord)
    let scale = [4, 6, 7, 9, 11, 0, 2].sorted()
    let hook = ["E5:0.5 G5:0.5 B5:0.75 A5:0.25 G5:0.5 F#5:0.5 E5:0.5 B4:0.5",
                "C5:0.5 E5:0.5 G5:1 r:0.5 E5:0.25 F#5:0.25 G5:1",
                "D5:0.5 G5:0.5 B5:0.75 C6:0.25 B5:0.5 A5:0.5 G5:0.5 D5:0.5",
                "F#5:1 A5:0.5 F#5:0.5 D5:1 r:1",
                "E5:0.5 G5:0.5 B5:0.75 A5:0.25 G5:0.5 B5:0.5 E6:1",
                "D6:0.5 C6:0.5 B5:0.5 G5:0.5 E5:1 G5:1",
                "B5:0.5 A5:0.5 G5:0.5 B5:0.5 D6:1 C6:0.5 B5:0.5",
                "A5:1 F#5:0.5 D5:0.5 A5:1.5 r:0.5"]
    let hook2 = Array(hook[0..<6]) + ["B5:0.5 D6:0.5 G6:0.5 F#6:0.5 E6:0.5 D6:0.5 B5:0.5 G5:0.5",
                                      "A5:1 D6:1 F#6:1 r:1"]
    let melB = ["A5:1 C6:1 E6:1 D6:0.5 C6:0.5",
                "B5:1.5 G5:0.5 E5:1 G5:1",
                "B5:1 G5:0.5 B5:0.5 E6:1.5 D6:0.5",
                "C6:0.5 B5:0.5 A5:1 F#5:2",
                "E5:0.5 A5:0.5 C6:0.5 E6:0.5 D6:0.5 C6:0.5 A5:1",
                "G5:0.5 C6:0.5 E6:0.5 G6:0.5 F#6:1 E6:1",
                "D#6:1.5 B5:0.5 F#5:1 A5:1",
                "B5:2 r:2"]
    let hook3 = Array(hook[0..<7]) + ["A5:0.5 B5:0.5 D6:0.5 F#6:0.5 r:2"]
    let k = Kit(.punchy, seed: 800, snarePitch: 180, tomBase: 85)

    let lead = s.lane("lead", leadSawNote, db: -16, pan: 0.0, rev: 0.18, dly: 0.24)
    let harm = s.lane("harmony", leadSawNote, db: -22, pan: 0.38, rev: 0.2, dly: 0.12)
    let bell = s.lane("bells", fmBellNote, db: -25, pan: -0.35, rev: 0.3, dly: 0.2)
    let arp = s.lane("arp", arpNote, db: -22, pan: -0.28, rev: 0.12, dly: 0.15, pump: 0.25)
    let arp2 = s.lane("arp2", arpNote, db: -26, pan: 0.42, rev: 0.15, dly: 0.25, pump: 0.25)
    let pad = s.lane("pad", padNote, db: -22, rev: 0.3, pump: 0.55, stereo: true)
    let bass = s.lane("bass", bassSynth(.synth), db: -14, pump: 0.15)
    let kick = s.lane("kick", drumSynth(k.kick), db: -12)
    let snare = s.lane("snare", drumSynth(k.snare), db: -18, pan: 0.0, rev: 0.28)
    let clap = s.lane("clap", drumSynth(k.clap), db: -19, pan: 0.05, rev: 0.2)
    let hatC = s.lane("hatC", drumSynth(k.hatC), db: -29, pan: 0.25); hatC.jitter = 0.0015
    let hatO = s.lane("hatO", drumSynth(k.hatO), db: -30, pan: -0.2)
    let tH = s.lane("tomH", drumSynth(k.tomH), db: -18, pan: -0.3, rev: 0.15)
    let tM = s.lane("tomM", drumSynth(k.tomM), db: -18, pan: 0.0, rev: 0.15)
    let tL = s.lane("tomL", drumSynth(k.tomL), db: -18, pan: 0.3, rev: 0.15)
    let crash = s.lane("crash", drumSynth(k.crash), db: -27, pan: 0.2, rev: 0.2)
    let riser = s.lane("riser", riserSynth, db: -24, rev: 0.3)

    let hfun: (Int, Int) -> Int = { m, bar in harmonyBelow(m, scale: scale, chord: ch[bar]) }
    placeMelody(lead, hook, startBar: 0, vel: 0.85, gate: 0.88, rng: &rng)
    placeMelody(lead, hook2, startBar: 8, vel: 0.88, gate: 0.88, rng: &rng)
    placeMelody(harm, hook2, startBar: 8, vel: 0.8, gate: 0.88, rng: &rng, harmony: hfun)
    placeMelody(lead, melB, startBar: 16, vel: 0.82, gate: 0.95, rng: &rng)
    placeMelody(bell, Array(melB[0..<4]), startBar: 16, transpose: 12, vel: 0.5, rng: &rng)
    placeMelody(lead, hook3, startBar: 24, vel: 0.9, gate: 0.88, rng: &rng)
    placeMelody(harm, hook3, startBar: 24, vel: 0.8, gate: 0.88, rng: &rng, harmony: hfun)
    riser.add(22 * 4, 8, 60, 1.0)

    for bar in 0..<32 {
        let c = ch[bar]
        let b0 = Double(bar * 4)
        let half = bar >= 16 && bar < 20
        for m in voicing(c, center: 60, count: 4) { pad.add(b0, 3.95, Double(m), 0.8, half ? 0.55 : 0.4) }
        // arps (filter opens across each 8-bar block)
        let v = voicing(c, center: 64, count: 5)
        let pat = [0, 1, 2, 3, 4, 3, 2, 1, 0, 1, 2, 3, 4, 3, 2, 1]
        let blockPos = Double(bar % 8) / 7.0
        let pr = half ? 0.25 : (bar >= 20 && bar < 24 ? 0.3 + 0.7 * Double(bar - 20) / 3.0 : 0.15 + 0.7 * blockPos)
        for (i, idx) in pat.enumerated() {
            if half && i % 2 == 1 { continue }
            if bar == 23 && i >= 12 { continue }
            arp.add(b0 + Double(i) * 0.25, 0.25, Double(v[idx]), i % 4 == 0 ? 0.8 : 0.6, pr)
            if (bar >= 8 && bar < 16) || bar >= 24 {
                arp2.add(b0 + Double(i) * 0.25, 0.25, Double(v[(idx + 2) % 5] + 12), 0.55, pr)
            }
        }
        // bass
        let R = Double(bassRoot(c, lo: 31))
        if half {
            bass.add(b0, 1.5, R, 0.9); bass.add(b0 + 1.5, 0.5, R, 0.7); bass.add(b0 + 2.5, 0.5, R + 12, 0.7); bass.add(b0 + 3, 1, R, 0.8)
        } else {
            for i in 0..<8 where !(bar == 23 && i >= 6) {
                bass.add(b0 + Double(i) * 0.5, 0.4, R + (i % 2 == 1 ? 12 : 0), i % 2 == 0 ? 0.95 : 0.75)
            }
        }
        // drums
        if [0, 8, 16, 24].contains(bar) { crash.add(b0, 1, 60, 0.8) }
        if half {
            hits(kick, bar, "x.........x.....", 0.9, &rng)
            hits(snare, bar, "........x.......", 0.9, &rng)
            hits(hatC, bar, "x.x.x.x.x.x.x.x.", 0.7, &rng)
            continue
        }
        switch bar {
        case 22:
            hits(kick, bar, "x...x...x...x...", 0.92, &rng)
            roll(snare, from: b0, to: b0 + 4, div: 2, v0: 0.35, v1: 0.65, &rng)
            hits(hatC, bar, "xoxoxoxoxoxoxoxo", 0.7, &rng)
        case 23:
            hits(kick, bar, "x...x...x.......", 0.92, &rng)
            roll(snare, from: b0, to: b0 + 3, div: 4, v0: 0.45, v1: 1.0, &rng)
        default:
            hits(kick, bar, "x...x...x...x...", 0.92, &rng)
            let a2 = (bar >= 8 && bar < 16) || bar >= 24
            hits(hatC, bar, a2 || bar >= 20 ? "xoxoxoxoxoxoxoxo" : "x.x.x.x.x.x.x.x.", 0.7, &rng)
            if a2 { hits(hatO, bar, "..x...x...x...x.", 0.65, &rng) }
            if bar == 7 || bar == 31 {
                hits(snare, bar, "....x...........", 0.9, &rng)
                if bar == 31 { tH.add(b0 + 2.0, 0.25, 60, 0.8); tH.add(b0 + 2.25, 0.25, 60, 0.8); tM.add(b0 + 2.5, 0.25, 60, 0.85) }
                tH.add(b0 + 3.0, 0.25, 60, 0.85); tH.add(b0 + 3.25, 0.25, 60, 0.8)
                tM.add(b0 + 3.5, 0.25, 60, 0.9); tL.add(b0 + 3.75, 0.25, 60, 1.0)
            } else if bar == 15 {
                hits(snare, bar, "....x...xxxxxxxx", 0.8, &rng)
            } else {
                hits(snare, bar, "....x.......x...", 0.9, &rng)
                if a2 { hits(clap, bar, "....x.......x...", 0.8, &rng) }
            }
        }
    }
    return s
}

// MARK: - music_boss : C minor, 138 BPM, 32 bars. Tense-but-fun: driving toms, 16th bass, brass hook.

func buildBoss() -> Song {
    let s = Song("music_boss", bpm: 138, bars: 32, seed: 505)
    s.dlyBeats = 0.5; s.dlyFb = 0.28; s.revRoom = 0.7; s.targetRMSdB = -14.5
    var rng = RNG(5005)
    let A = ["Cm", "Cm", "Ab", "Bb", "Cm", "Cm", "Fm", "G"]
    let ch = (A + A + ["Ab", "Bb", "Gm", "Cm", "Ab", "Bb", "G", "G"] + A).map(parseChord)
    let scale = [0, 2, 3, 5, 7, 8, 10]
    let hook = ["C5:0.75 C5:0.25 Eb5:0.5 G5:0.5 F5:0.5 Eb5:0.5 D5:0.5 Eb5:0.5",
                "C5:1.5 G4:0.5 C5:0.5 D5:0.5 Eb5:1",
                "Ab5:0.75 G5:0.25 F5:0.5 Eb5:0.5 F5:0.5 G5:0.5 Ab5:1",
                "G5:1 F5:0.5 D5:0.5 Bb4:1 r:1",
                "C5:0.75 C5:0.25 Eb5:0.5 G5:0.5 C6:1 Bb5:0.5 G5:0.5",
                "Ab5:0.5 G5:0.5 F5:0.5 Eb5:0.5 G5:2",
                "F5:0.5 Ab5:0.5 C6:0.5 Ab5:0.5 F5:0.5 Eb5:0.5 D5:0.5 C5:0.5",
                "B4:1 D5:1 G5:1 F5:0.5 D5:0.5"]
    let hook2 = Array(hook[0..<6]) + ["F5:0.5 Ab5:0.5 C6:0.5 F6:0.5 Eb6:0.5 C6:0.5 Ab5:0.5 F5:0.5",
                                      "G5:1 B5:1 D6:1 r:1"]
    let melB = ["Eb5:1.5 F5:0.5 Ab5:1 C6:1",
                "D6:1.5 C6:0.5 Bb5:1 F5:1",
                "G5:1.5 Bb5:0.5 D6:1 C6:0.5 Bb5:0.5",
                "C6:2 G5:1 Eb5:1",
                "Ab5:0.5 G5:0.5 Ab5:0.5 C6:0.5 Eb6:1 D6:0.5 C6:0.5",
                "D6:0.5 C6:0.5 D6:0.5 F6:0.5 D6:1 Bb5:1",
                "B5:1 D6:1 G6:1 F6:0.5 D6:0.5",
                "B5:0.5 C6:0.5 D6:0.5 F6:0.5 G6:1 r:1"]
    let hook3 = Array(hook[0..<7]) + ["B4:0.5 D5:0.5 F5:0.5 G5:0.5 r:2"]
    let k = Kit(.boss, seed: 900, snarePitch: 175, tomBase: 75)

    let lead = s.lane("brass", brassNote, db: -15, pan: 0.0, rev: 0.22, dly: 0.12)
    let harm = s.lane("brassHarm", brassNote, db: -21, pan: -0.35, rev: 0.22)
    let glock = s.lane("glock", glockNote, db: -25, pan: 0.35, rev: 0.3, dly: 0.15)
    let stab = s.lane("stabs", brassNote, db: -23, pan: 0.25, rev: 0.2, pump: 0.2); stab.panSpread = 0.2
    let pl = s.lane("pluck", pluckNote, db: -23, pan: 0.3, rev: 0.15, dly: 0.15, pump: 0.25)
    let pad = s.lane("pad", padNote, db: -22, rev: 0.3, pump: 0.35, stereo: true)
    let bass = s.lane("bass", bassSynth(.boss), db: -14)
    let kick = s.lane("kick", drumSynth(k.kick), db: -12)
    let snare = s.lane("snare", drumSynth(k.snare), db: -18, rev: 0.25)
    let clap = s.lane("clap", drumSynth(k.clap), db: -19, rev: 0.2)
    let hatC = s.lane("hatC", drumSynth(k.hatC), db: -29, pan: 0.25); hatC.jitter = 0.0015
    let tH = s.lane("tomH", drumSynth(k.tomH), db: -18, pan: -0.32, rev: 0.15)
    let tM = s.lane("tomM", drumSynth(k.tomM), db: -19, pan: 0.12, rev: 0.15)
    let tL = s.lane("tomL", drumSynth(k.tomL), db: -18, pan: 0.3, rev: 0.15)
    let crash = s.lane("crash", drumSynth(k.crash), db: -27, pan: -0.2, rev: 0.2)
    let boom = s.lane("boom", drumSynth(k.boom), db: -16, rev: 0.1)
    let riser = s.lane("riser", riserSynth, db: -24, rev: 0.3)

    let hfun: (Int, Int) -> Int = { m, bar in harmonyBelow(m, scale: scale, chord: ch[bar]) }
    placeMelody(lead, hook, startBar: 0, vel: 0.85, gate: 0.85, rng: &rng)
    placeMelody(lead, hook2, startBar: 8, vel: 0.88, gate: 0.85, rng: &rng)
    placeMelody(harm, hook2, startBar: 8, vel: 0.8, gate: 0.85, rng: &rng, harmony: hfun)
    placeMelody(lead, melB, startBar: 16, vel: 0.9, gate: 0.95, rng: &rng)
    placeMelody(harm, Array(melB[4..<8]), startBar: 20, vel: 0.75, gate: 0.95, rng: &rng, harmony: hfun)
    placeMelody(lead, hook3, startBar: 24, vel: 0.9, gate: 0.85, rng: &rng)
    placeMelody(glock, Array(hook3[0..<7]), startBar: 24, transpose: 12, vel: 0.5, rng: &rng)
    riser.add(22 * 4, 8, 60, 1.0)
    for b in [0, 16, 24] { boom.add(Double(b * 4), 1, 60, 0.9) }

    for bar in 0..<32 {
        let c = ch[bar]
        let b0 = Double(bar * 4)
        let brk = bar >= 16 && bar < 20
        for m in voicing(c, center: 57, count: 4) { pad.add(b0, 3.95, Double(m), 0.8, brk ? 0.35 : 0.22) }
        if bar < 8 || bar >= 24 {
            let v = voicing(c, center: 67, count: 3)
            let pat = [0, 2, 1, 2, 0, 2, 1, 2]
            for (i, idx) in pat.enumerated() where !(bar == 31 && i >= 4) {
                pl.add(b0 + Double(i) * 0.5, 0.4, Double(v[idx]), i % 2 == 0 ? 0.7 : 0.5, 0.45)
            }
        }
        if (bar >= 8 && bar < 16) || bar >= 24 {
            let v = voicing(c, center: 62, count: 3)
            for (i, cc) in Array("x..x..x...x...x.").enumerated() where cc == "x" {
                for m in v { stab.add(b0 + Double(i) * 0.25, 0.2, Double(m), 0.6) }
            }
        }
        // bass
        let R = Double(bassRoot(c, lo: 31))
        if brk {
            bass.add(b0, 1.9, R, 0.85); bass.add(b0 + 2, 1.4, R, 0.75); bass.add(b0 + 3.5, 0.45, R + 12, 0.7)
        } else if bar >= 20 && bar < 24 {
            for i in 0..<8 where !(bar == 23 && i >= 6) { bass.add(b0 + Double(i) * 0.5, 0.4, R + (i == 7 ? 12 : 0), i % 2 == 0 ? 0.95 : 0.75) }
        } else {
            let offs = [0.0, 0, 12, 0, 0, 0, 12, 0, 0, 0, 12, 0, 0, 7, 12, 7]
            for i in 0..<16 { bass.add(b0 + Double(i) * 0.25, 0.2, R + offs[i], i % 4 == 0 ? 0.95 : (i % 2 == 0 ? 0.75 : 0.6)) }
        }
        // drums
        if [0, 8, 16, 24].contains(bar) { crash.add(b0, 1, 60, 0.85) }
        if brk {
            hits(tL, bar, "x..x..x.x..x..x.", 0.85, &rng)
            hits(tM, bar, "....x.......x..x", 0.75, &rng)
            hits(hatC, bar, "x.x.x.x.x.x.x.x.", 0.6, &rng)
            if bar >= 18 { hits(kick, bar, "x.......x.......", 0.9, &rng) }
            continue
        }
        switch bar {
        case 22:
            hits(kick, bar, "x...x...x...x...", 0.92, &rng)
            roll(snare, from: b0, to: b0 + 4, div: 4, v0: 0.3, v1: 0.6, &rng)
            hits(tL, bar, "x.......x.......", 0.8, &rng)
        case 23:
            hits(kick, bar, "x...x...x.......", 0.92, &rng)
            roll(snare, from: b0, to: b0 + 2, div: 4, v0: 0.55, v1: 0.8, &rng)
            tH.add(b0 + 2.0, 0.25, 60, 0.85); tH.add(b0 + 2.25, 0.25, 60, 0.85)
            tM.add(b0 + 2.5, 0.25, 60, 0.9); tM.add(b0 + 2.75, 0.25, 60, 0.9)
            tL.add(b0 + 3.0, 0.25, 60, 1.0)
        default:
            hits(kick, bar, "x...x...x...x...", 0.92, &rng)
            hits(hatC, bar, (bar >= 8 && bar < 16) || bar >= 24 ? "x-x-x-x-x-x-x-x-" : "x.x.x.x.x.x.x.x.", 0.7, &rng)
            if bar == 7 || bar == 31 {
                hits(snare, bar, "....x...........", 0.9, &rng)
                hits(tH, bar, "........xxx.....", 0.8, &rng)
                hits(tM, bar, "...........xxx..", 0.85, &rng)
                hits(tL, bar, "..............xx", 0.95, &rng)
            } else if bar == 15 {
                hits(snare, bar, "....x...........", 0.9, &rng)
                roll(snare, from: b0 + 2, to: b0 + 4, div: 8, v0: 0.3, v1: 0.95, &rng)
            } else {
                hits(snare, bar, "....x.......x...", 0.9, &rng)
                if bar >= 8 { hits(clap, bar, "....x.......x...", 0.8, &rng) }
                hits(tL, bar, "......x.......x.", 0.7, &rng)
                hits(tM, bar, "..x.......x..x..", 0.6, &rng)
            }
        }
    }
    return s
}
