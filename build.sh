#!/usr/bin/env bash
# Monta o JA-Agenda.apk e o JA-Agenda.aab sem Gradle (aapt2 + javac + dx + apksigner/jarsigner).
#   ANDROID_JAR   android.jar usado pelo aapt2 (API 23 do Ubuntu serve)
#   CLASSPATH_JAR jar com as APIs novas para o javac (org.robolectric:android-all 14)
#   CHAVE         pasta com assinatura.jks e senha.txt (criada na primeira vez; NÃO publicar)
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
CLASSPATH_JAR=${CLASSPATH_JAR:-libs/android-all.jar}
CHAVE=${CHAVE:-chave}
M=app/src/main
rm -rf build && mkdir -p build/gen build/classes build/aab/base/manifest build/aab/base/dex

aapt2 compile --dir $M/res -o build/res.zip
LINK=(aapt2 link --manifest $M/AndroidManifest.xml -I "$ANDROID_JAR" build/res.zip)
"${LINK[@]}" --java build/gen -o build/recursos.apk
"${LINK[@]}" --proto-format -o build/proto.apk

javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$CLASSPATH_JAR:$ANDROID_JAR" \
  -d build/classes $(find $M/java build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=24 --output=build/classes.dex build/classes

if [ ! -f "$CHAVE/assinatura.jks" ]; then
  mkdir -p "$CHAVE"
  head -c 24 /dev/urandom | base64 | tr -d '/+=' > "$CHAVE/senha.txt"
  keytool -genkeypair -keystore "$CHAVE/assinatura.jks" -storepass:file "$CHAVE/senha.txt" \
    -keypass:file "$CHAVE/senha.txt" -alias jaagenda -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=JA Agenda, C=BR" 2>/dev/null
fi

# APK
cp build/recursos.apk build/sem-alinhar.apk
(cd build && zip -q sem-alinhar.apk classes.dex)
zipalign -f -p 4 build/sem-alinhar.apk build/alinhado.apk
apksigner sign --ks "$CHAVE/assinatura.jks" --ks-pass "file:$CHAVE/senha.txt" --out JA-Agenda.apk build/alinhado.apk
rm -f JA-Agenda.apk.idsig
apksigner verify JA-Agenda.apk

# AAB (formato da Play Store)
(cd build/aab/base && unzip -q ../../proto.apk && mv AndroidManifest.xml manifest/)
cp build/classes.dex build/aab/base/dex/
# BundleConfig.pb mínimo: { bundletool { version: "1.18.1" } }
printf '\x0a\x08\x12\x06%s' '1.18.1' > build/aab/BundleConfig.pb
rm -f JA-Agenda.aab
(cd build/aab && zip -q -r -D ../../JA-Agenda.aab BundleConfig.pb base)
jarsigner -keystore "$CHAVE/assinatura.jks" -storepass:file "$CHAVE/senha.txt" \
  -sigalg SHA256withRSA -digestalg SHA-256 JA-Agenda.aab jaagenda > /dev/null
jarsigner -verify JA-Agenda.aab > /dev/null
ls -la JA-Agenda.apk JA-Agenda.aab
