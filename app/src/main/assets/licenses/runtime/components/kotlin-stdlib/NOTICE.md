# Kotlin stdlib 2.5.0 notices

Component: `org.jetbrains.kotlin:kotlin-stdlib:2.5.0` (**transitive**).

Exact sources:

- POM: https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.5.0/kotlin-stdlib-2.5.0.pom
- Sources: https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.5.0/kotlin-stdlib-2.5.0-sources.jar
- Upstream license index: https://raw.githubusercontent.com/JetBrains/kotlin/v2.5.0/license/README.md

## Kotlin and third-party runtime code

Kotlin code is **Apache-2.0**, with JetBrains s.r.o./Kotlin Programming Language contributor headers. The full upstream file is [LICENSE.txt](LICENSE.txt); a common copy is [../../licenses/Apache-2.0.txt](../../licenses/Apache-2.0.txt).

The following runtime-relevant third-party notices travel with it:

| Portion | License and attribution | Preserved files |
|---|---|---|
| GWT `AbstractList` / `AbstractMap` | Apache-2.0; runtime source headers say `Copyright 2007 Google Inc.`; Kotlin's index says 2007-08 | [gwt_LICENSE.txt](gwt_LICENSE.txt), [../../licenses/Apache-2.0.txt](../../licenses/Apache-2.0.txt), [third-party-source-headers.txt](third-party-source-headers.txt) |
| ThreeTenBp `Instant` portion | **BSD-3-Clause**; `Copyright (c) 2007-present, Stephen Colebourne & Michael Nascimento Santos.` | [threetenbp_license.txt](threetenbp_license.txt), [third-party-source-headers.txt](third-party-source-headers.txt) |
| Guava `UnsignedLongs` portion | Apache-2.0; `Copyright 2011 The Guava Authors` | [guava_license.txt](guava_license.txt), [third-party-source-headers.txt](third-party-source-headers.txt) |
| Boost special math functions | **Boost Software License 1.0**; `Copyright Eric Ford & Hubert Holin 2001.` | [boost_LICENSE.txt](boost_LICENSE.txt), [third-party-source-headers.txt](third-party-source-headers.txt) |

[runtime-license-index-excerpt.txt](runtime-license-index-excerpt.txt) contains only the runtime-relevant verbatim excerpts from Kotlin's license index. Compiler-only Rhino/NPL material and test-only entries are intentionally excluded. The Boost license's machine-executable-object-code exception is preserved in its text; the notice is nevertheless included conservatively in this bundle.
