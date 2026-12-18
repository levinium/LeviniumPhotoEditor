<img src="graphics/icon.png" width="72" alt="">

# Levinium Photos

**A photo gallery and editor for Android that never goes online: browse and share your photos,
crop off the status bar, mark things up, hide personal details and faces, and erase what should
not be there. The text reading, face finding and erasing all run on the phone.**

[![download](https://img.shields.io/github/v/release/levinium/LeviniumPhotos?label=download&sort=semver)](https://github.com/levinium/LeviniumPhotos/releases/latest)
[![downloads](https://img.shields.io/github/downloads/levinium/LeviniumPhotos/total)](https://github.com/levinium/LeviniumPhotos/releases)
![platform](https://img.shields.io/badge/platform-Android%208.0%2B-3ddc84)
![license](https://img.shields.io/badge/license-GPL--3.0-blue)

| Hide details | Blur faces | Erase | Filters |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/find-text-hidden.webp" width="200" alt="A chat with the email, phone number and card number covered by black boxes"> | <img src="docs/screenshots/faces-hidden.webp" width="200" alt="Three drawn people with their faces blurred"> | <img src="docs/screenshots/erase-after.webp" width="200" alt="A balloon photo after one balloon was erased, leaving clean sky"> | <img src="docs/screenshots/filters.webp" width="200" alt="The balloon photo with the Vivid filter applied"> |

## Download

Get the APK for your phone from the [latest release](https://github.com/levinium/LeviniumPhotos/releases/latest):

| File | For |
|---|---|
| `LeviniumPhotos-<version>-arm64-v8a.apk` | Almost every phone from the last ten years. Pick this one if unsure. |
| `LeviniumPhotos-<version>-armeabi-v7a.apk` | Older 32-bit phones. |
| `LeviniumPhotos-<version>-x86_64.apk` | Emulators and Chromebooks with Intel or AMD processors. |
| `LeviniumPhotos-<version>-universal.apk` | Any of the above, at about one and a half times the size. |

Your browser or file manager will warn you before installing an app from outside an app store,
and Android will ask you to allow installs from that app once. That is expected for any APK
installed by hand.

The app has **no network permission**: Android does not let it send anything anywhere. It needs
no Google Play Services either, so it runs on de-Googled phones such as GrapheneOS and
LineageOS.

### Coming from Levinium Photo Editor

This app was called Levinium Photo Editor up to 0.1.1. The new name came with a new app ID, so
Android installs it next to the old app instead of updating it. Remove the old one once this one
is installed; your photos and saved copies stay where they are. In Obtainium, remove the old entry
and add the address below.

### Updates

The app cannot check for updates itself, because that would need the network. Two ways to get
them:

- **[Obtainium](https://github.com/ImranR98/Obtainium)**, a free app that watches GitHub
  releases. Add `https://github.com/levinium/LeviniumPhotos` and it tells you about new
  versions and installs them.
- **F-Droid**: a submission is planned. It asks new apps for six months of public development or
  some proven users first. Until it is listed, use GitHub releases.

Releases are signed with a personal key, and Android will not install an update signed with a
different key over an existing install.

## Look through your photos

**Recent** shows every photo, newest first, and **Folders** sorts them by where they are. Tap a
photo to see it full screen, swipe to the next, and pinch or double-tap to zoom. **Edit** opens it
in the editor. Hold a photo in the grid to select several and share or delete them together.

<img src="docs/screenshots/gallery.webp" width="280" alt="The Recent tab with a grid of drawn balloon photos"> <img src="docs/screenshots/select.webp" width="280" alt="Three photos ticked in the grid, with Share and Delete at the top">

Deleted photos go to Android's trash, where **Trash** in the menu can restore them for about 30
days, or empty it. Android 10 and older have no trash, so there the app warns that deleting is final. The
gallery shows photos only, not videos.

## Made for screenshots

Take a screenshot, tap **Edit** in its preview and pick Levinium Photos. The crop works
right at the edges of a full-screen screenshot, where other editors lose the bottom handle under
the navigation bar. **Remove status bar** and **Remove nav bar** cut exactly this phone's bars in
one tap.

<img src="docs/screenshots/crop.webp" width="280" alt="The crop frame after Remove status bar and Remove nav bar, on a full-screen weather screenshot">

## Hide personal details before you share

**Find text** reads the screenshot on the phone and outlines emails, phone numbers, card numbers,
SSNs, IBANs and account numbers. **Hide found** covers them all with solid boxes; tap or drag
over any other words to hide or copy those too. **Faces** finds the faces in a photo and blurs,
pixelates or boxes them, leaving alone any you tap.

<img src="docs/screenshots/find-text.webp" width="280" alt="Find text outlining the email, phone number and card number in a chat"> <img src="docs/screenshots/faces.webp" width="280" alt="Faces outlining three drawn people, with Blur, Pixelate and Box to choose from">

Solid boxes are the default for text because blurred or pixelated text can sometimes be read
back by software.

## Erase things

Paint over something and it is filled in from its surroundings, in about a second. Each erase is
its own step, so undo brings the object back.

<img src="docs/screenshots/erase-before.webp" width="280" alt="A brush stroke over a blue and white balloon, while erasing"> <img src="docs/screenshots/erase-after.webp" width="280" alt="The same photo with that balloon gone and clean sky in its place">

## Mark it up

Pen, highlighter, boxes and ellipses, arrows, text and numbered steps, in eight colours. Every
mark stays editable until you save: move it, resize it, recolour it, retype it.

<img src="docs/screenshots/markup.webp" width="280" alt="A white arrow and the words Our ride! pointing at a balloon">

## Adjust and filter

Brightness, contrast, highlights, shadows, saturation, warmth, tint and vignette, plus nine
filters shown as live thumbnails of your photo, each with a strength slider.

<img src="docs/screenshots/adjust.webp" width="280" alt="The Warmth slider turned up on a photo"> <img src="docs/screenshots/filters.webp" width="280" alt="Filter thumbnails under a photo with the Vivid filter applied">

## Everything it does

- **Opens from anywhere.** Handles `ACTION_EDIT` and `ACTION_SEND` for `image/*`, so it shows
  up in the screenshot Edit picker and in share sheets; closing the photo returns to that app.
  `ACTION_VIEW` opens an image from another app in the viewer.
- **Its own gallery.** The launcher icon opens **Recent** (every photo, newest first) and
  **Folders** (Camera, Screenshots, Download and the rest, with a count). Saved copies show up
  straight away. On Android 14 and later you can
  allow only the photos you choose. Without access, **Pick one photo instead** uses Android's
  photo picker, and **Browse files** (the folder icon) opens any image through the file picker.
- **A full-screen viewer.** Swipe between photos, pinch or double-tap to zoom, tap to hide the
  buttons, and share, edit, delete or see the details (name, folder, size, dimensions). After
  you save an edited copy, the viewer shows that copy, so Share never sends the original by mistake.
- **Several at once.** Hold a photo to start selecting, then share or delete the lot.
- **Trash.** On Android 11 and later, deleted photos can be restored from the menu's Trash, or
  deleted for good there, one by one or all together with **Empty trash**. Android itself asks you to confirm each time.
- **Non-destructive editing.** The document is the original bitmap plus an ordered list of
  operations. Nothing is baked in until you save, so every operation stays editable for the
  whole session: move or resize a box, recolour an arrow, retype a text, switch a blur to
  pixelate, or change the crop after you have drawn on the image.
- **Unlimited undo and redo.** Each undo or redo says what it did ("Undo: Arrow", "Redo: Box
  (5)"), so a change you cannot see on screen is not undone silently. Long-press **Undo** (or
  *Edit history* in the menu) for the list of every step, and tap one to go straight back to it.
- **Back does the expected thing.** A photo opens with no tool picked. Back (or tapping the open
  tool again) closes the tool; Back with no tool closes the photo, and asks first if there are
  unsaved edits: **Save copy**, **Discard** or **Cancel**.
- **Nothing lost in the background.** If Android closes the app while you are in another app,
  coming back to it from Recents reopens the photo with every edit and the whole undo history.
- **A crop that works at the edges.** The image always has at least 32 dp of free space on
  every side, handles reach 36 dp around each edge and corner, and a drag that starts outside
  the image moves the edge it starts beyond. Dragging the bottom edge of a full-screen
  screenshot works whether you start on the line, just above it or below it.
- **One-tap screenshot presets:** *Remove status bar* and *Remove nav bar*, sized from this
  device's window insets and scaled to the screenshot's resolution.
- **Rotate and flip** (left, right, horizontal, vertical). The crop and every annotation turn
  with the image.
- **Annotations:** pen, highlighter, shapes (box, rounded box, ellipse; outlined or filled),
  arrow, text (optionally on a filled background) and numbered step markers, in eight colours
  and three widths.
- **Redaction:** cover a rectangle with a solid box, or blur or pixelate it. Only the box is
  safe for text: software exists that partly recovers pixelated or blurred text from screenshots.
- **Find text** (on-device text recognition): reads the text in the image without any network,
  finds emails, phone numbers, card numbers (checked with the Luhn digit), SSNs, IBANs and long
  account numbers, and covers them all with one tap. Tap or drag over any words to pick them,
  then hide them or copy their text.
- **Faces** (on-device face detection): finds the faces in a photo, small and tilted ones in
  group shots included, and blurs, pixelates or boxes them all with one tap. Tap a face first
  to leave it alone.
- **Erase** (on-device object removal): paint over something and it is gone, filled in from
  what is around it. Works on the photo, not on your markup, and each erase can be undone.
- **Adjust:** brightness, contrast, highlights, shadows, saturation, warmth, tint and vignette,
  each a slider with its own reset.
- **Filters:** Warm, Cool, Vivid, B&W, Noir, Sepia, Fade, Vintage and Vignette, shown as live
  thumbnails of your photo, with a strength slider. Adjustments apply on top of the filter.
  Hold the compare button to see the original.
- **Pinch to zoom and pan** for fine work, with a **Fit** button to go back.
- **Fast on large photos.** The editor works on a preview copy at most 2560 px on the long side,
  and on a 1280 px copy while a finger is moving a slider or drawing; saving always renders the
  full-resolution original.
- **Save as copy** (the default) to `Pictures/Edited`, keeping PNG for PNG and JPEG for JPEG.
  **Overwrite original** sits in the overflow menu behind a confirmation, and asks Android for
  write access when the opening app did not grant it.
- **Share** through a `FileProvider`, without saving first.

## Using it

1. Take a screenshot and tap **Edit** in the screenshot preview, and pick **Levinium
   Photos** (choose *Always* to skip the picker next time). Or open the app, tap a photo in
   **Recent** or **Folders**, and tap **Edit**.
2. Pick a tool from the bottom bar. Only one tool is active at a time:
   - Rows that are wider than the screen show a fade and an arrow at each edge with more to
     see. Swipe the row, or tap the arrow.
   - **Crop:** drag any edge or corner, or drag inside the frame to move it. Use the presets to
     drop the status or navigation bar. **Reset** removes the crop. The shape chips (Free,
     Original, Square, 4:3, 3:2, 16:9) fit the largest frame of that shape and keep it while
     you drag; the turn button switches it between portrait and landscape. **Straighten**
     turns the photo up to 45 degrees either way and zooms it just enough to leave no empty
     corners; markup already drawn turns with it.
   - **Rotate:** rotate and flip buttons. **Reset** undoes all rotation and flipping.
   - **Adjust:** pick a setting (a dot marks the ones in use) and drag its slider.
   - **Filters:** tap a thumbnail, then set its strength.
   - **Select:** tap any annotation or blurred area to move it. Drag the corner dots to resize a
     box or blur, or the end dots to re-aim an arrow. Change its colour, edit its text, or
     delete it.
   - **Pen, Highlight, Shape, Arrow:** drag on the image. Shape offers Box, Rounded and
     Ellipse, and Filled.
   - **Text:** tap where the text should start. Tap an existing text to edit it. Turn on
     **Background** for a filled label.
   - **Step:** each tap places the next number. Select a marker to change its number.
   - **Find text:** the text is read when you open the tool (about half a second for a
     screenshot). Found personal data is outlined in red; the chips choose which kinds
     **Hide found** covers. Tap or drag over words to pick them for **Hide picked** or **Copy**.
   - **Faces:** faces are found when you open the tool and outlined in red. Tap a face to
     leave it alone (dashed outline), choose Blur, Pixelate or Box, then tap **Hide faces**.
   - **Erase:** pick a brush size and paint over what should go, a little past its edges.
     It is filled in when you lift your finger (about a second). Zoom in for small things.
   - **Blur:** drag a rectangle; choose Blur, Pixelate or Box first.
4. Tap **Save**, or **Share**.

## Building

Requirements: JDK 17 or newer and the Android SDK (API 36).

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/levinium-photos-<version>-<abi>-debug.apk
./gradlew assembleProfile      # the release build (R8-shrunk), debug-signed, as .profile
./gradlew testDebugUnitTest    # unit tests
./gradlew detekt               # static analysis (config shared with Levinium Messages)
adb install -r app/build/outputs/apk/debug/levinium-photos-*-debug.apk
```

If the project sits in a synced folder (OneDrive, Dropbox), the sync client locks and offloads
files in `build/` and Gradle fails with "not a regular file" or "access denied". Add
`build.root=<a folder outside the sync>` to `local.properties` and all build output goes there
(`<build.root>/LeviniumPhotos/app/outputs/apk/...`).

Debug builds are debuggable, so Android runs them mostly interpreted: colour adjustments there
are roughly 100 times slower than in a release build. Judge speed on the `profile` build; debug
and profile builds log each render's size and time under the `LeviniumRender` tag.

The build follows the Levinium Messages conventions: Kotlin 2.4.10, AGP 9.3.1, compile and
target SDK 36, min SDK 26, Java 17, a version catalog in `gradle/libs.versions.toml`, and the
package id in `gradle.properties` (`APPLICATION_ID`). Debug builds install as
`com.levinium.photos.debug` next to a release build.

Release builds are signed when a `keystore.properties` file (`keyAlias`, `keyPassword`,
`storeFile`, `storePassword`; see `keystore.properties_sample`) is present at the project root, or where a
`keystore.properties=<path>` line in `local.properties` points.
`./gradlew releaseApks` builds one APK per processor type plus a universal one and copies them,
named as on the releases page, to `<build dir>/dist`. Each APK's version code is the
`LEVINIUM_VERSION_CODE` times 10 plus 0 (universal), 1 (armeabi-v7a), 2 (arm64-v8a) or
3 (x86_64).

## How it is put together

| Area | File |
|---|---|
| Edit model (operations) | `model/Ops.kt` |
| Orientation from rotate/flip ops | `model/Geometry.kt` |
| Undo/redo, step names, history list | `model/History.kt`, `model/EditSteps.kt` (unit tested), `ui/History.kt` |
| Gallery start screen | `ui/GalleryScreen.kt`, `ui/GalleryBars.kt`, `ui/PhotoGrid.kt`, `GalleryViewModel.kt`, `io/MediaLibrary.kt`, `io/Thumbnails.kt` |
| Full-screen viewer and zoom | `ui/ViewerScreen.kt`, `ui/ZoomImage.kt`, `model/Zoom.kt` (unit tested) |
| Deleting and restoring | `PhotoRemover.kt` |
| Session kept across process death | `model/Session.kt` (unit tested), `io/SessionStore.kt` |
| Crop hit-testing and dragging | `model/CropMath.kt` (unit tested) |
| Rendering, blur, pixelate | `render/Renderer.kt` |
| Adjustments and filters (model, colour maths) | `model/Adjust.kt` (unit tested) |
| Applying adjustments to pixels | `render/Adjuster.kt` |
| Load, save, overwrite, share | `io/ImageIo.kt` |
| Status and nav bar sizes | `SystemBars.kt` |
| State and actions | `EditorViewModel.kt` |
| Canvas, gestures, overlays | `ui/EditorCanvas.kt`, `ui/ViewMap.kt` |
| Top bar, dialogs | `ui/EditorScreen.kt` |
| Tool bar and tool options | `ui/Tools.kt` |
| Text recognition (Tesseract) | `ocr/TextScanner.kt` |
| Finding personal data in text | `model/TextScan.kt` (unit tested) |
| Straighten transform | `model/Affine.kt` (unit tested) |
| Face detection (YuNet) | `detect/FaceDetector.kt`, `model/FaceDecode.kt` (unit tested) |
| Object eraser (MI-GAN) | `detect/ObjectEraser.kt`, `detect/Eraser.kt`, `model/EraseMath.kt` (unit tested) |

Every coordinate in an operation is in source-bitmap pixels. Rotate and flip operations build
one matrix from source to "oriented" pixels, and the crop is applied last, so rotating after
annotating keeps everything aligned. The canvas shows the oriented image re-rendered off the
main thread whenever the operations change; a crop drag only moves the frame, so it never
re-renders (unless a vignette, which follows the crop, is on).

When the editor leaves the screen it writes the session (image address, every history state,
what was last saved, and the tool) as a small JSON file in no-backup storage; ops shared
between states are stored once. A process started again by Android reads it back, decodes the
image again and carries on. Leaving the editor deletes the file, and files older than a week
are cleared. A photo-picker image keeps its read grant until then, so it can be reopened.

Find text runs Tesseract on the preview copy as captured. Tesseract reads only upright text,
so when that reading is unsure it tries the other three quarter turns and keeps the one with
the most confident letters. Word boxes are kept in source pixels, so the user's own rotating
and cropping need no new scan. Hiding adds ordinary redaction areas, which stay editable.

Faces runs YuNet, a 230 KB face detector, on ONNX Runtime. The model sees a 640 x 640 picture,
so a large photo is searched whole and in overlapping 2 x 2 and 3 x 3 tiles, and boxes of the
same face are merged. The 2560 px preview of a 13-person group photo takes about half a second
on a Pixel 10 Pro XL. Faces become ordinary redaction areas, widened for hair and chin.

Erase runs MI-GAN, a 28 MB inpainting model built for phones, on ONNX Runtime. The model sees the
stroke and an area its own size around it on every side, taken from the full-resolution photo
with earlier erases on it. Only the filled-in stroke is kept: an erase op holds it as a small PNG
in source pixels, drawn onto the photo before straighten, colour and annotations. So undo,
saving at full size and reopening a session never run the model again.

Adjustments and filters are one operation, applied to the photo before any annotation, so a
B&W filter never greys out a red arrow. The tone curve and colour matrix fold into nine
256-entry tables, so each pixel costs nine table lookups.

## Roadmap

### Phase 1: MVP and colour (done)

Everything in *Features* above.

### Phase 1.x: polish

- Nav bar preset for landscape screenshots with a side navigation bar.
- Translations.
- F-Droid listing (the store text and pictures are in `fastlane/`).

### Phase 2: on-device AI

All of these must run fully on the device with free, open models: no network, no Google Play
Services, no ML Kit.

- **Text recognition and auto-redact:** done (Find text).
- **Face blur:** done (Faces).
- **Object eraser:** done (Erase).
- **More of it:** names and street addresses, more languages than English, and a stronger
  recogniser for camera photos (PaddleOCR on ONNX Runtime).
- **Subject cutout:** separate the subject from the background and export it with
  transparency.
- **Upscale:** super-resolution for small images and crops.

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE).

Third-party parts under Apache-2.0: [Tesseract](https://github.com/tesseract-ocr/tesseract) through
[Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android), the English model from
[tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) (`app/src/main/assets/tessdata`),
and [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization).

Third-party parts under MIT: [ONNX Runtime](https://github.com/microsoft/onnxruntime), the
[YuNet](https://github.com/ShiqiYu/libfacedetection) face detector from the
[OpenCV Zoo](https://github.com/opencv/opencv_zoo), and the
[MI-GAN](https://github.com/Picsart-AI-Research/MI-GAN) inpainting model by Picsart AI Research
(both models in `app/src/main/assets/models`, each with its licence).
