# Décisions

Une entrée par choix qui engage la suite. La plus récente en haut.

## Version 0.1.5 : réservoirs et batteries qui se relient (23/12/2026)

- **Le contenu reste toujours dans chaque bloc.** Un groupe (`Bank`) ne possède rien : il répartit. Casser, soulever, faire exploser ou décharger la moitié d'un groupe ne peut donc rien perdre ni créer.
- **Liquides par couches, du bas vers le haut ; gaz et énergie en parts égales.** Le partage se fait tous les quatre ticks, seulement si quelque chose a bougé.
- **512 blocs au plus.** Le bloc de trop reste à part, et le dit.
- **Deux faces Libres qui se touchent se relient.** Toute autre couleur de face les sépare. La clé près d'un bord fait et défait ce lien.
- **Un réservoir qui se vide garde sa place** à côté d'un autre contenu : sinon l'eau d'une usine deviendrait de l'hydrogène au premier creux. Seul un réservoir neuf et vide rejoint son voisin.
- **Un réseau qui touche un groupe à dix endroits le sert une fois** (`Endpoint.owner`).
- **Le cadre est découpé en pièces** par le modèle du bloc, qui a six états « relié ». Les coins rentrants, qu'aucun bloc ne voit seul, sont fermés par le dessin animé.
- Pas encore fait : la vague de lumière qui court dans les batteries.

## Version 0.1.5 : l'eau polluée (23/12/2026)

