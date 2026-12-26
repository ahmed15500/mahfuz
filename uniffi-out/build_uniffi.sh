#!/bin/bash
# Rebuild UniFFI artifacts into uniffi-out/ (Kotlin bindings + stripped .so + JNA).
# Run after ANY change to core/src/lib.rs exported surface: bindings and .so
# carry matching checksums and must ship together.
set -e
export PATH="$HOME/.cargo/bin:$PATH"
ROOT=~/workspace/mahfuz
NDK=~/android-sdk/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin
OUT=$ROOT/uniffi-out
mkdir -p "$OUT/kotlin" "$OUT/jniLibs/arm64-v8a" "$OUT/jniLibs/x86_64" "$OUT/jna"

cd "$ROOT/core"
cargo test --release
cargo build --release --lib --target aarch64-linux-android
cargo build --release --lib --target x86_64-linux-android

# Bindgen CLI (host-only crate; first build ~7 min, then cached)
cargo build --release --manifest-path uniffi-bindgen/Cargo.toml
# Generate from the UNSTRIPPED .so (metadata), per-crate config = core/uniffi.toml.
# Do NOT pass --config (0.33: that flag is now a global-config file).
./uniffi-bindgen/target/release/mahfuz-uniffi-bindgen generate \
  target/aarch64-linux-android/release/libmahfuz_core.so \
  --language kotlin --out-dir "$OUT/kotlin"

cp target/aarch64-linux-android/release/libmahfuz_core.so "$OUT/jniLibs/arm64-v8a/"
cp target/x86_64-linux-android/release/libmahfuz_core.so "$OUT/jniLibs/x86_64/"
"$NDK/llvm-strip" "$OUT/jniLibs/arm64-v8a/libmahfuz_core.so" "$OUT/jniLibs/x86_64/libmahfuz_core.so"

# JNA 5.14.0 AAR from Maven Central (only if missing)
if [ ! -f "$OUT/jna/jna-5.14.0.aar" ]; then
  curl -fsSL -o "$OUT/jna/jna-5.14.0.aar" \
    https://repo1.maven.org/maven2/net/java/dev/jna/jna/5.14.0/jna-5.14.0.aar
fi
echo "17b4b6c99bdc5586644d7f97fca4dd84d8889fb0  $OUT/jna/jna-5.14.0.aar" | sha1sum -c -
rm -rf /tmp/mahfuz-jna-extract && mkdir -p /tmp/mahfuz-jna-extract
unzip -o -q "$OUT/jna/jna-5.14.0.aar" classes.jar 'jni/arm64-v8a/*' 'jni/x86_64/*' -d /tmp/mahfuz-jna-extract
cp /tmp/mahfuz-jna-extract/classes.jar "$OUT/jna/jna-classes.jar"
cp /tmp/mahfuz-jna-extract/jni/arm64-v8a/libjnidispatch.so "$OUT/jniLibs/arm64-v8a/"
cp /tmp/mahfuz-jna-extract/jni/x86_64/libjnidispatch.so "$OUT/jniLibs/x86_64/"

(cd "$OUT" && find kotlin jniLibs jna verify -type f | sort | xargs sha256sum > SHA256SUMS)
ls -laR "$OUT/kotlin" "$OUT/jniLibs" "$OUT/jna"
echo "UniFFI artifacts rebuilt OK"
