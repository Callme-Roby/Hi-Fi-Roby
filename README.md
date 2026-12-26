# Socle

Lecteur musical Android pour les soirées : le téléphone reste posé, les invités changent de musique sans pouvoir sortir de l'application.

- `prototype/index.html` : la maquette cliquable, à ouvrir dans un navigateur. C'est la référence visuelle.
- `docs/SPEC.md` : ce que fait l'application, écran par écran.
- `docs/FAISABILITE.md` : ce qu'Android et les services de musique permettent, avec les sources.
- `CLAUDE.md` : consignes lues par Claude Code au début de chaque session.

## Installer l'application

Le dernier APK est toujours au même endroit : [Socle, dernière version](https://github.com/Callme-Roby/Hi-Fi-Roby/releases/tag/derniere-version). GitHub le refabrique à chaque envoi de code.

## Comment c'est fait

- `app/` : l'application, en Kotlin et Jetpack Compose.
  - `ui/` : les écrans et les couleurs de la maquette.
  - `audio/` : le lecteur, l'égaliseur calculé dans Socle, le volume, et l'essai sur Spotify.
  - `visual/` : le visuel chrome (OpenGL ES sur tous les Android, avec le shader de la maquette) et les boucles vidéo.
  - `party/` : le code de la soirée et l'épinglage d'écran.
- `essais/` : fichiers audio et script des essais sur Android émulé.
- `.github/workflows/` : fabrication de l'APK et essais automatiques.

## Clé de signature

Elle n'est jamais dans le dépôt. Le workflow la lit dans deux secrets GitHub : `SOCLE_KEYSTORE_BASE64` et `SOCLE_KEYSTORE_PASSWORD`. Sans eux, l'APK est signé avec une clé temporaire et s'appelle `Socle-cle-temporaire.apk`.