- **Ni bouton de purge, ni torchère** : l'hydrogène en trop part dans l'eau par la Bouche de rejet, et l'eau s'en souvient (idée de l'utilisateur).
- **Un seau d'hydrogène en trop = un bloc d'eau contaminée, au plus.** L'électrolyseur ne rend qu'un seau de plus par bloc : on ne regagne donc jamais plus que ce qu'on a rejeté. L'oxygène et l'hélium ne salissent rien, sinon ils deviendraient de l'hydrogène.
- **L'eau propre dilue en permanence** : 0,2 goutte par bloc et par tick, et 3 % de seau cachés par bloc. Une mer de 6 000 blocs avale plus d'un électrolyseur, une mare de 100 presque rien. Plusieurs grilles se partagent la même eau.
- **Un vrai bloc de fluide** (`contaminated_water`), qui ne coule pas. `Slicks` retient les blocs de chaque grille : ils redeviennent propres trois jours après, du dernier au premier. Un bloc oublié redevient propre tout seul.
- **Une eau pleine n'accepte plus rien**, et le dit. Le joueur choisit : la pomper, la centrifuger ou la brûler.
- **La pompe vide toute la nappe**, tant que son tuyau trempe dans l'eau sale. Le bout du tuyau part en dernier.
- **Le lac en feu est fait de blocs de flammes** dessinés avec le terrain : aucune image à calculer en plus, et la lumière est vraie. Il est sauvegardé.
- **Une seule greffe côté serveur** (`ServerLevelMixin`), qui écoute sans rien changer : le jeu ne dit pas aux mods qu'une explosion, la foudre ou la lave vient de frapper. Côté client, une autre efface le mur entre l'eau propre et l'eau sale.
- **Gaz tonnant** : une minute à plein régime pour remplir la jauge, vingt secondes pour la vider, dix de sirène. Un comparateur lit la pression, un signal de redstone retient la machine : l'usine peut se surveiller seule.
- **La chambre à plasma refuse l'eau contaminée.** Pas encore fait : effet sur les champs, plantes ternes.

## Phase 8 : Cataclysme (en cours)

### Le dôme (`dome/`, 23/12/2026)

- **L'image choisie par l'utilisateur commande** : une salle fermée, sombre et immense, vue de l'intérieur. Coques presque noires, bandes de lumière, calottes de triangles, canons plus gros que le joueur.
- **129 blocs à poser, tout le reste se déplie.** Huit pieds à 56 blocs, une console sur l'ancre. Une côte (un objet) devient une arche de cent blocs en 8 s, un canon se glisse sur son affût, les passerelles poussent autour.
- **Les passerelles sont de vrais blocs, invisibles** (`dome_walkway`, incassable, sans butin). Leur forme se lit dans le plan du dôme au quart de bloc (`DomeWalk`) : le dessin et ce qui tient les pieds viennent des mêmes chiffres. Le dôme ne remplace jamais un bloc, reprend les siens quand il part, et se souvient de ceux qui dorment (`DomeIndex`).
- **Une seule maille de 100 000 coins, écrite une fois sur la carte graphique** (`DomeMesh`), avec sa lumière à elle : l'étoile, les bandes, l'air de la salle. Un petit mixin la dessine parmi les blocs pleins, avant ce qui est transparent. Mesuré : 54 à 67 images par seconde en 1080p, volets fermés, avec un trou noir de masse 100.
- **Les volets se ferment aussi à la main**, depuis la console : on peut s'enfermer avec son étoile quand on veut. Dedans, il n'y a plus de ciel. Sans énergie, ils s'ouvrent.
- **Autour d'une étoile normale, le dôme sert déjà** : elle se calme deux fois plus vite, glisse deux fois moins vite, et la réserve de 12 millions d'E paie quand l'ancre manque d'énergie.
- **La couronne reste vide** en son milieu (rayon 10), et rien n'approche à moins d'un bloc de la plus grosse géante. Un test le vérifie.
- **Près d'un dôme, la lumière ne se courbe que tout contre le trou** : plus loin, les murs de la salle restent des murs.

### L'explosion contrôlée (`Experiment`, 24/12/2026)

- **Le cœur de fer seul ne suffit plus.** Il faut une géante bleue, le dôme entier, la moitié de la réserve, et armer la console. Un cœur jeté sans cela revient, intact. Les trous noirs qui existent déjà continuent sans dôme.
- **La chance est écrite sur la console avant de commencer** : 5 % au pire, 60 % au mieux, 75 % avec les cinq renflements repoussés. Elle dépend de la masse, de la réserve et de la stabilité. Le tirage se fait quand le cœur tombe et se garde dans la sauvegarde : fermer le jeu n'y change rien.
- **Raté ne veut jamais dire cratère** : une pulsar (65 %), ou une explosion que le dôme contient au prix de l'étoile et de deux côtes (35 %).
- **La même mise en scène pour les trois fins** jusqu'à une seconde de noir : personne ne peut deviner.

### Le combat (`HoleFight`, `Laboratory`)

- **Le trou noir vient de naître et ne veut pas rester.** Trois vagues, trois verrous. Il glisse vers les côtes, il a faim, il crache des scories sur les canons, il frappe toute la salle. Quatre tempéraments tirés à la naissance changent l'ordre et la force.
- **Tout s'annonce, tout a une réponse** : la barre du dôme pousse depuis la côte qu'on regarde, n'importe quel objet jeté le nourrit, une scorie se casse, se fond ou s'arrache au gant, on s'accroupit sous une onde. Le serveur sait déjà où chacun regarde : la barre n'envoie rien.
- **Les règles sont des calculs purs**, sans monde ni horloge. Des joueurs automatiques les jouent à chaque compilation, avec un temps de réaction et des erreurs. En difficile, masse 80 : un bon joueur gagne 6 fois sur 10, un joueur moyen 1 sur 4, celui qui ne tient que la barre jamais, et ne rien faire perd en 32 s. À masse 100 : 4 sur 10 et 1 sur 14. À deux bons joueurs : presque toujours. Seul un humain dira si c'est dur ou injuste.
- **Perdu, il reste 30 secondes d'alarme** : ramené au centre, il se laisse reprendre et le combat continue. Sinon il s'échappe et dévore, comme avant.
- **Personne à moins de 96 blocs : tout attend**, puis cinq secondes de répit au retour.
- **Une côte arrachée n'est pas perdue** : elle passe par le registre du trou noir et ressort de l'autre côté.
- **Tenu ne veut pas dire tranquille** : au-dessus de 70 de masse, un sursaut toutes les six minutes, annoncé 30 s avant. La faim va deux fois plus vite qu'avant.
- **Une option pour tout le monde, `difficulty`** : `hard` par défaut, ou `normal`.
- **La barre du haut et la petite carte** disent la prise, les verrous, le danger et où regarder. La carte tourne avec les yeux : en haut, c'est devant soi.

### Le quasar (`Quasar`, `Precession`, 24/12/2026)

- **Ce n'est pas un stade de plus.** C'est le trou noir du joueur, gavé par une vraie usine sous un dôme entier. Il faut 80 de masse et 80 % de stabilité. Tant qu'il brille, tout ce qu'il mange part dans ses jets : éteint, il a exactement la même masse.
- **L'appétit compare ce qu'il mange à ce qu'il faudrait** : vingt objets légers par seconde à 80 de masse, vingt-cinq à 100. Plein pendant une minute, puis dix secondes de présage. L'hydrogène aide de moitié au plus : l'énergie du quasar ne peut donc pas le nourrir seule. Sous un dôme entier, l'ancre avale par bouchées de huit au lieu d'un objet toutes les demi-secondes, sinon aucun rail ne suffirait.
- **Énergie : huit fois le même trou au plus chaud**, 62 400 E/t à 80 de masse, 72 000 à 100, 100 800 serré à fond. Les lentilles prennent leur part, la console boit le reste et le rend par ses côtés tant qu'il brille, sans jamais toucher à la moitié de sa réserve.
- **On peut toujours l'arrêter sans danger.** Sans nourriture, il s'éteint en 30 secondes et son axe ne penche plus. Personne à moins de 96 blocs, monde fermé ou morceau de base endormi : il s'éteint aussi.
- **Son axe tourne comme une toupie et penche de plus en plus.** À 6° il lèche la couronne, et une alarme sonne 8 secondes avant toute casse. Au-delà de 10° il tranche une côte. À la troisième, le jet tombe.
- **La tranchée reprend les règles des cratères** : rien de ce qui contient quelque chose n'est touché, elle commence après les pieds du dôme et ne dépasse jamais la zone annoncée.
- **La dernière chance est à la barre.** L'anneau seul ne suffit plus : il faut la tenir levée 18 secondes sur les 30 de l'alarme, et s'accroupir quand il frappe. La purge marche toujours. Sans accidents dans la configuration, il s'éteint simplement.
- **Joueurs automatiques, en difficile, seuls à la barre et nourris par l'usine** : à 80 de masse, personne à la barre perd en 28 s, un joueur moyen tient environ 2 min 40, un très bon 5 minutes une fois sur deux. À 100, un très bon tient environ 4 minutes.
- **Les jets sont un ruban tourné vers l'œil, peint comme un cylindre** (`star_jet.fsh`) : cœur blanc, gaine qui tourne, nœuds de lumière irréguliers, air éclairé autour. Ils sont dessinés plus près et plus petits au-delà de l'image : on les voit de toute la dimension. Mode simplifié : deux bandes croisées. Ils s'amincissent près des yeux et suivent les réglages de flash.
- **Le disque passe au blanc bleuté**, la salle est inondée de lumière et la nuit devient un crépuscule bleu jusqu'à 640 blocs, volets fermés ou non : le jet sort par la couronne.
- **Pendant le présage**, la poussière et les objets au sol s'élèvent, toute musique s'arrête et la zone de danger s'affiche. L'axe reste droit huit secondes après l'allumage, le temps du film.
- **Un éclat par minute tenue** (`QuasarShards`), lancé hors du dôme sur un sol solide. Il brille, ne disparaît jamais, et une étoile le recrache. Il n'a pas encore d'usage : il est prévu pour la phase 9.
- **Le jet emporte** tout ce qui entre dedans, vivant ou non, jusqu'à 250 blocs au-dessus du trou, et le laisse redescendre en douceur. Il pousse le corps, jamais le jetpack.
- **Le record de chaque trou noir** (durée et énergie) est gardé avec lui et se lit en survolant l'étoile de l'Observatoire.
- **Une constellation secrète de trois points** apparaît après le premier quasar. Elle ne compte ni dans le total, ni pour la fin (`WholeSky.SECRET`).
- **Pas fait** : le point brillant dans le ciel des autres dimensions et la réponse du trou blanc en Aphélie.

### La musique du combat (`FightMusic`, `QuietMusic`)

- **Elle suit le danger, pas une horloge** : un pouls d'abord, les basses quand il bouge, les cordes sous la moitié de la prise, les cloches sous le quart, le chœur à chaque verrou. Pendant l'alarme, elle retient son souffle, et le klaxon recule. Puis une fin, ou l'autre.
- **Un piano sous son étoile, presque rien près d'un trou noir** : trois minutes de calme avant la première fois, puis toutes les douze à vingt minutes. Tout ce qui arrive les fait taire. L'option `starMusic` coupe le tout.

### Observatoire

- **Une huitième constellation, le Cataclysme**, avant la Singularité, qui reste au zénith. Le total passe à 91 points. Aucun ne demande un coup de chance précis, et les joueurs qui avaient tout allumé gardent leur ciel.

### Tailles

- **Une seule formule** : `rayon = base + pente × masse`, deux nombres par stade (`StarStage`). Une géante fait jusqu'à 80 blocs de large. L'énergie, le champ et la nourriture dépendent de la masse : l'équilibre n'a pas bougé.
- **Toutes les explosions suivent** : cratère, boule de feu, onde, bruit et durée partent du rayon (`StarFury`, `Collapse.slowness`). La plus grosse géante creuse à 89 blocs de l'ancre et 39 de profondeur. La plus petite étoile : 14 et 6.
- **Grand veut dire lent.** Une géante tourne quatre fois moins vite qu'une braise. La vitesse dépend du stade, jamais de la taille du moment : l'image sauterait.
- **Plus de grains, jamais des grains plus gros.** Les pixels et les cellules gardent leur taille en blocs, donc une géante en a des milliers.
- **Tout se mesure depuis la surface** : une lentille ou une forge déjà posée ne perd jamais son étoile parce qu'elle a grandi.
- **La bouche d'un trou noir est son ombre et son disque**, plus une boule autour : à sa nouvelle taille, elle aurait mangé la base. Rien n'est attiré à moins de 8 blocs au-dessus de l'ancre.
- **Les étoiles déjà allumées grandissent au chargement** (format 3). Elles reçoivent au moins 50 % de stabilité, une alarme en cours s'arrête, et le joueur est prévenu avec la nouvelle zone. Rien de ce qui se trouve sur leur place n'est touché.
- **Il faut plus de place** : 42 blocs de vide autour du centre pour une géante, 45 pour un trou noir, 160 blocs entre deux nouvelles étoiles.
- **L'alarme avance tant que quelqu'un est à moins de 96 blocs de la zone**, et non de l'ancre : sinon, fuir assez loin aurait suffi à l'arrêter.

### Grands cratères

- **Un chunk à la fois** au-delà de 45 blocs de portée, anneau après anneau. Les joueurs reçoivent ce qui a changé par groupes de huit chunks (`DugPayload`) : seulement les tranches touchées et leur lumière. Les petits se creusent toujours bloc par bloc.
- **Creuser ne coûte plus rien à l'image** : 111 à 157 images par seconde pendant que le plus grand cratère s'ouvre, sans son nuage. Avant, des chunks entiers étaient renvoyés des dizaines de fois.
- **Le nuage est maintenant ce qui coûte** : une dizaine d'écrans pleins de fumée, les uns derrière les autres. Mesuré en 1080p sur un portable (Ryzen 5 5500U), pour la plus grosse géante : 25 à 42 images par seconde pendant une dizaine de secondes, 12 à 28 avant. Le dessiner deux fois plus petit, puis l'agrandir, est gardé pour la finition.
- **Les bosses de la fumée sont lues dans une petite image de nombres** (`puff_noise.png`), et une boule trop proche rapetisse au lieu de se trouer : trouée, elle ne cachait rien.
- **Les longs ticks du serveur sont des pauses de Java**, pas la pelle : 35 à 49 ms au pire, 161 avant.
- **Une étoile qui remplit l'écran**, dans les mêmes conditions : 65 à 71 images par seconde pour une géante, 60 pour une naine jaune.
- **Le plan d'abord, la pelle ensuite.** Le fond de chaque colonne est calculé sur les premiers ticks, dans la même limite de temps que le reste.
- **La roche et la terre deviennent de la poussière après 48 piles.** Tout le reste est rendu, comme avant. Une colline entière aurait fait des milliers de piles par terre.
- **Une pièce de pylône retombée dans la zone est rendue en objet.** Avant, elle protégeait la colonne sous elle.
- **Le cœur explose une seconde fois** dans les grosses explosions, et un voile de lumière reste dans le ciel. Il n'y a pas de deuxième flash quand les flashs sont coupés.

### Aphélie, un monde à part (`aphelia/`)

- **Une dimension à elle** (décision du 23/12/2026), et non plus un coin de l'overworld : tous les trous noirs, de tous les mondes, y mènent. Elle est livrée avec le mod, rejoint les anciennes sauvegardes, et le jeu n'affiche aucun avertissement : Fabric tient les données d'un mod pour stables.
- **Son terrain a son propre générateur.** Le bruit du jeu fait des collines et des grottes. Il ne sait pas pencher un continent, casser une vague ni laisser une route ouverte. Toute la forme est dans `AphelionShape`, sans une seule classe du jeu : on peut la dessiner et la vérifier sans lancer Minecraft. Un chunk demande environ 1 ms.
- **La Plaie, les Continents brisés, la Mer de Verre.** Une chaussée de dalles va toujours de la Plaie à la Faille, à 1 200 blocs, sans saut de plus de 3 blocs. Un test la parcourt à pied dans dix mondes.
- **La seule sortie est la Faille.** Elle rend chacun près du trou ou de la cicatrice par où il est venu, hors du danger, ou à son lit. Sa ligne se voit de partout, l'horizon brûle derrière elle, et une boussole la montre.
- **Une cicatrice reste** là où un trou déchaîné s'est éteint. Elle ramène en Aphélie. Un fil d'espace la recoud et n'est pas consommé, sauf si quelque chose attend encore de l'autre côté.
- **Le vide n'a pas de fond** : ce qui tombe revient du ciel, au-dessus de l'endroit quitté. 8 dégâts pour un joueur, aucun pour le reste. Les affaires d'un mort ne disparaissent jamais.
- **Pluie de débris** : toutes les 2 à 5 minutes, une traînée, une ombre pendant 3 secondes, un petit cratère. Jamais à moins de 16 blocs d'un bloc que la nature n'a pas mis là : le générateur sait exactement ce qu'elle a mis.
- **Un « plafond » dans les données** (`has_ceiling`) : c'est la seule façon propre de n'y avoir ni pluie ni orage. Rien d'autre n'en dépend, sauf les cartes, qui y sont illisibles.
- **Les dalles les plus lointaines sont peintes sur le ciel** : la distance d'affichage ne les cache donc pas.

### Les trous blancs (`hole/`)

- **Chaque trou noir a son trou blanc** au-dessus de la Plaie, avec sa place réservée. Il rend dans cet ordre : les vivants, qui descendent doucement, ce qui a un contenu, les objets, rangés dans des tonneaux, puis le sol, qui devient les Remparts. Un col reste ouvert devant la route.
- **Ce qui vole n'est qu'une image** : la vraie chose ne quitte le registre qu'à l'instant où elle est posée.
- **Les poissons et les axolotls reviennent dans leur seau**, dans un tonneau : il n'y a pas d'eau en Aphélie.
- **Les Remparts soulèvent qui s'y trouve** au lieu de l'emmurer, et rien n'y réagit en revenant : ni charge, ni redstone, ni sable.
- **Ce qui ne peut pas revenir aujourd'hui attend sans bloquer le reste** (bloc d'un mod retiré, ligne abîmée). Aphélie se rendort alors, et le trou blanc réessaie toutes les 10 minutes.
- **Rien ne ressort avant que l'autre monde ait été enregistré sans lui.** Deux dimensions ne s'écrivent jamais en même temps sur le disque : sans cette attente de quelques secondes, un plantage entre les deux pouvait tout doubler. 48 plantages différents sont testés.
- **Un trou blanc garde son monde éveillé** : une dimension sans joueur s'endort après 15 secondes.
- **Il se ferme** trois jours après que son trou noir a disparu, s'il n'a plus rien à rendre. Jamais devant quelqu'un, et le dernier reste.

