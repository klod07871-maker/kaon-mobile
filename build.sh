set -e
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out && mkdir -p out/classes out/gen
python3 build.py
aapt package -f -M AndroidManifest.xml -S res -A out/assets -m -J out/gen -I $J -F out/base.apk
javac --release 8 -encoding utf-8 -cp $J -d out/classes src/com/blackkaon/launcher/*.java out/gen/com/blackkaon/launcher/R.java
dalvik-exchange --dex --output=out/classes.dex out/classes
(cd out && zip -q base.apk classes.dex)
zipalign -f 4 out/base.apk out/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias k -keyalg RSA -validity 10000 -dname CN=BlackKaon >/dev/null 2>&1
apksigner sign --ks debug.keystore --ks-pass pass:android --out out/BlackKaon.apk out/aligned.apk
