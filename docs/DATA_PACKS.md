# Modern data packs

**Ready-made packs to start from:** [examples](examples/README.md), each with a zip.

Since Core 1.8.0 (advancements, triggers and predicates complete in 1.9.0), data packs made for 1.13 through 26.x load
on 1.12.2. A pack does what it does on its own version
wherever 1.12.2 and the installed backports have the content. Setting `dataPacks.enabled` (on by default; takes
effect at the next start). Code: `datapack`, `tag`, `loot`, `recipe`, `advancement`, `enchantment`, `mcfunction`.

## Where packs go

| Folder | Read for | When |
|---|---|---|
| `config/backportcore/datapacks/` | everything below | at startup |
| `config/backportcore/structures/` | the same (its old name) | the same |
| `<world>/datapacks/` | everything below (1.9.0) | when the world opens; some of it again on `/reload` (below) |

A pack is a folder, a `.zip` or a `.jar`, laid out as on its own version (`pack.mcmeta`, `data/<namespace>/...`). A
zip with one top folder is read from inside it. A world's zips are unpacked into its `backportcore/unpacked`
folder as it opens (again when one changes), and read from there; the zips stay as they are.

### What `/reload` applies

The same as in 26.4, plus a little more:

| | 26.4 | Core |
|---|---|---|
| Loot tables, predicates, item modifiers, recipes, advancements, functions, tags | `/reload` | `/reload` |
| Structure templates (`structure/*.nbt`) | `/reload` | `/reload` |
| Damage types, trades, trade sets, values of existing enchantments | world reopened | `/reload` |
| New enchantments, songs, paintings, trims, banner patterns, animal variants | world reopened | world reopened |
| Structures, structure sets, template pools, processor lists | world reopened | world reopened |

`/datapack enable` and `/datapack disable` read a world pack's recipes, tags and templates again too.

`/datapack list`, `/datapack enable <pack>`, `/datapack disable <pack>` and `/datapack report [pack]` work as on later
versions. The report (`backportcore/datapack-report.txt`) lists every file of every pack as read, not read,
hidden by a filter, in an overlay for another version, or not data.

### Choosing packs for a new world

Create New World's Data Packs button (1.9.0) lists the global packs, on as the game has them, and whatever is put in the
folder Open Pack Folder opens or dropped on the window, for this world only. Create copies those into `<world>/datapacks/` and saves the choice in
`<world>/backportcore/datapacks.json` (`Enabled`, lowest first, and `Disabled`) before the world first loads, so it holds
for the first chunks. Global packs are named there only when the choice differs from the game's; the world then keeps its
own choice of them whatever the game's is. World packs are always above global ones.

What a pack can do for one world:

| | A world's own pack | A global pack turned off for the world |
|---|---|---|
| Loot, advancements, predicates, modifiers, functions, tags, damage types, trades, dialogs, values of existing enchantments | works | gone |
| Jigsaw structures, sets, pools, processors, templates | works, from the first chunk | gone |
| Recipes of every kind: crafting, smelting, blasting, smoking, campfire, stonecutting, smithing | works | gone, what they replaced is back |
| Forge loot modifiers, Ore Dictionary names from tags | works | gone |
| Paintings, trims, banner patterns, animal variants, jukebox songs | works | gone |
| New enchantments | works | stays registered, does nothing |
| Newer blocks Core supplies only because a pack's structures use them | works, from the first chunk | stays registered |

### One world's enchantments and blocks

1.12.2's registries are closed once the game has started, so Core opens them as a world opens (`datapack.WorldEntries`)
and adds what its packs need; Forge puts them back when the world closes. Enchantments and blocks keep their numbers in
the world's `level.dat`. `<world>/backportcore/data_enchantments.txt` and `supplied_blocks.txt` list them, so they stay
registered in that world when the pack is gone or data packs are off. `variant_ids.json` keeps the numbers of animal variants.

On a server, players with Core 1.9.0 or later need none of its packs: Core sends the enchantments, blocks, registries,
recipes and tags as they join.

### Players without Core

They can join too: with an unmodded 1.12.2 client, with Forge or Cleanroom and no Core, or with a Core before 1.9.0. Core
fits each packet to what their game knows (`join.ClientViews`, `PacketView`), for that player only:

| On the server | What they see |
|---|---|
| A pack's enchantment | a gray line with its name and level on the item, and the glint. Vanilla's own enchantments on it stay |
| A block or item vanilla lacks | the nearest vanilla one by shape, wood, color and what one can walk through, with the real name on the item |
| Display entities, interaction, mobs vanilla lacks | falling blocks, armor stands, name lines, the nearest mob. A click on one is a click on the real entity; a click on a block, item or text display goes to what is behind it |
| Sounds, particles, effects, paintings | the nearest one, or none |
| A pack's jukebox songs | played by name, so heard with the server's or their own resource pack; the song's name shows over the hotbar |
| Armor trims, pack banner patterns, songs on items | gray lines on the item, not drawn on the armor or banner |
| Names only a newer game has words for | the server's English text |
| Items with a pack's model (`item_model`, `custom_model_data`), `equippable` looks | the item they are made of, with the name and lore; worn all the same. They cannot glide with a pack's `glider` |
| Recipes, advancements | theirs to use; recipe book entries their game lacks are left out |

The server keeps the real thing. A stack that comes back (a click, the creative inventory, an anvil) is the one it was, with its
enchantments. Pick block in creative mode gives the pack's block. Breaking a block takes the time the real block takes. When clicks in a
window stop, the window is sent again, as the client may have guessed wrong where a stand-in goes.

What cannot be done for them, as it happens in their game and never reaches the server:

- Pick block in survival mode does not find a pack's block in the inventory.
- In creative mode, a vanilla block taken from the creative screen into the held slot, while looking at a pack's block that is shown as that
  same vanilla block, becomes the pack's block: both send the same packet.
- A block behind a display can be used through it, and broken in creative mode, but not dug in survival.
- A block too unlike any vanilla one (a bell, a lectern) only looks roughly right, and their game moves them around the shape they see.
- Pack recipes work but are not in their recipe book.

When a mod on the server does need the client (another backport with blocks of its own, say), the player is refused, and the
message lists the mods to install with their versions.

What 1.12.2 cannot do for one world:

- A banner pattern stays in 1.12.2's list in memory until the game closes (Java cannot remove an enum constant). Nothing uses it.
- JEI and HEI read recipes once as you join; a `/reload` may need a rejoin to show there.
- The pictures of a world pack's paintings, trims, patterns and variants, and its songs' sounds, come from a resource pack, as in today's game.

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
| Recipes | `recipe(s)/` | Global packs at startup, a world's when it opens. Crafting, smelting, blasting, smoking, campfire, stonecutting and smithing. A pack's recipe replaces the one of the same id, or 1.12.2's that makes the same item the same way. A loader condition that is always false (`neoforge:false`, `forge:false`) or a recipe that makes nothing removes it. `data/<ns>/backportcore/removed_recipes.json` (`{"recipes": [...]}`) removes recipes by their 1.12.2 id. When two recipes fit one grid, 1.12.2 crafts the first registered; `recipes.modernRecipeOrder` makes it pick by id as today's game does. |
| Advancements | `advancement(s)/` | Replace 1.12.2's or a mod's of the same id. See below. |
| Liquids in blocks | `data/<ns>/backportcore/liquid_blocks/*.json` | Core's own files (1.9.6): which block holds which liquid, in which state, and through which sides. Global packs at startup and on `/reload`. See [WATERLOGGING.md](WATERLOGGING.md). |
| Predicates | `predicate(s)/` | Read by loot tables' `reference` condition. Entity and location tests read as on later versions, 1.20's condition lists too. |
| Item modifiers | `item_modifier(s)/` | Read by loot tables' `reference` function. |
| Functions | `function(s)/*.mcfunction`, `tags/function(s)/` | Run in today's command syntax. See below. |
| Enchantments | `enchantment/`, `tags/enchantment/` | Change 1.12.2's and the backports' enchantments, or add new ones. See below. |
| Jigsaw structures | `worldgen/structure`, `structure_set`, `template_pool`, `processor_list`, `structure(s)/*.nbt` | New structures generate, on `random_spread` or `concentric_rings` sets. Since 1.9.0 a pack's jigsaw structure under a vanilla id replaces the vanilla one (see below), and structures are built in 26.4's order, before the trees ([STRUCTURE_PARITY.md](STRUCTURE_PARITY.md)). |

