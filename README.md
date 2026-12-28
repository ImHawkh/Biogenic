<p align="center"><img src="src/main/resources/biogenic_logo.png" alt="Biogenic" width="360"></p>

Biogenic is a tech mod about waste for Minecraft 1.21.1 with NeoForge. Turn trash into biogas and biogas into power, sort items on conveyor belts, recycle metal and grow your own diamonds.

## Features

- **Biogas Digester**, **Gas Power Plant** and **Incinerator**: multiblocks in the size you want, bigger ones produce more
- **Shredder**, **Dismantler**, **Metal Recycler**, **Diamond Press** and **Growth Chamber**, with two speed upgrades
- **Conveyor Belts**, **Waste Scanner** and **Waste Collector**
- **Gas Pipes** and **Power Cables** in three tiers, **Gas Tank** and **Battery**
- Uses FE, so it shares power with other mods such as Mekanism
- Optional support for JEI and Jade

## Installation

Put the jar into the `mods` folder. It is needed on both the server and the client.

## Building

Needs Java 21.

```
./gradlew build
```

The jar ends up in `build/libs`. `./gradlew runClient` starts the game with the mod, `./gradlew runGameTestServer` runs the tests.

Textures, models, recipes and other data are generated. Change `tools/textures.mjs` or `tools/data.mjs` and run them with Node.js instead of editing the files.

## Bugs and feedback

Tell me on [Discord](https://discord.gg/4pJggAurTP).

## License

[MIT](LICENSE)
