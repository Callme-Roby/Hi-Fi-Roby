# Socle

Application Android native de lecture musicale pour soirées. Usage personnel, pas de publication prévue pour l'instant.
Lire `docs/SPEC.md` avant de coder un écran et `docs/FAISABILITE.md` avant de toucher à Spotify, à l'égaliseur ou au verrouillage.

## Règles
- Répondre en français. Roby est designer UX/UI : expliquer les choix techniques simplement.
- Tous les textes de l'interface sont en français et tutoient.
- `prototype/index.html` est la référence visuelle : couleurs, espacements, comportements. Ne pas la modifier.
- Ne rien simuler en silence. Si une fonction n'est pas possible, le dire et proposer une solution.
- Jamais de clé, jeton ou identifiant Spotify dans le dépôt : utiliser `local.properties`, ignoré par Git.
- Ne pas redessiner les logos des services : utiliser les fichiers de `prototype/logos/`.

## Choix proposés (à confirmer avec Roby au premier échange)
- Kotlin et Jetpack Compose.
- minSdk 28 : nécessaire pour `setLockTaskFeatures` et `DynamicsProcessing`.
- Media3 / ExoPlayer pour les fichiers du téléphone, Spotify App Remote et Web API pour Spotify.
- Visuel chrome : AGSL (`RuntimeShader`) à partir d'Android 13, OpenGL ES en dessous. Le shader GLSL est dans la maquette (constante `FS`).

## Ordre de travail
1. Preuves techniques sur le vrai téléphone : égaliseur appliqué à Spotify, puis verrouillage.
2. Écran Lecture avec fichiers locaux.
3. Son, File, Réglages.
4. Connexion Spotify.
5. Mode soirée complet.
