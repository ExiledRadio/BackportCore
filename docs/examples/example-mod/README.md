# Example mod

A complete Forge mod for 1.12.2 that uses Backport Core. Each class shows one thing and works without the others.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/example-mod.zip)

## You need

Java 8 (a JDK, not only a JRE). Gradle gets the rest: Forge, and Backport Core 1.9.2 from CurseForge.

## Build it

```
gradlew build
```

The first time takes some minutes. The mod is `build/libs/BackportExample-1.0.0.jar`. Put it in `mods` next to Backport Core and MixinBooter.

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

## Make it your own

1. Change `backportexample` to your mod's id: in `ExampleMod.java`, `mcmod.info`, and the folder names under `assets` and `data`.
2. Change the package `com.example.backportexample`, and `group` and `archivesBaseName` in `build.gradle`.
3. Delete the classes you don't need, and their lines in `ExampleMod.java`.

To make your mod work without Backport Core too, write `after:backportcore` in place of `required-after:...`. Then only touch
classes that use Core when `Loader.isModLoaded("backportcore")` is true. A class with `@Mod.EventBusSubscriber` loads by itself, so take
that line off and register the class yourself after the check.

All of Core's API: [docs/API.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md).

---
Tested on Backport Core 1.9.2, in a game with every backport. [All examples](../README.md)