### Le trou déchaîné (`Devourer`)

- **Il n'explose plus : il descend et mange**, une gorgée toutes les 2 secondes, du centre vers le bord. De 1 min 30 à 3 minutes, jusqu'à 100 blocs de l'ancre. Coffres, machines et créatures compris : le registre garde tout.
- **Jamais touchés** : les blocs incassables, les terrains protégés avec leurs animaux et leurs cadres, l'ancre d'une autre étoile allumée. Et un bloc qui refuse d'être sauvegardé : il reste en place, le repas continue.
- **Cadres et tableaux partent un peu avant leur mur**, dans le registre, quelles que soient les règles du monde sur les objets lâchés. Si les dégâts au terrain sont désactivés, ils restent.
- **Il vit dans les notes de son registre**, pas dans son ancre, qu'il mange aussi. Un monde fermé en plein repas reprend au même endroit. Si le monde a été enregistré avant l'accident, l'accident n'a pas eu lieu.
- **Les joueurs passent**, sans une égratignure, avec une boussole vers la Faille. Les créatures sauvages aussi, dans un trou calme. Ce qui appartient à quelqu'un est toujours recraché.
- **Un repas à la fois par dimension** : l'alarme d'un autre trou s'arrête 10 secondes avant la fin, et attend.
- **Mesuré** : le plus gros repas avale 639 000 blocs en 1,4 seconde de travail, répartie sur 3 minutes, à 6 ms au plus par tick hors pauses de Java.

### Cinématiques (`cinema/`, `client/cinema/`)

