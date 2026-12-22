# Protostar

Un mod tech pour Minecraft (Fabric). Tu pars d'un petit générateur à charbon, et tu finis par allumer **ta propre étoile** au-dessus de ta base.

![Une petite usine, la nuit](docs/images/factory.png)

> Mod en cours de développement. Les trois premiers paliers, **Étincelle**, **Pression** et **Magnétisme**, sont jouables.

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
- **Tuyaux et réservoirs** : on voit ce qui coule.
- **Jetpack à hydrogène** : voler, planer, ou s'écraser sur les monstres dans une onde de choc.

## Palier 3 : Magnétisme

![Le minerai voyage tout seul, du coffre au trieur](docs/images/magnetism.png)

- **Rails magnétiques** : les objets glissent vraiment d'un coffre à une machine, et montent, tournent, se croisent. Rien ne part sans destination, rien ne se perd.
- **Trieur à résonance** : le semblable attire le semblable. Colle-lui des coffres, chacun attire ce qu'il contient déjà.
- **Tablette de liaison** : un clic sur un câble lie toute l'usine. On voit ensuite l'état de chaque machine, et on la règle de loin.
- **Gant à gravité** : attraper une créature, un objet ou un bloc, le balancer, le lancer. Un coffre garde son contenu, et un creeper reste un creeper.

![Un creeper au bout du gant](docs/images/gravity_glove.png)

## Versions

Minecraft 26.4.1, Fabric Loader 0.20.1 ou plus, Fabric API, Java 25. Compatible avec les mods qui utilisent Team Reborn Energy.

## Compiler

```
./gradlew build        # le mod est dans build/libs
./gradlew runClient    # lance le jeu avec le mod
```

Les textures sont dessinées à la main, pixel par pixel, dans [tools/textures](tools/textures), puis converties avec `java tools/TextureGen.java`.
