#!/usr/bin/env swift
// Regenerates the Android adaptive launcher icon for MediaTracker from the brand mark in
// the Android redesign study (Reel direction): the white film-strip glyph on the tertiary
// brick-red #B3261E tile. Ships as pure vector layers, so there are no density PNGs to keep
// in sync, and includes a monochrome layer for Android 13+ themed icons.
// Run from anywhere: swift android/scripts/make-launcher-icon.swift
import Foundation

let scriptURL = URL(fileURLWithPath: #filePath)
let androidRoot = scriptURL.deletingLastPathComponent().deletingLastPathComponent()
let res = androidRoot.appendingPathComponent("app/src/main/res")
let fm = FileManager.default

// Brand tile and glyph, straight from the study stylesheet and icon sprite.
let tile = "#B3261E"   // Reel --ter (light)
let glyph = "#FFFFFF"  // Reel --on-ter (light)

// The study's i-film symbol is drawn on a 24-unit grid (stroke 1.8, round caps/joins).
// Scale it to 2.25x and centre it in the 108dp adaptive canvas: the film frame lands at
// 62% of the 72dp visible area, well inside the 66dp safe circle.
let scale = 2.25
let translate = 54.0 - 12.0 * scale   // 27.0

let filmPath = "M5,5h14a2,2 0 0 1 2,2v10a2,2 0 0 1 -2,2h-14a2,2 0 0 1 -2,-2v-10a2,2 0 0 1 2,-2zM7,5v14M17,5v14M3,10h4M17,10h4M3,15h4M17,15h4"

let glyphVector = """
<?xml version="1.0" encoding="utf-8"?>
<!-- MediaTracker brand mark from the Android redesign study (Reel): the film-strip glyph.
     Drawn on the study's 24-unit icon grid and scaled into the 108dp adaptive canvas. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:translateX="\(translate)"
        android:translateY="\(translate)"
        android:scaleX="\(scale)"
        android:scaleY="\(scale)">
        <path
            android:pathData="\(filmPath)"
            android:fillColor="#00000000"
            android:strokeColor="\(glyph)"
            android:strokeWidth="1.8"
            android:strokeLineCap="round"
            android:strokeLineJoin="round" />
    </group>
</vector>
"""

let background = """
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="\(tile)" />
</shape>
"""

let adaptive = """
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
"""

let drawable = res.appendingPathComponent("drawable")
try fm.createDirectory(at: drawable, withIntermediateDirectories: true)
try background.write(to: drawable.appendingPathComponent("ic_launcher_background.xml"), atomically: true, encoding: .utf8)
try glyphVector.write(to: drawable.appendingPathComponent("ic_launcher_foreground.xml"), atomically: true, encoding: .utf8)
try glyphVector.write(to: drawable.appendingPathComponent("ic_launcher_monochrome.xml"), atomically: true, encoding: .utf8)

let anydpi = res.appendingPathComponent("mipmap-anydpi-v26")
try fm.createDirectory(at: anydpi, withIntermediateDirectories: true)
for name in ["ic_launcher.xml", "ic_launcher_round.xml"] {
    try adaptive.write(to: anydpi.appendingPathComponent(name), atomically: true, encoding: .utf8)
}

// minSdk is 26, so adaptive icons are always used. Drop the old density PNGs so the blue
// TV icon can never leak back in through a stale resource.
for density in ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"] {
    let dir = res.appendingPathComponent("mipmap-\(density)")
    for file in ["ic_launcher_foreground.png", "ic_launcher.png"] {
        let url = dir.appendingPathComponent(file)
        if fm.fileExists(atPath: url.path) { try fm.removeItem(at: url) }
    }
    if (try? fm.contentsOfDirectory(atPath: dir.path))?.isEmpty == true {
        try fm.removeItem(at: dir)
    }
}
print("wrote adaptive launcher icon layers to \(res.path)")
