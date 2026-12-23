#!/bin/zsh
# Builds Garage Player for Android TV (player/), then installs and opens it. --no-install only builds.
set -e
HERE="${0:A:h}"; APP="$HERE/player"; OUT="$APP/build"
WANT=$SONY_TV   # SONY_TV=<ip>:5555 in front of the command picks another TV
for f in "$HERE/../garage.env" "$HERE/garage.env"; do [ -f "$f" ] && source "$f"; done
TV=${WANT:-$SONY_TV}   # your TV, as ip:5555, from garage.env
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}; export PATH="$JAVA_HOME/bin:$PATH"
BT="$SDK/build-tools/36.0.0"; JAR="$SDK/platforms/android-36/android.jar"
KEY="$HERE/garage-tv.keystore"   # keep this file: updates must be signed with the same key

rm -rf "$OUT"; mkdir -p "$OUT/r" "$OUT/assets" "$OUT/classes"
cp -R "$APP/web" "$OUT/assets/"
"$BT/aapt2" compile --dir "$APP/res" -o "$OUT/res.zip"
"$BT/aapt2" link --java "$OUT/r" -o "$OUT/base.apk" -I "$JAR" --manifest "$APP/AndroidManifest.xml" -A "$OUT/assets" "$OUT/res.zip" \
  --min-sdk-version 28 --target-sdk-version 28 --version-code $(date +%y%m%d%H) --version-name 1.2-tv
javac -nowarn -source 8 -target 8 -Xlint:-options -classpath "$JAR" -d "$OUT/classes" "$APP"/src/**/*.java "$OUT"/r/**/*.java
"$BT/d8" --release --min-api 28 --lib "$JAR" --output "$OUT" "$OUT"/classes/**/*.class
(cd "$OUT" && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass garage-tv -alias garage -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=The Garage Devs" 2>/dev/null
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:garage-tv --out "$APP/GaragePlayer-tv.apk" "$OUT/aligned.apk"
ls -lh "$APP/GaragePlayer-tv.apk"
[ "$1" = --no-install ] && exit 0
[ -n "$TV" ] || { echo "Set SONY_TV=<tv-ip>:5555 in garage.env"; exit 1; }
adb connect "$TV" >/dev/null
adb -s "$TV" install -r "$APP/GaragePlayer-tv.apk"
adb -s "$TV" shell cmd package compile -m speed -f com.thegaragedevs.player
adb -s "$TV" shell am start -n com.thegaragedevs.player/.MainActivity
