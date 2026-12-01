[![Backport Family](https://media.forgecdn.net/attachments/2272/93/github-banner-v3-png.png)](https://www.curseforge.com/minecraft/mc-mods/backport-core)

# Backport Core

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
- **1.13's waterlogging** for the backports' blocks, through Fluidlogged API when it is installed.
- **1.14's player poses**: the swimming pose and crawling with their 0.6-block box and low eyes, sent to other
  players, drawn lying along the swim (armor included), with the camera easing to the new height; and the
  movement hooks a backport's swimming rules use.
- **Vanilla's creative tabs** for the backports' blocks and items, each next to its vanilla neighbor as 1.19.2
  lists it. The backports have no tabs of their own.
- A **trade registry**, **smithing upgrades** and a table of which backport owns each shared block.

A coremod of its own for its hooks (every patch in `docs/PATCHES.md`; each does what vanilla does until a
backport or the newest installed version turns it on). No Mixin. Required on the client and the server by every backport that uses it. Waterlogging needs
[Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) 3.3.3 or later (installed beside
it, never bundled); without it everything else works and the backports' blocks stay dry.

## Building

```bash
./gradlew build
```

`build/libs/BackportCore-<version>.jar` is the release jar (reobfuscated); `-dev.jar` is what the backports
compile against. After a change, `./gradlew build copyToDependents` copies the dev jar into each backport's
`deps/` folder. Forge is pinned at 14.23.5.2847 (see `gradle.properties`); don't raise it.

Self-tests, headless: `./gradlew runServer -Pselftest` compiles `src/selftest` in, runs the tests on a dedicated
dev server (port and world in `eclipse/server.properties`), logs `SELFTEST DONE pass=N fail=M` and stops. Delete
that world (`level-name`) first for a fresh one. Never `cleanRunServer` (it deletes `eclipse/`), and build again
afterwards: a run task leaves an unobfuscated jar in `build/libs`.

## The family

Each repository has an `ARCHITECTURE.md`: its layout, where each feature lives, what it takes from Core, its
patches, self-tests and tools. Start with [Core's](ARCHITECTURE.md).

| Mod | Version it backports | Map |
|---|---|---|
| Backport Core | the library | [ARCHITECTURE.md](ARCHITECTURE.md) |
| Update Aquatic Backport | 1.13 | [ARCHITECTURE.md](https://github.com/ExiledRadio/UpdateAquaticBackport/blob/main/ARCHITECTURE.md) |
| Village & Pillage Backport | 1.14 | [ARCHITECTURE.md](https://github.com/ExiledRadio/VillagerBackport/blob/main/ARCHITECTURE.md) |
| Buzzy Bees Backport | 1.15 | [ARCHITECTURE.md](https://github.com/ExiledRadio/BuzzyBeesBackport/blob/main/ARCHITECTURE.md) |
| Nether Update Backport | 1.16 | [ARCHITECTURE.md](https://github.com/ExiledRadio/NetherUpdateBackport/blob/main/ARCHITECTURE.md) |
| Caves & Cliffs Backport | 1.17 and 1.18 | [ARCHITECTURE.md](https://github.com/ExiledRadio/CavesCliffsBackport/blob/main/ARCHITECTURE.md) |
| Wild Update Backport | 1.19 | [ARCHITECTURE.md](https://github.com/ExiledRadio/WildUpdateBackport/blob/main/ARCHITECTURE.md) |
| Trails & Tales Backport | 1.20 | [ARCHITECTURE.md](https://github.com/ExiledRadio/TrailsAndTalesBackport/blob/main/ARCHITECTURE.md) |
| Tricky Trials Backport | 1.21-1.21.11 | [ARCHITECTURE.md](https://github.com/ExiledRadio/TrickyTrialsBackport/blob/main/ARCHITECTURE.md) |
| Game Drops Backport | 26.1-26.4 | [ARCHITECTURE.md](https://github.com/ExiledRadio/GameDropsBackport/blob/main/ARCHITECTURE.md) |
| Dynamic Trees - Backport | Dynamic Trees add-on | [ARCHITECTURE.md](https://github.com/ExiledRadio/DynamicTreesBackport/blob/main/ARCHITECTURE.md) |

API for the backports: [docs/API.md](docs/API.md). Releasing Core or a backport, update notices first:
[docs/RELEASING.md](docs/RELEASING.md).

Not affiliated with Mojang. Licensed MIT.