- **Un film est un petit fichier texte** dans `assets/protostar/cinema` : des plans, et pour chacun plusieurs chemins de caméra. Tout se compte depuis l'étoile ou le joueur : chacun voit sa propre base.
- **La caméra ne traverse jamais un bloc.** Chaque chemin est essayé avant, à l'endroit et en miroir. Si un seul plan n'a aucun chemin dégagé, il n'y a pas de film.
- **L'image suit l'événement, pas sa propre montre** : elle reste en phase même si le serveur ralentit.
- **Sans mixin** : la caméra regarde par un joueur imaginaire qui n'est dans aucun monde. Le vrai ne bouge pas, et il est redessiné à sa place.
- **Rien ne blesse celui qui regarde, ni la seconde d'après** (`Audience`). Seul le serveur ouvre cet abri, pour la durée du film au plus. Personne n'est pris au milieu d'un combat ou d'une chute.
- **S'accroupir une seconde passe le film.** Une mort, un autre monde, une étoile qui s'éteint ou un départ rendent la caméra tout de suite.
- **Options** : `cinematics` (`all`, `first`, `none`) et `cinematicBars`. Les secousses et les flashs suivent leurs réglages.

### Le registre d'un trou noir (`hole/`)

- **Rien de ce qu'un trou avale ne peut être perdu, même si l'ordinateur s'arrête.** Chaque trou a son fichier, `<monde>/protostar/ledger`, où l'on ne fait qu'ajouter des lignes. Une chose y est écrite avant de quitter le monde, et l'endroit où elle revient avant d'y être posée. Si l'écriture échoue, rien ne bouge.
- **Les chunks disent eux-mêmes où ils en étaient** (`ChunkMarks`) : la marque est enregistrée avec leurs blocs, dans la même écriture. Après un plantage, on compare au lieu de deviner. Un doute garde les deux exemplaires : une chose peut exister deux fois, jamais zéro.
- **Une ligne coupée ou abîmée ne perd qu'elle-même** : chacune a sa somme de contrôle, et la lecture reprend à la suivante.
- **Mesuré** : 700 000 blocs tiennent dans 2,7 Mo et se relisent en moins de 30 ms.
- **Eau, lave et feu partent en vapeur.** Une coupure de courant peut coûter la dernière seconde, comme pour le reste du monde.
- **Les tests rejouent les plantages** : quatre chunks enregistrés avant ou après, dans les seize combinaisons, un fichier coupé n'importe où, et un second plantage pendant la vérification.

### Musique (`client/music`)

- **Aucun enregistrement** : le mod calcule chaque son pendant qu'il joue. Une partition est un petit fichier texte dans `assets/protostar/music`.
- **Tout est en ré majeur**, même le danger, qui se joue sur ses notes sombres. Toutes les pièces viennent d'un seul thème.
- **`checkMusic` écoute à notre place** à chaque compilation : durée, clics, saturation, silences, fausses notes, et au moins 50 fois plus vite que le temps réel.
- **Pour écouter hors du jeu**, après une compilation : `java -cp build/classes/java/client tools/MusicRender.java`, puis `tools/out`.
- **« Allumage » se joue en jeu** (`Overture`), à chaque naissance d'étoile, film ou pas, pour qui est à moins de 128 blocs. Elle suit l'âge de l'allumage et non sa propre montre : 0,19 seconde d'écart au plus, mesuré, même en arrivant au milieu. La seconde de silence avant la naissance est écrite dedans. Si l'allumage échoue, elle s'efface en une demi-seconde. L'option `starMusic` l'arrête, et le volume est celui de la musique du jeu. Les autres pièces attendent leur moment.

### Carnet (`story`)

- **Quelques grands moments de chaque joueur sont gardés dans son propre fichier**, au plus 3 Ko chacun. Rien n'est envoyé à personne. L'option `memories` l'arrête.
- **Un seul dessin à la fois pour tout le serveur** : environ 0,16 ms par tick pendant quatre secondes.

## Phase 7 : Singularité (23/12/2026)

### Le trou noir

- **Un cœur de fer jeté dans une géante bien lourde et calme.** Le fer est ce qui arrête vraiment les grandes étoiles. Refusé, il est recraché entier, avec la raison.
- **Il ne maigrit jamais tout seul.** Forger ou purger sont les deux seules façons. C'est ce qui rend la forge utile, et le danger réel.
- **Son disque est sa nourriture.** Sans hydrogène, il s'éteint, et la nuit reste noire. Après 30 secondes sans rien, il a faim : 8 minutes plus tard, l'alarme sonne. N'importe quel objet jeté dedans le calme un moment.
- **Il mange tout, sans choisir** : chaque repas l'alourdit. Seules la matière exotique et l'étoile du Nether le calment vraiment. Ce qui appartient à quelqu'un est recraché, comme pour une étoile.
- **Sous une masse de 35, il redevient une naine jaune**, jamais une protoétoile. La forge rappelle ses pièces avant d'en arriver là.
- **Y plonger ne blesse pas** : un iris se ferme, et on ressort en Aphélie (phase 8).

### La lumière courbée (`client/lens`)

- **Le premier mixin du mod, un seul, côté client.** Le trou relit l'image du monde pour la courber : il doit passer après l'eau, les nuages et la transparence améliorée. Aucun événement de Fabric n'arrive aussi tard.
- **Rien ne peut faire planter le jeu ici** : si le mixin ne s'applique pas, si un shader ne compile pas ou si une erreur survient, l'aspect simplifié prend le relais.
- **Une vraie trajectoire, pas une image.** Chaque rayon est suivi autour du trou. Les arches au-dessus et au-dessous de l'ombre, et l'anneau fin, apparaissent tout seuls.
- **La scène derrière est supposée à 14 rayons du trou.** Avec la vraie distance, un trou lointain aurait retourné la moitié du ciel.
- **Loin du disque, une seule formule suffit** (`pass`) : les deux tiers des pixels ne suivent aucun rayon. Les matrices sont calculées trois fois par image, et non une fois par pixel.
- **Les traînées du disque sont une petite image** dessinée une fois (`DiscPicture`) : la carte graphique lit bien plus vite qu'elle ne calcule.
- **Mesure :** en 1080p, sur la puce graphique d'un portable (Ryzen 5 5500U), un trou qui remplit l'écran laisse 65 à 67 images par seconde. Sans trou : 129 à 143. Vu de loin ou en mode simplifié : environ 120.
- **`starBending`** (0 à 1) règle la courbure, avec l'option du jeu pour les effets de distorsion. À 0, il reste l'ombre et le disque.

### Matière exotique

- **Elle ne se forge qu'autour d'un trou noir.** Une recette de forge peut maintenant demander un stade, et dire ce que rapporte chaque tour osé.
- **Posée par terre, elle flotte** là où on l'a laissée.

### Portes (`gate`)

- **Une boule, donc aucun sens** : on entre par où on veut, on ressort en face, à la même hauteur, sans ralentir.
- **Une porte refuse plutôt que de perdre.** Tout est vérifié avant le premier geste : autre porte présente, entière, nourrie, sortie libre. Un refus ne coûte rien et dit pourquoi.
- **Tout le trajet depuis le tick précédent est regardé**, pas seulement la position : sous la Voile, on traverse la boule entre deux ticks.
- **Celui qui est repoussé doit sortir de la boule avant de réessayer.** Sinon, en reculant, il passait pour quelqu'un qui arrive de l'autre côté.
- **Les animaux suivent leur joueur** : apprivoisés et debout, ou au bout d'une laisse, qui reste attachée. Aussi quand il est à cheval ou en bateau.
- **Tout le monde passe, ou personne.** Le prix total et la sortie de chacun sont vérifiés avant de déplacer le premier. Un compagnon trop gros pour la sortie retient donc tout le monde.
- **Le gant prévient la liste des portes** : un cœur porté n'est pas un cœur cassé, mais il a bien quitté sa place.
- **Limite acceptée :** un plantage brutal entre deux sauvegardes de chunks peut perdre ou copier ce qui vient de traverser, comme avec les portails du jeu.
- **Un colis ne se trouve jamais entre deux portes** : il est pris ici et posé là-bas dans le même instant.
- **L'autre côté ne se réveille que pour quelqu'un.** Un ticket de 3 secondes, renouvelé tant qu'un joueur est à moins de 16 blocs. Rien de permanent.
- **Le nom d'une porte voyage dans son cœur** (`GateIndex`) : on peut la déplacer sans refaire le lien. Une copie reçoit un nouveau nom.
- **Ce qu'on voit dedans est une petite image**, 128 × 64 points aux couleurs des cartes du jeu, redessinée toutes les 20 secondes. Une vraie vue en direct aurait demandé d'envoyer l'autre monde à chaque joueur. La porte garde sa dernière image quand l'autre côté dort.

