# AndroidX runtime notices

Covers the AndroidX artifacts assigned to this section in [../../INDEX.md](../../INDEX.md), except `androidx.camera:camera-core:1.7.0`, which has a separate libyuv notice.

## License and attribution

- License: **Apache License 2.0**.
- Full license text: [../../licenses/Apache-2.0.txt](../../licenses/Apache-2.0.txt). The license body comes from `META-INF/androidx/camera/camera-core/LICENSE.txt` in the authenticated `androidx.camera:camera-core:1.7.0` AAR; the shared text also includes the standard generic Apache appendix used by several components.
- Attribution: **The Android Open Source Project**. Source-file copyright years vary by artifact and file; the embedded Apache text does not provide one project-wide copyright line.
- Exact artifact POMs and versions are linked row-by-row in [../../INDEX.md](../../INDEX.md). Google Maven source pattern:
  `https://dl.google.com/dl/android/maven2/{group/path}/{artifact}/{version}/{artifact}-{version}.pom`

## Media3 1.11.2

Media3 artifacts in the index are Apache-2.0/AOSP. No Media3 FFmpeg extension is present in the release runtime graph. The cached artifact scan found no Media3 native library, font, or raw asset. `OfflineLicenseHelper` is a class name, not an embedded license file.

## Native graphics-path 1.1.0

`androidx.graphics:graphics-path:1.1.0` bundles `libandroidx.graphics.path.so` for arm64-v8a, armeabi-v7a, x86, and x86_64. It remains Apache-2.0/AOSP. The inspected dynamic dependencies (ELF `DT_NEEDED`) are Android system libraries; no additional third-party native library was identified. This is not a definitive final native-link SBOM.

See [../../UNRESOLVED.md](../../UNRESOLVED.md) for native-link and post-R8 limitations.
