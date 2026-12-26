# Cahier des charges

Reprend les décisions de Roby pendant la maquette. En cas de doute, la maquette fait foi.

## Mise en page
- Usage principal : téléphone en paysage, posé. Le portrait est aussi pris en charge.
- Paysage : pochette à gauche, panneau à droite, navigation centrée en bas de l'écran.
- Fond en dégradé, nom de l'enceinte Bluetooth en haut à gauche, dans la couleur d'accent.
- Sélecteur Pochette / Visuel centré au-dessus de la pochette.
- Source du son (logo et nom, ou picto téléphone) en bas à gauche de la pochette.
- Hors de l'écran Lecture, un petit lecteur condensé (mini pochette, nom, lecture/pause) est à gauche de la navigation. Il ne doit jamais décaler la navigation. En portrait, il est centré au-dessus.

## Lecture
- Titre, artiste, barre de progression, aléatoire, précédent, lecture/pause, suivant, répéter, volume.
- En paysage, le bas du lecteur s'aligne sur le bas de la pochette.

## Visuel
- Ordre de priorité : boucle vidéo du morceau si elle existe, sinon chrome liquide.
- Chrome liquide : distorsion sur tout le carré, reflets chromés, grain marqué. Pas de forme isolée au centre.
- Mouvement lent et identique en pause et en lecture. Il ne réagit pas au son.
- Couleurs : jusqu'à quatre dominantes lues dans la pochette. Sans pochette, prendre la couleur d'accent (proposition, à confirmer).

## Son
- Égaliseur activable, mode Simple (3 réglages) ou 10 bandes, annuler.
- Profils fournis, profils personnels à enregistrer et supprimer, préréglages par genre.
- Mode Auto : suit le genre du morceau en cours.
- Bass boost activable avec intensité.
- Valeurs des préréglages : constantes `PRE` et `GEN` de la maquette.

## File
- En paysage, le titre « File d'attente » s'aligne sur le haut de la pochette et le défilement commence là, avec un espace libre au-dessus.
- À droite du titre, la playlist en cours dans la couleur d'accent. La toucher descend aux playlists.
- En descendant : la file, puis la recherche de titres, puis les playlists. Elles restent visibles quelle que soit la source.
- Depuis la recherche : lire tout de suite ou ajouter à la file.

## Soirée
- L'hôte choisit ce que les invités peuvent faire : changer de morceau, toucher à l'égaliseur, sortir de l'application (bloqué par défaut).
- Bloquer les notifications, volume maximal.
- Verrouillage par code à 4 chiffres. Seul le code met fin à la soirée. Cinq essais ratés : 30 secondes d'attente.
- Verrouillé : Réglages inaccessibles.

## Réglages
- 12 couleurs d'accent et une couleur libre.
- 4 thèmes avec logo : Spotify, Deezer, SoundCloud, YouTube.
- Application de musique : Spotify, Deezer, SoundCloud, YouTube Music, Téléphone.
- Toggles actifs : fond à 30 % d'opacité de la couleur d'accent.

## Hors périmètre
- Fondu entre les morceaux : Roby le règle dans Spotify.
