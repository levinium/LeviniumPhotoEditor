# Levinium Photo Editor: notes for Claude

The README covers features, build commands and the code layout. These are the rules and
facts that a new session on any computer needs on top of it.

## Rules

- **FOSS only, no Google Play Services.** No ML Kit, Firebase, Play Billing or other `com.google.android.gms`
  dependency. Phase 2 AI features must use open models that run on the device.
- **No network permission.** Do not add `INTERNET` to the manifest.
- **Build conventions match Levinium Messages** (the user's Fossify Messages fork): Kotlin
  2.4.10, AGP 9.3.1, compile/target SDK 36, min SDK 26, Java 17, version catalog, `APPLICATION_ID`
  and `LEVINIUM_VERSION_*` in `gradle.properties`, detekt with the shared `detekt.yml`.
- **Compose BOM is pinned at 2026.06.01.** Later BOMs (2026.08.00 on) pull Compose 1.12+, whose
  AARs require compileSdk 37. Raise compileSdk before raising the BOM.
- **Detekt baseline** (`app/detekt-baseline.xml`) holds the issues of the MVP, mostly MagicNumber.
  New code should not add to it.
- **Commits** are authored as the repo-local `levinium` identity. No AI co-author trailer.
- **Test screenshots stay out of git.** `test-shots/` is gitignored because device screenshots
  show personal data (calendar, notifications).

## Crop requirement (the reason this app exists)

The user's previous editors failed at the bottom edge of full-screen screenshots, because the
image filled the view to its edge. Keep `IMAGE_MARGIN` (32 dp) and `TOUCH_SLOP` (36 dp) in
`ui/EditorCanvas.kt`, and keep `CropMath.hit` taking the edge for touches that start outside the
frame. `CropMathTest` covers on-edge, just above, just below and far below.

## Testing on the phone

Test device: Pixel 10 Pro XL on GrapheneOS, 1080 x 2404, 3-button navigation, over adb.

```sh
adb install -r app/build/outputs/apk/debug/levinium-photo-editor-*-debug.apk
# open an image from MediaStore by id, as the screenshot Edit button does
adb shell am start -a android.intent.action.EDIT -d content://media/external/images/media/<id> \
  -t image/png --grant-read-uri-permission -n com.levinium.photoeditor.debug/com.levinium.photoeditor.EditorActivity
adb shell input swipe 700 1885 700 1600 500   # drag starting just below the bottom edge
```

Wait for the editor to be the resumed activity (`dumpsys activity activities | grep topResumed`)
before sending taps, or they land on the launcher or the notification shade.
