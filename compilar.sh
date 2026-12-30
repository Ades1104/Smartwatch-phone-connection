#!/bin/bash
# Uso: BT=/ruta/build-tools/36.0.0 ANDROID_JAR=/ruta/platforms/android-34/android.jar ./compilar.sh
# La contraseña de la firma va en firma.pass (una línea). Ni ese archivo ni firma.keystore se suben a git.
set -e; cd "$(dirname "$0")"
[ -s firma.pass ] || { echo "Falta firma.pass con la contraseña de la firma"; exit 1; }
rm -rf build; mkdir -p build/gen build/cls build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml --java build/gen -o build/a.apk build/res.zip
javac -nowarn --release 8 -encoding UTF-8 -Xlint:-options -cp "$ANDROID_JAR" -d build/cls $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 31 --lib "$ANDROID_JAR" --output build/dex $(find build/cls -name '*.class')
(cd build/dex && zip -q ../a.apk classes.dex)
"$BT/zipalign" -f 4 build/a.apk build/b.apk
[ -f firma.keystore ] || keytool -genkeypair -keystore firma.keystore -storepass:file firma.pass -alias reloj -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Reloj Ades" 2>/dev/null
"$BT/apksigner" sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version 23 --ks firma.keystore --ks-pass file:firma.pass --out RelojAdes.apk build/b.apk
rm -f RelojAdes.apk.idsig; ls -l RelojAdes.apk
