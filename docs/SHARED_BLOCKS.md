# Shared blocks

Blocks more than one backport needs. Since Core 1.5.1, Core registers the ones Village & Pillage Backport and Update
Aquatic Backport both had, and the campfire V&P and Buzzy Bees Backport both had, once, under `backportcore:` names that
never change. Code: `shared/` (`SharedBlocks`).
Everything else stays in its own backport.

## Why

1.14's villages are built from 1.13 blocks, so Village & Pillage (V&P) shipped stripped logs, wood trapdoors, blue
ice and sea pickles first. Update Aquatic (UA) needed the same blocks and copied them, and Trails & Tales (T&T) copied
the stripped logs for its hanging signs. Each copy was registered only while its owner was absent, under the copier's
own mod id. That meant adding or removing one of those mods renamed every one of these blocks in a world:

- Adding the owner renamed copies to the owner's name (`ownership.CopyRemapping`, since Core 1.4.5).
- Removing the owner renamed them back only where the copier wrote its own reverse remap. UA did. T&T did not.
- Turning off V&P's `villageBlocks.enabled` or UA's `woodset.enabled` deleted the blocks from worlds.
- The sea pickle moved from V&P to UA in V&P 2.5.0. V&P then kept a placeholder block, `migrate.BlockSeaPickleKept`,
  so worlds without UA would not lose their pickles.

A block with one stable name avoids all of that.

## The duplicate list

Survey of every release jar (Core 1.5.0, V&P 2.8.0, UA 1.3.0, Buzzy Bees 1.2.0, Nether Update 1.2.0, Caves & Cliffs
1.2.0, Wild Update 1.2.0, T&T 1.0.6, Tricky Trials 1.1.0, Game Drops 1.1.0, Dynamic Trees Backport 1.1.0). Each jar's
blockstates were read, then the owner table (`ownership.BlockOwnership`) and each mod's registration code. Core's 436
supplied decorative copies (`supply/`, `supplied/blocks.txt`) are not counted as duplicates. They are Core's own
stand-ins, registered only when no backport has the block.

| Blocks | Registered by | Before 1.5.1 | Now |
|---|---|---|---|
| `stripped_<wood>_log`, `stripped_<wood>_wood` (6 woods, 12 blocks) | V&P, UA, T&T | V&P owned; UA copied without V&P; T&T copied without both | **Core** |
| `<wood>_trapdoor`, `_button`, `_pressure_plate` (5 woods, 15 blocks) | V&P, UA | V&P owned; UA copied | **Core** |
| `blue_ice` | V&P, UA | V&P owned; UA copied | **Core** |
| `sea_pickle` | UA, V&P (placeholder) | UA owned; V&P kept a placeholder without UA | **Core** |
| `smithing_table` | V&P, Nether Update, T&T | V&P owns; the others copy | unchanged |
| `lantern`, `mossy_stone_brick_{slab,stairs,wall}`, `smooth_quartz_slab`, `stone_brick_wall` | Nether Update, V&P | copy while the other is absent | unchanged |
| `campfire` | V&P, Buzzy Bees | V&P's; Buzzy Bees copied it without V&P, with no remap between them (a Buzzy Bees world stopped at the missing-blocks prompt once V&P was added) | **Core** |
| `soul_campfire` | Nether Update | Nether Update's alone (Buzzy Bees only reads it, through `BeeSmoke.addSource`) | unchanged, not a duplicate |
| `bamboo`, `bamboo_sapling` | V&P, T&T | V&P owns; T&T copies | unchanged |
| `chain` | Nether Update, T&T | Nether Update owns; T&T copies | unchanged |
| `tuff`, the copper set (47 blocks), `copper_ore`, `raw_copper_block` | Caves & Cliffs, Tricky Trials (tuff: also Game Drops) | C&C owns; the others copy | unchanged |
| `amethyst_block`, buds, `amethyst_cluster`, `budding_amethyst`, `calcite`, `smooth_basalt` | C&C, T&T | C&C owns; T&T copies | unchanged |
| `deepslate` and its 22 variants | C&C, Wild Update | C&C owns; Wild Update copies (`DeepslateCopies`) | unchanged |
| `sculk_sensor` | Wild Update, T&T | Wild Update owns; T&T copies | unchanged |
| `leaf_litter` | Tricky Trials, Game Drops | Tricky Trials owns; Game Drops copies | unchanged |