| Registries | `damage_type`, `trim_pattern`, `trim_material`, `painting_variant`, `wolf_variant`, `frog_variant`, `cat_variant`, `pig_variant`, `cow_variant`, `chicken_variant`, `banner_pattern`, `jukebox_song`, `villager_trade`, `trade_set` | See below. |

| World generation | `dimension/`, `dimension_type/`, `worldgen/biome`, `noise_settings`, `noise`, `density_function`, `material_rule`, `material_condition`, `configured_carver`, `configured_feature`, `placed_feature`, `block_state_provider`, `multi_noise_biome_source_parameter_list`, `world_preset`, `flat_level_generator_preset` | Since 1.9.0. See [World generation](#world-generation). |

In a world no pack generates, a pack's settings for a hardcoded structure type (a ruined portal's setups, a set that
moves shipwrecks) are not read.

### World generation

A pack's dimensions, biomes and terrain generate as in 26.4, from the same seed. Files of 1.18.2 and later are read as they are.

- A new dimension (`data/<ns>/dimension/<name>.json`) is made when the world opens. `/execute in`, `/teleport` and the
  pack's functions reach it. Its number (from 2600) is saved in `<world>/backportcore/worldgen.json`, its chunks in
  `<world>/dimensions/<ns>/<name>/`.
- A pack that changes the overworld, the nether or the end (its dimension file, its noise settings, one of its biomes or
  features) makes all of that dimension as 26.4 does, not only the part it changes. Dimensions no pack changes generate
  as they do without packs.
- Biomes are 26.4's block by block, caves included: 1.12.2's one biome per column is the surface's, and F3, `/locate`, `/fillbiome`,
  colors and mobs go by the block's own.
- Every structure there, 1.12.2's own and the backports' included, stands where 26.4 puts it and is built in its own step,
  before the chunk's ores and trees.
- A dimension type's light, ceiling, scale, fixed time, sky, bed rule, monster light and attributes apply (raids and patrols with
  Villager Backport, respawn anchors, piglins and hoglins with Nether Update Backport), and its timelines change
  them with the time (sun, moon phase, stars, sky, fog, clouds, light, sounds, beds, burning). A type of 1.21.11 or later that doesn't
  name `minecraft:day` has no day, as in 26.4.
- A dimension that has chunks already stays as it was; with `dataPacks.existingWorlds` its new chunks are the pack's. A dimension made by a pack keeps its number and biomes when the
  pack goes away.
- Heights: without Caves & Cliffs Backport a dimension has y 0 to 255, and what the pack puts outside is cut off. With
  it, y -64 to 319.
- A block 1.12.2 and the installed backports lack is replaced by the nearest one.
- How dark the dark is goes by `visual/ambient_light_color`, as in 26.4, which does not look at `ambient_light` for it: a type with
  `ambient_light: 1` and `#0a0a0a` is nearly black under a roof. A type from before 1.21.11 gets the gray of its `ambient_light`.
- A pack's new biomes are biomes of the game: their colors, fog, sounds, music, particles, rain and mobs are the pack's.
- Biomes: 1.12.2 has room for 255 in all, as a chunk has one byte a column. A pack's new biomes get numbers from 256 up, 65,000 in all.
  The chunk keeps them in a tag of its own (`backportcore_biomes`), and the most similar biome of a low number in the byte. `World.getBiome`
  and `Chunk.getBiome` answer the pack's. What reads `Chunk.getBiomeArray` sees the similar one, and so do players without Core, and
  everyone when Core is removed. When a mod writes another biome in the byte, that one counts. Worlds without such biomes save as ever.
  The world's numbers past 255 are kept in `backportcore/biome_numbers.json`, not in `level.dat`: a game without Core can't read a
  `level.dat` that has them, and so the world opens without Core, with the similar biomes. JourneyMap 5, which reads the bytes itself,
  is shown the pack's biome.
