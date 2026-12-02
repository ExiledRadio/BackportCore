# Architecture

A map of this repository. Backport Core is the library every backport in the family requires; it registers almost no
content of its own (the jigsaw block, and the shared blocks in `shared/`). The API is in [docs/API.md](docs/API.md);
this file only says where things are.

Code: `src/main/java/com/exiledradio/backportcore/`. Entry points: `BackportCore` (the `@Mod` class) and
`CoreConfig` (`config/backportcore.cfg`).

## The family layout

Every backport has the same top level:

| Class | What it is |
|---|---|
| `ModConfig` | The mod's `@Config`, one category class per feature |
| `common/Content` | Registers blocks, items, entities, sounds |
| `client/ClientSetup` | Models, renderers, colors (client only) |
| `common/Owners` | The mod's claims in Core's ownership table (API "Ownership") |
| `network/NetworkHandler` | The mod's packets |
| `lookfeel/LookAndFeel` | Registers the mod's version with Core's look system |

Then one package per feature. Each backport's `ARCHITECTURE.md` lists its packages; the
[README](README.md#the-family) links them all.

## Library areas

| Package | What it is | Docs |
|---|---|---|
| `asm` | Core's coremod (`BackportCorePlugin`, one transformer per patch) and, since 1.6.0, `AsmUtil` for the backports' coremods | [PATCHES.md](docs/PATCHES.md), API "Coremod helpers" |
| `presentation` | Each version's look and feel: screens, F3, chat, menus, loading, wording (`Presentation`, `versions/`, `client/`) | [PRESENTATION.md](docs/PRESENTATION.md), [LOOK_VERSIONS.md](docs/LOOK_VERSIONS.md), [CORE_FEEL.md](docs/CORE_FEEL.md), [FEATURES.md](docs/FEATURES.md) |
| `settings` | The one settings screen for all backports (`client/SettingsScreen`), server settings for ops, update notices (`Family`, `Updates`), the Biome Weights page (`BiomeWeightsPage`, 1.6.0) | [SETTINGS.md](docs/SETTINGS.md) |
| `attribute` | Today's entity attributes as `IAttribute`s (`CoreAttributes`), their hooks (`AttributeHooks`, patches PA1-PA10), `/attribute`, client drawing (`client/AttributeClient`) (1.6.0) | API "Attributes" |
| `pose` | 1.14 swimming and crawling poses, movement hooks (`Poses`, `PoseRules`, `PlayerMovement`, `client/PoseClient`) | API "Player poses" |
| `waterlog` | 1.13 waterlogging through Fluidlogged API (`Waterloggable`, `Waterlogging`) | API "Waterlogging" |
| `shared` | Blocks more than one backport needs, under `backportcore:` names | [SHARED_BLOCKS.md](docs/SHARED_BLOCKS.md) |
| `supply` | `backportcore:` copies of modern blocks that structure files use and nothing else in the game has | API "Supplied blocks", [PLAN_MODERN_BLOCKS.md](docs/PLAN_MODERN_BLOCKS.md) |
| `wood` | Wood sets: one builder call per wood (1.6.0) | API "Wood sets" |
| `boat` | Modded-wood boats and chest boats, `BoatItems` (1.6.0) | API "Boats" |
| `structure` | Modern structure templates, jigsaw, data-driven structures, seed parity | API "Structures", [PORTING_STRUCTURES.md](docs/PORTING_STRUCTURES.md) |
| `tag` | Today's data-driven tags for blocks, items, entity types, fluids and biomes; the Ore Dictionary bridge (`Tags`, 1.6.0) | API "Tags" |
| `worldgen` | Structure placements, spawn prechecks, superflat, `BiomeWeights` (1.6.0), `climate.ModernClimate` (1.6.0) | API "Structures", "Biome weights", "Modern climate" |
| `terrain` | Ground heights on vanilla, OTG, BoP, RTG and 1.18-height generators | API "Terrain" |
| `locate` | `/locate` for structures, biomes and points of interest | API "Locate" |
| `creative` | Vanilla's creative tabs for every backport's items | [CREATIVE_TABS.md](docs/CREATIVE_TABS.md) |
| `client` | Modern textures (`ModernTextures`, `TextureLayers`) | API "Textures" |
| `ownership` | Which backport owns each shared block or item | API "Ownership" |
| `duplicate`, `migrate` | Hiding duplicate blocks; moving worlds off Future MC | API "Duplicate blocks", "Future MC migration" |
| `loot` | Global loot modifiers: loot tables, block and mob drops, from code and `loot_modifiers` JSON (`LootModifiers`, 1.6.0) | API "Loot modifiers" |
| `trade`, `smithing`, `recipe`, `tweak` | Trades, smithing upgrades and trims, recipe unlocks and smelting books, script changes | API sections of the same names, [CRAFTTWEAKER.md](docs/CRAFTTWEAKER.md) |
| `compat` | Dynamic Trees, JEI, Quark, CraftTweaker, `Composting` (1.6.0) | API "Dynamic Trees", "Composting" |
| `gameevent`, `freeze`, `speleothem`, `copper`, `mechanics` | Shared mechanics: vibrations, freeze ticks, dripstone-style blocks, oxidation, block and sleep rules | API sections of the same names |
| `water` | Water and fog colors | API "Water colors" |
| `hud`, `locator`, `map`, `light`, `render`, `simulation` | HUD mod compat, the locator bar, map icons, light resends, threaded chunk rebuilds, simulation distance | [HUD_COMPAT.md](docs/HUD_COMPAT.md) |
| `advancement`, `command`, `gamerules`, `item`, `block` | Newer advancements, commands, game rules, the debug stick, the jigsaw block | API |
| `attachment` | Data attachments: typed values on entities, tile entities, chunks and worlds, saved, copied on death and synced (`Attachments`, `AttachmentType`, 1.6.0) | API "Data attachments" |
| `config` | `ConfigImport`: reads moved config keys once from their old place; `BiomeWeightsImport`: the backports' own `biomes.weights` into Core's list, once (1.6.0) | API "Biome weights" |
| `shape` | Multi-box block shapes, today's VoxelShape (`Shape`, `Shapes`, `ShapedBlock`, `BlockShaped`, `ShapedBlocks`, `StateShapes`), the outline (`client/ShapeOutlines`), P99's hooks (`ShapeHooks`), 1.6.0 | API "Block shapes" |
| `util` | `PatchCheck`, `BackportCheck` log lines, crash and missing-mod checks | API "Helpers", [TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) |
| `seedcheck`, `worldupgrade` | Overworld dump for seed parity; 1.13's Optimize World | |

## Moving into Core 1.6.0

Code copied between backports is moving here (the family's code quality plan, streams Q1-Q3):

- **Merged on `release-1128`:** `asm.AsmUtil` and `util.PatchCheck.verifyPatchedClasses` (Q2); `wood.*`,
  `boat.BoatItems`, `worldgen.BiomeWeights`, `compat.Composting` (Q3). The backports' own Q2/Q3 branches are not
  merged yet, so they still carry their copies.
- **In progress:** the mob-model and keyframe animation library, `client.model` and `client.anim` (Q1), on its own
  branch.

## Coremod

`asm/BackportCorePlugin`, named in the jar manifest. No Mixin. Every patch (P-numbers), why no event could do it,
how it fails safe and how it is tested: [docs/PATCHES.md](docs/PATCHES.md). Each hook does what vanilla 1.12.2 does
until a backport turns it on.

## Self-tests

Tests live in `src/selftest/` and are compiled in only for a test run; release jars never contain them.

- Server: `./gradlew runServer -Pselftest`. Logs `SELFTEST DONE pass=N fail=M` and stops. `-PselftestOnly=a,b`
  runs only those groups (`SelfTestRunner`). Delete the `level-name` world in `eclipse/server.properties` first.
- Client: `./gradlew runClient -Pselftest=client` (`Client*Tests`, plus the screenshot suites `*Shots`).
- Real-instance checks built as their own jars from `src/selftest`: `deepWaterJar`, `monumentCheckJar`,
  `dynamicTreesCheckJar`, `lookShotsJar`, `trimShotsJar`, `hudShotsJar`, `fogShotsJar` (see `build.gradle`).
- `tools/flat/selftest.sh`: the superflat group in a fresh superflat world.

Build the release jar after the last test run (a run rewrites `build/libs`). Release steps:
[docs/RELEASING.md](docs/RELEASING.md).

## tools/

| Folder | What it does |
|---|---|
| `lang/` | `build_langs.py`: every language file from `langs.json` and `translations/` |
| `modern-textures/`, `textures/` | Generate the modern texture layers; `png_rgba.py` converts keyed PNGs; `optifine_ctm.py` |
| `creative/` | Builds the creative-tab order tables |
| `supplied-blocks/`, `shared-blocks/` | Generate supplied blocks; copy shared-block assets |
| `tags/` | `make_vanilla_tags.py`: today's vanilla tags with 1.12.2's ids, into `data/minecraft/tags/` |
| `flattening/`, `recipes/` | 1.13 flattening tables; recipe unlock tables |
| `vanilla-oracle/` | Mojang-code oracles for seed and structure parity |
| `datastructs/` | Data-structure self-test pack and its oracle |
| `looks/` | The look gallery viewer |
| `flat/` | The superflat self-test runner |
| `sideonly_scan.py` | Finds client-only calls reachable on a server; run before every release |

## docs/

Plain Markdown, written by hand: API references, plans, patch notes and checklists. They are read on GitHub and in
the editor and diffed with the code, so nothing is generated. Start with [API.md](docs/API.md),
[PATCHES.md](docs/PATCHES.md) and [RELEASING.md](docs/RELEASING.md). `docs/curseforge/` holds the CurseForge page
and changelog; `docs/looks/` the look gallery's screenshots.
