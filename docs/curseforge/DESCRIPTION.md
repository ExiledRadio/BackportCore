![Backport Family](https://media.forgecdn.net/attachments/2272/92/hero-family-v3-png.png)

[![Join the Discord](https://discord.com/api/guilds/1532942417618141204/widget.png?style=banner2)](https://discord.gg/kxQvMDJBTN) [![Source code](https://media.forgecdn.net/attachments/2272/79/source-card-png.png)](https://github.com/ExiledRadio/BackportCore)

[![Update Aquatic (1.13)](https://media.forgecdn.net/attachments/2272/70/gcard-update-aquatic-png.png)](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport) [![Village & Pillage (1.14)](https://media.forgecdn.net/attachments/2272/71/gcard-village-pillage-png.png)](https://www.curseforge.com/minecraft/mc-mods/villager-backport) [![Buzzy Bees (1.15)](https://media.forgecdn.net/attachments/2272/72/gcard-buzzy-bees-png.png)](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport) [![Nether Update (1.16)](https://media.forgecdn.net/attachments/2272/73/gcard-nether-update-png.png)](https://www.curseforge.com/minecraft/mc-mods/nether-backport) [![Caves & Cliffs (1.17-1.18)](https://media.forgecdn.net/attachments/2272/74/gcard-caves-cliffs-png.png)](https://www.curseforge.com/minecraft/mc-mods/caves-cliffs-backport) [![Wild Update (1.19)](https://media.forgecdn.net/attachments/2272/75/gcard-wild-update-png.png)](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport) [![Trails & Tales (1.20)](https://media.forgecdn.net/attachments/2310/246/gcard-trails-tales-png.png)](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport) [![Tricky Trials (1.21)](https://media.forgecdn.net/attachments/2272/77/gcard-tricky-trials-png.png)](https://www.curseforge.com/minecraft/mc-mods/trials-backport) [![Game Drops (26.x)](https://media.forgecdn.net/attachments/2272/78/gcard-game-drops-png.png)](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport)

***

# Backport Core

**Modern Minecraft for 1.12.2 mods.**

Backport Core is a library: today's structures, data files, block shapes, attributes and saved data, on 1.12.2. Things that took a coremod or a week of work on 1.12.2 are one call or one JSON file with Core. It also runs every update backport, from Update Aquatic (1.13) to Game Drops (26.x), so it is tested in big modpacks every day.

Players: install it when a mod you use needs it. What it does in game is below.

![The title screen panorama turning](https://media.forgecdn.net/attachments/description/1788299/description_24b9f0a6-2e10-4650-8011-6acbc1b5deb6.gif)

> 💬 **[Join the Discord](https://discord.gg/kxQvMDJBTN)** for bug reports, questions and release pings.
>
> ☕ [Support the backports on Ko-fi](https://ko-fi.com/exiledradio).
>
> 🧩 [Tested mods and known conflicts](https://github.com/ExiledRadio/BackportCore/blob/main/docs/COMPATIBILITY.md): what works with the backports, by version.

***

## In game

*   **Vanilla's textures and look follow the newest installed backport**: 1.14's Texture Update first, then each later version's retextures, menus, F3 text, loading screens and wording. Other mods' ores drawn on netherrack take the netherrack in use. Prefer 1.12.2's look? Turn off Modern Textures.
*   **Waterlogging, built in** (new in 1.7.0): the backports' blocks and vanilla's stairs, slabs, fences, walls, panes, bars, trapdoors, signs, chests, ladders, rails and leaves hold water, as in 1.13. Fluidlogged API is no longer needed.
*   **A new light engine** (new in 1.8.0): no more dark spots under large builds, unlit light sources from world generation or light seams at chunk borders. It takes over from Alfheim, Phosphor and Hesperus.
*   **Resource packs made for 1.13 to 26.x work** (new in 1.8.0): textures, models, sounds, fonts and OptiFine connected textures are read in 1.12.2's layout.
*   **Today's commands** (new in 1.8.0): `/effect give`, `/xp add`, `/tp ... facing`, `/tag`, `/team`, `/weather` with time units and more, beside 1.12.2's forms.
*   **Simulation Distance and Chunk Updates** in Video Settings at every Look Version.
*   **The debug stick**, as in 1.13: `/give @p backportcore:debug_stick`.
*   **One copy of each shared block**, so the backports never add the same block twice.
*   **Dynamic Trees support**: each spot gets one kind of tree, Dynamic Trees' or the backport's, never both.
*   **Biome Weights** for every backport's biomes: a slider for each biome, on the settings Family page and on Create New World, to make it more common, rarer or turn it off. They apply in every world type, Caves & Cliffs worlds included, and only to newly generated chunks.
*   **Smithing in JEI and HEI**, with Trails & Tales Backport installed: a Smithing page shows every armor trim pattern on every armor piece it fits, other mods' armor included, in every material, with 1.20's armor stand preview. Netherite upgrades get a page each.

![Netherrack, Netherending Ores' nether ores and quartz with 1.12.2's textures (left) and the modern ones (right)](https://media.forgecdn.net/attachments/2338/794/nether-textures-compare-jpg.jpg)

![Biome Weights on the settings Family page: Update Aquatic's oceans turned up and down](https://media.forgecdn.net/attachments/2339/78/image-png.png)

![The world loading screen with its chunk map](https://media.forgecdn.net/attachments/description/1788299/description_96f157fd-e1aa-4adf-9557-379587df89e1.gif)

![The debug stick cycling a carpet's color](https://media.forgecdn.net/attachments/description/1788299/description_d673a835-b268-4b31-8022-ef69c8994820.gif)

***

## For mod authors

Each part has a section in [docs/API.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md), with examples. Depend on Core through CurseMaven and add `required-after:backportcore` to your `@Mod`.

### Worldgen and structures

*   **Data-driven jigsaw structures**: today's `structure_set`, `structure`, `template_pool`, `processor_list`, `.nbt` templates and biome tags generate as they do in 26.x. Porting a modern structure mod is copying its `data/` folder into a 1.12.2 jar. Pack makers can drop the same files in `config/backportcore/structures/`. Guide: [PORTING_STRUCTURES.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/PORTING_STRUCTURES.md).
*   **Today's jigsaw block**, with its edit screen, for building your own pools.
*   **Modern placement**: structures spread the way today's game spreads them, placed chunk by chunk without loading neighbors, and fitted to the surface of vanilla, superflat, Open Terrain Generator, Biomes O' Plenty, RTG and 1.18-height terrain. `/locate structure` and `/locate biome` find them by today's ids.
*   **Biome weights** for your biomes, and terrain height lookups for every world generator above.

### Blocks, items and loot

*   **Block shapes made of several boxes** (new in 1.6.0): collision, outline and crosshair like today's `VoxelShape`. Entities stand on each box and arrows fly through the gaps.

```java
static final Shape DESK = Shapes.or(Shapes.pixels(0, 0, 0, 16, 2, 16), Shapes.pixels(4, 2, 4, 12, 14, 12));
```

*   **Tags** (new in 1.6.0): `data/<ns>/tags/block|item|entity_type|fluid/*.json`, with today's format, merged across every jar.
*   **Loot modifiers** (new in 1.6.0): change any loot table or drop, vanilla's or any mod's, from code or JSON.

```java
LootModifiers.register(new ResourceLocation(MOD_ID, "zombie_star"), LootTableList.ENTITIES_ZOMBIE,
        LootModifiers.addItem(new ItemStack(Items.NETHER_STAR), new RandomValueRange(1), 0.05F));
```

*   **Waterlogging** for your blocks and vanilla's, built in and at every height, y -64 to 319 included (Fluidlogged API's when it is installed). New in 1.7.0: fill and drain events, and the `backportcore:waterloggable` and `backportcore:never_waterloggable` block tags.
*   **An API-only jar** (new in 1.7.0): `com.exiledradio:backportcore-api`, to compile against.
*   **Registries** for villager and wandering trader trades and for smithing table upgrades. Armor trims show on your armor with Trails & Tales Backport.

### Entities and players

*   **Today's attributes** (new in 1.6.0): scale, step height, gravity, jump strength, safe fall distance, burning time, block and entity reach and more, as real 1.12.2 attributes with today's ids. Items, potions and `/attribute` reach them.
*   **Data attachments** (new in 1.6.0): saved, synced data on entities, players, tile entities, chunks and worlds, with no capability or packet of your own.

```java
static final AttachmentType<Integer> MANA = Attachments.register(new ResourceLocation("mymod", "mana"),
        AttachmentType.ofInt(100).copyOnDeath().sync(SyncMode.OWNER));
MANA.update(player, m -> m + 1);
```

*   **Swimming and crawling poses**, mob models with keyframe animations, game events and vibrations.

## For modpacks

*   **Look Version**: make the whole game look and feel like a newer version, up to 26.4: menus, F3, loading screens, logos and wording.
*   **Data files without code**: structures, tags and loot modifiers from `config/backportcore/structures/`.
*   **CraftTweaker** support for recipes, trades and water colors.
*   **One settings screen** for Core and every backport, with search.
*   **`Backport check` log lines** name the mod behind a crash, count block ids and point out conflicts.

## Why it's safe to depend on

*   Its self-test suite runs over 4,000 checks before each release.
*   Its patches check the code they change first and step aside, with a log line, when another mod changed it.
*   MIT licensed, source on GitHub, in 18 languages.

## Which mods need it

*   Every update backport: Update Aquatic, Village & Pillage, Buzzy Bees, Nether Update, Caves & Cliffs, Wild Update, Trails & Tales, Tricky Trials, Game Drops, and Dynamic Trees - Backport
*   Your mod, if you use it

***

## Config

One settings screen for every installed backport, under Mod Options. Each backport has its own page. Features turn on and off with one switch, search finds any setting, and badges show which settings need a restart or only touch new chunks. On a server, operators can change server settings from it.

![The settings screen](https://media.forgecdn.net/attachments/2315/485/core-settings-jpg.jpg)

![Tricky Trials' page in the settings screen](https://media.forgecdn.net/attachments/2319/252/core-settings-tricky-trials-jpg.jpg)

The files in `config/` stay as they were, so existing configs and modpack configs keep working.

***

## Languages

In 18 languages, config screen included: English, Spanish (Spain and Latin America, including Argentina, Uruguay and Venezuela), Brazilian Portuguese, French, German, Russian, Simplified and Traditional Chinese, Japanese, Korean, Italian, Polish, Turkish, Ukrainian and Dutch.

***

## Tested with

Mods tested with the backports, with versions: [COMPATIBILITY.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/COMPATIBILITY.md). Report others in the Discord.

## Requirements

*   Minecraft 1.12.2, Forge 14.23.5.2847 or newer
*   Optional: [Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) 3.3.3 or newer. Waterlogging is built in; with Fluidlogged API installed, it does the waterlogging instead.
*   Install both on the client and the server, beside the backports that use them

**Recommended: [JustEnoughIDs](https://www.curseforge.com/minecraft/mc-mods/jeid) or [Roughly Enough IDs](https://www.curseforge.com/minecraft/mc-mods/reid).** Minecraft 1.12.2 has 4096 block ids, and the backports together register a lot of blocks and items. With several backports in a big pack the game can run out of ids and crash at startup ("Invalid id 4096 - maximum id range exceeded"). Either mod raises the limit.

## Install

Drop `Backport-Core-1.7.0.jar` in `mods` on both sides. Delete any older version first (`Backport-Core-*.jar`, or the older `BackportCore-*.jar`), or the two copies will crash on startup with a duplicate mod id.

## Troubleshooting: search your log for...

Search `logs/latest.log` or the crash report for `Backport check`, and send us the line instead of the whole log. Each one names the mod and says what to do.

*   `crash comes from`: the mod the crash is in, and whether it's a backport.
*   `block ids used`: how close you are to the 4096 block limit, and which mods use the most.
*   `is held by`: another mod took a vanilla block entity id, such as the spawner's.
*   `vanilla entries replaced by`: a mod replaced vanilla blocks, items or mobs.
*   `Backport check: patch`: a Core patch was skipped because another mod changed the same code.
*   `generation (world type`: which mod generates the overworld, nether and end.
*   `from mods that are not installed`: the world has blocks from mods that are gone.

The full list is in the GitHub repository's `docs/TROUBLESHOOTING.md`.

***

Also by me: [Village & Pillage Backport](https://www.curseforge.com/minecraft/mc-mods/villager-backport), all of 1.14 on 1.12.2, [Update Aquatic Backport](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport), all of 1.13 on 1.12.2, [Buzzy Bees Backport](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport), all of 1.15 on 1.12.2, [Nether Update Backport](https://www.curseforge.com/minecraft/mc-mods/nether-backport), all of 1.16 on 1.12.2, [Caves & Cliffs Backport](https://www.curseforge.com/minecraft/mc-mods/caves-cliffs-backport), all of 1.17 and 1.18 on 1.12.2, [Wild Update Backport](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport), all of 1.19 on 1.12.2, [Trails & Tales Backport](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport), all of 1.20 on 1.12.2, [Tricky Trials Backport](https://www.curseforge.com/minecraft/mc-mods/trials-backport), all of 1.21 on 1.12.2, [Game Drops Backport](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport), the 26.x game drops on 1.12.2, [Enchantment Recipes](https://www.curseforge.com/minecraft/mc-mods/rlcraft-enchantment-recipes), which lets you craft enchanted books from mod materials, and [Villager Tomes](https://www.curseforge.com/minecraft/mc-mods/rlcraft-villager-tomes), which lets you teach a librarian the books you find.

## Credits

**Original content: [Minecraft](https://www.minecraft.net), by [Mojang Studios](https://www.minecraft.net/en-us/about-minecraft).** Every feature this mod adds is from a later version of Minecraft. The textures, models, sounds, music and translations are Mojang's, taken from Minecraft's own game files, and remain theirs. The features' names and designs are Mojang's too.

**How this mod differs from the original:** Minecraft's newer versions don't run on 1.12.2. This mod is a Forge mod for Minecraft 1.12.2 that reimplements those features on the older game, matching the newer versions as closely as it can. It is not a copy or port of another mod. Where 1.12.2 can't do something the same way, the description above says so.

This is an unofficial fan project, made under Mojang's [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines). Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

The mod's own code is MIT licensed.

Source: [https://github.com/ExiledRadio/BackportCore](https://github.com/ExiledRadio/BackportCore)
