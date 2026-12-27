#!/usr/bin/env bash
# Lancé par GitHub Actions sur un Android émulé. « essais » : essais complets ; « apk » : contrôle de l'APK final.
set -u
partie=$1
ok=1
mkdir -p resultats
# Juste après le démarrage, le stockage n'est pas toujours prêt.
for i in $(seq 60); do adb shell 'mkdir -p /sdcard/Music && touch /sdcard/Music/.pret' 2>/dev/null && break; sleep 2; done
adb shell rm -f /sdcard/Music/.pret
for f in a.mp3 b.m4a c.flac; do adb push "essais/sons/$f" "/sdcard/Music/$f"; done
# Demande à Android de les répertorier, puis attend qu'il les connaisse tous.
for i in $(seq 30); do
  for f in a.mp3 b.m4a c.flac; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/$f" > /dev/null; done
  adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null 2>&1
  sleep 2
  connus=$(adb shell content query --uri content://media/external/audio/media --projection title | grep -c 'title=')
  [ "$connus" -ge 3 ] && break
done
echo "Morceaux répertoriés par Android : $connus"
adb shell settings put global window_animation_scale 0
# L'accueil d'Android émulé se fige parfois : son message ne doit pas couvrir Socle. Nos propres blocages sont lus dans le journal.
adb shell settings put global hide_error_dialogs 1

# Si l'accueil d'Android se fige quand même, on le ferme. Jamais Socle : son blocage doit faire échouer l'essai.
degager() {
  local fige
  fige=$(adb shell dumpsys window | grep mCurrentFocus | grep -oE 'Application Not Responding: [A-Za-z0-9._]+' | head -1 | sed 's/.*: //')
  if [ -n "$fige" ] && [ "$fige" != app.socle ]; then echo "Appli d'Android figée, fermée : $fige"; adb shell am force-stop "$fige"; sleep 2; fi
}

if [ "$partie" = essais ]; then
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb install -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell cmd notification allow_dnd app.socle || true
adb shell cmd notification allow_listener app.socle/app.socle.spotify.SpotifyListener || true
adb logcat -c
# Un essai à la fois, limité dans le temps : un blocage n'empêche pas les suivants.
for essai in RealPhoneTest#lectureFileEtRecherche VisualTest#visuelChrome RealPhoneTest#egaliseurSurUneAutreSession RealPhoneTest#pageSonSurSpotify RealPhoneTest#soiree SpotifyLinkTest#piloterUnAutreLecteur SpotifyLinkTest#piloterSansAutorisation; do
  echo "== Essai $essai"
  debut=$(date +%s)
  timeout 150 adb shell am instrument -w -e class "app.socle.$essai" \
    app.socle.test/androidx.test.runner.AndroidJUnitRunner > resultats/essai.txt || echo "Essai $essai arrêté ou bloqué"
  if [ $(( $(date +%s) - debut )) -ge 150 ]; then # où en était l'appli ?
    adb root > /dev/null 2>&1; sleep 2
    adb shell 'debuggerd -j $(pidof app.socle) 2>/dev/null || debuggerd -b $(pidof app.socle)' | grep -A25 '"main"' | head -30
  fi
  grep -vE '^\s+at (java|android|androidx|kotlin|kotlinx|org\.junit)' resultats/essai.txt
  grep -q '^OK (' resultats/essai.txt || ok=0
  adb shell am task lock stop > /dev/null 2>&1
  adb shell am force-stop app.socle
done
adb logcat -d > resultats/journal.txt
adb pull /sdcard/Android/data/app.socle/files/captures resultats/ || true

else
# L'APK compressé, celui qui sera installé : il doit démarrer et jouer.
adb install -g app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n app.socle/.MainActivity
sleep 8
toucher() { # par description ou par texte
  local essai
  for essai in 1 2 3; do
  degager
  adb shell rm -f /sdcard/ecran.xml
  dit=$(adb shell uiautomator dump /sdcard/ecran.xml 2>&1)
  adb exec-out cat /sdcard/ecran.xml > resultats/ecran.xml
  read -r x y < <(python3 - "$1" "$2" <<'PY'
import re, sys
s = open("resultats/ecran.xml", encoding="utf-8").read()
m = re.search(rf'<node[^>]* {sys.argv[1]}="{sys.argv[2]}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s)
a, b, c, d = map(int, m.groups()) if m else (0, 0, 0, 0)
print((a + c) // 2, (b + d) // 2)
PY
)
  [ "$x" -gt 0 ] && break; echo "Touche introuvable, $2 : $dit" | head -2; sleep 1
  done
  echo "Touche $2 : $x $y"
  adb shell input tap "$x" "$y"
}
# Tout se passe avec le mini-lecteur en portrait : sa ligne avance en lecture et s'arrête en pause.
toucher text File
sleep 2
toucher content-desc Lecture
sleep 2
python3 essais/barre.py lecture || { echo "La ligne n'avance pas"; ok=0; }
adb shell dumpsys media_session > resultats/session.txt
adb exec-out screencap -p > resultats/apk-final.png
adb shell input tap "$x" "$y"
sleep 1
python3 essais/barre.py pause || { echo "La ligne bouge en pause"; ok=0; }

devant() { adb shell dumpsys window | grep mCurrentFocus | tail -1; }
# La garde de la soirée, seule : on retire l'épinglage, puis on essaie toutes les sorties.
toucher text Soirée; sleep 1
toucher text Verrouiller; sleep 1
for tour in 1 2; do
  toucher text 1; toucher text 2; toucher text 3; toucher text 4; sleep 1
done
sleep 2
adb exec-out screencap -p > resultats/demande.png
adb shell am task lock stop; sleep 1
# L'aide « plein écran » d'Android, la première fois.
for i in 1 2 3 4; do
  devant | grep -q 'app.socle/' && break
  toucher text "[Gg][Oo][Tt] [Ii][Tt]"; sleep 2
  adb shell am task lock stop
done
echo "Épinglage : $(adb shell dumpsys activity activities | grep -oE 'mLockTaskModeState=[A-Z]+' | head -1)"
adb exec-out screencap -p > resultats/verrou.png
# Activée seulement ici : l'outil qui lit les boutons coupe les services d'accessibilité.
adb shell settings put secure enabled_accessibility_services app.socle/app.socle.party.GuardService
adb shell settings put secure accessibility_enabled 1
sleep 21 # au-delà, la garde n'attend plus de réponse à la demande d'épinglage
garde() { # nom, commande, numéro
  degager
  python3 essais/retour.py "$1" "$2" || { ok=0; devant; }
  adb exec-out screencap -p > "resultats/garde-$3.png"
}
devant
garde accueil "input keyevent HOME" 1
garde "geste vers le haut" "input swipe 540 2395 540 1200 250" 2
garde "applis récentes" "input keyevent APP_SWITCH" 3
garde notifications "cmd statusbar expand-notifications" 4
garde "réglages rapides" "cmd statusbar expand-settings" 5
garde "autre appli" "am start -a android.settings.SETTINGS" 6
adb exec-out screencap -p > resultats/garde.png
adb logcat -d > resultats/journal-apk-final.txt
if ! grep -A25 'app.socle' resultats/session.txt | grep -Eq 'state=(PLAYING|3)|state=PlaybackState \{state=(PLAYING\(3\)|3)'; then
  echo "L'APK final ne joue pas"; grep -E 'state=' resultats/session.txt; ok=0
fi
if grep -q 'ANR in app.socle' resultats/journal-apk-final.txt; then echo "L'APK final s'est figé"; ok=0; fi
if grep -q 'Process: app.socle' resultats/journal-apk-final.txt; then grep -B1 -A20 'Process: app.socle' resultats/journal-apk-final.txt; ok=0; fi

fi

# Les captures, dans le journal : elles se relisent sans rien télécharger d'autre.
[ "$partie" = apk ] && for i in apk-final verrou garde-3 garde-4 garde-5 garde; do echo "CAPTURE $i $(base64 -w0 resultats/$i.png)"; done
grep -E ' (E|W) Socle|Socle +:' resultats/journal*.txt | head -20
for i in resultats/captures/*.jpg; do
  [ -f "$i" ] && echo "CAPTURE $(basename "$i" .jpg) $(base64 -w0 "$i")"
done
[ $ok = 1 ]
