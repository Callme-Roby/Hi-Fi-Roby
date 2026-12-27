# Cahier des charges

Reprend les décisions de Roby pendant la maquette. En cas de doute, la maquette fait foi.

## Mise en page
- Usage principal : téléphone en paysage, posé. Le portrait est aussi pris en charge.
- Paysage : pochette à gauche, panneau à droite, navigation centrée en bas de l'écran.
- En paysage, la pochette et le panneau forment un bloc centré : même marge à gauche de la pochette et à droite du panneau, sur tous les écrans. La place de la caméra est compensée de l'autre côté. Cette consigne remplace la maquette.
- Fond en dégradé, nom de l'enceinte Bluetooth en haut à gauche, dans la couleur d'accent.
- Sélecteur Pochette / Visuel centré au-dessus de la pochette.
- Source du son (logo et nom, ou picto téléphone) en bas à gauche de la pochette.
- Hors de l'écran Lecture, un petit lecteur condensé (mini pochette, nom, lecture/pause) est à gauche de la navigation. Il ne doit jamais décaler la navigation.
- En portrait, ce lecteur devient une barre pleine largeur. Cette consigne remplace la maquette :
  - Place : 8 dp de marge à gauche et à droite, 8 dp au-dessus de la navigation. Fond #36373A, coins de 10 dp, marge intérieure de 8 dp.
  - Contenu : pochette de 44 dp (coins de 6 dp), titre en gras (16 sp) et artiste (14 sp, #B4B4B2) sur une ligne chacun, coupés par « … », puis lecture/pause à droite (zone de 48 dp, icône de 28 dp).
  - Ligne de progression de 3 dp, collée en bas de la barre, dans la couleur d'accent : 0 % au début du morceau, 100 % à la fin. Elle suit les coins arrondis, avance de façon fluide, s'arrête en pause, et n'est qu'indicative.
  - La barre reste masquée sur l'écran Lecture, et le bas des listes reste accessible en défilant.
  - En paysage, le lecteur reste compact, sans ligne de progression.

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
- Mode Auto : suit le genre du morceau en cours. Fichiers du téléphone seulement : Spotify ne donne pas le genre.
- Avec Spotify comme source, les mêmes réglages agissent sur Spotify, et la page dit si c'est vraiment le cas.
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
- Sorties à bloquer aussi : le geste du bas vers le haut (accueil, applis récentes), et les volets du haut (notifications, réglages rapides), à gauche comme à droite.
- Blocage renforcé : un service d'accessibilité, activé par l'hôte, referme les volets et ramène Socle. Il ne lit pas l'écran, et laisse passer les appels.

## Réglages
- 12 couleurs d'accent et une couleur libre.
- 4 thèmes avec logo : Spotify, Deezer, SoundCloud, YouTube.
- Application de musique : Spotify, Deezer, SoundCloud, YouTube Music, Téléphone.
- Toggles actifs : fond à 30 % d'opacité de la couleur d'accent.

## Spotify, une interface par type de compte
- Le type de compte vient de Spotify, jamais d'une supposition. S'il change pendant l'écoute, l'interface suit.
- Gratuit : lecture, pause et suivant selon ce que Spotify permet, sans aléatoire ni répétition. Dans File, on lance une playlist, Spotify choisit l'ordre.
- Premium : tous les boutons. Dans File, on ouvre une playlist, on choisit un titre ou on l'ajoute à la file.
- Non vérifié (pas d'identifiant Spotify) : mêmes boutons que le compte gratuit, et le choix de la musique se fait dans Spotify.
- Le type de compte s'affiche près du titre. Rien n'est posé sur la pochette de Spotify.
- Pendant la soirée, si les sorties sont bloquées, rien n'ouvre Spotify.

## Hors périmètre
- Fondu entre les morceaux : Roby le règle dans Spotify.
