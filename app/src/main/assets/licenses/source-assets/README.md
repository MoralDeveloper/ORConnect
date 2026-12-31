# Source-asset third-party notices

This bundle covers the tracked source assets audited at repository HEAD `52e0d5951c76107fa286e804eb4b9da5696c3513` (tree `d9c073752a1b522e3a783355c70a2fe333384a1f`). Project code is licensed under GPL-3.0 at the repository root (`LICENSE`); this bundle covers only third-party and source-asset notices. Runtime dependency notices are a separate scope under [`../runtime/`](../runtime/).

| Component | Version and source | Local source assets | License | Notices |
|---|---|---|---|---|
| Google Sans Flex | **v5.000**, source commit `cedf1e9cef08ddf33d711dd259601ea3017b7cd4`; [Google Fonts](https://github.com/google/fonts/tree/main/ofl/googlesansflex) and [official v5.000 release](https://github.com/googlefonts/googlesans-flex/releases/download/v5.000/GoogleSansFlex-v5.000.zip) | `app/src/main/res/font/google_sans_flex.ttf`; source and APK | SIL Open Font License 1.1 | [`google-sans-flex/NOTICE.md`](google-sans-flex/NOTICE.md), exact OFL texts, metadata, embedded notice, and trademarks |
| Material Symbols-derived vectors | No numeric release version; verified against [upstream snapshot `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7) and official variable fonts | 47 vectors under `app/src/main/res/drawable/`; source and APK | Apache License 2.0 | [`material-symbols/NOTICE.md`](material-symbols/NOTICE.md) and [`LICENSE`](material-symbols/LICENSE), including the complete provenance/modification list |
| Android backup/data-extraction samples | Unversioned Android sample templates; [Auto Backup](https://developer.android.com/guide/topics/data/autobackup), [Android 12 backup/restore](https://developer.android.com/about/versions/12/backup-restore), and [content license](https://developer.android.com/license) | `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml`; source and compiled APK resources | Apache License 2.0 | [`android-backup-templates/NOTICE.md`](android-backup-templates/NOTICE.md), exact license text, and verbatim upstream terms excerpt |

## Confirmed original work outside this third-party bundle

The user has confirmed original authorship and redistribution rights for `ic_folder.xml`, `ic_image.xml`, `ic_play_arrow.xml`, `ic_push_pin_filled.xml`, `ic_stop.xml`, and all launcher/splash artwork. They are excluded from these third-party notices. No third-party copyright holder or license is asserted for them.

## Rendered screenshots

Screenshot outputs and other documents created using Google Sans Flex need no independent font license under OFL 1.1 section 5. No separate screenshot font license is added here. Any reproduced Material Symbols artwork remains covered by the Material Symbols notices above.

## Attribution integrity

The Google Sans Flex embedded copyright, Google Fonts OFL attribution, Google Fonts metadata, and source-project OFL attribution are intentionally preserved as distinct upstream statements. See [`google-sans-flex/NOTICE.md`](google-sans-flex/NOTICE.md); they have not been normalized or replaced with an invented copyright holder.
