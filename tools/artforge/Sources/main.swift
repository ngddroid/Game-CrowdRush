// ArtForge entry point.
// Usage: artforge <projectRoot> [asset ...]   (no asset names = everything)

import AppKit
import SceneKit

let projectRoot = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : FileManager.default.currentDirectoryPath
let requested = Set(CommandLine.arguments.dropFirst(2))
let outDir = projectRoot + "/tools/artforge/out"
let resDir = projectRoot + "/app/src/main/res"
let nodpi = resDir + "/drawable-nodpi"
let storeDir = projectRoot + "/docs/store"

func wants(_ name: String) -> Bool { requested.isEmpty || requested.contains(name) }

/// Masters are cached in out/ so composites (icon, feature graphic) can reuse them without re-rendering.
func master(_ name: String, _ make: () -> CGImage) -> CGImage {
    let path = "\(outDir)/master_\(name).png"
    if !wants(name), FileManager.default.fileExists(atPath: path) { return loadPNG(path) }
    let t0 = Date()
    let img = make()
    savePNG(img, path)
    savePNG(previewSheet(resized(img, height: min(img.height, 700))), "\(outDir)/preview_\(name).png")
    log("rendered \(name) \(img.width)x\(img.height) in \(String(format: "%.1f", Date().timeIntervalSince(t0)))s")
    return img
}

/// Writes a drawable-nodpi illustration scaled to a target height or width.
func publish(_ name: String, _ img: CGImage, height: Int? = nil, width: Int? = nil) {
    guard wants(name) else { return }
    let out: CGImage
    if let h = height { out = resized(img, height: h) } else if let w = width { out = resized(img, width: w) } else { out = img }
    savePNG(quantized7(out), "\(nodpi)/art_\(name).png")
    log("  -> art_\(name).png \(out.width)x\(out.height)")
}

let wobble = master("wobble", artWobble)
publish("wobble", wobble, height: 640)
let wobbleCheer = master("wobble_cheer", artWobbleCheer)
publish("wobble_cheer", wobbleCheer, height: 640)
let wobbleSad = master("wobble_sad", artWobbleSad)
publish("wobble_sad", wobbleSad, height: 640)
let jellySquad = master("jelly_squad", artJellySquad)
publish("jelly_squad", jellySquad, width: 900)
let grumpling = master("grumpling", artGrumpling)
publish("grumpling", grumpling, height: 480)
let grumpSquad = master("grump_squad", artGrumpSquad)
publish("grump_squad", grumpSquad, width: 800)
let blaster = master("blaster", artBlaster)
publish("blaster", blaster, width: 720)
let fort = master("fort", artFort)
publish("fort", fort, width: 800)
let hoop = master("hoop", artHoop)
publish("hoop", hoop, width: 600)
let chest = master("chest", { artChest(open: false) })
publish("chest", chest, width: 512)
let chestOpen = master("chest_open", { artChest(open: true) })
publish("chest_open", chestOpen, width: 512)
let logo = master("logo", artLogo)
publish("logo", logo, width: 1024)
// The launcher/store icon is now hand-supplied art (see README "App icon"); only rebuild the old one on request.
if requested.contains("icon_legacy") {
    let (iconColor, iconMono) = iconRenders()
    savePNG(iconColor, "\(outDir)/master_icon.png")
    savePNG(iconMono, "\(outDir)/master_icon_monopass.png")
    makeIcons(iconColor, iconMono)
}
if wants("feature") {
    makeFeatureGraphic(logo: logo, jellies: jellySquad, grumps: grumpSquad, fort: fort, hoop: hoop, blaster: blaster)
}

// Review sheet of the shipped drawables (written to out/ only).
if wants("review") {
    let names = ["wobble", "wobble_cheer", "wobble_sad", "grumpling", "jelly_squad", "grump_squad", "blaster", "fort", "hoop", "chest", "chest_open", "logo"]
    let imgs = names.compactMap { n -> CGImage? in
        let p = "\(nodpi)/art_\(n).png"
        return FileManager.default.fileExists(atPath: p) ? loadPNG(p) : nil
    }
    let cols = 4, cell = 520
    let rows = (imgs.count + cols - 1) / cols
    let sheet = draw(cols * cell, rows * cell, opaque: true) { c in
        c.setFillColor(Pal.purple.cg); c.fill(CGRect(x: 0, y: 0, width: cols * cell, height: rows * cell))
        for (i, img) in imgs.enumerated() {
            let col = i % cols, row = rows - 1 - i / cols
            if (col + row) % 2 == 0 { c.setFillColor(Pal.purpleDeep.cg); c.fill(CGRect(x: col * cell, y: row * cell, width: cell, height: cell)) }
            let k = min(Double(cell - 20) / Double(img.width), Double(cell - 20) / Double(img.height))
            let w = Double(img.width) * k, h = Double(img.height) * k
            c.draw(img, in: CGRect(x: Double(col * cell) + (Double(cell) - w) / 2, y: Double(row * cell) + (Double(cell) - h) / 2, width: w, height: h))
        }
    }
    savePNG(sheet, "\(outDir)/review_sheet.png")
}
