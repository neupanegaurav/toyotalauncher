#!/bin/sh
# Builds and signs the overlay into out/. Run from this folder in Git Bash.
set -e
BT="$LOCALAPPDATA/Android/Sdk/build-tools/36.1.0"
JAR="$LOCALAPPDATA/Android/Sdk/platforms/android-35/android.jar"
export JAVA_HOME="/c/Program Files/Microsoft/jdk-21.0.13.103-hotspot"; export PATH="$JAVA_HOME/bin:$PATH"
rm -rf out && mkdir -p out
"$BT/aapt2.exe" compile --dir res -o out/res.zip
"$BT/aapt2.exe" link -o out/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml out/res.zip
"$BT/zipalign.exe" -f 4 out/unsigned.apk out/aligned.apk
"$BT/apksigner.bat" sign --ks "$USERPROFILE/.android/debug.keystore" --ks-pass pass:android --out out/CarLauncherTheme.apk out/aligned.apk
echo built out/CarLauncherTheme.apk
