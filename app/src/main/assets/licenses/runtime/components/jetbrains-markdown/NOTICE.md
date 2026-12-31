# JetBrains Markdown 0.7.17 notices

Components: `org.jetbrains:markdown-jvm:0.7.17` (**transitive**). The metadata-only root is excluded.

- Base license: **Apache-2.0**, JetBrains s.r.o. and contributors.
- Exact POM: https://repo1.maven.org/maven2/org/jetbrains/markdown-jvm/0.7.17/markdown-jvm-0.7.17.pom
- Exact sources: https://repo1.maven.org/maven2/org/jetbrains/markdown-jvm/0.7.17/markdown-jvm-0.7.17-sources.jar
- Common Apache text: [../../licenses/Apache-2.0.txt](../../licenses/Apache-2.0.txt)
- No corresponding Git release tag was found; the Maven sources JAR is the precise artifact reference.

## WHATWG entity data

`Entities.kt` is generated from WHATWG `entities.json`; see [Entities.kt-header.txt](Entities.kt-header.txt). The generator script is not shipped in this bundle.

- Data/source-code notice: **BSD-3-Clause**, `Copyright © WHATWG (Apple, Google, Mozilla, Microsoft)`.
- Full upstream license: [WHATWG-LICENSE.txt](WHATWG-LICENSE.txt), from https://raw.githubusercontent.com/whatwg/html/main/LICENSE
- The exact entities.json snapshot is not recorded; see [../../UNRESOLVED.md](../../UNRESOLVED.md).

## cmark and markdown-it parser provenance

[EmphasisLikeParser.kt-header.txt](EmphasisLikeParser.kt-header.txt) preserves the exact statement that the parser is heavily based on cmark and markdown-it, plus its cmark issue/commit links.

- cmark core: **BSD-2-Clause**, `Copyright (c) 2014 John MacFarlane`; full upstream [cmark-COPYING.txt](cmark-COPYING.txt) from the 0.31.2 tag. That file also contains notices for other cmark-project files; their presence here does not assert that those other components are in this runtime.
- markdown-it: **MIT**, `Copyright (c) 2014 Alex Kocharin, Vitaly Puzrin`; full upstream [markdown-it-LICENSE.txt](markdown-it-LICENSE.txt) from the 14.1.0 tag.
- The comment links cmark commit `34250e12ccebdc6372b8b49c44fab57c72443460`, but this does not pin the complete parser implementation or the markdown-it snapshot. See [../../UNRESOLVED.md](../../UNRESOLVED.md).

## Generated lexers

[lexer-headers.txt](lexer-headers.txt) preserves the JFlex 1.7.0/1.9.2 generated-file headers for provenance. JFlex is a generator, not a runtime dependency; no JFlex runtime component is added.
