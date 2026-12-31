# Material Symbols-derived Android vectors

## Component, version, and license

- Local directory: `app/src/main/res/drawable/`
- Covered files: **47 verified Material Symbols-derived vectors** listed below
- Distribution: tracked source files and packaged APK resources
- License: **Apache License, Version 2.0**; the exact upstream [`LICENSE`](LICENSE) is included.
- Upstream project: https://github.com/google/material-design-icons
- Version: Material Symbols uses a rolling repository rather than a numeric release version for these assets. Geometry was verified against [`master` snapshot `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7) (last upstream commit 2026-10-23). Historical comparison also used commit `6d7ca43bd6e6668531a00fcaca06d921b63dd716` for time-specific artwork.
- Google's licensing statement: https://developers.google.com/fonts/docs/material_symbols#licensing — “Material Symbols are available under the Apache License Version 2.0”.
- Apache license text: https://www.apache.org/licenses/LICENSE-2.0
- Official static Android XML and variable fonts: https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/android and https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/variablefont

At the pinned snapshot, each symbol's source directory is:

```text
https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/android/<symbol>/
```

Static Android XML follows this upstream pattern:

```text
symbols/android/<symbol>/materialsymbols<rounded|outlined|sharp>/<symbol>[_fill1]_24px.xml
```

Where multiple styles or fill states have identical `pathData`, the geometry match is not unique; no variant is inferred merely from a local filename. The official variable-font directory contains Rounded, Outlined, and Sharp fonts with `FILL`, `GRAD`, `opsz`, and `wght` axes.

## Prominent modification notice — Apache 2.0 section 4(b)

The downstream project modified these upstream works by renaming the local resources, adapting Android vector XML attributes (including tint/fill attributes where present), and rewriting or cleaning path data in the cases identified below. `ic_close.xml` and `ic_photo_camera.xml` are local Android XML exports of verified weight-500 variable-font geometry. An “exact `pathData` match” below describes geometry, not a byte-identical complete XML file.

Each covered vector now carries a per-file derivation and modification header. This file is the bundle-level provenance record and does not assert any new copyright holder. Apache 2.0 section 3's patent grant, section 4's redistribution conditions, and section 6's trademark limitation are reproduced in [`LICENSE`](LICENSE).

## Exact current static `pathData` matches — 35

All local files below are in `app/src/main/res/drawable/`. Each has exact static upstream `pathData`, with local XML/resource adaptation as described above.

| Local vector | Upstream Material Symbols symbol |
|---|---|
| `ic_add.xml` | `add` |
| `ic_alert_caution.xml` | `report` |
| `ic_alert_important.xml` | `campaign` |
| `ic_alert_note.xml` | `info` |
| `ic_alert_tip.xml` | `lightbulb` |
| `ic_alert_warning.xml` | `warning` |
| `ic_arrow_back.xml` | `arrow_back` |
| `ic_arrow_upward.xml` | `arrow_upward` |
| `ic_audio_file.xml` | `audio_file` |
| `ic_cached.xml` | `cached` |
| `ic_check.xml` | `check` — Sharp match identified by the audit; identical path data also occurs in other tested variants |
| `ic_chevron_left.xml` | `chevron_left` |
| `ic_chevron_right.xml` | `chevron_right` |
| `ic_content_copy.xml` | `content_copy` |
| `ic_delete.xml` | `delete` |
| `ic_description.xml` | `description` |
| `ic_edit.xml` | `edit` |
| `ic_edit_square.xml` | `edit_square` |
| `ic_expand_more.xml` | `expand_more` |
| `ic_flash_off.xml` | `flash_off` |
| `ic_flash_on.xml` | `flash_on` |
| `ic_language.xml` | `language` |
| `ic_link.xml` | `link` |
| `ic_menu.xml` | `menu` |
| `ic_mic.xml` | `mic`, `fill1` |
| `ic_more_horiz.xml` | `more_horiz` |
| `ic_psychology.xml` | `psychology` |
| `ic_push_pin.xml` | `push_pin` |
| `ic_search.xml` | `search` |
| `ic_settings.xml` | `settings`, `fill1` |
| `ic_shield_lock.xml` | `shield_lock` |
| `ic_star_fill.xml` | `star`, `fill1` |
| `ic_stream.xml` | `stream` |
| `ic_tune.xml` | `tune` |
| `ic_visibility.xml` | `visibility` |

## Same drawing geometry after command/non-drawing-artifact normalization — 10

These files retain the verified upstream drawing geometry. Local path syntax was normalized and/or non-drawing artifacts such as empty subpaths, repeated zero-length commands, and equivalent `H`/`V` versus `L` forms were removed or rewritten. Local XML/resource adaptation also applies.

| Local vector | Upstream Material Symbols symbol |
|---|---|
| `ic_clock.xml` | `schedule` — Rounded; relative-command rewrite with a non-drawing subpath removed |
| `ic_cloud.xml` | `cloud` |
| `ic_download.xml` | `download` |
| `ic_pause.xml` | `pause` |
| `ic_share.xml` | `share` |
| `ic_star.xml` | `star` |
| `ic_terminal.xml` | `terminal` — relative-command rewrite with empty subpaths removed |
| `ic_terminal_2.xml` | `terminal_2` |
| `ic_visibility_off.xml` | `visibility_off` |
| `ic_voice_selection.xml` | `voice_selection` |

## Official variable-font geometry matches at weight 500 — 2

| Local vector | Upstream Material Symbols symbol | Verified provenance/modification |
|---|---|---|
| `ic_close.xml` | `close` | Official variable-font geometry at `wght=500`, exported/adapted as local Android XML |
| `ic_photo_camera.xml` | `photo_camera` | Official variable-font geometry at `wght=500`, exported/adapted as local Android XML |

Total: **35 + 10 + 2 = 47 covered vectors**. The user-confirmed original vectors and launcher/splash artwork are outside this third-party component.
