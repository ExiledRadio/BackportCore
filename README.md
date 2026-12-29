[![Backport Family](https://media.forgecdn.net/attachments/2272/93/github-banner-v3-png.png)](https://www.curseforge.com/minecraft/mc-mods/backport-core)

# Backport Core

**Want to add your own things?** [Examples](docs/examples/README.md) of recipes, items, structures, enchantments, armor trims and more, each with a zip
to start from.

A Forge 1.12.2 library for the update backports. Its one block is today's jigsaw block, for operators. It holds what the backports share:

- **Vanilla's textures as the newest installed backport's version has them**: 1.14's Texture Update to begin
  with, then each later version's retextures up to that one (1.17's ores with Caves & Cliffs Backport, and so
  on), with a switch back to 1.12.2's look (`textures.modernTextures` in `config/backportcore.cfg`). Resource packs you pick,
  and mods that change a vanilla texture on purpose, still win over it.
- **Threaded chunk rebuilds**: blocks the server changes near you (a kelp column breaking, crops, pistons)
  are rebuilt on the chunk builder threads instead of stalling the frame, as current vanilla's "Chunk
  Builder" setting does (`rendering.blockUpdates`; `NEARBY` is 1.12.2's rule). Not needed, and inactive,
  with OptiFine, Celeritas, Vintagium or Nothirium.
- **Moving worlds over** from another mod's copies of the same blocks: on demand, or automatically when that
  mod has been removed, keeping each block's facing, contents and the rest.
- **Hiding duplicates** when two mods add the same block.
- **Planning structures on modded terrain**: vanilla, superflat, OTG, Biomes O' Plenty, RTG and the 1.18-height
  generators, ground and sea floor alike.
- **Today's structure files** read into 1.12.2 blocks, structures scattered the way today's game scatters
  them, and finding the nearest of a kind. Jigsaw structure mods' `data/` folders generate as they are, from a
  mod jar or a structure pack in `config/backportcore/structures/` ([docs/PORTING_STRUCTURES.md](docs/PORTING_STRUCTURES.md)).
- **Each update's look and feel** up to the newest installed backport: options screens, F3, chat, menus, loading
  screens, splashes, wording. Core owns every piece not tied to one backport's content, so each backport looks like
  its version on its own ([docs/PRESENTATION.md](docs/PRESENTATION.md)). Modpacks can pick a version to look like
  with no backport of it installed: [docs/LOOK_VERSIONS.md](docs/LOOK_VERSIONS.md), with screenshots of each.
- **A custom title panorama** for a mod or modpack, drawn the way the look version draws its own
  ([docs/CUSTOM_PANORAMA.md](docs/CUSTOM_PANORAMA.md)).
- **Single features** at any look: Toggle Sneak, F3 + F4, the locator bar and more, each on or off by itself
  ([docs/FEATURES.md](docs/FEATURES.md)).
- **1.13's waterlogging** for the backports' blocks and vanilla's, built in and at every height (Fluidlogged API's instead when it is installed). See [docs/WATERLOGGING.md](docs/WATERLOGGING.md).
- **1.14's player poses**: the swimming pose and crawling with their 0.6-block box and low eyes, sent to other
  players, drawn lying along the swim (armor included), with the camera easing to the new height; and the
  movement hooks a backport's swimming rules use.
- **Vanilla's creative tabs** for the backports' blocks and items, each next to its vanilla neighbor as 1.19.2
  lists it. The backports have no tabs of their own.
- A **trade registry**, **smithing upgrades** and a table of which backport owns each shared block.

A coremod of its own for its hooks (every patch in `docs/PATCHES.md`; each does what vanilla does until a
backport or the newest installed version turns it on). No Mixin. Required on the client and the server by every backport that uses it. Waterlogging is built in
(1.7.0). [Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) 3.3.3 or later is optional:
installed beside it (never bundled), it does the waterlogging instead, and worlds move between the two.

## Building

```bash
./gradlew build
```

`build/libs/Backport-Core-<version>.jar` is the release jar (reobfuscated); `BackportCore-<version>-dev.jar` is what the backports
compile against. After a change, `./gradlew build copyToDependents` copies the dev jar into the `deps/`
folder of the backports listed in `gradle/dev-copies.gradle`. Forge is pinned at 14.23.5.2847 (see `gradle.properties`); don't raise it.

Self-tests, headless: `./gradlew runServer -Pselftest` compiles `src/selftest` in, runs the tests on a dedicated
dev server (port and world in `eclipse/server.properties`), logs `SELFTEST DONE pass=N fail=M` and stops. Delete
that world (`level-name`) first for a fresh one. Never `cleanRunServer` (it deletes `eclipse/`), and build again
afterwards: a run task leaves an unobfuscated jar in `build/libs`.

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

API for the backports: [docs/API.md](docs/API.md).

Not affiliated with Mojang. Licensed MIT.
