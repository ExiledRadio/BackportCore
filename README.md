[![Backport Family](https://media.forgecdn.net/attachments/2272/93/github-banner-v3-png.png)](https://www.curseforge.com/minecraft/mc-mods/backport-core)

# Backport Core

Backport Core is a Forge mod that lets Minecraft 1.12.2 use data packs, resource packs and structures made for newer versions, and gives it
the menus, waterlogging and rules those versions brought. It is also the library of the Backport family, a mod for each update from 1.13 to
26.4, which need it on the client and the server.

## Where to go from here

**You play.** Get it from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/backport-core), alone or with the backports you like.
[SETTINGS.md](docs/SETTINGS.md) explains the settings screen, [FEATURES.md](docs/FEATURES.md) the single features you can switch on, and
[TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) what the "Backport check" lines in the log mean.

**You make a modpack, data pack or resource pack.** Start from the [examples](docs/examples/README.md): recipes, items, structures, dimensions,
enchantments and more, each with a zip to change into your own. Then:

* [DATA_PACKS.md](docs/DATA_PACKS.md) and [RESOURCE_PACKS.md](docs/RESOURCE_PACKS.md): what is read, and where to put it
* [PORTING_STRUCTURES.md](docs/PORTING_STRUCTURES.md): structures from today's structure mods and packs
* [LOOK_VERSIONS.md](docs/LOOK_VERSIONS.md): the menus and textures of any version, with pictures of each
* [CUSTOM_PANORAMA.md](docs/CUSTOM_PANORAMA.md): your own title screen
* [CRAFTTWEAKER.md](docs/CRAFTTWEAKER.md), [COMMANDS.md](docs/COMMANDS.md) and [COMPATIBILITY.md](docs/COMPATIBILITY.md)

**You make a mod.** The [example mod](docs/examples/example-mod/) builds by itself and shows the main parts, one class each.
[API.md](docs/API.md) has the rest: waterlogging, player poses, trades, structures, wood sets, tags, loot and settings pages.

**You want to change Core itself.** [CONTRIBUTING.md](docs/CONTRIBUTING.md) shows how Core starts, where things are, and how to add a patch or a
data pack feature. [PATCHES.md](docs/PATCHES.md) lists every change Core makes to the game's own classes.

## What is in it

* **Data packs** from 1.13 to 26.x: recipes, loot, advancements, tags, functions, enchantments, structures, biomes and dimensions, for the
  whole game or for one world.
* **Resource packs** made for newer versions, their shaders and item models included.
* **Each version's look**: textures, menus, F3, chat and loading screens, up to the newest backport installed or the version a pack picks.
* **Waterlogging** at every height, built in; also lava, other mods' liquids and flowing water, when turned on. [Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) 3.3.3 or later
  is optional and does it instead when installed ([WATERLOGGING.md](docs/WATERLOGGING.md)).
* **Player poses**: 1.13's swimming and 1.14's crawling, with their boxes and animation.
* **Structures** of the backports, placed as today's game places them, on vanilla terrain and on that of OTG, Biomes O' Plenty and RTG.
* **What the backports share**: who registers a block that two of them need, trades, creative tabs, boats, game events, and moving a world
  over from another mod's copies of the same blocks.
* **Faster chunk updates**: blocks that change near you are redrawn on the chunk builder's threads.

It is a coremod with no Mixin. A patch that belongs to a newer version does what 1.12.2 does until a backport or a setting asks for it.

## Building

You need a **JDK 8** (`JAVA_HOME` has to point to it), about 3 GB of free memory, and a network connection for the first build, which downloads
Gradle 4.9, Forge, the mappings and a few mods to compile against. Forge stays at 14.23.5.2847: later builds are not published in the form
this Gradle plugin reads, and a jar built with 2847 runs on 2860.

```bash
./gradlew build
```

| File in `build/libs` | For |
|---|---|
| `Backport-Core-<version>.jar` | playing |
| `BackportCore-<version>-dev.jar` | compiling a backport against it |
| `BackportCore-<version>-api.jar` | compiling another mod against the waterlogging classes only |

## Testing

The self-tests run inside a dedicated server without a window. The server only starts after you accept
[Minecraft's EULA](https://aka.ms/MinecraftEULA). Read it, then make its folder and two files once:

```bash
mkdir -p eclipse
echo "eula=true" > eclipse/eula.txt
echo "max-tick-time=-1" > eclipse/server.properties
```

The second file keeps the server's watchdog from ending a long test. Then:

```bash
./gradlew runServer -Pselftest=all -PselftestOnly=patches    # quick: one group
./gradlew runServer -Pselftest=all                           # everything
```

The log ends with `SELFTEST DONE pass=<n> fail=<n>`, each failure has a line with `SELFTEST FAIL`, and the server stops by itself. Good to know:

* The names of the groups are printed by `./gradlew selftestGroups -Pselftest=all`; separate several with commas.
* Use a new world for a full run: delete `eclipse/world` first. Blocks left by an earlier run make tests fail.
* If port 25565 is taken, add a line `server-port=25566` to `eclipse/server.properties`.
* If nothing happens after the server starts in Git Bash on Windows, run `export JAVA_TOOL_OPTIONS=-Dterminal.jline=false` first.
* Run `./gradlew build` again before you use a jar: a test run leaves one with the tests in it.
* Never run `cleanRunServer`. It deletes the whole `eclipse` folder.

## The family

| Mod | Version it backports | Source |
|---|---|---|
| Backport Core | the library | this repository |
| Update Aquatic Backport | 1.13 | [UpdateAquaticBackport](https://github.com/ExiledRadio/UpdateAquaticBackport) |
| Village & Pillage Backport | 1.14 | [VillagerBackport](https://github.com/ExiledRadio/VillagerBackport) |
| Buzzy Bees Backport | 1.15 | [BuzzyBeesBackport](https://github.com/ExiledRadio/BuzzyBeesBackport) |
| Nether Update Backport | 1.16 | [NetherUpdateBackport](https://github.com/ExiledRadio/NetherUpdateBackport) |
| Caves & Cliffs Backport | 1.17 and 1.18 | [CavesCliffsBackport](https://github.com/ExiledRadio/CavesCliffsBackport) |
| Wild Update Backport | 1.19 | [WildUpdateBackport](https://github.com/ExiledRadio/WildUpdateBackport) |
| Trails & Tales Backport | 1.20 | [TrailsAndTalesBackport](https://github.com/ExiledRadio/TrailsAndTalesBackport) |
| Tricky Trials Backport | 1.21-1.21.11 | [TrickyTrialsBackport](https://github.com/ExiledRadio/TrickyTrialsBackport) |
| Game Drops Backport | 26.1-26.4 | [GameDropsBackport](https://github.com/ExiledRadio/GameDropsBackport) |
| Dynamic Trees - Backport | Dynamic Trees add-on | [DynamicTreesBackport](https://github.com/ExiledRadio/DynamicTreesBackport) |

## License

MIT, see [LICENSE](LICENSE). Not an official Minecraft product, and not approved by or associated with Mojang or Microsoft.
