# Unresolved provenance and native-link limitations

These items could not be fully resolved from the release runtime artifacts. Each one is also recorded in the linked component notice.

Provenance-only files (lock files, Cargo manifest copies, POM copies, verification logs, and font metadata) were removed from this bundle because no license requires them to ship. Only the evidence needed for an open item below was kept.

## Native link and post-R8 closure

- No definitive post-R8 or final native-link SBOM exists for the release runtime. The notices cover the release runtime dependency graph and the artifacts inspected from the cached AARs.
- `androidx.graphics:graphics-path:1.1.0` bundles `libandroidx.graphics.path.so`. Its inspected ELF dynamic dependencies are Android system libraries; no other third-party native library was identified. See [androidx notice](components/androidx/NOTICE.md).
- RaTeX native crate mappings are in [ratex/native/NOTICE.md](ratex/native/NOTICE.md). Crate `cesu8-1.1.0` publishes no license file; its manifest declaration and license links are preserved in [its notice](ratex/native/crates/cesu8-1.1.0/NOTICE.txt).
- Rust sysroot component mappings are in [rust-sysroot/NOTICE.md](rust-sysroot/NOTICE.md).

## libyuv revision

- The libyuv revision bundled in CameraX is not identified. Stripped binaries do not reveal it. See [camera-libyuv notice](components/camera-libyuv/NOTICE.md).

## JetBrains Markdown snapshots

- The exact WHATWG `entities.json` snapshot is not recorded. See [jetbrains-markdown notice](components/jetbrains-markdown/NOTICE.md).
- The cmark commit comment does not pin the full parser implementation or the markdown-it snapshot. See [jetbrains-markdown notice](components/jetbrains-markdown/NOTICE.md).

## Markdown renderer snapshot and copyright years

- The exact ported snapshot is not pinned. The renderer LICENSE says 2022 Mike Penz, while its README says 2023 in the Fork License and 2026 in the License section. MarkdownComposer is credited to Erik Hellman in 2020 in the README and 2021 in the LICENSE. Extended-spans says 2019 Saket Narayan in its LICENSE and 2022 in its README. All statements are preserved in the [markdown-renderer notice](components/markdown-renderer/NOTICE.md) rather than choosing one.

## JSR305 license conflict

- The `jsr305:3.0.2` POM declares Apache-2.0, but four concurrent annotation files carry CC BY 2.5 headers. Both sets of terms are preserved in [components/jsr305/](components/jsr305/). Resolving this requires a decision on which terms govern the redistributed annotation files.
