# Modern data packs

Since Core 1.8.0, data packs made for 1.13 through 26.x load on 1.12.2. A pack does what it does on its own version
wherever 1.12.2 and the installed backports have the content. Setting `dataPacks.enabled` (on by default; takes
effect at the next start). Code: `datapack`, `tag`, `loot`, `recipe`, `advancement`.

## Where packs go

| Folder | Read for | When |
|---|---|---|
| `config/backportcore/datapacks/` | everything below | at startup |
| `config/backportcore/structures/` | the same (its old name) | the same |
| `<world>/datapacks/` | loot tables, advancements, predicates, item modifiers, jigsaw pools and templates | when the world loads; advancements again on `/reload` |

A pack is a folder, a `.zip` or a `.jar`, laid out as on its own version (`pack.mcmeta`, `data/<namespace>/...`). A
zip with one top folder is read from inside it. A world's packs are read only as folders.

`/datapack list`, `/datapack enable <pack>`, `/datapack disable <pack>` and `/datapack report [pack]` work as on later
versions. The report (`backportcore/datapack-report.txt`) lists every file of every pack as read, not read yet (with
the part of the plan that will read it), hidden by a filter, or not data.

## pack.mcmeta

`pack_format`, 1.20.2's `supported_formats` and 1.21.9's `min_format` / `max_format` are read. A pack's files are
read as the lowest version it names writes them: in a 1.20 pack, `minecraft:grass` is short grass and
`minecraft:stone` is not granite. Overlays (1.20.2+) apply for the version of the newest installed backport. A
`filter` hides the files of the packs below it.

## What is read

| Files | Folders | Notes |
|---|---|---|
| Tags | `tags/item(s)`, `tags/block(s)`, `tags/entity_type(s)`, `tags/fluid(s)`, `tags/worldgen/biome`, `tags/worldgen/structure` | Merged as on later versions. Members 1.12.2 lacks are left out; the rest stay. The Ore Dictionary gives tags (`#ore:ingotiron`, `#forge:ingots/iron`, `#c:ingots/iron`), and a pack's `c:`, `forge:` and vanilla item tags give their members back to the ore name they stand for (`tags.packTagsToOreDictionary`). |
| Loot tables | `loot_table(s)/` | Replace 1.12.2's table of the same id (or the id 1.12.2 names differently). It replaces the whole table, as today's game does; `dataPacks.keepFamilyLootAdditions` keeps the backports' additions on top. Block tables give a block's drops. Tables 1.12.2 has no id for load when something names them. |
| Recipes | `recipe(s)/` | Global packs only, at startup. Crafting, smelting, blasting, smoking, campfire, stonecutting and smithing. A pack's recipe replaces the one of the same id, or 1.12.2's that makes the same item the same way. A loader condition that is always false (`neoforge:false`, `forge:false`) or a recipe that makes nothing removes it. `data/<ns>/backportcore/removed_recipes.json` (`{"recipes": [...]}`) removes recipes by their 1.12.2 id. When two recipes fit one grid, 1.12.2 crafts the first registered; `recipes.modernRecipeOrder` makes it pick by id as today's game does. |
| Advancements | `advancement(s)/` | Replace 1.12.2's or a mod's of the same id. See below. |
| Predicates | `predicate(s)/` | Read by loot tables' `reference` condition. Entity and location tests read as on later versions, 1.20's condition lists too. |
| Item modifiers | `item_modifier(s)/` | Read by loot tables' `reference` function. |
| Jigsaw structures | `worldgen/structure`, `structure_set`, `template_pool`, `processor_list`, `structure(s)/*.nbt` | New structures generate, on `random_spread` or `concentric_rings` sets. Since 1.9.0 a pack's jigsaw structure under a vanilla id replaces the vanilla one (see below). |

Not read yet: functions and commands, enchantments, damage types, trims, banner patterns, paintings, mob variants,
villager trades, dimensions, worldgen features, biomes and terrain. A pack's settings for a hardcoded structure type
(a ruined portal's setups, a set that moves shipwrecks) are not read. A world pack's recipes and tags are not read (the
client would need them too).

### Vanilla structure overrides

Since Core 1.9.0 a global pack's `minecraft:jigsaw` structure under a vanilla id (`minecraft:stronghold`,
`minecraft:pillager_outpost`, `minecraft:village_plains`, `minecraft:ancient_city`, ...) replaces the generator that
builds that id today, 1.12.2's own or a backport's, as on later versions. Dungeons and Taverns' overhauls work this way.

- The pack's set places it. Where the pack has no set for it, today's vanilla set does (desert pyramids on 32/8,
  strongholds on rings). The set's other members stay with their old generators and still take their turn in the
  set's draw, so a pack that replaces only fortresses leaves bastions where they were.
