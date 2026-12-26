# Mahfuz UniFFI Rust core — integration guide

Status: **built and verified on host** (2026-12-26). Not yet wired into
`MainActivity.kt` / `build_manual.sh` / `AndroidManifest.xml` (parent task),
and **not yet run on a device/emulator** — first APK build must be smoke-tested
on arm64 (and x86_64 emulator if used).

Stack: UniFFI **0.33.0** (proc-macro mode, no UDL) + JNA **5.14.0** AAR from
Maven Central (`net.java.dev.jna:jna:5.14.0@aar`, sha1
`17b4b6c99bdc5586644d7f97fca4dd84d8889fb0`, verified against the published
`.sha1`). Rust core logic in `core/src/lib.rs` is unchanged; a stateless
exported layer (`SpotState` record + free functions) wraps it, so Kotlin keeps
owning its mutable `Spot` (`label`/`reason` stay UI-side).

## Artifacts (this directory)

| File | Bytes | sha256 (first 16) |
|---|---:|---|
| `kotlin/com/ahmed/mahfuz/core/mahfuz_core.kt` (generated, 1339 lines) | 52,061 | `7753d0c6f9a27ec0` |
| `jniLibs/arm64-v8a/libmahfuz_core.so` (stripped, API 26, 16K-aligned) | 413,472 | `782695c72338686e` |
| `jniLibs/arm64-v8a/libjnidispatch.so` (from JNA AAR) | 168,176 | `3730ce014f7a6807` |
| `jniLibs/x86_64/libmahfuz_core.so` (stripped, API 26, 16K-aligned) | 441,760 | `70dcf95a88e00077` |
| `jniLibs/x86_64/libjnidispatch.so` (from JNA AAR) | 118,584 | `a6d3997d3cfc0dba` |
| `jna/jna-classes.jar` (= `classes.jar` inside the AAR) | 216,929 | `b0f0a45245fbc565` |
| `jna/jna-5.14.0.aar` (pristine download, for Gradle use) | 517,894 | `81a8b9afc65f9d6b` |
| `verify/Main.kt` (host smoke test, see Verification) | 1,164 | `77b05d931ef4690d` |

Full hashes: `SHA256SUMS`. Unstripped `.so` (671,320 / 631,312 B) remain in
`core/target/<triple>/release/`. APK growth estimate: both ABIs stored
uncompressed ≈ 1.14 MB; arm64-only ≈ 582 KB stored + ~272 KB dex
(generated+JNA standalone dex measured; in-app delta will be similar).

## Kotlin API (package `com.ahmed.mahfuz.core`)

```kotlin
data class SpotState(var id: String, var stage: Int, var dueDay: Long,
                     var stumbles: Int, var heard: Boolean)
fun intervals(): List<Long>                                   // [1, 3, 7, 16]
fun newSpot(id: String, today: Long): SpotState               // stage 0, due today+1
fun spotSucceed(spot: SpotState, today: Long): SpotState      // advance / +30 when consolidated
fun spotStumble(spot: SpotState, today: Long): SpotState      // stage-1, due tomorrow, stumbles+1
fun spotIsDue(spot: SpotState, today: Long): Boolean
fun spotIsConsolidated(spot: SpotState): Boolean              // stage >= 4
fun dueReviewOrder(spots: List<SpotState>, today: Long): List<SpotState>
    // due only; teacher-heard first, then stumbled, then plain due; ties by dueDay
fun uniffiEnsureInitialized()  // optional eager load; otherwise lazy on first call
```

All functions are pure/stateless: input record is not mutated, updated copy is
returned. Negative `stage`/`stumbles` are clamped to 0 in Rust. First call
loads `libmahfuz_core.so` via JNA and verifies UniFFI checksums — bindings and
`.so` must always ship from the same build (see Rebuild).

Suggested `MainActivity.kt` mapping (keeps JSON/label/reason untouched):

```kotlin
import com.ahmed.mahfuz.core.SpotState
import com.ahmed.mahfuz.core.spotSucceed
import com.ahmed.mahfuz.core.spotStumble

private fun Spot.toState() = SpotState(id, stage, dueDay, stumbles, heard)
private fun Spot.applyState(s: SpotState) {
    stage = s.stage; dueDay = s.dueDay; stumbles = s.stumbles; heard = s.heard
}
// inside Spot:
fun succeed(today: Long) = applyState(spotSucceed(toState(), today))
fun stumble(today: Long) { applyState(spotStumble(toState(), today)); reason = "تعثرت هنا" }
```

`dueReviewOrder` returns `SpotState`s (no label/reason): map back by `id`
(assumes ids unique — true for seeds/teacher `t-<nano>`, and stumble-created
spots use label-as-id only when absent). Safer phase 1: delegate
`succeed`/`stumble` (and optionally `intervals()`) first, keep the Kotlin
review sort, swap ordering once ids are guaranteed unique.

## Integration: manual build (`build_manual.sh`) — 4 edits

No `AndroidManifest.xml` change needed (no permission, no
`extractNativeLibs` needed because libs are stored uncompressed + aligned,
step 4). No aapt2 `--extra-packages` change (JNA resources are unused; only
its `classes.jar` + native libs ship).

1. **Kotlin sources** — after the `find ... > "$OUT/sources.txt"` line add:
   ```bash
   echo "$ROOT/uniffi-out/kotlin/com/ahmed/mahfuz/core/mahfuz_core.kt" >> "$OUT/sources.txt"
   ```
2. **kotlinc classpath** — add JNA classes:
   ```bash
   -cp "$CP:$AJAR:$ROOT/uniffi-out/jna/jna-classes.jar" \
   ```
