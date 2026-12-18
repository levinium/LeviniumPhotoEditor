# Getting into F-Droid

`com.levinium.photoeditor.yml` is a draft of the build recipe F-Droid keeps for the app in its
[fdroiddata](https://gitlab.com/fdroid/fdroiddata) repository. F-Droid builds the app from this
repository's source itself, one APK per processor type, using `-Pabi=<abi>` (see
`app/build.gradle.kts`).

F-Droid asks for at least six months of public development before a new app is submitted (its
inclusion policy, read 2026-12-18), unless the app is proven to have some users or its author
already maintains other apps on F-Droid. This repository went public on 2026-12-17, so without an
exception the earliest date is 2027-06-17. Their merge request checklist also wants, beyond the draft recipe here: `AuthorName`, the
full commit hash in `commit`, only the latest version, `gradle: yes`, specific categories, and
reproducible builds if possible (choosing F-Droid's own key instead cannot be changed later).

Before submitting:

1. Publish the release on GitHub first, tagged `v<version>`; the recipe builds that tag.
2. Try the recipe with fdroidserver (`fdroid build -v -l com.levinium.photoeditor`) in F-Droid's
   build container. Things likely to need attention:
   - Tesseract4Android comes from JitPack and ONNX Runtime from Maven Central as prebuilt
     libraries. F-Droid's inclusion policy accepts libraries from those repositories, but the
     reviewers may still ask for one to be built from source.
   - The `.onnx` and `.traineddata` model files in `app/src/main/assets` are binary. They are
     MIT and Apache-2.0 licensed; their licences are beside them and listed in the app's About
     screen.
3. Open a merge request on fdroiddata adding the recipe as `metadata/com.levinium.photoeditor.yml`
   (from a GitLab account).

## Signed with our key (reproducible builds)

By default F-Droid signs apps with its own key, so a copy installed from GitHub cannot be updated
from F-Droid or the other way round. If F-Droid's build of a release matches ours byte for byte,
it can ship ours instead: add `AllowedAPKSigningKeys` (the SHA-256 of the release certificate) to
the recipe and `Binaries` pointing at the GitHub release APKs. That needs the same JDK and build
tools on both sides, and AGP's baseline profile (`assets/dexopt/baseline.prof`) is a known cause
of differences between otherwise identical builds.
