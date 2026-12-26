#!/bin/bash
# محفوظ manual build — Gradle daemon network-isolated in this VM (same as Basmety).
set -e
export JAVA_HOME=~/jdk17
export PATH="$JAVA_HOME/bin:$PATH"
BT=~/android-sdk/build-tools/35.0.0
AJAR=~/android-sdk/platforms/android-35/android.jar
ROOT=~/workspace/mahfuz
MB=~/workspace/basmety/manual-build
OUT=$ROOT/build-manual
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/res"

echo "== 1) aapt2 compile+link =="
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$OUT/res/app.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$AJAR" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 8 --version-name 8.0 \
  --extra-packages androidx.activity:androidx.compose.foundation:androidx.compose.material3:androidx.compose.ui:androidx.compose.ui.graphics:androidx.core:androidx.core.viewtree:androidx.customview.poolingcontainer:androidx.lifecycle.runtime:androidx.lifecycle.viewmodel:androidx.savedstate:androidx.startup:androidx.emoji2:androidx.profileinstaller:androidx.compose.animation:androidx.compose.runtime \
  "$OUT/res/app.zip" "$MB"/res-compiled/*.zip

echo "== 2) kotlinc =="
rm -rf "$OUT/classes"; mkdir -p "$OUT/classes"
CP=$(cat "$MB/cp.txt"); for j in $(ls "$ROOT"/deps/*.jar 2>/dev/null); do [ -f "$j" ] && CP="$CP:$j"; done
find "$ROOT/app/src/main/java" -name "*.kt" > "$OUT/sources.txt"
echo "$ROOT/uniffi-out/kotlin/com/ahmed/mahfuz/core/mahfuz_core.kt" >> "$OUT/sources.txt"
find "$OUT/gen" -name "R.java" > "$OUT/rsources.txt" && ~/jdk17/bin/javac -cp "$AJAR" -d "$OUT/classes" @"$OUT/rsources.txt"
~/jdk17/bin/java -Xmx4g -cp "$MB/deps/kotlin-compiler-embeddable.jar:$MB/deps/kotlin-stdlib.jar:$MB/deps/trove4j.jar:$MB/deps/org.jetbrains.kotlinx_kotlinx-coroutines-core-jvm_1.7.3.jar:$MB/deps/org.jetbrains_annotations_13.0.jar" \
  org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -cp "$CP:$AJAR:$OUT/classes:$ROOT/uniffi-out/jna/jna-classes.jar" \
  -Xplugin="$MB/deps/kotlin-compose-plugin.jar" \
  -jvm-target 17 -d "$OUT/classes" @"$OUT/sources.txt"
(cd "$OUT/classes" && ~/jdk17/bin/jar cf "$OUT/classes.jar" .)

echo "== 3) d8 =="
rm -rf "$OUT/dex"; mkdir -p "$OUT/dex"
"$BT/d8" --lib "$AJAR" --min-api 26 --output "$OUT/dex" "$OUT/classes.jar" "$ROOT/uniffi-out/jna/jna-classes.jar" $(grep -vE 'icons-extended' "$MB/jars_dex.txt") $(ls "$ROOT"/deps/*.jar 2>/dev/null)

echo "== 4) package + align =="
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && ~/jdk17/bin/jar uf "$OUT/unsigned.apk" classes*.dex)
# أصول أوفلاين: نص تنزيل حرفيًا
mkdir -p "$OUT/assets" && cp "$ROOT/app/src/main/assets/"* "$OUT/assets/"
(cd "$OUT" && ~/jdk17/bin/jar uf "$OUT/unsigned.apk" assets/quran-uthmani.txt)
mkdir -p "$OUT/META-INF/services"
cd "$OUT" && unzip -o -q "$MB/deps/org.jetbrains.kotlinx_kotlinx-coroutines-android_1.7.3.jar" "META-INF/services/*" && ~/jdk17/bin/jar uf "$OUT/unsigned.apk" META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory
rm -rf "$OUT/lib"; mkdir -p "$OUT/lib" && cp -r "$ROOT/uniffi-out/jniLibs/arm64-v8a" "$ROOT/uniffi-out/jniLibs/x86_64" "$OUT/lib/"
(cd "$OUT" && ~/jdk17/bin/jar uf0 "$OUT/unsigned.apk" lib/arm64-v8a/libmahfuz_core.so lib/arm64-v8a/libjnidispatch.so lib/x86_64/libmahfuz_core.so lib/x86_64/libjnidispatch.so)
"$BT/zipalign" -f -P 16 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "== 5) sign (own key, local only) =="
if [ ! -f "$ROOT/signing/mahfuz.jks" ]; then
  mkdir -p "$ROOT/signing"
  PASS=$(head -c 24 /dev/urandom | base64 | tr -d '/+=')
  printf 'Store/Key password: %s\n' "$PASS" > "$ROOT/signing/SIGNING.txt"
  chmod 600 "$ROOT/signing/SIGNING.txt"
  ~/jdk17/bin/keytool -genkeypair -keystore "$ROOT/signing/mahfuz.jks" -alias mahfuz \
    -keyalg RSA -keysize 2048 -validity 10000 -storepass "$PASS" -keypass "$PASS" \
    -dname "CN=Mahfuz, O=Ahmed Bahrawy, C=EG" >/dev/null 2>&1
  unset PASS
fi
PASS=$(grep '^Store/Key password:' "$ROOT/signing/SIGNING.txt" | sed 's/^Store\/Key password: *//')
export MAHFUZ_KS_PASS="$PASS"
"$BT/apksigner" sign --ks "$ROOT/signing/mahfuz.jks" --ks-key-alias mahfuz \
  --ks-pass env:MAHFUZ_KS_PASS --key-pass env:MAHFUZ_KS_PASS \
  --out "$ROOT/Mahfuz-v8.apk" "$OUT/aligned.apk"
unset MAHFUZ_KS_PASS PASS
"$BT/apksigner" verify "$ROOT/Mahfuz-v8.apk" && echo "signature OK"
ls -la "$ROOT/Mahfuz-v8.apk"
