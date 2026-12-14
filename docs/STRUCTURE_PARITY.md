# Data pack structures: 26.4's order and Core's

How Minecraft 26.4 takes a jigsaw structure from its set to a finished chunk, what Backport Core does at each point, and
what changed in 1.9.0. Read from 26.4's code and data (`ChunkGenerator.applyBiomeDecoration`, `StructureStart`,
`JigsawPlacement`, `SinglePoolElement`, `StructureTemplate`), not from memory. It covers structures that data packs add or
override. The family's own structures (villages, ruined portals, trail ruins and the rest) and worlds without packs
generate as before; where a change reaches them it says so.

"C&C worlds" are Caves & Cliffs Backport's 1.18 terrain, which decorates in today's steps. "1.12.2 worlds" are every other
generator: default, superflat, the Nether and the End, and other mods' worlds.

## 26.4's order, start to finish

1. **Structure starts.** For every chunk, each structure set in registry order: the placement says whether the chunk is a
   start (spacing, separation, salt, spread type, frequency and its reduction method, exclusion zone; rings for
   strongholds). One structure is drawn from the set by weight; if its biomes don't allow the spot, the next draw, without
   replacement.
2. **Assembly.** Start height (a height provider, or the empty terrain's height at the piece's center for
   `project_start_to_heightmap`), start pool through the pool aliases, rotation, `start_jigsaw_name`, dimension padding. Then the
   biome check at the start point. Then the pieces: jigsaws by `selection_priority`, pieces by `placement_priority`, to `size` deep,
   inside `max_distance_from_center`, with `use_expansion_hack` where set.
3. **References.** Every chunk within 8 learns which starts reach it.
4. **Biomes.**
5. **Terrain** (26.4 makes noise, surface and carvers one step; 26.3 had three). The noise is bent around the pieces by each structure's
   `terrain_adaptation`. Then the surface rules, the caves and the frozen oceans. **`WORLD_SURFACE_WG` and `OCEAN_FLOOR_WG` are fixed here**: they
   never see a tree, a leaf or a structure.
6. **Decoration**, once the 8 chunks around have their terrain. Eleven steps. **In each step the structures of the step are placed
   first, in registry order, then the features of that step.** Each chunk places only its own 16 x 16 columns of a structure;
   features may reach into the chunks beside.

| # | Step | 26.4's structures in it | Features in it (overworld) |
|---|---|---|---|
| 0 | `raw_generation` | | |
| 1 | `lakes` | | lava lakes |
| 2 | `local_modifications` | | geodes, icebergs, forest rocks |
| 3 | `underground_structures` | buried treasure, mineshafts, trail ruins, trial chambers | dungeons, fossils |
| 4 | `surface_structures` | villages, outposts, camps, temples, mansion, monument, ocean ruins, ruined portals, shipwrecks, stronghold, bastion, end city | wells, blue ice |
| 5 | `strongholds` | none (the stronghold is in step 4) | |
| 6 | `underground_ores` | | ores, disks |
| 7 | `underground_decoration` | ancient city, fortress, nether fossil | infested stone, sculk |
| 8 | `fluid_springs` | | springs |
| 9 | `vegetal_decoration` | | **trees**, plants, moss, kelp |
| 10 | `top_layer_modification` | | **snow and ice** |

   Registry order is the id's path, then its namespace, with 26.4's own structures counted: a structure's number in its step goes into its random
   (`setFeatureSeed(decorationSeed, number, step)`).
7. **Light, spawning, full chunk.** The mobs a structure placed are added when the chunk becomes a full one.

So a house is there before the trees of its chunk: they find a floor instead of ground and don't grow in it, and snow falls on
its roof. Two things still bring leaves near a structure in 26.4 itself: a tree the chunk beside grew first (a `single_pool_element`
piece overwrites it, air included; a `legacy_single_pool_element` leaves it where the piece has air), and a tree the chunk beside
grows later, whose crown can hang in. Which of them happens depends on the order chunks are loaded in, so two vanilla
worlds of one seed differ there too.

