# Compatibility

Mods tested with the Backport family (Backport Core and the backports). Players and testers report more in the
Discord's compatibility forum; confirmed reports are added here. Versions are the ones tested; nearby versions
usually work too.

## Known limits

- **Caves & Cliffs Backport's extended height** (y -64 to 319) works with Alfheim 1.6, Phosphor 0.2.6 and 0.2.7, and
  Hesperus 0.2.9.1 to 0.2.9.3. Other versions of those mods turn extended height off, with a log message, until their
  patches are checked. Cubic Chunks, Caves Not Cliffs and Farmer's Future Delight also turn it off.
- **Fluidlogged API** is optional from 1.7.0: Backport Core has its own waterlogging, which turns itself off when
  Fluidlogged API is installed. Both keep water in the same chunk data, so a world keeps its water when either is
  added or removed. Another liquid, or flowing water, kept in a block shows with Fluidlogged API, or with Core's own
  settings Liquids in Blocks: All and Flowing Liquids in Blocks (1.9.6). Until then it stays saved and out of sight.
- **Other mods' blocks** (1.9.6): with Core's own waterlogging, blocks of 138 mods hold water by the public domain lists of
  Fluidlogged API's community (`assets/backportcore/compat/liquid_blocks.json`). Those are lists: not each mod was tried.
  Off: Other Mods' Blocks. One block: a rule in a data pack ([WATERLOGGING.md](WATERLOGGING.md)).
- **Fluidlogged API** waterlogs vanilla doors, fence gates, buttons and pressure plates by default. Backport Core 1.6.0
  keeps them dry as in current Java (setting: Vanilla Blocks in Water: Vanilla, Sneak to Waterlog, Always).
- **OptiFine's Connected Textures** draw 1.12.2's glass over the newer glass before Backport Core 1.6.0.
- **Cleanroom on Android** (Zalith, FCL): the Cleanroom Relauncher's downloaded Java can't run from Android storage.
  Install Cleanroom directly as the launcher's version, or play on Forge.
- **Nether API** (jbredwards) owns the Nether when installed: its terrain, height and biome layout. From Nether Update
  Backport 1.4.0 the 1.16 nether biomes join its biome list, with their surfaces, features and fog. Its `tallNether`
  option is the supported 256-tall Nether. The Nether's layout no longer matches 1.16 for the same seed, and the 1.16
  features generate in the lower 128 blocks of a tall Nether.
- **NetherEx** needs Nether API alongside Nether Update Backport: without it, NetherEx's biomes don't generate.
- **YUNG's Better Caves** and **Better Mineshafts**: from Caves & Cliffs Backport's next version, in Caves & Cliffs worlds Better
  Caves carves from y 0 up and 1.18's caves stay below y 0, and Better Mineshafts builds the mineshafts. Better Caves'
  flat bedrock layer is left out there, since the bottom is at y -64. In Default worlds both work as on their own.
- **YUNG's Law**: from Caves & Cliffs Backport's next version its rules also reach below y 0, and Ore Deletion Mode removes the
  deepslate forms of the ores in its whitelist. Add `cavesandcliffsbackport:copper_ore` to the whitelist to remove
  copper too.

## Known conflicts

- **Village Names** (1.12.2-4.4.13 and 5.0): its Modern Villager Trades rewrites Village & Pillage Backport's trade
  lists, which can duplicate or erase trades, and a villager left with no trades won't open. Fixed in Village & Pillage
  Backport's next version. Until then, set `Modern Villager Trades` to `false` in Village Names' `general.cfg`.
  Its skin tones, extra biome clothes and outfits for other mods' jobs show from Village & Pillage Backport 2.11.2 on.
- **ProjectE** (1.12.2-PE1.4.1, and forks with the same API): the backports' items have EMC from today's ProjectE (Core
  1.9.4). Ores, raw metals and a few finds (budding amethyst, trial keys, treasure maps) have none, as in today's.

## Performance

