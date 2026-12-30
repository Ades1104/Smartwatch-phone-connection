#!/bin/bash
# Uso: ANDROID_JAR=/ruta/android.jar ./compilar.sh   (necesita aapt, dalvik-exchange, zipalign, apksigner)
# La contraseña de la firma va en firma.pass (una línea). Ni ese archivo ni firma.keystore se suben a git.
set -e; cd "$(dirname "$0")"
[ -s firma.pass ] || { echo "Falta firma.pass con la contraseña de la firma"; exit 1; }
rm -rf build; mkdir -p build/gen build/cls
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -F build/a.apk
javac -nowarn --release 8 -encoding UTF-8 -Xlint:-options -cp "$ANDROID_JAR" -d build/cls $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=28 --output=build/classes.dex build/cls
(cd build && aapt add a.apk classes.dex >/dev/null)
zipalign -f 4 build/a.apk build/b.apk
[ -f firma.keystore ] || keytool -genkeypair -keystore firma.keystore -storepass:file firma.pass -alias reloj -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Reloj Ades" 2>/dev/null
apksigner sign --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version 28 --ks firma.keystore --ks-pass file:firma.pass --out RelojAdes.apk build/b.apk
rm -f RelojAdes.apk.idsig; ls -l RelojAdes.apk