- With Roughly Enough IDs or Just Enough IDs, those store the biomes. A world keeps them when you add or remove one of these two
  mods; its blocks too, but for those with numbers past 4095. Just Enough IDs does not work on Cleanroom (its mixins are not
  applied): there the world opens with the similar biomes, and a biome that has a number past 255 keeps it for a game that can use it.
- Features, carvers, biomes and tags that a later version renamed or dropped are found by packs made before it, and mean what they
  meant in the version the pack is for. A feature that can't be read is left out with a line in the log.
- The templates and pools of 26.4's villages and pillager outposts, and 1.12.2's own templates under their later names, are
  there for packs to name.
- World Type on Create New World goes through the world presets of the chosen packs after 1.12.2's types (hold Shift or
  Alt for today's `extended` ones). The superflat presets end with the packs'. On a server, put the preset's id in
  `server.properties`: `level-type=terralith:all_skylands`.
- `dataPacks.worldGeneration` turns all of this off.

Not as in 26.4:

- Nothing is placed below y -64 or above y 319 (0 and 255 without Caves & Cliffs Backport), whatever the pack's heights.
- The lowest five layers of a world cut at the bottom are the pack's lowest five, so its bedrock floor is still there.
- Noise settings from before 1.18.2 are refused, as 26.4 refuses them. Biomes and features of 1.16 and 1.17 are read.
- Structures another backport owns (ancient city, trial chambers, trail ruins and so on) need that backport. Core says where
  they start, in every dimension a pack makes.
- `infiniburn`, `fast_lava` apart from `water_evaporates`, and snow golems go by 1.12.2's own rules for the dimension.
  The moon stands opposite the sun.
- A timeline's clock is the world time, whichever clock it names.
- A pack that gives ruined portals other setups (heights, air pockets, moss) has them where 26.4 puts them, built with the game's own setups.
- Where two chunks' trees, plants, ores or sculk meet, the chunk made first wins. 26.4 decorates on several threads, so its own worlds of one
  seed differ there from each other as well.

### Registries

A pack adds entries and changes existing ones. Ids saved in worlds stay as they are: an entity whose variant a pack
defined keeps its id while the pack is away and gets it back when the pack returns. Without a pack every backport
behaves exactly as before.

| Registry | Owner | What a pack does |
|---|---|---|
| Damage types (and `tags/damage_type`) | Core | `exhaustion` on players; the tags 1.12.2 has flags for (`bypasses_armor`, `bypasses_invulnerability`, `bypasses_effects`, `is_fire`, `is_projectile`, `is_explosion`, `witch_resistant_to`) change the damage. Every 1.12.2 damage is named by today's id. Read by `damage_source_properties` too. |
| Trim patterns and materials | Core's smithing | New ones get a template (`template_item`, or the pack's `smithing_trim` recipe) and an ingredient. A 1.21.5+ material without an ingredient loads; items given the `provides_trim_material` component make it. Colors are the description's. Textures come from a resource pack (palettes at `textures/trims/color_palettes/` or 26.x's `textures/palettes/trim/`); a material with no palette texture is drawn in its color. JEI/HEI's Smithing page lists pack materials (below). |
| Paintings (and `tags/painting_variant`) | Tricky Trials | New paintings, 1 to 16 blocks a side; `#placeable` decides which a placed painting can be. 1.12.2's 26 stay its own. |
| Wolf, frog, cat, pig, cow and chicken variants | Trails & Tales, Wild Update, Village & Pillage, Tricky Trials | Spawn conditions (biome, structure, moon brightness) and priority as today; textures as each version names them. Pig, cow and chicken models are `normal`, `cold`, `warm`. |
| Banner patterns (and `tags/banner_pattern`) | 1.12.2's banners | New patterns get a texture (`asset_id`, from a resource pack) and work in loot (`set_banner_pattern`), commands and NBT. Village & Pillage's loom offers them as the `no_item_required` and `pattern_item/...` tags say, a pattern item with several designs included. |
| Jukebox songs | Core | A song of its own: its sound, length, comparator output and description. Any item with `jukebox_playable` plays it. See below. |
| Villager trades and trade sets (and `tags/villager_trade`) | Core, Village & Pillage | 26.1's files. Adding to a set's tag adds trades; changing a set, removing a trade or changing one of 26.1's makes the pool the data's (trades other mods add through Core stay). `amount` sets how many a level or a wanderer pool draws. `merchant_predicate` reads the villager's biome type. |

