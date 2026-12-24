# Protostar

Un mod tech pour Minecraft (Fabric). Tu pars d'un petit générateur à charbon, et tu finis par allumer **ta propre étoile** au-dessus de ta base.

![Une petite usine, la nuit](docs/images/factory.png)

> Mod en cours de développement. Les cinq premiers paliers, **Étincelle**, **Pression**, **Magnétisme**, **Plasma** et **Allumage**, sont jouables.

## Palier 1 : Étincelle

- **Générateur à foyer** : plus il est chaud, plus il produit. Quand la réserve est pleine, le feu couve et rien n'est gaspillé.
- **Broyeur à rouleaux** : double les minerais, et prend de la vitesse tant qu'on le nourrit.
- **Four à résistances** : cuit trois objets côte à côte.
- **Batterie** : une colonne de lumière, lisible de loin.
- **Câbles** : la lumière qui les parcourt montre l'énergie qui passe. Orange, ils sont au maximum.
- **Modules** : vitesse, efficacité, capacité et silence.
- **L'Observatoire** : une carte du ciel qui montre où tu en es et quoi faire ensuite. Touche `O`.

![L'Observatoire](docs/images/observatory.png)

![Une machine en panne explique pourquoi](docs/images/status.png)

Une machine arrêtée dit toujours pourquoi, et comment la relancer. Une machine cassée garde son énergie, son contenu et ses réglages.

## Palier 2 : Pression

![Électrolyseur, centrifugeuse et réservoirs](docs/images/pressure.png)

- **Pompe à tuyau** : descend jusqu'à l'eau ou la lave.
- **Électrolyseur** : sépare l'eau en hydrogène, le carburant de l'étoile, et en oxygène.
- **Centrifugeuse** : triple les minerais avec de l'oxygène. Il faut équilibrer ses deux bras.
- **Réservoirs et batteries** : collés, ils ne font plus qu'un. Une seule vitre, un seul niveau, et n'importe quel bloc sert tout le groupe.
- **Bouche de rejet** : relâche dans l'eau l'hydrogène en trop. Une grande eau le dilue, une mare devient rose. Elle brûle d'une rive à l'autre à la moindre flamme, et fait sauter l'électrolyseur qui la boit sans surveillance.
- **Tuyaux et réservoirs** : on voit ce qui coule.
- **Jetpack à hydrogène** : voler, planer, ou s'écraser sur les monstres dans une onde de choc.

## Palier 3 : Magnétisme

![Le minerai voyage tout seul, du coffre au trieur](docs/images/magnetism.png)

- **Rails magnétiques** : les objets glissent vraiment d'un coffre à une machine, et montent, tournent, se croisent. Rien ne part sans destination, rien ne se perd.
- **Trieur à résonance** : le semblable attire le semblable. Colle-lui des coffres, chacun attire ce qu'il contient déjà.
- **Tablette de liaison** : un clic sur un câble lie toute l'usine. On voit ensuite l'état de chaque machine, et on la règle de loin.
- **Gant à gravité** : attraper une créature, un objet ou un bloc, le balancer, le lancer. Un coffre garde son contenu, et un creeper reste un creeper.

![Un creeper au bout du gant](docs/images/gravity_glove.png)

## Palier 4 : Plasma

![Un anneau de plasma derrière le verre d'une chambre](docs/images/plasma.png)

- **Chambre à plasma** : ta première grande machine, faite de 55 blocs. Un fantôme montre où va chaque pièce, et un clic suffit pour la poser. Le minerai tourne dans l'anneau et donne **quatre lingots**, sans four.
- **La chaleur se pilote** : manette, minerai et couronne de refroidisseurs. Radiateurs, refroidisseurs à eau ou thermopiles : chaque couronne donne une autre chambre.
- **Trop chaud ?** L'alarme prévient au moins une minute avant. Sinon la chambre éternue : quelques vitres s'envolent, et rien n'est perdu.
- **Hélium** : au-dessus de 8 000 K, l'hydrogène fusionne, comme il le fera dans ton étoile.
- **Lance à plasma** : un rayon qui fond la roche, cuit ce qu'elle abat, et surchauffe si on insiste.

![La lance à plasma perce un mur](docs/images/plasma_lance.png)

## Palier 5 : Allumage

![Une naine jaune au-dessus d'une base, la nuit](docs/images/star.png)

- **L'anneau** : huit pylônes autour de ta base, et une ancre au milieu. Clique l'ancre avec les pièces, elles volent à leur place.
- **L'allumage** : 28 secondes. Les pylônes s'éveillent, le ciel s'éteint, le silence tombe. Puis la lumière. La première fois, la caméra te quitte pour tout te montrer (option `cinematics`).
- **Ton étoile est vivante** : nourris-la d'hydrogène, serre-la pour la chauffer, jette-lui ce que tu veux. Le charbon la nourrit, l'or la calme, le fer l'étouffe. Les creepers passent très bien.
- **De la braise à la naine jaune** : elle grandit jusqu'à 32 blocs de large. Sa couleur éclaire tout le paysage, et aucun monstre ne naît sous une étoile dorée.
- **Les lentilles stellaires** changent sa lumière en énergie et l'envoient en rayon, sans câble.
- **Et si elle s'échappe ?** 30 secondes d'alarme, la zone de danger peinte en rouge au sol, et trois façons de la rattraper. Sinon : boule de feu, onde de choc et cratère, d'autant plus grands que l'étoile était lourde. Tes coffres, tes machines et toi, vous survivez. Le terrain peut aussi être épargné, avec l'option `starTerrainDamage`.

![Une étoile oubliée, quatre secondes plus tard](docs/images/star_burst.png)

## Palier 6 : Stellaire

![Une géante bleue au-dessus d'une base](docs/images/blue_giant.png)

- **Géante bleue** : une graine au souffle de dragon, et ta naine jaune enfle, blanchit et bleuit, jusqu'à **80 blocs de large**. Il n'y a plus de ciel au-dessus de ta base. Elle donne énormément, et entre en éruption : attrape ses gouttes au vol.
- **Pulsar** : étouffe ton étoile avec du fer, puis jette-lui un peu de silence. Ses deux faisceaux balaient la nuit comme un phare. Des lentilles réveillées en rythme jouent une mélodie, et ne perdent rien.
- **Forge stellaire** : tes pièces font le tour de l'étoile et reviennent en météore, changées en acier stellaire.
- **Armure stellaire** : à la couleur de *ton* étoile. Elle boit sa lumière, te fait un bouclier et accepte des modules : jetpack, Voile, Regard, Traîne, Impact.
- **Marteau orbital** : vise une colline, l'anneau se referme, le ciel tombe. Il ne creuse jamais là où quelque chose est construit.

![Le faisceau d'un pulsar](docs/images/pulsar.png)

![Le ciel tombe](docs/images/orbital_hammer.png)

## Palier 7 : Singularité

![Un trou noir au-dessus d'une base](docs/images/black_hole.png)

- **Trou noir** : jette un cœur de fer dans une géante bleue, sous un dôme armé (palier 8). Elle s'arrête de battre, tombe sur elle-même, et le ciel devient noir. Puis les étoiles se mettent à glisser autour d'un point, et un anneau de feu s'allume. Il courbe vraiment la lumière derrière lui.
- **Il a faim** : tout ce que tu lui jettes s'étire, tourne et disparaît. Oublie de le nourrir, et il se détachera : il avale la colline par gorgées, ta base avec.
- **Rien n'est perdu** : tout ressort par un trou blanc en **Aphélie**, un monde en ruine : des continents arrachés, une mer changée en verre en pleine tempête, une lune cassée en deux. Toi aussi, si tu sautes dans le trou.
- **On en revient** par la Faille, au bout d'une route de dalles. Sa ligne brûle dans le ciel, on la voit de partout.
- **Matière exotique** : des pièces envoyées au bord du trou reviennent changées. Posée par terre, elle flotte.
- **Portes** : quatre griffes autour d'une boule de verre, avec l'autre paysage dedans. Relie deux bases par un fil d'espace, même dans un autre monde. Tes animaux, tes colis et tout ce que tu lances passent aussi.
- **Et quand tout est allumé**, sors, et regarde le ciel.

![Une porte ouverte sur une autre base](docs/images/gate.png)

![Il avale le terrain](docs/images/black_hole_accident.png)

![La route de la Faille, en Aphélie](docs/images/aphelion.png)

## Palier 8 : Cataclysme (en construction)

![Dans le dôme fermé, face à un trou noir](docs/images/dome.png)

- **Le dôme** : huit pieds autour de ta base, une console sur l'ancre. Donne une côte à chaque pied : elle se déplie en une arche de cent blocs. Puis viennent les passerelles, les escaliers, deux ascenseurs de lumière et huit canons plus gros que toi.
- **Ferme les volets** : ils claquent l'un après l'autre, et il ne reste que toi, la salle et ton étoile.
- **Il la tient avec toi** : elle se calme deux fois plus vite, et la réserve du dôme paie pendant les coupures de courant.
- **L'explosion contrôlée** : arme la console, jette un cœur de fer dans ta géante bleue, et repousse-la quand elle enfle. La chance est écrite avant de commencer. Puis tout s'éteint, et tu sauras.

![Sur la grande passerelle, pendant le combat](docs/images/combat.png)

- **Le trou noir se bat** : trois vagues, trois verrous. Tiens la barre et pousse depuis la côte que tu regardes, nourris-le quand il a faim, dégage tes canons, accroupis-toi quand il frappe. C'est vraiment dur seul, et bien meilleur à plusieurs. L'option `difficulty` propose un mode `normal`.

![Un quasar : le jet sort par la couronne du dôme](docs/images/quasar.png)

- **Le quasar** : gave un trou noir tenu dans son dôme, vingt objets par seconde, sans pause. Il devient blanc, et deux jets de lumière partent de ses pôles. C'est l'énergie la plus folle du mod, et elle se voit de tout le pays.
- **Son jet penche comme une toupie.** Tiens la barre : à dix degrés, il tranche une côte. À la troisième, il tombe. Coupe la nourriture, et il s'éteint toujours sans danger.
- **Chaque minute tenue** lance un éclat dans le ciel. Et si tu voles dans le jet, il t'emporte.
- **Une musique qui suit le danger**, et un piano, parfois, sous ton étoile.

## Versions

Minecraft 26.4.1, Fabric Loader 0.20.1 ou plus, Fabric API, Java 25. Compatible avec les mods qui utilisent Team Reborn Energy.

## Compiler

```
./gradlew build        # le mod est dans build/libs
./gradlew runClient    # lance le jeu avec le mod
```

Les textures sont dessinées à la main, pixel par pixel, dans [tools/textures](tools/textures), puis converties avec `java tools/TextureGen.java`.
