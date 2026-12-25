set -e
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out && mkdir -p out/classes out/gen
# android-23 does not know android:exported for targetSdk checks, but keeps the attribute
aapt package -f -M AndroidManifest.xml -S res -m -J out/gen -I $J -F out/base.apk
javac --release 8 -encoding utf-8 -cp $J -d out/classes src/com/kaon/launcher/*.java out/gen/com/kaon/launcher/R.java
dalvik-exchange --dex --output=out/classes.dex out/classes
(cd out && zip -q base.apk classes.dex)
zipalign -f 4 out/base.apk out/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias k -keyalg RSA -validity 10000 -dname CN=Kaon >/dev/null 2>&1
apksigner sign --ks debug.keystore --ks-pass pass:android --out out/KaonLauncher.apk out/aligned.apk
