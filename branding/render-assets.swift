// Renders Vesper's app icon and Android TV banner from code, with the Manrope font the app bundles.
//
//   swift branding/render-assets.swift            (from the repository root)
//
// Writes launcher/res/drawable-xxhdpi/icon.png (144 x 144) and banner.png (480 x 270, the TV launcher's
// 160 x 90 dp banner at xxhdpi), and branding/social-preview.png (1280 x 640, for GitHub link previews).
// Set CHECK_OUT=/some/file.png to also write a check sheet: the icon in a circle and a rounded square, and the
// banner at full and half size, as launchers show them.
// The mark's geometry matches branding/vesper-mark.svg and Icon.VESPER_STAR in the app.

import CoreGraphics
import CoreText
import Foundation
import ImageIO

let midnightTop = rgb(0x171D33), midnightBottom = rgb(0x0C1020)
let bannerTop = rgb(0x11172A), bannerBottom = rgb(0x0A0F1D)
let warmWhite = rgb(0xF8EDDC), amber = rgb(0xE8B47B)
let glowIcon = rgb(0xA56B3C), glowBanner = rgb(0xB77A42), horizonLine = rgb(0xD5AB77)

func rgb(_ hex: Int, _ a: CGFloat = 1) -> CGColor {
    CGColor(srgbRed: CGFloat((hex >> 16) & 255) / 255, green: CGFloat((hex >> 8) & 255) / 255,
            blue: CGFloat(hex & 255) / 255, alpha: a)
}

/// Opaque: both assets fill their canvas, so the PNGs need no alpha channel (and come out much smaller).
func context(_ w: Int, _ h: Int) -> CGContext {
    CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0,
              space: CGColorSpace(name: CGColorSpace.sRGB)!,
              bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
}

/// The evening star centred on (cx, cy), `r` from the centre to the top point (y grows upwards here).
func star(_ cx: CGFloat, _ cy: CGFloat, _ r: CGFloat) -> CGPath {
    let w = r * 0.76, k = r * 0.14
    let p = CGMutablePath()
    p.move(to: CGPoint(x: cx, y: cy + r))
    p.addQuadCurve(to: CGPoint(x: cx + w, y: cy), control: CGPoint(x: cx + k, y: cy + k))
    p.addQuadCurve(to: CGPoint(x: cx, y: cy - r), control: CGPoint(x: cx + k, y: cy - k))
    p.addQuadCurve(to: CGPoint(x: cx - w, y: cy), control: CGPoint(x: cx - k, y: cy - k))
    p.addQuadCurve(to: CGPoint(x: cx, y: cy + r), control: CGPoint(x: cx - k, y: cy + k))
    p.closeSubpath()
    return p
}