- A pack's vanilla set that leaves a member out removes it (an empty `minecraft:woodland_mansions` means no
  mansions).
- `concentric_rings` places strongholds as today's game does, with its biome search. The positions are worked out
  once per world and saved.
- Old chunks keep their old structures: each chunk saves the ids that were replaced when it was made, a replaced id
  starts only in chunks made under the pack, and the old generator keeps starting it in chunks made before.
- `/locate structure`, `/locate Stronghold`, eyes of ender, explorer maps and dolphins find the pack's structure.
- Every id nobody replaces keeps its generator and its seed.
- A pack's structure of a hardcoded type (`minecraft:ruined_portal`, `minecraft:shipwreck` with other settings) does
  not replace anything: the backport's generator keeps building it. A pack that changes only template pools (Improved
  Pillager Outpost) changes nothing until a backport builds that structure from today's pools.
- `structure.blacklist` keeps an id with its old generator. Overrides come from global packs only, at startup.
- Heights and `dimension_padding` are written for today's 384-block world. In 1.12.2's 256 blocks a height below
  y 0 and the padding are scaled to fit (Dungeons and Taverns' stronghold starts at y -15 and becomes y 32), so the
  structure keeps its place in the world's layers. A world that reaches y -64 (Caves & Cliffs) uses them as written.
- Tested with Dungeons and Taverns' ten overworld overhauls, Hopo's mineshafts, ruined portals and underwater ruins,
  and Improved Pillager Outpost.

### Advancements

Each advancement is turned into 1.12.2's form. Items keep their meaning: item tests read ids as the pack's version
names them, with tags, count, durability, nbt, potion and enchantments. Blocks, entities, biomes, structures,
dimensions, potions, effects and recipes are read the same way. A pack's `player` test of where the player is, from
1.16 and 1.20 alike, becomes 1.12.2's location test.

A criterion 1.12.2's own trigger cannot express (a list or tag of biomes, a player test other than location) goes to
Core's trigger, which tests the modern conditions itself: `location`, `tick`, `slept_in_bed`,
`player_interacted_with_entity`, `item_used_on_block`, `any_block_use`, `default_block_use`, `started_riding`,
`fishing_rod_hooked`, `recipe_crafted`, `using_item`, `thrown_item_picked_up_by_player`, `fall_from_height` and
`killed_by_arrow` (its `fired_from_weapon` is false: 1.12.2's arrows do not know their bow). Location and tick are
checked once a second. Triggers of things a backport adds (crossbows, raids, bees, sculk) work once that backport
fires them through Core.

Anything else 1.12.2 cannot test is impossible, never easier: a trigger nobody fires
(`minecraft:kill_mob_near_sculk_catalyst`), a test Core does not know. A missing icon is a barrier. Reward recipes
that are not in the game are left out, and reward functions are not run. The report and `debug.log` name each.

### Loot conditions and functions

Loot tables and predicates also read `location_check` (with offsets), `value_check`, `time_check` (with `period`),
`entity_scores`, `damage_source_properties` (1.13's flags and 1.19.4's damage type tags 1.12.2 can tell) and
`entity_properties` with today's entity predicate (type and tags, location, stepping_on, distance, effects, nbt,
flags, equipment, vehicle, passenger, targeted_entity, team, player and slime type_specific).

Functions whose result 1.12.2 keeps in NBT write it there: `set_attributes`, `set_book_cover`,
`set_written_book_pages`, `set_writable_book_pages`, `set_fireworks`, `set_firework_explosion`, `set_banner_pattern`,
`set_loot_table`, `fill_player_head`, `toggle_tooltips` (the parts 1.12.2 can hide) and `set_random_potion`.
`discard` removes the item. `copy_name`, `copy_nbt`/`copy_custom_data` (NBT paths without filters) and
`copy_components` (name, container, lock, container loot, banner patterns, bees) read the broken block's block
entity or an entity; `set_contents` and `modify_contents` fill a container item. Functions that set components
1.12.2 has no place for, `copy_state`, and `explosion_decay` (1.12.2's explosions already thin out drops) leave the
item as it is.

## Order

| Step | Recipes | Loot tables | Tags |
|---|---|---|---|
| 1 | 1.12.2's and every mod's | 1.12.2's or a mod's file | Core's built-in vanilla tags, mods' tag files |
| 2 | The backports' own | | The Ore Dictionary |
| 3 | Data packs, in load order | Data packs (world above global) | Data packs |
| 4 | CraftTweaker | The backports' additions, then LootTweaker and other mods | CraftTweaker's ore names |

CraftTweaker has the last word on recipes and LootTweaker on loot.
