# Faisabilité

Recherches du 26 décembre 2026. Rien n'a encore été testé sur un téléphone. Revérifier les règles des services avant de s'en servir.

## Verrouillage (risque moyen)
- Le mode « lock task » masque Accueil, applis récentes et notifications, et empêche d'ouvrir une autre appli.
  https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode
- Il exige que l'appli soit propriétaire de l'appareil (device owner), via `adb shell dpm set-device-owner`.
- Android refuse tant qu'il reste des comptes (Google, etc.) sur le téléphone. Il faut les retirer avant.
- Sans device owner, `startLockTask()` lance l'épinglage d'écran, que l'utilisateur peut quitter.
- Solution intermédiaire, sans device owner : un service d'accessibilité peut refermer les volets (`GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE`, Android 12) et relancer Socle. Il réagit après le geste, il ne l'empêche pas : l'autre écran peut apparaître un instant. Éteindre ou redémarrer le téléphone reste possible.
  Appli installée hors Play Store : Android 13 et plus demande d'« autoriser les paramètres restreints ». Xiaomi demande en plus l'autorisation d'ouvrir des fenêtres en arrière-plan. À tester sur le téléphone de Roby.
- À décider avec Roby : téléphone dédié, ou épinglage simple sur son téléphone principal. Ne jamais lancer la commande device owner sans son accord explicite.

## Égaliseur sur Spotify (risque élevé, à tester en premier)
- Spotify joue le son lui-même. Socle doit accrocher un effet (`Equalizer`, `DynamicsProcessing`) à sa session audio.
- Le numéro de session arrive par `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION`. Un développeur d'égaliseurs juge Spotify fiable là-dessus :
  https://community.spotify.com/t5/Spotify-for-Developers/Request-Maintain-Proper-Audio-Session-ID-Support-for-Android/td-p/7234492
- Un autre fil signale que la session n'est plus détectée :
  https://community.spotify.com/t5/Android/Equalizer-and-system-audio-effects-not-working/td-p/7299118
- L'effet global (session 0) est obsolète et dépend du téléphone.
- **Prouvé sur le téléphone de Roby** (Redmi Note 13 Pro 5G, Android 15, 27/12/2026) : l'effet du Test Spotify s'entend. La page Son pose donc son réglage sur la session de Spotify.
- L'effet vit dans Socle : un service au premier plan le garde quand Socle est en arrière-plan. Si Socle est fermé, le son de Spotify redevient normal.
- Plan B : ouvrir l'égaliseur du système, et garder celui de Socle pour les fichiers locaux.

## Spotify
- App Remote pilote l'appli Spotify installée. Compte gratuit : playlists en aléatoire. Choisir un titre précis : Premium.
  https://spotify.github.io/android-sdk/app-remote-lib/
- Web API (playlists, recherche), niveau Personal : le propriétaire de l'appli doit être Premium, plus cinq utilisateurs au maximum, usage non commercial.
  https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers
- Depuis février 2026, toute appli en mode développement demande un propriétaire Premium. Si l'abonnement s'arrête, l'identifiant ne répond plus.
  Annoncé par Spotify ; pour App Remote précisément, à confirmer sur le téléphone.
  https://developer.spotify.com/blog/2026-02-06-update-on-developer-access-and-platform-security
- Trois voies dans Socle, choisies toutes seules :
  1. Lecteur vu par Android (`MediaSessionManager`, accès aux notifications) : titre, pochette, pause, suivant. Tous les comptes, sans identifiant. Ne dit pas le type de compte et ne donne pas les playlists.
  2. Annonces de Spotify (réglage « Device Broadcast Status ») et touches de casque : titre, pause, suivant. Aucune autorisation, pas de pochette. Voie proposée en premier, car Android 15 refuse d'abord l'accès aux notifications aux applis installées hors du Play Store.
     https://developer.spotify.com/documentation/android/tutorials/android-media-notifications
  3. App Remote, avec un identifiant : type de compte (`canPlayOnDemand`), changements en direct, playlists proposées par Spotify.
- L'identifiant se saisit dans Socle : ni dans le dépôt, ni dans l'APK mis en ligne. Il est lié à l'empreinte de la clé de signature, donc attendre la clé définitive.
- Reste à faire en Premium, avec la Web API : recherche dans Socle et toutes les playlists du compte.
- Interdits : mixer ou superposer les morceaux, les synchroniser avec de la vidéo.
  https://developer.spotify.com/policy
  Les boucles vidéo sont donc à réserver aux fichiers personnels.
- Spotify demande de ne rien poser sur la pochette. La pastille de source y est aujourd'hui : à déplacer si l'appli est diffusée.
  https://developer.spotify.com/documentation/design
- Les vidéos Canvas ne sont pas proposées par l'API.

## Deezer, SoundCloud, YouTube Music
- Deezer n'accepte plus de nouvelles applis et son portail développeur fermerait en janvier 2027.
  https://github.com/zabe40/musicbrainz-userscripts/issues/43
- Piste pour les trois : `MediaSessionManager` avec l'accès aux notifications, pour lire titre et pochette et piloter pause et suivant. À tester.
- Playlists de SoundCloud et YouTube Music : non vérifié.

## Logos
- Celui de SoundCloud semble être l'ancienne version : le kit officiel demande le nuage à 7 barres.
  https://soundcloud.com/company/media-kit/
