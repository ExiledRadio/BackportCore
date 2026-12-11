# Modern data packs

Since Core 1.8.0, data packs made for 1.13 through 26.x load on 1.12.2. A pack does what it does on its own version
wherever 1.12.2 and the installed backports have the content. Setting `dataPacks.enabled` (on by default; takes
effect at the next start). Code: `datapack`, `tag`, `loot`, `recipe`, `advancement`, `mcfunction`.

## Where packs go

| Folder | Read for | When |
|---|---|---|
| `config/backportcore/datapacks/` | everything below | at startup |
| `config/backportcore/structures/` | the same (its old name) | the same |
| `<world>/datapacks/` | loot tables, advancements, predicates, item modifiers, functions, jigsaw pools and templates | when the world loads; advancements again on `/reload` |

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
| Functions | `function(s)/*.mcfunction`, `tags/function(s)/` | Run in today's command syntax. See below. |
| Jigsaw structures | `worldgen/structure`, `structure_set`, `template_pool`, `processor_list`, `structure(s)/*.nbt` | New structures generate. Packs that change vanilla's structures do not yet. |

Not read yet: enchantments, damage types, trims, banner patterns, paintings, mob variants,
villager trades, dimensions, worldgen features, biomes and terrain. A world pack's recipes and tags are not read (the
client would need them too).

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
that are not in the game are left out. The report and `debug.log` name each.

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

## Functions

Since Core 1.9.0 (setting `dataPacks.functions`, on by default). A pack's functions run on a command engine with
today's syntax (Brigadier, MIT, inside Core): `#minecraft:load` once after each load or `/reload`, `#minecraft:tick`
at the start of every tick, `/function` (macros, `with block|entity|storage`), `/schedule`, `/return` (`run`,
`fail`), and gamerule `maxCommandChainLength` as the per-tick limit. A function with a line that does not parse is
left out whole, as today; the report and `debug.log` name it.

Chat and command blocks keep 1.12.2's syntax. `/modern <command>` runs one line in today's syntax; `/function` and
`/trigger` in chat take today's forms.

Commands in today's syntax: `execute` (every modifier, condition and `store` target), `data`, `scoreboard`
(today's criteria such as `minecraft.mined:minecraft.stone`), `trigger`, `bossbar` (saved with the world),
`team`, `function`, `schedule`, `return`, `give`, `clear`, `summon`, `kill`, `tp`/`teleport`, `effect`, `enchant`,
`experience`, `gamemode`, `spawnpoint`, `damage`, `ride`, `tag`, `setblock`, `fill`, `clone`, `time`, `weather`,
`playsound`, `stopsound`, `particle`, `forceload`, `item`, `loot`, `place`, `fillbiome`, `say`, `tellraw`, `title`, `msg`, `me`, `teammsg`, `list`, and
Core's `random`, `attribute`, `rotate`, `spectate`, `difficulty`, `setworldspawn`, `defaultgamemode`. Selectors take
every option, `@n` included. Every other command is 1.12.2's own, passed its words as written.

Entity, block entity and item NBT read and write in today's shape (`count`, `components`, JSON `CustomName`, int-array
UUIDs); command storage saves as `data/command_storage_<namespace>.dat`.

Where 1.12.2 differs:
- An objective name over 16 characters gets a short stand-in in 1.12.2's scoreboard (`data/backportcore_objectives.dat`),
  shown by its full name. 1.12.2's own `/scoreboard` sees the stand-in.
- Number formats and score display names are drawn by clients with Core 1.9.0+ (sidebar, tab list, below names);
  other clients show plain numbers. `displayautoupdate` is kept but changes nothing.
- A team name over 16 characters gets a stand-in the same way (`data/backportcore_teams.dat`), with the full name as
  its display name.
- `/place feature` places what a backport registered for the feature, else 1.12.2's own generator where it has one
  (trees, huge mushrooms, desert well, ice spike, monster room, fossil, forest rock). `/place structure` places a pack's
  jigsaw structures. `/fillbiome` sets whole columns: 1.12.2's biomes have no height.
- `minecraft:interaction` is Core's `backportcore:interaction`: clicks and hits are recorded for packs, and an entity's
  `data` is kept on any entity.
- A shown objective's display name is cut to 32 characters.
- Criteria for things 1.12.2 lacks (`minecraft.mined:minecraft.deepslate_coal_ore`) fail to add, as for an unknown block.
- Advancement reward functions run as the player, as today.
- `/time` takes every version's forms. 26.1's: `query time|gametime`, `query <timeline> [repetition]`,
  `set <time marker>`, `pause`, `resume`, `rate`, and each under `of <clock>`. A bare `day` keeps its older meaning
  (`query day` is the day count, `set day` is 1000); `minecraft:day` is 26.1's timeline. 1.12.2 has one clock, the
  world time, which `minecraft:overworld` and `minecraft:the_end` both read. Timelines are 26.1's own (`day`, `moon`,
  `villager_schedule`, `early_game`) plus a pack's `timeline/` files. `pause` is the `doDaylightCycle` rule.
- Today's custom statistics that 1.12.2 never kept are Core statistics of their own. They work as criteria, in the
  statistics file and screen, and in player predicates:
  - `damage_absorbed`, `damage_dealt_absorbed`, `damage_resisted`, `damage_dealt_resisted`, `damage_blocked_by_shield`
    (tenths of a health point, as `damage_taken`);
  - `total_world_time`, `time_since_rest` (0 while asleep and after death);
  - `swim_one_cm` (Core's swimming; 1.12.2's `walk_under_water_one_cm` also counts swimming under water);
  - `strider_one_cm`, `happy_ghast_one_cm`, `nautilus_one_cm` (riding any mod's entity of that name);
  - `interact_with_` anvil, grindstone, smithing table, blast furnace, smoker, lectern, cartography table, loom and
    stonecutter, and `open_barrel`: counted when the block's screen opens (any mod's block of that name);
  - `bell_ring` and `interact_with_campfire` (a right-click with food that cooks), `target_hit` (a projectile a
    player shot hits a `target` block);
  - `raid_trigger` and `raid_win` are accepted but only count when a raid backport calls `ModernStats.award`.

## Order

| Step | Recipes | Loot tables | Tags |
|---|---|---|---|
| 1 | 1.12.2's and every mod's | 1.12.2's or a mod's file | Core's built-in vanilla tags, mods' tag files |
| 2 | The backports' own | | The Ore Dictionary |
| 3 | Data packs, in load order | Data packs (world above global) | Data packs |
| 4 | CraftTweaker | The backports' additions, then LootTweaker and other mods | CraftTweaker's ore names |

CraftTweaker has the last word on recipes and LootTweaker on loot.