### Accident

Remplacé par le trou déchaîné de la phase 8 : il ne garde plus rien en mémoire, et ne broie plus rien.

### La fin

- **Quand les 91 points de l'Observatoire sont allumés, ils s'allument aussi dans le vrai ciel**, dans l'ordre, une note chacun. Le spectacle attend que le joueur soit dehors, et recommence s'il part au milieu.
- **S'accroupir le passe.** Dans les deux cas, les constellations restent là-haut chaque nuit, et un trou noir les courbe.

### Pièges rencontrés

- Les secousses du mod modifient la matrice de vue après l'extraction : la passe de lumière courbée lit la même, sinon l'image tremble à côté.
- Une entité qui change de dimension est une **nouvelle** entité, et sa laisse disparaît sans tomber.
- Un bloc lancé par le gant refuse tous les portails du jeu : les portes le laissent passer elles-mêmes, et changent l'endroit où il rentre s'il tombe dans le vide.
- Une dimension vide s'arrête après 15 secondes, même avec des chunks chargés : le ticket des portes la garde active.
- Dans un test, préparer une étape depuis une autre étape fait parfois planter le jeu : `Wait` tient sa propre liste.

## Phase 6 : Stellaire (22/12/2026)

### Les nouveaux stades

- **On choisit son stade en jetant une graine.** Il ne change jamais par surprise. Une graine refusée est recrachée entière, avec la raison.
- **Une naine jaune suffit pour finir le palier.** Géante et pulsar sont deux styles d'usine, pas des étapes obligatoires.
- **La géante bleue** donne beaucoup, demande quatre fois plus de champ et entre en éruption. Son centre monte avec sa taille : le bas reste toujours à 17 blocs au-dessus de l'ancre.
- **Le pulsar** ne garde pas sa masse : il faut le nourrir à la main. Sa vanne règle la vitesse de son faisceau, qui ne change que lorsqu'il pointe au nord, pour ne jamais casser un rythme.
- **`StarStage` porte tout ce qui change d'un stade à l'autre** : chaleur limite, couleurs, violence de la fin. Les autres nombres sont dans `StarBalance`. Le trou noir n'aura qu'à s'ajouter à la fin.
- **Pendant un changement (15 s), rien ne peut mal tourner** : la stabilité attend et l'anneau reste éveillé.
- **Format de sauvegarde 2.** Une étoile du palier 5 se charge telle quelle : les nouveaux champs sont facultatifs.

### Le rythme du pulsar (`Rhythm`)

- **Le faisceau n'est jamais envoyé.** Serveur et joueurs le calculent à partir de l'heure. Un message ne part que si la vitesse change.
- **Une lentille ouvre son iris de 4 à 10 ticks avant le faisceau**, par une impulsion de redstone. Sinon elle ne prend que 30 %. Elle émet elle-même un signal au passage : elles se réveillent l'une l'autre avec des répéteurs.
- **Ce que personne n'attrape secoue le pulsar**, sauf aux deux vitesses les plus lentes.

### Éruptions et gouttes

- **Annoncées 20 secondes avant, avec leur direction**, et jamais sans joueur à moins de 96 blocs.
- **Sans `starEruptions`, seules les éruptions spontanées disparaissent.** Un creeper, une TNT ou un accord de lentilles donnent toujours des gouttes : sans elles, plus d'acier stellaire.
- **Une étoile ne mange pas ses propres gouttes**, sauf si un joueur les lui rapporte.
- **Une goutte brûle mais ne tue que les monstres.** Elle vit 45 secondes, comptées en temps de jeu et sauvegardées.

### Forge stellaire

- **Les pièces ne quittent jamais la forge.** Ce qui vole est une image, calculée par chaque joueur. Tout se transforme en un seul tick, à l'atterrissage : rappel trop tôt, étoile nerveuse ou rechargement ne peuvent rien perdre ni doubler.
- **Pendant le vol, la forge ne se mine pas** et ses pièces sont verrouillées.
- **La nouvelle pièce garde les enchantements et le nom de l'ancienne.** Le verre des ampoules revient vide.
- **Ce que l'étoile doit déjà compte tout de suite** (`stabilityLeft`) : plusieurs forges ou marteaux à la fois la fatiguent, mais ne la font jamais craquer.
- **Après un rechargement, elle attend son étoile 10 secondes** avant de rappeler ses pièces.
- **Deux tours de plus** rendent chacun un acier stellaire, et fatiguent l'étoile de plus en plus.

### Armure stellaire

- **Le jetpack garde son propre code.** Accroché au plastron, il lui confie seulement son carburant : `JetpackFlight` ne voit pas la différence, et un test compare les deux vols pas à pas.
- **La Voile utilise le vol plané du jeu, sans composant `GLIDER`** : sinon chaque saut l'ouvrirait et couperait le jetpack. Elle passe par `EntityElytraEvents.CUSTOM`, vrai seulement quand le serveur la tient ouverte. Les deux moteurs ne tournent jamais ensemble.
- **L'énergie entre et ne sort pas** : une armure n'est pas une batterie de poche.
- **Rien n'est écrit sur l'armure plus d'une fois toutes les 10 ticks** : chaque écriture l'envoie à tout le monde.
- **Elle prend la couleur de son étoile**, même de loin, et devient grise si l'étoile s'éteint.
- **Le Regard n'agit que là où il fait vraiment sombre** : sous une étoile, la lumière mérite d'être vue.

### Marteau orbital

- **Il ne creuse jamais près de ce qui est construit** (tag `protostar:built` et tout bloc à contenu) : le sol reste alors intact, et le joueur est prévenu. Ailleurs, il ne touche que la roche de la lance et la peau du terrain (`hammer_clears`).
- **Chaque bloc et chaque créature demande la permission**, au moment du tir et encore à l'impact. Si son propriétaire est parti, il ne tombe que de la lumière.
- **Aucun paquet ne part du joueur** : le serveur sait déjà où il regarde. Seul le bouton relâché appelle la lumière : Échap, une autre fenêtre ou l'autre main l'annulent.
- **Se jeter en l'air avec lui ne tue pas** : la chute dans son propre trou est gratuite, comme après une charge de vent. Tomber plus bas fait mal.
- **Réglages :** `starEruptions`, `hammerBreaksBlocks`, `hammerHurtsPlayers`.

### Accidents

- **La même formule que la phase 5** (`StarFury`). La plus grosse géante creuse environ 35 blocs autour de l'ancre et 22 de profondeur, après une implosion, puis douze gouttes pleuvent dans le trou.
- **Le pulsar creuse un petit cratère et trois tranchées**, avec des faisceaux que plus rien ne tient. La zone peinte au sol en a exactement la forme.