Paintings, trims, banner patterns, mob variants and songs are read from global packs at startup and from a world's packs
when it opens; a server sends its own to players (1.9.0). Damage types and trades are server-only and read again on `/reload`.

#### Songs

`/give @s stick[jukebox_playable="my:song"]`, a loot table or a recipe makes an item that plays a song. It goes into a
jukebox like a disc, by hand or by hopper, and comes out as it went in. The tooltip shows the song's description, and "Now
Playing" does too. The comparator gives the song's `comparator_output`. The song ends after `length_in_seconds`: the
notes and the redstone signal stop, and a hopper below takes the item. Players who come near later see the item in the
jukebox but hear nothing until it is played again, as in today's game. The sound comes from the resource pack's
`sounds.json`; it plays as a stream and several jukeboxes play at once.

### Screen effects and shaders

Resource packs' `post_effect/*.json` (1.21.2 to 26.4) and the shaders they name run on 1.12.2's renderer, and so do
`shaders/post` files (1.13 to 1.21.1, for the game's own effects) and the `shaders/core` files of packs for 1.17 to 26.4.
OptiFine and Iris shader packs are something else and not part of this.

- `/posteffect add` takes any id the player's packs have. All of a player's effects show at once, in the order they were
  added, as in 26.3 and 26.4. `minecraft:end_of_frame` needs no command: a pack that has it always shows it.
- A pack can also replace `creeper`, `spider` and `invert` (what a spectated mob sees), `entity_outline` (glowing) and
  `blur` (behind menus).
- Effects that read the depth (fog, outlines) get the world's.
- Core shaders are used for what the pack changes: blocks, mobs, items, armor, particles, text, the GUI, sky, clouds, the
  lightmap, the block outline, beacon beams, glint and so on. The rest is drawn as ever.
- The shaders' own language (GLSL 1.50 and later) is used where the driver has it; otherwise they are translated to 1.12.2's
  (1.20). A shader the driver refuses is logged once and left out.
- With an OptiFine shader pack on, core shaders are off and effects still show.
- A pack may leave out shader files it expects from its Minecraft version. Core has its own versions of them, written for Core to do the same
  work, for 1.17 to 26.4. For 1.13 to 1.16 they are the ones 1.12.2 has. Nothing is downloaded.
- Some data packs keep their items' pictures in a resource pack of their own; without it those items have missing textures, as in today's
  game. When such a resource pack is not on, Core gets it and turns it on: from `resourcepacks`, from the data pack itself when it has
  `assets/`, or from Modrinth, which is asked by the data pack file's SHA-1 for the resource pack of that version. Each is turned on once:
  if you turn it off again, a chat message with a click offers it instead. On a server, your Server Resource Packs setting for that server
  counts (Enabled gets it, Prompt asks, Disabled does nothing). `textures.downloadResourcePacks` can be `ASK` or `OFF`. Core sees the need in `item_model` components and `assets/`; a pack that only uses `custom_model_data` is not noticed.
- Not drawn: `transparency` (1.12.2 has no Fabulous graphics). Clouds of 1.21.6 and later packs need a driver with GLSL 1.50.
  Clouds of 1.21.2 to 1.21.5 packs fade by the render distance, as those versions drew them.
- F3 lists the effects that show ("Post Effects", off until turned on in Debug Options).

In JEI or HEI, each smithing template's trim page cycles through every trimmable armor piece in every trim material
that some item makes, pack materials included, and the result slot and armor stand show the piece trimmed by what
the other slots hold. A 1.21.5+ material has no ingredient of its own, so its items are the ones the packs' files
give its `provides_trim_material` component: a function line (`execute if items ... blaze_rod run item modify ...`,
as Color Splash writes it, or `give`/`item replace` with `blaze_rod[provides_trim_material=...]`), a recipe's
result or a loot table's `set_components` item. They show carrying the component; looking up the plain item finds
the pages too. A material that no file gives to an item 1.12.2 has (Color Splash's rose gold, made from a jigsaw) is
left out. The pages are looked up when JEI asks, so they hold whatever Core has loaded: `/reload` reads the items
again from functions, recipes and loot tables (world packs too, in single player), while the materials themselves
stay as read when the world opened.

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
- `structure.blacklist` keeps an id with its old generator. Overrides come from global packs and the world's own.
- Heights and `dimension_padding` are written for today's 384-block world. In 1.12.2's 256 blocks a height below
  y 0 and the padding are scaled to fit (Dungeons and Taverns' stronghold starts at y -15 and becomes y 32), so the
  structure keeps its place in the world's layers. A world that reaches y -64 (Caves & Cliffs) uses them as written.
- Tested with Dungeons and Taverns' ten overworld overhauls, Hopo's mineshafts, ruined portals and underwater ruins,
  and Improved Pillager Outpost.

### A world's own recipes and tags

A world's packs add and replace recipes and tags when the world loads, and again on `/reload` and
`/datapack enable|disable`. Crafting recipes (shaped, shapeless, transmute) go into 1.12.2's recipe registry: a new
id gets a new number, a replacement keeps the number of the recipe it replaces, and a recipe the pack switches off
(`neoforge:false`, makes nothing, `removed_recipes.json`) stays as a recipe that matches nothing. Smelting is read
too, and blasting, smoking, campfire, stonecutting and smithing go to the machines' lists (`recipe.MachineRecipes`).
Everything goes back when the pack is removed or the world closes. World tags give their Ore Dictionary names while the
world is open.

A client with Core 1.9.0 or later gets the world's tags and recipes in one packet (channel `backportcore_packs`) when
it joins and after each reload, puts each recipe at the server's number and rebuilds its recipe book. It forgets them
when it leaves. A client without Core, or with an older Core, still joins: Forge gives it placeholders for recipes it
does not have, crafting results come from the server, and its recipe book leaves the world's recipes out (patch
P155 also keeps out recipes a later reload added, which that client never heard of).

### Advancements

Each advancement is turned into 1.12.2's form. Items keep their meaning: item tests read ids as the pack's version
names them, with tags, count, durability, nbt, potion, enchantments, components and sub-predicates (see Item
components). Blocks, entities, biomes, structures,
dimensions, potions, effects and recipes are read the same way. A pack's `player` test of where the player is, from
1.16 and 1.20 alike, becomes 1.12.2's location test.

A criterion 1.12.2's own trigger cannot express (a list or tag of biomes, a player test other than location) goes to
Core's trigger, which tests the modern conditions itself: `location`, `tick`, `slept_in_bed`,
`player_interacted_with_entity`, `item_used_on_block`, `any_block_use`, `default_block_use`, `started_riding`,
`fishing_rod_hooked`, `recipe_crafted`, `using_item`, `thrown_item_picked_up_by_player`, `fall_from_height` and
`player_sheared_equipment`, `killed_by_arrow` (its `fired_from_weapon` is false: 1.12.2's arrows do not know their bow), `lightning_strike`,
`filled_bucket`, `ride_entity_in_lava`, `fall_after_explosion` and `player_generates_container_loot`. Location and
tick are checked once a second. Triggers of things a backport adds (crossbows, raids, bees, sculk, the crafter) work
when that backport is installed: it fires them through Core.

Criteria of 1.12.2's own triggers whose conditions it cannot hold (a `player` test, an entity tag, a 1.20 condition
list) go to Core's trigger too, fired from the same moments: `player_killed_entity`, `entity_killed_player`,
`player_hurt_entity`, `entity_hurt_player`, `inventory_changed`, `consume_item`, `placed_block`, `bred_animals`,
`tame_animal`, `changed_dimension` and `effects_changed` (its `source` is false). Player tests read game mode, level,
advancements and their criteria, recipes, statistics, `looking_at` and the sneak and sprint keys (1.12.2's server is
not told the movement keys). Structure tags read the pack's tag file, a backport's `/locate` tag, or 26.1's own.

Anything else 1.12.2 cannot test is impossible, never easier: a trigger nobody fires
(`minecraft:kill_mob_near_sculk_catalyst`), a test Core does not know. A missing icon is a barrier. Reward recipes
that are not in the game are left out. The report and `debug.log` name each.

### Enchantments

Core ships today's file for each of 1.12.2's enchantments and the family's (`backportcore_data/enchantment/`) and
today's enchantment tags. With no pack nothing changes. A pack's file changes only what it writes differently from
that built-in one: `max_level`, `weight`, `min_cost`, `max_cost`, `supported_items`, `primary_items`, `slots`,
`exclusive_set` and `effects`. `anvil_cost` becomes 1.12.2's rarity (1 common, 2 uncommon, up to 5 rare, above very
rare), which also sets the repair cost; the weight stays the file's. Tags decide the rest once a pack writes them:
`#in_enchanting_table` (otherwise treasure), `#curse`, and the `exclusive_set` tags. Setting
`dataPacks.enchantments`.

A file whose id 1.12.2 has no enchantment for adds one: from a jar or a global pack at startup, from a world's pack while
that world is open (above); the client gets it from the server. Its numeric id is kept in `config/backportcore/data_enchantments.txt`: an enchantment whose pack is
gone stays as a placeholder, so books and tools in a world keep their other enchantments and get it back with the
pack.

Effects run on 1.12.2's events: `damage`, `damage_protection`, `damage_immunity`, `armor_effectiveness`, `knockback`,
`attributes`, `post_attack`, `tick`, `location_changed`, `hit_block`, `projectile_spawned`, `item_damage`,
`block_experience`, `mob_experience` and `repair_with_xp`. Value effects (`add`, `multiply`, `set`,
`remove_binomial`, `all_of`) and level-based values (`linear`, `clamped`, `fraction`, `levels_squared`, `lookup`,
`exponent`) read as today; requirements are loot conditions. Entity effects: `apply_mob_effect`, `damage_entity`,
`ignite`, `explode`, `play_sound`, `spawn_particles`, `summon_entity`, `change_item_damage`, `replace_block`,
`replace_disk`, `apply_impulse`, `apply_exhaustion` and `run_function`, which runs the pack's `.mcfunction` with
1.12.2's commands. Components 1.12.2 has no place for (`crossbow_charge_time`, `trident_spin_attack_strength`,
`equipment_drops`, ...) are named in `debug.log`.

