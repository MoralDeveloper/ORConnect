# Unresolved provenance and native-link limitations

These items could not be fully resolved from the release runtime artifacts. Each one is also recorded in the linked component notice.

Provenance-only files (lock files, Cargo manifest copies, POM copies, verification logs, and font metadata) were removed from this bundle because no license requires them to ship. Only the evidence needed for an open item below was kept.

## Native link and post-R8 closure

- No definitive post-R8 or final native-link SBOM exists for the release runtime. The notices cover the release runtime dependency graph and the artifacts inspected from the cached AARs.
- `androidx.graphics:graphics-path:1.1.0` bundles `libandroidx.graphics.path.so`. Its inspected ELF dynamic dependencies are Android system libraries; no other third-party native library was identified. See [androidx notice](components/androidx/NOTICE.md).
- RaTeX native Cargo crate license texts are under [ratex/native/crates/](ratex/native/crates/). Crate `cesu8-1.1.0` publishes no license file; its notice is in [its directory](ratex/native/crates/cesu8-1.1.0/).
- Rust sysroot crate license texts are under [rust-sysroot/](rust-sysroot/).

## libyuv revision

- The libyuv revision bundled in CameraX is not identified. Stripped binaries do not reveal it. See [camera-libyuv notice](components/camera-libyuv/NOTICE.md).

## JetBrains Markdown snapshots

- The exact WHATWG `entities.json` snapshot is not recorded. See [jetbrains-markdown notice](components/jetbrains-markdown/NOTICE.md).
- The cmark commit comment does not pin the full parser implementation or the markdown-it snapshot. See [jetbrains-markdown notice](components/jetbrains-markdown/NOTICE.md).

## Markdown renderer snapshot and copyright years

- The exact ported snapshot is not pinned. The upstream README and LICENSE appendix give different copyright years; both are preserved rather than choosing one. See [markdown-renderer notice](components/markdown-renderer/NOTICE.md).

## JSR305 license conflict

- The `jsr305:3.0.2` POM declares Apache-2.0, but four concurrent annotation files carry CC BY 2.5 headers. Both sets of terms are preserved in [components/jsr305/](components/jsr305/). Resolving this requires a decision on which terms govern the redistributed annotation files.
