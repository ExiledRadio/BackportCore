# 1.9.7

*   Fixed: the game crashed on startup with Voxtavium.
*   Fixed: with Nether Update, the recipe book showed the crafting table, chest, sticks, wooden and stone tools and others twice.
*   Fixed: the recipe book's search found nothing after joining a world.
*   Fixed: with a modern resource pack, rabbits and bats had garbled or black pieces when killed with Techguns' guns.
*   Fixed: with some resource packs, the potion effects beside the inventory had no right edge.

# 1.9.6

*   **Blocks can hold lava and other mods' liquids.** Turn on Liquids in Blocks: All (Waterlogging, off by default). Buckets and dispensers fill and empty them. Lava in a block glows, hurts, and burns wood away in time.
*   **Liquids can run through blocks.** With Flowing Liquids in Blocks on, water and lava run through fences, bars and slabs, and stand in them at their own level. Off by default, as in current Java.
*   **You choose which blocks hold what.** A small file in a data pack says which block holds which liquid, in which state, and which sides are open. [See the guide](https://github.com/ExiledRadio/BackportCore/blob/main/docs/WATERLOGGING.md) and the [example](https://github.com/ExiledRadio/BackportCore/tree/main/docs/examples/liquids-in-blocks).
*   **Other mods' blocks hold water**: pipes, machines, lamps, slabs and more of 138 mods, from the public lists of Fluidlogged API's community. Turn it off with Other Mods' Blocks.
*   Moving from Fluidlogged API: `/backportcore water import` now also brings its fluids, open sides and blacklist.
*   Fixed: water in other mods' small blocks, such as Better End's crystals, was there but not drawn.
*   Fixed: with Galacticraft installed, the camera did not go down when sneaking or crawling, and could look into the ceiling in a 1.5-block gap.
*   Fixed: with mods that turn gravity, such as Star Miner, walking under a ceiling or on a wall made you crawl.
*   **The horizon looks like today's Minecraft.** The pale band above the land is back (it had turned as blue as the sky), far land gets a light haze, and far clouds fade out softly. New setting: Modern Fog.
*   **Walls join as in current Java.** Cobblestone walls and mods' walls, such as Village & Pillage's, had a gap under a second row and a post in the middle.
*   In the resource pack list, Default has the Programmer Art icon.
*   Fixed: the white, blue, brown and black dyes kept their old look beside the 12 new ones. Signs, banner patterns, the cartography table and more of the backports' items and blocks also follow the newest version you have installed.
*   Structure blocks and `/clone` keep the water in blocks.
*   A block that holds water does not catch fire.
*   Fixed: a dark blue area showed below the horizon where land fades out, most of all with OptiFine.
*   The fog no longer turns dark at night or under trees, as in newer versions.
*   Fixed: rain changed the fog of a boss fight.
*   With Fluidlogged API installed, that mod handles the liquids in blocks, as before.

# 1.9.5

This update is for people who make packs and mods.

*   **25 examples for pack and mod makers.** Small packs you can download, try and change into your own: recipes, items, enchantments, structures, dimensions, loot, menus, music discs and more, and one example mod. Most need no code. [See the examples](https://github.com/ExiledRadio/BackportCore/tree/main/docs/examples).
*   **A clearer start for mod makers.** The [mod guide](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md) covers old and new versions of ForgeGradle, and the code is tidied up and explained, for anyone who wants to read it or help.
*   Fixed: in single player, a data pack's dialog showed as chat. It opens the real menu now, also for the host of an Open to LAN world.
*   Fixed: a data pack's dialog closed after going back and forth between its pages a few times.
*   Fixed: a data pack's own banner patterns were left out of banners made with item components, such as in `/modern give`, recipes and loot, and with `/modern setblock`.
*   Fixed: a data pack's banner patterns could be missing after playing for a while, and their names showed as a raw key in tooltips.
*   `/modern give` can now give a painting of your choice, such as `painting[painting/variant="mypack:sunset"]`.
*   Fixed: on a server, players without Backport Core saw some messages as raw keys.
*   Fixed: today's names for the note block sounds, such as `block.note_block.pling`, play in `/playsound`.
*   Fixed: `/place structure` failed when you stood outside the structure's biomes.
*   Fixed: `/datapack report` said that `removed_recipes.json` and trial spawner files were not read yet.
*   Fixed: the log had a "Couldn't find resource table" warning for every loot table of a data pack.
*   Fixed: `/backporttweaks smithing` left out data packs' smithing recipes.
*   Fixed: in a world hosted from a player's own game (such as Open to LAN), another mod's message to several players could disconnect the friends ("refCnt: 0"). The mods that do this no longer kick anyone.
*   Fixed: with ReplayMod, a replay could not be paused.
*   Fixed: foods and drinks lost the resource pack's look while eaten, with Eating Animation.
*   Fixed: the game could crash with the F3 screen open.
*   **Android launchers:** the modern loading screen now shows on PojavLauncher, MojoLauncher and Fold Craft Launcher too.
*   Fixed: on PojavLauncher and similar, the Mojang screen after loading did not show.
*   Fixed: the music toast was missing for many of the newer tracks, such as Comforting Memories.

# 1.9.4

*   **The game's loading screen now matches the version you play.** With Trails & Tales or Tricky Trials it is the red window with the memory bar and the anvil that today's Forge shows, with your own mods, memory and progress. Older looks get what Forge showed back then. Forge's old bars stay with a 1.12.2 look, or turn it off: Forge Start Screen (Look & Feel page).
*   **Modpacks keep their own loading screen**, such as RLCraft's dragon. The Mojang screen no longer shows after it either.
*   **ProjectE: the backports' items have EMC.** The values are those of today's ProjectE, so netherite, copper, corals, amethyst, pottery sherds, armor trims and the rest can be learned and transmuted.
*   **A data pack's resource pack now downloads by itself.** When a data pack needs one for its pictures, models or sounds, the game gets it from Modrinth and turns it on. If you turn a pack off, it stays off. Setting: Download Resource Packs (Always, Ask or Off). If you had it off, it stays off.
*   Fixed: with Multi-Core Chunks, the game could crash while exploring new land in modpacks such as RLCraft Dregora.
*   Fixed: other mods' dimensions with a light of their own, such as the Erebus, were far too dark with the modern lighting. They have the brightness their mod gives them again.
*   Fixed: Hardcore Darkness had no effect on the light with the modern lighting. Its settings work again, also per dimension.
*   Fixed: swimming and crawling looked wrong with Mo' Bends.
*   Fixed: with Entity Threading, the world could stop for good: mobs froze and no new land loaded. This covers every backport.

# 1.9.3

*   Fixed: Thaumcraft 6's Thaumonomicon showed no icons or lines on its pages.
*   Fixed: JourneyMap 6's right-click menu was an empty black box.
*   Fixed: Looting gave nothing extra for a data pack's mob drops when the drop started at none.
*   The modern sound effects are downloaded first and play as soon as they are in. The music follows, and starts the next time you open the game menu or leave the world.

# 1.9.2

*   **Modern sounds now download by themselves.** The game gets them from Mojang's server when it starts, only once. (About 210 MB with every backport installed.) You no longer have to click a chat message. If you turned the download off, it stays off. Setting: Mojang Sounds (Always, Ask or Off).
*   **With JEI or HEI, the potion effects beside the inventory no longer push JEI's items aside.** While JEI's item list is shown they are drawn as icons only (hover one for its name and time), as JEI does in today's Minecraft.
*   New setting, Status Effects Beside Inventories (Look & Feel page): Auto, Right, Right with icons only, Left (1.12.2's place) or Hidden.
*   **Add data packs by pasting**: copy the files in your file manager and press Ctrl+V on the Data Packs screen. On Cleanroom you can still drop them on the window.
*   The dark title bar is back (Windows only), now as a setting: Dark Title Bar (Look & Feel page). It is off by default.
*   Fixed: modern sounds could not be downloaded on an old Java 8, such as the one that comes with the old Minecraft launcher.
*   Fixed: JourneyMap 6 broke in every world with several backports installed.
*   Fixed: JourneyMap 6 showed blank or garbled faces for horses, villagers and many other mobs.
*   Fixed: the game froze when a sound's file was missing or could not be opened. That sound is now skipped.
*   Fixed: other mods' animals and monsters didn't spawn in data pack worlds, sea creatures above all. They spawn in the data packs' biomes as in the 1.12.2 biome most like them.
*   Fixed: at a render distance of 2 or 3, entering a world took a minute longer than it should: the loading screen waited for chunks that never come.
*   Fixed: data pack trees grew inside Dynamic Trees' trees. Only new chunks change.
*   Fixed: worlds with thousands of advancements under one root could crash while loading (large packs).
*   Fixed: a mod's search for mobs in a huge area could freeze the game.
*   Fixed: the "Saving world" screen could show the wrong pictures as its background.
*   Data packs: tags that optionally name each other work, an edited structure pack is read when you open a world instead of after a restart, and /place structure also finds structures that don't generate by themselves.
*   Fixed: no music played under water, in swamps or in the deep dark while Minecraft's newer sounds were not downloaded. The 1.12.2 music plays there now.
*   With Game Drops, the next song also starts while the game is paused, as in 1.21.6.
*   Animals and other sounds of the world are no longer heard behind the loading screen.

# 1.9.1

*   Higher FPS under water, and near growing kelp.
*   Fixed: far too many salmon, cod and glow squid in data pack worlds (William Wythers' Overhauled Overworld). They were left out of the mob cap.
*   Fixed: a server could crash when a data pack world made snow on ice.
*   Fixed: Immersive Vehicles' sounds stopped working. Core took every sound channel the game has; it now leaves half of them for mods that play their own sounds.
*   Less memory used by worlds with many villages, trial chambers and other jigsaw structures.
*   Fixed: with Multi-Core, new land with waterlogged blocks or data pack biomes could break mod packets.
*   Fixed: a silent exit at launch on some launchers (GravitLauncher), and a crash at launch with Essential.
*   1.12.2 resource packs retexture the backports through other mods' folders, such as Future MC's barrel and smoker.
*   Modern resource packs replace the backports' sounds and music too.
*   **Minecraft's modern sounds are no longer in Core's jar.** A chat message offers to download them from Mojang's server. Nothing is downloaded before you click. Until then, some sounds are silent or play as in 1.12.2. Setting: Mojang Sounds (Ask, Always or Off).
*   **Resource packs' shaders from 1.13 to 26.4 work**, screen effects in the older format too. Core brings its own versions of the shader files such packs leave out, so it no longer downloads a Minecraft version for them. The setting `downloadVanillaShaders` is gone.
*   The window's title bar no longer turns dark with Windows' dark mode on Forge.
*   On Forge, files can no longer be dropped on the Data Packs screen. Use Open Pack Folder instead. Cleanroom still takes dropped files.
*   Security: a hostile server could make the game open a network path from its data pack message. Fixed.
*   Fixed: loot, functions and data pack recipes gave nothing for wood with bark on all sides, such as `oak_wood`.
*   A world saved with 1.9.1 should not be opened with 1.9.0.
*   Fixed: in RLCraft and Dregora packs, new worlds had nothing below y 0 while Phosphor was installed.
*   Fixed: you could be forced to crawl after mining the block at your feet while pressed against a wall.
*   Fixed: with the 1.20 creative menu off, the copper sword was in the Tools tab instead of Combat.
*   Putting armor on in the inventory makes its sound, as in current Java. Only a right click did. Needs a backport of 1.19 or later.
*   **Creative search works as in current Java** with 1.19.3's tabs: results are in the tabs' order instead of by item id, and `#` searches item tags (`#logs`), which the tooltips then show.

# 1.9.0

**Data packs made for 1.13 to 26.x now work in 1.12.2.** Core 1.8.0 read only their structures and tags. A pack can now bring:

*   **Dimensions, biomes and terrain**, generated as in 26.4 from the same seed. Terrain packs must be for 1.18.2 or newer.
*   **Structures**: new ones, and ones that replace strongholds, villages, outposts and other vanilla structures. New chunks only.
*   **Loot, recipes, enchantments, advancements**, predicates, item modifiers, damage types, villager trades and dialogs.
*   **Functions and commands**, in current Java's syntax.
*   **Custom items**: their own models, worn armor and wings, gliding, and gear for mobs.
*   **Songs, paintings, armor trims, banner patterns and mob variants.** Any item can play a pack's song in a jukebox. Paintings, mob variants and villager trades need the backport that adds them.

Pictures, models and sounds come from a resource pack, as in current Java. If a data pack needs one and it isn't on, a chat message says so, and one click gets it and turns it on (packs on Modrinth). Setting: `dataPackResourcePacks` (Ask, Always or Off).

## Using data packs

*   **Data Packs** is a new button on Create New World: pick packs, set their order, search, or open the pack folder. You can drop files on the window (on Forge, only on Windows). Re-Create brings the old world's packs along.
*   For every world, put packs in `config/backportcore/datapacks` and restart the game. For one world, put them in its `datapacks` folder. Folders, `.zip` and `.jar` work. Packs in the old `config/backportcore/structures` folder still load, now with their loot, recipes and the rest.
*   World presets from packs are under World Type, and on servers in `level-type`.
*   A pack that changes the Overworld, the Nether or the End makes all of that dimension as in 26.4. Dimensions that already have chunks stay as they are, unless you turn on `dataPacks.existingWorlds`. `dataPacks.worldGeneration` turns pack terrain off.
*   `/reload` reads what it reads in 26.4. New enchantments, songs, paintings, trims, variants and structures need the world closed and opened again, as in current Java.
*   `/datapack list`, `enable` and `disable` work. `/datapack report` writes a list of what was read and what was not.
*   A pack's loot table replaces the whole table, as in current Java. To keep the backports' own additions on top, turn on Keep Backports' Loot.
*   On a server, players need none of its packs. **Players without Backport Core can join too**, even unmodded 1.12.2, if no other mod on the server needs the client. The other backports do. The message then says which mods to install.
*   Large packs load fast: a server with 23 of them opens its world in a few seconds.

## More than 255 biomes

*   **Data packs can add up to 65,000 biomes**, with no other mod. With Roughly Enough IDs or Just Enough IDs installed, those mods hold the numbers instead.
*   Worlds without such packs are saved as before. Worlds from 1.8.0 or a 1.9.0 test version open unchanged.
*   Players without Backport Core 1.9.0 see the most similar 1.12.2 biome. So does a world opened after Core is removed, and chunks loaded while it was gone keep that biome.
*   Just Enough IDs doesn't work on Cleanroom: there, pack biomes past 255 show as the most similar biome, and come back when Just Enough IDs is removed.
*   JourneyMap 5 shows pack biomes past 255. Other minimaps show the most similar biome.

## What data packs can't do here

*   Blocks, items and mobs that neither 1.12.2 nor your installed backports have become the nearest one or are left out. Structures a backport adds need that backport.
*   Anything below y 0 or above y 255 is cut off. With Caves & Cliffs Backport the limits are y -64 and 319.
*   Players without Backport Core see the nearest vanilla blocks, items and mobs. Pack enchantments, trims and songs show as text on the item.
*   Packs' core shaders are off while an OptiFine shader pack is on.
*   A few newer block and mob details have no place in 1.12.2, such as low and tall wall sides or salmon sizes.

## Resource packs

*   Screen effects and core shaders from packs for current versions work: effects from 1.21.2 to 26.4, core shaders from 1.17 to 26.4. Several effects show at once.
*   When a pack needs one of Minecraft's own shader files, Core downloads that version's client from Mojang once (23 to 43 MB) and keeps only the shaders. Setting: `downloadVanillaShaders` (on).
*   Packs made for 1.10 and older are no longer marked red either: no version is, as Core or the game itself reads them all.
*   Item models picked by custom model data or item definitions work, from 1.14 to 26.4.

## Commands

*   `/bossbar`, `/damage`, `/data`, `/dialog`, `/fillbiome`, `/forceload`, `/item`, `/loot`, `/place`, `/posteffect`, `/return` and `/schedule` are new.
*   `/execute`, `/scoreboard`, `/summon`, `/give`, `/fill` and the rest also take current Java's syntax in chat and command blocks. 1.12.2's syntax is tried first, so old commands keep working.
*   `/fillbiome` changes whole columns, except in dimensions a pack generates.

## Superflat

New superflat worlds only. Older ones keep their rules.

*   The presets have the structures of 26.4, in the same places for the same seed. The default has strongholds, Overworld has outposts, ruined portals, mineshafts and lava lakes, and Water World has shipwrecks and ocean ruins. Newer structures need the backport that adds them.
*   You spawn at 0, 0. Slimes are as common as in current Java.

## Also new

*   **Newer Sounds**: vanilla's sounds as in the versions of your installed backports: volumes, distances, pitches, new recordings, rain and thunder. With no backport installed nothing changes. Resource packs' and other mods' sounds stay as they are. Setting: Newer Sounds, under Look and Feel > Sounds and Music (on).
*   Ender pearl stasis chambers work, as since 1.21.2: pearls keep their owner after a relog, teleport them from other dimensions and keep their chunks loaded. Needs Tricky Trials or Game Drops Backport, and Update Aquatic Backport for the bubble column.
*   Item frames can be invisible or fixed, and two can share a block in a corner. Frames on floors and ceilings need Update Aquatic Backport.
*   Torches, redstone torches, buttons and levers go on the sides of glass, stained glass, glowstone, ice, sea lanterns, beacons and leaves, as in 1.13. Setting: Attach to Full Blocks (on).
*   JEI and HEI show armor trims on every armor piece in every material, and search finds the backports' enchanted books by the mod that adds them.
*   Iron golems fight back outside their village, find the next monster faster and walk out of deep water instead of spinning in it.
*   Mobs walk through open doors. With Tricky Trials Backport, zombies break copper doors on Hard.
*   The Farmer's Delight Legacy mods accept the backports' items: campfires heat the cooking pot and skillet, and sweet berries, honey, fungi and the newer woods work in their recipes.
*   With Pulsar Lighting Engine installed, Core's light engine steps aside and Pulsar lights the world. Before, both ran at once.
*   Less lag while new land generates with data packs or Caves & Cliffs' 1.18 terrain.
*   New setting Today's Recipe Order (off): when two recipes fit the same grid, pick the one current Java picks.

## Fixed

*   Waterlogged blocks showed dry for a moment when placed or broken, and could start leaking when their chunk loaded (worlds without Fluidlogged API).
*   With Fluidlogged API 3.3.3, the game could crash while drawing a chunk that just lost its last waterlogged block.
*   Structures from packs already used with 1.8.0: empty chests, barrels and mob spawners, missing mobs, item frames and paintings facing the wrong way, broken doors, gaps between pieces, and leaves that decayed. Chests nobody has opened yet fill in existing worlds too. The rest is for new chunks only.
*   Core's copies of newer blocks had missing or wrong icons and door names, such as copper chests, decorated pots and saplings. Copies of a feature you switched off are no longer in the creative menu, JEI or recipes, and no longer fill the log with advancement errors.
*   Water in other mods' blocks, such as MrCrayfish's Furniture Mod's sinks, toilets and baths, was gray instead of blue.
*   Leads held by a mob, such as a wandering trader's llamas, were often not drawn.
*   The game sometimes froze when quitting to the title screen.
*   The world loading screen could stay up after loading was done, or close too early and drop you into an unfinished world. In single player you take no damage while it is up.
*   F3 said "Outside of world" below y 0 and above y 255 in Caves & Cliffs worlds.
*   With Star Tech 1.1.1, the game crashed in third person (F5) and the player showed black in the inventory.
*   The campfire's name showed as `tile.backportcore.campfire.name`, and it made no crackling sound.
*   With a resource pack made for 1.13 or later, stripped logs, wood trapdoors, blue ice, sea pickles and the campfire kept their default textures.
*   With the newer menu backgrounds on, the advancement tab's background spilled out of its window.
*   With Wings (Wings Legacy), swimming while its flight was still on held both arms forward.
*   A window title set by another mod, such as Custom Window Title, was replaced by Core's.
*   The dark title bar did not work on Cleanroom 0.7.
*   Fruits Delight Legacy's arrows that fly through leaves stopped at them.
*   **Lit repeaters and comparators** had red squares around their torches with the modern textures. They now look as in 1.21.

# 1.8.0

*   **New light engine**, Core's own and MIT licensed like the rest of Core, on by default (setting: Light Engine, restart). Fixes light left behind under large platforms (MC-117067, MC-117094), light sources from world generation that lit nothing (MC-3329), dark patches around generated structures, and light seams at chunk borders. Stairs and slabs pass light as in 1.14. Works with Caves & Cliffs Backport's extended height. With Alfheim, Phosphor or Hesperus installed, Core's engine takes over from theirs; it steps aside for Cubic Chunks.
*   **Resource packs made for 1.13 to 26.x** now work in 1.12.2 (setting: Modern Resource Packs, on, restart). Core reads their textures, block and item models, sounds, language files, fonts, chests, banners, mobs with later models, GUI sprites, signs and water, and OptiFine's connected and custom textures, with or without OptiFine. Shaders in them are left out.
*   With Celeritas, Backport Core's video options (Cloud Distance, Weather Radius, Texture Filtering, Entity Distance, Simulation Distance and the rest) are on a Backport Core page of Celeritas's Video Settings. Celeritas's own Biome Blend, Leaves, Vignette and Chunk Fade-In Duration stand in for Core's.
*   Smooth water colors: where two biomes' water colors meet (warm and cold oceans, swamps, rivers), the color now fades smoothly across each block instead of changing block by block in square steps, as with Sodium in current Java. On while Biome Blend (Video Settings) is not OFF. Works with OptiFine too; Celeritas keeps its own water drawing.
*   Biome Blend now shows in Video Settings with OptiFine installed (OptiFine 1.12.2 has no Smooth Biomes button), and sets how widely OptiFine averages water, grass and leaf colors too.
*   **Fill Nearby Chunks First** (Rendering, on): with OptiFine, land near you is drawn first while you fly fast, so it no longer shows holes for up to a second. Costs some frames per second while flying.
*   Smooth camera height when crouching (MC-48401), as in 1.14: the camera glides to its new height instead of jumping, also when swimming, crawling or gliding. It works with Core's swimming, crawling and shorter crouch off, so Aqua Acrobatics isn't needed for it. Setting: Smooth Camera Height (on). Off by itself with Aqua Acrobatics or RandomPatches, which have their own.
*   New Crawl key (Controls > Backport Core, unbound by default): toggle or hold to crawl on land. Not added when Aqua Acrobatics is installed, which has its own. Needs Core 1.8.0 on the server too.
*   Clouds fade out with the Darkness effect, as in current Java.
*   After a lag spike of over two seconds, the server skips the ticks it missed, as 1.13 and later do, instead of running them back to back (mobs raced around for a moment after loading new terrain). Works with LLibrary (Ice and Fire) too.
*   Today's command syntax (setting: Modern Command Syntax, on). Every old form keeps working.
    *   `/effect give <targets> <effect> [seconds|infinite] [amplifier] [hideParticles]` and `/effect clear [targets] [effect]`. `infinite` effects never run out and show as ∞ from the 1.19.4 look on; milk still clears them. Effects take `minecraft:` names.
    *   `/experience add|set|query` (and `/xp`) with points or levels.
    *   `/tp` and `/teleport` take `facing <x y z>` and `facing entity <target> [eyes|feet]`.
    *   `/enchant` takes `minecraft:` enchantment names and works on any mob holding an item.
    *   `/clear` takes plain item ids (`/clear @a minecraft:stone`). The old data value and NBT arguments keep working, so a most-to-remove count goes fourth: `/clear @a stone -1 5`.
    *   `/weather clear|rain|thunder [duration]` takes today's time units (`600t`, `30s`, `1d`); without a duration it picks today's random length. A bare number is still seconds.
    *   `/setworldspawn [pos [angle]]` and `/spawnpoint [targets [pos [angle]]]`. The angle is accepted but not kept (1.12.2 can't store it).
    *   `/defaultgamemode` and `/difficulty` suggest today's names and still take the old numbers; `/difficulty` alone tells the current one.
    *   New `/tag <targets> add|remove|list` and `/team` (list, add, remove, empty, join, leave, modify), on the same tags and teams as `/scoreboard`.
*   Effects use current Java's `minecraft:` ids in commands and saves, including the backports' own (such as `minecraft:darkness`). The old names still work, and effects, potions and tipped arrows in existing worlds carry over.
*   Players with no skin (offline) get one of 1.19.3's nine default skins, slim or wide, picked from their UUID as current Java does, so each player looks as they would there. Follows the 1.19.3 or later look (Textures).
*   Added 1.21.5's test block (start, log, fail and accept), test instance block and `/test`, for building and running block-based tests from data packs. Operator only, in Operator Utilities.
*   A dedicated server can use `simulation-distance` from server.properties without a 1.18 or later backport (setting: Simulation Distance > Use on Dedicated Servers, off).
*   In RLCraft Dregora with another world type, such as Caves & Cliffs: the four blight biomes come as large patches, the Brutal Tower and the ruined cities generate and level the ground around them, the void leads to the Underneath, Ice and Fire's gorgon temples and cyclops caves generate, and the biome quests point at the new biomes. The world type can be picked on OTG's create-world screen. Towers and cities never start in ground that was already generated.
*   Neighbor updates from world generation are faster, and the light engine skips chunk sections with nothing that gives light.
*   Netherrack ore repaints keep the resource pack's resolution.
*   Tags read today's ids (the Flattening's names, renamed items and entities), and a `minecraft:` name 1.12.2 lacks falls back to the newest backport's own (cod, honeycomb, sweet berries).
*   CraftTweaker: scripts can now also change armor trims, the loom, copper waxing and Caves & Cliffs' raw ore machine recipes.
*   F3 + F4: Core's game mode switcher now wins over Future MC's instead of both opening.
*   Ice and Fire's sea serpents count kelp and seagrass as water.
*   With a 26.4 backport, chest and hopper minecarts and chest boats drop their contents only with `doEntityDrops` on, as in 26.4. 1.12.2 dropped them anyway when they were broken.
*   Horses, donkeys and mules ignore food they won't eat, as in current Java, instead of getting angry and rearing (untamed) or letting you ride them (tamed). The food is used up only when eaten. With a 1.16 or later backport installed.
*   Fixed: a crash when a mod's command gave no answer or failed while you pressed Tab. It now offers no suggestions.
*   Fixed: a crash (`ConcurrentModificationException` in `tickUpdates`) when a mod's block tick asked for pending block updates during world generation.
*   Fixed: Fancy Block Particles' place animation made light flicker: a placed torch went dark and lit again.
*   Fixed: a crash when opening the inventory or the creative Inventory tab with a mod whose player render handler fails there, such as Star Tech. Core now stops drawing the player in the inventory for that session and logs which mod failed. New setting: Player in Inventory (on), to turn the player there off.
*   Fixed: IndustrialCraft 2's items and blocks showed raw names (such as `ic2.resource.copper_ore`) until F3+T. Core's language reload at startup no longer drops text other mods add by hand.
*   Fixed: No Tree Punching's loose rocks left air holes in the water with Core's built-in waterlogging (Dregora's ocean floors). They now hold a water source, placed by hand or by world generation, as before with Fluidlogged API.
*   Fixed: with Core's built-in waterlogging, structures and trees that world generation builds in water (Dregora's villages in the sea) held water in their stairs, slabs, fences and leaves, which then flooded their rooms. While a chunk generates, only the backports' own blocks and loose rocks keep water now; anything else a generator places into water is dry, and air it places leaves no water behind. Placing blocks by hand into water still waterlogs them.
*   Fixed: with CTM (or Chisel) installed and Fluidlogged API removed, the game would not start (`NoClassDefFoundError: net/minecraft/block/Block`).
*   Fixed: a crash while loading with Block Armor installed (`IconShapes.iconMask`). Another mod's armor model that armor trims can't read is now left without trims instead.
*   Fixed: horses and other wide mobs placed when a chunk generates could spawn inside the blocks beside them and suffocate. They now need room for their whole body, as in current Java.
*   Fixed: Tricky Trials Backport's netherite horse armor was invisible on horses with modern textures on. Core now draws it with current Java's netherite texture.
*   Fixed: seagrass and other blocks that hold water could be left dry (air pockets in the sea) in Caves & Cliffs Backport worlds with other mods' ores, such as Mekanism, Thermal Foundation or Immersive Engineering. Core's water check now runs after Caves & Cliffs moves the ore to its new height.
*   Fixed: the game crashed at startup on Cleanroom with Bloodmoon installed (`VerifyError: Bad local variable type` in `EntityRenderer`). Bloodmoon's red night tint works there now.
*   For mod authors: a structure spacing engine that places other mods' structures on today's spread grids (used by the Structure Spacing mod), feature gates, structure processors read `protected_blocks`, and a plateau kind of terrain adaptation. See docs/API.md on GitHub.

# 1.7.0

*   **Waterlogging is now built into Backport Core, replacing Fluidlogged API.** Packs no longer need Fluidlogged API: Core keeps water in the backports' blocks and in vanilla's stairs, slabs, fences, walls, panes, bars, trapdoors, signs, chests, ender chests, ladders, rails and leaves, at every height (y -64 to 319 with Caves & Cliffs Backport). Buckets, dispensers, pistons, sponges, glass bottles and lily pads work with it. Setting: Built-in Waterlogging (on). It is a server setting; clients follow the server.
*   Keeping Fluidlogged API is fine: when it is installed it does the waterlogging and Core's own stays off. Both save water the same way, so a world keeps its water when you add or remove Fluidlogged API.
*   Removing Fluidlogged API from a pack: `/backportcore water import` moves its whitelist (config/fluidlogged_api/whitelist.jsonc) to Core's waterloggable tag and lists anything it can't move.
*   Waterlogging fixes:
    *   Waterlogged leaves show their water (fancy graphics, and as water under shader packs), for every mod's leaves. With Fluidlogged API, leaves keep their water.
    *   Trapdoors hold water as current Java: closed, water can't pass the plate; open, it can't pass the side the trapdoor lies against. Opening a trapdoor lets its water flow out, closing it dries the water it fed, and an empty bucket takes a waterlogged trapdoor's water.
    *   Buckets and dispensers leave kelp and seagrass their water. A dispensed water bucket empties into a block that already holds water, as current Java.
    *   Water no longer draws over pistons, stairs and slabs next to it. Pistons destroy water and lava silently, as current Java.
    *   Sky light reaches under sea-floor overhangs, sea pickles light their surroundings under water, and waterlogged blocks dim light under Phosphor and Alfheim too.
    *   Surface seagrass no longer looks see-through until the chunk reloads.
*   Blocks drawn on the other netherrack now match the one you see. With the modern textures on, other mods' blocks drawn on the old netherrack (nether ores, Biomes O' Plenty's overgrown and mycelial netherrack) show the modern netherrack. With the old netherrack (modern textures off, or a Programmer Art style resource pack), the backports' crimson and warped nylium and nether gold ore show the old one. A resource pack you pick decides which, and still wins for any texture it has.
*   Simulation Distance and Chunk Updates are in Video Settings at every Look Version, not only 1.18 and later.
*   Block, item and entity ids stay the same from one start to the next. Each start used to register the backports' blocks, items, entities, potions and sounds in a new order, so every new world got different numeric ids for them.
*   With a 1.13 or later look, the brown and red mushroom blocks, the mushroom stem, farmland and the dirt path are in the creative menu and search (Decorations; Natural Blocks with 1.19.3's tabs), as in current Java. The mushroom blocks have their modern names and textures and are no longer furnace fuel. With a 1.19.3 or later look, the tabs also list firework rockets at flight 1 to 3.
*   Donkeys and mules keep 1.12.2's model when a resource pack supplies their texture.
*   The game mode switcher's adventure icon is 1.14's empty map with its red X.
*   Fixed: lines along block edges (a gray grid on snow, colored dots on grass), and with Anisotropic Filtering on, lines of neighboring textures on distant blocks.
*   Texture Filtering takes effect when you close Video Settings, as Mipmap Levels does.
*   Fixed: sleeping in a bed with a block above sank you into it.
*   Fixed: with Item My Hold - Reforged, lanterns, soul lanterns, chains and plants were held as flat icons; they are held as blocks again. Wool slabs and stairs of every color are held as the slab or stair of that color, the straw bed as the whole bed (not half), and a tropical fish is held as a tropical fish, not a pufferfish.
*   Fixed: the goat spawn egg uses its modern texture again and sits after the fox egg in the Spawn Eggs tab.
*   Fixed: lectern and book page sounds were missing their files.
*   Fixed: the deepslate Core supplies (without Caves & Cliffs Backport) lay on its side when placed with `/fill` or `/setblock` without a data value, or by a structure that gives no axis. It now stands upright, as vanilla's.
*   Fixed: the sea pickle showed its internal name instead of "Sea Pickle".
*   Sound effects several backports shipped twice now come once from Core, which makes the backport jars smaller.
*   Built-in waterlogging stays off with Update Aquatic Backport older than 1.5.0. Update both together.
*   For mod authors: an API-only jar (`com.exiledradio:backportcore-api`, compile only), cancellable fill and drain events for buckets, dispensers and sponges (`WaterloggingEvent`), block tags `backportcore:waterloggable` and `backportcore:never_waterloggable`, and modern structure files' `waterlogged=true` keeps water without Fluidlogged API. COMPATIBILITY.md now covers Nether API and NetherEx.

# 1.6.2

*   Fixed: with Tricky Trials Backport and Fluidlogged API installed, doors, signs, ladders and sugar cane placed in or beside water broke at once. They stay dry and stay put, as in current Java.

# 1.6.1

*   **Swimming, crawling and the 1.14 crouch without a backport**, on by default. Sprint with your head under water to swim; with no room to stand you crawl; crouching makes you 1.5 blocks tall. New settings Swimming, Crawling and Short Crouch, in the Movement category. With Update Aquatic Backport or Village & Pillage Backport installed, their own settings decide, as before.
*   On a server, players need Backport Core 1.6.1 or later on their own game to swim, crawl or crouch by Core's settings. Players with an older Core keep 1.12.2's moves there.

# 1.6.0

*   **Biome Weights**: one list for every backport's biomes, at the bottom of the settings screen's Family page under Overworld and Nether headings and from a Biome Weights button on Create New World's More World Options, or `biomes.weights` in `config/backportcore.cfg` (`trailsandtalesbackport:cherry_grove=2`). 1 is the default, 2 doubles a biome, and 0 (shown as Off) turns it off. Only new chunks change. On a server, operators set it from the Family page. Each backport's old `biomes.weights` values are copied over on first start.
*   **Goats moved to Backport Core** from Caves & Cliffs and Wild Update. Goats and goat spawn eggs in your worlds load unchanged. With only Wild Update installed, goats now get Caves & Cliffs' goat fixes.
*   **The newer horses**: with the modern textures on, horses, donkeys, mules, and skeleton and zombie horses use 1.13's model and 1.14's textures, coats, markings and horse armor.
*   **The newer vex**: 1.19.3's model and textures, with Wild Update Backport and the modern textures on.
*   **Smithing in JEI and HEI**: one page per trim template that steps through every armor piece in every trim material, with a turning armor stand wearing the result. Netherite upgrades have pages too. Needs Trails & Tales Backport.
*   **Armor trims on other mods' armor**, with Trails & Tales Backport's Modded Armor Trims setting. Armor with its own model shows the trim on that model. Hats, crowns and masks take no trim.
*   **More supplied blocks for modern structures**: signs and hanging signs of every newer wood, barrels, copper chests, decorated pots, suspicious sand and gravel, lecterns, bells, beehives, chiseled bookshelves, shelves, smokers, blast furnaces, the soul campfire, and soul and copper torches. They keep their loot, text and items, and turn into the owning backport's blocks when it is installed. The list is in docs/PORTING_STRUCTURES.md on GitHub.
*   **Doors placed underwater stay dry** with Fluidlogged API. Doors, fence gates, buttons, pressure plates, levers, redstone and the other blocks current Java never waterlogs hold no water. The Vanilla Blocks in Water setting picks Vanilla (default), Sneak to Waterlog, or Always (the old behavior).
*   **Today's entity attributes**: scale, step height, gravity, jump strength, safe fall distance, reach, mining speed and more, with the `/attribute` command. Creative players now reach entities 5 blocks away instead of 6.
*   **Structures you save load in current Java**: a structure block also saves a copy in 26.3's format to the world's `generated/minecraft/structure/` folder. `/backportcore export-structure <name>` (or `*`) converts older saves. Turn it off with Save Copies for Today's Game.
*   **Current game rule names**: `/gamerule` takes 1.21.11's names (`keep_inventory`, `advance_time`) and shows them from the 1.21.11 look on. The old names still work, and worlds still save them. Setting: Game Rule Names.
*   **Crawling for any backport**: Village & Pillage Backport can turn on 1.14's crawling without Update Aquatic Backport.
*   **The world-loading grid fills in** chunk by chunk, matching the installed backports' spawn area. With Tricky Trials, the screen stays up while you join, as in 1.21.9.
*   Arrows fly through the gaps in blocks made of several boxes. Core's supplied lectern and bell have today's shapes.
*   Crops, saplings and other randomly ticking blocks grow in the whole simulation distance, as in 1.21.5. They grew only within 8 chunks.
*   The Mojang Studios startup screen shows for its full second and fades out.
*   `/ride`, `/rotate` and `/spectate` take one entity.
*   The settings screen's list editor accepts `modid:*` entries.
*   Less lag generating chunks with the backports' structures, and less each tick with a simulation distance.
*   Fixed: armor trims didn't show with Mo' Bends.
*   Fixed: with `/tick freeze`, new chunks generated but never showed.
*   Fixed: music stopped while paused with the 1.21.6 music options, and the debug log filled with a warning every tick.
*   Fixed: with OptiFine's Connected Textures and a 1.14 or later look, glass showed 1.12.2's texture.
*   Fixed: with Item My Hold - Reforged, a held resin clump and other flat backport items showed as a cube of loose bits.
*   Fixed: with Biomes O' Plenty, `/locate biome minecraft:meadow` and `minecraft:grove` found BoP's biomes.
*   The jar is now named `Backport-Core-1.6.0.jar`. If you install by hand, delete the old `BackportCore-*.jar` first, or Forge stops with a duplicate mod error.
*   For mod authors: loot modifiers, tags, block shapes and data attachments. See docs/API.md on GitHub.
*   For mod authors: shared wood sets, boat items, biome weights, composting, coremod helpers and a mob model and animation library, which the backports now use. `worldgen.climate.ModernClimate` gives a seed's modern overworld climate.

# 1.5.1

*   **The debug stick**, as in 1.13, now comes with Backport Core: `/give @p backportcore:debug_stick`. In creative, for operators, attack a block to pick one of its properties and use the stick on it to change that property. It is in the Operator Utilities tab with the newer creative tabs. It was Update Aquatic Backport's; debug sticks in existing worlds carry over.
*   **The mouse cursor changes shape over buttons and other clickable things**, as in 1.21.9, with a backport of 1.21.9 or later: a pointing hand over buttons, sliders, links in chat and books, creative tabs and enchantments, an I-beam over text fields, a left-right arrow while dragging a slider, and "not allowed" over greyed-out buttons. Uses your system's own cursors. Turn it off with Allow Cursor Changes in Mouse Settings.
*   **Works with HUD mods**: when Classic Bars, Better UX or RPG-Hud (in any style but its default vanilla one) draws its own air bar, the 1.21.2 air bubbles step aside instead of drawing a second one on top. With Better UX or a styled RPG-Hud, which draw their own experience bar, the locator bar steps aside too. The log names each HUD mod found and what stepped aside. The new **Leave Bars to HUD Mods** switch (Look & Feel page) turns this off.
*   Fixed: two rows of air bubbles after surfacing with a 1.21.2 or later look and Update Aquatic Backport. The 1.21.2 bubbles now cover the refill alone.
*   **Air Bubbles After Surfacing** (Look & Feel page): off, the air bubbles show only under water, as 1.12.2.
*   Fixed: the game crashed at startup with Quark (RotN Edition) unless its "Pistons move tile entities" option was off.
*   **CraftTweaker support**: `mods.backport.*` scripts change the backports' stonecutter, fletching table (both tabs), smoker, blast furnace, campfire, composter, smithing upgrades, villager trades and wandering trader trades. `/backporttweaks` shows what each one does now. The guide is docs/CRAFTTWEAKER.md on GitHub.
*   **Log lines that name the mod behind a problem.** Search your log or crash report for `Backport check` and send us that line instead of the whole log. Crash reports get a Backport Core section naming the mod the crash comes from and whether it's a backport. The log also names the mods near the 4096 block id limit, mods that replace vanilla blocks, items or mobs, the mod that changed code one of Core's patches needed, who generates the overworld, nether and end, and the missing mods behind a world's missing blocks. The list of phrases is in docs/TROUBLESHOOTING.md on GitHub.
*   Fixed: thick fog in rain with a 1.21.6 or later look, worst under a roof and at low render distances (at 2 chunks the nearest blocks were 80% fog). Rain now adds 1.21.6's light haze: about 15% at your feet, fading into the normal fog at the render distance.
*   **Core's supplied blocks can be crafted** with their vanilla recipes when every ingredient is in the game, such as an iron chain from two iron nuggets and an iron ingot. Smelting too, such as cobbled deepslate into deepslate. Blocks whose ingredients are missing stay decorative.
*   Fixed: two "New Recipes Unlocked!" toasts stacked when an item unlocked a crafting and a cooking recipe. One toast now shows them all, each with its block, as in 1.13.
*   For mod authors: `DynamicTrees.has(world, pos, feature)` says whether Dynamic Trees takes a tree at a spot, so worldgen can leave a spot it refuses empty instead of placing a static tree.
*   **Stripped logs and wood, wood trapdoors, buttons and pressure plates, blue ice, sea pickles and the campfire now come with Backport Core**, in every game, under names that never change (`backportcore:stripped_oak_log` and so on). Village & Pillage, Update Aquatic and Buzzy Bees had them, and adding or removing one renamed them (a Buzzy Bees world stopped at the missing-blocks prompt once Village & Pillage was added). Blocks and items in existing worlds carry over, with no missing-blocks warning.

# 1.5.0

*   **Less lag from simulation distance**: water, lava and falling-block ticks waiting outside the simulation distance are kept with their chunk instead of being checked again every tick, and come back gradually when you get near, so a big backlog (such as a frozen ocean's) no longer slows every tick or changes a whole area at once.
*   **For modpack and mod authors: pick a version look.** The Look Version setting (or `Presentation.requestLook` in code) makes the game look like that version, such as 1.16 or 26.4, even with no backport of it installed: its panorama, menus, options screens, splashes, chat and F3. Players can still turn the look down in Look & Feel.
*   **Look Version brings each version's whole look**: its panorama, world-loading and saving screens, icon rows, splashes and wording, with no backport of that version installed.
*   **Custom title panorama** for modpacks and mods: six faces in `config/backportcore/panorama/`, a mod's, or a resource pack's. `presentation.panorama` gains `CUSTOM`. `/panorama` captures the six faces from where you stand.
*   **Single newer features at any look version**, on the Look & Feel page or in the `features` config: each one on, off, or following the look.
*   **The locator bar**, as in 1.21.6: other players as dots on the experience bar, with a 1.21.6 or later backport installed. Hidden when the `locatorBar` game rule is false.
*   **Less server lag**: spawn rules are checked before a mob is built, as in today's game. Fish and glow squid were built and thrown away for most spawn attempts in water. With the whole family, an idle server went from 8.3 to 7.0 ms a tick.
*   **Freezing is shared**: powder snow (Caves & Cliffs) and Game Drops' Freezing use one frozen counter with 26.4's rules, its damage, slowness, frost overlay and shaking. Nothing freezes while on fire or in leather. With a 26.4 backport, undead don't freeze either. The settings are on the new Freezing page.
*   **Pointed dripstone and icicles are one kind of block**, as in 26.4: growth, thickness, falling stalactites, stalagmite damage, and tridents breaking them.
*   **Modern blocks in structures**: when a structure file (from a backport or a data pack such as Dungeons and Taverns) names a block 1.12.2 doesn't have and no installed backport adds it, Core supplies a decorative copy with today's look and sound: deepslate, blackstone, tuff and copper sets, mud bricks, pale oak and more, 436 in all. Install the backport that owns one later and the copies turn into its blocks, and back if it is removed.
*   **Today's block sounds** for the blocks Core and the backports add: the 55 sound types 1.12.2 lacks, with today's sounds.
*   **More vibrations for sculk sensors and wardens**, as in 1.19: items and falling blocks landing, stripping and tilling, bows and tridents released, spawners spawning, chickens laying eggs, sheep eating, chorus fruit, eyes of ender, broken paintings and item frames, and more. With a 1.20 backport, 1.20.2's too.
*   **Pistons move blocks that hold items** when the block allows it, such as Village & Pillage's composter, as in 1.14.
*   **Eating in Creative**, as in 1.15: any food can be eaten, and nothing is used up (a soup or stew stays a soup or stew). With a 1.15 or later backport installed.
*   **Leashed boats**, as in 1.21.6: a lead ties a boat to you or to a fence, and it follows on a springy rope that snaps past 12 blocks.
*   **The playersSleepingPercentage game rule**, as in 1.17 (with a 1.17 or later backport): how many players must sleep to skip the night, shown above the hotbar.
*   **Click-to-copy chat text**, as in 1.15, for /tellraw and other text.
*   **Monster Hunter and Monsters Hunted** count the backports' hostile mobs, and **Adventuring Time** counts the sulfur caves, dappled forest and ice caves.
*   **26.4's look**: Improved Fog in Video Settings, the Repeat Recipe key, names on the recipe book's tabs, Other Players with Mute, and 26.4's creative tab order.
*   **The player preview in the inventory stays in its box**, as in 1.20.2, so a flying or riding player no longer covers the armor slots.
 A gliding player in the preview banks as they really do, whichever way they face.
*   **Mod settings pages**: mods with their own config files can have a page on the settings screen too.
*   **Fixed: gliding straight up with an elytra kicked you** ("Invalid move player packet received") with OptiFine's Fast Math on.
*   A mod that replaces one of vanilla's block entities by its id (the cause of "is missing a mapping! This is a bug!" with spawners) is now named in the log.
*   **The inventory key opens a chest boat's chest** while you ride it, as in 1.19.
*   **Stone Age** counts blackstone (1.16) and cobbled deepslate (1.17), from whichever mod adds them.
*   **The spawner**, as in 1.19.3: in the Spawn Eggs tab, pick block gives one, and it is called Monster Spawner again ("Spawner" from 1.13). From 1.20.3 its inside faces show.
*   **How Did We Get Here?** asks for the newer effects the installed backports add (Darkness, Conduit Power, Dolphin's Grace, Slow Falling and the rest), as today's game does, and only for those: the advancement stays possible whichever backports you have.
*   **Fixed: chunk-sized patches of wrong light**, most visible at night under water (a square of sea floor lit as if there were no water, ice that looked see-through) and fixed by placing a block there. The server now sends light it changes in chunks you already have, as 1.14 does.
*   **Fixed: other mods' pause menu buttons drawn under the backports' buttons.** A mod's button in 1.12.2's empty row (a Cheats toggle, for one) sat behind the icon row or the Give Feedback row. Any other mod's button there moves below Save and Quit.
*   **Fixed: fireworks sometimes didn't boost an elytra.** 1.12.2's rockets can't boost the game's first entity (id 0), and that was the first player to join a server where nothing else had loaded yet, as with Tricky Trials Backport's 1.21.9 spawn chunks. Rejoining fixed it. No entity gets id 0 now.
*   **With a 26.4 backport, pausing while drawing a bow no longer fires the arrow** when you go back to the game. Eating, drinking and raising a shield are canceled the same way.
*   With a 26.4 backport, an item on its cooldown (an ender pearl, chorus fruit) does nothing when used on a mob, as in 26.4.
*   **With a 26.4 backport, silent mobs stay silent** where 1.12.2 still played a sound: a zombie breaking a door, the wither breaking blocks, chorus fruit teleporting a mob, picking up an item, and a mob's totem.
*   Fixed: with `/tick freeze`, particles that were moving (such as Dynamic Trees' potion sparkles) flickered back and forth. They hold still, as in today's game.
*   Fixed: leaving a world with only 1.13 to 1.17 backports installed (Village & Pillage on its own, for one) showed "menu.savingLevel" instead of "Saving world".
*   Fixed: in modpacks with their own mod list (Scrape and Run's), a backport's Configure button opened Forge's plain config screen instead of the backport's settings page.
*   **The dragon egg and the ominous banner are in the creative menu**, as in 1.19.3 (the ominous banner with Village & Pillage Backport), and the spawner's tooltip says how to set its mob.
*   **Fixed: with a resource pack that changes the creative tabs (Default Dark Mode, for one), the newer creative tabs looked squeezed and overlapped**, and Search and the inventory tab showed the pack's red and blue boxes. The pack's tabs are now drawn at the newer tabs' width.
*   **Frozen hearts**, as in 1.17: fully frozen, your hearts turn to frozen ones (not while poisoned or withering).
*   Grass Path is called Dirt Path from 1.17, and Grass is Short Grass from 1.20.3.

# 1.4.9

*   The blast furnace's and smoker's recipe book filters ("Showing blastable", "Showing smokable") in every language, worded as 1.14 and 1.16 word them.
*   **Fixed: on a server, opening an elytra kicked you** ("Internal server error"), so elytras and firework boosting didn't work in multiplayer. Singleplayer was not affected.
*   **Fixed: with Dynamic Trees, static and dynamic trees generated side by side** along the edges of the backports' biomes (cherry groves, pale gardens, mangrove swamps, dappled forests, bamboo jungles) and other mods' biomes. Dynamic Trees decided per chunk by the wrong biome, so normal trees stayed next to its own on one side of the edge and the backport biome lost its trees on the other. Each chunk now gets one kind: the one its biome grows.
*   **Fixed: with JEI or HEI, the potion effects beside the inventory covered the item list.** With the newer inventory look the effects sit right of the inventory, as in 1.18 and later, where JEI's list is; JEI only knew 1.12.2's place on the left. JEI and HEI now move their items out of the way, as JEI does in today's Minecraft.
*   Villages and abandoned camps grow Dynamic Trees' trees where Dynamic Trees replaces the biome's trees.

# 1.4.8

*   **Fixed: the settings screen's update notices** didn't know the latest family releases, so a backport one version behind could show as up to date.

# 1.4.7

*   **Every backport now looks and feels like its own version, even on its own.** What each update changed beyond its content is Backport Core's now and follows the newest backport you have installed: the options, chat, F3 keys and F3 text, menus and loading screens, logos and button textures, splashes and wording. With only Caves & Cliffs Backport you get 1.13's command suggestions, 1.14's Scroll Sensitivity, 1.15's Sneak and Sprint toggles and 1.16's F3 + F4 game mode switcher, as in 1.18. Music and title panoramas stay in each backport.
*   Your settings carry over, and older versions of the backports keep working with this Core. Their next versions (Update Aquatic 1.2.3, Village & Pillage 2.7.5, Buzzy Bees 1.1.2, Nether Update 1.1.2, Caves & Cliffs 1.1.5, Wild Update 1.1.3, Trails & Tales 1.0.4, Tricky Trials 1.0.2) leave these pieces to Core and need 1.4.7.

# 1.4.6

*   **Fixed: a crash 20 to 30 seconds after launch on Android launchers** (PojavLauncher, Zalith and others), and no sound before it. Their LWJGL lacks a call Backport Core used when opening the sound device; the sound now opens as in 1.12.2 there, without the device choice and Directional Audio.
*   **Fixed: the block on the "New Recipes Unlocked!" toast sat a pixel low**, both the crafting table and the furnace's. Turning off the toasts' newer look now removes both, as in 1.12.2.
*   **Fixed: lit redstone torches broke into black and purple particles** once a backport of 1.21 or later was installed. 1.21's torch model named its particle texture in a way 1.12.2 cannot read.

# 1.4.5

*   **Fixed: holes in the ground until F3 + A.** While moving, especially fast or back and forth, sections of the world could stay invisible, showing the sky through the ground. As in 1.18, a part of the world that comes into view is always redrawn.
*   **Fixed: the crafting table missing from the "New Recipes Unlocked!" toast.** As in 1.13, it is drawn small behind the recipe's output.
*   **Data-driven structures**: Core generates the jigsaw structures today's data files describe. A modern structure mod's `data/` folder, copied into a 1.12.2 jar or into a pack (folder or .zip, laid out like a datapack) in `config/backportcore/structures/`, generates as in 26.3: the same spacing, biomes, heights and layouts, found by `/locate structure`. Turn it off with `structure.dataStructures`, or leave out single structures with `structure.blacklist`.
*   **Today's jigsaw block**, to build and test jigsaw structures in game as in 26.3: its screen (pools, names, final state, priorities, joint, levels, Keep Jigsaws) and Generate. For operators in creative mode: `/give @s backportcore:jigsaw`, or Operator Utilities with 1.19.3's tabs. Structure blocks save jigsaw blocks with their settings, and the backports' jigsaw structures read those files. Pools go in a world data pack (`datapacks/<pack>/data/<namespace>/worldgen/template_pool/`).

*   **Realistic Terrain Generation** (and RTG Unofficial): the backports' surface biomes now generate in RTG worlds, on RTG's terrain for the nearest vanilla biome, with their own trees and features. RTG turned every biome it did not know into plains. Desert temples, igloos, jungle temples and witch huts in RTG worlds go by the biome RTG really gives a chunk.
*   **Fixed: ocean monuments on land and in lakes in Realistic Terrain Generation worlds.** A monument there now also needs deep water where it stands, so it only generates in RTG's deep oceans, and `/locate` and explorer maps point to the same places.
*   **Fixed: leaves left floating where a structure cut trees.** A village, outpost, temple or any backport structure built where trees stood cleared their logs but left the leaves in the air. The leaves those trees lose now go with them (any mod's trees), as cut-off leaves decay in today's game.
*   **Update notices**: the settings screen shows when a newer version of Backport Core or any installed backport is out, on the Family page and the mod's own page, with a link to CurseForge. It uses Forge's update check, or the versions this Core knows when that check is off or offline.
*   **Look & Feel is now part of the Family page**, after Core's own settings, instead of its own tab.
*   **Simulation Distance** (1.18, Video Settings): mobs, machines, crops and redstone run only this many chunks from a player, however far you can see. Your own worlds follow the setting; a server uses `simulation-distance` in server.properties, as 1.18 does. Spawn chunks and chunks a mod keeps loaded run as before.
*   **Chunk Builder** (1.18.2, Video Settings): Threaded, Semi Blocking or Fully Blocking, the same setting as Core's config option for it.
*   **Improved Transparency** (Video Settings, the Fabulous! preset): rain and snow in front of water and glass are drawn over them instead of behind them.
*   **Exclusive Fullscreen Mode** (Fullscreen Resolution before 26.3): choose the resolution and refresh rate exclusive fullscreen uses, or Current. (Not with OptiFine, which has its own.)
*   **Borderless fullscreen on Cleanroom**: with Exclusive Fullscreen off (26.3's default), Fullscreen is now a window that fills the monitor there too, so the screen no longer flashes black, other windows stay on their monitors, and the game stays up when you click another window.
*   **Fixed: with OptiFine, borderless fullscreen turned into exclusive fullscreen** (OptiFine applied its own Fullscreen Mode on entering it), so the game minimized when you clicked another window.
*   **Your arm swings when you drop an item**: with the drop key from 1.15 (Buzzy Bees Backport or later), and from 1.16 on (Nether Update Backport or later) also when you throw an item out of your inventory, click outside the window with an item held, or drop one in creative.
*   **1.21.2's clouds**: once a backport of 1.21.2 or later is installed (Tricky Trials or Game Drops Backport), clouds are drawn as in today's game, one box per cloud cell with only its outside faces. The thin grid lines that showed through the clouds' undersides, more so at a far Cloud Distance, are gone. Fast clouds are today's flat clouds. Not with a shader pack, which draws 1.12.2's.
*   **Today's light**: once a backport of 26.1 or later is installed (Game Drops Backport), the world is lit as in today's game: torch light is warm yellow that turns white where it is brightest, moonlight is blue, the Nether has a warm glow and the End a green-gray one even in the dark. Not with a shader pack or an OptiFine resource pack's own lightmap, which keep theirs.
*   **26.3's dark title bar** on Windows: with Game Drops Backport, the game window's title bar is dark when Windows is in dark mode, and follows it when it changes.
*   **26.2's title screen**: with Game Drops Backport, Friends, Language and Accessibility are one row of icon buttons under Mods and Minecraft Realms, with Options and Quit Game below. Friends says it is not available in this version.
*   **1.19.3's creative tabs** with Wild Update Backport or any later backport: Building Blocks, Colored Blocks, Natural Blocks, Functional Blocks, Redstone Blocks, Tools & Utilities, Combat, Food & Drinks, Ingredients and Spawn Eggs, each with 1.19.3's items in 1.19.3's order (26.3's with Game Drops Backport). Operator Utilities shows with the new Operator Items Tab in Controls. Other mods' tabs are on the pages after. The Spawn Eggs tab shows the pig spawn egg, or the creeper's from 1.21.5 (with Tricky Trials or Game Drops Backport). The Look & Feel inventory switch turns it off.

# 1.4.4

*   **Music discs from the backports give their own comparator signal** from a jukebox, as today's game does (Game Drops Backport's Bounce gives 8); 1.12.2's twelve discs are unchanged.
*   **26.x's debug screen lines** with Game Drops Backport: "Day #" on its own line, the player's speed, and the spawn counts by today's mob categories, each one its own entry in Debug Options (off by default, as in 26.3).
*   **Underground biomes on the debug screen and in colors**: a backport's biome under ground (Game Drops Backport's sulfur caves) is the F3 biome where you stand, and grass, leaves and water there take its colors, as in today's game.
*   **For world generation**: a backport's features may now finish blocks just past the area 1.12.2 lets a chunk write (far sulfur spikes, the outer tuff of large sulfur springs), once the chunks there have generated; the waiting work is saved with the world.
*   **26.3's map markers** with Game Drops Backport: when you are off the edge of a map, your marker still points the way you face.
*   **26.3's section headings** in Video Settings with Game Drops Backport: bold, underlined and centered.
*   **Borderless fullscreen**, as 26.3 has it by default, with Game Drops Backport: Fullscreen is a window without a frame that fills the monitor, so switching to other windows is instant. Turn Exclusive Fullscreen on in Video Settings for 1.12.2's fullscreen. (Not on Cleanroom, which draws its own window.)
*   **A smaller debug screen**, as in 26.3, with Game Drops Backport: F3 has its own GUI Scale at the bottom of Debug Options (F3 + F6), Auto by default (half the largest scale), or Unchanged for the game's.
*   **One boat for every backport's wood**: mangrove, cherry, bamboo rafts, pale oak and poplar boats, and every boat with chest, are now one boat and one boat with chest shared by the whole family, looking and handling as before. Boats already in your worlds are kept, with their wood, what is in their chests and whoever rides them.
*   **For the backports**: today's explorer map icons (abandoned camp, ancient city, desert pyramid, mineshaft, warm ocean ruins), explorer maps that lead to a new structure each time, today's item names in loot read from newer files, wool stairs and slabs that muffle vibrations, and the bounce game event.
*   **1.20.3's `/tick`**, the debugging favorite, as today's game has it: `/tick query`, `rate`, `freeze`, `unfreeze`, `step` and `sprint` (operators). Freezing stops everything but players and what they ride, a step runs a few ticks at a time, a sprint runs as fast as the server can and reports how fast it went, and your client follows the server's tick rate so animations and movement stay smooth, while menus and the title screen always run at full speed.
*   **More of today's commands**: `/random` (with today's saved sequences, so a world gives the same values as in the current game), `/ride`, `/rotate`, `/spectate`, `/teammsg` (or `/tm`) and 26.3's `/swing`, which makes mobs and players swing an arm, with a stab or no animation and a duration of your choice. Each command has its own switch in the settings.
*   **26.3's pause menu row**: with a backport that supplies its icons (Game Drops Backport), Report Bugs, Give Feedback, Friends and Player Reporting are four icon buttons under Advancements and Statistics. Friends and Player Reporting say they are not available in this version.
*   **Fixed land animals spawning in the sea** (Lycanites' bobekos in cold oceans, among others): chunk generation put them on the sea floor inside kelp, seagrass and other blocks holding water, and they floated up. A mob that spawns on the ground now needs a spot without water, as in 1.13 and later.
*   **Fixed a crash on world load with Alex's Mobs (Legacy)** ("Index 6 out of bounds for length 6" in `getSpawnableList`): a creature type a mod adds late, after the biome spawn lists were first read, now gets its own empty list instead of crashing, whichever mods add types and in whatever order.
*   **26.3's `/locate poi`**: finds the nearest point of interest of a type or tag within 256 blocks (beds, nether portals, brewing stands, cauldrons, and the backports' workstations, bells, bee nests, lodestones and lightning rods), as today's game does, including areas you visited that are no longer loaded.
*   **A Game Rules screen**, as the newest installed version draws it, with 26.1's search; with Game Drops Backport also in a world, from World Options. **Optimize World** in Edit World, as in 1.13.
*   **Today's creative order**: with Game Drops Backport, every creative tab lists its items in 26.3's order.
*   **1.21.5's spawn eggs**: from 1.21.5 on, every spawn egg has its own texture, for vanilla's mobs and every backport's. The status effect icons are today's too.
*   **Water stays in waterlogged leaves**, as in today's game (with Fluidlogged API).
*   **The backports' structures** (camps, trial chambers, trail ruins) are laid out by one shared modern jigsaw placer, block for block as before.

# 1.4.3

*   **The newer textures are in the Resource Packs screen**, as "Backport Textures": move it to the left column to keep 1.12.2's textures. It is the same switch as Modern Textures in the settings, and it always sits just above Default, so every pack you pick still wins over it.
*   **Fixed: lit redstone torches showed a red square around the head** with the newer textures on. The torch now uses 1.21's own model, as its texture expects.

# 1.4.2

*   **Fixed a white box behind the book and quill** (and behind other modded screens that draw a see-through texture over the blurred background).

# 1.4.1

*   **Fixed a crash on launch with SRParasites** (and any mod that hooks the same sky calls): Backport Core's sunrise, sky color and cloud height changes now adjust vanilla's results instead of replacing the calls other mods hook into.

# 1.4.0

*   **Look & Feel page**: one place in the Backport settings screen for every backport's newer look, from the loading screens to the title screen, menus, chat and F3, each with its own switch, and one switch at the top that turns them all off for plain 1.12.2.
*   **The pause menu's Mods button is where Forge puts it**: a full-width row above Save and Quit, as Forge has done since it brought the button back, with Give Feedback back in its place.
*   **1.14's shorter crouch**, for Village & Pillage Backport to turn on: sneaking makes a player 1.5 blocks tall with eyes at 1.27, a crouching player fits through a 1.5-block gap, and a player under a 1.5-block ceiling stays crouched there, drawn crouching and moving at sneaking speed.
*   **Newer map icons**: backports can give maps today's village, swamp hut, jungle temple and trial chambers icons.
*   **Torches on glass panes and iron bars**, as in 1.14, for Village & Pillage Backport to turn on.
*   **Fixed two command suggestion lists on Cleanroom**: Cleanroom 0.6 and later show their own, so the backports' list now stays off there.
*   **Fixed a blank square in place of a feature's icon on the settings screen** when its item comes from another installed backport, such as Buzzy Bees' campfire with Village & Pillage installed.
*   A feature's settings icon can name several items, and the first one installed is shown: Caves & Cliffs' goats show Wild Update's goat horn when it is installed.

# 1.3.1

*   **`/seed` as in 1.15**, with a 1.15 or newer backport installed: the seed is green, and a click copies it.
*   **`/locate` is only today's two forms**, `/locate structure` and `/locate biome`. 1.12.2's names (`/locate Stronghold`, `Village`, `Temple` ...) and the bare ids of 1.13 to 1.18 are gone from the command and its tab completion, as in today's game.
*   **Sounds no longer cut each other off in busy places.** 1.12.2 can play 28 sounds at once and cut the oldest when a new one starts, so long sounds like the sculk shrieker's shriek were cut short among clicking sensors. With a backport from 1.14 or later installed, the game gets 1.14's 247 (and 8 for music).
*   **Sounds carry as far as in vanilla.** Sounds that current Java hears from farther or nearer than 16 blocks (a ravager's roar, a fox's screech, the sculk sounds) now do so here too.
*   **Fixed the F3 key combinations on Cleanroom**: F3 + F4 (the game mode switcher), F3 + N and the other newer combinations did nothing there.

# 1.3.0

What Caves & Cliffs Backport needs, and the 1.18 to 1.21.11 menus and settings that newer backports use.

*   **1.18 worlds**: villages, outposts, shipwrecks, ocean ruins, buried treasure and ruined portals start where 1.18 puts them in Caves & Cliffs worlds, and the ground is shaped around them. Blocks below y 0 and above y 255 hold water. Features a world's generator already placed are not added twice.
*   **`/locate biome`**, as in current Java, for vanilla's biomes and every backport's.
*   **Video Settings** as in 1.21.11: Display, Quality & Performance and Preferences sections, a Fast/Fancy/Fabulous! preset, Cloud Distance, Weather Effect Radius, Texture Filtering, Show Vignette and Chunk Fade Time. With OptiFine, its Video Settings take the same layout, with OptiFine's Shaders, Quality, Details, Performance, Animations and Other as a section.
*   **Controls** as in 1.18, with Toggle for Attack and Use Item.
*   **Music and Sounds**: Music Frequency, the Music Toast and a UI volume.
*   **F3** as in 1.21.9: every part of the debug screen can be Off, In F3 or Always (F3 + F6).
*   Copper from different backports ages and waxes the same way.
*   **Vanilla's textures follow the newest installed backport**: with Caves & Cliffs Backport, 1.17's new ores and every other retexture through 1.18.2; with Tricky Trials Backport, through 1.21.11. Only Village & Pillage gives 1.14's textures, as before. Textures that newer versions changed in a way 1.12.2 can't show keep their older look. The Texture Update switch still brings back 1.12.2's.
*   **Superflat worlds** get only what their preset lists, as in vanilla: no trial chambers, shipwrecks, ruined portals or other newer structures floating over the ground, and the backports' flowers, bushes and other features only with `decoration`.
*   **Command suggestions** as in 1.13, for backports that turn them on: the server's completions list above the chat box as a command is typed, with Tab, the arrow keys and Esc. Works on any server.
*   **Furnace recipe book** as in 1.13, for backports that turn it on, and the same book for other backports' cooking blocks.

# 1.2.0

*   **The backports' recipes unlock like vanilla's.** Pick up an iron ingot and the smithing table's recipe unlocks; a stick or coal gives the campfire's. The recipe toast shows and the recipe appears in the recipe book. Each recipe unlocks on the items current Java unlocks it on. This covers every crafting recipe of every backport installed (Village & Pillage, Update Aquatic, Buzzy Bees, Nether Update), with no update to them needed. Before, none of their recipes ever showed in the recipe book.
*   New setting **Recipes > Unlock Recipes** (on by default, server side) to turn it off.

# 1.1.0

Everything the update backports share for their next releases: waterlogging, today's structure files, seed parity, each version's look and feel, swimming and crawling poses, and the backports' items in vanilla's creative tabs.

Fluidlogged API 3.3.3 or newer comes with Backport Core and only adds waterlogging. Without it, the backports still load and their blocks stay dry.

*   **Waterlogging** for the backports' blocks, as in 1.13: lanterns, sea pickles, kelp and the rest keep the water they are placed in, buckets fill and empty them, and water flows in and out of them. Vanilla's own blocks keep Fluidlogged API's settings.
*   **Today's structure files**, Mojang's own, read into 1.12.2 blocks for the backports' structures: shipwrecks, ocean ruins and later ones. Structures are placed chunk by chunk without loading their neighbors, and wall torches stay up at chunk edges.
*   **Structures on the sea floor**: they can be planned on the sea floor as well as the surface, on every terrain Backport Core already reads.
*   **Jigsaw structures** as 1.16 builds them, from Mojang's own pool files: bastion remnants first. For the same seed, a bastion is laid out piece for piece as in 1.16.5.
*   **Seed parity for nether structures**: with Nether Update Backport, bastions and nether fortresses share 1.16's slots, so a seed puts a bastion or a fortress in the same chunks as vanilla 1.16.5. Fortresses already in a world stay where they are.
*   **Nether floors**: structures can be planned on the nether's floors, lava sea and caves included, before the chunks exist.
*   Ruined portals' weathering (moss, cracks, crying obsidian, blackstone in the nether) and the other structure processors of today's files.
*   Mobs in structure files spawn with their usual gear, and a backport can name its own mob for one of today's.
*   **Seed parity for the overworld**: with backports installed, a seed shows the biomes and structures that Minecraft's seed maps show for the newest installed backport's version, 1.13 to 1.16. Each backport brings its version's structure spacing and biome rules, and the newest one wins. With 1.13 or later installed, strongholds, the spawn point, temples, villages and the rare biome variants (sunflower plains, ice spikes and the like) are placed as in that version; from 1.15, the biome of each block blends between biomes as in 1.15.
*   **1.14's player poses** for the backports to use: a swimming player is 0.6 blocks tall with their eyes at 0.4, a player with no room to stand crawls flat until there is room, and other players see both. Swimmers and crawlers are drawn lying along the swim, armor included, and the camera eases down to the new eye height instead of jumping. Nothing changes until a backport that swims is installed.
*   A small coremod of the library's own gives these the hooks 1.12.2 lacks. Each of its five patches does exactly what vanilla does unless a backport's swimming is on, and steps aside, keeping vanilla's behavior, when another mod has rewritten the same code.
*   **Third person in a tunnel** (patch P18): crawling or swimming through a one-block tunnel and pressing F5 no longer shows the sky through the stone. As in 1.14, the game works out which chunks to draw from the camera, not from the player's eyes, and again whenever the camera moves.
*   **Threaded chunk rebuilds** (patch P17): blocks the server changes near the camera, such as a kelp column breaking one block a tick, no longer rebuild their chunk on the render thread every tick; only your own placing and breaking does. It is current vanilla's "Chunk Builder" setting, `rendering.blockUpdates` in `backportcore.cfg`: `NONE` ("Threaded"), `PLAYER_AFFECTED` ("Semi Blocking", the default) or `NEARBY` ("Fully Blocking", 1.12.2's rule). Changing it in game takes effect at once. With OptiFine, Celeritas, Vintagium or Nothirium it does nothing; they thread rebuilds themselves.
*   **Today's `/locate`**: `/locate structure <id>` finds the backports' structures by today's ids (`minecraft:shipwreck`, `minecraft:village_plains`, `minecraft:bastion_remnant` ...) and tags (`#minecraft:village` finds the nearest village of any type), searching in today's order and answering as today's game does: "The nearest minecraft:shipwreck is at [x, ~, z] (n blocks away)", the coordinates a click away from a teleport. Tab completion lists every installed backport's structures. 1.12.2's own names (`/locate Stronghold`, `Temple`, ...) still work, and 1.12.2's structures also answer to today's ids (`minecraft:stronghold`, `minecraft:fortress`, and with a 1.13 or later backport the four temples one by one). Nothing is generated or loaded to find a structure.
*   **Each version's look and feel**, following the newest installed backport as vanilla's did at that version: the title-screen panorama (sharp and turning, as 1.13 and later draw it), the world-loading screen (1.13's percentage, 1.14's colored chunk grid, 1.16's "Reading world data..."), the backports' options on the right options screens, 1.14's Accessibility Settings and Mouse Settings, the splash texts, the title-screen music, the F3 key combinations and the fog, built from every installed backport's additions and removals. A version's changed defaults are applied once and then left to you.
*   **One settings screen for every backport**, under Mod Options. Each feature is a row with an on/off switch and its settings underneath. Search, sliders, a list editor that checks ids, and badges for settings that need a restart, only touch new chunks, or are your own. On a server, operators can change server settings from it. The `.cfg` files don't change.
*   **The pause menu** has Mod Options up with the other menus, where Give Feedback was, and Report Bugs opens the backports' Discord. `presentation.reportBugsLink` changes the link, or hides the button when empty.
*   `presentation.panorama` in `config/backportcore.cfg`: `LATEST` (the newest backport's panorama), a version such as `1.14`, or `ROTATE` for a different one each time the game starts.
*   With Backport Core alone, the title screen and every other screen stay 1.12.2's.
*   **The backports' items in vanilla's creative tabs**: no backport has a tab of its own any more. Each block and item is in the tab vanilla 1.19.2 gives it (Building Blocks, Decoration Blocks, Redstone, Transportation, Miscellaneous, Foodstuffs, Tools, Combat, Brewing), next to its vanilla neighbor: stripped logs after the logs, new walls after the cobblestone wall, bee nests and beehives where 1.19.2 shows them, each spawn egg among the others in alphabetical order. The places follow whichever backports are installed.
*   Items newer than 1.19.2 are placed where today's game puts them (cherry wood after mangrove, the copper bulbs after the redstone lamp, the crafter after the dropper).
*   The search tab, JEI and other mods' items in those tabs are unchanged.
*   **Sea pickles belong to Update Aquatic Backport**, not Village & Pillage: when two backports need the same block, it belongs to the one it fits best. Blue ice stays Village & Pillage's.
*   **An icon** in the mod list.
*   **In eighteen languages**, config screen included: English, Spanish (Spain and Latin America, including Argentina, Uruguay and Venezuela), Brazilian Portuguese, French, German, Russian, Simplified and Traditional Chinese, Japanese, Korean, Italian, Polish, Turkish, Ukrainian and Dutch. Block and item names use Minecraft's own translations.
*   The texture switch now shows its name, "1.14 Textures", in the config screen instead of `modernTextures`.
*   Nothing changes until a backport uses these; with Backport Core alone, worlds generate as before.

# 1.0.0

First release: the code and textures the update backports share, in one library. Village & Pillage Backport 2.4.0 is the first backport to require it.

*   **1.14's Texture Update** for vanilla's blocks, items and mobs, and 1.15's enchantment glint, with the switch back to 1.12.2's look: `textures.modernTextures` in `config/backportcore.cfg`, or Backport Core's config screen. A setting made in an earlier mod's config is carried over the first time the game starts.
*   **Moving a world's blocks and items** over from another mod's copies, on demand or when that mod is removed.
*   **Hiding duplicates** when two mods add the same block: one of each pair keeps its recipe and creative tab.
*   **Planning structures** on vanilla, superflat, Open Terrain Generator, Biomes O' Plenty, Realistic Terrain Generation and 1.18-height terrain.
*   **Registries** other mods can add villager and wandering trader trades and smithing upgrades to.
