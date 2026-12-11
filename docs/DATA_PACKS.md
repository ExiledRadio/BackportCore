# Modern data packs

Since Core 1.8.0, data packs made for 1.13 through 26.x load on 1.12.2. A pack does what it does on its own version
wherever 1.12.2 and the installed backports have the content. Setting `dataPacks.enabled` (on by default; takes
effect at the next start). Code: `datapack`, `tag`, `loot`, `recipe`, `advancement`.

## Where packs go

| Folder | Read for | When |
|---|---|---|
| `config/backportcore/datapacks/` | everything below | at startup |
| `config/backportcore/structures/` | the same (its old name) | the same |
| `<world>/datapacks/` | loot tables, advancements, predicates, item modifiers, jigsaw pools and templates, crafting and smelting recipes, tags, dialogs | when the world loads; advancements, recipes and tags again on `/reload` and `/datapack enable/disable` |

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
| Recipes | `recipe(s)/` | Global packs at startup; a world's packs read crafting and smelting only (see below). Crafting, smelting, blasting, smoking, campfire, stonecutting and smithing. A pack's recipe replaces the one of the same id, or 1.12.2's that makes the same item the same way. A loader condition that is always false (`neoforge:false`, `forge:false`) or a recipe that makes nothing removes it. `data/<ns>/backportcore/removed_recipes.json` (`{"recipes": [...]}`) removes recipes by their 1.12.2 id. When two recipes fit one grid, 1.12.2 crafts the first registered; `recipes.modernRecipeOrder` makes it pick by id as today's game does. |
| Advancements | `advancement(s)/` | Replace 1.12.2's or a mod's of the same id. See below. |
| Predicates | `predicate(s)/` | Read by loot tables' `reference` condition. Entity and location tests read as on later versions, 1.20's condition lists too. |
| Item modifiers | `item_modifier(s)/` | Read by loot tables' `reference` function. |
| Jigsaw structures | `worldgen/structure`, `structure_set`, `template_pool`, `processor_list`, `structure(s)/*.nbt` | New structures generate. Packs that change vanilla's structures do not yet. |

Not read yet: functions and commands, enchantments, damage types, trims, banner patterns, paintings, mob variants,
villager trades, dimensions, worldgen features, biomes and terrain.

### A world's own recipes and tags

A world's packs add and replace recipes and tags when the world loads, and again on `/reload` and
`/datapack enable|disable`. Crafting recipes (shaped, shapeless, transmute) go into 1.12.2's recipe registry: a new
id gets a new number, a replacement keeps the number of the recipe it replaces, and a recipe the pack switches off
(`neoforge:false`, makes nothing, `removed_recipes.json`) stays as a recipe that matches nothing. Smelting is read
too. Blasting, smoking, campfire, stonecutting and smithing in a world pack are skipped with a reason in the log: put
those in `config/backportcore/datapacks/`. Everything goes back when the pack is removed or the world closes. World
tags are not given to the Ore Dictionary.

A client with Core 1.9.0 or later gets the world's tags and recipes in one packet (channel `backportcore_packs`) when
it joins and after each reload, puts each recipe at the server's number and rebuilds its recipe book. It forgets them
when it leaves. A client without Core, or with an older Core, still joins: Forge gives it placeholders for recipes it
does not have, crafting results come from the server, and its recipe book leaves the world's recipes out (patch
P155 also keeps out recipes a later reload added, which that client never heard of).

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

## Emulated content

With data packs on, Core adds what 1.17-1.21.6 packs build with, under today's ids
(`ModernPalette` maps `minecraft:marker` and the rest to Core's):

| Today's | Core's | Notes |
|---|---|---|
| `minecraft:marker` | `backportcore:marker` | Never ticks, never sent to clients, no size; keeps `data` (any compound). |
| `minecraft:block_display` | `backportcore:block_display` | `block_state` as today's `{Name, Properties}`. |
| `minecraft:item_display` | `backportcore:item_display` | `item` as today's `{id, count}` or 1.12.2's stack; `item_display` picks the model transform. |
| `minecraft:text_display` | `backportcore:text_display` | `text` (today's components, hex colors to the nearest of the 16), `line_width`, `background`, `text_opacity`, `shadow`, `see_through`, `default_background`, `alignment`. |
| `minecraft:light` | `backportcore:light` | `level` 0-15. Invisible, replaceable, no collision; seen and hit only while holding a light item. Creative right-click with one steps the level. |

Displays read `transformation` (a 16-number row-major list, or translation, left_rotation, scale and
right_rotation with quaternions or angle-axis), `billboard`, `brightness`, `view_range`, `shadow_radius`,
`shadow_strength` and `interpolation_duration` (a new transformation eases in over it). `teleport_duration`,
`glow_color_override` and the culling `width` and `height` are kept but not used.

Dialogs (1.21.6): `dialog/` from global and world packs, `/dialog show <targets> <dialog>` (an id or the dialog
written out) and `/dialog clear <targets>`. Notice, confirmation, multi_action, dialog_list (ids, lists or a
`#tag`) and server_links (1.12.2 has no links, so only its exit button). Bodies: plain messages and items. Inputs:
text (one line), boolean, single_option and number_range. Actions: open_url, run_command (run as the player, as a chat
click does), suggest_command, copy_to_clipboard, show_dialog, custom, and the dynamic ones with `$(key)`; then
`after_action`. Custom actions reach the server (`Dialogs.onCustom`; logged when nothing listens). A client
without Core gets the dialog as chat, its buttons as clickable words.

## Order

| Step | Recipes | Loot tables | Tags |
|---|---|---|---|
| 1 | 1.12.2's and every mod's | 1.12.2's or a mod's file | Core's built-in vanilla tags, mods' tag files |
| 2 | The backports' own | | The Ore Dictionary |
| 3 | Data packs, in load order | Data packs (world above global) | Data packs |
| 4 | CraftTweaker | The backports' additions, then LootTweaker and other mods | CraftTweaker's ore names |

CraftTweaker has the last word on recipes and LootTweaker on loot.
