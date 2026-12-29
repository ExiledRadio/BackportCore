![Backport Family](https://media.forgecdn.net/attachments/2272/92/hero-family-v3-png.png)

[![Join the Discord](https://discord.com/api/guilds/1532942417618141204/widget.png?style=banner2)](https://discord.gg/kxQvMDJBTN) [![Source code](https://media.forgecdn.net/attachments/2272/79/source-card-png.png)](https://github.com/ExiledRadio/BackportCore)

[![Update Aquatic (1.13)](https://media.forgecdn.net/attachments/2272/70/gcard-update-aquatic-png.png)](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport) [![Village & Pillage (1.14)](https://media.forgecdn.net/attachments/2272/71/gcard-village-pillage-png.png)](https://www.curseforge.com/minecraft/mc-mods/villager-backport) [![Buzzy Bees (1.15)](https://media.forgecdn.net/attachments/2272/72/gcard-buzzy-bees-png.png)](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport) [![Nether Update (1.16)](https://media.forgecdn.net/attachments/2272/73/gcard-nether-update-png.png)](https://www.curseforge.com/minecraft/mc-mods/nether-backport) [![Caves & Cliffs (1.17-1.18)](https://media.forgecdn.net/attachments/2272/74/gcard-caves-cliffs-png.png)](https://www.curseforge.com/minecraft/mc-mods/caves-cliffs-backport) [![Wild Update (1.19)](https://media.forgecdn.net/attachments/2272/75/gcard-wild-update-png.png)](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport) [![Trails & Tales (1.20)](https://media.forgecdn.net/attachments/2310/246/gcard-trails-tales-png.png)](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport) [![Tricky Trials (1.21)](https://media.forgecdn.net/attachments/2272/77/gcard-tricky-trials-png.png)](https://www.curseforge.com/minecraft/mc-mods/trials-backport) [![Game Drops (26.x)](https://media.forgecdn.net/attachments/2272/78/gcard-game-drops-png.png)](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport)

***

# Backport Core

**Modern data packs and resource packs on 1.12.2, and the library behind every update backport.**

Data packs made for 1.13 to 26.x work in 1.12.2 with Core installed. So do resource packs made for 1.13 to 26.x. Core also runs the update backports, from Update Aquatic (1.13) to Game Drops (26.x), and gives mod authors today's structures, tags, block shapes, attributes and saved data on 1.12.2.

Players: install it when a mod you use needs it, or to use modern data packs and resource packs.

![The title screen panorama turning](https://media.forgecdn.net/attachments/description/1788299/description_24b9f0a6-2e10-4650-8011-6acbc1b5deb6.gif)

> 💬 **[Join the Discord](https://discord.gg/kxQvMDJBTN)** for bug reports, questions and release pings.
>
> 🧩 [Tested mods and known conflicts](https://github.com/ExiledRadio/BackportCore/blob/main/docs/COMPATIBILITY.md): what works with the backports, by version.

***

## Data packs from 1.13 to 26.x

Data packs made for 1.13 to 26.x work in 1.12.2. A pack can bring:

*   **Dimensions, biomes and terrain**, generated as in 26.4 from the same seed. Terrain packs must be for 1.18.2 or newer.
*   **Structures**: new ones, and ones that replace strongholds, villages, outposts and other vanilla structures.
*   **Loot, recipes, enchantments and advancements**, with predicates, item modifiers, damage types, villager trades and dialogs.
*   **Functions and commands** in current Java's syntax.
*   **Custom items** with their own models, worn armor and wings, gliding, and gear for mobs.
*   **Songs, paintings, armor trims, banner patterns and mob variants.** Any item can play a pack's song in a jukebox.

![Tectonic by Apollo (MIT) reshapes terrain in a new 1.12.2 world](https://media.forgecdn.net/attachments/2460/976/dp-overworld-biomes-jpg.jpg)

![The sky dimension from Heaven Dimension by AnDragon (GPL-3.0)](https://media.forgecdn.net/attachments/2460/977/dp-dimension-jpg.jpg)

![An ancient village from Deeper Dark by EMD123 (Apache-2.0), with night vision](https://media.forgecdn.net/attachments/2460/978/dp-structure-jpg.jpg)

### Using them

*   **Data Packs** is a new button on Create New World. Pick packs, set their order, search, or open the pack folder. To add packs, copy the files and press Ctrl+V on the screen. On Cleanroom you can also drop them on the window.
*   For every world, put packs in `config/backportcore/datapacks`. For one world, put them in its `datapacks` folder. Folders, `.zip` and `.jar` all work.
*   World presets from packs show under World Type.
*   `/reload`, `/datapack list`, `enable` and `disable` work. `/datapack report` lists what was read and what wasn't.
*   **Resource packs come by themselves.** When a data pack needs a resource pack for its pictures, models or sounds, the game gets it through Modrinth's API and turns it on (1.9.4). A setting makes it ask first, or turns it off.
*   **Join without Core.** On a server, players need none of its packs, and players without Backport Core can join too, even on unmodded 1.12.2, if no other mod on the server needs the client.
*   Big packs load fast: a server with 23 of them opens its world in a few seconds.

![The Data Packs screen with Tectonic, Deeper Dark, Heaven Dimension and LIMBO selected](https://media.forgecdn.net/attachments/2460/979/dp-data-packs-screen-jpg.jpg)

![Caves & Cliffs' Customize World screen with biomes from Deeper Dark, Heaven Dimension and LIMBO turned on](https://media.forgecdn.net/attachments/2460/980/dp-customize-world-jpg.jpg)

![Bubblellaneous by bbfh (CC-BY-SA-4.0) asks for its resource pack: with the setting on Ask, one click gets it](https://media.forgecdn.net/attachments/2460/981/dp-resource-pack-message-jpg.jpg)

### What they can't do here

*   Blocks, items and mobs that neither 1.12.2 nor your backports have become the nearest one or are left out. Install the backport that adds them.
*   Without Caves & Cliffs Backport, the world stops at y 0 and y 255. With it, at y -64 and 319.
*   Pack structures and pack terrain only appear in new chunks.

***

## The backports

Core is the shared base of the backport family. Each backport adds one Minecraft update to 1.12.2:

| Backport | Brings |
| --- | --- |
| [Update Aquatic](https://www.curseforge.com/minecraft/mc-mods/update-aquatic-backport) | 1.13 |
| [Village & Pillage](https://www.curseforge.com/minecraft/mc-mods/villager-backport) | 1.14 |
| [Buzzy Bees](https://www.curseforge.com/minecraft/mc-mods/buzzy-bees-backport) | 1.15 |
| [Nether Update](https://www.curseforge.com/minecraft/mc-mods/nether-backport) | 1.16 |
| [Caves & Cliffs](https://www.curseforge.com/minecraft/mc-mods/caves-cliffs-backport) | 1.17 and 1.18 |
| [Wild Update](https://www.curseforge.com/minecraft/mc-mods/wild-update-backport) | 1.19 |
| [Trails & Tales](https://www.curseforge.com/minecraft/mc-mods/trails-tales-backport) | 1.20 |
| [Tricky Trials](https://www.curseforge.com/minecraft/mc-mods/trials-backport) | 1.21 |
| [Game Drops](https://www.curseforge.com/minecraft/mc-mods/game-drops-backport) | the 26.x game drops |
| [Dynamic Trees - Backport](https://www.curseforge.com/minecraft/mc-mods/dynamic-trees-backport) | the backports' trees for Dynamic Trees |

What Core does for them:

*   **One copy of each shared block**, so two backports never add the same block twice.
*   **One settings screen** for all of them, with search.
*   **The look follows the newest backport installed**: textures, menus, F3, loading screens and wording.
*   **Biome Weights**: a slider for each backport biome, to make it more common, rarer or turn it off.
*   **Data packs use their content.** A pack's mobs, blocks, paintings, mob variants, villager trades and structures appear once the backport that adds them is installed. Caves & Cliffs gives pack terrain its full height and adds pack biomes to its Customize World screen.
*   **Ender pearl stasis chambers** work, with Tricky Trials or Game Drops and Update Aquatic's bubble columns.
*   **Item frames** can be invisible or fixed, and go on floors and ceilings with Update Aquatic.
*   **Dynamic Trees support**: each spot gets one tree, Dynamic Trees' or the backport's, never both.

![Biome Weights on the settings Family page: Update Aquatic's oceans turned up and down](https://media.forgecdn.net/attachments/2339/78/image-png.png)

***

## Modern sounds

The backports' modern sounds and music are Mojang's own files. From 1.9.1 they aren't in Core's jar.

*   Core downloads them by itself when the game starts, only once. It gets only the sounds your installed backports need. With every backport installed that is about 210 MB, much of it music.
*   They come from Mojang's own server, `resources.download.minecraft.net`. Each file is checked, and they are kept in `backportcore/assets` in the game folder.
*   If your launcher already has a sound, Core uses that copy.
*   Until they are there (no internet, for example), some blocks, mobs and songs are silent or sound as in 1.12.2.
*   Don't want the download? Set Mojang Sounds to Ask or Off in Core's settings.
*   Servers download nothing.

***

## In game

### Resource packs and looks

*   **Resource packs made for 1.13 to 26.x work** (1.8.0): textures, models, sounds, fonts, and OptiFine connected textures.
*   **Screen effects and core shaders** from current packs work (new in 1.9.0). Several effects show at once.
*   **Shaders from 1.13 to 26.4** (1.9.1): Core brings its own versions of the shader files a pack leaves out. Nothing to download. These are resource pack shaders, not OptiFine or Iris shader packs.
*   **Item models** picked by custom model data or item definitions work (new in 1.9.0).
*   **Modern textures**: vanilla's textures follow the newest backport installed. Other mods' ores drawn on netherrack take the netherrack in use. Turn off Modern Textures to keep 1.12.2's look.

![The same view without and with a screen effect from Retro PS1 Shader by MairanGH (CC-BY-SA-4.0)](https://media.forgecdn.net/attachments/2460/982/screen-effect-split-jpg.jpg)

![Netherrack, Netherending Ores' nether ores and quartz with 1.12.2's textures (left) and the modern ones (right)](https://media.forgecdn.net/attachments/2338/794/nether-textures-compare-jpg.jpg)

### World and play

*   **A new light engine** (1.8.0): no more dark spots under large builds or light seams at chunk borders. It takes over from Alfheim, Phosphor and Hesperus, and steps aside for Pulsar Lighting Engine.
*   **Waterlogging, built in** (1.7.0): stairs, slabs, fences, walls, panes, chests, ladders, rails, leaves and the backports' blocks hold water. Fluidlogged API is no longer needed.
*   **Superflat structures** (new in 1.9.0): new superflat worlds get 26.4's structures in the same places for the same seed.
*   **Crawling and a smooth camera** (1.8.0): a Crawl key, and the camera glides when you crouch, swim or crawl.
*   **Torches, buttons and levers** go on glass, glowstone, ice, sea lanterns, beacons and leaves (new in 1.9.0).
*   **Mobs walk through open doors**, and iron golems fight back outside their village (new in 1.9.0).
*   **Today's commands**: `/execute`, `/data`, `/item`, `/loot`, `/bossbar`, `/place`, `/schedule`, `/effect give` and more, beside 1.12.2's forms.
*   **The debug stick**, as in 1.13: `/give @p backportcore:debug_stick`.
*   **Smithing in JEI and HEI** with Trails & Tales Backport: every armor trim on every armor piece, other mods' armor included.
*   **The Farmer's Delight Legacy mods** accept the backports' campfires, berries, honey and woods.

![The world loading screen with its chunk map](https://media.forgecdn.net/attachments/description/1788299/description_96f157fd-e1aa-4adf-9557-379587df89e1.gif)

![The debug stick cycling a carpet's color](https://media.forgecdn.net/attachments/description/1788299/description_d673a835-b268-4b31-8022-ef69c8994820.gif)

***

## For mod authors

**Start with the [25 examples](https://github.com/ExiledRadio/BackportCore/tree/main/docs/examples)**: small packs and a mod that work as they are, to download and change into your own. Most need no code.

Each part has a section in [docs/API.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md), with examples. Depend on Core through CurseMaven and add `required-after:backportcore` to your `@Mod`.

### Worldgen and structures

*   **Data-driven jigsaw structures**: today's `structure_set`, `structure`, `template_pool`, `processor_list`, `.nbt` templates and biome tags. Porting a modern structure mod is copying its `data/` folder into a 1.12.2 jar. Guide: [PORTING_STRUCTURES.md](https://github.com/ExiledRadio/BackportCore/blob/main/docs/PORTING_STRUCTURES.md).
*   **Today's jigsaw block**, with its edit screen.
*   **Modern placement**: structures spread as they do today, fitted to vanilla, superflat, Open Terrain Generator, Biomes O' Plenty, RTG and 1.18-height terrain. `/locate structure` and `/locate biome` take today's ids.
*   **Biome weights** for your biomes, and terrain height lookups for every world generator above.

### Blocks, items and loot

*   **Block shapes made of several boxes**: collision, outline and crosshair like today's `VoxelShape`.

```java
static final Shape DESK = Shapes.or(Shapes.pixels(0, 0, 0, 16, 2, 16), Shapes.pixels(4, 2, 4, 12, 14, 12));
```

*   **Tags**: `data/<ns>/tags/block|item|entity_type|fluid/*.json`, today's format, merged across every jar.
*   **Loot modifiers**: change any loot table or drop, vanilla's or any mod's, from code or JSON.

```java
LootModifiers.register(new ResourceLocation(MOD_ID, "zombie_star"), LootTableList.ENTITIES_ZOMBIE,
        LootModifiers.addItem(new ItemStack(Items.NETHER_STAR), new RandomValueRange(1), 0.05F));
```

*   **Waterlogging** for your blocks, with fill and drain events and the `backportcore:waterloggable` and `backportcore:never_waterloggable` block tags.
*   **Registries** for villager and wandering trader trades and for smithing upgrades.
*   **An API-only jar**, `com.exiledradio:backportcore-api`, to compile against.

### Entities and players

*   **Today's attributes**: scale, step height, gravity, jump strength, safe fall distance, block and entity reach and more, with today's ids.
*   **Data attachments**: saved, synced data on entities, players, tile entities, chunks and worlds, with no capability or packet of your own.

```java
static final AttachmentType<Integer> MANA = Attachments.register(new ResourceLocation("mymod", "mana"),
        AttachmentType.ofInt(100).copyOnDeath().sync(SyncMode.OWNER));
MANA.update(player, m -> m + 1);
```

*   **Swimming and crawling poses**, mob models with keyframe animations, game events and vibrations.

## For modpacks

*   **Data packs for every world** from `config/backportcore/datapacks`, and world presets in `level-type` on servers.
*   **Look Version**: make the whole game look like a newer version, up to 26.4.
*   **CraftTweaker** support for recipes, trades, trims and water colors.
*   **`Backport check` log lines** name the mod behind a crash, count block ids and point out conflicts.

## Why it's safe to depend on

*   Its self-test suite runs over 4,000 checks before each release.
*   Its patches check the code they change first and step aside, with a log line, when another mod changed it.
*   MIT licensed, source on GitHub, in 18 languages.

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

## Requirements

*   Minecraft 1.12.2 with Forge 14.23.5.2847 or newer, or Cleanroom
*   Optional: [Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) 3.3.3 or newer. Waterlogging is built in; with Fluidlogged API installed, it does the waterlogging instead.
*   Install it on the client and the server, beside the backports that use it. A server that only uses Core for data packs lets players join without it.

**Recommended: [JustEnoughIDs](https://www.curseforge.com/minecraft/mc-mods/jeid) or [Roughly Enough IDs](https://www.curseforge.com/minecraft/mc-mods/reid).** Minecraft 1.12.2 has 4096 block ids, and the backports together register a lot of blocks and items. With several backports in a big pack the game can run out of ids and crash at startup ("Invalid id 4096 - maximum id range exceeded"). Either mod raises the limit.

## Install

Drop `Backport-Core-1.9.4.jar` in `mods`. Delete any older version first (`Backport-Core-*.jar`, or the older `BackportCore-*.jar`), or the two copies will crash on startup with a duplicate mod id. The backports' newest versions need Core 1.9.1.

## Troubleshooting: search your log for...

Search `logs/latest.log` or the crash report for `Backport check`, and send us the line instead of the whole log. Each one names the mod and says what to do.

*   `crash comes from`: the mod the crash is in, and whether it's a backport.
*   `block ids used`: how close you are to the 4096 block limit, and which mods use the most.
*   `is held by`: another mod took a vanilla block entity id, such as the spawner's.
*   `vanilla entries replaced by`: a mod replaced vanilla blocks, items or mobs.
*   `Backport check: patch`: a Core patch was skipped because another mod changed the same code.
*   `generation (world type`: which mod generates the overworld, nether and end.
*   `from mods that are not installed`: the world has blocks from mods that are gone.

For a data pack that doesn't do what it should, run `/datapack report` and send us the file it writes. The full list is in the GitHub repository's `docs/TROUBLESHOOTING.md`.

***

Also by me: [Enchantment Recipes](https://www.curseforge.com/minecraft/mc-mods/rlcraft-enchantment-recipes), which lets you craft enchanted books from mod materials, and [Villager Tomes](https://www.curseforge.com/minecraft/mc-mods/rlcraft-villager-tomes), which lets you teach a librarian the books you find. The backports are listed above.

## Credits

**Original content: [Minecraft](https://www.minecraft.net), by [Mojang Studios](https://www.minecraft.net/en-us/about-minecraft).** Every feature this mod adds is from a later version of Minecraft. The textures, models, structures and translations in the mod are Mojang's or based on Mojang's, and remain theirs. The sounds and music are Mojang's too: they aren't in Core's jar, and each player gets them from Mojang's server. The features' names and designs are Mojang's too.

**How this mod differs from the original:** Minecraft's newer versions don't run on 1.12.2. This mod is a Forge mod for Minecraft 1.12.2 that reimplements those features on the older game, matching the newer versions as closely as it can. It is not a copy or port of another mod. Where 1.12.2 can't do something the same way, the description above says so.

Data packs and resource packs belong to their authors. Core reads them; it doesn't include any.

Packs shown in the pictures: Tectonic by Apollo (MIT), Deeper Dark by EMD123 (Apache-2.0), Heaven Dimension by AnDragon (GPL-3.0), LIMBO Dimension Datapack by Reppeti ([CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/)), Bubblellaneous by bbfh ([CC-BY-SA-4.0](https://creativecommons.org/licenses/by-sa/4.0/)) and Retro PS1 Shader by MairanGH (CC-BY-SA-4.0).

This is an unofficial fan project, made under Mojang's [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines). Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

The mod's own code is MIT licensed.

Source: [https://github.com/ExiledRadio/BackportCore](https://github.com/ExiledRadio/BackportCore)

***

☕ [Support the backports on Ko-fi](https://ko-fi.com/exiledradio)
