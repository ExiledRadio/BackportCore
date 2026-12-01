# Plan: data packs of any version in Backport Core

Status: plan only, no code. Branch `claude/plan-data-packs` off `release-1128` (Core 1.6.0). Nothing pushed.

Goal: a data pack written for any version from 1.13 to 26.x loads in a 1.12.2 game running Core. It does what it does
there wherever 1.12.2 and the installed backports have the content. Recipes and loot tables come first, the command
engine is the big one, and the family's own mods never break.

Effort is in agent-days: one focused session day, including tests. They are estimates.

## Contents

1. What exists today
2. Audit: what the family registers now
3. Compatibility rules
4. Architecture
5. Version-aware loading
6. Coverage by file type
7. Hard limits
8. Coverage targets and the pack corpus
9. Phases
10. Open decisions
11. Appendix A: the 50-pack corpus
12. Appendix B: per-mod migration notes

---

## 1. What exists today

| Piece | Where | Does |
|---|---|---|
| `structure.DataPacks` | Core | Reads `data/<ns>/...` from every jar on the class path plus `config/backportcore/structures/` (folder, .zip, .jar). A drop-in file replaces a jar's file of the same path. |
| `structure.WorldFiles` | Core | Reads `<world>/datapacks/<pack>/data/`, today only for jigsaw-block pools and templates. |
| `structure.DataStructures`, `DataPlacement`, `JigsawPools`, `ModernTemplate` | Core | 26.3's jigsaw structures, structure sets, pools, processor lists and `.nbt` templates. |
| `structure.DataTags` | Core | Modern tag JSON for any registry (`replace`, nested `#tag`, `required:false`). Used only for biomes and structures. |
| `structure.Flattening`, `ModernPalette`, `ModernItems` | Core | Today's block and item names to 1.12.2's block, item and metadata; `ModernPalette.lootTable` maps loot table ids. |
| `recipe.RecipeUnlocks` + `recipes/unlocks.txt` | Core | 26.3's recipe-unlock rules, matched by the result's modern id. |
| `supply.SuppliedRecipes` + `supplied/recipes.txt` | Core | Modern crafting/smelting rows turned into 1.12.2 recipes, resolving modern names and tags (tag to ore name). This is already a small modern-recipe reader. |
| `tweak.RecipeTweaks`, `TweakList`, `compat/crafttweaker` | Core | `mods.backport.*` lists: stonecutter, fletching, fletching arrows, smoker, blast furnace, campfire, composter, smithing upgrades, villager and trader trades. |
| `smithing.SmithingUpgrades`, `SmithingTemplates`, `ArmorTrims` | Core | Smithing transforms and trims; trim NBT is `Trim{pattern, material}` as string ids. |
| `trade.TradeRegistry` | Core | Villager and trader trade pools. |
| `command.ModernCommands` | Core | Today's commands 1.12.2 lacks, each behind a setting (`/random`, `/tick`, `/ride`, `/rotate`, `/spectate`, `/teammsg`, `/swing`, `/locate`). Each is a 1.12.2 `CommandBase`, with no modern parser. |
| `trial.ModernLoot`, `ModernIds`, `TrialData` | Tricky Trials | A 1.21 loot evaluator: entries item/loot_table/empty; condition random_chance; functions set_count, set_damage, set_potion, set_enchantments, enchant_randomly, enchant_with_levels, set_ominous_bottle_amplifier, set_components (trim only); numbers constant/uniform/binomial. Plus 1.21 trial spawner configs. Reads `config/trickytrialsbackport/trials/`. |
| `camps.CampLoot` | Game Drops | A second 26.3 loot evaluator: set_count, set_name, set_potion, exploration_map, inverted location_check. |

1.12.2 already has world-folder advancements, loot tables and functions (`<world>/data/advancements`,
`data/loot_tables`, `data/functions`) in 1.12.2's own formats. It has no tags, no data-driven recipes per world
(recipes are a startup registry and are not synced to clients), and no Brigadier.

## 2. Audit: what the family registers now

These are the things this work could break. Paths are relative to each repo's Java package unless they say otherwise.

### Recipes

| Mod | Crafting | Smelting / brewing | Removes or overrides | Special `IRecipe` |
|---|---|---|---|---|
| Core | `SuppliedRecipes` (table), `SharedBlocks`, `BoatItems`, `wood/VanillaWoodRecipes` | `GameRegistry.addSmelting` in the same classes | `DuplicateBlocks:370`, `SmithingUpgrades:399` (registry remove) | none |
| V&P | 21 JSON (`_factories.json`: crossbow, bamboo, building conditions) + `BambooContent`, `BuildingContent`, `FloraContent`, `FloraRecipes` | `BuildingContent:407,411` | `VanillaRecipes:40` (banner add-pattern), `Parity114:420` (banner duplicate), `ModernRecipes:87`, `FloraFutureMc:156`, `BambooFutureMc:122` | `ModernDyeRecipe`, `LeatherHorseArmorDyeRecipe` |
| UA | code in 5 Content classes | smelting in `BlocksContent`, `KelpContent`; brewing `PhantomContent:171`, `TurtleBrewing`; `FurnaceXpPatch` | none | none |
| BB | 5 JSON (`minecraft:item_exists` condition) | none | none | none |
| NU | 83 JSON, condition `netherupdatebackport:items`, factory `nether_wood_shaped` | `common/Smelting` reads `smelting.json`; `FutureMcPairs:196` | `MoreFixes:224`, `OakRecipes:40` (narrows vanilla oak recipes) | `NetherWoodRecipe` |
| C&C | code in 7 Content classes; `ModdedRawOres` registers late (loadComplete) | 16+ `addSmelting`; `RawOreMachines` writes into Thermal, Mekanism, IE, NuclearCraft, TechReborn, EnderIO | none | none |
| WU | code in 6 classes | `DeepslateCopies`, `MangroveContent` | `VanillaRecipes.exclude` edits vanilla plank recipes' ingredients | none |
| T&T | code in 13 classes | `CopperCopies`, `StrippedLogCopies` | none | `RecipeDecoratedPot` (id `decorated_pot`), `RecipeWolfArmorDye` |
| TT | code in 18 packages | brewing `EffectsContent:129` | `Saddles:88` removes and re-adds `minecraft:lead` | `RecipeBundleDye` |
| GD | code in 7 packages | brewing `FrostbiteContent:112` | `Changes:125` removes and re-adds `minecraft:mushroom_stew` | `ExplorerMapCloning` |
| DTB | Dynamic Trees' dirt-bucket and seed helpers (`Trees:342`) | none | none | none |

OreDictionary is the family's only tag-like system: 30+ names across Core, V&P, UA, NU, C&C, WU, T&T and GD.

### Machine recipe lists

