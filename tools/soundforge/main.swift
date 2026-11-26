// SoundForge - command line entry point.
//
// Usage: soundforge [--root <projectRoot>] [--only name1,name2] [--sfx-only] [--music-only] [--analyze-only]
//
// Renders every SFX to app/src/main/res/raw/<name>.wav (16-bit mono 44.1 kHz) and every music loop to
// app/src/main/res/raw/<name>.m4a (stereo AAC via afconvert), then analyses everything in res/raw.

import Foundation

var root = FileManager.default.currentDirectoryPath
var only: Set<String>? = nil
var doSFX = true, doMusic = true, doGenerate = true
var spectro: [String] = []
var specWin: (Double, Double) = (0, 0)
var argv = Array(CommandLine.arguments.dropFirst())
while !argv.isEmpty {
    let a = argv.removeFirst()
    switch a {
    case "--root": root = argv.isEmpty ? root : argv.removeFirst()
    case "--only": only = Set((argv.isEmpty ? "" : argv.removeFirst()).split(separator: ",").map(String.init))
    case "--sfx-only": doMusic = false
    case "--music-only": doSFX = false
    case "--analyze-only": doGenerate = false
    case "--spectro": spectro = (argv.isEmpty ? "" : argv.removeFirst()).split(separator: ",").map(String.init)
    case "--window": // start,length in seconds (for spectrograms of long files)
        let p = (argv.isEmpty ? "0,0" : argv.removeFirst()).split(separator: ",").compactMap { Double($0) }
        if p.count == 2 { specWin = (p[0], p[1]) }
    default: print("unknown argument \(a)"); exit(2)
    }
}

let rawDir = root + "/app/src/main/res/raw"
let tmpDir = root + "/tools/soundforge/build/tmp"
try? FileManager.default.createDirectory(atPath: rawDir, withIntermediateDirectories: true)
try? FileManager.default.createDirectory(atPath: tmpDir, withIntermediateDirectories: true)

if !spectro.isEmpty {
    // Debug: render spectrogram PNGs of existing res/raw files into tools/soundforge/build/debug/
    let dbg = root + "/tools/soundforge/build/debug"
    try? FileManager.default.createDirectory(atPath: dbg, withIntermediateDirectories: true)
    for name in spectro {
        var path = rawDir + "/\(name).wav"
        if !FileManager.default.fileExists(atPath: path) {
            path = tmpDir + "/spec_\(name).wav"
            _ = run("/usr/bin/afconvert", ["-f", "WAVE", "-d", "LEF32", rawDir + "/\(name).m4a", path])
        }
        guard let w = readWAV(path) else { print("cannot read \(name)"); continue }
        var mono = [Float](repeating: 0, count: w.frames)
        for c in 0..<w.channels { for i in 0..<w.frames { mono[i] += w.data[c][i] / Float(w.channels) } }
        if specWin.1 > 0 {
            let s = min(w.frames, Int(specWin.0 * SR)), e = min(w.frames, s + Int(specWin.1 * SR))
            mono = Array(mono[s..<e])
        }
        writeSpectrogram(mono, to: dbg + "/\(name).png")
        print("wrote \(dbg)/\(name).png")
    }
    try? FileManager.default.removeItem(atPath: tmpDir)
    exit(0)
}

@discardableResult
func run(_ exe: String, _ args: [String]) -> (Int32, String) {
    let p = Process()
    p.executableURL = URL(fileURLWithPath: exe)
    p.arguments = args
    let pipe = Pipe()
    p.standardOutput = pipe; p.standardError = pipe
    do { try p.run() } catch { return (-1, "\(error)") }
    let data = pipe.fileHandleForReading.readDataToEndOfFile()
    p.waitUntilExit()
    return (p.terminationStatus, String(data: data, encoding: .utf8) ?? "")
}

let songDefs: [(String, () -> Song)] = [
    ("music_game_a", buildGameA), ("music_game_c", buildGameC), ("music_boss", buildBoss),
    ("music_game_b", buildGameB), ("music_menu", buildMenu),
]

struct Job { let name: String; let work: () -> [String] }
var jobs: [Job] = []

if doGenerate && doMusic {
    for (name, build) in songDefs where only == nil || only!.contains(name) {
        jobs.append(Job(name: name, work: {
            let t0 = Date()
            let song = build()
            let (L, R) = song.render()
            let wav = tmpDir + "/\(name).wav"
            let out = rawDir + "/\(name).m4a"
            var lines = song.log
            do { try writeWAV16(wav, [L, R], dither: true, seed: song.seed) } catch { return ["  !! write failed: \(error)"] }
            try? FileManager.default.removeItem(atPath: out)
            let (st, msg) = run("/usr/bin/afconvert", ["-f", "m4af", "-d", "aac", "-b", "128000", "-q", "127", "-s", "0", wav, out])
            if st != 0 { lines.append("  !! afconvert failed: \(msg)") }
            try? FileManager.default.removeItem(atPath: wav)
            let seam = max(abs(L[0] - L[L.count - 1]), abs(R[0] - R[R.count - 1]))
            lines.insert(String(format: "%@: %d bars @ %.2f BPM, %d frames (%.3f s), seam jump %.5f, render %.1fs",
                                name, song.bars, 60.0 / song.spb, song.loopLen, Double(song.loopLen) / SR, seam,
                                Date().timeIntervalSince(t0)), at: 0)
            return lines
        }))
    }
}
if doGenerate && doSFX {
    for def in sfxList where only == nil || only!.contains(def.name) {
        jobs.append(Job(name: def.name, work: {
            let x = finalizeSFX(def.make(), peakDB: -1.0, maxLen: def.maxLen)
            do { try writeWAV16(rawDir + "/\(def.name).wav", [x], dither: false) } catch { return ["  !! \(def.name): \(error)"] }
            return []
        }))
    }
}

