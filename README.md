# Protostar

Un mod tech pour Minecraft (Fabric). Tu pars d'un petit générateur à charbon, et tu finis par allumer **ta propre étoile** au-dessus de ta base.

![Une petite usine, la nuit](docs/images/factory.png)

> Mod en cours de développement. Le premier palier, **Étincelle**, est jouable.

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

## Versions

Minecraft 26.4.1, Fabric Loader 0.20.1 ou plus, Fabric API, Java 25. Compatible avec les mods qui utilisent Team Reborn Energy.

## Compiler

```
./gradlew build        # le mod est dans build/libs
./gradlew runClient    # lance le jeu avec le mod
```

Les textures sont dessinées à la main, pixel par pixel, dans [tools/textures](tools/textures), puis converties avec `java tools/TextureGen.java`.