A 1.12.2 or mod enchantment keeps its own code effects; a pack's `damage` and `damage_protection` replace them, and
its other effects run on top. Villagers' enchanted books still pick from every enchantment, not `#tradeable`.

### Loot conditions and functions

Loot tables and predicates also read `location_check` (with offsets), `value_check`, `time_check` (with `period`),
`entity_scores`, `damage_source_properties` (1.13's flags and 1.19.4's damage type tags 1.12.2 can tell) and
`entity_properties` with today's entity predicate (type and tags, location, stepping_on, distance, effects, nbt,
flags, equipment, vehicle, passenger, targeted_entity, team, player and slime type_specific).

Functions whose result 1.12.2 keeps in NBT write it there: `set_attributes`, `set_book_cover`,
`set_written_book_pages`, `set_writable_book_pages`, `set_fireworks`, `set_firework_explosion`, `set_banner_pattern`,
`set_loot_table`, `fill_player_head`, `toggle_tooltips` (the parts 1.12.2 can hide), `set_random_potion` and
`set_components` (see Item components).
`discard` removes the item. `copy_name`, `copy_nbt`/`copy_custom_data` (NBT paths without filters) and
`copy_components` (name, container, lock, container loot, banner patterns, bees) read the broken block's block
entity or an entity; `set_contents` and `modify_contents` fill a container item. `copy_state` and `explosion_decay`
(1.12.2's explosions already thin out drops) leave the item as it is.

### Item components

Item data of every version reads through one codec (`datapack.component.Components`): 1.20.5's components (in
recipe results, `set_components`, advancement icons and item tests) and 1.13-1.20.4's item NBT (`set_nbt`, recipe
`nbt`, icon and test `nbt`). Each component is written where 1.12.2 or a backport already keeps it, so nothing is
saved twice:

| Component | 1.12.2 NBT |
|---|---|
| `custom_name`, `item_name`, `lore` | `display.Name`, `display.LocName` (a lone translation), `display.Lore`; styled text keeps its color codes |
| `enchantments`, `stored_enchantments` | `ench`, `StoredEnchantments` (a book becomes an enchanted book) |
| `damage`, `map_id`, `ominous_bottle_amplifier` | the item's metadata (Tricky Trials' bottle) |
| `unbreakable`, `repair_cost`, `custom_model_data`, `dyed_color` | `Unbreakable`, `RepairCost`, `CustomModelData`, `display.color` |
| `potion_contents`, `suspicious_stew_effects` | `Potion`, `CustomPotionColor`, `CustomPotionEffects` (an arrow becomes a tipped arrow); `Effects` |
| `attribute_modifiers` | `AttributeModifiers` with 1.12.2's attribute names and slots (`hand`, `armor` split) |
| `custom_data` | merged into the item's tag |
| `container`, `container_loot`, `block_entity_data`, `banner_patterns`, `base_color`, `pot_decorations` | `BlockEntityTag` (`Items`, `LootTable`, `Patterns`, `Base`, Trails & Tales' `sherds`) |
| `entity_data`, `painting/variant`, `profile`, `bundle_contents` | `EntityTag` (`variant` for a painting, hung by Tricky Trials), `SkullOwner`, Tricky Trials' `BundleContents` |
| `written_book_content`, `writable_book_content`, `fireworks`, `firework_explosion`, `recipes` | `title`/`author`/`pages`..., `Fireworks`, `Explosion`, `Recipes` |
| `trim`, `instrument` | Core's `Trim` (on a registered pattern and material), Wild Update's `instrument` |
| `provides_trim_material` | `BCComponents`, read by Core's smithing (the material it names, over the item's own) |
| `item_model`, `custom_model_data` with more than a number | `BCComponents`; what the resource pack draws (docs/RESOURCE_PACKS.md) |
| `equippable`, `glider` | `BCComponents`: the slot, right click to swap it on (`swappable`, the sound), its look worn; gliding in the slot it names |
| `can_break`, `can_place_on` | `CanDestroy`, `CanPlaceOn` (block ids and tags) |
| `tooltip_display`, `hide_tooltip`, `hide_additional_tooltip`, `show_in_tooltip: false` | `HideFlags` |

