# Décisions

Une entrée par choix qui engage la suite. La plus récente en haut.

## Phase 0 : Socle (21/12/2026)

- **Énergie : Team Reborn Energy 5.0.0, sans API interne.** Compilée pour 26.1 mais fonctionne en 26.4.1 : transferts, annulations, recherche sur un bloc et sauvegarde dans un objet sont couverts par `EnergyApiGameTest`. Elle est embarquée dans notre jar.
- **Modèles 3D : `BoxModel` (datagen).** On décrit des boîtes en Java, sans UV à écrire : chaque face montre la partie de la texture située à sa position. Un seul dessin 16×16 habille tout un modèle.
- **Coque de machine : trois niveaux de relief.** Équerres de laiton à fleur du bloc, poutres d'acier en retrait de 0,5 px, panneau émaillé en retrait de 1,5 px. Toute machine reprend cette ossature et remplace les panneaux par ses pièces.
- **La coque est `noOcclusion`**, sinon les parties en retrait seraient noires. Environ 126 faces par bloc : à surveiller en performances si un joueur en pose des milliers.
- **Joints sombres derrière les poutres.** Sans eux, on voit à travers un mur par la fente entre deux coques. Garder ce principe pour toute machine à bords en retrait.
- **Pas de couleur chaude sur la coque hors laiton.** Les cœurs lumineux sont réservés aux machines en marche, pour qu'on les repère d'un coup d'œil.
- **Emblème du mod : un noyau tenu par un anneau.** Sur l'icône et gravé sur la coque.
- **Textures et icône dans `src/client/resources`**, textes dans `src/main/resources` : le serveur et les tests ont besoin des textes, pas des images.
- **Traductions écrites à la main**, pas générées. `ContentGameTest` vérifie que les deux langues ont les mêmes clés et que chaque objet a un nom.
- **Le contrat Minecraft (EULA)** doit être accepté à la main pour lancer un serveur local (`run/eula.txt`, non versionné). Ne pas l'accepter automatiquement dans `build.gradle`.

### Pièges rencontrés

- Dans un test client, ne jamais bloquer avec `join()` sur un chargement : le jeu n'avance plus. Utiliser `context.waitFor`.
- `TestScreenshotOptions.withSize` ne redimensionne pas l'interface. Utiliser `context.getInput().resizeWindow` une fois au début.