| System | Owner | Holder | Script layer |
|---|---|---|---|
| Stonecutter | V&P | `block/StonecutterRecipes` (derived from crafting recipes + `VANILLA_CUTS`), C&C `common/Compat.STONECUT` injected in memory | `RecipeTweaks.STONECUTTER` |
| Smoker, blast furnace | V&P | `block/FurnaceKind`, `CookingBooks` | `SMOKER`, `BLAST_FURNACE` |
| Campfire, soul campfire | Core, NU | `shared/campfire/CampfireRecipes`, NU `SoulCampfireRecipes` | `CAMPFIRE` |
| Fletching table | V&P | `FletchingArrowRecipes` | `FLETCHING`, `FLETCHING_ARROWS` |
| Composter | V&P | `Compostables` + config `extraCompostables` | `COMPOSTABLES` |
| Smithing | Core (NU, T&T tables) | `SmithingUpgrades`, `SmithingTemplates`, `ArmorTrims` | `SMITHING_UPGRADES` |
| Loom | V&P | `BannerPatterns` order; TT `LoomPatterns` | none |
| Waxing, scraping | Core | `copper.Oxidation` | none |
| Crafter | TT | uses `CraftingManager` | n/a |
| Trades | Core, V&P | `TradeRegistry`, V&P `TradeTables`, `ModernTrades`, `TraderTrades` | `TradeTweaks` |

### Loot tables

| Mod | 1.12-format JSON | `LootTableLoadEvent` edits | Custom functions / conditions | Drops in code |
|---|---|---|---|---|
| Core | none | none | none | `BlockCampfire` |
| V&P | 33 (17 chests, 2 entities, 14 gameplay) | `OutpostGenerator:109` | none | `BlockFloraPot`, `BlockSweetBerryBush` |
| UA | 13 (6 chests, 7 entities) | `ConduitContent:161`, `StructureContent:170` | `LootExplorationMap` | about 8 blocks |
| BB | none | none | none | `BlockBeehive` |
| NU | 9 (5 chests, 3 entities, bartering) | `Fishing:180`, `MusicContent:72` | SetItem, EnchantByName; InOpenWater, Registered, ItemExists, AdvancementEvent | 4 blocks |
| C&C | 1 entity | `LushLoot`, `MusicContent` | none | `RawOreDrops`, `ModdedRawOres`, `VanillaChanges`, `DrownedCopper` |
| WU | 2 chests | `AncientCityLoot`, `ItemsLoot`, `ItemChanges`, `RulesEvents` | `SetInstrument` | `MobChanges`, `FrogContent` |
| T&T | 9 (6 archaeology, 1 brush, 2 gameplay) | `ArchaeologyLoot.onLoad`, `SmithingLoot`, `FallbackLoot` | none | `HeadsContent`, `WolfContent` |
| TT | 24 (7 entities, 17 chamber shells filled from 1.21 tables) | 8 handlers (bundle, coppergear, DriedGhastSources, ZombieHorses, nautilus, resin, SpearLoot, Saddles) | none (own evaluator) | `DecorEvents`, `MaceEvents`, `SmallTweaks` |
| GD | 4 (3 camp shells, 1 entity) | babies, iceblocks, jukebox, sulfurcaves | none (own evaluator); `LootOriginTransformer` (ASM) | none |
| DTB | none | none | none | `Branches:125-200` |

Archaeology: T&T's `TileSuspicious` saves `LootTable` (string id) and `LootTableSeed`. Vaults save `config` NBT that
names a loot table id.

### Tags

Core `DataTags` (biomes, structures; 86 files shipped), `GameEventTags` (hardcoded). T&T ships
`tags/blocks/trail_ruins_replaceable.json` (1.20 folder name) and a biome tag. TT 1 and GD 41 worldgen tags. WU
`SculkTags` is hardcoded. No item, block or entity tags are read anywhere.

### Variants and data-like registries (ids saved in NBT)

| Thing | Owner | Saved as |
|---|---|---|
| Armor trim pattern/material | Core `ArmorTrims` (T&T, TT register) | item NBT `Trim{pattern,material}` strings |
| Farm animal variants (cow, pig, chicken) | TT `FarmVariant` | entity NBT `variant` = `minecraft:<name>` |
| Wolf variants | T&T `WolfVariant` | `variant` string |
| Frog variants | WU `FrogVariant` | `variant` string |
| Cat | V&P `EntityCat` | `CatType` **int** |
| Axolotl | C&C `AxolotlVariant` | `Variant` **int** |
| Tropical fish | UA | `Variant` **int**, `BucketVariantTag` |
| Panda genes, fox type | V&P | strings |
| Paintings (21) | TT `EntityModernPainting` | `variant` string |
| Banner patterns (globe, flow, guster) | V&P `GlobePattern`, TT `Patterns` (`EnumHelper`) | 1.12 hash name in `Patterns` |
| Sherds, decorated pot | T&T | `sherds` = 4 item ids |
| Goat horn instruments | WU `items/Instrument` | item NBT `instrument` string |
| Music discs | NU, C&C, WU, T&T, TT, GD | item registry names |
| Jukebox playlist | GD `Playlists` | `playlist_position` |
| Enchantments (swift sneak, density, breach, wind burst, lunge, crossbow, trident ones) | WU, TT, V&P, UA | 1.12 numeric enchantment ids in `ench` (see memory: books bake numeric ids) |
| Damage sources (dryout, sonic_boom, genericKill, outsideBorder, hot cube) | C&C, WU, T&T, TT, GD | not saved |

### Advancements, commands, functions

Advancements: V&P 7, UA 4, BB 3, NU 13, C&C 14, WU 8, T&T 12, TT 74 (63 recipe-unlock files), GD 2, Core in code.
Custom criteria factories in V&P, C&C, WU. Commands: Core 12, V&P 7, UA 2 (`/time`, `/give`), NU 1, C&C 1, GD 5
(`/time`, `/gamerule`, ...). Note: UA and GD both register `/time`. No `.mcfunction` files anywhere.

## 3. Compatibility rules

The family's mods come first. These override everything else in this plan.

1. **Saves never break.** Registry names, NBT keys and value types, config keys, loot table ids, recipe ids and
   advancement ids stay what they are. Where something must change, it is remapped once through Core's existing
   layers (`ownership.CopyRemapping` for registry names, `config.ConfigImport` for settings) or a one-time NBT
   upgrade with a version key, never by reading both forever without a plan to stop.
2. **Additive.** Each system goes in behind Core's API next to the current path. Nothing a backport does today
   changes until that backport opts in. Every system has its own setting (`datapacks.<system>`) and a master
   `datapacks.enabled`. With no packs installed, behavior and dumps are byte-identical to before.
3. **One backport at a time.** A backport moves onto a Core system in its own minor version with a "requires Core
   X.Y" line (`dependencies` string and CurseForge relation). Core keeps the old API working for at least one family
   release after the last backport has moved.
4. **The family's own content is data, not a pack.** A backport's registrations stay the base layer. Packs apply on
   top, the way a world's data pack applies on top of vanilla's.