3. **d8 inputs** — add JNA classes to the dex (generated classes are already
   in `classes.jar`):
   ```bash
   "$BT/d8" --lib "$AJAR" --min-api 26 --output "$OUT/dex" "$OUT/classes.jar" \
     "$ROOT/uniffi-out/jna/jna-classes.jar" $(grep -vE 'icons-extended' "$MB/jars_dex.txt")
   ```
4. **Package native libs stored (uncompressed) + 16K align** — in the
   package step, before zipalign; and change `-p` to `-P 16`:
   ```bash
   mkdir -p "$OUT/lib" && cp -r "$ROOT/uniffi-out/jniLibs/arm64-v8a" "$ROOT/uniffi-out/jniLibs/x86_64" "$OUT/lib/"
   (cd "$OUT" && ~/jdk17/bin/jar uf0 "$OUT/unsigned.apk" \
     lib/arm64-v8a/libmahfuz_core.so lib/arm64-v8a/libjnidispatch.so \
     lib/x86_64/libmahfuz_core.so   lib/x86_64/libjnidispatch.so)
   "$BT/zipalign" -f -P 16 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
   ```
   (`jar uf0` = store-only; verified it adds exactly those 4 entries, and
   `zipalign -c -P 16` passes on a test APK with these libs.)

## Integration: Gradle (alternative, do not combine with manual copies)

```kotlin
// app/build.gradle.kts
dependencies { implementation("net.java.dev.jna:jna:5.14.0@aar") }
android { sourceSets { getByName("main") {
    jniLibs.srcDirs("../../uniffi-out/jniLibs")   // only libmahfuz_core.so needed;
    kotlin.srcDirs("src/main/java", "../../uniffi-out/kotlin") // JNA AAR brings libjnidispatch
} } }
```
If minification is ever enabled, keep rules are required (JNA + UniFFI use
reflection): `-keep class com.sun.jna.** { *; }` and
`-keep class com.ahmed.mahfuz.core.** { *; }`. Current manual build does not
minify, so this does not apply yet.

## ABI coverage — decision for parent

Only **arm64-v8a + x86_64** are shipped (as tasked). On a 32-bit-only ARM
device (armeabi-v7a) the first core call throws `UnsatisfiedLinkError`.
Options: (a) accept (most devices since ~2017 are arm64; app already
minSdk 26), (b) wrap first call in try/catch and fall back to the existing
Kotlin logic, or (c) add `armv7-linux-androideabi` target + JNA
`armeabi-v7a/libjnidispatch.so` (present in the AAR) — needs
`rustup target add armv7-linux-androideabi` first. Not done here.

## What changed in `core/` (source of truth)

- `core/Cargo.toml`: `uniffi = "=0.33.0"` (exact pin — bindgen must match),
  release profile `lto=true, codegen-units=1, opt-level="s"`.
- `core/src/lib.rs`: `uniffi::setup_scaffolding!()` + exported layer at the
  bottom (`SpotState`, 7 functions, 2 extra tests). Original `Spot` /
  `review_order` / `INTERVALS` untouched.
- `core/uniffi.toml`: Kotlin `package_name = "com.ahmed.mahfuz.core"`,
  `cdylib_name = "mahfuz_core"`.
- `core/.cargo/config.toml`: NDK 27.2.12479018 clang linkers at API 26
  (absolute VM paths) + `-Wl,-z,max-page-size=16384` (16K-page devices).
- `core/uniffi-bindgen/`: host-only bindgen CLI crate (detached `[workspace]`),
  kept separate so the `cli` feature deps stay out of the Android graph.
  Binary: `core/uniffi-bindgen/target/release/mahfuz-uniffi-bindgen`.
- `core/Cargo.lock` updated by cargo (uniffi dep tree).

## Rebuild

```bash
~/workspace/mahfuz/uniffi-out/build_uniffi.sh
```
Runs `cargo test`, builds both Android `.so`, regenerates Kotlin bindings
from the unstripped arm64 `.so`, strips copies into `jniLibs/`, refreshes
JNA extraction, rewrites `SHA256SUMS`. Note UniFFI 0.33 CLI: do **not** pass
`--config core/uniffi.toml` (that flag now expects a global config; per-crate
`uniffi.toml` is picked up automatically) and `cargo` must be on `PATH`
(bindgen shells out to `cargo metadata`). ktlint is not installed, so
generated Kotlin is unformatted — cosmetic only.

## Verification done

- `cargo test --release`: **5/5 pass** (3 original + 2 exported-layer:
  equivalence with core logic, review order, negative clamping).
- Android `.so` both ABIs: ELF aarch64/x86-64, `.note.android.ident` API 26
  (NDK r27c), `NEEDED` only `libdl.so`/`libc.so`, LOAD align `0x4000` (16K),
  all 7 `uniffi_mahfuz_core_fn_func_*` + checksum symbols exported.
- Generated Kotlin compiles with the manual-build kotlinc (embeddable,
  jvm-target 17) against `jna-classes.jar` + kotlin-stdlib: exit 0.
- **Host end-to-end smoke**: generated Kotlin + `verify/Main.kt` run on JVM
  against host `libmahfuz_core.so` via JNA — intervals, newSpot, succeed,
  stumble, isDue, isConsolidated, dueReviewOrder, Arabic id round-trip:
  `ALL HOST SMOKE TESTS PASSED`.
- d8 (min-api 26) dexes generated classes + JNA: OK, 272,176 B standalone
  dex, 203 classes (same kotlin-metadata version warnings as existing build).
- Packaging simulation: 4 libs stored via `jar uf0`, `zipalign -P 16` +
  `-c -P 16 -v` verification successful.

Not verified: running inside the real APK on device/emulator (JNA loading
`libjnidispatch.so`/`libmahfuz_core.so` from `lib/<abi>/`), and interaction
with the rest of `build_manual.sh` end-to-end. That is the parent's first
build + phone test.