### Rendu

- **Un seul shader pour tous les âges** : le numéro du stade voyage dans le même nombre que la chaleur (`StarMesh`), le format des sommets n'a pas changé.
- **Aucune lumière ne bat plus de deux fois par seconde** (`StarComfort.quickening`), et les nouvelles suivent `flashStrength`.
- **Sans flashs, le pulsar reste supportable** : faisceaux pâles et constants, et le paysage ne clignote pas à leur passage.

### Pièges rencontrés

- Une boule de feu peinte sur un carré plat se coupe en ligne droite contre le sol : `star_puff.fsh` écrit la profondeur d'une vraie boule.
- Le jeu dessine l'icône d'un casque sur la tête de son porteur, même avec un rendu maison : il faut refuser dans `shouldRenderDefaultHeadItem`.
- Un cube lumineux qui tourne s'assombrit par moments : le jeu ombre aussi ce qui brille, d'après la normale. `glowingBox` écrit donc toujours une normale vers le haut.
- Un joueur de test n'a pas de connexion qui tourne : ses attributs ne suivent son armure que si le test appelle `doTick`.

## Phase 5 : Allumage (22/12/2026)

### Anneau et ancre

- **Huit pylônes à 16 blocs, l'étoile 22 blocs au-dessus de l'ancre** : toute une base tient entre les deux. Les pylônes n'ont pas besoin de toucher le sol.
- **Tout est dans l'ancre.** Tant qu'une étoile brûle, elle ne se mine pas et résiste aux explosions, au Wither et au dragon. Les pylônes, eux, peuvent casser : cela passe par l'alarme habituelle.
- **Un anneau à moitié endormi fige tout** : masse, température, stabilité, compte à rebours. Un pylône dans un chunk endormi n'est jamais compté comme cassé.
- **Aucun chunk gardé éveillé en permanence.** Seuls l'allumage et l'effondrement tiennent leurs chunks, quelques secondes.
- **L'étoile ne passe pas par son chunk pour être vue** : `StarIndex` garde une image de chaque étoile par dimension, envoyée à tous les joueurs. L'ancre garde la vérité.

### L'étoile (`StarBalance`)

- **Trois équilibres, pas trois barres.** L'hydrogène décide de la masse où elle s'arrête, le réglage et la masse décident de sa température, le champ décide de sa stabilité. Des aiguilles montrent où tout cela va.
- **La plus petite étoile rapporte déjà un peu plus qu'elle ne coûte.** Une naine jaune de masse 100 vaut environ 45 générateurs.
- **La naine jaune se mérite** : masse 40 et 7 000 K, avec de l'hélium et une étreinte risquée, ou bien une masse de 69 sans hélium.
- **Un repas se digère lentement**, même un coffre entier : aucun saut de valeur.
- **Le format est versionné**, et un stade ou une phase inconnus se chargent quand même.

### Allumage (`Ignition`, `StarCues`, `StarShow`)

- **Le serveur ne dit que l'heure du début**, chaque joueur joue le spectacle seul. Celui qui arrive au milieu le rejoint où il en est.
- **Tout est payé en un seul tick, à la naissance.** Avant, tout est revérifié à chaque tick : si une pièce manque, rien n'est perdu.

### Ce qu'elle mange

- **Des fichiers de données** (`star_food`), connus aussi des clients pour les infobulles. `/reload` ne les relit pas : il faut relancer le monde.
- **Elle recrache ce qui appartient à quelqu'un** : boîtes et machines pleines, jetpack chargé, tablette ou clé réglée, animaux apprivoisés, sellés ou chargés d'un coffre, créatures nommées, en laisse ou en seau, villageois, trident, livres écrits, cartes. Les cadres et les tableaux ne sont jamais touchés.
- **Elle brûle, elle ne tue pas** : le joueur garde toujours un demi-cœur, feu compris. S'il meurt d'autre chose à côté, ses affaires sont marquées (`keepsake`) et l'étoile n'y touche jamais.
- **Un clic rapide ne range dans l'ancre que ce qui nourrit vraiment l'étoile** : un objet précieux n'y part jamais par erreur.

### Lumière

- **La lentille partage, elle ne multiplie pas.** Ajouter des lentilles permet d'aller plus loin, pas de gagner plus. Un rayon perd un dixième à chaque relais.
- **Une étoile qui éclaire son ancre se tient toute seule** : c'est voulu, et mérité.

### Accident

- **30 secondes d'alarme, toujours entières** (choix du joueur, 23/12/2026, 75 avant) : lâcher l'étoile la sauve en 10 secondes, la purger tout de suite, et la plus grande zone se quitte en 16 secondes de course. Le conseil affiché compte le temps qui reste : il ne propose jamais ce qui serait trop lent.
- **Le compte à rebours attend** : il repart de zéro si l'anneau dort, si personne n'est à moins de 96 blocs, ou après un rechargement. La purge marche jusqu'au bout.
- **Une alarme sans témoin attend, muette et sans éclairer** : ni compte à rebours, ni sirène, ni énergie gratuite.
- **Un vrai chaos, qui grandit avec l'étoile** (choix du joueur, 22/12/2026) : le terrain est vraiment détruit par défaut, `starTerrainDamage` l'interdit. Une seule formule, `StarFury`, donne le cratère, le feu, l'onde et le bruit à partir du rayon et du stade (`StarStage.temper`). Une étoile neuve creuse environ 12 blocs de large, la plus lourde naine 39.
- **Juste, parce que ça coûte cher** : la zone est chiffrée dans l'ancre avant l'allumage et pendant toute la vie de l'étoile, puis peinte en rouge au sol pendant l'alarme. Client et serveur suivent la même ligne (`StarFury.edge`) : rien n'est détruit au-delà. Des blocs arrachés peuvent y retomber.
- **Jamais détruits** : ce qui a un contenu, l'ancre, les pièces de multibloc, les blocs incassables, ce qui porte un cadre, les objets, les animaux apprivoisés. Une colonne s'arrête au premier bloc protégé : un coffre finit donc en haut de son pilier.
- **Creusé du centre vers le bord, et du haut vers le bas** (`Crater`) : rien ne reste suspendu. 4 ms par tick au plus, le reste attend. Les blocs rendent leurs objets en piles entières. Un arrêt au milieu pose d'abord ce qui est en main.
- **Les droits sont demandés** pour chaque bloc avec un joueur factice, et une fois par colonne à l'événement de casse de Fabric. Fabric n'a pas d'événement d'explosion à interroger.
- **Personne n'en meurt** (`Survivors`) : l'onde prend cinq cœurs au plus, jamais le dernier. Pendant 15 secondes, une chute ne blesse pas et le décor ne tue pas. Un monstre ou un autre joueur le peuvent encore. Personne n'est lancé vers le vide.
- **Les flammes du cratère sont des images.** De vraies flammes se seraient propagées hors de la zone, et auraient brûlé les objets à ramasser.
- **L'onde de choc épargne** objets au sol, cadres, porte-armures, véhicules, villageois et animaux apprivoisés. Avec `accidentDamage` désactivé, elle ne blesse personne et ne bouscule pas ceux qui sont à l'abri.
- **Les blocs qui s'envolent pendant l'effondrement n'ont pas quitté le monde.** Seules les images des joueurs le montrent, comme pour le sol qui se soulève autour du cratère. Un arrêt à ce moment-là n'a donc rien à réparer.
- **Les 8 têtes sont perdues, le haut des pylônes est arraché** et retombe en blocs autour. Un pylône au bord du trou part en entier.

