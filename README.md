# MediaTracker Android Companion

Native Android companion app for [MediaTracker](https://github.com/Varashines/mediaTracker).

## Stack
- **UI**: Jetpack Compose (Material 3)
- **Language**: Kotlin 2.x
- **Local Persistence**: Room Database (SQLite)
- **Image Loading**: Coil 3
- **Sync**: Supabase PostgREST (cross-device sync with macOS MediaTracker)
- **Metadata**: The Movie Database (TMDB) API

## Testing

```bash
./gradlew :app:testDebugUnitTest          # logic tests (JVM)
./gradlew :app:verifyPaparazziDebug       # Compose screenshot tests (JVM, layoutlib)
./gradlew :app:recordPaparazziDebug       # re-record golden screenshots after UI changes
```

Screenshot tests live in `app/src/test/snapshots/` and render the Reel design system,
the Coming Soon screen and Detail episode rows without a device — no emulator and no
app data involved. The large-font golden renders the component board at a 1.3 font
scale to catch clipping. The screen goldens also cover Coming Soon, Detail
episode rows and the floating navigation capsule. The app no longer overrides Compose's density (the old 1.07
global scale), so device display/font settings behave normally.

Automatic backups: Settings → Data → Automatic backups lets you pick a folder with
the system picker; a daily WorkManager job writes a timestamped JSON backup there
(keeping the newest 5). Manual export/restore is unchanged.

> ⚠️ **JVM tests only for routine verification. Do not start an emulator or run
> connected/instrumented tests (`connectedDebugAndroidTest`, `androidTest`,
> macrobenchmark) against a real install.**
>
> The emulator used during development has been deleted. Those Gradle tasks install
> the debug app onto every connected device and uninstall it when the run ends,
> deleting `/data/data/<applicationId>` — the Room database, SharedPreferences, and
> every saved credential. That has already destroyed a synced library once. The
> `.debug` application id keeps release installs out of harm's way, but a debug
> install with real data is still wiped.
>
> Routine verification uses the JVM tests above, including the Paparazzi screenshot
> tests, plus a manual install of the release APK.

## Signed release builds

`.github/workflows/android-release.yml` builds a minified, resource-shrunk release
APK on manual dispatch or a `v*` tag. Configure these repository secrets before
running it:

- `ANDROID_KEYSTORE_BASE64` — Base64-encoded release keystore.
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow verifies the APK signature and uploads the APK plus gzipped R8
`mapping.txt.gz` as a 30-day artifact. On `v*` tags it also publishes a GitHub
Release with the signed APK and `mapping.txt.gz` attached.

## Baseline profile

The `:baselineprofile` module records a real profile by launching the app on a
device or emulator (API 28+). It is not part of an ordinary build:

```bash
./gradlew :app:generateBaselineProfile
```

`baselineProfile { saveInSrc = true }` keeps the result in
`app/src/main/baseline-prof.txt`, so commit the updated profile when the app's
startup path changes. The checked-in file is a hand-authored seed until a
device run replaces it; `androidx.profileinstaller` installs the merged profile
on API < 31.
