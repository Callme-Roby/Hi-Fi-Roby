#!/usr/bin/env bash
# Lancé par GitHub Actions sur un Android émulé : essais complets, puis essai de l'APK final.
set -u
mkdir -p resultats
for f in a.mp3 b.m4a c.flac; do adb push "essais/sons/$f" "/sdcard/Music/$f"; done
adb shell settings put global window_animation_scale 0

adb install -g app/build/outputs/apk/debug/app-debug.apk
adb install -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell cmd notification allow_dnd app.socle || true
adb logcat -c
adb shell am instrument -w app.socle.test/androidx.test.runner.AndroidJUnitRunner | tee resultats/essais.txt
adb logcat -d > resultats/journal.txt
adb pull /sdcard/Android/data/app.socle/files/captures resultats/ || true
ok=1
grep -q '^OK (' resultats/essais.txt || ok=0

# L'APK compressé, celui qui sera installé : il doit démarrer et jouer.
adb uninstall app.socle.test; adb uninstall app.socle
adb install -g app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n app.socle/.MainActivity
sleep 8
adb shell cmd media_session dispatch play || adb shell media dispatch play
sleep 5
adb exec-out screencap -p > resultats/apk-final.png
adb shell dumpsys media_session > resultats/session.txt
adb logcat -d > resultats/journal-apk-final.txt
if ! grep -A25 'app.socle' resultats/session.txt | grep -Eq 'state=(PLAYING|3)|state=PlaybackState \{state=(PLAYING\(3\)|3)'; then
  echo "L'APK final ne joue pas"; grep -E 'state=' resultats/session.txt; ok=0
fi
if grep -q 'FATAL EXCEPTION' resultats/journal-apk-final.txt; then grep -A20 'FATAL EXCEPTION' resultats/journal-apk-final.txt; ok=0; fi
[ $ok = 1 ]