### Rendu

- **Un vrai volume, pas une image tournée vers le joueur** : une boule découpée en pixels carrés, dessinée par nos shaders (`star.fsh`). Sous la croûte, une couche plus profonde glisse quand on marche : c'est ce qui donne la profondeur.
- **La lumière sur le paysage remplace la couleur du ciel** dans la table de lumière du jeu (`StarSky`), sans mixin et sans recalculer un seul chunk. Les grottes restent noires. Les monstres ne la voient pas, d'où `QuietNights`.
- **Au-delà de la distance d'affichage, l'étoile est dessinée plus près et plus petite** : à l'œil, c'est la même chose.
- **Mode simplifié** (`starQuality`) : aucun de nos shaders, choisi seul avec les graphismes rapides du jeu.
- **L'explosion suit seulement l'heure et l'étoile** (`StarBlast`) : aucune particule à retenir, et celui qui arrive au milieu voit la même chose. Le feu et la fumée sont des boules peintes sur des carrés, qui se cachent entre elles : pas de tri de transparence, et un seul dessin.
- **Confort** : `flashes`, `flashStrength`, `shakes`, `starLight`, et l'option du jeu qui cache les éclairs. Sans flashs, le spectacle est le même, mais la lumière met toujours au moins deux secondes à monter ou à descendre (`StarComfort`).
- **Les contours du fantôme ont leur version pour « Transparence améliorée »** : les lignes translucides du jeu n'en ont pas, et le jeu s'arrêtait en les dessinant.
- **Mesure :** une étoile et 8 lentilles coûtent 0,03 à 0,05 ms par tick, donc moins de 0,5 ms pour 8 étoiles et 64 lentilles. 200 objets posés à côté d'une étoile : 0,06 ms. Le plus grand cratère : 43 à 89 ms de travail en tout, répartis sur 4 secondes, 2 à 4 ms au pire dans un tick. En jeu, avec les débris et les objets, la première explosion d'une partie a eu des ticks de 32 ms au pire (Java chauffe), les suivantes restent sous 12 ms hors ramasse-miettes (`StarRingGameTest`, `StarReviewGameTest`, `StarBlastGameTest`, `BlastClientGameTest`).

## Phase 4 : Plasma (22/12/2026)

### Multiblocs (`multiblock/`)

- **Un plan est une liste de cases, dessinée en lettres** (`Blueprint`, `ChamberBlueprint`). Seules les cases dessinées sont regardées : le grand anneau de l'étoile ne coûtera pas plus cher. Le plan est le même vu des quatre côtés, donc il n'y a pas de sens de construction.
- **Tout le contenu est dans le cœur.** Les murs ne gardent rien. Casser un mur éteint le plasma, sans accident ni perte. Casser le cœur garde tout dans l'objet, comme pour les autres machines.
- **Les pièces préviennent le cœur quand elles changent.** En plus, quatre cases par tick sont relues à tour de rôle : une pièce retirée sans prévenir (commande, autre mod) est vue en moins d'une seconde.
- **Une moitié dans un chunk endormi : la chambre attend.** Un port refuse tout si son cœur dort.
- **Les ports sont les faces de la machine**, portées sur ses murs. Clé, copie, tablette, rails et panneau des faces marchent sans rien de spécial (`MachineBlockEntity.facePos`, `MachineAccess`).
- **Le fantôme ne demande aucun paquet** : le client compare lui-même le plan et le monde.
- **Clic avec une pièce en main sur le cœur ou sur un mur de la chambre incomplète : la pièce va à sa place.** Accroupi, le clic garde son effet habituel.
- **Un port cherche sa chambre une fois par tick au plus, tant qu'elle n'est pas complète.** Deux cœurs trop proches se disputent les mêmes murs : c'est la chambre complète qui gagne. Avant de se fermer, elle relit toutes ses cases.
- **Cœur en main, seul l'étage du bas est montré en blocs**, le reste en contours : sinon on construit dans le brouillard. Un bloc gênant est entouré de rouge, et dit ce qu'il faut à sa place quand on le vise.

### Chaleur (`HeatBalance`)

- **La chaleur est un équilibre, pas une barre.** Manette et fusion chauffent ; pertes, couronne et minerai refroidissent. Le minerai qui fond est donc un refroidisseur, et une chambre à court de minerai devient dangereuse.
- **Le thermomètre montre où la chaleur va se stabiliser** : on voit le danger avant qu'il arrive.
- **Au premier cran, la fusion chauffe moitié moins.** Sinon une chambre déjà très chaude continuait à monter à ce cran, qui doit rester toujours sûr.
- **Manette à zéro : plus d'hydrogène, donc plus de fusion.** Baisser la manette refroidit toujours la chambre. Dans les dernières secondes de l'alarme, seule la purge est assez rapide.
- **Une thermopile rend la moitié du prix de la chaleur qu'elle prend, jamais plus cher que le tarif normal.** Sans cette limite, chauffer avec des modules d'efficacité puis les échanger contre des modules de vitesse fabriquait de l'énergie.
- **Mesure :** 20 chambres en plein travail coûtent 0,15 ms par tick (`PlasmaGameTest`, processeur à pleine vitesse).
- **Le réglage `machineSpeed` ne change pas la chaleur** : l'équilibre reste le même sur tous les serveurs. Les modules de vitesse, eux, font absorber plus de chaleur au minerai.

### Accident

- **Jamais moins de 60 secondes entre la première alarme et la rupture**, même au plus chaud. Cinq façons de s'en sortir : manette, minerai, eau, redstone, purge.
- **La tension des aimants n'est pas sauvegardée.** Quitter le jeu trois secondes avant la rupture, puis revenir, redonne la minute entière.
- **Quatre vitres s'envolent et retombent en blocs**, avec l'entité du gant. Rien d'autre n'est touché. L'onde de choc prend trois cœurs au plus, jamais le dernier.
- **Sans joueur à moins de 48 blocs, la chambre se purge seule**, même si le dernier témoin part pendant l'alarme : personne ne pourrait y répondre.
- **L'onde de choc ne touche pas ce qui est accroché aux murs** : pour le jeu, pousser un cadre ou un tableau, c'est l'arracher.
- **Réglages :** `chamberAccidents`, `accidentDamage`, et `flashes` côté joueur.

### Lance à plasma

- **Aucun paquet** : le serveur vise avec le regard du joueur, et chaque client redessine le même rayon.
- **La roche ordinaire disparaît, le reste tombe fondu, sans jamais doubler** (tags `lance_vaporizes` et `lance_melts`) : la chambre garde son intérêt. Ce qui n'est dans aucun tag ne risque rien.
- **Elle met le feu avant de blesser** : c'est le jeu qui donne alors la viande cuite. Elle ne pose jamais de feu et épargne les animaux apprivoisés.
- **Ses dégâts ne comptent pas comme du feu** : un blaze les sent aussi.
- **La cadence appartient au joueur, pas à l'appui** : cliquer très vite ne cuit pas plus que rester appuyé.
- **Elle demande la permission avant de changer quoi que ce soit**, même pour allumer une TNT, et une seule fois par bloc visé : les mods qui protègent un terrain sont respectés.
- **Elle épargne les objets exposés** (ceux que personne ne peut ramasser), et ne fait fondre que la glace ordinaire et givrée. La glace compacte ou bleue disparaîtrait pour rien.

### Rendu