if !jobs.isEmpty {
    let lock = NSLock()
    var results = [String: [String]]()
    let t0 = Date()
    print("SoundForge: rendering \(jobs.count) assets on \(ProcessInfo.processInfo.activeProcessorCount) cores...")
    let jobList = jobs
    DispatchQueue.concurrentPerform(iterations: jobList.count) { i in
        let lines = jobList[i].work()
        lock.lock(); results[jobList[i].name] = lines; lock.unlock()
    }
    for j in jobList { if let l = results[j.name], !l.isEmpty { print(l.joined(separator: "\n")) } }
    print(String(format: "Rendered in %.1f s\n", Date().timeIntervalSince(t0)))
}

// MARK: - Analysis / verification

struct Row { var name: String; var ext: String; var ch: Int; var sr: Int; var dur: Double; var peak: Double; var rms: Double; var size: Int; var note: String }

func analyse(_ path: String) -> Row? {
    let url = URL(fileURLWithPath: path)
    let name = url.deletingPathExtension().lastPathComponent
    let ext = url.pathExtension
    let size = ((try? FileManager.default.attributesOfItem(atPath: path))?[.size] as? Int) ?? 0
    var wavPath = path
    var decoded = false
    if ext == "m4a" {
        wavPath = tmpDir + "/decoded_\(name).wav"
        let (st, msg) = run("/usr/bin/afconvert", ["-f", "WAVE", "-d", "LEF32", path, wavPath])
        if st != 0 { print("decode failed \(name): \(msg)"); return nil }
        decoded = true
    }
    guard let w = readWAV(wavPath) else { return nil }
    if decoded { try? FileManager.default.removeItem(atPath: wavPath) }
    var pk: Float = 0, ss = 0.0
    for c in 0..<w.channels { for v in w.data[c] { pk = max(pk, abs(v)); ss += Double(v * v) } }
    let rms = sqrt(ss / Double(max(1, w.frames * w.channels)))
    var note = ""
    if ext == "m4a" {
        // loop-seam check: jump across the loop point vs. the 99.9th percentile of sample-to-sample steps
        var steps: [Float] = []
        steps.reserveCapacity(w.frames / 5 + 1)
        var seam: Float = 0
        for c in 0..<w.channels {
            let d = w.data[c]
            seam = max(seam, abs(d[0] - d[w.frames - 1]))
            var i = 1
            while i < w.frames { steps.append(abs(d[i] - d[i - 1])); i += 9 }
        }
        steps.sort()
        let p999 = steps[min(steps.count - 1, Int(Double(steps.count) * 0.999))]
        note = String(format: "seam %.4f vs p99.9 step %.4f", seam, p999)
    }
    return Row(name: name, ext: ext, ch: w.channels, sr: w.sampleRate, dur: Double(w.frames) / Double(w.sampleRate),
               peak: 20 * log10(Double(max(pk, 1e-9))), rms: 20 * log10(max(rms, 1e-9)), size: size, note: note)
}

let files = ((try? FileManager.default.contentsOfDirectory(atPath: rawDir)) ?? []).filter { $0.hasSuffix(".wav") || $0.hasSuffix(".m4a") }.sorted()
var rows: [Row] = []
let rlock = NSLock()
DispatchQueue.concurrentPerform(iterations: files.count) { i in
    if let r = analyse(rawDir + "/" + files[i]) { rlock.lock(); rows.append(r); rlock.unlock() }
}
rows.sort { ($0.ext, $0.name) < ($1.ext, $1.name) }
print("name                  fmt  ch    rate    dur(s)  peak dBFS  rms dBFS   size KB  notes")
var sfxTotal = 0, musicTotal = 0
var clipping: [String] = []
for r in rows {
    print(String(format: "%@ %@  %2d  %6d  %8.3f  %9.2f  %8.1f  %8.1f  %@",
                 r.name.padding(toLength: 21, withPad: " ", startingAt: 0), r.ext, r.ch, r.sr, r.dur, r.peak, r.rms,
                 Double(r.size) / 1024.0, r.note))
    if r.ext == "wav" { sfxTotal += r.size } else { musicTotal += r.size }
    if r.peak > -0.05 { clipping.append(r.name) }
}
let expected = sfxList.map { $0.name + ".wav" } + songDefs.map { $0.0 + ".m4a" }
let missing = expected.filter { !files.contains($0) }
print(String(format: "\nSFX: %d files, %.1f KB   Music: %d files, %.1f KB   Total res/raw: %.2f MB",
             rows.filter { $0.ext == "wav" }.count, Double(sfxTotal) / 1024, rows.filter { $0.ext == "m4a" }.count,
             Double(musicTotal) / 1024, Double(sfxTotal + musicTotal) / 1048576.0))
print(missing.isEmpty ? "All \(expected.count) expected files present." : "MISSING: \(missing.joined(separator: ", "))")
print(clipping.isEmpty ? "No file reaches 0 dBFS (no clipping)." : "CLIPPING: \(clipping.joined(separator: ", "))")
try? FileManager.default.removeItem(atPath: tmpDir)