Any other component (`food`, `rarity`, `max_stack_size`, ...) is kept as it is in the item tag's `BCComponents`
compound, so it survives and reads back, but nothing acts on it yet. Every shape since 1.20.5 reads: 1.20.5's
`{levels: ...}` enchantments and JSON-string names, 1.21.5's plain maps and inline text, patches with `!component`.

`equippable` is whole (`worn.Equippables`, P196): `allowed_entities` (ids and tags) counts wherever an item goes on, `equip_on_interact`
puts it on another mob, shears take off what `can_be_sheared`, mobs pick it up by its slot, and armor with `damage_on_hurt` false does
not wear. Any mob has the `body` and `saddle` slots, which are saved, dropped and reached by `/item`, `/summon` and `/data`
(`worn.AnimalGear`); players do not. A dispenser puts on what 26.4's puts on: items whose own kind is armor, or with a
`dispense_behavior` component of `equipment` or `equip`; other items with `equippable` drop out. Files in `dispense_behavior/` and the
other behavior types are not read. The horses' own slots take what names them. Vanilla's saddles and horse armor without
a component are not sheared off.

Item tests read `components` (exact: the item's value equals the test's once both are 1.12.2 NBT; tooltip-only
components such as `rarity` are left out) and 1.20.5's `predicates`: `damage`, `enchantments`,
`stored_enchantments`, `potion_contents`, `custom_data`, `container`, `bundle_contents`, `firework_explosion`,
`fireworks`, `writable_book_content`, `written_book_content`, `attribute_modifiers`, `trim` and `jukebox_playable`.
An unknown one fails the test. `set_name` reads its `target` (`item_name` too), and `set_lore` its list mode.

Mods map a component of their own with `Components.register`.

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
without Core gets the dialog as chat: title, text and, as clickable words, the buttons that open a page or run or suggest a command.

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
