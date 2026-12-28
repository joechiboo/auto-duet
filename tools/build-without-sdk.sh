#!/usr/bin/env bash
# 不用 Android SDK，只用 Ubuntu 套件庫的開放原始碼工具編譯 debug APK。
# 需要：apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res junit4 與 JDK 17+
# 一般情況請用 Android Studio 開啟專案，不需要這支腳本。
set -euo pipefail
cd "$(dirname "$0")/.."
out="build-manual/$(date +%Y%m%d-%H%M%S)"; mkdir -p "$out"/{stubs,classes,test,gen}
api=/usr/share/java/com.android.android-23.jar
res=/usr/share/android-framework-res/framework-res.apk
main=app/src/main; pkg=com/joechiboo/cardeduet
junit=/usr/share/java/junit4.jar:/usr/share/java/hamcrest-core.jar

# 比 API 23 新的幾個方法只借簽名來編譯，不會放進 APK
javac -nowarn --release 8 -cp "$api" -d "$out/stubs" $(find tools/stubs -name '*.java')
aapt2 compile --dir "$main/res" -o "$out/res.zip"
# Gradle 會自己補上 package；手動編譯要先補
sed 's|<manifest |<manifest package="com.joechiboo.cardeduet" |' "$main/AndroidManifest.xml" > "$out/AndroidManifest.xml"
aapt2 link -I "$res" --manifest "$out/AndroidManifest.xml" \
  --min-sdk-version 29 --target-sdk-version 34 --version-code 1 --version-name 0.1 --debug-mode \
  --java "$out/gen" -o "$out/base.apk" "$out/res.zip"
javac -Xlint:all,-options,-deprecation,-serial --release 8 -cp "$out/stubs:$api" -d "$out/classes" \
  $(find "$main/java" "$out/gen" -name '*.java')
javac -nowarn --release 8 -cp "$out/classes:$junit" -d "$out/test" $(find app/src/test -name '*.java')
java -cp "$out/test:$out/classes:$junit" org.junit.runner.JUnitCore \
  com.joechiboo.cardeduet.LabelMatcherTest com.joechiboo.cardeduet.MicTrackerTest com.joechiboo.cardeduet.ChannelsTest
dalvik-exchange --dex --min-sdk-version=26 --output="$out/classes.dex" "$out/classes"
(cd "$out" && zip -q base.apk classes.dex)
zipalign -f 4 "$out/base.apk" "$out/aligned.apk"
# 與 Android Studio 相同的位置：這台電腦自己的除錯金鑰，不進版控
ks=${DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}
if [ ! -f "$ks" ]; then
  mkdir -p "$(dirname "$ks")"
  keytool -genkeypair -keystore "$ks" -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
fi
apksigner sign --ks "$ks" --ks-pass pass:android --key-pass pass:android \
  --min-sdk-version 29 --out "$out/auto-duet-debug.apk" "$out/aligned.apk"
apksigner verify --verbose --min-sdk-version 29 "$out/auto-duet-debug.apk"
echo "APK：$out/auto-duet-debug.apk"