## Point by point

Same: matches 26.4. Fixed: was different, matches since 1.9.0. Partly / different: see the note.

### When

| 26.4 | Core before 1.9.0 | Now |
|---|---|---|
| Structures of a step before its features; trees (9) and snow (10) after every usual step | After the whole chunk was decorated, so trees and leaves stood inside and were only cut where a block took their place | **Fixed.** C&C worlds: at the start of each step (`StructureSteps.stamp`). 1.12.2 worlds: after the lakes, before dungeons, ores, trees and plants |
| `step` decides it | Not read | **Fixed** |
| Registry order inside a step | The order files were read in | **Fixed**, 26.4's own structures counted |
| Random per structure and chunk: decoration seed, number, step | Another random | **Fixed** in C&C worlds. 1.12.2 worlds have no decoration seed: a fixed random per start's number, step and chunk |
| Each chunk places its own columns | 1.12.2's populate: columns 8 to 23 | **Fixed** in C&C worlds. 1.12.2 worlds keep the populate's square |
| y from one above the world's floor to its top | Same | Same |
| A chunk is decorated once | Same | Same. Chunks already explored stay as they are. A chunk C&C had decorated but not yet put in the world when the mod was updated gets its structure the old way |
| Structures placed after their own chunk's snow never happen | Snowed on again after building | Same result: in C&C worlds the snow now comes after. In 1.12.2 worlds too, except for `top_layer_modification` structures |

### Starts and assembly

