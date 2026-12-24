#!/usr/bin/env bash
# Compila y firma build/orilla.apk sin Gradle.
set -euo pipefail
cd "$(dirname "$0")"
# La clave se crea una vez y no va al repo. Con otra distinta no se puede actualizar la app ya instalada, así que nunca se crea sin pedirlo.
if [ "${1:-}" = --clave-nueva ]; then
  if [ -e clave.jks ] || [ -e clave.pass ]; then echo "Ya hay una clave (clave.jks o clave.pass). No la toco." >&2; exit 1; fi
  (umask 077
  openssl rand -hex 16 > clave.pass
  keytool -genkeypair -keystore clave.jks -storepass:file clave.pass -alias orilla -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Orilla" 2>/dev/null)
elif [ ! -s clave.jks ] || [ ! -s clave.pass ]; then
  echo "Falta clave.jks o clave.pass. Recupéralas de la copia o, para una compilación tuya, usa: ./construir.sh --clave-nueva" >&2; exit 1
fi
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="${BUILD_TOOLS:-$(ls -d "$SDK/build-tools"/* 2>/dev/null | sort -V | tail -n 1 || true)}"
JAR="${ANDROID_JAR:-$SDK/platforms/android-35/android.jar}"
[ -f "$JAR" ] || JAR="$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1 || true)"
if [ -z "$BT" ] || [ ! -x "$BT/aapt2" ] || [ ! -f "$JAR" ]; then
  echo "Falta el Android SDK (build-tools y platforms/android-35) en $SDK" >&2
  exit 1
fi
rm -rf build; mkdir -p build/{pc,gen,clases,dex}
javac -d build/pc src/dev/nonit0/orilla/{Escena,Paraje,Cuadro,Dibujo,Astro,Idioma,Mapa}.java prueba/*.java
java -Djava.awt.headless=true -cp build/pc Dibujos res/drawable
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen build/res.zip
javac -nowarn --release 11 -cp "$JAR" -d build/clases $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build/dex $(find build/clases -name '*.class')
if command -v zip >/dev/null 2>&1; then
  (cd build/dex && zip -q ../base.apk classes.dex)
else
  python3 -c 'import zipfile; z=zipfile.ZipFile("build/base.apk","a",zipfile.ZIP_DEFLATED); z.write("build/dex/classes.dex","classes.dex"); z.close()'
fi
"$BT/zipalign" -f 4 build/base.apk build/alineado.apk
"$BT/apksigner" sign --ks clave.jks --ks-pass file:clave.pass --out build/orilla.apk build/alineado.apk
ls -l build/orilla.apk
