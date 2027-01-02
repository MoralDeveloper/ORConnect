# Release runtime notice index

Scope: code-bearing artifacts from the fresh `releaseRuntimeClasspath` report. **D** marks a direct app dependency after selection of its Android/JVM variant; **T** marks transitive. BOMs, metadata-only KMP roots, dependency-only bridges, empty artifacts, and test/build-only dependencies are excluded.

- Report SHA-256: `4dcbd2d91a479b7f4c187baaf31e50d69dc94c04be6772db9ba8ec3d03677951`
- Report coordinates: 214
- Code-bearing coordinates indexed below: 136
- Direct selected artifacts: 28
- Excluded graph-only coordinates: 78
- Unresolved provenance and native-link limitations: [UNRESOLVED.md](UNRESOLVED.md)

Common license texts are in [licenses/](licenses/). Component notices keep attribution and special terms beside the relevant upstream files. Cargo crate directories preserve the offered license texts.

## AndroidX

License/notice: Apache-2.0; The Android Open Source Project. See the component notice for Media3/native/asset scope.

Component files: [components/androidx/](components/androidx/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `androidx.activity:activity:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/activity/activity/1.13.1/activity-1.13.1.pom) |
| `androidx.activity:activity-compose:1.13.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/activity/activity-compose/1.13.1/activity-compose-1.13.1.pom) |
| `androidx.activity:activity-ktx:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/activity/activity-ktx/1.13.1/activity-ktx-1.13.1.pom) |
| `androidx.annotation:annotation-experimental:1.5.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-experimental/1.5.1/annotation-experimental-1.5.1.pom) |
| `androidx.annotation:annotation-jvm:1.11.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-jvm/1.11.0/annotation-jvm-1.11.0.pom) |
| `androidx.appcompat:appcompat-resources:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/appcompat/appcompat-resources/1.7.0/appcompat-resources-1.7.0.pom) |
| `androidx.arch.core:core-common:2.2.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/arch/core/core-common/2.2.0/core-common-2.2.0.pom) |
| `androidx.arch.core:core-runtime:2.2.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/arch/core/core-runtime/2.2.0/core-runtime-2.2.0.pom) |
| `androidx.autofill:autofill:1.0.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/autofill/autofill/1.0.0/autofill-1.0.0.pom) |
| `androidx.camera:camera-camera2:1.7.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/camera-camera2/1.7.0/camera-camera2-1.7.0.pom) |
| `androidx.camera:camera-camera2-pipe:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/camera-camera2-pipe/1.7.0/camera-camera2-pipe-1.7.0.pom) |
| `androidx.camera:camera-common:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/camera-common/1.7.0/camera-common-1.7.0.pom) |
| `androidx.camera:camera-compose:1.7.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/camera-compose/1.7.0/camera-compose-1.7.0.pom) |
| `androidx.camera:camera-lifecycle:1.7.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/camera-lifecycle/1.7.0/camera-lifecycle-1.7.0.pom) |
| `androidx.camera.featurecombinationquery:featurecombinationquery:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/featurecombinationquery/featurecombinationquery/1.7.0/featurecombinationquery-1.7.0.pom) |
| `androidx.camera.viewfinder:viewfinder-compose:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/viewfinder/viewfinder-compose/1.7.0/viewfinder-compose-1.7.0.pom) |
| `androidx.camera.viewfinder:viewfinder-core:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/viewfinder/viewfinder-core/1.7.0/viewfinder-core-1.7.0.pom) |
| `androidx.collection:collection-jvm:1.6.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/collection/collection-jvm/1.6.0/collection-jvm-1.6.0.pom) |
| `androidx.collection:collection-ktx:1.6.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/collection/collection-ktx/1.6.0/collection-ktx-1.6.0.pom) |
| `androidx.compose.animation:animation-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/animation/animation-android/1.13.1/animation-android-1.13.1.pom) |
| `androidx.compose.animation:animation-core-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/animation/animation-core-android/1.13.1/animation-core-android-1.13.1.pom) |
| `androidx.compose.foundation:foundation-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/foundation/foundation-android/1.13.1/foundation-android-1.13.1.pom) |
| `androidx.compose.foundation:foundation-layout-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/foundation/foundation-layout-android/1.13.1/foundation-layout-android-1.13.1.pom) |
| `androidx.compose.material:material-ripple-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/material/material-ripple-android/1.13.1/material-ripple-android-1.13.1.pom) |
| `androidx.compose.material3:material3-android:1.5.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/material3/material3-android/1.5.0/material3-android-1.5.0.pom) |
| `androidx.compose.material3:material3-ripple-android:1.5.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/material3/material3-ripple-android/1.5.0/material3-ripple-android-1.5.0.pom) |
| `androidx.compose.material3.adaptive:adaptive-android:1.3.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/material3/adaptive/adaptive-android/1.3.0/adaptive-android-1.3.0.pom) |
| `androidx.compose.runtime:runtime-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-android/1.13.1/runtime-android-1.13.1.pom) |
| `androidx.compose.runtime:runtime-annotation-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-annotation-android/1.13.1/runtime-annotation-android-1.13.1.pom) |
| `androidx.compose.runtime:runtime-retain-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-retain-android/1.13.1/runtime-retain-android-1.13.1.pom) |
| `androidx.compose.runtime:runtime-saveable-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/runtime/runtime-saveable-android/1.13.1/runtime-saveable-android-1.13.1.pom) |
| `androidx.compose.ui:ui-android:1.13.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-android/1.13.1/ui-android-1.13.1.pom) |
| `androidx.compose.ui:ui-geometry-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-geometry-android/1.13.1/ui-geometry-android-1.13.1.pom) |
| `androidx.compose.ui:ui-graphics-android:1.13.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-graphics-android/1.13.1/ui-graphics-android-1.13.1.pom) |
| `androidx.compose.ui:ui-text-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-text-android/1.13.1/ui-text-android-1.13.1.pom) |
| `androidx.compose.ui:ui-tooling-preview-android:1.13.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-tooling-preview-android/1.13.1/ui-tooling-preview-android-1.13.1.pom) |
| `androidx.compose.ui:ui-unit-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-unit-android/1.13.1/ui-unit-android-1.13.1.pom) |
| `androidx.compose.ui:ui-util-android:1.13.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-util-android/1.13.1/ui-util-android-1.13.1.pom) |
| `androidx.concurrent:concurrent-futures:1.1.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/concurrent/concurrent-futures/1.1.0/concurrent-futures-1.1.0.pom) |
| `androidx.concurrent:concurrent-futures-ktx:1.1.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/concurrent/concurrent-futures-ktx/1.1.0/concurrent-futures-ktx-1.1.0.pom) |
| `androidx.core:core:1.20.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/core/core/1.20.0/core-1.20.0.pom) |
| `androidx.core:core-backported-fixes:1.0.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/core/core-backported-fixes/1.0.0/core-backported-fixes-1.0.0.pom) |
| `androidx.core:core-ktx:1.20.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/core/core-ktx/1.20.0/core-ktx-1.20.0.pom) |
| `androidx.core:core-splashscreen:1.2.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/core/core-splashscreen/1.2.0/core-splashscreen-1.2.0.pom) |
| `androidx.core:core-viewtree:1.0.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/core/core-viewtree/1.0.0/core-viewtree-1.0.0.pom) |
| `androidx.customview:customview-poolingcontainer:1.0.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/customview/customview-poolingcontainer/1.0.0/customview-poolingcontainer-1.0.0.pom) |
| `androidx.emoji2:emoji2:1.7.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/emoji2/emoji2/1.7.0/emoji2-1.7.0.pom) |
| `androidx.exifinterface:exifinterface:1.4.2` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/exifinterface/exifinterface/1.4.2/exifinterface-1.4.2.pom) |
| `androidx.graphics:graphics-path:1.1.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/graphics/graphics-path/1.1.0/graphics-path-1.1.0.pom) |
| `androidx.graphics:graphics-shapes-android:1.0.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/graphics/graphics-shapes-android/1.0.1/graphics-shapes-android-1.0.1.pom) |
| `androidx.interpolator:interpolator:1.0.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/interpolator/interpolator/1.0.0/interpolator-1.0.0.pom) |
| `androidx.lifecycle:lifecycle-common-java8:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-common-java8/2.11.1/lifecycle-common-java8-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-common-jvm:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-common-jvm/2.11.1/lifecycle-common-jvm-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-livedata:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-livedata/2.11.1/lifecycle-livedata-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-livedata-core:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-livedata-core/2.11.1/lifecycle-livedata-core-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-livedata-core-ktx:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-livedata-core-ktx/2.11.1/lifecycle-livedata-core-ktx-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-process:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-process/2.11.1/lifecycle-process-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-runtime-android:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-android/2.11.1/lifecycle-runtime-android-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-runtime-compose-android:2.11.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-compose-android/2.11.1/lifecycle-runtime-compose-android-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-runtime-ktx-android:2.11.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-ktx-android/2.11.1/lifecycle-runtime-ktx-android-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-android:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-android/2.11.1/lifecycle-viewmodel-android-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-compose-android:2.11.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-compose-android/2.11.1/lifecycle-viewmodel-compose-android-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-ktx/2.11.1/lifecycle-viewmodel-ktx-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-navigation3-android:2.11.1` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-navigation3-android/2.11.1/lifecycle-viewmodel-navigation3-android-2.11.1.pom) |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate-android:2.11.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-viewmodel-savedstate-android/2.11.1/lifecycle-viewmodel-savedstate-android-2.11.1.pom) |
| `androidx.media3:media3-common:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-common/1.11.2/media3-common-1.11.2.pom) |
| `androidx.media3:media3-common-ktx:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-common-ktx/1.11.2/media3-common-ktx-1.11.2.pom) |
| `androidx.media3:media3-container:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-container/1.11.2/media3-container-1.11.2.pom) |
| `androidx.media3:media3-database:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-database/1.11.2/media3-database-1.11.2.pom) |
| `androidx.media3:media3-datasource:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-datasource/1.11.2/media3-datasource-1.11.2.pom) |
| `androidx.media3:media3-decoder:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-decoder/1.11.2/media3-decoder-1.11.2.pom) |
| `androidx.media3:media3-exoplayer:1.11.2` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/1.11.2/media3-exoplayer-1.11.2.pom) |
| `androidx.media3:media3-extractor:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-extractor/1.11.2/media3-extractor-1.11.2.pom) |
| `androidx.media3:media3-ui-compose:1.11.2` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-ui-compose/1.11.2/media3-ui-compose-1.11.2.pom) |
| `androidx.media3:media3-ui-compose-material3:1.11.2` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-ui-compose-material3/1.11.2/media3-ui-compose-material3-1.11.2.pom) |
| `androidx.navigation3:navigation3-runtime-android:1.2.2` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/navigation3/navigation3-runtime-android/1.2.2/navigation3-runtime-android-1.2.2.pom) |
| `androidx.navigation3:navigation3-ui-android:1.2.2` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/navigation3/navigation3-ui-android/1.2.2/navigation3-ui-android-1.2.2.pom) |
| `androidx.navigationevent:navigationevent-android:1.1.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/navigationevent/navigationevent-android/1.1.1/navigationevent-android-1.1.1.pom) |
| `androidx.navigationevent:navigationevent-compose-android:1.1.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/navigationevent/navigationevent-compose-android/1.1.1/navigationevent-compose-android-1.1.1.pom) |
| `androidx.profileinstaller:profileinstaller:1.4.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/profileinstaller/profileinstaller/1.4.0/profileinstaller-1.4.0.pom) |
| `androidx.savedstate:savedstate-android:1.5.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/savedstate/savedstate-android/1.5.0/savedstate-android-1.5.0.pom) |
| `androidx.savedstate:savedstate-compose-android:1.5.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/savedstate/savedstate-compose-android/1.5.0/savedstate-compose-android-1.5.0.pom) |
| `androidx.savedstate:savedstate-ktx:1.5.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/savedstate/savedstate-ktx/1.5.0/savedstate-ktx-1.5.0.pom) |
| `androidx.startup:startup-runtime:1.2.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/startup/startup-runtime/1.2.0/startup-runtime-1.2.0.pom) |
| `androidx.tracing:tracing-android:1.3.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/tracing/tracing-android/1.3.0/tracing-android-1.3.0.pom) |
| `androidx.tracing:tracing-ktx:1.3.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/tracing/tracing-ktx/1.3.0/tracing-ktx-1.3.0.pom) |
| `androidx.vectordrawable:vectordrawable:1.1.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/vectordrawable/vectordrawable/1.1.0/vectordrawable-1.1.0.pom) |
| `androidx.vectordrawable:vectordrawable-animated:1.1.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/vectordrawable/vectordrawable-animated/1.1.0/vectordrawable-animated-1.1.0.pom) |
| `androidx.versionedparcelable:versionedparcelable:1.1.1` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/versionedparcelable/versionedparcelable/1.1.1/versionedparcelable-1.1.1.pom) |
| `androidx.window:window:1.5.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/window/window/1.5.0/window-1.5.0.pom) |
| `androidx.window:window-core-android:1.5.0` | T | [POM](https://dl.google.com/dl/android/maven2/androidx/window/window-core-android/1.5.0/window-core-android-1.5.0.pom) |

## CameraX core / libyuv

License/notice: Apache-2.0 for CameraX; BSD-3-Clause and PATENTS for bundled libyuv. Exact libyuv revision unresolved.

Component files: [components/camera-libyuv/](components/camera-libyuv/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `androidx.camera:camera-core:1.7.0` | D | [POM](https://dl.google.com/dl/android/maven2/androidx/camera/camera-core/1.7.0/camera-core-1.7.0.pom) |

## Compose Multiplatform

License/notice: Apache-2.0; upstream appendix `Copyright 2020-2021 JetBrains s.r.o. and and respective authors and developers.` (verbatim); `ui-backhandler-android:1.12.2` source header `Copyright 2025 The Android Open Source Project`.

Component files: [components/compose-multiplatform/](components/compose-multiplatform/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.jetbrains.compose.animation:animation-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/animation/animation-android/1.12.2/animation-android-1.12.2.pom) |
| `org.jetbrains.compose.animation:animation-core-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/animation/animation-core-android/1.12.2/animation-core-android-1.12.2.pom) |
| `org.jetbrains.compose.foundation:foundation-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/foundation/foundation-android/1.12.2/foundation-android-1.12.2.pom) |
| `org.jetbrains.compose.foundation:foundation-layout-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/foundation/foundation-layout-android/1.12.2/foundation-layout-android-1.12.2.pom) |
| `org.jetbrains.compose.runtime:runtime-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/runtime/runtime-android/1.12.2/runtime-android-1.12.2.pom) |
| `org.jetbrains.compose.runtime:runtime-saveable-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/runtime/runtime-saveable-android/1.12.2/runtime-saveable-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-android/1.12.2/ui-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-backhandler-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-backhandler-android/1.12.2/ui-backhandler-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-geometry-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-geometry-android/1.12.2/ui-geometry-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-graphics-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-graphics-android/1.12.2/ui-graphics-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-text-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-text-android/1.12.2/ui-text-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-unit-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-unit-android/1.12.2/ui-unit-android-1.12.2.pom) |
| `org.jetbrains.compose.ui:ui-util-android:1.12.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/compose/ui/ui-util-android/1.12.2/ui-util-android-1.12.2.pom) |

## Kotlin stdlib

License/notice: Apache-2.0 plus GWT/Guava Apache notices, ThreeTenBp BSD-3-Clause, and Boost BSL-1.0.

Component files: [components/kotlin-stdlib/](components/kotlin-stdlib/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.jetbrains.kotlin:kotlin-stdlib:2.5.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.5.0/kotlin-stdlib-2.5.0.pom) |

## kotlinx

License/notice: Apache-2.0; JetBrains s.r.o. and contributors.

Component files: [components/kotlinx/](components/kotlinx/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.jetbrains.kotlinx:atomicfu-jvm:0.28.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/atomicfu-jvm/0.28.0/atomicfu-jvm-0.28.0.pom) |
| `org.jetbrains.kotlinx:kotlinx-collections-immutable-jvm:0.5.2` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-collections-immutable-jvm/0.5.2/kotlinx-collections-immutable-jvm-0.5.2.pom) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.11.0/kotlinx-coroutines-android-1.11.0.pom) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.11.0/kotlinx-coroutines-core-jvm-1.11.0.pom) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.11.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-guava/1.11.0/kotlinx-coroutines-guava-1.11.0.pom) |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.13.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-core-jvm/1.13.0/kotlinx-serialization-core-jvm-1.13.0.pom) |
| `org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.13.0` | D | [POM](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-json-jvm/1.13.0/kotlinx-serialization-json-jvm-1.13.0.pom) |

## JetBrains annotations

License/notice: Apache-2.0; JetBrains s.r.o. and contributors.

Component files: [components/jetbrains-annotations/](components/jetbrains-annotations/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.jetbrains:annotations:23.0.0` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/annotations/23.0.0/annotations-23.0.0.pom) |

