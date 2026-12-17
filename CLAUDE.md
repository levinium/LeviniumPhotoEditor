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
- **Colour work is one `AdjustOp`**, applied before annotations. Keep its maths in `ColorMath`
  (no Android types) so `ColorMathTest` can cover it.
- **Session file format is on disk.** Op types are written under the fixed names in `OpNames`
  (`model/Session.kt`). Never rename those; for an incompatible change, raise `Session.VERSION`
  (old files are then ignored, not misread).
- **Time renders on the `profile` build** (`assembleProfile`), never the debug build, which is
  about 100 times slower at pixel loops. Both log `LeviniumRender` lines. `profile` is the
  R8-shrunk release build signed with the debug key: run it before a release to catch
  shrinking breaking JNI (Tesseract) or serialization.
- **Auto-hide uses `RegionMode.BOX`**, never pixelate or blur: those can be partly reversed
  (Depix and similar). Pixelate averages each block; it must never go back to sampling.
- **Tesseract comes from JitPack**, limited in `settings.gradle.kts` to its one group. Nothing
  else may come from JitPack. The English model is `assets/tessdata/eng.traineddata` from
  tessdata_fast, stored uncompressed (`noCompress`) and copied to `no_backup/ocr` on first use.
- **Find text scans the image as captured**, not as the user rotated it, and tries other
  quarter turns only when unsure (`SURE_CONFIDENCE`, `SURE_SCORE` in `EditorViewModel.kt`,
  tuned on the phone: upright text scored ~198 at 94% mean confidence, sideways 0 to 29).
- **Faces use YuNet** (`assets/models/face_detection_yunet_2023mar.onnx`, MIT, licence beside it)
  on ONNX Runtime `onnxruntime-android` from Maven Central, held at 1.22.0: 1.32 doubles the AAR
  (59 MB) for nothing YuNet needs. Native libraries are compressed (`useLegacyPackaging`), which
  took the debug APK from 98 MB to 56 MB. `MIN_SCORE` (0.7, `detect/FaceDetector.kt`) was tuned on
  a public-domain NASA group photo: faces 0.93 to 0.95, wall panels 0.30 to 0.67. Faces default to
  blur, the one place blur is the default: a face is not text to be guessed back.
- **Erase uses MI-GAN** (`assets/models/migan_pipeline_v2.onnx`, the authors' whole ONNX pipeline:
  uint8 RGB image and mask in, any size; MIT, licence beside it). `EraseOp` keeps only the
  filled stroke as a base64 PNG in source pixels before straightening, so nothing re-runs the
  model. The stroke is grown by `GROW` (1.25) because a stroke ending on an object's edge left
  its rim, which the model then spread into the hole. A context of half the hole size was tried:
  no sharper, and it drew a row of dark dots.
- **R8 needs `-keep class ai.onnxruntime.**`** (`proguard-rules.pro`): ONNX Runtime's JNI finds
  classes by name and the AAR has no rules; without it the shrunk app aborts in
  `OrtSession.run`. The `profile` build type must stay declared after `release`: `initWith`
  copies only what release has set so far, and declared first it was never shrunk.
- **Straighten turns the photo, not the frame.** `StraightenOp` acts on source pixels first
  (`Geometry.imageMatrix`) and zooms to cover; draw-op coordinates are straightened source
  pixels, so `EditorViewModel.straightenedOps` maps them (`DrawOp.mapped`) whenever the angle
  changes. Region areas become their turned bounds: they may grow, never shrink. The crop is
  not mapped.
- **Test screenshots stay out of git.** `test-shots/` is gitignored because device screenshots
  show personal data (calendar, notifications).

## Crop requirement (the reason this app exists)

The user's previous editors failed at the bottom edge of full-screen screenshots, because the
image filled the view to its edge. Keep `IMAGE_MARGIN` (32 dp) and `TOUCH_SLOP` (36 dp) in
`ui/EditorCanvas.kt`, and keep `CropMath.hit` taking the edge for touches that start outside the
frame. `CropMathTest` covers on-edge, just above, just below and far below.

## Building inside OneDrive

This checkout lives in OneDrive on the main computer. OneDrive offloads and locks files in
`build/`, which breaks Gradle, so `local.properties` there sets `build.root` to a `.build` folder in
the user's home folder, and APKs land in `<build.root>/LeviniumPhotoEditor/app/outputs/apk/`.
Check `local.properties` for the line; without it, APKs are in `app/build/outputs/apk/` as usual.

## Testing on the phone

Test device: Pixel 10 Pro XL on GrapheneOS, 1080 x 2404, 3-button navigation, over adb.

```sh
adb install -r <build dir>/outputs/apk/debug/levinium-photo-editor-*-debug.apk
# open an image from MediaStore by id, as the screenshot Edit button does
adb shell am start -a android.intent.action.EDIT -d content://media/external/images/media/<id> \
  -t image/png --grant-read-uri-permission -n com.levinium.photoeditor.debug/com.levinium.photoeditor.EditorActivity
adb shell input swipe 700 1885 700 1600 500   # drag starting just below the bottom edge
```

Wait for the editor to be the resumed activity (`dumpsys activity activities | grep topResumed`)
before sending taps, or they land on the launcher or the notification shade.

For large-photo tests, generate a synthetic image on the PC and push it to
`/sdcard/Pictures/LeviniumTest/` (then a `MEDIA_SCANNER_SCAN_FILE` broadcast gives it an id).
Never open the user's own photos. Delete the test image and its saved copy afterwards.
`adb shell input` has no multi-touch, so pinch zoom can only be tried by hand.
For Find text, generate a screenshot-sized PNG with made-up personal data (example.com,
555 numbers, the 4111 1111 1111 1111 test card), never a real screenshot.

To test process death: edit, press Home, `adb shell am kill com.levinium.photoeditor.debug`, then
reopen it from Recents (`input keyevent KEYCODE_APP_SWITCH`, tap the card). Session files are in
`adb shell run-as com.levinium.photoeditor.debug ls no_backup/sessions`.
