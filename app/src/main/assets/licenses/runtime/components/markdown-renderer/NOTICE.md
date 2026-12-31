# Multiplatform Markdown Renderer 0.46.0 notices

Covers `multiplatform-markdown-renderer-android`, `multiplatform-markdown-renderer-m3-android` (**direct**), and `multiplatform-markdown-renderer-code-android` (**direct**). Metadata roots are excluded.

## Mike Penz / renderer

- License: **Apache-2.0**; full upstream [LICENSE.txt](LICENSE.txt).
- Exact tagged [README.md](README.md) is preserved because its notices differ by section:
  - Fork License says `Mike Penz, 2023` for the renderer and `Erik Hellman, 2020` for MarkdownComposer portions.
  - Its License section says `Copyright 2026 Mike Penz`.
- Both statements are retained; neither year is silently substituted for the other.
- Tag: https://github.com/mikepenz/multiplatform-markdown-renderer/tree/v0.46.0

## MarkdownComposer portions

- The renderer README declares **MIT** for Erik Hellman's MarkdownComposer portions, with year 2020.
- Upstream [MarkdownComposer-LICENSE.txt](MarkdownComposer-LICENSE.txt) says `Copyright (c) 2021 Erik Hellman`.
- Upstream file: https://raw.githubusercontent.com/ErikHellman/MarkdownComposer/master/LICENSE.txt
- The precise ported snapshot and the 2020/2021 discrepancy remain explicit in [../../UNRESOLVED.md](../../UNRESOLVED.md).

## extended-spans portions

- The renderer credits Saket Narayan's extended-spans port; the code notice is included conservatively even though the feature is optional at runtime.
- Upstream license: **Apache-2.0**, [extended-spans-LICENSE.txt](extended-spans-LICENSE.txt).
- Upstream attribution/README: [extended-spans-README.md](extended-spans-README.md), which says `Copyright 2022 Saket Narayan.`
- The upstream README and LICENSE appendix have different copyright years; both files are preserved rather than choosing one. See [../../UNRESOLVED.md](../../UNRESOLVED.md).
- Sources: https://github.com/saket/extended-spans/tree/trunk

No dual-license branch is discarded; all supplied upstream texts are kept.