## JetBrains Markdown

License/notice: Apache-2.0 plus WHATWG BSD-3-Clause data notice and cmark/markdown-it provenance notices; snapshots unresolved.

Component files: [components/jetbrains-markdown/](components/jetbrains-markdown/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.jetbrains:markdown-jvm:0.7.17` | T | [POM](https://repo1.maven.org/maven2/org/jetbrains/markdown-jvm/0.7.17/markdown-jvm-0.7.17.pom) |

## MicroPenz Markdown Renderer

License/notice: Apache-2.0; MIT MarkdownComposer portions; Apache-2.0 extended-spans provenance.

Component files: [components/markdown-renderer/](components/markdown-renderer/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.mikepenz:multiplatform-markdown-renderer-android:0.46.0` | T | [POM](https://repo1.maven.org/maven2/com/mikepenz/multiplatform-markdown-renderer-android/0.46.0/multiplatform-markdown-renderer-android-0.46.0.pom) |
| `com.mikepenz:multiplatform-markdown-renderer-code-android:0.46.0` | D | [POM](https://repo1.maven.org/maven2/com/mikepenz/multiplatform-markdown-renderer-code-android/0.46.0/multiplatform-markdown-renderer-code-android-0.46.0.pom) |
| `com.mikepenz:multiplatform-markdown-renderer-m3-android:0.46.0` | D | [POM](https://repo1.maven.org/maven2/com/mikepenz/multiplatform-markdown-renderer-m3-android/0.46.0/multiplatform-markdown-renderer-m3-android-0.46.0.pom) |

## Highlights

License/notice: Apache-2.0; `Copyright 2023-2024 Tomasz Kądziołka.` Full text: [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `dev.snipme:highlights-jvm:1.1.0` | T | [POM](https://repo1.maven.org/maven2/dev/snipme/highlights-jvm/1.1.0/highlights-jvm-1.1.0.pom) |

## Vico

License/notice: Apache-2.0; `Copyright 2026 by Patryk Goworowski and Patrick Michalik.` Full text: [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).

Component files: [components/vico/source-header.txt](components/vico/source-header.txt)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.patrykandpatrick.vico:compose-android:3.4.0` | T | [POM](https://repo1.maven.org/maven2/com/patrykandpatrick/vico/compose-android/3.4.0/compose-android-3.4.0.pom) |
| `com.patrykandpatrick.vico:compose-m3-android:3.4.0` | D | [POM](https://repo1.maven.org/maven2/com/patrykandpatrick/vico/compose-m3-android/3.4.0/compose-m3-android-3.4.0.pom) |

## Keval

License/notice: MIT; `Copyright (c) 2021-now Jimmy "notKamui" TEILLARD`.

Component files: [components/keval/](components/keval/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.notkamui.libs:keval-jvm:2.1.0` | D | [POM](https://repo1.maven.org/maven2/com/notkamui/libs/keval-jvm/2.1.0/keval-jvm-2.1.0.pom) |

## OkHttp

License/notice: [Apache-2.0](licenses/Apache-2.0.txt) plus MPL-2.0 Public Suffix List data and source headers.

Component files: [components/okhttp/](components/okhttp/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.squareup.okhttp3:okhttp-android:5.5.1` | D | [POM](https://repo1.maven.org/maven2/com/squareup/okhttp3/okhttp-android/5.5.1/okhttp-android-5.5.1.pom) |

## Okio

License/notice: [Apache-2.0](licenses/Apache-2.0.txt); `Copyright 2013 Square, Inc.` plus later Square/Okio Authors and ASF source headers.

Component files: [components/okio/](components/okio/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.squareup.okio:okio-jvm:3.18.1` | T | [POM](https://repo1.maven.org/maven2/com/squareup/okio/okio-jvm/3.18.1/okio-jvm-3.18.1.pom) |

## Guava / Failureaccess

License/notice: [Apache-2.0](licenses/Apache-2.0.txt) plus MPL-2.0 PSL data, Google attribution, and public-domain dedications.

Component files: [components/guava/](components/guava/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.google.guava:failureaccess:1.0.2` | T | [POM](https://repo1.maven.org/maven2/com/google/guava/failureaccess/1.0.2/failureaccess-1.0.2.pom) |
| `com.google.guava:guava:33.3.1-android` | T | [POM](https://repo1.maven.org/maven2/com/google/guava/guava/33.3.1-android/guava-33.3.1-android.pom) |

## Google Java libraries

License/notice: Apache-2.0; exact per-artifact source attributions in the component notice.

Component files: [components/google-java/](components/google-java/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.google.auto.value:auto-value-annotations:1.6.3` | T | [POM](https://repo1.maven.org/maven2/com/google/auto/value/auto-value-annotations/1.6.3/auto-value-annotations-1.6.3.pom) |
| `com.google.dagger:dagger:2.59` | T | [POM](https://repo1.maven.org/maven2/com/google/dagger/dagger/2.59/dagger-2.59.pom) |
| `com.google.errorprone:error_prone_annotations:2.28.0` | T | [POM](https://repo1.maven.org/maven2/com/google/errorprone/error_prone_annotations/2.28.0/error_prone_annotations-2.28.0.pom) |
| `com.google.j2objc:j2objc-annotations:3.0.0` | T | [POM](https://repo1.maven.org/maven2/com/google/j2objc/j2objc-annotations/3.0.0/j2objc-annotations-3.0.0.pom) |

## Jakarta Inject

License/notice: [Apache-2.0](licenses/Apache-2.0.txt) and verbatim Eclipse Foundation NOTICE.md.

Component files: [components/jakarta-inject/](components/jakarta-inject/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `jakarta.inject:jakarta.inject-api:2.0.1` | T | [POM](https://repo1.maven.org/maven2/jakarta/inject/jakarta.inject-api/2.0.1/jakarta.inject-api-2.0.1.pom) |

## Javax Inject

License/notice: Apache-2.0 from exact source header; `Copyright (C) 2009 The JSR-330 Expert Group`. Full text: [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt); POM has no license block.

Component files: [components/javax-inject/source-header.txt](components/javax-inject/source-header.txt)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `javax.inject:javax.inject:1` | T | [POM](https://repo1.maven.org/maven2/javax/inject/javax.inject/1/javax.inject-1.pom) |

## Checker Qual

License/notice: MIT; The Checker Framework creators.

Component files: [components/checker-qual/](components/checker-qual/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.checkerframework:checker-qual:3.43.0` | T | [POM](https://repo1.maven.org/maven2/org/checkerframework/checker-qual/3.43.0/checker-qual-3.43.0.pom) |

## JSpecify

License/notice: [Apache-2.0](licenses/Apache-2.0.txt); `Copyright 2018-2020 The JSpecify Authors.` and `Copyright 2022 The JSpecify Authors.`

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `org.jspecify:jspecify:1.0.0` | T | [POM](https://repo1.maven.org/maven2/org/jspecify/jspecify/1.0.0/jspecify-1.0.0.pom) |

## JSR305

License/notice: **UNRESOLVED CONFLICT**: the POM declares Apache-2.0, but `GuardedBy.java`, `Immutable.java`, `NotThreadSafe.java`, and `ThreadSafe.java` carry `Copyright (c) 2005 Brian Goetz` CC BY 2.5 headers. Both sets of terms are preserved.

Component files: [concurrent-annotations-headers.txt](components/jsr305/concurrent-annotations-headers.txt), [CC-BY-2.5.txt](components/jsr305/CC-BY-2.5.txt), and [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `com.google.code.findbugs:jsr305:3.0.2` | T | [POM](https://repo1.maven.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom) |

## RaTeX

License/notice: MIT; KaTeX MIT and font OFL-1.1; mhchem Apache-2.0; native Cargo/sysroot subindexes.

Component files: [components/ratex/](components/ratex/)

| Coordinate | Scope | Exact-version source |
|---|---|---|
| `io.github.erweixin:ratex-android:0.1.16` | D | [POM](https://repo1.maven.org/maven2/io/github/erweixin/ratex-android/0.1.16/ratex-android-0.1.16.pom) |

## App-bundled font

| Asset | Scope | License/notice | Exact source |
|---|---|---|---|
| `app/src/main/res/font/google_sans_flex.ttf` (Google Sans Flex 5.000) | App asset | OFL-1.1; see [components/google-sans-flex/](components/google-sans-flex/) | [ Precise Google Fonts commit ](https://github.com/google/fonts/tree/bd8f81ddb5c74d5c8897b36ad88b440266245103/ofl/googlesansflex) |

## Native subindexes

- [RaTeX native Cargo crate notices](ratex/native/NOTICE.md)
- [Rust sysroot component notices](rust-sysroot/NOTICE.md)
- [MPL source artifacts and hashes](mpl-sources/)

This is a release-runtime notice bundle, not a definitive post-R8 or final native-link SBOM.
