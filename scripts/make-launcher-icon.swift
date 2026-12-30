#!/usr/bin/env swift
// Regenerates the Android adaptive launcher icon layers for MediaTracker from the
// same vector glyph as the macOS icon (generate_icon.swift):
//   - transparent foreground PNGs in every mipmap density, glyph centered inside
//     the adaptive safe zone (45% of the 108dp canvas, was a cropped full-bleed 60%)
//   - full-bleed gradient background drawable
//   - adaptive-icon XMLs pointing at those two layers
// Run from anywhere: swift android/scripts/make-launcher-icon.swift
import AppKit
import CoreGraphics

let scriptURL = URL(fileURLWithPath: #filePath)
let androidRoot = scriptURL.deletingLastPathComponent().deletingLastPathComponent()
let res = androidRoot.appendingPathComponent("app/src/main/res")
let fm = FileManager.default

let densities: [(String, Int)] = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]

// Source glyph geometry in the 1024 macOS icon coordinate space (y-up).
let glyphHeight: CGFloat = 480   // from book bottom stroke (265) to screen top stroke (745)
let glyphWidth: CGFloat = 430
let glyphCenter = CGPoint(x: 512, y: 505)
let safeFraction: CGFloat = 0.45 // max glyph dimension as a fraction of the adaptive canvas

 func drawGlyph(in ctx: CGContext, canvas: CGFloat) {
    let scale = (canvas * safeFraction) / max(glyphHeight, glyphWidth)
    ctx.saveGState()
    ctx.translateBy(x: canvas / 2 - glyphCenter.x * scale, y: canvas / 2 - glyphCenter.y * scale)
    ctx.scaleBy(x: scale, y: scale)
    ctx.setLineCap(.round)
    ctx.setLineJoin(.round)

    // TV / screen outline
    let screen = CGPath(roundedRect: CGRect(x: 312, y: 450, width: 400, height: 280), cornerWidth: 40, cornerHeight: 40, transform: nil)
    ctx.addPath(screen)
    ctx.setStrokeColor(CGColor(red: 1, green: 1, blue: 1, alpha: 0.9))
    ctx.setLineWidth(30)
    ctx.strokePath()

    // Play triangle
    let play = CGMutablePath()
    play.move(to: CGPoint(x: 480, y: 540))
    play.addLine(to: CGPoint(x: 480, y: 640))
    play.addLine(to: CGPoint(x: 560, y: 590))
    play.closeSubpath()
    ctx.addPath(play)
    ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 0.9))
    ctx.fillPath()

    // Book / shelf outline
    let book = CGPath(roundedRect: CGRect(x: 312, y: 280, width: 300, height: 120), cornerWidth: 20, cornerHeight: 20, transform: nil)
    ctx.addPath(book)
    ctx.setStrokeColor(CGColor(red: 1, green: 1, blue: 1, alpha: 0.7))
    ctx.setLineWidth(30)
    ctx.strokePath()

    ctx.restoreGState()
}

for (density, px) in densities {
    let dir = res.appendingPathComponent("mipmap-\(density)")
    try fm.createDirectory(at: dir, withIntermediateDirectories: true)
    guard let rep = NSBitmapImageRep(
        bitmapDataPlanes: nil, pixelsWide: px, pixelsHigh: px, bitsPerSample: 8,
        samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
        bytesPerRow: 0, bitsPerPixel: 0)
    else { fatalError("could not create bitmap \(px)") }
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
    let ctx = NSGraphicsContext.current!.cgContext
    ctx.clear(CGRect(x: 0, y: 0, width: px, height: px))
    drawGlyph(in: ctx, canvas: CGFloat(px))
    NSGraphicsContext.restoreGraphicsState()
    guard let png = rep.representation(using: .png, properties: [:]) else { fatalError("png encode failed") }
    try png.write(to: dir.appendingPathComponent("ic_launcher_foreground.png"))
}

// Gradient background matching the macOS AppIcon (blue top → purple bottom).
let drawable = res.appendingPathComponent("drawable")
try fm.createDirectory(at: drawable, withIntermediateDirectories: true)
let bgXML = """
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient
        android:type="linear"
        android:angle="270"
        android:startColor="#2F8DE8"
        android:endColor="#5C36E3" />
</shape>
"""
try bgXML.write(to: drawable.appendingPathComponent("ic_launcher_background.xml"), atomically: true, encoding: .utf8)

let adaptive = """
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
"""
for name in ["ic_launcher.xml", "ic_launcher_round.xml"] {
    try adaptive.write(to: res.appendingPathComponent("mipmap-anydpi-v26/\(name)"), atomically: true, encoding: .utf8)
}
print("wrote adaptive launcher layers to \(res.path)")