Dynamic Trees Backport registers none of these.

No two backports register the same block in one game today: a copier always gives way to an installed owner. The
"unchanged" rows can still rename blocks when their owner is removed from a world. They are left for a later step,
because each one carries behavior that lives in its backport: oxidation, vibrations, amethyst growth and the smithing
screen. See "Not done here" below.

## Design

### Ids

Each block keeps its vanilla-matching path under `backportcore:`, for example `backportcore:stripped_oak_log`,
`backportcore:spruce_trapdoor` and `backportcore:sea_pickle`. These are the same names Core's supplied decorative
copies already used, so a world that holds those copies gets the real blocks under the same names.

There are 30 blocks, each with an item: 12 stripped logs and woods, 15 trapdoors, buttons and pressure plates, blue
ice, the sea pickle and the campfire. That is 30 block ids, and the 28 wood and ice names stop using a supplied-copy
slot.

### Registered in every game

Core registers them whatever else is installed. The task allowed this ("or always, if that's simpler and cheap on
block ids"), and it is the only choice that never renames them. No config switch can remove them.

- V&P's `villageBlocks.enabled` and UA's `woodset.enabled` are gone, along with their lang keys. The rest of each
  category stays.
- Both mods keep their `axeStripping` switch. Each one feeds `SharedBlocks.axeStripping`, and either one off turns
  stripping off.

### The classes

The classes are V&P's (`BlockStrippedLog`, `BlockWoodRedstone`, `BlockBlueIce`, `Wood`, `AxeStripping`) and UA's
`BlockSeaPickle`, moved into `shared/` with only package and doc changes. Their states and metadata are the ones every
older copy used, so every old name is a plain rename. With the blocks come:

- the recipes, under `backportcore:shared/...`;
- 1.14's narrowing of vanilla's trapdoor, button and pressure plate recipes to oak planks;
- charcoal from stripped logs, lime dye from sea pickles, the 100-tick wooden button fuel, `logWood` ore names, and
  fire spread;
- the `backportcore:item.axe.strip` sound;
- the old stored-`waterlogged` migration for sea pickles.

Assets came from V&P (the wood set and blue ice) and UA (the sea pickle) through `tools/shared-blocks/copy_assets.py`.
Block models and textures live under `shared/`. Blockstates and item models replace the supplied copies' files of the
same names, and `tools/supplied-blocks/generate.py` now skips those names. The supplied table rows stay, for a game
where an older backport still has the blocks.

### The campfire

`shared/campfire/` is V&P's campfire, moved unchanged. That includes the block, tile entity, cooking recipes, events,
the dowsing packet (now on Core's `backportcore_fire` channel), smoke particles and renderer. It also brings the crackle
sound, the crafting recipe (now in code) and the assets. Two things stay with the mods:

- **Cook time, extra foods and excluded foods** stay in V&P's and Buzzy Bees' `campfire.*` config. Each mod hands its
  values to `CampfireContent.settings`; V&P's win when both are installed.
- **V&P's interact-with-campfire statistic** stays with V&P (`CampfireContent.cookStat`).

Both mods' `campfire.enabled` switches are gone.

Tile entities have no missing-mapping event in 1.12.2, so the old tile entity ids `villagerbackport:campfire` and
`buzzybeesbackport:campfire` are registered to subclasses (`CampfireContent.Legacy*`). These load the old campfire's
food and cook times, then save it under `backportcore:campfire`.

### Remaps

The owner table now says `backportcore` for all 29 names. Two handlers rename old names:

- **Forward:** `ownership.CopyRemapping` already renames any family mod's missing copy to the owner's block. It
  covers blocks and items, so `villagerbackport:`, `updateaquaticbackport:` and `trailsandtalesbackport:` names all
  become `backportcore:` ones as a world loads. This includes V&P's kept `villagerbackport:sea_pickle`. Metadata
  carries over unchanged.
- **Back:** `SharedBlocks.missingBlocks` and `missingItems` handle a world saved with Core's names and opened beside
  an older backport (next section). They turn Core's names into that backport's.
- **Sounds:** Forge saves sound event ids in the world too, so the first upgrade test stopped at the prompt over
  `villagerbackport:item.axe.strip`. `SharedBlocks.missingSounds` renames V&P's and UA's `item.axe.strip`, and V&P's
  and Buzzy Bees' `block.campfire.crackle`, to Core's. Beside an older V&P or Buzzy Bees it renames Core's crackle back
  to theirs.

`SuppliedBlocks` never registers a copy of a shared name, and its own two-way rename skips those names.

### An older V&P or UA beside Core 1.5.1

V&P 2.8.1 and UA 1.3.1 need Core 1.5.1. Core 1.5.1 can still meet an older V&P or UA, which registers its own blocks.
`SharedBlocks.preInit` reads the installed versions:

| Installed | Wood set and blue ice | Sea pickle |
|---|---|---|
| V&P < 2.8.1 | V&P's (owner `villagerbackport`, as in 1.5.0) | Core's (V&P keeps its own placeholder) |
| UA < 1.3.1, no V&P | UA's copies (owner `villagerbackport`, absent, as in 1.5.0) | UA's |
| UA < 1.3.1 with V&P ≥ 2.8.1 | Core's (UA 1.3.0 never copies beside V&P) | UA's |
| anything else | Core's | Core's |

The campfire follows the same rule. V&P before 2.8.1 keeps its own campfire, and Buzzy Bees before 1.2.1 without V&P
keeps its copy. In every other case the campfire is Core's.

When Core steps aside, it logs a `Backport check:` warning that names the mod to update. This follows the same rule
as the debug stick's move.

### What each backport keeps

**V&P 2.8.1** keeps:

- village placement (`BackportBlocks` tries `backportcore:` first, and an older UA's pickle next);
- the wandering trader's blue ice and sea pickles (Core's first; sea pickles are now always for sale, as in vanilla);
- composting sea pickles at 65%;
- the Future MC duplicate pairs for Core's names, with V&P's `compat.futureMcDuplicates` choosing the side;
- Future MC world conversion renames to `backportcore:` names.

It dropped `woodset/`, `migrate/UpdateAquaticPickles`, `BlockSeaPickleKept`, `ItemSeaPickleStandIn`,
`tools/woodset`, and the blocks' assets, lang keys and sound.

**UA 1.3.1** keeps:

- warm-ocean pickles (`CoralGenerator`) and the bone meal spread on coral (`CoralPickles`), both on Core's pickle;
- frozen-ocean blue ice through the owner table.

It dropped `woodset/`, `pickle/`, `tools/woodset`, and the blocks' assets, lang keys and sound.

**Buzzy Bees 1.2.1** keeps:

- `BeeSmoke` and the dispenser's fire charge, which read Core's campfire by name and `lit`, as before;
- the campfire's cooking settings.

It dropped `campfire/`, `tools/campfire`, the copy's assets, lang keys, sound and recipe, and `campfire.enabled`. V&P
2.8.1 also gives Core its cooking settings and the statistic hook, and points villages, trades, Future MC pairs and
conversion, and the campfire recipe book at Core's campfire.

**The other backports:**

- T&T's hanging signs take Core's stripped logs first. Its own copies (`woodcopy/`) never register beside Core 1.5.1,
  and a world's `trailsandtalesbackport:stripped_*` become Core's. T&T 1.0.6 with Core 1.5.1 loses the six vanilla
  woods' hanging sign recipes until it updates, because its lookup knows only V&P's and UA's names.
- Nether Update's basalt generator takes `backportcore:blue_ice` first.
- C&C's Farmer's Future Delight conversion table tries `backportcore:` before each V&P or UA target of these names
  (`FfdTable.shared`). It has no Core API call, so C&C still compiles against Core 1.5.0.

### A pack with only one backport

- **V&P only:** the 29 blocks are Core's. Old `villagerbackport:` blocks, and the kept pickle, become Core's.
- **UA only:** the same, from `updateaquaticbackport:`.
- **Neither:** a Core-only game, such as Core with the Dynamic Trees add-on, still has the 29 blocks, their recipes
  and axe stripping. A structure that names them places Core's.

### Future MC

Future MC 0.2.21 has stripped logs and woods, trapdoors for the five woods, and blue ice under the same names. It has
no wood buttons or pressure plates and no sea pickle.

- V&P registers these Future MC pairs against `backportcore:` names. Hiding duplicates and `KEEP_FUTURE_MC` work as
  before.
- `FutureMcPairs` renames Future MC's names to Core's for `/futuremc convert` and for worlds that removed Future MC.
- Axe stripping still gives way to a handler that already took the click.
- T&T does the same for Core's stripped logs when V&P is absent, using its own `compat.duplicates` setting, and its
  Future MC table renames to Core's names. With UA alone, which never had Future MC pairs, both stripped logs show,
  as before.

## Tests

- **Core self-tests** (`-Pselftest=all`, group `shared`, `SharedBlocksTests`):
  - 30 blocks, each with its item;
  - Core owns every name, and T&T copies none;
  - every V&P, UA, T&T and Buzzy Bees block name, and their items, rename to Core's;
  - the 28 supplied rows have the same metadata, state by state, as the real blocks, with no copy registered beside
    them;
  - structure palette resolution;
  - recipes (with the campfire's), the oak-only vanilla trapdoor, smelting, fuel, ore names and the sound;
  - sea pickle metadata;
  - the campfire's tile entity id, both older ids registered, and a Buzzy Bees campfire tile entity loading and saving
    as Core's;
  - axe stripping, including axis, bark and damage.

  `StructureTests`, `SuppliedTests` and `WaterTests` changed to match. The last full run passed 3158 and failed 1:
  "Adventuring Time reads the underground biome" (`GdWorldgenTests`). That code is unrelated, and the check depends on
  the world: its group passed 176/0 on a fresh world.
- **UA self-tests:** UA's woodset test now runs on Core's blocks in UA's game. It covers crafting for all woods,
  smelting, fuel, fire and ore names, stripping every vanilla log state through the server's click path with UA's
  switch off and on, placement, trapdoors, buttons and plates against oak's, blue ice, sea pickles, and the renames.
  16630 passed, 0 failed.
- **V&P self-tests:** `PickleMoveSelfTest` was removed; the upgrade rig covers what it checked. The waterlog test
  runs on Core's campfire. 796 passed, 0 failed.
- **Buzzy Bees self-tests:** `CampfireSelfTest` runs on Core's campfire: registration, states, lighting, cooking,
  breaking, the signal fire, damage, projectiles, the renames and bees.
- **T&T self-tests:** `StrippedLogSelfTest` checks the Core case: no copies, hanging signs on Core's logs, and its
  copies' names renaming to Core's. `FutureMcSelfTest` expects Future MC's stripped logs to become Core's.
- **Nether Update** passed 8829/0 and **C&C** 5607/0.
- **Upgrade rig** at `G:/VBPTest/sharedblocks` (Forge 2860, MixinBooter, Fluidlogged API 3.3.3; `phase.sh`,
  `gen_cmds.py`). Each world was built with the released jars: every shared block got a non-default metadata value,
  two campfires got food (one out, one lit), and chests got every item. Each world was checked with `testforblock`
  and then opened with the new jars. None of the upgrades stopped at the missing-entries prompt, and every check
  passed:

  | World (old jars) | Opened with | Checks |
  |---|---|---|
  | Core 1.5.0 + V&P 2.8.0 + UA 1.3.0 | Core 1.5.1 + V&P 2.8.1 + UA 1.3.1 | 61/61 |
  | Core 1.5.0 + V&P 2.8.0 (V&P's kept sea pickle) | Core 1.5.1 + V&P 2.8.1 | 61/61 |
  | Core 1.5.0 + UA 1.3.0 | Core 1.5.1 + UA 1.3.1 | 58/58 |
  | Core 1.5.0 + Buzzy Bees 1.2.0 (campfires) | Core 1.5.1 + Buzzy Bees 1.2.1 + **V&P 2.8.1 added** | 3/3 |
  | the same | Core 1.5.1 + Buzzy Bees 1.2.1 | 3/3 |
  | Core 1.5.0 alone, supplied copies (`supplied_blocks.txt`) | Core 1.5.1 | 56/56 |

  The first try stopped at the prompt over the sound event `villagerbackport:item.axe.strip`; that led to
  `missingSounds`.

  The upgraded first world was then opened with Core 1.5.1 beside V&P 2.8.0 and UA 1.3.0, and again with the new
  jars. Core stepped aside, as its `Backport check:` lines said. Every block, metadata value and item came back under
  the older names and then under Core's again: 59/61. The 2 misses are the food on the two campfires. V&P 2.8.0 does
  not know the `backportcore:campfire` tile entity id, so going back to an older V&P empties the campfires while
  keeping them and their lit state. Buzzy Bees through 1.2.0 already documented the same loss for its reverse case.
## Wood sets (1.6.0)

Shared code, not shared blocks. Game Drops' poplar, Trails & Tales' cherry and bamboo and Tricky Trials' pale oak were
built by three copies of one `WoodSet` class. Since Core 1.6.0 they are built by Core's `wood.WoodSet` builder, one
call per wood, and the blocks stay the owner's: same names, states, metadata, sign tile ids and recipes. Each wood
belongs to one backport, so there is no duplicate to move into `backportcore:` names. See API.md, "Wood sets".

## Supplied tile blocks (1.6.0)

Not shared blocks either: Core's supplied copies (`supply/`) of blocks with a tile entity and of the soul and copper
torches, registered only when no installed backport has the block and a structure names it, as every supplied copy.
They follow this page's save rules:

- **Names stay.** Each is `backportcore:<today's name>` and stays registered once used (`supplied_blocks.txt`).
- **Same states and metadata as the owner's block**, block by block (V&P's barrel, bell, lectern, smoker, blast
  furnace and signs; Buzzy Bees' hives; Nether Update's soul torch, crimson and warped signs and soul campfire; Wild
  Update's mangrove signs; Trails & Tales' pot, suspicious blocks, chiseled bookshelf, hanging signs and cherry and
  bamboo signs; Tricky Trials' copper chests, shelves, copper torch and pale oak signs; Game Drops' poplar signs), so
  `SuppliedBlocks.missingBlocks` renames them both ways without a conversion. Properties those blocks keep in the tile
  (a hive's honey, a hanging sign's `attached`, the bookshelf's slots) are kept in the tile the same way.
- **Tiles follow.** Each owner's tile id has one Core class (`backportcore:supplied/<owner>/<id>`), registered in
  every game, reading and writing the owner's keys. 1.12.2 has no missing-mapping event for tiles, so patch P97 renames
  the saved id as the chunk loads (`supply/tile/TileIds`): the owner's id becomes Core's while the owner's tile is not
  registered, and Core's becomes the owner's while the owner has every block of that tile. This replaces the
  subclass-per-old-id way the campfire uses (`CampfireContent.Legacy*`), which only goes one way.
- **Sounds** the tiles play are Core's own events (`supplied/events.txt`), registered in every game, since worlds save
  sound ids.

The soul campfire copy is Core's shared campfire (`shared/campfire`) with Nether Update's tile id and soul look.

Tested (2026-12-01) on a dedicated server, rig `G:/VBPTest/suppliedtiles` (`phase.sh`, `gen_cmds.py`): 23 of these
blocks with their data (a barrel's items, both sides of a spruce sign, the other woods' signs, a hanging sign's
`Attached`, a pot's sherds and item, suspicious sand's item, a lectern's book, a hive's bees and honey, the bookshelf's
and shelf's items, a copper chest's, smoker's, blast furnace's and soul campfire's contents, the torches). Core alone,
then all nine family backports added, then removed, then added again: 23/23 in each phase, no tile dropped. Each phase
changes a block in every chunk of the row, so the chunks are saved by that game's own tiles. A Core pot's
`minecraft:` sherd ids become Trails & Tales' on the way (`TileIds.fix`), as Trails & Tales reads only its own.

## Not done here

- **The other duplicate groups.** These are the "unchanged" rows above. Each owner is a single mod with real
  behavior, and copies give way to it, so there is no duplicate in a game. The remaining problem is that removing an
  owner from a world renames its blocks, and only some copiers rename them back. Moving those groups into Core would
  also move oxidation, the vibration system (already partly in Core: `gameevent/`), amethyst growth and the smithing
  screen. That is a separate decision per group.
- **Downgrading** to V&P < 2.8.1 or Buzzy Bees < 1.2.1 after a world was saved with Core's campfire keeps the
  campfires but not their food (above). A redirecting tile entity could fix it if that case matters.
- **Supplied recipes** (merged into release-1128 from `claude/supplied-recipes`) are only for copies Core registers, so
  none apply to the shared names. Their ingredient lookup now finds Core's shared blocks (`SuppliedRecipes.stack`).
