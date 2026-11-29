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
./gradlew :app:testDebugUnitTest
```

> ⚠️ **JVM tests only. Do not start an emulator or run any connected/instrumented
> tests (`connectedDebugAndroidTest`, `androidTest`, macrobenchmark).**
>
> The emulator used during development has been deleted. Do not recreate it for
> routine verification. Those Gradle tasks install the app onto every connected
> device and uninstall it when the run ends, deleting `/data/data/<applicationId>`
> — the Room database, SharedPreferences, and every saved credential. That has
> already destroyed a synced library once.
>
> The local release APK is also signed with the release key, so installing it and
> then running connected tests causes `INSTALL_FAILED_UPDATE_INCOMPATIBLE` and
> uninstalled test APKs can leave `DELETE_FAILED_INTERNAL_ERROR` behind. Verify
> behavior with the JVM tests and a manual install of the release APK.

## Signed release builds

`.github/workflows/android-release.yml` builds a minified, resource-shrunk release
APK on manual dispatch or a `v*` tag. Configure these repository secrets before
running it:

- `ANDROID_KEYSTORE_BASE64` — Base64-encoded release keystore.
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow verifies the APK signature and uploads the APK plus R8 `mapping.txt`
as a 30-day artifact. It does not publish a GitHub Release.

## Baseline profile

Baseline-profile generation is deferred. The existing producer module has not yet
been validated with the current Android Gradle Plugin, and the release APK does
not depend on a generated profile.