5. **Proof for every step.** No step merges without all three:
   - self-test counts unchanged, family-wide (`-Pselftest=all`, report timestamp checked);
   - recipe, loot, tag and trade dumps identical before and after for every family mod, alone and all together (the
     dump tool, Phase 0);
   - seed parity for anything that touches worldgen (Core's oracle tools, Chunkbase comparison).
6. **Other mods keep working.** CraftTweaker, JEI/HEI, LootTweaker, LootTableTweaker, Dynamic Trees, Future MC
   and Quark see real 1.12.2 objects: `IRecipe` in `ForgeRegistries.RECIPES`, `LootTable` instances through
   `LootTableLoadEvent`, ore names. A pack never hides a recipe or table from them.
7. **Order of application**, documented in `docs/DATA_PACKS.md` (the user guide written in Phase 1):

   | Step | Recipes | Loot tables | Tags |
   |---|---|---|---|
   | 1 | 1.12.2 and every mod's own registrations | 1.12.2's file, or a mod's | built-in (Core's vanilla tags) |
   | 2 | Family backports' own (as today) | Family `LootTableLoadEvent` edits (as today, normal priority) | ore dictionary bridge |
   | 3 | Data packs: jars, then `config/backportcore/datapacks/` in load order | Data packs: replace at `HIGHEST`, before step 2 | data packs, merged |
   | 4 | CraftTweaker (its post-init and late actions) | LootTweaker / other event handlers (normal and lower) | CraftTweaker ore dict edits |
   | 5 | C&C raw-ore machine recipes (loadComplete) | | |

   CraftTweaker always has the last word on recipes and LootTweaker on loot, because pack makers use them to fix
   things. Data-pack loot replaces at `HIGHEST`, so family additions and LootTweaker apply on top. That differs from
   vanilla, where an override drops everything: see decision D2.

## 4. Architecture

```
pack sources ──► PackRepository ──► per-file version ──► Adapter chain ──► internal model ──► Bridge ──► 1.12.2 + backports
 (jars, config,    (pack.mcmeta,       (pack_format,      (one upgrader     (one per system,    (recipes registry,
  world folder)     overlays,           min/max_format)    per format break) newest format)     LootTableManager, ...)
                    filters)
                                                                  │
                                                     PackReport (per pack, per file: loaded / translated / skipped + why)
```

- **`datapack.PackRepository`** grows out of `DataPacks`. Sources, lowest to highest: mod jars (`data/`),
  `config/backportcore/datapacks/` (new, both sides; `config/backportcore/structures/` keeps working as an alias),
  then `<world>/datapacks/` (server only). Reads `pack.mcmeta`: `pack_format`, `supported_formats`,
  `min_format`/`max_format`, `overlays`, `filter`. A world's `level.dat` `DataPacks{Enabled,Disabled}` list, as
  modern does, with `/datapack list|enable|disable` (Phase 0).
- **One internal model per system** (`datapack.model.*`): plain Java objects at the newest format Core knows
  (26.3 now). No 1.12.2 types inside. Codecs are a small Core library (`datapack.codec`): field, optional, list,
  either, dispatch by `type`, with error paths (`pools[2].entries[0].name`). This is where "codecs" from Part 2
  land; it is not Mojang's DFU, just enough to parse and report.
- **Adapters** (`datapack.upgrade.*`): one per format break per system, each a JSON-to-JSON step (old to next), run
  in a chain from the file's format to the newest. This is DataFixerUpper's idea without its machinery. Each
  adapter has golden tests: Mojang's own vanilla file of that version in, Mojang's next-version file out.
- **Bridges** (`datapack.bridge.*`): model to 1.12.2. Recipes to `IRecipe` / `FurnaceRecipes` / `RecipeTweaks`
  lists; loot to `LootTable` objects; tags to Core's tag registry plus ore names; commands to Core's engine.
- **Names**: every block and item id goes through the catalog (Phase C), which also answers "what was id X at
  pack format N". Entities, enchantments, potions and biomes get the same kind of table later. A name that resolves to
  nothing is a skip with a reason ("minecraft:breeze needs Tricky Trials Backport").
- **`PackReport`**: every file of every pack is loaded, translated (with notes), partly loaded (what was dropped) or
  skipped (why). `/datapack report [pack]` prints a summary and writes `<game>/backportcore/datapack-report.txt`.
  The log gets one line per pack plus one per skipped file at `debug`; at `info` only counts.
- **Harness** (`src/selftest/datapack`): runs packs against expected results. Per system: golden JSON in, expected
  1.12.2 dump out. Corpus runs: each pack from Appendix A on a headless server, report written, then scripted checks
  (a function ran, a recipe crafts, a chest rolls the right items).
- **Dumps** (`/backportdump recipes|loot|tags|trades|advancements`, and `-Pselftest=dump`): sorted, canonical text
  of what the game holds. Recipes as id, type, inputs, output (with NBT). Loot as the table's JSON through 1.12.2's
  own Gson plus a 1,000-roll histogram per table from a fixed seed. Written to `<game>/backportcore/dumps/`, diffed
  by `tools/dumps/diff.py`.

### Sides

Loot tables, functions, advancements, predicates and item modifiers are server-only, so world data packs work for
them as in modern. Recipes and tags are registries both sides must agree on: 1.12.2 does not sync recipes. Phases 1
and 3 load recipes and tags only from jars and `config/backportcore/datapacks/` at startup, on both sides, like
CraftTweaker scripts. World-pack recipes come later (Phase 9) with a sync packet. Data-driven registries that need
client textures (paintings, trims, banners, variants) also need a resource pack on the client.

## 5. Version-aware loading

### pack.mcmeta

- `pack_format` (int): the pack's version. 1.20.2 to 1.21.8 add `supported_formats` (int, `[min,max]` or
  `{min_inclusive,max_inclusive}`); 1.21.9+ use `min_format`/`max_format` (int or `[major, minor]`). Core takes the
  pack's **lowest** stated format as the version of its base files, since packs that span versions write for the
  oldest.
- `overlays.entries[{formats, directory}]` (1.20.2+): Core acts as the newest format it models (`121` for 26.3)
  and applies the overlays that cover it, in order, as modern does. The files in an overlay are read at that
  overlay's lowest format.
