#!/bin/bash
# Baut pdfgrep.apk ohne Gradle (aapt2 + javac + d8 + apksigner)
set -eo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/root/android-sdk}
BT=$SDK/build-tools/35.0.0
JAR=$SDK/platforms/android-35/android.jar
LIBS=$(ls libs/*.jar | paste -sd:)
KS=${KEYSTORE:-pdfgrep.keystore}
rm -rf build && mkdir -p build/res build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res/res.zip
$BT/aapt2 link -o build/app.apk -A assets -I $JAR --manifest AndroidManifest.xml --java build/gen build/res/res.zip
javac -encoding UTF-8 -source 11 -target 11 -nowarn -Xlint:-options -classpath $JAR:$LIBS -d build/classes $(find src build/gen -name '*.java') 2>&1 | { grep -v '^Hinweis' || true; }
$BT/d8 --release --min-api 26 --lib $JAR --output build/dex $(find build/classes -name '*.class') libs/*.jar 2>build/d8.log || { cat build/d8.log; exit 1; }
(cd build/dex && zip -q ../app.apk classes*.dex)
$BT/zipalign -f 4 build/app.apk build/aligned.apk
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -storepass pdfgrep -keypass pdfgrep -alias pdfgrep -keyalg RSA \
        -keysize 2048 -validity 20000 -dname "CN=pdfgrep" >/dev/null 2>&1
fi
$BT/apksigner sign --ks "$KS" --ks-pass pass:pdfgrep --out pdfgrep.apk build/aligned.apk
$BT/apksigner verify pdfgrep.apk && ls -la pdfgrep.apk
