# JetBrains Markdown 0.7.17 notices

Component: `org.jetbrains:markdown-jvm:0.7.17` (**transitive**). The metadata-only root is excluded.

- Base license: **Apache-2.0**, JetBrains s.r.o. and contributors.
- Exact POM: https://repo1.maven.org/maven2/org/jetbrains/markdown-jvm/0.7.17/markdown-jvm-0.7.17.pom
- Exact sources: https://repo1.maven.org/maven2/org/jetbrains/markdown-jvm/0.7.17/markdown-jvm-0.7.17-sources.jar
- Common Apache text: [../../licenses/Apache-2.0.txt](../../licenses/Apache-2.0.txt)
- No corresponding Git release tag was found; the Maven sources JAR is the precise artifact reference.

## WHATWG entity data

The generated `Entities.kt` header identifies `gen_entities.rb`; the generator script is not shipped in this bundle.

- Work license: **CC BY 4.0**. Portions incorporated into source code are licensed under **BSD-3-Clause** instead.
- Attribution: `Copyright © WHATWG (Apple, Google, Mozilla, Microsoft).`
- Full upstream dual-license text: [WHATWG-LICENSE.txt](WHATWG-LICENSE.txt), from https://raw.githubusercontent.com/whatwg/html/main/LICENSE
- The exact entity-data snapshot is not recorded; see [../../UNRESOLVED.md](../../UNRESOLVED.md).

## cmark and markdown-it parser provenance

`EmphasisLikeParser.kt` states that it is heavily based on the [cmark](https://github.com/commonmark/cmark) and [markdown-it](https://github.com/markdown-it/markdown-it) implementations. Its source comment links [cmark issue 178](https://github.com/commonmark/cmark/issues/178#issuecomment-270417442) and commit `34250e12ccebdc6372b8b49c44fab57c72443460`.

- cmark core: **BSD-2-Clause**, `Copyright (c) 2014 John MacFarlane`; full upstream [cmark-COPYING.txt](cmark-COPYING.txt) from the 0.31.2 tag. That file also contains notices for other cmark-project files; their presence here does not assert that those other components are in this runtime.
- markdown-it: **MIT**, `Copyright (c) 2014 Vitaly Puzrin, Alex Kocharin.`; full upstream [markdown-it-LICENSE.txt](markdown-it-LICENSE.txt) from the 14.1.0 tag.
- The comment does not pin the complete parser implementation or the markdown-it snapshot. See [../../UNRESOLVED.md](../../UNRESOLVED.md).

## Generated lexers

Source headers identify **JFlex 1.7.0 and 1.9.2**. JFlex is a generator, not a runtime dependency; no JFlex runtime component is added.
