# Levinium Photo Editor

A small, free and open-source photo and screenshot editor for Android. It is built to be the
app you pick from the screenshot **Edit** button: crop away the status and navigation bars,
mark something up, blur what should not be shared, and save or share the result.

No Google Play Services, no network permission, no ads, no analytics.

## Features

- **Opens from anywhere.** Handles `ACTION_EDIT` and `ACTION_SEND` for `image/*`, so it shows
  up in the screenshot Edit picker and in share sheets. The launcher icon opens the system photo
  picker.
- **Non-destructive editing.** The document is the original bitmap plus an ordered list of
  operations. Nothing is baked in until you save, so every operation stays editable for the
  whole session: move or resize a box, recolour an arrow, retype a text, switch a blur to
  pixelate, or change the crop after you have drawn on the image.
- **Unlimited undo and redo.**
- **A crop that works at the edges.** The image always has at least 32 dp of free space on
  every side, handles reach 36 dp around each edge and corner, and a drag that starts outside
  the image moves the edge it starts beyond. Dragging the bottom edge of a full-screen
  screenshot works whether you start on the line, just above it or below it.
- **One-tap screenshot presets:** *Remove status bar* and *Remove nav bar*, sized from this
  device's window insets and scaled to the screenshot's resolution.
- **Rotate and flip** (left, right, horizontal, vertical). The crop and every annotation turn
  with the image.
- **Annotations:** pen, highlighter, box, arrow and text, in eight colours and three widths.
- **Redaction:** blur or pixelate a rectangle.
- **Save as copy** (the default) to `Pictures/Edited`, keeping PNG for PNG and JPEG for JPEG.
  **Overwrite original** sits in the overflow menu behind a confirmation, and asks Android for
  write access when the opening app did not grant it.
- **Share** through a `FileProvider`, without saving first.

## Using it

1. Take a screenshot and tap **Edit** in the screenshot preview.
2. Pick **Levinium Photo Editor** (choose *Always* to skip the picker next time).
3. Pick a tool from the bottom bar. Only one tool is active at a time:
   - **Crop:** drag any edge or corner, or drag inside the frame to move it. Use the presets to
     drop the status or navigation bar. **Reset** removes the crop.
   - **Rotate:** rotate and flip buttons. **Reset** undoes all rotation and flipping.
   - **Select:** tap any annotation or blurred area to move it. Drag the corner dots to resize a
     box or blur, or the end dots to re-aim an arrow. Change its colour, edit its text, or
     delete it.
   - **Pen, Highlight, Box, Arrow:** drag on the image.
   - **Text:** tap where the text should start. Tap an existing text to edit it.
   - **Blur:** drag a rectangle; choose Blur or Pixelate first.
4. Tap **Save**, or **Share**.

## Building

Requirements: JDK 17 or newer and the Android SDK (API 36).

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/levinium-photo-editor-<code>-debug.apk
./gradlew testDebugUnitTest    # unit tests
./gradlew detekt               # static analysis (config shared with Levinium Messages)
adb install -r app/build/outputs/apk/debug/levinium-photo-editor-*-debug.apk
```

The build follows the Levinium Messages conventions: Kotlin 2.4.10, AGP 9.3.1, compile and
target SDK 36, min SDK 26, Java 17, a version catalog in `gradle/libs.versions.toml`, and the
package id in `gradle.properties` (`APPLICATION_ID`). Debug builds install as
`com.levinium.photoeditor.debug` next to a release build.

Release builds are signed when a `keystore.properties` file (`keyAlias`, `keyPassword`,
`storeFile`, `storePassword`) is present at the project root.

## How it is put together

| Area | File |
|---|---|
| Edit model (operations) | `model/Ops.kt` |
| Orientation from rotate/flip ops | `model/Geometry.kt` |
| Undo/redo | `model/History.kt` |
| Crop hit-testing and dragging | `model/CropMath.kt` (unit tested) |
| Rendering, blur, pixelate | `render/Renderer.kt` |
| Load, save, overwrite, share | `io/ImageIo.kt` |
| Status and nav bar sizes | `SystemBars.kt` |
| State and actions | `EditorViewModel.kt` |
| Canvas, gestures, overlays | `ui/EditorCanvas.kt`, `ui/ViewMap.kt` |
| Top bar, dialogs | `ui/EditorScreen.kt` |
| Tool bar and tool options | `ui/Tools.kt` |

Every coordinate in an operation is in source-bitmap pixels. Rotate and flip operations build
one matrix from source to "oriented" pixels, and the crop is applied last, so rotating after
annotating keeps everything aligned. The canvas shows the oriented image re-rendered off the
main thread whenever the operations change; a crop drag only moves the frame, so it never
re-renders.

## Roadmap

### Phase 1: MVP (this release)

Everything in *Features* above.

### Phase 1.x: polish

- Pinch to zoom and pan while editing, for fine work on large photos.
- Crop aspect-ratio presets (free, original, 1:1, 4:3, 16:9) and straighten.
- Nav bar preset for landscape screenshots with a side navigation bar.
- Filled and rounded boxes, ellipses, numbered step markers, text background.
- Keep the session across process death.
- Translations, a proper launcher icon and store listing (F-Droid).

### Phase 2: on-device AI (not implemented)

All of these must run fully on the device with free, open models: no network, no Google Play
Services, no ML Kit.

- **OCR copy text:** select text in an image and copy it.
- **Auto-redact PII:** find emails, phone numbers, card and account numbers, addresses and
  similar, and propose pixelate regions for them, which stay editable like any other operation.
- **Face blur:** detect faces and propose blur regions.
- **Object eraser:** paint over an object and fill the area in from its surroundings
  (inpainting).
- **Subject cutout:** separate the subject from the background and export it with
  transparency.
- **Upscale:** super-resolution for small images and crops.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE).
