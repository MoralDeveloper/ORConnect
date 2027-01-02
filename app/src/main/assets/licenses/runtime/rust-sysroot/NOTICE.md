# Rust sysroot notices

These texts are retained conservatively for components that may be linked into Rust native binaries. Final component-level applicability requires analysis of the linked release binaries. Alternative licenses and distinct copyright years are preserved.

## Sysroot and conditional components

| Component | Supplied license and notice texts |
|---|---|
| Rust sysroot common notices | [LICENSE-APACHE.txt](LICENSE-APACHE.txt), [LICENSE-MIT.txt](LICENSE-MIT.txt) |
| backtrace | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [MIT text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-MIT) |
| compiler-builtins libm | [compiler-builtins-libm-LICENSE.txt](compiler-builtins-libm-LICENSE.txt) |
| clang 18 compiler-rt | [LICENSE](conditional/llvm/clang18-compiler-rt-LICENSE.TXT), [CREDITS](conditional/llvm/clang18-compiler-rt-CREDITS.TXT) |
| clang 18 libunwind | [LICENSE](conditional/llvm/clang18-libunwind-LICENSE.TXT) |
| clang 18 LLVM | [LICENSE](conditional/llvm/clang18-llvm-LICENSE.TXT) |

The compiler-rt and libunwind notices have distinct legacy copyright years and terms. The libunwind notice also references `CREDITS.TXT`; no separate libunwind credits file was supplied, so the compiler-rt credits file is retained without asserting that it is the libunwind credits text.

## Sysroot crates

| Crate | Supplied license and notice texts |
|---|---|
| addr2line 0.27.1 | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [LICENSE-MIT](crates/addr2line-0.27.1/LICENSE-MIT) |
| adler2 2.0.1 | [LICENSE-0BSD](crates/adler2-2.0.1/LICENSE-0BSD), [LICENSE-APACHE](crates/adler2-2.0.1/LICENSE-APACHE), [MIT text](../ratex/native/crates/itoa-1.0.18/LICENSE-MIT) |
| cfg-if 1.0.4 | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [MIT text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-MIT) |
| compiler_builtins 0.1.160 | [LICENSE.txt](crates/compiler_builtins-0.1.160/LICENSE.txt) |
| foldhash 0.2.0 | [LICENSE](crates/foldhash-0.2.0/LICENSE) |
| gimli 0.34.0 | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [MIT text](../ratex/native/crates/unicode-normalization-0.1.26/LICENSE-MIT) |
| hashbrown 0.17.1 | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [LICENSE-MIT](crates/hashbrown-0.17.1/LICENSE-MIT) |
| libc 0.2.189 | [LICENSE-APACHE.txt](LICENSE-APACHE.txt), [LICENSE-MIT](crates/libc-0.2.189/LICENSE-MIT) |
| miniz_oxide 0.9.1 | [LICENSE](crates/miniz_oxide-0.9.1/LICENSE), [LICENSE-APACHE.md](crates/miniz_oxide-0.9.1/LICENSE-APACHE.md), [LICENSE-MIT.md](crates/miniz_oxide-0.9.1/LICENSE-MIT.md), [LICENSE-ZLIB.md](crates/miniz_oxide-0.9.1/LICENSE-ZLIB.md) |
| object 0.39.1 | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [LICENSE-MIT](crates/object-0.39.1/LICENSE-MIT) |
| rustc-demangle 0.1.28 | [Apache text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-APACHE), [MIT text](../ratex/native/crates/cfg-if-1.0.5/LICENSE-MIT) |