| Mod | Versions |
|---|---|
| OptiFine HD U G5 (with shaders) | G5 |
| Celeritas | 2.5.0-dev |
| Vintagium | |
| Nothirium, Naughthirium | 0.4.9-beta, 2.3.0 |
| VintageFix | 0.7.0, 0.7.2 |
| Alfheim | 1.6 |
| Phosphor | 0.2.6, 0.2.7 |
| Hesperus | 0.2.9.1 to 0.2.9.3 |
| Pulsar Light Engine (Core's light engine steps aside for it; Caves & Cliffs gives it the extended height) | 0.7.5-beta, 0.7.7-beta |
| Valkyrie | 0.3-Dev-5 |
| Entity Culling | 6.3.1, 6.5.0 |
| EntityCulling | 1.6.3 |
| Fancy Block Particles (place animation keeps the block's light, P136) | 2.4.1 |
| Particle Culling | 1.4.3 |
| RenderLib | 1.2.8, 1.4.5 |
| Red Core | 0.7.1 |
| PaperFixes | 2.0.1 |
| StellarCore | 1.5.22, 1.6.8, 1.6.11 |
| Universal Tweaks | 1.21.0 |
| LoliASM | 5.34 |
| Fixeroo | 2.3.7 |
| Gnetum | 1.4.3 |
| Async Logger | 2.2.3 |
| SerializationIsBad | |
| Distant Horizons | 3.3.3 |
| Chunk Pregenerator | 4.4.9.3 |
| Cleanroom, Fugue, Scalar Legacy | 0.5.17; 0.23.6, 0.25.5; 1.0.0, 1.0.1 |

## Content

| Mod | Versions |
|---|---|
| Actually Additions V2 Coffee Edition | r157 |
| Actually Baubles, BaublesEX, Baubley Heart Canisters | 1.1, 2.3.7, 2.0.3 |
| Akashic Tome | 1.2-12 |
| Alex's Mobs Legacy, Citadel Legacy | 1.7.0, 1.3.0 |
| Artifacts | |
| Biomes O' Plenty, Biome Bundle O Plenty | 7.0.1.2445 (BIOMESOP worlds at y -64 to 319 from Caves & Cliffs Backport 1.3.0), 1.0 |
| Better Biome Blend | 1.2.1 |
| Defiled Lands | 1.4.3 |
| Traverse | 1.6.0-69 |
| Project: Vibrant Journeys | 1.6.4 |
| Better Nether | 0.1.8.6 |
| Nether API, NetherEx | 1.5.4, 2.2.5 |
| Quark, Quark: RotN Edition, Quark Oddities | r1.6-179; r1.6-192, r1.6-194 |
| Dynamic Trees | 0.9.29 |
| Future MC | 0.2.21 |
| Fluidlogged API | 3.3.2, 3.3.3 |
| Realistic Terrain Generation, RTG Unofficial | 6.1.0.0-snapshot.1, 1.1.0 |
| Open Terrain Generator | v9.7, v9.10 |
| Cubic Chunks | 0.0.1301.0-SNAPSHOT (extended height off) |
| Pillar | 1.3.3 |
| Recurrent Complex | 1.4.8.4 to 1.4.8.7 |
| Dungeons and Taverns | 6.2.0 |
| YUNG's Better Caves, Better Mineshafts, YUNG's Law | 1.12.2-2.0.4, 2.2.1, 1.0.4 |
| Rex's Additional Structures | 2.5.0 |
| Rustic | 1.1.7 |
| Chisel | |
| Charm | 1.4.1 |
| Cyclic | 1.20.12 |
| Ice and Fire | 1.7.1, 2.0.9 (RLCraft edition) |
| Scape and Run: Parasites | 1.9.11, 1.9.21 |
| Spartan Weaponry | 1.5.3, 1.6.1 |
| Lycanites Mobs | 2.0.8.9, 2.0.8.10 |
| Little Maid Reengaged | 9.3.8.fp.058 (FirisPatch) |
| Extra Golems | 7.1.9 (Nether Update Backport adds a netherite golem; the golem head builds Tricky Trials Backport's copper golem) |
| Waystones | 4.1.0 |
| MrCrayfish's Furniture | |
| KAGIC | X11p13 |
| BuildCraft | 7.99.24.8, 8.0.0 |
| Mo' Bends | 1.2.1, 1.2.2 (swimming and crawling are drawn by Backport Core) |
| Wings (Wings Legacy), LLibrary | 1.2.0, 1.7.20 |
| Mo' Creatures Extended | 12.5.1 |
| JEI, Had Enough Items | 4.16.1 to 4.22.0, 4.38.1 |
| JEI Villagers, Just Enough Resources, Just Enough Magiculture, JEI Area Fixer | 1.0.2, 0.9.3 |
| NuclearCraft | 2.19a, 2o.9.7 |
| Thermal Foundation, Expansion, Dynamics, Cultivation, Innovation | 2.6.7.1, 5.5.7.1, 2.5.6.1, 0.3.6.1, 0.3.6.1 |
| CoFH Core, CoFH World, Redstone Flux | 4.6.6.1, 1.4.0.1, 2.1.1.1 |
| Immersive Engineering | 0.12-98 |
| Ender IO, EnderCore, Ender Utilities, EnderStorage | 5.3.72, 0.5.78, 0.7.15, 2.4.6.137 |
| Extra Utilities 2, XU2 Patcher | 1.0.3 |
| Extreme Reactors, Zero CORE | 0.4.5.68, 0.1.2.9 |
| Mekanism | 9.8.3.390 |
| Draconic Evolution | 2.3.28.193 |
| IndustrialCraft 2 | 2.8.222-ex112 |
| Advanced Rocketry (reworked) | 2.2.20 |
| Tech Reborn, Reborn Core | 2.27.3.1084, 3.19.5 |
| PneumaticCraft: Repressurized | 0.11.15-398 |
| Compact Machines 3 | 3.0.18-b278 |
| Steve's Carts 2 | 2.4.32.137 |
| Flux Networks | |
| Solar Flux Reborn | 12.4.11 |
| QuantumFlux, Quantum Storage, Quantum Things | 2.0.18, 4.7.0, 1.3.1 |
| Tinkers' Antique, PlusTiC, Mantle | 2.13.0.210, 9.2.1, 1.3.3.55 |
| Natura Legacy | 4.6.1 |
| OpenBlocks Reopened | 1.8.4 |
| Cooking for Blockheads, Farming for Blockheads | 6.5.0, 3.1.28 |
| Furnace Overhaul | 2.2.2 |
| Iron Chest, Chest Transporter | 1.0.2, 2.8.8 |
| Traveler's Backpack | 1.0.35 |
| Tiny Progressions | 3.2.31 |
| Mob Grinding Utils | 0.3.13 |
| Sledgehammer | 2.0.26 |
| Snow! Real Magic! | 0.7.4 |
| Forge Multipart CBE, Translocators, WirelessRedstone-CBE, CodeChickenLib CRE | 2.6.2.83, 2.5.2.81, 2.3.2.33, 3.3.10 |
| FTB Library, FTB Utilities, FTB Ultimine | 5.4.7.2, 5.4.1.131, 1202.3.5 |
| JourneyMap | 6.0.11 |
| Nature's Compass | 1.8.5 |
| The One Probe Community Edition, TopAllDependents | 1.4.1, 1.7 |
| Dynamic Surroundings | 3.6.3 |
| Sound Physics | 1.3.2-beta |
| Extreme Sound Muffler: Legacy | 1.0.10 |
| MiniEffects-Legacy Extended Life | |
| NeverEnoughAnimations | 1.0.7 |
| Patchouli | 1.0-28 |
| Enchantment Descriptions | 1.1.20 |
| Mouse Tweaks Unofficial, Inventory Bogo Sorter, dan's Crafting Tweaks | 3.2.1, 1.6.4, 9.0.1 |
| Controlling, Key Binding Patch | 3.0.12.4, 1.3.3.3 |
| Mod Name Tooltip | 1.10.1 |
| FindMe | 1.1.0 |
| NoFog | 1.0.3.0 |
| Zume | 1.2.2 |
| Better Animal Models | |
| Damage Indicators, Jade | |
| Item My Hold - Reforged | |
| Special Mobs | |
| CraftTweaker | |
| Classic Bars, Better UX, RPG-Hud | |
| Mowzie's Mobs | |
| Crossbows Backport | |
| Trade Stages | |
| Dynamic Trees BOP | 1.5.2 |
| Libraries: AutoRegLib, LLibrary, ModularUI, OreLib, NCO Java Legacy Lib, MixinBooter, MixinBootstrap, ConfigAnytime, EagleMixins | 1.3-32, 1.7.20, 3.1.6, 3.6.0.1, , 12.5, , 3.0, 1.2.4 |

Some entries above are fixed or supported in the next release (Better Animal Models' farm variants, Item My Hold's
spear, Special Mobs' trial spawners, the warden in Damage Indicators and Jade, Mouse Tweaks' bundle drag).
