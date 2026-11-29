#!/bin/bash
# Builds a signed test APK with the Android SDK command line tools (aapt2, javac, d8, apksigner).
# JDK 17 must be at $SDK_DIR/jdk-17* or on PATH as java 17+.
set -e
SDK_DIR=${SDK_DIR:-~/sdk}
if [ -d "$SDK_DIR/jdk-17.0.21.1+2" ] || ls -d $SDK_DIR/jdk-17* >/dev/null 2>&1; then
  export JAVA_HOME=$(ls -d $SDK_DIR/jdk-17* | head -1); export PATH=$JAVA_HOME/bin:$PATH
fi
BT=$SDK_DIR/build-tools/34.0.0; AJ=$SDK_DIR/platforms/android-36.1/android.jar
PROJ=$(cd "$(dirname "$0")" && pwd); cd "$PROJ"
rm -rf out; mkdir -p out/{res,gen,cls}
$BT/aapt2 compile --dir res -o out/res
$BT/aapt2 link -o out/base.apk -I $AJ --manifest AndroidManifest.xml --java out/gen --min-sdk-version 26 --target-sdk-version 36 out/res/*.flat
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -cp $AJ -d out/cls $(find src out/gen -name '*.java')
$BT/d8 --min-api 26 --lib $AJ --output out $(find out/cls -name '*.class')
cp out/base.apk out/unsigned.apk; (cd out && zip -q unsigned.apk classes.dex)
$BT/zipalign -f 4 out/unsigned.apk out/aligned.apk
[ -f "$PROJ/probe.keystore" ] || keytool -genkeypair -keystore "$PROJ/probe.keystore" -storepass probe-test -keypass probe-test -alias t -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=F1 Now Bar Probe test"
$BT/apksigner sign --ks "$PROJ/probe.keystore" --ks-pass pass:probe-test --key-pass pass:probe-test --out out/f1-now-bar-probe-test.apk out/aligned.apk
$BT/apksigner verify --verbose out/f1-now-bar-probe-test.apk | head -5
$BT/aapt2 dump badging out/f1-now-bar-probe-test.apk | head -12
ls -l out/f1-now-bar-probe-test.apk