func linear(_ c: CGContext, _ a: CGColor, _ b: CGColor, from: CGPoint, to: CGPoint) {
    let g = CGGradient(colorsSpace: nil, colors: [a, b] as CFArray, locations: [0, 1])!
    c.drawLinearGradient(g, start: from, end: to, options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
}

func glow(_ c: CGContext, _ color: CGColor, alpha: CGFloat, at p: CGPoint, radius: CGFloat) {
    let g = CGGradient(colorsSpace: nil, colors: [color.copy(alpha: alpha)!, color.copy(alpha: 0)!] as CFArray,
                       locations: [0, 1])!
    c.drawRadialGradient(g, startCenter: p, startRadius: 0, endCenter: p, endRadius: radius, options: [])
}

func fillStar(_ c: CGContext, _ path: CGPath, _ color: CGColor, halo: CGFloat) {
    c.saveGState()
    c.setShadow(offset: .zero, blur: halo, color: amber.copy(alpha: 0.45))
    c.addPath(path)
    c.setFillColor(color)
    c.fillPath()
    c.restoreGState()
}

func manrope(_ root: URL, weight: CGFloat, size: CGFloat) -> CTFont {
    let url = root.appendingPathComponent("launcher/assets/manrope.ttf") as CFURL
    guard let descs = CTFontManagerCreateFontDescriptorsFromURL(url) as? [CTFontDescriptor], let d = descs.first else {
        fatalError("Can't read launcher/assets/manrope.ttf")
    }
    let wght = 0x77676874 // 'wght'
    let attrs = [kCTFontVariationAttribute: [wght: weight]] as CFDictionary
    return CTFontCreateWithFontDescriptor(CTFontDescriptorCreateCopyWithAttributes(d, attrs), size, nil)
}

func save(_ c: CGContext, _ url: URL) {
    let img = c.makeImage()!
    let dst = CGImageDestinationCreateWithURL(url as CFURL, "public.png" as CFString, 1, nil)!
    CGImageDestinationAddImage(dst, img, nil)
    guard CGImageDestinationFinalize(dst) else { fatalError("Can't write \(url.path)") }
    print("wrote \(url.path) (\(img.width) x \(img.height))")
}

// App icon: the star alone on midnight, with the evening glow rising from below. Full bleed: launchers add
// their own corner or circle mask.
func icon() -> CGContext {
    let s: CGFloat = 144
    let c = context(144, 144)
    linear(c, midnightTop, midnightBottom, from: CGPoint(x: 0, y: s), to: CGPoint(x: s * 0.72, y: 0))
    glow(c, glowIcon, alpha: 0.50, at: CGPoint(x: s / 2, y: -s * 0.14), radius: s * 0.70)
    fillStar(c, star(s / 2, s * 0.515, s * 0.30), warmWhite, halo: 9)
    return c
}

// TV banner (and the GitHub social preview): amber star and the lower-case wordmark over midnight, a thin
// horizon line and glow below. `word` is the wordmark's size; the rest scales with it. `tagline` goes under it.
func scene(_ root: URL, w: CGFloat, h: CGFloat, word: CGFloat, midYk: CGFloat, tagline: String? = nil) -> CGContext {
    let k = word / 80
    let c = context(Int(w), Int(h))
    linear(c, bannerTop, bannerBottom, from: CGPoint(x: 0, y: h), to: CGPoint(x: w, y: 0))
    glow(c, glowBanner, alpha: 0.46, at: CGPoint(x: w / 2, y: -h * 0.30), radius: h * 0.95)

    // The horizon: the top of a wide ellipse just above the bottom edge, with a soft light along it.
    let horizon = CGRect(x: -w * 0.25, y: -h * 0.62, width: w * 1.5, height: h * 0.74)
    c.saveGState()
    c.setShadow(offset: CGSize(width: 0, height: 3 * k), blur: 14 * k, color: horizonLine.copy(alpha: 0.30))
    c.addEllipse(in: horizon)
    c.setFillColor(rgb(0x0B0B10, 0.55))
    c.fillPath()
    c.restoreGState()
    c.addEllipse(in: horizon)
    c.setStrokeColor(horizonLine.copy(alpha: 0.42)!)
    c.setLineWidth(1.4 * k)
    c.strokePath()

    let font = manrope(root, weight: 500, size: word)
    let kern = -0.03 * word
    let text = NSAttributedString(string: "vesper", attributes: [
        NSAttributedString.Key(kCTFontAttributeName as String): font,
        NSAttributedString.Key(kCTForegroundColorAttributeName as String): warmWhite,
        NSAttributedString.Key(kCTKernAttributeName as String): kern,
    ])
    let line = CTLineCreateWithAttributedString(text)
    let textW = CGFloat(CTLineGetTypographicBounds(line, nil, nil, nil)) + kern // no kern after the last letter
    let xHeight = CTFontGetXHeight(font)
    let starR = xHeight * 0.80, gap = 0.25 * word
    let groupW = starR * 0.76 * 2 + gap + textW
    let left = (w - groupW) / 2
    let midY = h * midYk // middle of the x-height band
    let baseline = midY - xHeight / 2
    fillStar(c, star(left + starR * 0.76, midY, starR), amber, halo: 10 * k)
    c.textPosition = CGPoint(x: left + starR * 0.76 * 2 + gap, y: baseline)
    CTLineDraw(line, c)

    if let tagline = tagline {
        let tf = manrope(root, weight: 400, size: word * 0.17)
        let t = CTLineCreateWithAttributedString(NSAttributedString(string: tagline, attributes: [
            NSAttributedString.Key(kCTFontAttributeName as String): tf,
            NSAttributedString.Key(kCTForegroundColorAttributeName as String): warmWhite.copy(alpha: 0.66)!,
        ]))
        let tw = CGFloat(CTLineGetTypographicBounds(t, nil, nil, nil))
        c.textPosition = CGPoint(x: (w - tw) / 2, y: baseline - word * 0.58)
        CTLineDraw(t, c)
    }
    return c
}

func checkSheet(_ iconImg: CGImage, _ bannerImg: CGImage, _ url: URL) {
    let c = context(1100, 420)
    c.setFillColor(rgb(0x2A2D33))
    c.fill(CGRect(x: 0, y: 0, width: 1100, height: 420))
    c.saveGState() // icon in a circle
    c.addEllipse(in: CGRect(x: 30, y: 246, width: 144, height: 144)); c.clip()
    c.draw(iconImg, in: CGRect(x: 30, y: 246, width: 144, height: 144))
    c.restoreGState()
    c.saveGState() // icon in a rounded square, and small
    c.addPath(CGPath(roundedRect: CGRect(x: 30, y: 60, width: 144, height: 144), cornerWidth: 30, cornerHeight: 30, transform: nil))
    c.clip()
    c.draw(iconImg, in: CGRect(x: 30, y: 60, width: 144, height: 144))
    c.restoreGState()
    c.draw(iconImg, in: CGRect(x: 190, y: 60, width: 48, height: 48))
    c.draw(bannerImg, in: CGRect(x: 260, y: 120, width: 480, height: 270))
    c.draw(bannerImg, in: CGRect(x: 770, y: 255, width: 240, height: 135))
    c.draw(bannerImg, in: CGRect(x: 770, y: 140, width: 160, height: 90))
    save(c, url)
}

let root = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
let res = root.appendingPathComponent("launcher/res/drawable-xxhdpi")
guard FileManager.default.fileExists(atPath: res.path) else { fatalError("Run this from the repository root") }
let i = icon(), b = scene(root, w: 480, h: 270, word: 80, midYk: 0.535)
save(i, res.appendingPathComponent("icon.png"))
save(b, res.appendingPathComponent("banner.png"))
// GitHub's social preview (repository Settings → Social preview), 1280 x 640, with the README's tagline
let social = scene(root, w: 1280, h: 640, word: 168, midYk: 0.585,
                   tagline: "An ad-free, movie-first home screen for Android TV and NVIDIA Shield")
save(social, root.appendingPathComponent("branding/social-preview.png"))
if let check = ProcessInfo.processInfo.environment["CHECK_OUT"] {
    checkSheet(i.makeImage()!, b.makeImage()!, URL(fileURLWithPath: check))
}