| 26.4 | Core | |
|---|---|---|
| Spacing, separation, salt, spread type, frequency and its four methods, rings, locate offset | The same draws | Same |
| Two packs with the same file: the later pack's counts | The first pack's did, for pools, templates, processors and features | **Fixed** (`DataPacks.open`) |
| Exclusion zones | Between packs' sets and the vanilla sets Core knows | Partly: against a vanilla set the family doesn't move to its modern grid, the zone uses today's grid, not where 1.12.2 built it |
| Weighted draw, without replacement | The same draws | Same |
| Biome check at the start point, with height | In C&C worlds by its 3D biomes; elsewhere by 1.12.2's column biome | Same / partly |
| Start height on the empty terrain (`WORLD_SURFACE_WG`, `OCEAN_FLOOR_WG`) | Computed without loading chunks | Same |
| `size`, `max_distance_from_center` (number or horizontal and vertical), `use_expansion_hack`, `dimension_padding`, `start_jigsaw_name` | Read | Same |
| Pool aliases (direct, random, random group) | Read | Same |
| `placement_priority`, `selection_priority` | Read | Same |
| `corner_constraint` on a pool element (new in 26.4: asks density functions at the piece's corners) | Not read | **Different.** The piece is placed anywhere, and the log says so once. No file of 26.4 and none of the packs tested use it; it needs today's density functions by name |
| Beards: `beard_thin`, `beard_box`, `bury`, `encapsulate` | One kind for a whole set | **Fixed**: each structure's own. C&C worlds only. 1.12.2 worlds have no beards |

### Pieces

| 26.4 | Core before 1.9.0 | Now |
|---|---|---|
| Blocks in order: full, others, those with data; each by y, x, z | The file's order | **Fixed** |
| Processors in order: structure block ignore, jigsaw replacement, the list, the projection's gravity, `legacy`'s air ignore | Gravity apart, before the list | **Fixed** |
| `rule`: tests `always_true`, `block_match`, `blockstate_match`, the random ones, `tag_match` | `tag_match` on the world's block never matched; on the template's only for doors | **Fixed**: every block tag, vanilla's and packs', by today's block names (`doors`, `wool_carpets`, `ancient_city_replaceable`) |
| `rule`: `all_of`, `any_of`, `not`, `height_match` | Never matched | **Fixed** |
| `rule`: `block_entity_modifier` (`append_loot`, `append_static`, `clear`, `passthrough`) | Not read: chests and suspicious sand without loot, and the block's own data lost | **Fixed** |
| `rule`: the random is made from the block's place | Same | Same |
| `capped` | Skipped (suspicious blocks and the like never appeared) | **Fixed**: the same blocks picked, from the world's seed and the piece's place |
| `block_rot` with `rottable_blocks` | Rotted everything | **Fixed**, also for vanilla's own tags |
| `protected_blocks` | One tag only | **Fixed**: any tag |
| `gravity` with its own `heightmap` | Always the surface | **Fixed** |
| `terrain_matching` lies on `WORLD_SURFACE_WG` | On the highest block at that moment: trees, leaves, a house beside, the same piece's own earlier blocks | **Fixed**: the ground from before anything was built or grown. Where that isn't known (`/place structure`, a jigsaw block's Generate), the highest block that is no log, leaf, huge mushroom or plant, taken once before the piece's first block. 26.4's commands use the top of the trees there |
| Older files are brought up to today's names before the processors see them | A rule for `dirt_path` missed a 1.16 file's `grass_path` | **Fixed** |
| `liquid_settings: apply_waterlogging`: a water source stays in a block that can hold it, and flows into such blocks from above or beside | Only the first | **Fixed** |
| `override_liquid_settings` on an element | Not read | **Fixed** |
| `single_pool_element`: its air clears what is there. `legacy_single_pool_element`: it doesn't | Same | Same |
| Structure void leaves the block | Same | Same |
| No shape updates after placing (`knownShape`): fences, stairs and panes stay as in the file | Observers were told | **Fixed**: nobody is told. In C&C worlds a block's own `onBlockAdded` doesn't run either; in 1.12.2 worlds it does, as for every 1.12.2 structure. 1.12.2 works out fences, panes and stair corners when it draws them, so those join up even where the file has them apart |
| Containers get their loot seed while placing | Rolled when first opened | **Fixed**: a fixed seed from the world and the place. Not 26.4's number, so a chest's items differ from vanilla's |
| Mobs get `finalizeSpawn` with reason `STRUCTURE`; entities keep their place in the file, not moved by gravity | Same | Same. They are added when the chunk is populated |
| A `feature_pool_element` places its feature with the structure's random | Core's and the family's features, and packs' own | Partly: some feature types have no counterpart (the log names them) |
| `list_pool_element`, `empty_pool_element` | Same | Same |

### Afterwards

| 26.4 | Core | |
|---|---|---|
| Trees ask what they grow in: none on a floor, none through a roof | Follows from the order | **Fixed** by the order |
| Grass, flowers and snow on the ground beside and on roofs | In C&C worlds by 26.x's own steps 9 and 10, which see the structure | **Fixed** |
| Leaves of trees that were cut decay | 1.12.2's leaves would stay until a neighbor changes: Core takes them away | Same result |
| `spawn_overrides`, `full` and `piece` | For the creature types 1.12.2 has | Partly: axolotls, underground water creatures and misc have no 1.12.2 type |
| Spawners, trial spawners, vaults | By Tricky Trials Backport where it is installed | Same |

### Water and lava

| 26.4 | Core and C&C before 1.9.0 | Now |
|---|---|---|
| `beard_box` hollows the noise around an ancient city; the aquifer puts its pools and lava lakes where it would without the city, and only looks at the bent noise to decide what is solid | The same | Same |
| Nothing holds a pool back where a piece cuts into it. The aquifer's fluids are marked, and tick once when the chunk starts ticking, so they flow into the city | The same (`FluidUpdates`) | Same |
| That tick on a waterlogged block lets its water out, and the block stays | With Core's own waterlogging (no Fluidlogged API) the tick put water in the block's place: waterlogged stairs in a marked pool vanished | **Fixed** (`Waterlogging.flow`) |
| A waterlogged block in a piece keeps its water to itself until something beside it changes, also after its chunk is loaded again | Every waterlogged block with an open side began to flow each time its chunk loaded, so a city's waterlogged sculk sensors leaked | **Fixed**: only the water still to flow when the chunk was saved does |
| `liquid_settings` | See above | Same. Dungeons and Taverns' ancient city sets none, so `apply_waterlogging` |

## What C&C worlds do

`Decorator.decorateNow` calls Core at the top of each of the eleven steps, before the step's features. The structure's blocks go into
the same arrays as the terrain's. A block the terrain knows (stone, dirt, logs) is the same to it, so trees and plants find ground; any other
1.12.2 state, its water and its tile entity's data get a code of their own, kept in `cavesandcliffsbackport_terrain/structure_blocks.dat`
of the world. It only grows, and an entry is on disk before any chunk uses it, because held chunks and the journal hold codes.
`data/backportcore_structure_chunks.dat` lists the chunks built this way, so the populate never builds them again, also after a restart or a crash.

There is room for 49,151 such blocks in a world. If one ever has more, new containers come out empty and blocks with no code are left
out; the log says so. Cubic Chunks worlds build a structure as each cube is populated, as before.

## 1.12.2 worlds

1.12.2 has one populate per chunk: lakes, dungeons, the biome's decorator (ores, trees, plants), animals, snow. Structures of the steps
up to 9 are built right after the lakes, those of step 10 at the end. So ores and dungeons can still cut into an underground
structure, where in 26.4 an underground structure comes before ores as well but after dungeons of earlier chunks; trees,
plants and snow come after, as in 26.4. Nether and End: before anything of the populate.

## With Multi-Core

Chunks may be made and populated on another thread while the server ticks. What this order relies on:

*   No code here asks which thread it is on. The chunk being decorated and its ground heights belong to the thread that does it; what is shared (starts, stamped
    chunks, the order) is in concurrent maps or behind a short lock.
*   No lock is held while a block is read or written, so the server's thread can't wait on a lock that the worldgen thread holds while that
    waits for the server.
*   A structure being decorated looks only at the chunks its generator holds (C&C: two around) and loads none. In a populate it stays in the 2 x 2
    chunks 1.12.2 populates.
*   Mobs and item frames are not spawned from the decoration, only in the populate.

## Checked against a vanilla server

Seed 2026121103, x -1024 to -1, z 256 to 1279 (4,096 chunks), y 0 and up, the same 16 packs (Dungeons and Taverns and its overhauls,
Towns and Towers, Explorify, Hopo's two, Enchantments Encore) on a vanilla 26.3 server and on Forge with all the backports in a
Caves & Cliffs world. Leaves and logs inside the boxes of the packs' structures (472 pieces; a treehouse and a surface
dungeon that stand in a village are left out, since the village is the family's own):

| | Leaves | Logs | Leaves vanilla doesn't have there | Logs vanilla doesn't have there |
|---|---|---|---|---|
| Vanilla 26.3 | 1,645 | 1,059 | | |
| Before | 4,087 | 1,328 | 3,207 | 443 |
| Now | 1,602 | 1,046 | 2 | 0 |

45 of the 56 starts have vanilla's pieces, each in vanilla's place. The other 11:

- 5 stand in lush caves in 26.3 that 26.4 makes ice caves, which the packs' biome lists don't have. Core follows 26.4.
- 6 are the family's own structures (a village, three ruined portals, two ocean ruins), laid out as before.

The same area with Multi-Core gives the same result. Time for the area: 81 s before, 84 s now, 68 s with Multi-Core.
Blocks still missing in these packs' structures are 26.4's wool stairs and slabs, which no backport adds.

### Streets in a jungle

A player saw a jungle village's dirt paths on the treetops. Towns and Towers' jungle village at chunk 139, -138 of the same seed (252 pieces, 213 of them streets):

| | Columns with a path | On or above logs or leaves | At vanilla's height, of those both have |
|---|---|---|---|
| Vanilla 26.3 | 1,869 | 11 | |
| Before | 1,737 | 1,195 | 37 of 620 |
| Now | 2,268 | 11 | 1,863 of 1,863 |

The rule that turns a tenth of the path into grass now picks vanilla's blocks. The 400 more columns were paths under low leaves, see below. Two jungle villages in a 1.12.2 world: 2,479 path columns, none of a street on a tree (10 are in the
pack's own town center, which has them above its leaves, and one hangs over a hollow made after it).

Village & Pillage Backport's streets have their own code, which looks past leaves, plants and wood, and no other backport has a `terrain_matching` piece.

### Paths under trees

In 26.3 a grown tree gives the blocks around it their shape (`TreeFeature.place`, `StructureTemplate.updateShapeAtEdge`). A dirt path right under one of its leaves
or logs then schedules a tick (`PathBlock.updateShape`), which makes it dirt once the chunk is in the world. Leaves that were there before the path, a building and a
huge mushroom do nothing. Core does the same (`TreePaths`): Caves & Cliffs worlds mark the path as the tree grows and turn it after the chunk's decoration; in
1.12.2 worlds the paths are looked at before and after the chunk's trees. The same jungle village, vanilla generated twice:

| | Path blocks | Right under a tree | Path here, dirt in the first vanilla run | Dirt here, path in it |
|---|---|---|---|---|
| Vanilla 26.3 | 1,915 | 21 | | |
| Vanilla 26.3 again | 1,899 | 33 | 275 | 291 |
| Before | not counted | not counted | 416 | not counted |
| Now | 1,914 | 31 | 191 | 192 |

Vanilla doesn't repeat itself here: chunks next to each other grow their trees in any order, and in a jungle that changes which bushes fit.

Village & Pillage Backport's villages do it too, with their own trees and the chunk's.

### An ancient city in the water

A player saw water and lava run into the ancient city of Dungeons and Taverns' Ancient City Overhaul. That city (chunk 362, 387 of the same seed; 190
pieces, x 5678 to 5908, y -55 to -22, z 6071 to 6303) was made again by vanilla 26.3 and by Forge, both left running until the streams stood still.
Fluid blocks inside its pieces:

| | Still water | Flowing water | Still lava | Flowing lava | Separate bodies |
|---|---|---|---|---|---|
| Vanilla 26.3 | 993 | 1,567 | 24 | 124 | 31 |
| The player's world | 1,029 | 1,648 | 24 | 125 | |
| Now | 989 | 1,644 | 24 | 116 | 31 |

**Vanilla floods this city the same way**: the same pools, and the same streams from the same springs (the largest is 976 blocks there, 975 here). The pack builds
much larger rooms than vanilla's city, and they cut through aquifer pools. Core doesn't dry it out, since that would no longer be vanilla's city.
What is left of the difference: gray wool slabs and stairs 1.12.2 doesn't have, and sculk that lies in other spots and stops or lets through a stream.

Other differences in that city:

- About 5% of some wall blocks that vanilla wears away stood there (`ancient_city_replaceable`, above). Fixed.
- Sculk is grown at other spots: Wild Update and C&C use their own random numbers, not 26.4's. One large dripstone column (about 3,800 blocks) stands in a room where
  vanilla has none for that reason: there a patch of sculk had covered the floor it needs. Vanilla grows the same column when the sculk isn't there.

## For other mods' generators

A generator that decorates in steps can do the same: call `StructureSteps.stamp(world, cx, cz, step, target)` for every step from 0
to 10, before the step's features, with a `DecorationRegion.Target` over its chunks.

## The family's own structures

They are not data packs' and keep their place in 1.12.2's order. They read their processors as before, with one difference: the rule
tests listed above now match there too. None of the family's files that reach this code used one that failed before.
