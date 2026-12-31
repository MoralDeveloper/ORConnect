# CameraX core 1.7.0 and libyuv notices

Component: `androidx.camera:camera-core:1.7.0` (**direct**).

## CameraX

- License: **Apache-2.0**, attribution **The Android Open Source Project**.
- Full Apache text: [../../licenses/Apache-2.0.txt](../../licenses/Apache-2.0.txt).
- POM: https://dl.google.com/dl/android/maven2/androidx/camera/camera-core/1.7.0/camera-core-1.7.0.pom
- The POM declares both `The Apache Software License, Version 2.0` and `The BSD License`.

## libyuv

The CameraX native image-processing component carries a conservative libyuv notice set:

- Attribution: **Copyright 2011 The LibYuv Project Authors. All rights reserved.**
- BSD-3-Clause text: [LICENSE.txt](LICENSE.txt).
- Additional patent grant: [PATENTS](PATENTS). Keep it with the BSD text.
- Upstream files used:
  - https://chromium.googlesource.com/libyuv/libyuv/+/refs/heads/main/LICENSE
  - https://chromium.googlesource.com/libyuv/libyuv/+/refs/heads/main/PATENTS

The stripped binaries do not identify the libyuv source revision; the empty string-search sections are not evidence that libyuv is absent. The precise revision and final link closure remain in [../../UNRESOLVED.md](../../UNRESOLVED.md).