- `filter.block[{namespace, path}]`: honored (hides lower packs' files).
- No `pack.mcmeta` (a mod jar's `data/`): the format is guessed from the folder names (`recipes/` is before 1.21,
  `recipe/` is 1.21+) and the file contents (`"result": {"item"}` is before 1.20.5). If the guess is ambiguous,
  Core uses 26.3 and logs it.

### Format breaks Core must upgrade

Data pack formats, measured from each version's `version.json` in the client jars in `G:/MCDownloads` where marked
(M). The others are from the wiki and get checked in Phase 0. Registries added, measured from the jars'
`data/minecraft/` folders.

| Format | Version | Break |
|---|---|---|
| 4 | 1.13-1.14.4 | Flattening: every block and item id (Core's `Flattening`/`ModernItems` exist). Brigadier commands. Tags. Recipes and loot as data. Text components in NBT. |
| 5 | 1.15-1.16.1 | Predicates (`predicates/`). Loot `alternatives`, `copy_state`. |
| 6 | 1.16.2-1.16.5 | Worldgen registries as data (experimental), `dimension`/`dimension_type`. Smithing (old). |
| 7 (M) | 1.17-1.17.1 | Number providers rewritten (`{"type":"uniform"}` replaces `{"min","max"}`). Item modifiers (`item_modifiers/`). `/item` replaces `/replaceitem`. |
| 8 | 1.18-1.18.1 | New worldgen (noise, density functions), heights -64..320. |
| 9 (M) | 1.18.2 | Structures and structure sets as data, worldgen tags. |
| 10 (M) | 1.19-1.19.3 | Chat types. Some tag and structure renames. |
| 12 | 1.19.4 | Damage types, trim patterns and materials (experimental), `smithing_transform`/`smithing_trim`. |
| 15 (M) | 1.20-1.20.1 | Trims released, archaeology loot, sniffer. |
| 18 (M) | 1.20.2 | Function macros, `/return`, `supported_formats`, overlays. |
| 26 (M) | 1.20.3-1.20.4 | Text in NBT stored as components, scoreboard number formats, `/tick`, crafter. |
| 41 (M) | 1.20.5-1.20.6 | **Item data components** replace `tag` NBT everywhere: recipe results (`{"id","count","components"}`), loot (`set_components`, `set_custom_data` for `set_nbt`), predicates, commands (`item[components]`). Banner patterns and wolf variants as data. |
| 48 (M) | 1.21-1.21.1 | **Singular folders**: `recipes`→`recipe`, `loot_tables`→`loot_table`, `advancements`→`advancement`, `functions`→`function`, `item_modifiers`→`item_modifier`, `predicates`→`predicate`, `structures`→`structure`, `tags/items`→`tags/item`, `tags/blocks`→`tags/block`, `tags/entity_types`→`tags/entity_type`, `tags/fluids`→`tags/fluid`, `tags/game_events`→`tags/game_event`, `tags/functions`→`tags/function`. **Enchantments as data** (`enchanted_count_increase` replaces `looting_enchant`, `random_chance_with_enchanted_bonus`), jukebox songs, painting variants. |
| 57 (M) | 1.21.2-1.21.3 | **Ingredients** become an id, a `#tag` string or a list (`"key":{"#":"minecraft:oak_planks"}`), `crafting_transmute`, trial spawner configs and instruments as data, equipment. |
| 61 (M) | 1.21.4 | Mostly client (item model definitions). |
| 71 (M) | 1.21.5 | Cat, chicken, cow, frog, pig and wolf sound variants as data with spawn conditions. Text components in commands become SNBT with snake_case events (`click_event`, `hover_event`). Test instances. |
| 80 / 81 (M) | 1.21.6-1.21.8 | Dialogs. |
| 88.0 (M) | 1.21.9-1.21.10 | `min_format`/`max_format` with minor versions. |
| 94.1 (M) | 1.21.11 | Timelines, zombie nautilus variant. |
| 101.1 (M) | 26.1-26.1.2 | **Villager trades as data** (`villager_trade`, `trade_set`), world clocks, mob sound variants, potion tags. Smelting recipes drop `category`. |
| 107.1 (M) | 26.2 | Sulfur cube archetypes. Loot pools drop zero `bonus_rolls`. |
| 121.0 (M) | 26.3 | **Loot conditions and functions keyed by `type`**, a pool's or entry's `conditions` list becomes one `condition`, `block_state_property` becomes `match_block` with `blocks`/`state`, rolls as int. Worldgen `configured_feature`→`feature`, `configured_carver`→`carver`, new `block_state_provider`, `material_rule`/`material_condition` (surface rules) registries. `predicate`, `decorated_pot_pattern`, `block_transformer`, context number providers. Recipes `crafting_dye`, `crafting_imbue`, `crafting_decorated_pot`. |
| 128.1 (M) | 26.4-pre-1 | Tracked when 26.4 releases. |

Phase 0 writes `tools/datapacks/formats.py`, which rebuilds this table from the jars (version.json plus a diff of the
registry folders and a schema sample per file type). Each new Minecraft release then means rerunning it and adding
adapters for whatever changed.

Packs newer than Core's newest known format load as the newest, with a report line ("format 128 is newer than
Core's 121: read as 26.3").

## 6. Coverage by file type

Legend: **value** to pack makers (H/M/L), **effort** in agent-days, **1.12.2 limits**.

| File type | Value | Effort | Plan | What can't work |
|---|---|---|---|---|
| Tags (item, block, entity_type, fluid, function, enchantment, damage_type, ...) | H (base for all) | 4 | Core tag registry over `DataTags`; built-in vanilla tags from 26.3 (generated, like `unlocks.txt`); ore-dictionary bridge both ways (`#minecraft:planks` = `plankWood` + tag members; packs can add ore names via `c:`/`forge:` tags) | Tags of things 1.12 lacks resolve to fewer members (logged once) |
| Loot tables | H | 10 | Convert to 1.12.2 `LootTable` objects; modern-only entries/conditions/functions as Core subclasses of `LootEntry`/`LootCondition`/`LootFunction`. Replaces TT's `ModernLoot` and GD's `CampLoot` (they call Core). New ids (blocks/*, archaeology, equipment) need a small Core patch so `LootTableManager` loads ids with no 1.12.2 file. Block tables apply through `HarvestDropsEvent` only for blocks whose drops 1.12.2 hardcodes, and only when a pack overrides them. | `copy_components` of components 1.12 can't hold; enchantment-provider functions until enchantments are data (Phase 6) |
| Recipes | H | 10 | Crafting shaped/shapeless/transmute to `IRecipe`; `crafting_special_*`/`crafting_dye`/`imbue`/`decorated_pot` map onto 1.12.2's and the family's dynamic recipes; smelting to `FurnaceRecipes` (with XP); blasting, smoking, campfire, stonecutting to `RecipeTweaks` lists; smithing transform/trim to `SmithingUpgrades`/`SmithingTemplates`/`ArmorTrims`. A type whose machine is missing is skipped with the mod it needs. | Recipe book categories are cosmetic only; client-side world-pack recipes until Phase 9 |
| Predicates | H (loot, advancements, commands use them) | 5 | One condition model shared by loot, advancements and `execute if predicate` | Conditions on state 1.12 doesn't track (e.g. `entity_properties` with `movement`, slots of components) |
| Item modifiers | M | 2 (on top of loot functions) | Same function model as loot; `/item modify` in Phase 7 | Same as loot functions |
| Advancements | M | 6 | Modern JSON to 1.12.2 `Advancement` via its own builder; triggers mapped to 1.12.2 criteria or Core triggers fired from events; the family's criteria factories kept | Triggers for systems 1.12 lacks without a backport (e.g. `crafter_recipe_crafted` needs TT) |
| Functions + command engine | H (the big one) | 35-50 | See Phase 7 | See 7 |
| Item data components | H (everything after 1.20.5 uses them) | 8 | `datapack.component.Components`: a codec from components to 1.12.2 NBT and back. Mapped: custom_name, item_name, lore, enchantments, stored_enchantments, damage, max_damage, unbreakable, dyed_color, potion_contents, custom_data, attribute_modifiers, trim, banner_patterns, base_color, container, bundle_contents, firework(s), written_book_content, writable_book_content, profile, instrument, jukebox_playable, ominous_bottle_amplifier, block_entity_data, entity_data, enchantment_glint_override, hide_tooltip / tooltip_display. Others go to a Core NBT bag `BCComponents` that Core reads where it emulates them. | `item_model`, `custom_model_data`, `equippable` models, `consumable` animation and other client models need a resource pack and client code; `food`, `tool`, `weapon`, `use_cooldown` are emulated only if Phase 6b does it |
| Damage types | M | 3 | Registry over 1.12.2 `DamageSource`; family sources registered with their modern ids; tags (`#minecraft:bypasses_armor`) drive Core's checks | Exhaustion and death messages per type are fine; scaling rules partly |
| Enchantments | H (most-wanted after loot) | 15 | Phase 6b: data-driven enchantments as 1.12.2 `Enchantment` subclasses with a Core effect engine for the common effect components (damage, attributes, armor effectiveness, protection, item damage, mob effects, run function) | Effects with no 1.12 hook; numeric ids must stay stable (see rule 1) |
| Trim patterns and materials | M | 2 | Onto `ArmorTrims` (already string ids) | Textures need a resource pack (Core's trim atlas generator could read modern palettes) |
| Banner patterns | M | 3 | Onto 1.12.2 `BannerPattern` via `EnumHelper` (V&P and TT already do) | 1.12's banner pattern count is limited by its hash names; new patterns need a resource pack |
| Painting variants | M | 2 | Onto TT's `EntityModernPainting` | Textures need a resource pack; without TT, skipped |
| Jukebox songs | L | 2 | Onto 1.12.2 records via a Core disc item per song, or onto existing discs | Sounds need a resource pack |
| Wolf, cat, frog, pig, cow, chicken variants | M | 3 each system | Onto the owning backport's variant (T&T, V&P, WU, TT), string ids | Cat and axolotl save ints: new variants need an int range per pack (logged), no renumbering |
| Villager trades, trade sets (26.1+) | H for our mods | 5 | Onto `TradeRegistry`/`TradeTweaks` with V&P's tables | Without V&P, onto 1.12.2's careers only |
| Chat types | L | 1 | Format strings for chat/msg | Signed chat |
| Dimensions, dimension types | L-M | 10+ | Only flat, void and fixed-biome dimensions through 1.12.2 `WorldProvider`; noise dimensions wait for the terrain engine | Custom noise terrain |
| Worldgen: structures, sets, pools | H | done | Already in Core; add overriding vanilla ids (Phase W1) | Concentric rings placement (strongholds) until W1 |
| Worldgen: configured/placed features, carvers | M | 12 | Phase W2: feature types 1.12 can place (ore, disk, tree via DT or vanilla, random patch, simple block, geode with C&C, ...) through Core's decorate driver | Features of blocks that don't exist |
| Worldgen: biomes, noise settings, density functions, surface rules | H (Terralith, Tectonic) | 40+ | Research only (W3): needs a modern terrain engine; C&C's terrain work is the starting point | Everything until then |
| Dialogs (1.21.6+) | L | 4 | 1.12.2 `GuiScreen` from the dialog JSON (notice, confirmation, multi-action, input) | Client-only: needs Core on the client |
| Test instances/environments | L | skip | Logged | Mojang's GameTest |
| Timelines, world clocks | L | 3 | Onto Core's tick system where they drive day/night | |

## 7. Hard limits

| Case | Core does |
|---|---|
| A pack names a block, item, entity or biome 1.12.2 lacks | If a backport provides it (owner or Core's supplied copy), map onto it. Otherwise skip that entry, pool, recipe or command and say which backport would provide it. A whole file is skipped only when nothing in it is left. |
| A pack's structure needs blocks nothing provides | `ModernPalette.fallback` as today, with a report line. |
| A pack needs client resource-pack features (models, item_model, custom fonts, shaders, core shaders, sounds, textures) | Data side loads; the report says "needs a resource pack". Core reads a pack's `assets/` only for what 1.12.2 can use: textures through `ModernTextures`, lang files through the lang adapter, sounds.json. Models in the modern format: no. |
| Data components 1.12.2 can't hold | Stored in `BCComponents` NBT so they survive and round-trip; ignored by 1.12.2. Emulated only where a phase says so. |
| Display entities (`block_display`, `item_display`, `text_display`), `interaction`, `marker` | Marker: emulated (a Core invisible entity; many function packs use it). Display and interaction entities: Phase 8 could add them as client-rendered Core entities; until then, skipped, and the command that summons them fails as modern does for an unknown entity. |
| Entity NBT that differs from 1.12.2 (attribute names, `components` item stacks, `Brain`) | NBT path adapters for the common keys (item stacks, attributes, `CustomName`, `Tags`, `Passengers`, `ArmorItems`/`HandItems` vs `equipment`). Everything else reads 1.12.2's own NBT. |
| Light blocks, `minecraft:light` | Skipped unless a backport adds them (Core could supply one: Phase 8). |
| Numeric registries (enchantments, potions, biomes) | New entries get ids after all mods' ids, recorded in the world; never reshuffled. |
| Vanilla mechanics 1.12 lacks with no backport (e.g. sniffer without T&T) | Skipped with the backport named. |

## 8. Coverage targets and the pack corpus

Phase 0 builds a corpus: the 50 most-downloaded Modrinth data packs that need no mod (from Modrinth's public search
API by downloads, 2026-12-01, skipping add-ons for Cobblemon, Create, Let's Do, Repurposed Structures, Lost
Cities and similar), plus the 10 most-downloaded CurseForge-only packs and Vanilla Tweaks' data packs (checked
when Phase 0 runs). Each pack is downloaded at its newest 26.3 version and at one 1.20.1 version, run headless, and
graded **full** (works as on modern, as far as the harness checks), **partly** (loads with skips that change what a
player sees) or **not** (does nothing useful).

The list is Appendix A. These are **predicted** grades from what each pack is, not measured. Phase 0 replaces them
with measured grades:

| Corpus (50) | Full | Partly | Not |
|---|---|---|---|
| Today (Core 1.6.0) | 0 (0%) | 14 (28%) | 36 (72%) |
| After Phases 0-3 (tags, loot, recipes) | 15 (30%) | 3 (6%) | 32 (64%) |
| After W1 (vanilla structure overrides) | 21 (42%) | 7 (14%) | 22 (44%) |
| After Phases 4-7 (predicates, advancements, components, registries, commands) | 26 (52%) | 12 (24%) | 12 (24%) |
| Never without a terrain engine (W3) | | | 9 terrain packs (18%) |

By kind: 24 structure packs (about half replace vanilla structures), 9 terrain and biome packs, 13 function packs,
4 recipe or loot packs. Structure packs are the easy, high-download half; terrain packs are the hard floor.

## 9. Phases

Each phase ships on its own, behind its own setting, and passes the rules in section 3.

### Phase 0: foundation and proof tools (6 days)

- `/backportdump` and `-Pselftest=dump`; baseline dumps of every family mod alone and all together, committed to
  `testdata/dumps/1.6.0/`.
- `PackRepository`: sources, `pack.mcmeta`, overlays, filters; `config/backportcore/datapacks/` (the structures
  folder becomes an alias); world `datapacks/` read on the server; `/datapack list|enable|disable|report`.
- `PackReport` and the codec library.
- `tools/datapacks/formats.py` (format table from the jars) and the corpus harness with measured grades for today.
- Ships: dumps for testing, reports for users, the measured coverage numbers. No behavior change.

### Phase C: the modern block and item catalog (9 days)

The foundation for everything that names a block or item. It is information only: block code stays in the
backports, Core's shared blocks stay as `SHARED_BLOCKS.md` has them, and no registry name changes.

**What it is.** One generated, versioned table in Core of every Java block and item id from 1.13 to 26.x. For each:

- Physical: shape family (cube, pillar, stairs, slab, wall, fence, fence gate, door, trapdoor, pane, plant, button,
  pressure plate, sign, ...), material, sound, light, hardness, resistance, map color, flammability, tool and level.
- Data: states and default state, and vanilla tags at each version.
- Versions: the first and last version that has it, and the renames, so the data-pack loader asks
  `Catalog.at(format).block("minecraft:grass")`.
- Family: its owner (`ownership.BlockOwnership`, `ItemOwnership`), whether Core supplies it (`supplied/blocks.txt`),
  and its creative place (`creative/order_26_*.txt`).
- 1.12.2: its equivalent with metadata (`structure/flattening.txt`, `item_names.txt`, `defaults.txt`).

**What it unifies.** Each of these keeps its public API as a thin view over the catalog, so callers don't change:

| Today | Holds | Becomes |
|---|---|---|
| `ownership.BlockOwnership`, `ItemOwnership` | owners (in code) | the catalog's owner column; the code table stays the source until generated rows match it |
| `supply.SuppliedBlocks`, `supplied/blocks.txt` | the physical columns of supplied blocks | rows of the catalog with `supplied=yes` |
| `structure.Flattening`, `flattening.txt`, `defaults.txt` | 1.13 state to 1.12.2 state | the catalog's 1.12.2 column |
| `structure.ModernItems`, `item_names.txt` | item renames and metadata | the same |
| `structure.ModernBlockScan` | names structure files place | asks the catalog what each name becomes |
| `wood.WoodSet` | wood set members | catalog shape families grouped by set |
| `ores.OreMaterials` (Core `claude/ore-materials` 356aff5, not merged) | ore materials for Ore Unity | catalog rows tagged with a material; merges onto the catalog or the catalog adopts it, whichever lands second |

**How it's built.** `tools/catalog/build.py`, never edited by hand.

- From each version's server jar it reads `java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar
  --reports`: `blocks.json` (states, defaults), `registries.json` (every id), and `items.json` where the version has
  it. Downloads are pre-approved. Most client jars are already in `G:/MCDownloads`.
- Physical columns are read from 26.x's `Blocks.class` through javap, as `tools/supplied-blocks/generate.py` does
  today (the reports don't carry them). That code moves into the tool.
- Tags come from each jar's `data/minecraft/tags/`, and renames from the data fixers, as `items.py` does now.
- Family columns come from the family's release jars and `owners.txt`.

**Files.** `assets/backportcore/catalog/blocks.tsv`, `items.tsv`, `renames.tsv` (id, from data version, to id) and
`versions.tsv` (version, data version, pack format), each a few thousand rows. The tool also writes a diff report
against the previous build.

**API** (`backportcore.catalog`, documented in API.md):

- `Catalog.block(id)`, `item(id)`, `at(packFormat)`
- `Entry.shape()`, `sound()`, `owner()`, `supplied()`, `legacy()`, `tags()`
- `Catalog.byShape(shape)`, `byOwner(modid)`

Other mods read it; nothing registers through it.

**Users.** Supplied blocks, data-pack id and tag resolution (Phases 1-3), structure export (the structure-block save
work), Ore Unity, creative tabs.

**Proof.**

- Every current consumer gives the same answer before and after. A dump test asks every API above for every id it
  answers today, with the old code and the view, and diffs them.
- The catalog's 1.12.2 column matches `flattening.txt` and `item_names.txt` row for row.
- `supplied/blocks.txt`, regenerated from the catalog, is byte-identical.
- Self-test counts are unchanged.

**Deliverable.** Core minor release: tool, generated files, `backportcore.catalog` API, views over the old tables,
`/backportdump catalog`. No backport changes. Days: tool 4, views and API 3, proof 2.

### Phase 1: tags (4 days)

- Item, block, entity, fluid and function tags, merged as modern; Core's built-in vanilla tags (from the catalog).
- Ore dictionary bridge both ways. `DataTags` becomes a view of the new registry (its API unchanged).
- WU `SculkTags` and `GameEventTags` can read tags later (their own step).
- `docs/DATA_PACKS.md`, the user guide with the support table.
- Ships: tags usable by every later phase and by other mods through `api.Tags`.

### Phase 2: loot tables (10 days)

- Loot model, adapters 4 to 121 (the 1.17 number providers, 1.20.5 components, 1.21 enchantment functions, 26.3
  `type`/`condition`), bridge to 1.12.2 `LootTable`.
- Sources: jars and config packs at startup; world packs on each world load (1.12.2 loot is per world).
- Overrides: a pack's `minecraft:chests/simple_dungeon` replaces 1.12.2's table in `LootTableLoadEvent` at
  `HIGHEST`. The family's injections stay on top (decision D2).
- Ids: a modern id with no 1.12.2 file (blocks/*, `archaeology/*`, `equipment/*`, `shearing/*`) loads through a
  Core patch on `LootTableManager`'s loader (entered in PATCHES.md). Modern ids that 1.12.2 names differently go
  through `ModernPalette.lootTable` (for example `minecraft:entities/zombified_piglin` to 1.12.2's
  `minecraft:entities/zombie_pigman`).
- Block tables: only for vanilla blocks a pack overrides, through `HarvestDropsEvent`; the family's code drops
  stay unless the pack names that block.
- Archaeology: T&T's brushable blocks already store a table id; pack tables under `archaeology/` just load. The
  vault and trial spawner (TT) read through Core.
- Migrations, each its own minor release with dumps identical:
  - TT 1.2: `ModernLoot` calls Core; `config/trickytrialsbackport/trials/<ns>/loot_table/` keeps working and is
    also read as a data pack (its files are already 1.21 format). Trial spawner configs stay TT's.
  - GD: `CampLoot` calls Core.
  - NU, UA, WU: custom functions and conditions get modern names where modern has the same thing (NU's SetItem,
    EnchantByName; UA's exploration map; WU's set_instrument). The 1.12 names keep working in 1.12 files.
- Ships: modern loot tables from any pack; the structure packs that already generate get their chests.

### Phase 3: recipes (10 days)

- Recipe model, adapters (1.13 names, 1.20.5 results, 1.21 folders, 1.21.2 ingredients, 26.x types), bridges per
  type as in section 6. `SuppliedRecipes` moves onto the same reader (its table rows become recipe JSON).
- Ids: a pack's `minecraft:oak_door` replaces the recipe that makes the same result. 1.12.2's own ids differ
  (`minecraft:wooden_door`), so Phase 3 generates `recipes/ids.txt`: modern id to the 1.12.2 or family recipe id,
  matched by result and shape from 26.3's and 1.12.2's jars and the family dumps. Family recipes are found by their
  result's modern id, as `RecipeUnlocks` does.
- Removing: modern has no delete; packs override with an impossible recipe or use loader conditions
  (`neoforge:conditions`, `fabric:load_conditions`). Core honors `"neoforge:false"`, `fabric:not` of always-true,
  `forge:false`, and treats a recipe of no items as a removal. A pack can also list removals in a Core file
  (`data/<ns>/backportcore/removed_recipes.json`), documented as Core's own.
- Machines: stonecutting, smoking, blasting and campfire go into a new **pack layer** of each `TweakList`, applied
  before the script layer, so `/backporttweaks` shows them and CraftTweaker removes them.
- Recipe book: pack recipes get unlock rules from the pack's own advancements (`recipes/` advancements), else from
  `unlocks.txt` by result, else "any ingredient", as `RecipeUnlocks` does now.
- JEI/HEI: crafting recipes appear by themselves; machine recipes through the backports' JEI plugins, which read the
  same lists. The plugins are checked in a client (the crafttweaker note says JEI display was never checked).
- Ships: recipe packs (Smelting Plus, MasterCutter), modern recipes in mods' jars.

### Phase W1: vanilla structure overrides (5 days)

- A pack's `minecraft:stronghold`, `pillager_outpost`, `ancient_city`, `mansion`, `ruined_portal`, ... replaces
  the generator that makes it today (1.12.2's or a backport's), as modern does. Today Core skips those ids.
- Needs: turning off 1.12.2's or the backport's generator for that id, keeping `/locate`, structure ids in saved
  chunks (old chunks keep their old pieces), seed parity for every id not overridden, and concentric-rings
  placement for strongholds.
- Ships: the overhaul packs (Dungeons and Taverns' splinters, Hopo, Improved Pillager Outpost).

### Phase 4: predicates, item modifiers, advancements (8 days)

- One condition model for loot, advancements and later commands; files under `predicate/` and `item_modifier/`.
- Advancements in modern JSON onto 1.12.2's advancement manager (world packs work: 1.12.2 reloads them per world).
  Triggers mapped; family criteria (`villagerbackport:crossbow`, `cavesandcliffsbackport:goats`, ...) unchanged.
- Ships: advancement packs, and the pieces function packs lean on.

### Phase 5: item data components (8 days)

- `Components` codec (section 6), used by loot, recipes, advancements, then commands.
- Existing family NBT (trim, sherds, instrument, playlist_position, goat horns) is the 1.12.2 side of the
  matching component; nothing re-saves.

### Phase 6: data-driven registries (6a: 10 days, 6b enchantments: 15 days)

- 6a, in this order: damage types, trim patterns and materials, painting variants, wolf/frog/farm-animal variants,
  banner patterns, jukebox songs, villager trades (26.1). Each maps onto the owning backport's own system; the
  backport moves to Core's registry in its own release (Appendix B).
- 6b: enchantments. The family's enchantments get their modern JSON as a Core-shipped built-in pack so they stay the
  same code and numeric ids, and packs can change their values.
- Ships: variant and enchantment packs (VeinMiner Enchantment, Portfolio with TT and a resource pack).

### Phase 7: the command engine and functions (35-50 days, the big one)

Brigadier is Mojang's open-source (MIT) parser; Core shades it relocated. 1.12.2's commands stay as they are.

- 7a (10): engine, dispatcher, argument types (block pos, vec3, rotation, resource location, item/block predicates,
  NBT, SNBT, text components), `.mcfunction` loading from `function/` and `functions/`, function tags,
  `#minecraft:load` and `#minecraft:tick`, `/function`, `/schedule`, `/reload` (server-only parts). The common
  commands: `give`, `summon`, `setblock`, `fill`, `tp`, `effect`, `kill`, `say`, `tellraw`, `title`, `playsound`,
  `particle`, `tag`, `gamerule`, `time`, `weather`.
- 7b (8): selectors with every modern argument (`type`, `tag`, `scores`, `nbt`, `predicate`, `distance`, `x/y/z/dx`,
  `limit`, `sort`, `advancements`, `gamemode`, `level`, `x_rotation`), NBT paths, `/data` (entity, block, storage),
  command storage (a world saved data file as modern's `command_storage_<ns>.dat`).
- 7c (10): `/execute` with every subcommand (as, at, positioned, rotated, facing, align, anchored, in, on, summon,
  if/unless block|blocks|entity|score|data|predicate|function|items|loaded|dimension|biome, store, run).
- 7d (6): scoreboards (modern criteria and number formats over 1.12.2's scoreboard), `/trigger`, `/bossbar`,
  `/team` extras.
- 7e (6): macros (`$` lines with `$(key)`), `/return`, `/return run`, `/random` (Core's), function return values, the
  per-tick command limit.
- Where commands run: pack functions always use the modern engine. Chat, command blocks and 1.12.2's own
  `data/functions` keep 1.12.2's syntax, unless decision D1 says otherwise. Family commands stay registered in 1.12.2
  and are also offered to the modern engine with their current syntax.
- Ships after 7a+7b: simple function packs (day counters, armor stand arms, vein miners).

### Phase 8: emulated content (as wanted, 3-8 days each)

Marker entity, light block, display entities, dialogs. Only when the corpus shows they unlock several packs.

### Phase 9: world-pack recipes and tags (5 days)

Sync packet for recipes and tags from a world's packs (clients with Core only); recipe book refresh.

### Phase W2 and W3: worldgen

W2 (12): configured and placed features, carvers. W3: noise terrain (research, not scheduled).

### Totals and the first target

| Phase | Days |
|---|---|
| 0 foundation | 6 |
| C block and item catalog | 9 |
| 1 tags | 4 |
| 2 loot | 10 |
| 3 recipes | 10 |
| W1 structure overrides | 5 |
| 4 predicates, advancements | 8 |
| 5 components | 8 |
| 6 registries | 25 |
| 7 commands | 35-50 |
| 8, 9, W2 | 30+ |

**Best first target: Phase 0, then C, 1 and 2 (about 29 days).** The catalog comes before the rest because every
later phase resolves names through it, and it ships on its own (one table instead of seven). Loot is server-only, so world packs work at once
without a sync. It replaces two evaluators the family already maintains (TT, GD), and LootTweaker gives a clear
compatibility test. It also fills the chests of the structure packs Core already generates, which are the most
popular packs. Recipes are next: more visible, but both sides must agree and the machines route through four mods.

## 10. Open decisions

- **D1. Chat commands.** Pack functions use the modern syntax. Should typed commands and command blocks also accept
  it? Options: (a) never (safest, default); (b) a setting `datapacks.modernCommands`: try modern first, fall back to
  1.12.2 for unknown names and parse failures; (c) a per-command-block flag. Existing worlds' command blocks hold 1.12
  syntax, so (a) or (c) never breaks a save.
- **D2. Loot overrides vs the family's additions.** Vanilla: an override drops everything, including what a newer
  version added. Plan: the family's `LootTableLoadEvent` additions stay on top of a pack's table (rule 7). The
  alternative is vanilla-exact replacement, so an old pack's chests lose sherds and templates.
- **D3. Which version Core claims.** Core claims format 121 (26.3) for overlays. A pack with a 1.20.1 overlay and a
  1.21 overlay gets the 1.21 one. That is right for content, but it assumes the newest backport set. Should Core claim
  the version of the newest installed backport instead (as trades do, "newest backport picks the table")?
- **D4. Folder name.** `config/backportcore/datapacks/` as the new name, with `structures/` read as an alias.

## Appendix A: the 50-pack corpus (predicted grades)

Kinds: S structure (new), SO structure that overrides vanilla, T terrain/biomes, F functions, R recipes/loot.
Grades today / after 0-3 / after W1 / after 4-7. F full, P partly, N not.

| # | Pack (Modrinth, by downloads) | Kind | Today | 0-3 | W1 | 4-7 | Why |
|---|---|---|---|---|---|---|---|
| 1 | VeinMiner | F | N | N | N | F | functions, tags |
| 2 | Terralith | T | N | N | N | N | noise worldgen |
| 3 | Dungeons and Taverns | S+SO | P | P | P | F | structures, loot, some functions and components |
| 4 | Towns and Towers | S | P | F | F | F | jigsaw villages, loot |
| 5 | VeinMiner Enchantment | F | N | N | N | F | enchantment registry (6b) |
| 6 | Tectonic | T | N | N | N | N | density functions |
| 7 | Trek | S | P | F | F | F | |
| 8 | Geophilic | T | N | N | N | N | biome overhaul |
| 9 | Incendium | T | N | N | N | N | nether biomes, bosses |
| 10 | Explorify | S | P | F | F | F | |
| 11 | Structory: Towers | S | P | F | F | F | |
| 12 | Structory | S | P | F | F | F | |
| 13 | Dynamic Lights | F | N | N | N | P | light blocks (Phase 8) |
| 14 | Spawn Animations | F | N | N | N | P | display entities |
| 15 | Hearths | T | N | N | N | N | nether biomes |
| 16 | True Ending | F | N | N | N | P | bossbars, display entities |
| 17 | From The Fog | F | N | N | N | P | resource pack, display entities |
| 18 | Nullscape | T | N | N | N | N | end terrain |
| 19 | Luki's Grand Capitals | S | P | F | F | F | |
| 20 | D&T Ancient City Overhaul | SO | N | N | F | F | needs WU's ancient city replaced |
| 21 | Stony Cliffs Are Cool | T | N | N | N | N | |
| 22 | Tidal Towns | S | P | F | F | F | |
| 23 | ATi Structures | S | P | P | P | P | custom spawners and components |
| 24 | D&T Stronghold Overhaul | SO | N | N | F | F | concentric rings |
| 25 | Vanilla Refresh | F | N | N | N | P | 30 features, some client-side |
| 26 | Ender Dragon Fight Remastered | F | N | N | N | P | |
| 27 | Anytag | F | N | N | N | N | display entities |
| 28 | Hopo Better Underwater Ruins | SO | N | N | F | F | UA's ocean ruins replaced |
| 29 | D&T Pillager Outpost Overhaul | SO | N | N | F | F | V&P's outpost replaced |
| 30 | Day Counter | F | N | N | N | F | |
| 31 | Hopo Better Mineshaft | SO | N | N | P | P | 1.12 mineshafts are code |
| 32 | Amplified Nether | T | N | N | N | N | |
| 33 | Guns++ | F | N | N | N | N | resource pack models, components |
| 34 | Armor Stand Arms | F | N | N | N | F | |
| 35 | Improved Pillager Outpost | SO | N | N | F | F | |
| 36 | Tool Trims | R | N | P | P | P | trims on tools need T&T changes and a resource pack |
| 37 | Hopo Better Ruined Portals | SO | N | N | F | F | NU's ruined portal replaced |
| 38 | Unnamed Desert | S | P | F | F | F | |
| 39 | Players Drop Heads | R | N | F | F | F | player loot table hook |
| 40 | D&T Woodland Mansion Overhaul | SO | N | N | P | P | 184 rooms, mansion code replaced |
| 41 | qrafty's Jungle Villages | S | P | F | F | F | |
| 42 | DeCubed Dungeons | SO | N | N | P | P | dungeons are features (W2) |
| 43 | Smelting Plus | R | N | F | F | F | |
| 44 | Gardener's Dream | F | N | N | N | N | display entities |
| 45 | D&T Swamp Hut Overhaul | SO | N | N | P | P | |
| 46 | Ships | S | P | F | F | F | illager boats via functions are partly |
| 47 | Wabi-Sabi Structures | S | P | F | F | F | |
| 48 | Grim Kingdoms (Vanilla Edition) | S | P | F | F | F | |
| 49 | MasterCutter | R | N | F | F | F | needs V&P's stonecutter |
| 50 | Continents | T | N | N | N | N | |

## Appendix B: per-mod migration notes

Each line is one minor release of that mod, after the Core phase it needs. Dumps identical, saves untouched.

| Mod | Moves onto Core | Notes |
|---|---|---|
| TT | Phase 2 loot (`ModernLoot`, `ModernIds`), 6a paintings, farm variants, banner patterns, 6b mace enchantments | Keep `config/trickytrialsbackport/trials/`; vault `config` NBT unchanged; the 63 recipe-unlock advancements stay |
| GD | Phase 2 (`CampLoot`), 6a jukebox songs | `LootOriginTransformer` stays until Core provides loot origin |
| T&T | Phase 2 archaeology, 6a trims, wolf variants, sherds as `decorated_pot_pattern` (26.3) | `sherds` NBT unchanged; rename `tags/blocks/` file to `tags/block/` (both read) |
| V&P | Phase 3 machine pack layers, 6a trades (26.1 `villager_trade`), banner patterns | Recipe conditions keep working; cat `CatType` int stays |
| NU | Phase 2 custom loot names, Phase 3 `smelting.json` as recipe JSON | 83 recipe JSON with `netherupdatebackport:items` stay 1.12 JSON |
| UA | Phase 2 exploration map function | Tropical fish `Variant` int stays |
| WU | Phase 1 `SculkTags`, 6a frog variants, instruments | |
| C&C | Phase 1 tags for raw ores, axolotl variants stay int | `RawOreMachines` untouched (other mods' machines) |
| BB | none needed | |
| DTB | none needed | |
| Core | Phase C views over `BlockOwnership`, `SuppliedBlocks`, `Flattening`, `ModernItems`, `ModernBlockScan`, `WoodSet`; `SuppliedRecipes` onto the recipe reader (Phase 3), `DataTags` onto the tag registry (Phase 1), `CampfireRecipes` pack layer | |
