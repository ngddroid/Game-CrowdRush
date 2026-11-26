import AppKit

/// Composites an image over a dark UI purple and a light lavender panel side by side for review.
func previewSheet(_ img: CGImage) -> CGImage {
    let w = img.width, h = img.height
    return draw(w * 2, h, opaque: true) { c in
        c.setFillColor(Pal.purple.cg); c.fill(CGRect(x: 0, y: 0, width: w, height: h))
        c.setFillColor(RGB(0xEDE6FF).cg); c.fill(CGRect(x: w, y: 0, width: w, height: h))
        c.draw(img, in: CGRect(x: 0, y: 0, width: w, height: h))
        c.draw(img, in: CGRect(x: w, y: 0, width: w, height: h))
    }
}

/// Prints the average sRGB color in a box given in fractional image coordinates (top-left origin).
func probe(_ img: CGImage, _ fx: Double, _ fy: Double, _ label: String) {
    let p = Pixels(img)
    let cx = Int(fx * Double(p.w)), cy = Int(fy * Double(p.h))
    var r = 0.0, g = 0.0, b = 0.0, n = 0.0
    for y in max(0, cy - 6)...min(p.h - 1, cy + 6) {
        for x in max(0, cx - 6)...min(p.w - 1, cx + 6) {
            let i = (y * p.w + x) * 4
            let a = Double(p.data[i + 3]); if a < 250 { continue }
            r += Double(p.data[i]); g += Double(p.data[i + 1]); b += Double(p.data[i + 2]); n += 1
        }
    }
    if n > 0 { log(String(format: "%@: #%02X%02X%02X", label, Int(r / n), Int(g / n), Int(b / n))) }
}
