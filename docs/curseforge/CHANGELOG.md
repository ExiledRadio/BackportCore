# 1.6.0

*   **Goats are Backport Core's** for Caves & Cliffs Backport 1.3.0 and Wild Update Backport 1.3.0, which until now each carried their own. Goats and goat spawn eggs in your worlds load unchanged. With only Wild Update installed its goats now have Caves & Cliffs' goat fixes (walking long jumps, spawning on powder snow, kids staying centered as they grow).
*   Less lag generating new chunks with the backports' structures, and a little less every tick with a simulation distance. Worlds generate exactly as before.
*   **One list for biome weights**: how often the backports' biomes generate is now set in Backport Core, in a new **Biome Weights** section at the bottom of the settings screen's Family page (Overworld and Nether headings, a slider and a reset for each installed backport's biome; the slider runs 0 to 5 and is finer near 0: steps of 0.01 up to 0.25, 0.05 up to 1, then 0.25) or in `config/backportcore.cfg` as `biomes.weights` (`trailsandtalesbackport:cherry_grove=2`). 1 is the default, 2 doubles it, 0 turns it off; only new chunks change. On a server, operators change it from the Family page. Each backport's own `biomes.weights` is read into Core's list the first time Core loads beside its new version, then removed from that backport's config, so your settings carry over. Caves & Cliffs 1.3.0, Wild Update 1.3.0, Trails & Tales 1.1.0, Tricky Trials 1.2.0, Game Drops 1.2.0 and Nether Update 1.3.0 read it, and the section also has Wild Update's deep dark, Update Aquatic's seven ocean biomes (Update Aquatic 1.4.0) and Village & Pillage's bamboo jungle (Village & Pillage 2.8.2).
*   **More blocks for modern structures**: when no backport has them, Core now supplies signs and hanging signs of every newer wood, barrels, copper chests, decorated pots, suspicious sand and gravel, lecterns, bells, beehives, chiseled bookshelves, shelves, smokers, blast furnaces, the soul campfire and soul and copper torches. Chests and barrels hold their loot, signs show their text on both sides, pots keep their sherds and item, torches face the right way and give light. Installing the owning backport later turns them into its blocks, contents and all; removing it turns them back. The list of what works and what is decoration only is in docs/PORTING_STRUCTURES.md on GitHub.
*   **Smithing in JEI and HEI**: a Smithing category for 1.20's smithing table, as in modern JEI. Each trim template has one page that steps through every armor piece in every trim material, with an armor stand wearing the result beside it, slowly turning, so you can see a trim before you make it. Looking up a template, an armor piece, a material or a trimmed piece finds its pages. Other mods' armor is included, except what takes no trim (hats, crowns, masks). Netherite upgrades with the template have pages too. Needs a smithing table with the template slot (Trails & Tales Backport).
*   **Armor trims on other mods' armor**, with Trails & Tales Backport (its Modded Armor Trims setting): icons show the trim, fitted to each piece, and armor with a model of its own (Ice and Fire's dragon scale and sea serpent armor, for one) shows it on the model, not on horns or spikes. Hats, crowns and masks take no trim. Checked piece by piece for RLCraft and RLCraft Dregora; other mods' armor follows 1.20 unless the setting is All.
*   **Fixed: armor trims didn't show on players with Mo' Bends** installed. They now bend with its limbs.
*   **Structures you save load in current Java**: when a structure block saves a structure, a copy in 26.3's format goes to `generated/minecraft/structure/` in the world, where current Java looks for saved structures, with today's block names, chest items, sign text and entities. The 1.12.2 file is unchanged. `/backportcore export-structure <name>` (or `*`) converts structures saved before. Turn it off with **Save Copies for Today's Game**.
*   Fixed: while the game was frozen with `/tick freeze`, new chunks generated but never appeared: flying into new terrain showed empty sky. They now load and show as in current Java, while blocks and mobs stay frozen.
*   **Current game rule names**: `/gamerule` takes 1.21.11's names (`advance_time`, `keep_inventory`, `spawn_phantoms`, also `minecraft:advance_time`) and, from the 1.21.11 look on, suggests and answers with them. The old names (`doDaylightCycle`) still work when typed and in command blocks, and both names are one rule with one value. Worlds keep saving the old names, so they still open without the backports. `fire_spread_radius_around_player` stands for `doFireTick` (0 is off, -1 is anywhere). Setting: Game Rule Names.
*   `/ride`, `/rotate` and `/spectate` take one entity, as in current Java: `/ride @e ...` now says "Only one entity is allowed" instead of running once for every match.
*   **Crawling for any backport**: Village & Pillage Backport can now turn on 1.14's crawling without Update Aquatic Backport. Under a closed trapdoor or in a one-block gap you lie flat and crawl at sneaking speed until there is room to stand. With both installed, crawling is on if either has it on.
*   Fixed: crops, saplings and other randomly ticking blocks only grew within 8 chunks of a player, whatever the simulation distance. They now grow in the whole simulation distance, as in 1.21.5 and later. Lightning still needs a player within 8 chunks, as in current versions.
*   Fixed: music did not keep playing while the game was paused (1.21.6 music options), and the debug log filled with "music could not go on while paused" every tick.
*   Fixed: with OptiFine's Connected Textures on, placed glass, stained glass and glass panes showed 1.12.2's glass with the 1.14 or later look. OptiFine's connected glass is now made from the look's own glass (1.18's blue and red with a 1.18 or later look). Bookshelves and sandstone keep the newer textures too, unconnected, as in vanilla. With Connected Textures off, glass is the plain newer glass.
*   Fixed: with Item My Hold - Reforged, a held resin clump (and any other backport block item that is a flat item, not a block, in your hand) showed as a cube of loose resin bits around the hand, which looked like a burst of particles. It is now held as the flat item.
*   The settings screen's list editor accepts `modid:*` entries (every biome or block of an installed mod), as Update Aquatic Backport's water color overrides use.
*   **The newer horses**: horses, donkeys, mules, skeleton horses and zombie horses have 1.13's model and 1.14's textures with the modern textures on. Every coat and marking, saddles, chests, and horse armor drawn over the horse as in 1.14, leather in its dye color. With the modern textures off they stay 1.12.2's. A horse another mod draws keeps 1.12.2's.
*   **The newer vex**: with Wild Update Backport (a 1.19 look) and the modern textures on, vexes have 1.19.3's model and textures. With the modern textures off they stay 1.12.2's. A vex another mod draws keeps 1.12.2's.
*   **Startup screen**: the red Mojang Studios screen now shows for its full second and fade at the end of loading. In big packs it used to run out behind Forge's loading screen.
*   **Doors placed underwater stay dry**, as in current Java: with Fluidlogged API, vanilla's doors, fence gates, buttons, pressure plates, levers, redstone and other blocks current Java never waterlogs now hold no water, other mods' blocks built on them too. A door placed in water leaves an air pocket, and the water around it no longer breaks it. Stairs, slabs, fences, walls, panes, trapdoors, signs, chests, ladders, rails and leaves still waterlog, with water sources only. The Vanilla Blocks in Water setting (`waterlogging.vanillaBlocks`) picks: Vanilla (default), Sneak to Waterlog (sneak while placing a door, or while emptying a bucket into one, and it keeps the water) or Always (Fluidlogged API's own list, as before). Blocks already holding water keep it.
*   **The world-loading grid fills in.** It showed a black square with an empty bar, because it assumed 1.12.2's spawn area while Trails & Tales prepares 1.20.5's smaller one and Tricky Trials none. It now matches the installed backport and fills chunk by chunk. With Tricky Trials, the screen stays up while you join, as in 1.21.9, and closes once the chunks around you are ready.
*   **Today's entity attributes** for every mod: scale, step height, gravity, jump strength, safe fall distance, block and entity reach, mining speed and more, reachable through items, potions and the new `/attribute` command. Nothing changes at the defaults, except that creative players reach entities 5 blocks away, as today, instead of 6.
*   **Arrows fly through the gaps** in blocks made of several boxes and stick only where they hit one. Core's supplied lectern and bell have today's shapes.
*   Fixed: with Biomes O' Plenty, `/locate biome minecraft:meadow` and `minecraft:grove` found BoP's meadow and grove biomes instead of Caves & Cliffs'.
*   For mod authors: loot modifiers (today's global loot modifiers, also from `data/*/loot_modifiers` files), today's tags (`tag.Tags`, with Ore Dictionary bridging and `/reload`), block shapes (`shape.*`) and data attachments (`attachment.*`). See docs/API.md on GitHub.
*   For mod authors: wood sets (`wood.WoodSet`), boat items (`boat.BoatItems`), biome weights (`worldgen.BiomeWeights`) and the composter hand-over (`compat.Composting`) are now in Core. Game Drops, Trails & Tales, Tricky Trials, Caves & Cliffs, Wild Update, Nether Update and Update Aquatic use them instead of their own copies. Nothing changes in game.
*   For mod authors: coremod helpers for the backports (`asm.AsmUtil`, `util.PatchCheck.verifyPatchedClasses`). The backports' patches use them instead of their own copies. No change in game.
*   For mod authors: one mob model and keyframe animation library (`client.model`, `client.anim`) for the backports' ported models. The backports use it instead of their own copies. No change in game.
*   For mod authors: `worldgen.climate.ModernClimate` gives a seed's modern overworld climate (temperature, humidity, continentalness, erosion, weirdness) bit for bit as 1.18 to 26.x compute it, and `OverworldSlots` says which of vanilla's biome slots a sample falls in. Tricky Trials Backport uses it to put pale gardens where vanilla does.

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
