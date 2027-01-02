# Example mod

A complete Forge mod for 1.12.2 that uses Backport Core. Each class shows one thing.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/example-mod.zip)

## You need

Java 8 (a JDK, not only a JRE). Gradle gets the rest: Forge, and Backport Core 1.9.7 from CurseForge.

## Build it

```
gradlew build
```
On Linux and macOS: `./gradlew build`.

The first time takes some minutes. The mod is `build/libs/BackportExample-1.0.0.jar`. Put it in `mods` next to Backport Core.

To open it in IntelliJ IDEA: run `gradlew setupDecompWorkspace`, then open `build.gradle` as a project.

## What it shows

| Class | What it shows |
|---|---|
| [ExampleMod](src/main/java/com/example/backportexample/ExampleMod.java) | How to depend on Backport Core. Start here. |
| [ExampleBlocks](src/main/java/com/example/backportexample/ExampleBlocks.java) | A wall that looks and connects as today's do, and your blocks at the right place in the creative tabs |
| [BlockPedestal](src/main/java/com/example/backportexample/blocks/BlockPedestal.java) | A block that holds water, with a shape of several boxes |
| [BlockBronze](src/main/java/com/example/backportexample/blocks/BlockBronze.java), [ExampleCopper](src/main/java/com/example/backportexample/ExampleCopper.java) | Blocks that age like copper, scraping and waxing |
| [BlockListener](src/main/java/com/example/backportexample/blocks/BlockListener.java), [ExampleSounds](src/main/java/com/example/backportexample/ExampleSounds.java) | A block that hears what happens around it, as sculk sensors do |
| [ItemSpringBoots](src/main/java/com/example/backportexample/ItemSpringBoots.java) | Today's attributes: step height and jump strength |
| [ExampleSmithing](src/main/java/com/example/backportexample/ExampleSmithing.java) | A smithing table upgrade |
| [ExampleTrades](src/main/java/com/example/backportexample/ExampleTrades.java) | Trades for villagers and the wandering trader |
| [ExampleLoot](src/main/java/com/example/backportexample/ExampleLoot.java) | Changing mob, block and chest loot from code |
| [ExamplePlayerData](src/main/java/com/example/backportexample/ExamplePlayerData.java) | A number kept on each player, and a block tag |
| [ExampleWater](src/main/java/com/example/backportexample/ExampleWater.java) | Deciding which blocks a bucket can fill |

A mod can bring data files too, as in newer Minecraft: see
[src/main/resources/data](src/main/resources/data/backportexample/). Everything the pack examples do with files also works from there.

## See that it works

In a creative world with commands on:

| Part | Try this |
|---|---|
| Wall | `/give @p backportexample:marble_wall 16`. Place some in a row and a corner: they join up. Six marble also make six walls. |
| Creative tab | Marble, its wall and the bronze blocks stand among similar blocks, not at the end of the tab. |
| Pedestal | `/give @p backportexample:pedestal`. Right click it with a water bucket: it fills. Its outline follows its shape. |
| Bronze | `/give @p backportexample:bronze`, place it, then `/gamerule randomTickSpeed 3000`. It turns exposed, weathered and oxidized. Set it back to 3. With Caves & Cliffs Backport, an axe scrapes it and honeycomb waxes it. |
| Listener | `/give @p backportexample:listener`. Place it and open a chest within 8 blocks: a bell rings. |
| Spring boots | `/give @p backportexample:spring_boots`. Wear them: you walk up full blocks and jump higher. |
| Smithing | Iron boots and a slimeball in a smithing table (from one of the backports) make spring boots. With Trails & Tales Backport, a netherite upgrade template too. `/backporttweaks smithing minecraft:iron_boots` lists it. |
| Trades | With Village & Pillage Backport: put down a composter and `/summon villager` next to it. After some seconds it is a farmer. Some farmers sell 4 marble for an emerald. |
| Loot | In survival, a zombie drops 1 or 2 marble, a cow sometimes 1 to 3, and coal ore mined with a golden pickaxe gives torches too. |
| Player data | In survival, break 10 logs, stone or marble: a message counts them. |
| Water | A water bucket can't fill a chest. |

## Make it your own

1. Pick your mod's id, in lower case. Replace `backportexample` with it in all files (in IntelliJ IDEA: Ctrl + Shift + R). It is in the
   Java files, `mcmod.info`, the language file and the json files.
2. Rename the three `backportexample` folders the same way: in `src/main/java/com/example/`, `src/main/resources/assets/` and
   `src/main/resources/data/`.
3. Change `com.example` to your own package name, in the Java files and the folders. Change `group` and `archivesBaseName` in
   `build.gradle`, and the name in `ExampleMod.java` and `mcmod.info`.
4. Delete the classes you don't need, and their lines in `ExampleMod.java`. Most of the others use the blocks and items in
   `ExampleBlocks`, so put your own there.

To make your mod work without Backport Core too, write `after:backportcore` in place of `required-after:...`. Then only touch
classes that use Core when `Loader.isModLoaded("backportcore")` is true. A class with `@Mod.EventBusSubscriber` loads by itself, so take
that line off and register the class yourself after the check.

All of Core's API: [docs/API.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md).

---
Tested on Backport Core 1.9.5, in a game with every backport. [All examples](../README.md)