- **Le verre n'a que des pixels pleins ou vides** : un verre translucide masquerait le plasma derrière lui.
- **Tout ce qui est lumière est tourné vers la caméra** avant d'être dessiné : le jeu assombrit le dos des surfaces.
- **La lumière du cœur suit sa température**, pas le voyant.
- **L'anneau est torsadé et penche un peu**, avec des bords plus sombres que son cœur : vu par une fenêtre, on voit qu'il tourne et qu'il est creux.
- **Les cadres des vitres sont en acier discret**, le laiton reste aux coins : l'œil doit aller au plasma.
- **La lumière a son propre rendu, prêt pour l'option « Transparence améliorée »**, qui dessine en trois étapes ce qui est transparent.
- **Une chambre hors du champ de vision n'est pas dessinée**, et les filaments s'arrêtent à 28 blocs.

## Phase 3 : Magnétisme (22/12/2026)

### Rails

- **Contrairement aux câbles, les objets sont vraiment sur le rail.** Un colis (`Parcel`, 8 objets au plus) appartient à un seul bloc de rail, qui le sauvegarde et le fait tomber s'il casse. Il passe d'un rail au suivant en une seule étape : ni perte, ni copie.
- **Rien ne part sans destination.** Un colis ne quitte un coffre que si un autre en veut et a de la place, en comptant ce qui est déjà en route. Si la place disparaît pendant le trajet, il cherche ailleurs, sinon il attend au milieu du rail.
- **Ordre des destinations :** trieur qui reconnaît l'objet, puis machines, puis coffres. À égalité, chacun son tour.
- **Une face en Sortie pousse vers les rails, une face Libre ou Entrée reçoit.** Un coffre reçoit par défaut. Un coup de clé sur l'embout l'inverse (bleu : dépose, orange : prend), le ferme, ou sépare deux rails voisins.
- **Le chemin n'est cherché qu'au départ**, une fois par destination. Il n'est oublié que si une liaison entre deux rails change : un four qui s'allume ou une horloge de redstone à côté ne coûte rien.
- **Un plafond de travail par tick, mais jamais de recherche coupée en deux** (`RailNetwork`) : sinon un objet voulu par un trieur finissait dans un coffre ordinaire. Chaque coffre a son tour, et quand tout a été refusé, le réseau attend une seconde.
- **Un seul message réseau par trajet** : le client reçoit tout le chemin et anime le colis seul. Un second part seulement si le colis change de chunk ou de route.
- **Les joueurs ne reçoivent que l'extérieur d'un objet** (`ParcelView.image`) : une boîte pleine de livres dépasserait la taille d'un paquet. Le vrai colis garde tout.
- **Mesure :** 1 000 rails et 200 coffres très actifs coûtent entre 1,1 et 1,6 ms par tick. Avec 60 trieurs en plus et des voisins qui changent sans arrêt, entre 1,7 et 2,4 ms, contre 6,1 sans la mémoire des trieurs (`RailBenchmarkGameTest`), en plus de 0,8 ms environ pour les 200 machines et 2 025 câbles.
- **Laissé tel quel :** les 4 096 états du bloc de rail, et deux rails qui promettent la même case à deux colis (le second attend ou repart, rien n'est perdu).
- **Limite connue, la même que les entonnoirs du jeu :** si le serveur plante entre la sauvegarde de deux chunks voisins, un colis en train de passer de l'un à l'autre peut être perdu ou doublé.

### Trieur, tablette

- **Le semblable attire le semblable.** Sans réglage, chaque coffre collé au trieur attire ce qu'il contient déjà. Des exemples remplacent cette règle, et une famille (tous les lingots) peut répondre à un seul exemple (`ItemFamily`, à base de tags communs).
- **Le trieur retient une seconde ce que ses coffres attirent**, au lieu de les relire pour chaque colis. À l'arrivée, il revérifie pour de vrai.
- **Un exemple n'est que le type de l'objet**, sans contenu ni enchantement.
- **La clé vérifie aussi les droits sur le bloc voisin** : un rail posé hors d'une zone protégée ne règle pas la machine qui est dedans.
- **La tablette lie une machine, ou tout un réseau en un clic sur un câble, un tuyau ou un rail.** Portée de 128 blocs, chunks chargés seulement.
- **De loin, on règle mais on ne touche pas aux objets** : sinon les rails ne serviraient à rien.
- **Aucun paquet propre à la tablette ne va vers le serveur** : elle passe par les boutons de menu du jeu, et chaque clic est revérifié par `RemoteAccess`.

### Gant à gravité

- **Le serveur décide de tout.** Le client dit seulement « je tiens le bouton », « lance », « plus loin », « tourne ». Jamais ce qui est visé.
- **Garder le bouton enfoncé, comme pour un arc.** Le jeu gère alors seul le relâchement, le changement d'objet et la pose du bras.
- **Un bloc soulevé est une entité sauvegardée avec le monde** (`LiftedBlockEntity`), avec son contenu. Déconnexion, mort ou arrêt du serveur : il retombe et redevient un bloc. Sans aucune place, il tombe en objets, contenu compris, comme avec Toucher de soie : un gâteau entamé ou du sable suspect ne se ramassent pas.
- **Le vide et `/kill` ne détruisent pas un bloc soulevé.** Tombé dans le vide, il retourne là où il a été pris, même si l'endroit est déchargé. Avec `/kill`, il se pose là où il est.
- **Les droits sont ceux du dernier joueur qui l'a tenu**, même s'il a quitté le jeu (`FakePlayer` avec son identité).
- **`mobGriefing` est ignoré exprès** : c'est un joueur qui agit. Les bons contrôles sont `mayBuild`, `mayInteract` et l'événement de casse de Fabric.
- **Le mouvement est un ressort** : plus c'est lourd, plus ça traîne. L'élan est gardé quand on lâche.
- **Un creeper tenu n'explose pas.** Lancé contre quelque chose, il s'allume.
- **Refusés :** joueurs, boss, animaux des autres, objets exposés que personne ne peut ramasser, portes, lits, générateurs de monstres, blocs incassables (tags `protostar:glove_immune`), zones protégées, mode aventure.

### Réseaux, deux corrections valables aussi pour les câbles et les tuyaux

- **Un chunk peut rester en mémoire sans être sauvegardé.** Le réseau y prenait de l'énergie, qui revenait au chargement suivant. Il écoute maintenant `FULL_CHUNK_STATUS_CHANGE` et n'y touche plus.
- **Une machine qui s'annonçait pendant la recherche des voisins était oubliée** : la liste est maintenant vidée avant d'être lue.

### Rendu

- **Le magnétisme est violet partout** (`u U V Y` dans la palette) : rails, trieur, tablette, gant.
- **Les colis se voient de nuit** : au moins 12 de lumière, objets plats tournés vers la caméra, et des rails moins lumineux que le flash qui passe.
- **Le gant se porte comme une manche en vue extérieure.** Le faisceau part de l'endroit que donne la pose du bras : changer l'un oblige à changer l'autre (`GloveClient.hand`).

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
- **Le jetpack brûle six fois plus** (décision de l'utilisateur, 23/12/2026) : un plein de 8 seaux donne 40 s de poussée ou 2 min de vol stationnaire, et rattraper une chute mortelle coûte un dixième du réservoir. Même chose sous l'armure stellaire. Rien d'autre du vol ne change. `jetpackFuelUse` (0,1 à 5) règle la consommation sans nouvelle version. En échange, la panne ne surprend jamais : un bip et un message à 25 %, des bips et une jauge qui clignote sous 10 %, puis un moteur qui tousse pendant la dernière seconde.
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
