# Décisions

Une entrée par choix qui engage la suite. La plus récente en haut.

## Phase 2 : Pression (22/12/2026)

- **Un seul moteur pour câbles et tuyaux** (`BlockNetwork`, `NetworkManager`, `ConduitBlock`). Un nouveau réseau dit seulement ce qu'il déplace. Rien n'est stocké dedans.
- **Plusieurs fluides passent dans les mêmes tuyaux** sans se mélanger : chacun va vers la machine qui l'accepte. Débit : 100 mB par tick pour un réseau.
- **Une cuve vide ne se remplit que par les machines, une à la fois**, et seulement si aucune cuve contenant déjà ce fluide n'a de place. Sinon deux cuves vides prenaient le même gaz et l'électrolyseur se bloquait. Une cuve ne se déverse jamais dans une cuve vide (sauf réglage des faces). Une « cuve » est ce qui rend ce qu'on y met.
- **Les gaz sont des fluides sans bloc** (`GasFluid`). L'hydrogène est rose, comme en vrai, partout (`FluidColors`).
- **Les cuves suivent les règles de l'énergie** : capacité augmentée par module, surplus gardé si on le retire, contenu gardé si on casse la machine.
- **Le mode de face Fluides est en dernier dans `FaceMode`** : les sauvegardes retiennent la position dans la liste. Ne jamais réordonner cette liste, ni celles de `MachineStatus` et `MachineKind`.
- **L'oxygène en trop s'échappe**, volontairement : sinon il bloquerait la production d'hydrogène.
- **La pompe n'épuise pas l'eau qui se renouvelle**, et prend la lave bloc par bloc, le plus loin d'abord (256 blocs explorés au maximum).
- **La centrifugeuse déséquilibrée est trois fois plus lente.** Les entonnoirs servent d'abord le bras le plus léger, donc une usine automatique s'équilibre seule.
- **Jetpack :** le client déplace le joueur, le serveur brûle le carburant à partir des touches qu'il reçoit déjà. Le carburant est écrit toutes les 10 ticks pour limiter le réseau.
- **Sensations du jetpack validées en jeu le 22/12/2026** : ne plus toucher à la poussée, à la vitesse ni à l'inertie sans demande.
- **Plus d'atterrissage facile au jetpack** (décision de l'utilisateur, 22/12/2026) : la chute n'est oubliée qu'une fois vraiment freinée (moins de 0,5 bloc par tick). Un coup de moteur au dernier moment ne suffit plus, c'est le coussin payant qui rattrape. La façon de voler ne change pas.
- **Vol stationnaire :** la vitesse lue en fin de tick a déjà subi la gravité et le frottement. Il faut les annuler avant de corriger, sinon le joueur dérive vers le haut.
- **L'électrolyseur ne mesure que 13 px de haut, ses deux colonnes montent à 16** : de loin, c'est la seule machine avec un dôme rose et un dôme bleu.
- **L'acier clair (`polished`) est réservé à ce qui tourne ou plonge dans un liquide**, pour se détacher de la coque sombre.
- **L'eau garde une lumière de 10 dans les machines, les hublots des tuyaux de 8 (13 pour la lave)** : on lit une usine la nuit sans que les tuyaux deviennent des lampes.

## Phase 1 : Étincelle (22/12/2026)

### Machines

- **Une classe de base, `MachineBlockEntity`.** Énergie, objets, faces, modules, sauvegarde, synchronisation et raison d'arrêt y sont. Une machine simple n'écrit que son travail (`work`) et ce qu'elle doit retenir (`saveWork` / `loadWork`).
- **`MachineKind` décrit chaque machine** : cases, limites d'énergie, faces et modules permis. Le menu et l'écran, uniques pour toutes, s'en servent des deux côtés.
- **Les machines ont de l'inertie** (`PoweredMachineBlockEntity`). Elles montent en régime, et ralentissent au lieu de s'arrêter quand l'énergie manque. C'est leur identité : garder ce principe.
- **Le générateur plein ne brûle rien.** Le feu couve et la chaleur baisse lentement.
- **Une machine tombe quel que soit l'outil**, et même dans une explosion : elle transporte de l'énergie et des objets qui ne doivent jamais être perdus.
- **Retirer un module de capacité ne perd pas d'énergie** : le surplus reste, mais plus rien n'entre.
- **Le voyant attend 8 ticks** avant de changer, pour ne jamais clignoter.

### Faces

- **Un seul mode par face** (Libre, Entrée, Sortie, Énergie, Fermée), une seule couleur partout. Tout est Libre par défaut : un débutant peut ignorer ce réglage. Les fluides et les gaz ajouteront des modes à cette liste.
- **Les faces sont relatives à l'avant**, pour que copier et coller garde un sens.

### Câbles

- **Un réseau ne contient pas d'énergie.** Il la déplace directement des générateurs vers les machines, puis le reste vers les batteries. Couper un câble ne peut donc rien perdre.
- **Débit de 160 E/t pour tout un réseau.** En orange, il est saturé.
- **Les réseaux ne sont reconstruits que si un câble apparaît ou disparaît.** Un bloc voisin chargé plus tard prévient aussi le câble.
- **Mesure :** 200 machines et 2 025 câbles actifs coûtent environ 1 ms par tick (`FactoryBenchmarkGameTest`, budget de 5 ms).

### Observatoire

- **Les étoiles sont des progrès du jeu** (`Stars`) : la progression par joueur, la sauvegarde et le multijoueur sont donc gérés par Minecraft.
- **`Crafting` écrit chaque recette une seule fois**, pour le jeu et pour les pages de l'Observatoire. Si un pack de données change une recette, la page garde l'ancienne.
- **La carte est offerte à la première connexion**, et la touche O ouvre l'Observatoire sans elle.
- **L'étoile du joueur dort au centre de la carte** : c'est le but du mod, toujours sous les yeux. Le palier 1 compte pour un septième de son éveil. Chaque palier suivant doit la réveiller un peu plus, jusqu'à l'allumage.

### Rendu

- **Ce qui brille n'a pas de côté sombre** : `shade_direction_override` dans les modèles, `glowingBox` dans les animations.
- **Les couleurs de la chaleur sont dans `HeatColor`.** Le blanc bleuté est réservé au plasma et aux étoiles.
- **Deux sons au maximum par type de machine**, les plus proches.

### Pièges rencontrés

- Les arguments de commande viennent de `net.minecraft.commands.arguments`, pas de Brigadier.
- `preRemoveSideEffects` vide les conteneurs au sol : il est neutralisé, sinon le contenu serait dupliqué avec le butin.
- Ne jamais remettre un avancement à zéro parce que la recette n'est pas encore en mémoire : c'est le cas juste après un chargement.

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
- **Le contrat Minecraft (EULA)** a été accepté par l'utilisateur pour les tests locaux (`run/eula.txt`, non versionné). Ne pas l'accepter automatiquement dans `build.gradle`.

### Pièges rencontrés

- Dans un test client, ne jamais bloquer avec `join()` sur un chargement : le jeu n'avance plus. Utiliser `context.waitFor`.
- `TestScreenshotOptions.withSize` ne redimensionne pas l'interface. Utiliser `context.getInput().resizeWindow` une fois au début.
