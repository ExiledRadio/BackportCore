# 1.9.7

*   Fixed: the game stopped while starting with Aqua Acrobatics ("rayTraceThroughLiquid ... failed injection check") and with Better Hurt Timer or
    Worse Hurt Timer ("modifyAbsorbItem ... failed injection check"). Those mods redirect a call that Core's patch had replaced; P180 and P196
    now leave the call in place and change only what goes into it or comes out of it.

# 1.9.6

*   Lava and other mods' liquids in blocks, with Core's own waterlogging (setting `waterlogging.liquids` ALL, off at first): buckets, dispensers,
    `FluidUtil`, pistons, broken blocks, light, burning, collisions and redstone (P474 to P484, `builtin.LiquidFlow`, `LiquidHooks`,
    `LiquidContainers`).
*   Liquids run into blocks and stand there at their own level (setting `waterlogging.flowingLiquids`, off at first).
*   Rules for which blocks hold which liquids, in which states and through which sides: `data/<namespace>/backportcore/liquid_blocks/*.json`
    (`builtin.LiquidRules`, docs/WATERLOGGING.md).
*   Other mods' blocks hold water and, where allowed, other liquids: 138 mods, from the public domain lists of Fluidlogged API's community
    (`tools/liquidblocks`, setting `waterlogging.otherModsBlocks`).
*   Water kept in other mods' small blocks is drawn, and runs out of their sides: 1.12.2 calls every face solid for a block that does not say what
    its faces are (`waterlog.SolidFaces`).
*   Settings `bucketUse`, `lavaBurnsBlocks` and `mixThroughClosedSides`.
*   A block that holds water does not catch fire (P478). Structure blocks and `/clone` keep the water in blocks (P481, P482).
*   `/backportcore water set x y z lava`, `/backportcore water rules`; `import` moves the fluids, `canFluidFlow` and the blacklist too.
*   Crouching and swimming eye heights in mods' own player classes (P33, `EyeHeightTransformer.modPlayer`): Galacticraft's player never asked
    `EntityPlayer.getEyeHeight`, so the box crouched and the camera did not. P18 knows Galacticraft's `getRenderPosY`.
*   A player whose gravity another mod has turned keeps that mod's box and moves (`Poses.turned`, `Poses.turnedBox`): no crawling, short crouch,
    swimming or moving on inside blocks (P271).
*   1.16's shape for 1.12.2's walls and mods' walls built on `BlockWall` (P485, `block.WallRules`, setting `rendering.modernWalls`): tall sides
    under a covering block, no post on a straight run. `ModernWall` uses the same rule, and keeps no post under a straight `BlockWall`.
*   The Default row of the Resource Packs screen has Programmer Art's icon with a backport of 1.14 or later.
*   Fixed: the texture layers had vanilla's own textures only, so the backports' copies stayed as their version drew them (Village & Pillage's four dyes).
    `tools/textures/family.py` adds those as later versions redrew them: 32 block and item sprites (`ModernTextures`, one pack above each backport's jar).
*   For mods: `Waterlogging.getLiquid`, `canHoldLiquid` and `setLiquid`, `Waterloggable.canHoldLiquid`, `WaterloggingEvent.getLiquid`.
*   1.21.6's fog (`features.modernFog`, P497, `presentation.client.TerrainFog`): far land gets a pale haze (0 to 1024 blocks, nearer in rain) besides the
    fog at the render distance, drawn with a small shader; and far clouds get thinner instead of taking the fog's color (`ModernClouds.startThinning`).
*   Fixed: 26.4's Improved Fog gave the whole fog the sky's blue, so the pale band at the horizon was gone. The fog keeps its own color, and only the
    edge of the land fades into the sky that is behind it (`TerrainFog.takeSky`).
*   No dark blue plane under the horizon where land fades out (P498), and with OptiFine's Fast or Fancy fog the modern fog ends at the real render distance.
*   1.13: the fog is no longer darkened by the light where the player stands (`Look113Client.withoutFogDimming`), at night and under trees.
*   Fixed: rain changed a boss's fog, which has its own distances.

# 1.9.5

*   [Examples](docs/examples/README.md): 25 small packs and mods that work as they are, each with a page and a zip (`tools/examples.py`).
*   Dialogs in single player open the real screen (`WorldPackSync.hasClient`): the local game's own player was taken for one without Core. The
    host of a LAN world too; a player without Core still gets chat.
*   A pack's own banner patterns in `banner_patterns` item components, `set_banner_pattern`, block entity `patterns` (`/modern setblock`,
    `/data`, today's templates) and the way back (`BannerPatterns.hash`, `idOfHash`): only vanilla's were known.
*   Sounds asked for by today's name play under this game's (`client.modernpacks.PackSounds.onPlay`): `/playsound minecraft:block.note_block.pling`.
    `/modern stopsound` stops them.
*   `/place structure` builds in any biome: the check of the column's biomes was still asked.
*   `/datapack report`: `backportcore/removed_recipes.json` is read; `trial_spawner/` is read by Tricky Trials Backport, or needs it.
*   No "Couldn't find resource table" warning for a loot table a pack or a backport has (P142, `PackLootTables.warnMissing`).
*   `/backporttweaks smithing` lists recipes with a template (data packs', mods').
*   Eating Animation (its 1.12.2 port): the stages of food and drinks are drawn from the resource pack's own picture of the item
    (`client.EatingStages`, `StagePainter`), so a potion or food keeps the pack's look while it is used. A pack with stages of its own keeps them.
*   Fixed: with F3 open the game could close (NullPointerException in `World.countEntities`): the mob counts are taken from a copy of the
    server's list (`presentation.client.MobCounts`).
*   Fixed: with Forge's start screen turned off (`enabled=false` in `config/splash.properties`, which PojavLauncher writes before every
    start) the Mojang screen after loading did not show: `PackScreen` took it for a pack's own start screen.
*   A mod's packet given to several players at once no longer disconnects friends in a world hosted from a player's own game ("refCnt: 0"):
    the host gets a copy (P471, `join.HostPackets`), so the host's game frees its own and not the one the others share.
*   Fixed: a data pack's banner patterns could be missing in a game that had run for a while, as were new map markers: Java had already compiled
    the list of all of them (P472).
*   Fixed: the tooltip of a banner or shield showed a raw key (`item.banner.mypack/sun.blue`) for a data pack's pattern: its name from the resource
    pack was looked for under the pattern's old file name (`PackBannerPatterns.Names`).
*   The `painting/variant` item component (`/modern give @s painting[painting/variant="mypack:sunset"]`), kept where Tricky Trials reads it.
*   No "P111 ... patch skipped" warning in a dedicated server's log: the method it changes only draws, and a server has none.
*   Players with Forge and without Core read Core's messages in words, not as keys (`commands.dialog.show.single`), and a dialog in chat has the
    text beside its items too.
*   Fixed: two dialogs that lead to each other (a menu, its page and Back) closed after four steps: dialogs are written into the one sent only
    four deep. Those still named below that go along in a table (`Dialogs.withNamed`).
*   ReplayMod: a replay pauses and changes speed again (broken since 1.4.4, issue 14). `ClientTicks.syncTimer` put the game timer back to
    50 ms on every frame; it now sets it only when the server's tick rate changes.
*   Android launchers (PojavLauncher, MojoLauncher, Fold Craft Launcher): the start's window shows there too (P470, `MainThreadStart`). They have one graphics
    context, so the game's own thread draws it, between two classes, resources or Forge steps; the bars and anvil never jump (`StartDrawer.ease`).
    Two starts in a row that end early turn it off for one start, and for good if that one gets through (`StartGuard`).
*   The music toast shows for every track the backports play: 26 of them had no name in the language files, and a track without a name got
    no toast.

# 1.9.4

*   The start of the game looks as the Forge of the version it looks like shows it (P361, `presentation.client.start`): 1.20.1 to 1.21.4's
    red window with the memory bar, progress bars, log and anvil, 1.21.5's without the logo, 1.17's plain Mojang Studios screen, 1.14's and
    1.16's lines of text, 1.13's white screen. Real memory, steps, mods and versions. Setting `lookAndFeel.forgeStartScreen`; a 1.12.2 look
    keeps Forge's bars. The look is saved for the next start, so a backport added or removed shows from the second start on.
*   A pack's or mod's own start screen is never covered (`PackScreen`): a changed `config/splash.properties`, a replaced logo, Forge picture or
    font, or a splash mod turns off Core's start and its Mojang screen after a load, which earlier versions showed after the pack's.
*   Fixed: with Multi-Core Chunks the game could close while exploring (ConcurrentModificationException in `DeferredPlacement.flush`): world
    generators on its worldgen thread queue placements while the server works through them. The queue has a lock now.
*   Other mods' dimensions with a light table of their own (the Erebus) keep 1.12.2's lightmap (`LightmapColors.ownLight`): 26.1's formula has no
    such table and left them nearly black.
*   Hardcore Darkness: 26.1's lightmap steps aside while it is on (`ModernLightmap.hardcoreDarkness`), as its changes are inside `updateLightmap`.
*   Mo' Bends: swimmers, crawlers and riptide spins are drawn by Core, as without it (P437, `pose.client.MoBendsPoses`). A swimmer at the surface
    counts as in the water until the feet are out (`Swimming.wet`).
*   ProjectE: EMC for the backports' items (`compat.ProjectEValues`), from ProjectE 1.21.1's defaults (`compat/projecte_emc.txt`). Recipes give
    the rest, now with those of the smithing table and Village & Pillage's saws.
*   A data pack's resource packs come from Modrinth without a click: setting `textures.downloadResourcePacks` (Always, Ask, Off; Always is the
    default) in place of `dataPackResourcePacks`, whose Off is kept. A server's entry decides for its own packs, as in 1.12.2. A pack that the
    player turned off is only offered (`backportcore/resource-packs.txt`).

# 1.9.3

*   Fixed: Thaumcraft 6's Thaumonomicon was empty over its background with any backport that brings 1.20.5's menus. The menu blur turned
    the depth test off and left it off; the book draws its map over the stored depth (`GL_GEQUAL` at z -200). The background now leaves
    the depth test as it found it.
*   Fixed: JourneyMap 6's right-click menu was an empty black box. A list that a mod draws under a translation, with a background of its
    own, is no longer clipped and covered as a list screen is.
*   Fixed: a loot count of 0 ended the item's functions, so Looting (`looting_enchant`, `enchanted_count_increase`) and an added
    `set_count` never raised it in a data pack's table ("0 to 1, and more with Looting").
*   Mojang's sounds: the effects are downloaded first and read as soon as they are in; the music, about half of the size, comes last and
    is read once the game menu is open or no world is.

# 1.9.2

*   Forge: files copied in the file manager are added to the Data Packs screen with Ctrl+V (Cmd+V on a Mac). They are read with Java's own
    clipboard; the Windows message hook of 1.9.0 stays gone. Cleanroom still takes dropped files too.
*   New setting `lookAndFeel.darkTitleBar` (off by default, Windows only): a dark title bar on the game's window. It is the player's choice;
    1.4.5 to 1.9.0 read Windows' app mode from the registry, which CurseForge's policy forbids.
*   Fixed: thousands of advancements under one root ended in a StackOverflowError as a world loaded (P360).
*   Fixed: data pack tags that name each other optionally were refused as a loop.
*   Fixed: an edited structure pack was only read after a restart; `/place structure` finds structures that no set names; a negative start
    height counted from the ground is kept.
*   Fixed: the saving screen could show a GUI's pictures in place of the panorama.
*   Fixed: a screen that a mod draws over the HUD was only blurred, without its gradient.
*   Fixed: a mod's entity search in a box wider than anything loaded froze the game (P336).
*   Fixed: the game froze when a sound's file could not be opened (P273): the sound thread read it for ever, and the next sound waited
    for that thread. Such a sound is now skipped, with a line in the log.
*   Fixed: JourneyMap 6 failed in every world with several backports installed, which add map markers (P274): it cut their icons out of vanilla's
    sheet of 16, failed at start-up, and then built its minimap without end.
*   Fixed: JourneyMap 6 showed blank pins for animals and zombies with Game Drops and for villagers with Village & Pillage, and scraps
    for the faces of horses, wolves and mooshrooms (P275). It is given the renderer, model and texture that have the face.
*   Fixed: without Mojang's newer sounds downloaded, no music started under water, in swamps and in the deep dark, and the wait for the
    next track began again each time: Core "played" music whose files are not there. 1.12.2's music plays there until they are.
*   Since 1.21.6 the next track starts while the game is paused too (Music Frequency). Before, only the track playing went on.
*   Fixed: in a data pack's world with Dynamic Trees, the pack's trees stood in Dynamic Trees'. Where its biome list grows its own
    (`cancelvanilla`), a pack's trees and big mushrooms now place nothing, its cacti too unless `vanillaCactusWorldGen` is on, and its huge
    fungi where Dynamic Trees - Backport grows the Nether's forests. Biomes Dynamic Trees leaves alone keep the pack's trees. New chunks only.
*   Mojang's sounds are downloaded when the game starts, without asking. The setting is now `assets.downloadSounds` (ALWAYS, ASK or OFF;
    default ALWAYS) in place of `assets.sounds`, whose ASK every config had saved; an OFF there is kept. A download that fails at the main
    menu is tried again in the world, and chat says so if it fails there too. A downloaded file is opened when it plays, not when the
    sounds load: reading 3,562 new files' sounds again took 15 s with the game standing still.
*   Fixed: with an old Java 8 (8u51 of older launchers) no sound was downloaded at all: it does not know the authority that signs the
    certificate of Mojang's server (DigiCert Global Root G2). Core brings that one, for this download only. A file whose connection
    is lost is tried three times.
*   The active effects beside an inventory go compact (32 wide, icon only, name and time on hover) while JEI's or HEI's item list is
    shown, as modern JEI has vanilla do (`compactInventoryEffects`, by Forge's `ScreenEvent.RenderInventoryMobEffects`). The wide
    backgrounds right of the inventory left holes in JEI's list, often most of its first rows. `compat/InventoryEffectsJei` hands
    Core the list's state (`InventoryEffects.itemListShown`, from `IIngredientListOverlay.getVisibleIngredients`) and JEI the compact
    backgrounds as extra areas, so the list's layout never depends on itself (modern JEI's `InventoryEffectRendererGuiHandler`).
*   1.12.2's effect column left of the inventory (the 1.12.2 inventory look) is handed to JEI as extra areas too, so JEI 1.12's
    bookmarks keep clear of it.
*   Setting `lookAndFeel.inventoryEffects` (Look & Feel page, inventory section): AUTO (above), RIGHT (full width even beside
    JEI's list), COMPACT (always icon only), LEFT (1.12.2's column, and the creative inventory moved right for it, in any look) or HIDDEN (none; the inventory
    stays centered). Client self-test `ClientEffectsTests` covers each.

# 1.9.1

*   Fixed: the game quit silently at launch on some launchers (GravitLauncher's), and crashed at launch with Essential installed.
    Core no longer touches Mixin unless Alfheim or Phosphor is installed, and then uses Mixin's own loader (P127).
*   Fixed: with Multi-Core, waterlogged blocks and data pack biomes made during worldgen sent their packets from the worldgen thread,
    which could break other mods' packets. They are now sent from the server thread.
*   Faster under water. The brightness of every floating speck was worked out again on each frame, a third of the frame's time there; it is
    now kept for the tick (`LightShapes`). In a test ocean 370 frames a second became 560.
*   Still water with nowhere to flow stays still when a block next to it changes (P272, `waterlog.CalmWater`), as since 1.13. It turned into
    flowing water and back each time, and every client near redrew the chunk sections around it: growing kelp did that all the time.
*   Less memory for worlds with many jigsaw structures (villages, trial chambers). Saved pieces share their pool element, and are
    saved shorter. A two-hour, four-player world after a restart: 213,903 pool elements down to 1,606.
*   A world saved with 1.9.1 should not be opened with 1.9.0: jigsaw structures not built yet would be placed at the world origin.
    Worlds saved with 1.9.0 load in 1.9.1.
*   Resource packs made for 1.12.2 retexture the backports through other mods' folders for the same blocks: Future MC's barrel, smoker,
    loom, lectern, smithing table and composter show on Village & Pillage's (also Oe, Greenery, Deepslate, Blackstone and Leatherworks).
    A pack's own files for the backport still win.
*   Modern resource packs replace the backports' sounds: newer songs and discs, and newer block and mob sounds. Before, only sounds
    1.12.2 already had were replaced.
*   Fixed: with Phosphor and a mixin loader other than MixinBooter or Cleanroom (RLCraft's and Dregora's FermiumBooter, MixinBootstrap,
    Phosphor's own), Core could not switch Phosphor off, and Caves & Cliffs then kept the whole world at y 0-255. Phosphor's config
    plugin now turns its mixins down itself (P127). FermiumBooter with Phosphor alone crashed at startup; with Core it no longer does.
*   Fixed: a player pressed against a wall who mined the block at their feet could be forced to crawl in the open. The room to stand is now
    checked with the same small clearance as in 26.4.
*   Fixed: with the 1.20 creative menu off, the copper sword was in the Tools tab. It is in Combat.
*   Resource packs' shaders for every version from 1.13 to 26.4. A pack replaces some of its version's shader files and leans on the rest; Core
    now has files of its own that do the same work (`assets/backportcore/shader_files`, written by `tools/shaders/write_shaders.py`), for 12
    versions from 1.17 to 26.4; the files of 1.13 to 1.16 are 1.12.2's own. 1.9.0 downloaded Minecraft's client from Mojang for them.
    `downloadVanillaShaders` is gone, and `backportcore/vanilla-shaders` in the game folder is no longer used.
*   Screen effects in the older form (`shaders/post`, 1.13 to 1.21.1) replace `creeper`, `spider`, `invert`, `blur` and `entity_outline`, as
    `post_effect` files already did.
*   Fixed: packs for 1.20.2 to 1.20.6 got the shader files of 1.21.1, and packs without a version got those of 1.17.
*   Fixed: without GLSL 1.50, shaders that read faces from a buffer (clouds since 1.21.6) were not translated.
*   The dark title bar is gone (Core 1.4.5 to 1.9.0, Windows only). It read Windows' app mode from the registry, which the same policy forbids.
*   Files can no longer be dropped on the Data Packs screen on Forge, only on Cleanroom. It took a Windows message hook
    (`SetWindowsHookEx`), which virus scanners may flag. The pack folder button does the same.
*   Security: a data pack's file path sent by a server is ignored (`PackResourcesClient.fromElsewhere`). A hostile server could have made the
    game open a network share, which can send a hash of the player's Windows login there.
*   Fixed: loot, functions and data pack recipes that give wood blocks with bark on all sides (`oak_wood`, `stripped_oak_wood` and the other woods)
    gave nothing. Core's table knew them only by a name 1.12.2 never had. They are now Update Aquatic's items.
*   Mojang's sound and music files are no longer in Core's jar (1,081 files). Core downloads them from Mojang's own servers after the player
    clicks a chat message (`assets.sounds`: ASK, ALWAYS or OFF). Only files the installed backports use and do not bring themselves, each checked
    against Mojang's SHA-1, kept in `backportcore/assets` in the game folder. The launcher's own assets folder is used when it already
    has them. While a file is missing, its sound plays as 1.12.2's, or not at all where 1.12.2 has none. Dedicated servers download nothing.

# 1.9.0

*   **Data packs' world generation**: dimensions, dimension types, biomes, noise settings, density functions, surface rules, carvers, features and
    presets, in the forms of 1.18.2 to 26.4 (biomes and features of 1.16 and 1.17 too), generated as 26.4 does from the same seed
    (`worldgen.pack`, P473; P192 before 1.9.5). Worlds no pack changes generate as before. docs/DATA_PACKS.md lists what is not as in 26.4.
    *   Packs' dimensions are reached with `/execute in`, functions and portals, and have their own height, light, sky, fog, clouds, sounds, rules
        and timelines. Packs' biomes are known to `/locate biome`, `/fillbiome`, `/execute if biome`, predicates, loot and advancements.
    *   Packs' `world_preset` and `flat_level_generator_preset` are offered on Create New World, and to servers as `level-type`.
    *   Players with Core are told the dimensions and biomes of the server's packs as they join.
    *   Room for 65,000 biomes: packs' get numbers past 255 without another mod (patch P260). Chunks keep a similar biome where this game looks,
        for players without Core and for worlds that lose it. Worlds move to and from Roughly Enough IDs and Just Enough IDs with their biomes.
        The numbers are kept in `backportcore/biome_numbers.json`, so `level.dat` stays readable for a game without Core.
    *   No block is added for it: the nearest installed one stands in for a block 1.12.2 and the installed backports lack.
    *   `dataPacks.worldGeneration` turns it off. `dataPacks.existingWorlds` lets a pack change the Overworld, the Nether or the End of a world that
        has chunks of it already.
*   Data packs whose items need a resource pack that is not on are named in chat and in the log (`datapack.PackResources`), and a click gets the
    resource pack and turns it on: from `resourcepacks`, from the data pack itself, or from Modrinth, by the data pack file's SHA-1.
    `textures.dataPackResourcePacks`: ASK (default), ALWAYS or OFF. Nothing is asked or downloaded before the click.
*   Structures of packs made for 1.18 to 26.2 have their ground (`terrain_adaptation`) in packs' dimensions again: up to 26.2 the game added it
    to every noise setting itself, from 26.3 the setting names `beardifier`. A Deeper Dark ancient city hung in its cave.
*   Advancement titles and descriptions, book pages and signs of packs show the `fallback` of a translation nothing has; they showed its key.
*   `/tp` with `~` or `^` sends a player the offset, as today, so that one a function repeats each tick no longer holds them in place or makes the
    view jump (P270). A player who is in a block already may move on in it (P271), as today: packs sink players through a floor that way.
*   Players without Backport Core can join a server whose packs add enchantments, blocks or anything else: unmodded 1.12.2 clients, Forge and
    Cleanroom clients, and older Cores (`join.ClientViews`, P200-P203). They see the nearest vanilla blocks, items, mobs, sounds and pictures, and
    pack enchantments as lines on the item with its glint. What they hold, move, trade, enchant or rename stays the real thing on the server,
    in creative mode too. Nothing changes for players with the same Core. When another mod does need the client, the refusal lists the mods to
    install with their versions.
    Pick block in creative mode gives them the pack's block, clicks reach what is behind a display, pack songs are heard by name, and trims,
    songs and pack banner patterns are lines on the item.
*   Pack files that functions and advancements ask for many times a tick (predicates, item modifiers, structure tags, number providers) are read
    once until `/reload` (`PackFiles`). Each ask went to the disk: with 23 packs the server fell seconds behind.
*   Data packs load many times faster (`PackFolders`): opening a world, `/reload` and starting the game each read the packs' folders once, with
    several threads, in place of asking every pack for every file. With 23 packs (1,400 advancements, 1,660 functions, 8,900 structure
    templates) a server starts its world in 4 seconds in place of 44, and `/reload` takes 2.5 in place of 69, which had timed out every
    player. The blocks each template uses are remembered in the world's `backportcore/cache`.
*   Packs with very large structures no longer fill the memory as their world opens (`StructureNames`): a template's blocks are counted as the
    file is read. Several threads held whole files of 14 MB, and a world with The Backrooms never finished opening with 5 GB.
    Templates kept for later take 12 bytes a block in place of 50.
*   `NewWorldPacks.biomes` lists a pack's biomes, for Caves & Cliffs' Customize screen. A Caves & Cliffs world set to Large Biomes or Amplified
    there keeps that choice when packs make its Overworld; it became Normal.
*   `/locate biome` lists Village & Pillage's `bamboo_jungle_hills` as `minecraft:bamboo_jungle`, which 1.18 made it part of.
*   Create New World copies zipped packs into a world when the game's folder is a link ("holds a file outside itself", Java 24 and later), and
    the Data Packs screen leaves no `backportcore/unpacked` folders beside the zips dropped on it.
*   Superflat worlds follow 26.4 (`worldgen.FlatWorlds.modern`, `FlatPresets`). New worlds only: a superflat world made before keeps its preset
    code and everything it had.
    *   The nine presets and the default list today's structures: strongholds in the default world; pillager outposts, ruined portals, mineshafts
        and lava lakes in Overworld; shipwrecks and ocean ruins in Water World. The preset list and the customize screen give the new codes.
    *   Villages, outposts, strongholds, temples, igloos, monuments, mineshafts, shipwrecks, ocean ruins and ruined portals stand where 26.4 puts
        them for the seed, and `/locate` gives its coordinates. Villages of the same seed are 26.4's, house for house.
    *   The world spawns at 0, 0 (it was up to a thousand blocks away), and in The Void on the platform.
    *   No desert wells, fossils or dungeons, and snow lies on cold presets with decoration, as today.
    *   Slimes come at today's rate in slime chunks (1.12.2 took three of four away), also on the ground of Overworld, Desert and Snowy Kingdom.
    *   A preset code can list newer structures by name (`trial_chambers`) and data packs' sets by id (`somepack:towers`). Data packs' structures
        stay out of the presets that do not list them.
*   Water in other mods' block and item models (sinks, baths, tanks) takes the biome's water color where the water texture is today's gray one
    (`render.client.WaterTint`, P214). It was gray with Update Aquatic or a modern resource pack.
*   Less work a tick in new land: packs' biomes are worked out once for the terrain and the server (`ChunkBiomes.Shared`), structures ask for
    their neighbors once, and light reads block palettes without reflection calls.
*   `/locate structure #minecraft:mineshaft`.
*   **Songs**: a pack's `jukebox_song` is a song of its own, and any item with `jukebox_playable` plays it in a jukebox (`mechanics.Jukeboxes`),
    from `/give`, loot or a recipe: its own sound, length, comparator output and name, hoppers, several jukeboxes at once. It was only
    possible to change a disc already in the game.
*   **Screen effects**: resource packs' `post_effect` files and their shaders (1.21.2 to 26.4) run, and all of a player's effects show at once, in
    order, with `minecraft:end_of_frame` first. One showed at a time, and only with 1.12.2's shaders. Packs can replace `creeper`, `spider`,
    `invert`, `entity_outline` and `blur` (`client.posteffect`, P193).
*   **Core shaders**: resource packs' `shaders/core` files for 1.17 to 26.4 run around 1.12.2's own drawing: blocks, mobs, items, particles,
    text, GUI, sky, clouds, lightmap, outlines and the rest (`client.posteffect.CoreShaders`, P194). Off with an OptiFine shader pack.
    Shaders the driver refuses are logged once and left out; without GLSL 1.50 they are translated to 1.20.
*   The shaders vanilla has of its own are not in Core's jar: the first time a pack needs them, the version it is for is downloaded from Mojang's
    server and checked (`client.posteffect.VanillaShaders`; off with `downloadVanillaShaders`).
*   **Items of data packs look like themselves**: item models picked by `item_model` and `custom_model_data`, from 1.14's `overrides` to
    1.21.4's `items/` definitions (all node types, properties and tints), in hand, menus, frames, on the ground and on heads
    (`client.modernpacks.PackItems`, P195). They showed as the paper or stick they are made of.
*   **`equippable` and `glider`**: an item with them is worn in its slot, goes on by right click, shows its equipment asset (armor, wings, dyes,
    trims, camera overlay) and glides, in any slot it names (`worn`, P196).
*   The rest of `equippable`: on other mobs by right click, off again with shears, by dispensers, picked up by mobs, `allowed_entities`
    everywhere and `damage_on_hurt`. `body` and `saddle` slots for every mob, with their looks on horses, llamas, wolves and pigs; babies'
    own armor layer and `trim_overrides` (`worn.AnimalGear`, `worn.client.GearLayer`).
*   Trim patterns and palettes of 1.21.2 and later packs are found where those versions keep them.
*   Crumbs of an item with a pack's model are that model's. An item definition with an error draws the missing model, as in 26.4 (P195).
*   Today's syntax works in chat's `/give` and `/time` with Update Aquatic Backport too. Its own versions of the two were left out.
*   A lore line that is a translation key shows its text, in its color. Lists of plain and styled lines written in a command
    (`[{text:"a"},"b"]`) keep the plain ones. Players without Core get such lines in the server's words.
*   `!equippable` and `!glider` take an item's own off: such a helmet is not worn, such an elytra does not glide.
*   `/reload` reads packs' structure templates (`.nbt`) again, as in 26.4.
*   F3's "Post Effects" line (26.4) in place of "Shader:".
*   Data packs' structures are built in 26.4's order (`structure.StructureSteps`): each in the decoration step its file names, in registry
    order, before that step's features. Trees, plants and snow come after them, so no tree stands inside a house and no leaves are left in
    its rooms. In Caves & Cliffs worlds they go into the chunk as its terrain is decorated (`StructureSteps.stamp`, `DecorationRegion`); in
    other worlds they are built after 1.12.2's lakes and before its ores and trees. New chunks only. The family's own structures and worlds
    without packs generate as before; in a dimension a pack generates they are built in their step too. The whole order, point by point: docs/STRUCTURE_PARITY.md.
*   Pieces of data packs' structures are placed as 26.4 places them: `capped` processors (suspicious sand and gravel), `block_entity_modifier`
    (`append_loot` and the rest: chests a rule fills had no loot), `tag_match`, `all_of`, `any_of`, `not` and `height_match`, `rottable_blocks`, any
    tag in `protected_blocks`, `gravity` on its own heightmap, `override_liquid_settings`, and water flowing into a piece's blocks from beside. Paths lie on the
    ground from before anything was built or grown, not on a tree or a house. A container's loot seed comes from the world and its place.
*   Paths of packs' villages no longer lie on treetops (Towns and Towers' jungle village), also with `/place structure`. Rules also match blocks of older
    structure files by today's names: its streets have their grass patches again.
*   A structure's dirt path right under a tree that grew after it becomes dirt, as in 26.4. New chunks only.
*   Each structure of a set has its own `terrain_adaptation`; the first one's was used for all.
*   Without Fluidlogged API, waterlogged blocks no longer start to leak each time their chunk loads. As in 26.4 their water waits for a change
    beside them, and water still flowing when a chunk is saved goes on when it loads. An ancient city's waterlogged sculk sensors made streams.
*   `Waterlogging.flow(world, pos)`: lets a block's kept water flow out at once and keeps the block. Caves & Cliffs Backport's fluid updates use it;
    they replaced waterlogged stairs in aquifer pools with water.
*   When two drop-in packs have the same file, the later pack's is read, as in today's game. The first one's was, so a pack that overhauls
    another (Dungeons and Taverns' add-ons) had its changed pools, templates and features ignored, and jigsaw layouts came out different.
*   Data packs' banner patterns show their own picture (`<ns>:textures/entity/banner/`, `shield/`) and name (`translation_key`), and trims the
    name their `description` gives. `BannerPatterns.file` is the 1.12.2 file name of an `asset_id`.
*   Fixed: a lead held by a mob (a wandering trader's llamas) was often not drawn: when the mob on it was seen before its holder, or after the
    player had gone more than 80 blocks away and come back. Leads on fences and other players' too.
*   Fixed: item frames and paintings of data packs' structures faced the wrong way and fell off, and every painting was Kebab. `/summon` reads
    today's `Facing`, `block_pos` and `variant` too. Two frames can share the block in a corner, `Invisible` frames show only their
    item, and `Fixed` ones cannot be broken (P191). Frames on floors and ceilings need Update Aquatic Backport.
*   Blocks of data packs' structures, `/setblock` and `/fill` keep more of 26.4's block states: the upper half of doors (an open door with its
    hinge on the right could become two lower halves), piglin heads on walls, double chest halves, glow lichen and resin clumps on ceilings,
    buttons on floors and ceilings.
*   Block entities keep all of 26.4's data: `custom_spawn_rules` and lone delays and counts of spawners, chiseled bookshelves' books, crafters'
    disabled slots, pots' sherds, sign backs and wax. What 1.12.2 cannot use is kept and shown by `/data`. Family items go by their `minecraft:`
    names there (`minecraft:trident`).
*   `/summon`, `/data` and packs' structures read 26.4's names for mobs' data: villagers' experience, gossip and restocks, zombie villagers'
    trades, drowned and stray conversion, anger and its target, raid captains, homes (`home_pos`, `home_radius`), leads on mobs of new chunks,
    donkeys' and llamas' chests, TNT's `explosion_power`, thrown tridents, phantoms' `size`, `invulnerable_time`.
*   `/summon`, structures and selectors know every boat of 26.4 by its id (`minecraft:cherry_boat`, `minecraft:spruce_chest_boat`); all six old
    woods were oak and the others unknown. Boats with chests take a `LootTable`, leads on boats are read.
*   Core's own copies of modern blocks keep leaves' `persistent`, saplings' `stage`, the target's `power`, deepslate redstone ore's `lit`, and
    water in heavy cores and hanging roots. Core's deepslate redstone ore glowed all the time, and its heavy core was as big as a full block.
*   Fixed: of a mob's several modifiers on one stat, as packs of 1.16 to 1.20.6 write them, only the last one counted. `/summon` takes a horse's jump strength.
*   Fixed: fireballs, wither skulls and splash potions made by `/summon` vanished at once. Items keep their `Owner` and `Thrower`.
*   Structures' mobs no longer log "Ignoring unknown attribute".
*   Self-test group `details`: every block state, block entity field and entity field of 26.4 placed by a structure and by a command, read back
    and compared. `details/accepted.tsv` lists what 1.12.2 cannot hold, with the reason.
*   Fixed: leaves that structures and commands mark `persistent` decayed. New chunks only.
*   Fixed: red beds, empty chests and other such blocks of data packs' structures were invisible in Caves & Cliffs worlds until used. New chunks only.
*   Fixed: the F3 screen said "Outside of world..." below y 0 and above y 255 in Caves & Cliffs worlds, and left out the biome, light and difficulty.
*   Create New World has today's Data Packs button and screen (`datapack.client.DataPackScreen`): Available and Selected
    lists, arrows, order, search and Open Pack Folder. Packs put in that folder go into the new world and work from its
    first chunk. The packs in `config/backportcore/datapacks` are listed too and can be turned off for one world.
    Re-Create brings the old world's packs along. Files dropped on the window are added after a question (on Forge only on
    Windows), and the keyboard picks and moves rows as in today's game.
*   A world's own packs bring everything a pack in the config folder does, with no restart: new enchantments, recipes for
    blast furnace, smoker, campfire, stonecutter and smithing table, paintings, trims, banner patterns, animal variants, songs, loot modifiers,
    Ore Dictionary names and the newer blocks of their structures (`datapack.WorldEntries`). All of it goes when the world closes, and
    numbers stay the same in the save. Players who join a server get it from the server and need no packs of their own.
*   Quitting to the title no longer freezes the game now and then. A 1.12.2 bug: the client waited for a server that had
    already stopped (`mechanics.QuitHang`).
*   A world's own packs add their structures when the world opens, with no restart. A world that turns a global pack off
    loses its structures, tags and crafting and smelting recipes too; the next world has them again.
*   No air gap when a block goes into or out of water: kelp, seagrass, stairs and every other waterlogged block showed
    dry for a few frames until the server answered, when placed and when broken. A break the server refuses no longer
    leaves the block dry on that player's screen. Core's own waterlogging; Fluidlogged API handles its own.
*   Chests and barrels in packs' structures fill when their loot table is a backport's: shipwreck, ocean ruin, village,
    outpost and archaeology tables by today's `minecraft:` names. They were empty. Unopened ones already in a world fill too.
*   Mobs in packs' structures: the backports' mobs (pillagers, vindicators, cod, allays) by today's names, 1.16 to 1.20's
    attribute names, and a villager's or zombie villager's profession. They were left out, or rolled at random.
*   Mob spawners in packs' structures spawn the mob the file gives. Today's `SpawnData` left them empty.
*   Packs' villages find vanilla's villager, cat, iron golem, animal and decor pieces, and its street and farm processors.
*   Enchanted books of the backports' enchantments show the mod they come from, in JEI's `@` search and mod name line
    (P190, `enchantment.EnchantmentOwner`). Their ids stay `minecraft:`.
*   Packs' own features are placed in jigsaw structures and by `/place feature` (`structure.DataFeatures`): block columns
    and piles, simple blocks, overlays, sequences and random selectors, with their placement. Pillars and foundations
    in packs' structures reach the ground.
*   A structure's chest halves keep the file's `type`: pairs join and side-by-side singles stay apart (with Update
    Aquatic Backport).
*   Modern entity NBT: `attributes` and `drop_chances` carry over.
*   Supplied leaves and the light block hold water.
*   Packs' loot tables for the family's own mobs work: the warden, ravager, hoglin, drowned and the rest drop what
    `minecraft:entities/<mob>` says, as 1.12.2's mobs did already.
*   Loot numbers read `storage`, `score` and 26.3's arithmetic, choices and number files. They were 0, so Mob Heads and
    Mine Treasure never dropped anything.
*   Loot conditions read 26.3's `int_value_check`, `float_value_check`, `match_block` and the id of a predicate file in place of
    a condition, and `block_state_property`; loot functions read `filtered` and the id of an item modifier file, and
    `set_contents` and `modify_contents` fill bundles. `this` in a
    block's table is the player who broke it, also in a table it points to, which had lost the tool as well; in a
    container's table it is the player who opens it.
*   Entity predicates read every 26.x key with its namespace (`minecraft:entity_type`), which were false, and the tests
    `movement`, `movement_affected_by`, `periodic_tick`, `entity_tags`, `slots`, `components` and `predicates` (variants and colors),
    `type_specific/cube_mob`, `raider` and `sheep`, and the flags `is_in_water` and `is_fall_flying`. A baby zombie is a baby.
*   Biome tests in loot, predicates and `/execute if biome` know the biome at the block's height (lush caves, deep dark,
    Caves & Cliffs' 3D biomes), not only the column's.
*   Numbers in a pack's `custom_data` take the smallest NBT type, as today's game stores them, so `custom_data~{treasure:1b}`
    matches; `/data` walks into `custom_data` (it was one string).
*   `/summon`: riders (`Passengers`) by today's entity names, and equipment made of a wooden button, pressure plate or trapdoor 1.12.2
    has only in oak. A block's `CustomName` keeps its color.
*   A data pack's `minecraft:entities/player` loot table drops when a player dies (1.12.2 never read one), and `/loot ... kill`
    takes players and armor stands: nothing without a pack's table, not "has no loot table".
*   The recipe book no longer empties when a data pack is switched on or off until the next recipe is unlocked, and its
    search finds recipes again; in a local game it also takes over the server's unlocked recipes, whose ids may have moved.
*   A player with a world data pack's recipes unlocked could not be sent them on a dedicated server (client-only methods).
*   Data packs' spawn eggs by today's names (`minecraft:dolphin_spawn_egg`) are 1.12.2's egg with that mob in it, and
    `turtle_scute` is Update Aquatic's scute: some 50 of BlazeandCave's advancement icons were barriers. Also in loot,
    recipes and commands (`structure.ModernItems`).
*   Data packs' location tests on structures: a structure tag (`#minecraft:village`, `#minecraft:mineshaft`) was true
    everywhere, so advancements such as Advancements+' "They're the Villagers!" came on joining a new world. It is now
    true only where a piece stands. The family's and packs' own structures are tested too, and village types and
    temples are told apart (`locate.StructureLocate.inside`, `isInside`).
*   `/execute if predicate` tests the world and place the command runs in. From the console, a command block or a
    function with no entity, location, time and weather tests were always false. A selector's `predicate=` now tests
    where each entity is, not where the command runs.
*   Players' NBT has today's `warden_spawn_tracker` (from the Wild Update Backport; 0 before the first warning). Warden
    With Loot's "1/3 Death" advancement no longer comes on joining a new world.
*   `/place template` finds vanilla's village pieces, and structures' mobs with today's attack knockback attribute no
    longer log a warning.
*   A window title set by another mod stays (Custom Window Title, or any mod that names the window): Core's 1.15.2 title
    now only replaces the game's own (`presentation.versions.TitleOwner`).
*   Data pack structures: `terrain_matching` pieces taller than one block no longer come apart. Each block of a column
    stood on the one placed before it, with growing gaps (the palisade of Dungeons and Taverns' pillager outpost);
    the ground's height is now read before the piece is built (`structure.JigsawPiece`).
*   Iron golems no longer spin in place in deep water. Mobs that cannot swim path along the water's floor (P184,
    `entity.WaterFloorPath`), and golems step up whole blocks, both as in today's game, so they walk across and out.
*   Iron golems fight as soon as today's do (P185, `entity.GolemFight`). They hit back wherever their village is (1.12.2's
    ignore everyone outside 0.6 of its radius, 19 blocks from a small one's middle) and also at a player a wall hides; they
    find the next monster in some 5 ticks instead of 30 and more, and the second between their blows runs on between fights.
*   Mobs walk through open doors (P186, `entity.DoorPath`): 1.12.2's path search took an open door's upper half for a closed
    one, so a zombie that cannot break doors stood in front of an open house.
*   Doors that open by hand are wooden doors to mobs, as today's (P187, `entity.HandOpenedDoor`): zombies break copper doors
    on hard and villagers open them, once the mod that adds the door marks it. Iron doors stay shut.
*   Placing the last armor stand or block of a stack counts in its `minecraft.used` statistic (P183); Armor Stand Arms
    never saw a stand placed from a stack of one, nor any in creative with one in hand.
*   `/fillbiome` sends only the biomes (`mcfunction.BiomeNetwork`), as today's game does. It sent whole chunks again, and
    the client lost what other mods keep in them, such as Fluidlogged API's water.
*   A scoreboard objective with no scores shows its title in the sidebar.
*   `/execute as <entity> run ...` answers whoever ran it, not the entity (`[Cow: Displaying particle ...]` in chat).
*   Objective and boss bar names in command feedback keep their color to themselves, and objectives show their real name
    on hover. `/data` answers in today's words.
*   `/datapack list` shows a pack's description with its colors and fallback text.
*   Advancement tabs whose background is a block texture by today's name (`block/piston_side`, `block/oak_planks`;
    BlazeandCave's Redstone tab and others) no longer show the missing texture. A last resource pack
    (`client.modernpacks.ModernNamesPack`) answers today's `textures/block/` and `textures/item/` paths with 1.12.2's
    file or a backport's, read through the resource manager so a player's pack still changes it.
*   Data pack text no longer shows vanilla names as raw keys (`enchantment.minecraft.looting`,
    `item.minecraft.enchanted_book` in BlazeandCave's reward messages). Today's item, block, entity, enchantment,
    effect, potion, color, profession and biome keys are in the language table with this game's names, in the language
    in use (`mcfunction.text.ModernKeys`).
*   Dark title bar on Cleanroom 0.7 (LWJGL 3's SDL window; lwjgly has no `getWindow` or `display_impl`), which logged
    `NoSuchFieldException: display_impl` at every start.
*   VeinMiner now mines the whole vein. Pack tick functions run after the tick's queued tasks, where a client's dig
    packet breaks the block, and before the worlds tick (`ModernFunctions.Ticker`), as today's game runs them. They
    ran at the tick's start, so the drop had already aged a tick and `@n[type=item,nbt={Age:0s}]` found nothing.
    Entity predicates also read 26.x's `minecraft:type_specific/<type>` keys (VeinMiner's sneak setting).
*   **Today's commands in chat without `/modern`** (`mcfunction.TopLevelCommands`). The engine's commands 1.12.2
    lacks (`/bossbar`, `/damage`, `/data`, `/fillbiome`, `/forceload`, `/item`, `/loot`, `/place`, `/return`,
    `/schedule`) are top-level commands with today's permission levels and completion; a name another mod's command
    has is left to it (logged once). Vanilla's own `/execute`, `/scoreboard`, `/summon`, `/give`, `/kill`, `/fill`,
    `/setblock` and the rest run 1.12.2's syntax first, exactly as before; when 1.12.2's rejects a line it could not
    read, today's engine tries it (chat, command blocks, 1.12.2's functions). Completion adds today's suggestions.
*   **Trim recipes in JEI/HEI** (`smithing.TrimRecipes`, `smithing.client.jei.TrimPages`): each template's trim page
    now lists data pack trim materials too, a 1.21.5+ material through the items the pack's functions, recipes or
    loot tables give its `provides_trim_material` component (Color Splash), and the result always matches the three
    inputs shown. The pages come from a recipe registry plugin, looked up when asked, so materials read after JEI
    starts are there and `/reload` refreshes the items.
*   Armor trimmed in a data pack's material no longer shows the missing texture as an item. The client stitches its
    item atlas before load complete registers pack materials, so it now reads the packs' palettes from their files
    for the stitch (`PackTrims.packPalettes`), and any palette still not stitched is drawn as a white overlay in the
    material's color.
*   **Data packs** (`docs/DATA_PACKS.md`): loot tables (P142), recipes, tags, advancements (P143), predicates and item
    modifiers from packs of any version 1.13 to 26.x. Criteria 1.12.2's triggers cannot express go to
    `backportcore:modern`; backports fire today's triggers through `ModernTrigger.handles` and `advancement.ModernTriggers`. Core fires
    `lightning_strike`, `filled_bucket`, `ride_entity_in_lava`, `fall_after_explosion` and
    `player_generates_container_loot` itself. Criteria of 1.12.2's own triggers with tests it cannot hold (player
    statistics, `looking_at`, entity and structure tags) are tested by Core from the same moments.
*   A data pack's loot table now replaces the whole table, as today's game does: `dataPacks.keepFamilyLootAdditions`
    defaults to off. The setting is new in 1.9.0, so no released config holds the old default; a 1.9.0 test build's
    config keeps whatever it wrote.
*   **Today's recipe order** (P144, `recipe.RecipeOrder`, setting `recipes.modernRecipeOrder`, server, off). When two
    crafting recipes fit the same grid, `CraftingManager` picks the first by id, path then namespace, as 26.x's
    `RecipeManager` does. Off keeps 1.12.2's pick (first registered).
*   Supplied blocks' recipes are built by the data pack recipe reader (`PackRecipes.crafting` with a
    `PackRecipes.Resolver` for the table's names): the same 295 recipes as before. Pack and supplied recipes pass
    JEI/HEI 4.16's crafting checks (self-test).
*   Real packs (BACAP, Smelting Plus, Players Drop Heads, Towns and Towers, Explorify): 26.3's block states
    (`{"id", "properties"}` or a bare id) in processor lists; vanilla's 40 processor lists ship in Core
    (`data/minecraft/worldgen/processor_list`); a `pack_format` of `94.1` reads as 94, as today's game does.
*   `/test`: a world pack written while the server runs (Save Structure's tests) is found again; 1.8.0's pack list kept
    the world's packs from when it first read them.
*   **Ender pearl stasis chambers** (P180, P181, `pearl.ThrowableHooks`, `pearl.EnderPearls`, `pearl.PearlTickets`).
    Thrown projectiles now run their blocks' `onEntityCollision` after they move and pass through blocks without a
    collision box (from a 1.16.2 backport), so Update Aquatic's bubble columns carry an ender pearl up and hold it
    there. With a 1.21.2 backport: gravity and drag come before the move (a pearl sinks in water at 0.12 a tick, not
    0.15); a pearl keeps its owner's UUID and finds the owner in any dimension; landing teleports the owner from any
    dimension (with the 5 damage, even through the dimension change); a dead owner's pearl vanishes only under
    `enderPearlsVanishOnDeath`; a player's pearls leave the world with the player on logout and server stop and come
    back on login (saved in the player's data); and a pearl keeps the 3x3 chunks around it loaded, and its dimension,
    while its owner is online (one Forge ticket per pearl, released 40 ticks after the pearl last renewed it).
*   **`/posteffect`** (26.3; `mcfunction.cmd.PostEffectCommands`, `mcfunction.PostEffects`,
    `mcfunction.client.PostEffectsClient`): `add|remove <targets> <posteffect>`, `clear <targets>`, `list <target>`,
    level 2, in pack functions and typed in chat, with 26.3's messages and errors. The list is per player, in order of
    adding, kept through relog, death and dimension changes, and sent to the client on its own channel
    (`backportcore_pfx`). Enchantments Encore's eight vision functions now load. Packs' effects run as they are (see
    Screen effects above). Ids no pack has but Core knows use 1.12.2 shaders: `minecraft:invert`, `creeper`, `spider`,
    `blur`, and Enchantments Encore's. Any other id is skipped with 26.3's warning, as 26.3 skips a missing post effect.
*   Commands run by a function (tick and load tags, `/function`, `/schedule`, advancement rewards) send no feedback
    and no admin broadcast, as today's game does; BlazeandCave's tick functions flooded chat. `say`, `tellraw`, `msg`
    and `title` still reach chat, and `/function` still answers "Running function ...".
*   P182: score holder names longer than 40 characters (BlazeandCave keeps scores on advancement ids); they save and
    load in scoreboard.dat and reach clients with Core.
*   A missing advancement reward function is logged once per advancement, not on every grant.
*   The dark title bar finds Cleanroom's window (no more `NoSuchFieldException: display_impl`).
*   An item argument's `component~value` (`if items`, `clear`, `item` sources) tests the item sub-predicate, as
    today's game does; before, it only checked that the component was there, so a helmet with one enchantment matched
    every `enchantments~[...]` test.
*   `item replace ... with minecraft:air` (and a `loot ... mine` tool of air) empties the slot, as today's game does;
    it failed with "Unknown item" before, so Enchantments Encore's vision effects stayed after the helmet came off.
*   The `provides_trim_material` item component (Color Splash): set by commands, `/give` and loot, tested by
    `if items`; an item carrying it is that trim material at the smithing table (`ArmorTrims.material`). 26.x trim
    materials with no ingredient now load. Palettes are read from 26.x's `textures/palettes/trim/` too; with no
    palette texture at all, the trim is drawn in the material's tooltip color.
*   Supplied blocks (Core's copies of switched-off or missing backports' blocks) have their right icon. The generator wrote an `inventory`
    variant into each blockstate, which Forge takes over `models/item/<name>.json`: copper chests and decorated pots had no icon,
    saplings, flowers, fungi, roots and dry grass showed their crossed block model. Door copies have their name (it looked for `item.`, not `tile.`).
*   A copy whose owner is installed with that feature switched off is in no creative tab and not in JEI, and has no recipes. The
    settings say "Off, nothing is registered". Structures and worlds that use the block still have it (`SuppliedBlocks.switchedOff`).
*   Advancements about a backport's switched-off things are left out with one log line; Forge logged an error and a stack
    trace for each, 108 with everything off (P210, `advancement.OffAdvancements`).
*   With Fluidlogged API 3.3.3, the client could crash ("Tesselating block in world", `ArrayIndexOutOfBoundsException` in
    `FluidStateCapabilityVanilla`) when a chunk's last waterlogged block went while that chunk was being drawn. Its two reads are now safe
    while the fluids change (P211, `waterlog.fluidlogged.FluidReads`); the bug is Fluidlogged API's own.
*   `CampfireContent.hasSettings()`: whether Village & Pillage or Buzzy Bees keeps the campfire's settings.
*   `tools/iconcheck/iconcheck.py`: a client check of every item's icon and name and every block placed and used, with every feature
    on, every feature off, and each one off.
*   **Newer Sounds** (`lookAndFeel.sounds`, on; `sound.ModernSounds`, P230-P233): the installed backports bring the changes their versions made to
    1.12.2's own sounds: volumes, distances, recordings, pitches and sliders. Of two versions' values for one sound the newer is used. Alone,
    Core changes nothing. Resource packs' sounds and other mods' sounds play as they are made, and off is 1.12.2's. Each player's setting decides
    how loud sounds are, the server's what it plays and how far thunder is heard.

# 1.8.1

*   **Attach to full blocks** (P140, `asm.AttachToFullBlocksTransformer`, `block.AttachToFullBlocks`, setting
    `features.attachToFullBlocks`, server, on). In `BlockTorch` and `BlockButton`, each
    `Block.isExceptBlockForAttachWithPiston` call goes to `AttachToFullBlocks.except`, which answers false for glass,
    stained glass, glowstone, ice, sea lanterns, beacons and leaves (1.13 only asks whether the face is sturdy).
    Levers ask `BlockButton.canPlaceBlock`, so they follow.
*   Light engine: steps aside for Pulsar Lighting Engine (modid `pulsar`), a whole engine hooked where this one is.
*   Trim layer: the outer armor models sit in a nested holder class, so the layer has no `ModelBiped` fields. Star Tech
    1.1.1 reflects every such field of every player layer and threw on the null ones (F5 crash; P78 then turned the
    inventory player off).
*   Campfire: `tile.backportcore.campfire.name`, its subtitle (18 languages) and `block.campfire.crackle` in
    sounds.json are back. 1.6.0's `tools/supplied-blocks/generate.py` dropped every `block.*` event before writing its
    own; it now drops only the ones it wrote (sounds under `backportcore:modern/`).
*   Modern resource packs: shared blocks (`backportcore:blocks/shared/`: stripped logs, trapdoors, blue ice, sea
    pickle, campfire) map to the pack's `block/<name>` as supplied blocks (`blocks/modern/`) do; before, they kept
    1.12.2's names and no later pack had them.
*   en_us: the config tooltip block regenerated (`build_langs.py config`), with the 1.8.0 settings it lacked.
*   Menu background: after the blur and `menu_background` tile, `MenuBackground.stampDepth` writes depth at z 0 over
    the screen (color off, depth test left as it was), as the gradient and dirt it replaces did. The advancements tab
    clips its background against that depth (`GL_GEQUAL` mask at z -400, then `GL_LEQUAL` tiles); with the blur's
    cleared depth its tiles spilled past the window.

# 1.8.0

*   **Light engine** (`light.LightEngine`, P123, setting `lighting.engine`, on, restart). Light checks queue and are
    worked when the light is needed (a light read on the server thread, a chunk sent or saved, the end of the world's
    tick), by 1.12.2's own light rule with no range limit. Fixes light left behind under large platforms (MC-117067,
    MC-117094), worldgen light sources that light nothing (MC-3329) and light seams at chunk borders. Positions wait
    until their chunk and the eight around it are loaded. Works with Caves & Cliffs' extended height. The client's
    world has its own engine, worked a few milliseconds a frame (`lighting.client`); new chunks get sideways sky light
    and their light sources worked at once (`lighting.worldgenSky`, `lighting.worldgenSources`). Light shapes for
    stairs, slabs and other partial blocks (P126). With Alfheim, Phosphor or Hesperus installed, their lighting
    mixins are switched off and this engine takes over (P127); it steps aside for Cubic Chunks. Multi-Core can work
    its batches on a light thread of its own.
*   Clients skip redrawing a chunk section when the light the server sends equals what they have.
*   Fancy Block Particles' place animation no longer makes light flicker (P136, `compat.client.FbpPlaceLight`). FBP
    swaps a placed block for a dummy with no light or opacity until the animation lands, so a placed torch went dark
    and lit again, and with the light engine the server's light pulled it back the other way meanwhile. The dummy now
    has the light and opacity of the block it stands in for.
*   **Crawl key** (`pose.client.CrawlKey`, setting `movement.crawlKeyToggle`, client). An optional Crawl key in
    Controls > Backport Core, unbound by default: toggle (default) or hold to crawl on land where crawling is on. The key
    state goes to the server (`PoseNetwork.CrawlKeyPacket`), which sizes the player by it, and only to a server that
    said it takes it (a 1.8.0 server); older servers never get it. Not registered while the pose engine stands down
    for a mod with its own crawling, such as Aqua Acrobatics, which has its own key.
*   **Celeritas video page** (`compat.client.CeleritasVideoPage`, the one class that links to Celeritas; compile-only
    local jar, `-PceleritasJar`, left out of builds without it). Celeritas replaces Video Settings, so Core's video
    options get a Backport Core page in its sidebar (`OptionGUIConstructionEvent`), built each time from
    `Presentation.optionsOn(VIDEO)` in `VideoSections` order, one group per section. Toggles are tick boxes, sliders
    step through Core's steps with Core's value text (`SliderOption.valueText(double)`), cycles cycle. Left out where
    Celeritas has its own: Biome Blend, See-Through Leaves, Show Vignette, Chunk Fade, and the Preset. A Texture
    Filtering change waits for Celeritas's Apply, then applies once (`RenderOptions.applyPendingFiltering`).
*   **Modern resource packs** (`client.modernpacks`, docs/RESOURCE_PACKS.md, setting `textures.modernResourcePacks`, on,
    restart). Packs made for 1.13 to 26.x are read through a view: 1.12.2's texture names are answered from later names
    (`structure/texture_names.txt`, `tools/textures/pack_names.py`), skipping files a line re-laid-out; the backports' block and item textures take the pack's vanilla texture of the same name; `lang/*.json`
    reads as `.lang`; renamed sound events in `sounds.json` take 1.12.2's names (`structure/sound_names.txt`);
    1.20.2 overlays apply; 1.15+ chests are rebuilt in 1.12.2's layout, banner and shield pattern masks are read as
    1.12.2's and the dragon's wings get their underside back (`structure/texture_layouts.txt`,
    `tools/textures/pack_layouts.py`); shaders are left out. `pack.mcmeta` without `pack_format`
    (1.21.9's `min_format`/`max_format`) lists, and modern packs list without the incompatible mark. The pack list is
    read again at construction, so modern packs picked in options.txt stay picked. `horse.client.HorseLook` asks the
    views.
    1.21.4-1.21.5 pig, saddle, cow, mooshroom and magma cube are rebuilt in 1.12.2's layout (`tools/textures/pack_mobs.py`);
    mob and armor files are fit-checked against the faces 1.12.2's model draws (`tools/textures/models112.py`); 1.20.2+
    GUI sprites are stitched into 1.12.2's sheets over the packs below (`tools/textures/pack_gui.py`). Later models drawn
    with the pack's later files while vanilla's renderer draws the mob (`ModernModels`): 1.21.5 cow and mooshroom, 26.1
    rabbits, 1.20.3 bat, 1.19.3 vex, zombified piglin, 1.14 horses and 1.21.2 horse armor. 26.2 signs and hanging signs
    rebuilt. Block states and block models a pack changes are translated through the Flattening table, models from
    vanilla's newest filling in (`ModernBlockModels`, `structure.LegacyStates`, `tools/textures/pack_models.py`).
    Gray water served and tinted by today's biome colors, cauldrons too (`ModernWater`). Bitmap font providers rebuild
    `ascii.png`, the unicode pages and `glyph_sizes.bin` (`ModernFonts`). 1.21.4 `items/` definitions become 1.12.2 item
    models with overrides for bow pull, clock, compass, fishing rod, elytra and damage (`ModernItemModels`). OptiFine
    `.properties` (connected and custom item textures, colormaps) take 1.12.2's block, item and texture names
    (`OptiFineProperties`); the view is an `AbstractResourcePack` so OptiFine lists its files.
*   Netherrack ore repaints (`client.BasePainter`) keep the resource pack's resolution: the ore is scaled up without
    blur over the pack's netherrack.
*   After a lag spike of over two seconds, the server skips the ticks it missed, as 1.13+ does (P38b,
    `TickHooks.overloaded`). 1.12.2 ran two seconds of ticks back to back, so mobs raced around for a moment after
    loading new terrain.
*   Smooth camera height (MC-48401, setting `movement.smoothCameraHeight`, client, on): P5's eased camera height no
    longer waits for the pose features (`Poses.active()`). Every eye height change of the camera entity is eased as
    1.14's `ActiveRenderInfo.interpolateHeight`, plain 1.12.2 sneaking included, with swimming, crawling and the
    shorter crouch all off. Off when Aqua Acrobatics (or another player resizer, `Poses.standsDown()`) or
    RandomPatches (`smoothEyeLevelChanges`) is installed, so the camera is not eased twice.
*   Inventory player preview guard (P78, `InventoryPreview`, setting `lookAndFeel.inventoryPlayer`, client, on). When
    drawing the player in the survival or creative inventory throws (Star Tech 1.1.1's `onRenderPlayerPost` reads a
    null `ModelBiped` from another mod's player layer), the matrix stack, the entity's rotations and the lighting are
    put back, the error is logged once with where it threw, and the preview stays off until restart. The game no
    longer crashes on the creative Inventory tab. The new setting turns the preview off outright. Covers both the
    1.20.2 and the 1.12.2 preview.

# 1.7.0

*   Block textures drawn on a netherrack other than the one in use are redrawn on the one in use
    (`client.ModdedBaseTextures`, `client.BasePainter`), both ways: modern textures on, other mods' blocks drawn on
    1.12.2's netherrack (Netherending Ores' nether ores, Biomes O' Plenty's overgrown and mycelial netherrack sides)
    take 1.14's; 1.12.2's netherrack in use (modern textures off, or a Programmer Art style resource pack), the
    family's blocks drawn on 1.14's (crimson and warped nylium sides, nether gold ore) take 1.12.2's. The direction
    follows the netherrack the resource manager serves at each load. An in-memory pack above every mod's own, below
    picked resource packs, serves the repainted copy of any mod's `textures/block(s)/*.png` whose pixels are at
    least 25% that netherrack at their place, and at least 1.5 times what shifted copies of it match (1.14's smooth
    netherrack matches any dark red by chance). Base pixels take the netherrack in use at the same place;
    base-colored shading moves by the mean difference; other colors stay. Animations keep their `.mcmeta`. Dev shots:
    `BACKPORTCORE_NETHERRACKSHOTS=1` (`selftest.ClientNetherrackShots`).
*   **Built-in waterlogging without Fluidlogged API** (`waterlog.*`, docs/WATERLOGGING.md). `WaterBackend` picks
    Fluidlogged API when it is installed, else Core's own (`waterlog.builtin`), unless setting `waterlogging.builtIn`
    (on, restart) is off. Kept water is saved in the same chunk format as Fluidlogged API's, so worlds move between
    the two. Water ticks and flow out of holders, buckets, dispensers, pistons, sponges, glass bottles, lily pads,
    pathfinding, block snapshots and structure templates handle it; clients render and sync it, at every height
    (extended worlds included). Patches P106-P118: fluid view, `setBlockState`, entity hooks, render layers, sponge,
    pistons, pathfinding (P115), flowing water stopping at holders (P116), kept water dimming light (P117), water under
    a closed trapdoor face (P118). Trapdoors take 26.3's closed and open faces; leaves never hide their own water's
    faces (26.3 `noOcclusion`).
*   `/backportcore water` (`get`, `set`, `count`, `dump`) and an F3 line for kept water. `/backportcore water import`
    moves Fluidlogged API's whitelist (`config/fluidlogged_api/whitelist.jsonc`) to `backportcore:waterloggable` and
    lists what it can't move (clean-room, from the file format).
*   Block tags `backportcore:waterloggable` and `backportcore:never_waterloggable` add and remove holders in built-in
    mode. Modern structure files' `waterlogged=true` keeps water without Fluidlogged API.
*   `WaterloggingEvent.Fill` and `.Drain`, cancellable, for buckets, dispensers and sponges (built-in mode); a
    cancelled sponge block is skipped.
*   API-only jar `com.exiledradio:backportcore-api` (the `waterlog.*` API, compile only): `gradlew publishApi` puts
    it in build/repo; jitpack.yml.
*   Self-tests: groups `builtinwater`, `builtinwaterreload` and `waterbench` (`-PnoFluidlogged`); the runner skips the
    Fluidlogged-only water tests without Fluidlogged API.
*   Shared sound effects: 235 files several backports shipped identically now live once in `assets/backportcore/sounds/shared/`; the backports' `sounds.json` lists point there (and at Core's existing copies). Sound event names are unchanged.
*   `modern/item/book/close_put1-2` and `open_flip1-3` were named in `sounds.json` since 1.6.0 but missing from the jar; they are in it now.
*   Item My Hold - Reforged: `ItemMyHoldHooks.heldState` (P105) asks the placement with no world, so the held
    state of a wool slab or stairs no longer depends on whatever stands at 0,0,0 in the client world.
*   Kept water re-checks its faces when its holder changes state (`WaterHooks`): trapdoors open with block flag 2,
    no neighbor update, so an opened trapdoor kept its water in.
*   `SIMULATION_DISTANCE` and `PRIORITIZE_CHUNK_UPDATES` have no `since`: Video Settings shows them at every Look
    Version. `tile.backportcore.sea_pickle.name` in every language.
*   Patch P119 (`asm/TextureEdgeTransformer`, `render/client/TextureEdgeHooks`): block faces sample a quarter of an
    atlas pixel inside their edges, as 1.14 (`FaceBakery.makeBakedQuad`), so neighbors in the texture atlas no longer
    bleed in as lines along block edges (a gray grid on snow, colored dots on grass). Off with OptiFine, which has its own.
*   Patch P120 (`asm/AtlasPaddingTransformer`, `render/client/AtlasPadding`): with Anisotropic texture filtering on,
    block atlas sprites get a border of their own edge texels, so distant and slanted block edges no longer show lines
    of the neighboring sprite. The atlas grows (about 1.5x to 4x, by mipmap level) only while Anisotropic is on;
    as Mipmap Levels, a change on Video Settings applies (with one atlas rebuild) when the screen closes, not on each
    click. Off, the atlas is 1.12.2's.
*   1.19.3's creative tabs list firework rockets at flight 1 to 3 (Tools & Utilities, Combat), which 1.12.2's never did
    (`creative.client.ModernTabs.unlisted`).
*   Patch P122 (`asm/ItemBlockTransformer`, `creative.MushroomBlocks`): from a 1.13 inventory look, the brown and red
    mushroom blocks, the mushroom stem, farmland and the dirt path list themselves for Decorations and the search tab,
    as 1.13's creative menu did (so 1.19.3's tabs put them in Natural Blocks, and search finds them); at 1.12.2's look
    nothing changes. Their names are 1.13's (Brown Mushroom Block, Red Mushroom Block, Mushroom Stem; keys
    `tile.brownMushroomBlock` and so on in `look/1.13/vanilla_text`, all 19 languages), 1.12.2's "Mushroom" where
    a language lacks them. The stem is the brown mushroom block at meta 15; placed, it becomes the all_stem block
    (`creative.MushroomStem`). The mushroom blocks are no longer furnace fuel (FurnaceFuelBurnTimeEvent 0; 1.12.2
    burned them 300 ticks as wood). Item models: meta 0 has the cap skin on every side and meta 15 the stem skin
    (1.12.2 modeled meta 14 only, so meta 0 drew the missing model).
*   Patch P121 (`asm/SubscriberOrderTransformer`, `util/SubscriberOrder`): FML registers each mod's
    `@Mod.EventBusSubscriber` classes in class-name order instead of a new order on every start, so new worlds made
    with the same jars get the same numeric block and item ids. Existing worlds keep their own id tables.

# 1.6.3

*   Item My Hold - Reforged (`compat.client.ItemMyHold`): 1.6.0's list put every block item with a flat model on
    its `renderBlockAsItem` list, which turned lanterns, chains and plants into flat icons. Only multiface blocks
    with a flat model (resin clump) and beds (straw bed) are on it now.
*   New `asm.ItemMyHoldTransformer`, only on that mod's own classes: P105 `PoseFix.heldState` holds the state the
    item places, not `getStateFromMeta(damage)` (Game Drops' wool slabs and stairs: damage is the dye, the block's
    metadata is a color index with the half or facing bits, so cyan was a top slab and only white was right); P103
    `HandModelCache.<clinit>` and P104 `HeldItemRenderer.isPufferfishItem` take fish metadata 3 for the pufferfish,
    not 2 (the clownfish, today's tropical fish).
*   Goat spawn egg placed as `minecraft:goat_spawn_egg` after the move to Core.

# 1.6.2

*   P95 (FluidDisplaceTransformer) also patches over Tricky Trials Backport's P25 when that ran first: its
    `DoorWater.displaced` call is dropped and the branch answers false. Before, P95 found P25's hook in place of
    `ICONST_1`, skipped, and every dry vanilla door, sign, ladder and sugar cane was washed away.

# 1.6.1

*   **Swimming without Update Aquatic Backport.** 1.13's swimming is Core's own rule now (`pose.Swimming`, moved from
    Update Aquatic Backport): sprinting with your head under water swims, in the 0.6-block swimming pose with the
    camera easing down, with 1.13's movement in water (`pose.SwimMovement`: follow the look, 0.9 slowdown sprinting,
    1.14's lighter pull) and 1.14's sprint rules (`pose.client.SwimmingClient`, through patch P2 after Fluidlogged
    API's in-water sprint stop). New setting **Swimming** (Movement category, `movement.swimming`, on): it decides
    while no installed backport asks for swimming. A backport asks with `PoseRules.enableSwimming(owner, switch)`;
    then its switch decides (Update Aquatic Backport 1.4.0: its Swimming setting), on while any owner's is on, as
    with crawling. The server sends Core's switch at login (pose channel, message 1) only to clients with 1.6.1 or
    later, and only those players swim by it, so a client without Core is never pulled back. An Update Aquatic
    Backport before 1.4.0 keeps its own swimming and Core's stands aside. Self-tests: `SwimTests` (group `swim`).
*   **Crawling and the short crouch without a backport.** New settings **Crawling** (`movement.crawling`) and
    **Short Crouch** (`movement.shortCrouch`), Movement category, both on. They decide while Village & Pillage Backport
    (crawling and the short crouch) and Update Aquatic Backport (crawling) are not installed; with either installed,
    its own settings decide as before (`pose.CoreMoves`). The server sends both after the swimming switch (pose
    channel message 1, now three bytes; a 1.6.0 client reads the first) and only players whose client has Core 1.6.1
    or later crawl or crouch by them: `PoseRules.appliesTo(player)` (new, default true) lets the engine leave other
    players at 1.12.2's sizes, through `Poses.shortCrouch(player)` and `Poses.height(player, pose)`.
*   The swim switch now goes only to clients with Core 1.6.1 or later: 1.6.0 shipped without swimming in Core.

# 1.6.0

*   `/locate biome`: another mod's biome under one of today's names keeps its own id. Only the family's backports (mods
    that need Core) get today's `minecraft:` id for a biome of today's name (`BiomeLocate.family`). Before, Biomes O'
    Plenty's `meadow` (spruce) and `grove` (temperate forest) answered `minecraft:meadow` and `minecraft:grove`, so in a
    Caves & Cliffs world with BoP `/locate biome minecraft:meadow` led to BoP's meadows. Water colors, Adventuring Time
    and structure biome checks read the same id. `BiomeLocate.Sampler.possible()`: a sampler can list the ids it can
    answer in its world (26.x's `possibleBiomes`), and an id outside it is not searched for; Caves & Cliffs 1.3.0's
    sampler answers every 1.18 biome from its own biome source.
*   Loot modifiers (`loot.LootModifiers`), today's Forge and NeoForge global loot modifiers: conditions plus a
    function over the generated stacks, for any loot table (containers, mob deaths, fishing, any mod's tables), block
    drops (`HarvestDropsEvent`, table id `<ns>:blocks/<block>`) and mobs without a table (`LivingDropsEvent`).
    Registered in code, or from `data/<ns>/loot_modifiers/*.json` in any jar and packs in
    `config/backportcore/loot_modifiers/` (`DataPacks.listJson`). Built-in types `add_item`, `remove_item`,
    `replace_item`, `add_table` (also `neoforge:add_table`), `multiply_count`, `none`; `"enabled": false`. Newer
    loot conditions registered with 1.12.2's `LootConditionManager`, so plain loot tables get them too:
    `minecraft:match_tool`, `backportcore:table_id` (and `forge:`/`neoforge:loot_table_id`), `minecraft:inverted`,
    `any_of`, `alternative`, `all_of`, `block_state_property`. Tables are wrapped at the lowest-priority
    `LootTableLoadEvent`, no coremod. Self-tests: `LootModifierTests` (group `lootmods`). docs/API.md "Loot modifiers".
*   Today's tags (`tag.Tags`): `data/<ns>/tags/{block,item,entity_type,fluid,worldgen/biome}/*.json` with `values`,
    `replace`, `#tag` references and optional entries, from mod jars and `config/backportcore/structures/`.
    `Tags.block("minecraft:logs").contains(state)`, `Tags.item(...).contains(stack)`, and the same for entity types,
    fluids and biomes; one object per id, a set per tag rebuilt on reload. Metadata: `id@14`, `id[variant=oak]`
    (blocks), none for every metadata. Core ships 26.3's block, item, entity type and fluid tags with 1.12.2's ids
    (`tools/tags/make_vanilla_tags.py`), the family's blocks as optional entries. The Ore Dictionary bridge
    (`tags.oreDictionaryTags`): `#ore:ingotiron`, `#forge:ingots/iron`, `#c:ingots/iron`. `/reload` reads the tags
    again. `DataTags` reads its files through the same `TagFiles`. Self-test group `tags`.
*   Today's entity attributes for every mod (`attribute.CoreAttributes`, API "Attributes"): `minecraft:scale`,
    `step_height`, `gravity`, `jump_strength`, `safe_fall_distance`, `fall_damage_multiplier`, `burning_time`,
    `movement_efficiency`, `water_movement_efficiency` and `oxygen_bonus` on every living entity;
    `block_interaction_range`, `entity_interaction_range`, `sneaking_speed`, `mining_efficiency`,
    `submerged_mining_speed` and `block_break_speed` on players. Real 1.12.2 attributes with today's ids, defaults and
    ranges, so item modifiers, potions, NBT and the new `/attribute` (setting `commands.attribute`) reach them. Scale
    resizes the box (centered, never 1.12.2's growing shift), the eyes and the drawn model, synced to clients. Reach is
    checked by the server; creative adds today's +0.5 and +2, so creative players reach entities 5 blocks away (today's)
    instead of 1.12.2's 6. Otherwise nothing changes at the defaults. Patches PA1-PA10.
*   Data attachments (`attachment.*`), in the spirit of NeoForge's: `Attachments.register(id, AttachmentType.ofInt(0)
    .copyOnDeath().sync(SyncMode.TRACKING))` declares a typed value, and `get`, `set`, `has`, `remove` and `update`
    read and write it on entities, players, tile entities, chunks and worlds. Core saves it (one capability,
    `backportcore:attachments`, attached through `AttachCapabilitiesEvent`), copies it to a respawned player when
    asked, keeps saved values of unregistered types, and sends synced values on its `backportcore_att` channel once
    per tick, and in full on login, dimension change, respawn, start tracking and chunk watch. Self-test group
    `attachments` and `ClientAttachmentTests`.
*   The goat is Core's (`goat/Goats`, `backportcore:goat`, entity id 3), registered only when a backport asks for it
    (Caves & Cliffs 1.3.0, Wild Update 1.3.0), with the asking mod's settings (Caves & Cliffs' when both ask).
    Until now Caves & Cliffs carried the goat and Wild Update a copy, and the two had drifted: the one goat has
    Caves & Cliffs' re-centering fix, walking long jumps, powder snow spawning and babies, and 1.19's horn snapping,
    which Wild Update hands in (`Goats.setHornSnapping`; Core's goat keeps its horns without it). Saved goats and
    spawn eggs under `cavesandcliffsbackport:goat` or `wildupdatebackport:goat`, and both mods' 17 goat sound events,
    load as Core's with their tags unchanged. An older Caves & Cliffs or Wild Update (with its own goat) makes Core
    step aside and logs a `Backport check:` line. Each backport keeps its own *Whatever Floats Your Goat!*
    advancement. The goat's leap now also refuses Core's supplied honey block, not only Buzzy Bees'.
*   Patch P101 (`asm/SpawnEggAliasTransformer`, `ownership/EntityAliases`): a spawn egg naming an entity a world
    remapped (an old goat egg) hatches, colors and names as the entity's current name; the egg's tag is unchanged.
*   Performance, from a Spark profile flying into new chunks (2026-12-01), same output: `ScatteredStructure.rule()`
    keeps its world's `StartRules` answer once settled (`StartRules.settled`); the synchronized WeakHashMap lookup per
    candidate chunk was 0.8% of the server thread. `CutTrees.box` looks block kinds up by identity first (a state's
    hashCode is its property map's, so every property-less block shared one `KINDS` bin: 0.56%).
    `SimulationDistance.lightning` answers false without thunder before its player search (updateBlocks strikes only
    while thundering; 0.25%).
*   1.21.11's game rule names (`gamerules.GameRuleNames`, patch P96): `advance_time`, `spawn_phantoms`,
    `keep_inventory` and the rest, also as `minecraft:advance_time`, are the same rules as `doDaylightCycle`,
    `doInsomnia` and `keepInventory`. Either name reads and sets one value, from `/gamerule`, command blocks and any
    mod's code; worlds keep saving the old names, so they open without the family. `raids` and
    `elytra_movement_check` are turned around; `fire_spread_radius_around_player` stands for `doFireTick` and
    `allowFireTicksAwayFromPlayer` (0, -1 or a radius). From the 1.21.11 look on, Core's `/gamerule`
    (`command.GameRuleCommand`) suggests, lists and answers with the current names, keeps an old name only where
    current Java has no rule for it, checks 26.3's number bounds, and announces a change under the old name. Setting
    Game Rule Names (`commands.gameRuleNames`). Game Drops - Backport's 26.3 messages now come through
    `GameRuleCommand.modernMessages`. The Game Rules screen's tooltip shows the current id. `docs/COMMANDS.md` lists
    every command and rule against 26.3.
*   `/ride`, `/rotate` and `/spectate` take one entity or player, as 26.3's: a selector matching several fails with
    "Only one entity is allowed..." instead of running the command once per match, and the not-found and
    player-required errors are 26.3's (`command.Args.entity`, `player`, `self`). `/teammsg` sets its result.
    `/locate`'s usage names `biome` and `poi`. The chat queue line is 26.3's "[+%s pending line(s)]".
*   One `biomes.weights` list for the family (`CoreConfig.biomes`, lines `modid:biome=number`, a bare `biome=number`
    for every mod's biome of that name), replacing each backport's own. `worldgen.BiomeWeights.of(modid)
    .register(biome, default, icon)` lists a biome and `get(biome)` reads it (per-array cache, as before); the
    Q3 per-mod `new BiomeWeights(supplier, logger)` is gone. `config.BiomeWeightsImport` (from Core's constructor,
    after `ConfigImport`): for each of C&C 1.3.0, WU 1.3.0, T&T 1.1.0, TT 1.2.0, GD 1.2.0 and NU 1.3.0 or later that is
    installed and whose `.cfg` still has `general.biomes.weights`, every line goes into `backportcore.cfg` as
    `modid:biome=number` and the old key is removed from that file: the removed key is the once-only record, and a
    backport still at an older version keeps its own list until it is updated. The settings screen's **Biome
    Weights** page (`settings.BiomeWeightsPage`, under the Family page), a tab per dimension from each biome's
    registration (`BiomeWeights.Dimension`, else the registered biome's dictionary type; the view chips are the tabs
    there; the config keeps one list): a slider (0 to 5 in steps of 0.25, a
    larger typed number still shows) and a reset per registered biome of an installed mod, grouped by mod, a Server
    setting with the New chunks and Rejoin badges. Each row is an `Entry` with a `Bound` (its line in the list), so
    operators set it through `backportcore_set` like any server setting; the raw list leaves Core's own page.
    Self-tests: `BiomeWeightsTests` (reading, the import on files in `selftest-biomeweights/`, the page and apply);
    `BACKPORTCORE_SETTINGSSHOTS` adds `settings-biome-weights.png`.
    The weights apply in every world type: Caves & Cliffs 1.3.0 scales its 1.18 terrain's biomes by them too.
    The page's note says so; the rows' C&C-only caveats are gone.
*   Create New World: a Biome Weights button on More World Options, for every world type, whenever an installed
    backport registered a biome. It opens the Family page at Biome Weights (`SettingsScreen(parent,
    BiomeWeightsPage.ID)`); the weights are global, so they apply to this world and every other.
*   Supplied blocks with a tile entity, and torches (`supply/tile`): 85 more rows of `supplied/blocks.txt`, each
    with its owner's states, metadata and tile keys. Signs and wall signs of the twelve newer woods, hanging and wall
    hanging signs of thirteen, barrel, smoker, blast furnace, lectern, bell, beehive, bee nest, chiseled bookshelf,
    thirteen shelves, eight copper chests, decorated pot, suspicious sand and gravel, soul campfire, soul and copper
    torches (`*_wall_torch` is the torch with its facing, as for the family's). Templates' block-entity data reaches
    the tiles (`supply/tile/ModernTileData`): items with 1.20.5's counts and today's names, loot tables, both sign
    sides (1.19, 1.20 JSON and 1.21.5 component forms, also for 1.12.2's oak signs), sherds, the pot's and
    suspicious sand's item, the lectern's book, 1.20.5's bees, a hive's honey and a hanging sign's `attached`. What
    each one does and what is decorative only: docs/PORTING_STRUCTURES.md. Boards are 26.3's block models; sign text,
    copper chests, the pot, the bell, the lectern's book and shelf items have renderers (the family's, ported).
    Tile ids follow their block's rename to and from the owner (patch P97, `supply/tile/TileIds`). The tiles' own
    sounds are registered in every game (`supplied/events.txt`). `tools/supplied-blocks/generate.py` builds the rows,
    the wall rows, the merged torch blockstates and the renderers' textures. Self-tests: `SuppliedTileTests`
    (`-PselftestOnly=suppliedtiles`).
*   Structures built in 1.12.2 load in today's Java Edition (`structure/ModernExport`, P98): when the structure
    block saves `<world>/structures/<name>.nbt`, a copy in 26.3's format (DataVersion 5023) goes to
    `<world>/generated/minecraft/structure/<name>.nbt`, where 26.3 looks for a world's saved structures. Blocks through
    the Flattening table forwards, with stair shapes, fence sides and door and tall-plant halves from the template, beds,
    banners, skulls, flower pots and note blocks named from their tile data; Core's and the backports' blocks as
    vanilla's (`cavesandcliffsbackport:deepslate` is `minecraft:deepslate`); chests' items with components, loot
    tables, sign text, banner patterns, spawners, jigsaws and entities in today's form. The 1.12.2 file is unchanged.
    `structure.exportModern` (on) switches it; `/backportcore export-structure (<name>|*)` converts files saved
    before. Core's reader now reads such stacks and sign text back (items and `front_text` to 1.12.2's), and a tall
    plant's upper half in any file of today's game is 1.12.2's upper half, not a second lower one. Checked in a vanilla
    26.3 server, position by position (docs/PORTING_STRUCTURES.md, section 7). Self-tests: `StructureExportTests`.
*   Smithing in JEI and HEI (`smithing.client.jei.SmithingJei`, category `backportcore.smithing`, catalyst: whichever
    family smithing table is not hidden): modern JEI's Smithing category with 1.20's armor stand preview of the result
    (`smithing.client.ArmorStandPreview`, shared with Trails & Tales Backport's smithing screen). One page per trim
    pattern steps through every `ArmorTrims.isTrimmable` piece (so `armor_trim_icons.json`'s untrimmable items stay
    out) in every material, a second each, the four slots in step (`CyclingPage` sets them: JEI 1.12's own cycling
    keeps slots apart and stops at 100 entries); the stand turns once in 16 seconds; shift pauses both. Look-ups:
    template, armor piece, material, trimmed result (its own trim). Template upgrades and transforms
    (`SmithingTemplates.list`) get pages too. Shown only with `SmithingTemplates.templateSlot()`. Self-test:
    `ClientSmithingJeiTests` (`BACKPORTCORE_SMITHINGJEI=1`).
*   Coremod helpers for the backports (`asm.AsmUtil`): reading and writing classes, finding methods, calls, fields and
    constants by MCP or SRG name, and the `if (...) return` heads the patches add, with the frame each needs. The
    backports' transformers call these instead of their own copies. `util.PatchCheck.verifyPatchedClasses` is the
    backports' release-jar check (`-D<modid>.loadPatched=true`, `PATCHCHECK ok <n>`). No behavior change.
*   The newer horses (`horse.client`): with Core's modern textures on, horses, donkeys, mules, skeleton horses and
    zombie horses use 1.13's model (one-box legs, new head, neck and tail, saddle and bridle parts) with 1.14's 64x64
    textures, every coat and marking, which the modern pack now serves. Horse armor is 1.14's layer with a 1.14
    backport (Village & Pillage Backport's `mechanics.horseArmorLayer` decides), leather in its dye color, and baked
    into the horse's texture before. Textures off keeps 1.12.2's horses. A horse another mod draws keeps 1.12.2's
    model and textures (`Backport check: horse look`).
*   The newer vex (`vex.client`): from a 1.19 look with Core's modern textures on, vexes use 1.19.3's model (22w45a:
    small head, two-box body, thin arms, flat wings, full size where 1.12.2 drew a biped at 0.4) with its 32x32
    textures, now in the 1.19 texture layer (`tools/textures/build.py` had left them out: 1.12.2's model cannot use
    them). Charging arms as 1.19.4 has them (both reach forward when empty-handed); 1.19.3's at a 1.19.3 look. A vex
    another mod draws, or a resource pack's own vex texture, keeps 1.12.2's (`Backport check: vex look`).
    `TextureLayers.withhold` adds a hold instead of replacing the last one.
*   The startup screen's two seconds start with the first frame after the resource load, not at the load's end. At
    the game's start the other mods' load-complete work (JEI's start, seconds in a big pack) runs after Core's behind
    Forge's loading screen and used them up, so the 1.16 Mojang Studios screen was barely seen or not at all.
*   Crawling as its own rule (`PoseRules.enableCrawling(owner, switch)`, `pose.Crawling`): 1.14's crawling (the
    swimming pose out of water where there is no room to stand or crouch, 1.14.4's `updatePose` / `isPoseClear`)
    for a backport with no pose rules of its own. Crawling is on while any owner's switch is on; each switch is the
    server's on its clients. The library slows crawlers to sneaking speed (`PoseClient.inputUpdate`), unless a
    backport's own rules still answer `crawls()`. Village & Pillage Backport 2.8.2 and Update Aquatic Backport 1.3.2
    use it. Self-tests: `CrawlTests` (two test owners, a trapdoor, either on, both off), `ClientCrawlTests`
    (sneaking speed, the server agreeing, third-person shots `crawl-third-back.png` / `crawl-third-front.png`).
*   1.5.2's fixes (random ticks in the whole simulation distance, music while paused, OptiFine's connected glass,
    `modid:*` list entries) ship as 1.6.0.
*   One mob-model and keyframe animation library for the family (`client.model`, `client.anim`; docs/API.md): 26.x's
    `ModelPart` model system and `BabyModel`, and the keyframe animations with `AnimatedPart` for 1.12-style models,
    replacing the copies in Update Aquatic, Village & Pillage, Buzzy Bees, Nether Update, Caves & Cliffs, Game Drops,
    Tricky Trials and Wild Update Backports. Keyframes blend as 26.x does after an animation's last keyframe.
*   Trims on other mods' armor, three ways (`ArmorTrims.ModdedArmor`: OFF, CHECKED, ALL), set by a backport through
    `ArmorTrims.moddedArmorSetting(Supplier)` (Trails & Tales Backport's Modded Armor Trims); CHECKED without one. Core's
    own `rendering.moddedArmorTrims` is gone. CHECKED shows trims only on the armor listed in
    `assets/backportcore/armor_trim_icons.json` (checked by eye in RLCraft Dregora: 108 fitted overlays, `"auto"` where
    the automatic fit is right, `"none"`, `"untrimmable"`; 277 items); ALL also on every other mod's armor. Icons get
    the fitted overlay, or vanilla's kept to the armor's body (`IconShapes.clip`). Armor with a model of its own shows
    the trim on that model's own boxes where its texture is drawn (`ProjectedTrim`), not on horns, spikes, teeth or
    fins, nor on flat planes (`armor_trim_models.json` overrides per model: Ice and Fire's dragon helmets also take
    it on the snout and jaw, laid straight across, leaving the teeth and the tooth row their own look; a rule's
    `keep` lists texels that never take it). Varied Commodities' skirts take a picture of their own per pattern
    (`textures/trims/models/skirt/`, the skirt unrolled, front in the middle; `SkirtTrim`), not the leggings pattern
    repeated on all ten pleats. Hats, crowns, masks, glasses and the like are untrimmable (among
    them Ice and Fire's blindfold and earplugs, Undead Rising's Crown of Rule and swine mask;
    `ArmorTrims.isTrimmable`, both sides). Fixed: RLMixins' parasite
    armor and Undead Rising armor showed no trim, as asking for their model a second time hid all its parts.
*   Fixed: with Mo' Bends, players (and the mobs it animates) showed no armor trims. It swaps the armor layer for its
    own (a `LayerArmorBase`, not a `LayerBipedArmor`) on first render, after Core's layers are in place. Core now checks
    each renderer's armor layer before it renders (`ArmorTrimsClient.beforeRender`) and follows any armor layer with a
    `TrimLayer`, added at the end of the list so no layer moves (Mo' Bends puts its swapped layers back by index).
    The trim layer asks the armor layer for the model it drew (`getArmorModelHook`) and its part visibility, and
    painted trims are baked into a texture in the armor's own layout (`ProjectedTrim`, once per model, trim and armor
    texture) and drawn with that model, as leather's overlay is: trims bend with Mo' Bends' cut limbs.
*   Fixed: the world-loading grid never filled in a real game. Trails & Tales Backport prepares 1.20.5's 5 by 5 spawn
    chunks and Tricky Trials Backport none (1.21.9), but the grid and its percentage assumed 1.12.2's 25 by 25, so it
    showed a black square with an empty bar. `SpawnProgress` now asks the backport that resizes `initialWorldChunkLoad`
    (`prepareBlocks()`). The grid shows from the moment the server makes the overworld (black, 0%), as 1.14 on show it
    while the levels are created, and keeps the final picture until the screen closes (it went black between "server
    started" and the client joining). From the 1.14 revision on, the loading screen redraws every 16 ms, as 1.14's
    `doWorldLoad` loop does, instead of 1.12.2's 200 (patch P100, `PresentationHooks.worldLoadWait`), so the grid fills
    chunk by chunk.
    With no spawn chunks (Tricky Trials' default), the screen now does what 1.21.9's does: it stays up through the join
    (`JoinLoadingScreen` in place of `GuiScreenWorking` and "Loading terrain...") and the grid moves to the joining
    player's chunk and fills, as a square, from the chunks the player's 7 by 7 needs (11 by 11; 1.12.2's view-distance
    loading, nearest first, is left out, as 1.21.9's grid shows only its player ticket's chunks). The bar is 1.21.9's
    `LevelLoadProgressTracker`: 10 of 59 for the server's start, then one for each chunk of the 7 by 7 that is full. The
    screen closes once all 49 are full and the player's own section has been built on the client, or after 30 seconds,
    plus 1.21.9's 500 ms. With spawn chunks (25 by 25, or T&T's 5 by 5) the screen still closes as the server starts.
    The 1.21.9 grid is 35 by 35, as `doWorldLoad`'s view (radius max(5, 3) + 11 + 1), not 33 by 33.
    Self-tests: `ClientPresentationTests` (the grid before the spawn is set, at least 20 fill steps, frames under 60 ms
    apart, the whole square at 100% at the end, no join screen with spawn chunks), `ClientJoinLoadingTests` (no spawn
    chunks: the screen up through the join, centered on the player, the 7 by 7 full at 100%, a square with nothing outside
    11 by 11, closed on readiness and not the timeout), `PresentationTests` (the prepared radius, the final picture kept), `PatchTests` (P100).
*   Block shapes made of several boxes (`shape.*`, API "Block shapes"), today's `VoxelShape`: `Shapes.box`/`pixels`,
    `or`, `join` with a `BooleanOp`, rotation per facing (`rotateHorizontal`, `rotateAll`), `StateShapes` (one shape
    per state, worked out once). A block implements `ShapedBlock` (outline, collision and crosshair shapes) and extends
    `BlockShaped` or routes six 1.12.2 methods through `ShapedBlocks`: entities stand on each box, pistons push and
    carry it box by box, the crosshair picks the box it reaches (`subHit`), and Core draws every edge of the outline
    (`shape.client.ShapeOutlines`, Forge's highlight event; the high contrast outline too). Patch P99: arrows trace
    the collision shape and stick only inside one of its boxes, so they fly through a shape's gaps. Core's supplied
    lectern and bell have today's `LecternBlock` and `BellBlock` shapes (the lectern's stepped top, the bell's bar).

# 1.5.0

In progress: see docs/PLAN_1_5_0.md.

*   Single features (`presentation.Features`, config `features.*`, Look & Feel page's Single Features): 16 small
    newer features, each DEFAULT (follows the look), ON or OFF at any look, from 1.15's Toggle Sneak to 26.4's Improved
    Fog, plus 1.21.6's locator bar: other players as dots on the experience bar (`locator/`, channel
    `backportcore_locator`), on with a 1.21.6+ backport or the setting. docs/FEATURES.md.

*   Simulation distance waiting ticks kept by chunk (`simulation.HeldTicks`, patch P91): a scheduled tick outside the
    distance waits with its chunk instead of going back on the world's queue every tick, and goes back (at most 4,096 a
    tick) once its chunk is in range; chunk saves still have it. The distance is checked before `isAreaLoaded` (that
    check was 27% of a user's 108 ms frozen-ocean tick with 76,620 waiting ticks).
*   A custom title panorama (docs/CUSTOM_PANORAMA.md): `Presentation.customPanorama(prefix)` from a mod, six faces in
    `config/backportcore/panorama/`, or a resource pack's at `backportcore:textures/gui/title/background/custom/`.
    `presentation.panorama` gains `CUSTOM`; `LATEST` shows the custom one when there is one, and `ROTATE` includes it.
    `/panorama [size]` (client) takes the six faces from where you stand into that folder.
*   An author's look: `Presentation.requestLook(version)` and the Look Version setting (`presentation.lookVersion`) make
    the game look like a version with no backport of it installed, from Core's own pieces of each version up to it
    (docs/PRESENTATION.md). Content still comes only from installed backports.
*   Look Version brings the whole look: Core now has each version's title panorama and overlay (1.13 to 26.4), 26.2's
    title and pause icon rows, 26.3's check boxes, High Contrast pack and wording, 26.4's Other Players icon and wording,
    and 1.20.5's wording, all of which only came with the backport before. The world-loading, saving and Look & Feel
    page now follow the Look Version too (they read the newest installed backport). The jar grows by about 39 MB.
*   Faster idle servers: spawn rules a backport registers are checked before the natural spawner builds the mob, as
    current Java does (`worldgen.SpawnPrechecks`, patch P90). Fish and glow squid were built and thrown away for most
    spawn attempts in water. With Update Aquatic and Caves & Cliffs Backport registering their fish and glow squid, the
    whole family's idle server went from 8.3 to 7.0 ms a tick (Spark, median of the last minute).
*   Faster servers with a 1.18+ backport outside its simulation distance: the force-loaded chunk list is read once
    a tick instead of for every waiting water or lava tick. Flying through new terrain with Game Drops Backport alone
    went from 139.5 to 8.2 ms a tick, with Wild Update Backport alone from 66.6 to 9.3 (Spark).
*   Riding a chest boat, the inventory key opens the boat's chest, as in 1.19 (`boat.BoatNetwork`, channel
    `backportcore_boat`; `boat.client.ChestBoatKey`).
*   How Did We Get Here? with the backports' effects (`advancement.AllEffects.register`): vanilla's list at the newest
    installed version (34 at 1.21.11, 35 at 26.4), asking only for the effects in this game.
*   Stone Age with today's `#stone_tool_materials` (`advancement.StoneAge`): blackstone from 1.16 (20w20a), cobbled
    deepslate from 1.17, by the newest installed backport. Every registered copy counts: Nether Update's blackstone,
    Caves & Cliffs' or Wild Update's cobbled deepslate, and Core's supplied `backportcore:blackstone` and
    `backportcore:cobbled_deepslate`. Each is an `inventory_changed` alternative to `get_stone`, named by the item's
    registry name, so Nether Update's own `netherupdatebackport:blackstone` criterion is the same one and never added
    twice. Re-applied after `/reload`.
*   The spawner, as in 1.19.3 and 1.20.3: in 1.19.3's Spawn Eggs tab, first (`ModernTabs.unlisted`, and
    `minecraft:mob_spawner` to `minecraft:spawner` in `creative/legacy_items.txt`); pick block on it gives one from
    1.19.3 (`creative.client.SpawnerPick`, Forge's input events, no patch; Ctrl keeps its data through P76); named
    "Spawner" from 1.13 and "Monster Spawner" again from 1.19.3 (`look/1.13/vanilla_text`, `look/1.19.3/vanilla_text`,
    Mojang's 1.13.2 and 1.19.3 names in all 19 languages); and 1.20.3's model with its inner faces (Core's 1.20.3
    piece replaces `models/block/mob_spawner.json`). The tab and pick block follow the inventory part of the look
    (`LookArea.INVENTORY`), the name and model the look version.
*   More vibration sources (`gameevent.GameEventEmitters`, patches P80-P83), each with vanilla's event and frequency.
    From 1.19: dropped items and falling blocks landing (hit_ground, damped by wool); stripping, tilling, paths and the
    daylight detector (block_change, no longer block_place); bows, crossbows and tridents released and shields
    lowered (item_interact_finish); spawners, chicken eggs and items placing an entity such as Game Drops' cushion
    (entity_place); snow golems' snow and villagers' crops (block_place); sheep eating tall grass, villagers
    harvesting and other `destroyBlock` calls (block_destroy); cauldrons filling with rain (block_change); chorus
    fruit (teleport); eyes of ender (projectile_shoot); broken paintings, item frames, armor stands and cushions
    (entity_die); hit boats, minecarts and armor stands (entity_damage); item frames filled, turned or emptied
    (block_change). With a 1.20 backport, 1.20.2's: witches drinking, sheep eating, rabbits eating carrots, totems,
    bone meal, evoker fangs and vexes, water potions putting out fire, and vehicles breaking. Bone meal and discs no
    longer post block_place.
*   Pistons can push and pull a mod's block that has a tile entity, if the block registers
    (`mechanics.PistonRules.allowTileEntity`, patch P84): Village & Pillage's composter moves with its level, as in
    1.14. A block a piston destroys posts block_destroy and, with a backport of 1.21.5, shows its breaking particles
    and sound (P85).
*   Leashed boats (`boat.BoatLeash`), 1.21.6's rules for vanilla's and the family's boats: a lead ties a boat to you,
    using it again unties it, shears cut it, sneak-using a boat ties the boats you hold to it, and a fence or knot
    takes them. The boat follows on 1.21.6's elastic rope (slack to 6 blocks, snapping past 12) and keeps its lead
    when saved. On with a backport of 1.21, or behind a backport's switch (`BoatLeash.require`).
*   The playersSleepingPercentage game rule (1.17, with a backport of 1.17; patches P86, P87): the share of players
    who must sleep to skip the night, with "n/needed players sleeping" above the hotbar. The Game Rules screen also
    lists Village & Pillage's doPatrolSpawning (1.15.2).
*   `GameEventEmitters.alreadyEmitted(world, pos)`: a mod that posts its own game event for a block a click changed
    (Buzzy Bees bottling a full hive: fluid_pickup) keeps Core from adding a block change, for state changes and block
    swaps alike.
*   1.15's copy_to_clipboard click action (`presentation.CopyToClipboard`): tellraw and other text components keep
    it, and clicking it in chat copies its value.

*   26.4 Deep Freeze systems (docs/PLAN_1_5_0.md stream 2; built on 26.4 Pre-Release 1, to diff at release):
    *   Freeze ticks (`freeze/`), 1.17's frozen counter with 26.4's rules, moved here from Caves & Cliffs so its powder
        snow and Game Drops' Freezing share it: 140 ticks, damage every 40 (five times for blazes, magma cubes and
        striders), the slowness, the frost overlay and the shaking; nothing freezes while on fire, in leather, or
        undead, polar bear or snow golem. Effects can hold the counter and set the damage (`registerEffect`). Settings
        page Freezing; `freezeDamage` is also Game Drops'. Below 26.4 (the newest installed backport older), 1.17 to
        26.3's two rules instead: the immune are strays, polar bears, snow golems and the wither, and the slowness
        needs ground that is not air.
    *   Speleothems (`speleothem/`): 26.4's `SpeleothemBlock`, shared by pointed dripstone and icicles: growth,
        thickness, falling segments (`backportcore:falling_speleothem`), stalagmite and falling stalactite damage,
        tridents breaking them. A fall onto a stalagmite counts 2.5 blocks longer from 1.21.5, 2 before it (by the newest
        installed backport).
    *   Monster Hunter and Monsters Hunted count the backports' hostile mobs (`advancement.MonsterHunter`).
    *   Adventuring Time follows 26.2 to 26.4's lists: the sulfur caves (26.2), the dappled forest (26.3) and the ice
        caves (26.4, Pre-Release 1's 57 biomes), each counted when Game Drops is installed at that version. The
        criteria read an underground biome first (`AdventuringTime.standingIn`), so the sulfur and ice caves under
        1.12.2's columns count. `ice_caves` is one of today's biome ids (`BiomeLocate.TODAY`).
    *   `/locate biome`: a biome source can leave the rest to the ones before it (`BiomeLocate.next`).
    *   The frostbite's spawn egg in the modern egg layer.
    *   Darkness hook (`presentation.Darkness`): the mod that owns Darkness (Wild Update 1.2.0) registers its factor and
        Darkness Pulsing, and the 26.1 lightmap reads them from it instead of reaching into Wild Update's classes. An older
        Wild Update without the hook is still read the old way.
    *   26.4's look and feel (`versions.Look264`): Improved Fog (Video Settings; off in Fast, on in Fancy and
        Fabulous), the Repeat Recipe/Trade key (R) in the recipe book, names on the recipe book's tabs, Other Players
        (P, and the pause menu icon after Friends) with Player Options' Mute, which hides a player's chat this session.
    *   Creative tabs in 26.4's order once the inventory part looks like 26.4 (`creative/order_26_4.txt`, from 26.4
        Pre-Release 2's `CreativeModeTabs`; 26.3's before that). `vanilla_order.txt` has 26.4's 27 new items, so Game
        Drops' frostbite egg, ice ball, icicle, ice crystal, brittle ice, Flurry disc, packed ice and snow brick sets
        and calcite sets get a vanilla tab instead of "not a vanilla item". Chiseled soulshale stays out, as in 26.4.
    *   Walls under a honey block (26.4 Pre-Release 2's `#wall_side_shape_override`): from 26.4 they read its outline
        (tall sides, no post on a straight run); before 26.4 its collision, as vanilla (low sides, post kept). Before,
        Core's walls went tall under honey at every version.
*   Modern blocks supplied by Core (`supply/`). `structure/ModernBlockScan`
    reads every block name the structure files would place (`.nbt` palettes and jigsaw final states in `data/` and
    `assets/`, processor outputs in `data/*/worldgen/`, in mod jars and drop-in packs), brought up to date and cached
    against each jar's size and date. `config/backportcore/modern_blocks_report.txt` says what this game places for
    each. On the family's structures and three public packs (Dungeons and Taverns, Towns and Towers, Explorify; 9,875
    files) Core alone left out 511 names, 1.74 million blocks; the full family 35.
*   The first 30 of those as decorative copies, `backportcore:<name>`: deepslate, cobbled, polished, bricks, tiles and
    tile stairs; blackstone, polished, bricks, brick stairs and slab; polished tuff and slab, chiseled tuff, tuff
    bricks, chiseled tuff bricks; waxed copper, weathered copper, cut, weathered cut, chiseled, weathered chiseled,
    grate and weathered grate; mud bricks, pale oak planks and log, crimson planks, chiseled nether bricks, iron chain.
    Numbers, models, textures and names are 26.3's, from `tools/supplied-blocks/generate.py` (reads `Blocks.class`
    through `javap`, plus the loot tables, tags and assets). No behavior; 1.12.2's closest sounds.
*   A copy is registered only when a structure file names the block and its owning backport has not registered it.
    `config/backportcore/supplied_blocks.txt` keeps each one registered from then on. In structures they come after
    1.12.2's own blocks and before stand-ins (`ModernPalette.Resolved.via` names the step). Copies use the owner's
    metadata and rename both ways: adding Caves & Cliffs to a world turns `backportcore:deepslate` into
    `cavesandcliffsbackport:deepslate` with its state, and removing it turns them back (blocks and items, slabs with
    their doubles). Dedicated server: placed, C&C added, C&C removed, 12 of 12 checks each time. Self-test group
    `supplied`; client test `ClientSuppliedTests` (`BACKPORTCORE_SUPPLIED=1`): every state and item has a model.
*   Slice 3: every decorative block newer than 1.12.2 the generator can show, 436 of 26.3's 626 new blocks (184 are
    left out and listed in `tools/supplied-blocks/skipped.txt`). New shapes: walls, fences, fence gates, doors,
    trapdoors, buttons, pressure plates, lanterns, leaves, plants, carpets, bars and glass. The generator now takes
    every new block rather than a list, finds each block's owner in the family's release jars (the earliest update
    that ships it), and records an owner's metadata where it is not vanilla's (Tricky Trials' chains). A plant's
    outline is today's; mangrove leaves and bushes are tinted as today.
*   Today's block sounds: the 55 sound types 1.12.2 lacks are Core's own events with today's files, volume and pitch
    (`supply/SuppliedSounds`, `sounds/modern/`); deepslate bricks sound like deepslate bricks.
    `-Dbackportcore.suppliedcheck=true` compares every copy's metadata with its installed owner's: with the whole family
    installed, 408 rows and 1,502 states, none different.
*   Size and time: the jar grows from 3.8 MB to 9.9 MB, of which 4.9 MB is sounds and 0.6 MB the blocks' models,
    blockstates and textures. Scanning the family's and three public packs' 9,875 structure files takes 2.3 to
    2.9 s on the first start, nothing once cached; registering 390 copies takes about 100 ms. A dedicated server with the packs is ready in 7 s against 4 s without them
    (the packs' own structures included); a dev client with all 488 copies reaches the title screen about 1 s later
    than with 21.
    Round trip on a dedicated server with Caves & Cliffs and Tricky Trials added and removed: 22 of 22 checks each
    time (doors, walls, slabs, buttons, bars, copper chains). Self-tests: group `supplied` 919/0; client 9,758/0
    (every state and item of 496 blocks has its model and texture).

*   Settings pages for mods that build their own `Configuration` (`BackportSettings.register(modid, config, categories...)`):
    each named top-level category is a row with its subcategories after it; `BackportSettings.hint` stands in for the
    `@Setting` annotations (`client`, `server`, `hidden`, `newChunks`, `vanilla=`, `list=`, `icon=`, `toggle=`). Done saves
    the file and posts the config-changed events. Settings screenshots also cover each non-family page.
*   1.14's light update packet (`light/LightUpdates`, channel `backportcore_light`, no patch): a listener on every
    server world collects the sections `notifyLightSet` reports; at the end of the world's tick each collected chunk
    its players already have gets those sections' sky and block light (`light/client/LightUpdatesClient` copies them
    in and redraws). 1.12.2 sends a chunk's light only with the chunk, so light the server changed later with no
    block change there (a neighbor's decoration, light spreading in from a chunk generated after) stayed wrong on the
    client until a block update nearby; F3+A did not help. Under Update Aquatic's water (light drops one a block)
    that was whole chunks of sea floor brighter or darker than the rest at night, and see-through looking ice. Client
    test `ClientLightTests`; in a Showcase copy, flights over warm, frozen and plain oceans went from 9 and 5 such
    chunks to none.
*   1.20.2's player preview in the inventory (P78, `presentation/client/InventoryPreview`, Inventory look area): the
    player in the survival inventory and the creative Inventory tab is centered on its black box and clipped to it, so
    an elytra-flying or riding player no longer covers the armor slots and the hotbar. Off with the Inventory switch
    (or before 1.20.2): 1.12.2's preview.
*   Gliding while looking straight up no longer kicks the player with "Invalid move player packet received" (P79,
    1.16's guard). Vanilla 1.12.2 divides by the horizontal look length while gliding; with OptiFine's Fast Math a
    look of exactly 90 degrees makes it zero, the position NaN, and the server or LAN host kicks the player.
*   `DynamicTrees.growing()`: true while a backport's `DynamicTrees.grow` call is growing its tree, so an add-on can
    tell a tree a backport asked for (and decorates itself) from one Dynamic Trees' biome worldgen placed.
*   Pause menu: other mods' buttons that overlap Core's layout (1.12.2's free row, now the icon row or Give Feedback
    row) move below it (`MenuScreens.onInitLast`, LOWEST priority, so buttons added after Core's layout are moved too;
    `movedForeign` for the client self-test).
*   A mod that registers its own tile entity under one of 1.12.2's ids (`registerTileEntity(X.class, "mob_spawner")`;
    an id without a namespace is `minecraft:`) is named in the log, with its jar, at load complete and when a server
    starts (`util/VanillaTileEntityIds`). That silently replaces vanilla's entry, and every vanilla block of that kind
    then fails to save ("is missing a mapping! This is a bug!") and loses its contents on reload. Report only: putting
    vanilla back would break the other mod's own tile entities. Self-test group `teids`.
*   Trims on Modded Armor (`CoreConfig.rendering.moddedArmorTrims`) is hidden while it is tested: `@Config.Ignore`, off
    unless the client starts with `-Dbackportcore.moddedArmorTrims=true`. With it on, other mods' armor icons get an overlay
    fitted to each icon (`assets/backportcore/armor_trim_icons.json`, 107 overlays for 223 RLCraft Dregora pieces;
    other icons get vanilla's overlay kept to the armor's body, `IconShapes.clip`). Armor with a model of its own shows
    the trim on that model's own boxes where its texture is drawn (`ProjectedTrim`), not on horns, spikes, teeth or
    fins, nor on flat planes (`armor_trim_models.json` overrides per model; none needed in Dregora). Hats, crowns,
    masks, glasses and the like are untrimmable (`ArmorTrims.isTrimmable`, both sides). Fixed: RLMixins' parasite
    armor and Undead Rising armor showed no trim, as asking for their model a second time hid all its parts.
*   1.19.3's creative tabs list the dragon egg (Functional Blocks, after the dragon head) and, with Village & Pillage
    Backport, its ominous banner (after the banners), as 22w42a added them (`ModernTabs.unlisted`). The spawner has
    1.19.3's tooltip (22w44a, `SpawnerPick.tooltip`): the mob it holds, or "Interact with Spawn Egg:" / "Sets Mob
    Type" (26.3's words in 18 languages). Both follow the inventory part of the look from 1.19.3.
*   Fixed: with a resource pack that has its own creative `tabs.png` (Default Dark Mode, in RLCraft Dregora), 1.19.3's
    tabs (P47) read the pack's 1.12.2-layout sheet at 1.19.3's 26-wide places: the tabs looked squeezed and overlapped,
    and Search and the inventory showed the pack's red "UN SEL" and blue "SEL" legend boxes. Core's own 26-wide sprites
    are drawn only when the bound `tabs.png` is Core's (`ModernTabs.modernSprites`, rechecked each resource load);
    otherwise the pack's 1.12.2 sprites are cut to 26 wide. Client self-test scene `creative-pack-tabs`.
*   1.17's frozen hearts (`freeze.FrozenHearts`, `FreezeClient.healthPost`): a fully frozen player without poison or
    wither gets 1.17's frozen sprites (`icons.png` u 178 and 187, hardcore v 45, from the 1.17 texture layer) over
    Forge's health bar, at its places; the hearts just lost show frozen too (FROZEN cannot blink). With the textures part
    of the look at 1.17 or later. A mod that cancels the health bar keeps its own. Self-test step `freeze: 1.17's frozen hearts`.
*   Wording: 1.17's "Dirt Path" (`tile.grassPath.name`, `look/1.17/vanilla_text`, 1.17.1's 18 languages) and 1.20.3's
    "Short Grass" (`tile.tallgrass.name`, `tile.tallgrass.grass.name`, `look/1.20.3/vanilla_text`, 1.20.3's).

# 1.4.9

*   Dynamic Trees (0.9.x, modid `dynamictrees`) support, `compat/DynamicTrees` (`DynamicTreesLink` is the one class linking against it, `deobfProvided`). Dynamic Trees denies 1.12.2's TREE, BIG_SHROOM and CACTUS decoration by the biome at the chunk's corner; 1.12.2 decorates with the biome at corner + 16. Next to a biome Dynamic Trees leaves alone (every backport biome, other mods' biomes without an add-on) a vanilla-decorated chunk kept its static trees beside Dynamic Trees' own, and a backport-decorated chunk lost its trees. Core re-answers those events at LOWEST priority by the decorating biome (`DynamicTrees.decide`): DENY where Dynamic Trees replaces that biome's trees; a DENY lifted only where Dynamic Trees' rule for the corner biome explains it.
*   `DynamicTrees.replacesTrees` and `replacesCactus` (world, biome or pos) for a backport placing trees outside those events; `grow(world, pos, random, feature)` grows Dynamic Trees' species for one of today's vanilla tree features (oak, fancy oak, birch, super birch, spruce, pine, mega spruce/pine, jungle, mega jungle, acacia, dark oak; 1.14's `normal_tree` names too) where it replaces the biome's trees, for structures' trees; `biomeData(json)` adds a backport's Dynamic Trees worldgen JSON before the pack's `config/dynamictrees/worldgen.json`.
*   Self-test group `dynamictrees` (`DynamicTreesTests`); `selftest/dynamictrees/DynamicTreesCheck` (`gradlew dynamicTreesCheckJar reobfDynamicTreesCheckJar -Pselftest`) checks a real server with Dynamic Trees, which needs Forge 2859 or later and never loads in the 2847 dev environment.
*   JEI and HEI keep their item list clear of the active effects beside the inventory (P57, 1.18 and later): `compat/InventoryEffectsJei` (`@JEIPlugin`, loaded only by JEI or HEI) hands JEI Core's backgrounds as extra GUI areas (`IAdvancedGuiHandler.getGuiExtraAreas` for every `InventoryEffectRenderer`), as modern JEI does with vanilla's. JEI 1.12 knew only 1.12.2's column left of the inventory; its list sat right of the inventory, under Core's column, which drew over it. `InventoryEffects.areas(gui)` gives the backgrounds' places; the layout is 26.3's `EffectsInInventory` as before (none under 32 pixels of room, compact under 120, fitted to the text and clipped with a tooltip above). Client self-test `ClientEffectsTests` (also with `-PwithMods=<JEI or HEI jar>`).
*   `DynamicTrees.grow` also takes another mod's Dynamic Trees species by its full name (`dtbackport:cherry`, `dynamictrees:spruce`): it grows wherever Dynamic Trees generates trees in the dimension, so a backport's own decoration keeps its trees' places and only the trees become dynamic. That is how the new add-on **Dynamic Trees - Backport** (cherry, mangrove, azalea, pale oak, poplar) gets its trees into the backports' biomes.
*   Update notices (`settings/Family.java`, `updates/*.json`) name this release: Core 1.4.9, Village & Pillage 2.7.6, Buzzy Bees 1.1.3, Caves & Cliffs 1.1.6, Wild Update 1.1.4, Trails & Tales 1.0.5, Tricky Trials 1.0.3, Game Drops 1.0.2.

# 1.4.8

*   Update notices (`settings/Family.java` latest versions, `updates/*.json`) know the 2026-11-24 releases: Core 1.4.7, Update Aquatic 1.2.3, Village & Pillage 2.7.5, Buzzy Bees 1.1.2, Nether Update 1.1.2, Caves & Cliffs 1.1.5, Wild Update 1.1.3, Trails & Tales 1.0.4, Tricky Trials 1.0.2, Game Drops 1.0.1. The table still listed Core 1.4.6, Caves & Cliffs 1.1.4 and older; the JSONs Core 1.4.4 and older.

# 1.4.7

*   Every backport feels like its version on its own: Core now owns each update's look and feel that is not tied to one backport's content, and applies it up to the newest installed backport (`Presentation.core(version)`, `presentation/versions/LookNNN`). Caves & Cliffs alone has 1.13's command suggestions, 1.14's Scroll Sensitivity, 1.15's Sneak and Sprint toggles and 1.16's F3 + F4. Music and panoramas stay in the backports.
*   Moved in: 1.13's Biome Blend (P68), Command Suggestions, F3 + C, F3 + I, F3 text and furnace recipe book (Update Aquatic); 1.14's Scroll Sensitivity, Discrete Scrolling, F3 + N, F3 + Esc and F3 chunk line (Village & Pillage); 1.15's Sneak and Sprint Hold/Toggle, window title and F3 text (Buzzy Bees); 1.16's Entity Distance, Distortion Effects (P70, P71), FOV Effects, F3 + F4 game mode switcher, F3 + N and F3 text (Nether Update); 1.18's Hide Lightning Flashes, Autosave Indicator, clouds at 192, fog and F3 rows (Caves & Cliffs); 1.19.4's Damage Tilt, Glint Speed and Glint Strength (P73 to P75) and F3 allocation rate (Wild Update); 1.20's window icon, Ctrl + scroll GUI Scale, F3 + 1 and F3 + 2, 1.20.5's Menu Background Blur, loading and dimension screens, shield pose and Ctrl + pick block (P76) (Trails & Tales); 1.21.x's Reduce FPS When, High Contrast Block Outlines, Invert Mouse X, Sprint Window, Save Unsent Chats, air bubbles, rarity tooltips, fog and loading screen (Tricky Trials). With them each version's title and startup logos, widgets, check box, Accessibility icon, multiplayer warning, splashes, wording and changed defaults.
*   Options keep their backports' ids, so saved values carry over. Buzzy Bees' Sneak and Sprint toggles move from its config to the options.
*   Older backport jars still work with this Core: an older jar's copy of an option Core owns follows Core's (`PresentationOption.mirror`: one button, one value); an F3 text, fog or music step of the same version and name is left out (`OrderedSteps`); Core leaves its own event handler or patch off while the older jar's class is on the class path (`LegacyCopies`).
*   `Presentation.core`, `coreContribution`, `Contribution.isCore`, `PresentationOption.ownedByCore`/`canonical`, `LegacyCopies`, `MenuBackground.menuTile`. Core registers its first sound, `backportcore:ui.hud.bubble_pop`.
*   Update Aquatic 1.2.3, Village & Pillage 2.7.5, Buzzy Bees 1.1.2, Nether Update 1.1.2, Caves & Cliffs 1.1.5, Wild Update 1.1.3, Trails & Tales 1.0.4 and Tricky Trials 1.0.2 drop their copies and require this Core; older releases keep working with it.

# 1.4.6

*   The recipe toasts' small block is at (3, 3), as 1.13.2 and 1.14.4 draw it: P66's crafting table and the smelting books' blocks were a pixel low. `SmeltingToast` draws its book's block only from the toasts' 1.13 look (`VanillaRevisions.recipeToastIcon`), as P66 does; with the toasts' look off both toasts are 1.12.2's, the output alone. A smelting book can have no screen (1.14's campfire: no container is its own, no tabs) and still unlock and toast its recipes.
*   Fixed a crash 20 to 30 seconds after launch on Android launchers (PojavLauncher, Zalith): their LWJGL 3 lacks `ALC10.alcIsExtensionPresent`, which `presentation.client.SoundDevices.createAL` called through LWJGL 2's API. A `LinkageError` there now falls back to 1.12.2's own `AL.create()`, without the device choice and Directional Audio; the HRTF query and `remake` catch it too. Self-test hook `SoundDevices.testMissingCalls`.
*   Fixed lit redstone torches breaking into black and purple particles with the 1.21 models (Newest Look 1.21 or later): `lit_redstone_torch.json` and `_wall.json` named their particle texture through a variable defined in the same model, which 1.12.2 cannot resolve ("upward reference"). They now name `blocks/redstone_torch_on`.

# 1.4.5

*   `locate.BiomeLocate.layers(world)`: 1.12.2's own column biomes as a `Sampler`, for a backport's `source` that answers a few places itself (Game Drops' sulfur caves under 1.12.2 terrain) and hands the rest to the layers.
*   P67 (`asm/RenderChunkMoveTransformer`): a render chunk the frustum moves is marked for a rebuild, as 1.18.2's `RenderChunk.setOrigin` (`reset()`: `dirty = true`). 1.12.2 emptied it (`CompiledChunk.DUMMY`) and waited for a chunk packet; when the data was already on the client the section stayed empty and blocked the culling walk: holes to the sky until F3 + A.
*   P66 (`asm/RecipeToastTransformer`): 1.13's recipe toast draws the crafting table at 0.6 scale behind the output (`VanillaRevisions.recipeToastIcon`, the toasts' look from 1.13, which `LookArea.TOASTS` now offers). 1.12.2 drew the output only.
*   Ocean monuments in Realistic Terrain Generation worlds only where RTG's terrain is deep water (`worldgen.MonumentTerrain.deepEnough`, called by `ModernMonument` and open to a backport's own monument rule): at least 15 blocks of water within 16 blocks of the chunk's block (9, 9), water within 29, read from RTG's cached landscape at the biome check's 1:4 cells. RTG builds a biome it has no realistic biome for as plains (Update Aquatic's deep oceans in 1.2.2) and blends small deep ocean patches into lakes, so the biome rule alone put monuments on land and in ponds. Generation, `/locate` and explorer maps all ask the same check. Other worlds keep vanilla's rule. `selftest/monument/MonumentCheck` (`gradlew monumentCheckJar reobfMonumentCheckJar -Pselftest`) surveys a real server's monuments against the terrain.
*   `structure.CutTrees`: after a structure builds its part of a chunk, every decayable leaf within 6 blocks of its
    pieces with no log within 6 steps through leaves (26.3's `LeavesBlock` distance) is removed, with any snow layer on
    it. 26.3 places template air (`SinglePoolElement` ignores only structure blocks) and its cut-off leaves count up
    to 7 and decay; 1.12.2's generated leaves never check. Run by `FreezeTopLayer.afterBuilding` (villages, outposts,
    Caves & Cliffs' structures), `ScatteredStructure`'s driver and `ModernTemples`. Reads loaded chunks only.
*   Texture layers: 1.14's status effect icons put back into the inventory sheet (from 1.15's layer on), and 1.18's
    wither, 1.18/1.19's vindicator, 1.20/1.21's blaze and clouds (the parts left blank are ones 1.12.2 never draws).
*   26.2's pause menu (Game Drops Backport and newer): one row of 20 by 20 icon buttons under Advancements and
    Statistics, 4 apart and centered, as 26.2's and 26.3's: Report Bugs, Give Feedback, Friends and Player Reporting,
    with their names as tooltips; the grid sits at a quarter of the free height as 26.2's does. Friends is inactive
    in a demo; Player Reporting is inactive in your own world with nobody else in it ("There are no players to report
    in this world"). Friends and Player Reporting are Mojang's online services: clicking either shows 26.3's system
    toast, the button's name over "Not available in this version" (18 languages). Shown only when a backport supplies
    the `pause_menu/bug` and `pause_menu/social_interactions` sprites (the 1.14 text row stays otherwise); Friends
    and Player Reporting each need theirs (`friends/friends`, `pause_menu/player_reporting`).
*   26.3's system toast (`presentation.client.SystemToasts`, drawn by Core: 1.12.2's toast slots are 160 wide): a
    yellow title over white lines split at 200, `max(160, widest) + 30` wide, slid in and out from the right over
    600 ms and shown 5 s, on the `toast/system` sprite a backport supplies (else 1.12.2's system toast).
*   Fixed `/tick rate` below 20 slowing menus and the title screen. 1.12.2 gives a screen its mouse and keys once a
    tick, so every open screen answered at the server's rate; 26.3 gives them every frame. While the client ticks
    slower than 20 per second, an open screen now also gets its input every frame. The timer's tick length is now
    set at the start of every frame, as 26.3's `DeltaTracker` asks for it, so leaving a slowed world is back at 20
    per second on the title screen's first frame instead of after one slow tick. As in 26.3, the world, the player
    and screen ticks still run at the server's rate; freezing never stops players.
*   Data-driven structures (`structure.DataStructures`): Core reads today's `data/<ns>/worldgen/structure_set` and
    `worldgen/structure` files from every mod jar and from structure packs in `config/backportcore/structures/`
    (folder, `.zip` or `.jar`, datapack layout; `DataPacks`) at load complete, and generates each `random_spread` set
    of `minecraft:jigsaw` structures as 26.3 does: `DataPlacement` (frequency and its four reduction methods,
    exclusion zone, locate offset), `HeightProviders` (every height provider and anchor), the stub of
    `JigsawPlacement.addPieces` (start jigsaw name, heightmap projection, dimension padding, pool aliases), then
    `ModernJigsaw`; weighted sets pick as `ChunkGenerator.createStructures`. Biomes by id, list or tag (`DataTags`;
    26.3's biome tags ship in Core), terrain adaptation, liquid settings and spawn overrides. `/locate structure` finds
    them by id. Starts save as `BCData`, pieces as `BCDataPiece`. Other placement and structure types, ids a backport
    already generates and the new `structure.blacklist` are skipped; `structure.dataStructures` turns it off.
    `JigsawPools` and `ModernTemplate` also read `data/<ns>/worldgen/...` and `data/<ns>/structure/` (or
    `structures/`). `JigsawPiece.applyWaterlogging()`, `BiomeLocate.sampler(world)`.
*   Today's jigsaw block, `backportcore:jigsaw` (`block.CoreBlocks`, `TileEntityJigsaw`, `JigsawNetwork`,
    `block.client.JigsawScreen`), Core's first block: 26.3's twelve orientations, placement, model and textures; an
    operator block (creative mode and permission level 2 to place, open or break it), hardness -1, no drops; 26.x's NBT
    keys; 26.3's edit screen (Target Pool, Name, Target Name, Turns Into, both priorities with tooltips, Joint Type for
    vertical jigsaws, Levels 0 to 20, Keep Jigsaws, Generate, Done, Cancel; 18 languages from 26.3's files) and its
    two packets on channel `backportcore_jigsaw`, checked for an operator on the server. Generate is
    `ModernJigsaw.generate`, 26.3's `JigsawPlacement.generateJigsaw` on Core's assembler (`ModernJigsaw.layout` without
    placing). `TemplatePlacement.keepJigsaws`. `ModernTemplate` reads a 1.12.2 structure block's `backportcore:jigsaw`
    blocks as jigsaws, reads templates from the world (`structures/`, `generated/`, folder data packs) when no jar has
    them, and `JigsawPools` reads pools from the world's folder data packs. A jigsaw's `minecraft:structure_void` final
    state places nothing (it placed a structure void), and a 1.12.2 block name works as a final state. `minecraft:jigsaw`
    resolves to the block in `ModernPalette`, and 1.19.3's Operator Utilities lists it. Saving in today's format is not
    done.
*   The arm swings on a drop (`presentation.client.DropSwing`, no patch): the drop key from 1.15 (`InputEvent`, the
    checks `processKeyBinds` makes), every client-side `ItemTossEvent` of the player from 1.16 (`Player.drop`'s
    client swing: inventory throws, clicks outside, creative). Checked against 1.15.2, 1.16.5 and 26.3's code.
*   1.21.2's clouds (`presentation.client.ModernClouds`, `VanillaRevisions.modernClouds()`, the sky's look 1.21.2, P26's
    early return): 26.3's `CloudRenderer` mesh in six display lists with a depth pass first; 1.12.2's inner walls
    showed through as a grid. Off for a world's own cloud renderer and an OptiFine shader pack. Video shots
    `video-clouds-*`.
*   26.1's lightmap (`presentation.LightmapColors`, `presentation.client.ModernLightmap`, `VanillaRevisions.modernLightmap()`,
    the sky's look, which now lists 26.1; patch P65 at the head of `EntityRenderer.updateLightmap`): 26.3's
    `lightmap.fsh` with its environment attributes per dimension (block light tint, sky light color and factor on the
    day timeline with rain and thunder, ambient light, Night Vision color), Forge's `getLightmapColors` still per cell,
    Wild Update's Darkness taken in. Steps aside for an OptiFine shader pack and OptiFine's custom lightmaps. Checked
    cell by cell against the shader in `LookFeelTests`; video shots `video-light-*`.
*   1.19.4's Create New World (23w05a; `presentation.client.CreateWorldTabs`, the menus part): tabs Game (World Name,
    Game Mode, Difficulty, Allow Commands), World (World Type and Customize, the seed, Generate Structures, Bonus
    Chest) and More (Game Rules, and other mods' buttons), Create New World and Cancel below, laid out as 26.3's.
    1.12.2's `GuiCreateWorld` stays the screen and makes the world, so the settings are 1.12.2's and other mods'
    buttons, events and reflection keep working. Difficulty starts at the Difficulty option (1.12.2's new worlds take
    it); another choice is set on the new world's first tick (`gamerules.NewWorldDifficulty`).
    1.19.4's light dirt before 1.20.5, the blurred panorama and the tab sprites a backport supplies (else drawn) from
    1.20.5; "Allow Commands" from 1.20.5; the selected tab's label over its background from 1.21.11. Escape goes
    back, Ctrl + Tab changes tabs. 13 new lang keys, 26.3's words in 18 languages.
*   26.3's menus, each from the version that brought it:
    *   1.20.5's header and footer (`client/HeaderFooterLayout`, a documented helper for any screen): the title centered
        in a 33-high header, Done (200 wide) or a row of buttons 8 apart in a 33-high footer, the contents between.
        Skin Customization, Music & Sounds and Chat Settings become 26.3's scrolling lists of their own buttons (rows
        25 high, the list background and separators); Accessibility, Controls, Mouse Settings and Online Options are
        lists between the separators; Key Binds has its list between them and Reset Keys and Done in the footer.
    *   Options as 26.3's: a 61-high header with the title and FOV beside Online... (1.18; Realms Notifications moves
        to the new Online Options screen), the grid from 30 under it, Telemetry Data (1.19.3, greyed out; from 1.20.5
        with the tooltip "Telemetry is disabled.") and Credits & Attribution (1.19.4) after Accessibility Settings.
        Before 1.20.5 the two new buttons are a fifth row of 1.19.4's grid. Allow Server Listing is left off Online
        Options: it travels in the client information packet of 1.18 and later, which 1.12.2's has no field for.
    *   Credits & Attribution (1.19.4, `client/CreditsAndAttributionScreen`): Credits (1.12.2's end credits, back to
        this screen after), Attribution and Licenses (Mojang's links, through the link confirmation), Done. The title
        screen's copyright text opens it (1.19.4's `PlainTextButton`; 1.12.2's rolled the end credits).
    *   The multiplayer warning in the newest version's layout: 1.20.5's centered column (title, message, check box,
        Proceed and Back, 8 apart), and from 1.21.9 26.3's message box: framed as the text field, `width - 100` wide,
        as tall as the text, single-spaced, scrolling only when taller than `height - 100`. The old screen's text ran
        at 18 pixels a line from x 25 to the right edge.
    *   Edit World as 1.20.5's centered column (`client/EditWorldScreen`): Enter Name, the name box, Reset Icon, Open
        World Folder, Make Backup, Open Backups Folder, Optimize World, then Save and Cancel; the title at 15.
    *   Select World's and Play Multiplayer's Cancel reads Back (1.20.2); the title screen's Realms button reads
        Minecraft Realms in full (Forge 1.12.2 shortened it).
    *   New lang keys in 18 languages (Online Options, Telemetry Data, Credits & Attribution, from Mojang's files).

*   The options rows and screens 26.3 has that the family lacked,
    each Core's own option from the version that added it, with vanilla's text in 18 languages:
    *   1.19.4's accessibility onboarding: on the first start the welcome screen with Narrator, Music & Sounds...,
        Accessibility Settings... and Language..., once, before the title screen.
    *   1.19.4's Notification Time (P50): toasts, subtitles and the held item's name stay 0.5x to 10x as long.
    *   1.19.4's High Contrast: the built-in High Contrast pack from the newest backport that has its art
        (`Contribution.highContrast`; Game Drops Backport's 26.3 pack), with 1.12.2's `widgets.png` made from its
        button, language and lock sprites. Greyed out without one, as vanilla's without the pack.
    *   1.21.3's Rotate With Minecarts: greyed out, as vanilla's outside a world with Minecart Improvements
        (`Presentation.setMinecartImprovements` for a backport that adds the experiment).
    *   Accessibility Settings in 26.3's order from 1.21.9.
    *   26.2: Touchscreen gone from Mouse Settings.
    *   26.3's Quit Shortcuts (P51): off, Alt + F4 (Cmd + Q) no longer quits. 26.3's Right Click Emulation (macOS):
        Control + left click is a right click.
    *   1.18's Device (P52): pick the sound output device; the sound system restarts on it. 1.19's Directional Audio
        (HRTF) where OpenAL has it (Cleanroom's LWJGL 3; LWJGL 2's OpenAL has no HRTF, so the row is not shown there).
        Music & Sounds in 26.3's layout from 1.18.
*   API: `PresentationOption.activeWhen(supplier, inactiveTooltip)`: an option shown greyed out.
*   1.12.2's question and message screens as the newest installed version lays them out (`client/MessageScreens`,
    `VanillaRevisions`; the screens stay 1.12.2's objects, so every mod's `GuiYesNo` keeps working):
    *   yes/no questions (`GuiYesNo`: delete world, delete server, the death screen's quit question, every mod's): 1.17's
        buttons under the message, 1.19.1's centered title and message, 1.21.6's column (26.3's `ConfirmScreen`: title,
        message, then the two buttons, 8 apart, centered on the screen; an empty message takes no line);
    *   leaving a singleplayer world: "Saving world" while the server saves, 1.13's over the dirt, 1.20.5's in its framed
        box, 1.21.11's box 12 lower (Forge's "Shutting down internal server..." until now);
    *   the disconnected screen: 1.20's centered reason (white), message and 150-wide button, 1.21's 200-wide button;
        the wording ("Back to Server List") is the backports' vanilla text;
    *   out of memory: 1.20.5's header, framed message and footer with Back to Title Screen and Quit Game;
    *   the working screen (deleting a world, joining one) without 1.12.2's lone " 0%" (1.14).
*   Widgets: a slider's handle lights up under the mouse (1.14, P62) and a focused text field's frame is white (1.16,
    P61), on vanilla's, Forge's and Core's sliders and fields. The check box (multiplayer warning, Optimize World) is
    1.20.2's when a backport supplies the `widget/checkbox` sprites: 17 square, its label beside it, framed white once
    clicked. Compared with 26.3's sprites: the slider track, button, scroll bar and text field already match.
*   The End credits from 26.3's `texts/credits.json` and `postcredits.txt` when a backport supplies them (1.17's
    `WinScreen` reading: sections, disciplines, titles and names), drawn by 1.12.2's screen.
*   Active effects beside the inventory (`InventoryEffects`, patch P57 on `InventoryEffectRenderer.drawScreen`): from
    1.18 a column right of the survival and creative inventories, 120 wide with names or 32 wide (icon only, name and
    time as a tooltip) as the room allows, and the inventory no longer moves right (Forge's `PotionShiftEvent`
    cancelled). From 1.21.11 each background fits its text (at most the room less 7), names cut to fit, levels up to
    X, and ambient effects on their own sprite. Backgrounds from the `container/inventory/effect_background*` sprites
    when supplied, else `inventory.png`'s, sliced with 4-pixel edges.
*   One system toast drawer: `SystemToasts` takes 26.3's ids (`SystemToasts.Id`: display time; `add`, `addOrUpdate`,
    `forceHide`, `get`, `clear`) and shows several at once in `ToastManager`'s five 32-pixel slots, one sound a frame.
    Before 26.2 a toast is one title and one message line, as wide as its first text; from 26.2 both wrap at 200 and
    the width follows each update. `SystemToasts.notificationTime` for 1.19.4's Notification Time. Trails & Tales'
    toasts now go here. `addOrUpdate(title, message)` kept.
*   Recipe book search box (patch P58 on `GuiRecipeBook.render`, and Core's furnace books): 1.16's gray italic
    "Search..." while empty and unfocused, 1.20.5's position (one up, 81 wide), and 1.21.2's magnifier: a click left
    of the box focuses it. 18 languages.
*   F3 + 2 from 1.20.2 (`FrameCharts`): the FPS chart (bottom left) and, on your own server, the TPS chart (bottom
    right) in place of the lagometer: colored bars, min/avg/max, 30 and 60 fps lines, the frame limit line, the tick
    rate. F3 + 1's profiler pie at the GUI scale, above the charts, as 1.20.2's (patch P60 on `Minecraft.runGameLoop`).
    `DebugCharts.Samples` takes several values a sample.
*   Subtitles take Text Background: Everywhere's opacity (patch P59 on `GuiSubtitleOverlay`).
*   Debug Options: `tps`, `looking_at_fluid`, `looking_at_entity`, `sound_mood` (1.21.9), `heightmap` (1.21.11) and
    `detailed_memory` (26.1), each worded as vanilla's (`DebugParts`; `DebugParts.setMood` for a cave mood). From
    1.21.9 the parts are laid out in vanilla's two columns: version and FPS on top, plain lines split half and half,
    then the groups. Lines of other mods follow in their own column.
*   The ominous bottle is Tricky Trials Backport's in `ItemOwnership`: 1.21 added it (Village & Pillage's until now).
    Bad Omen stays Village & Pillage's. A world's `villagerbackport:ominous_bottle` becomes Tricky Trials' as it loads
    (`CopyRemapping`), also with Village & Pillage removed.
*   Fixed: copies were never renamed to their owner's blocks, items and effects when the owner was added to a world.
    `CopyRemapping` read Forge's `getMappings`, which holds only Backport Core's own missing names; it now reads them
    all.
*   Today's commands 1.12.2 lacks, in `command/`, each behind its own server setting (`commands.*`, read when a world
    loads): 1.20.3's `/tick` (P38 server loop, P39 freezing on both sides, P40 the client; the client's timer follows
    a server slower than 20 per second; state and steps on channel `backportcore_tick`), 1.20.2's `/random` (26.3's
    Xoroshiro sequences, checked against the 26.3 jar; saved as `data/backportcore_random_sequences.dat`), 1.19.4's
    `/ride`, 1.21.2's `/rotate`, 1.15's `/spectate` and 1.14's `/teammsg` (`/tm`). Permission levels as 26.3's.
    Survey of the rest: `family-notes/COMMANDS.md`.
*   Fixed ground spawns inside blocks that hold water (P37): 1.12.2's on-ground check (`canCreatureTypeSpawnBody`)
    asks only that the feet and head blocks are not liquid material, so with Fluidlogged API kelp, seagrass and any
    waterlogged block passed. `performWorldGenSpawning` never calls `getCanSpawnHere`, so Lycanites' own liquid check
    did not run either: in a Dregora test world 559 of 788 bobekos were in the sea. Both blocks now must hold no water
    (current Java's `isValidEmptySpawnBlock` fluid check).

# 1.4.4

*   API: `Waterloggable.waterFlowsThrough(state, world, pos, side)`, handed to Fluidlogged API as `canFluidFlow` (null
    keeps its face-shape rule). A full collision box answers false, as 26.3's `canPassThroughWall`: water kept in leaves
    stays there.
*   26.3's `/locate poi <type|#tag>` (`locate.PoiLocate`): 26.3's 21 types and 3 tags, today's search (256 blocks,
    `findClosestWithType`), messages and suggestions. 1.12.2 keeps no point of interest index, so the blocks are
    read: loaded chunks by section palette, unloaded ones from their saves without loading them. Types match the
    family's blocks by name (Village & Pillage's workstations and bell, Buzzy Bees' nests and hives, Nether
    Update's lodestone, Caves & Cliffs' lightning rod and cauldrons) and 1.12.2's beds, brewing stand, cauldron and
    nether portal; `PoiLocate.register`/`tag` for others. Kept in 1.4.4 (unreleased).
*   1.21.5's spawn eggs: from 1.21.5 (textures part of the look) every egg draws its own 26.3 texture, untinted:
    1.12.2's mobs and the family's mobs (by their placed vanilla egg). Other mods' eggs and every egg before 1.21.5
    stay tinted. New `modern-1.21.5` texture layer (`tools/textures/eggs.py`), `client/SpawnEggModels`.
*   26.3's `/swing [<targets> [mainhand|offhand [<animation> [<duration>]]]]` (`command/swing/`, setting
    `commands.swing`, permission level 2): 26.3's messages, `startIfAble`, Haste and Mining Fatigue on the duration.
    The animation and duration reach clients on channel `backportcore_swing`; `client/ClientSwings` drives the arm's
    `swingProgress` itself (no patch), `none` holds it still and `stab` draws as `whack`. Kept in 1.4.4 (unreleased).
*   API: `MenuBackground.contentFrame`, the list background and separators of a header-and-footer screen, for a
    backport's own screens.
*   Game Drops Backport's sulfur caves: `worldgen.UndergroundBiomes`, a backport's biome by column and height (saved
    in the chunk as `backportcore_underground`, sent on channel `backportcore_ub`), read by F3's biome line, the grass,
    foliage and water blend (P44, `BiomeColorHelper.getColorAtPos`) and `WaterColors.at`; `worldgen.DeferredPlacement`,
    feature work past 1.12's population window run once every chunk it touches is loaded and populated with its -x and
    -z neighbors (saved per dimension, `data/backportcore_deferred.dat`).


*   The Game Rules screen 1.12.2 never had (`gamerules/`), as the newest installed version draws it: 1.16's
    (Create World's Game Rules button beside More World Options; the rules under their categories, a name with an
    ON/OFF button or a number box, the rule's id, description and default as its tooltip), 1.20.5's header and footer,
    26.1's search box. 1.12.2's rules and the backports' (33, each shown when its mod is installed) under 26.3's names,
    categories and order; `disableElytraMovementCheck` and `disableRaids` as 26.3's Do elytra movement check and Do
    raids, turned around; another mod's rules under Miscellaneous by their ids. The chosen rules go to the new world
    once every backport has added its own. In a world (Game Drops Backport's World Options, 26.3), the server's own
    rules: channel `backportcore_rules`, permission level 2, applied as `/gamerule` applies them. API:
    `GameRulesScreen.inWorld(parent)`, `available()`, `permitted(mc)`.
*   1.13's Optimize World in Edit World (`worldupgrade.WorldOptimizer`, `OptimizeWorldScreens`): 1.13's question
    (1.14's Erase Cached Data box, 1.21.2's "Create Backup and Optimize"), then its progress screen. Every chunk of every
    dimension goes through the game's data fixer (Forge's, with each mod's fixes) and is written back when older than
    the game (`DataVersion` or a mod's `ForgeDataVersion`); Erase Cached Data writes every chunk, drops its light and
    works its height map out again from its blocks.

*   26.3's creative order (`creative.client.ModernOrder`): with Game Drops Backport (26.3) the newest version, every
    vanilla tab lists its items as 26.3's creative menu does, the family's items among vanilla's by the item each
    stands for. 1.12.2's tabs read 26.3's tabs in order, their home tab first (Redstone reads Redstone Blocks,
    Miscellaneous reads Ingredients); other mods' items follow in registry order. The table is
    `creative/order_26_3.txt`, from 26.3's own `CreativeModeTabs` run from the 26.3 jar
    (`tools/creative/CreativeOrder263.java`, `build_order_263.py`). Older looks, the Look & Feel page's inventory
    switch off, the search tab and JEI keep their order.
*   Fixed backport items with no creative tab at all: Core's table lacked 160 of today's items (26.1's copper
    lanterns, chains and bars, which its registry holds one field per kind; the later drops' poplar, sulfur and
    cinnabar sets, wool and concrete stairs and slabs, cushions...), so `CreativePlacement.place` found no tab for a backport's
    item of that name. The table now has every item 26.3's creative menu lists, each with its kind, and spells
    the dry grasses as the registry does (`short_dry_grass`, `tall_dry_grass`, not 26.1's field names): Tricky
    Trials' were never placed.

*   API: `structure.ModernJigsaw`, the jigsaw placer of 1.20 to 26.x beside 1.16.5's `Jigsaw` (unchanged):
    `selection_priority` and `placement_priority`, `pool_aliases` (`ModernJigsaw.PoolAliases`), `Util.shuffle`'s
    draws, 26.x's nameless feature jigsaws, the expansion hack, junctions for the terrain's beard. Template jigsaws
    carry their priorities (`ModernTemplate.Jigsaw`, `JigsawElement.Connector`). Game Drops' abandoned camps, Tricky
    Trials' trial chambers and Trails & Tales' trail ruins now share it, laid out block for block as before.

*   The family's one boat registry (`boat/`; Wild Update's request 4, Tricky Trials' #9, Game Drops' 5): `BoatWood`
    (vanilla's six woods and each backport's, by id), `backportcore:boat` and `backportcore:chest_boat` (1.19's chest
    boat: 27 slots, one seat, hoppers, contents dropped on removal), `ItemWoodBoat`, `client.RenderWoodBoat` (boat,
    chest boat, raft, chest raft), and `Boats.renamed`: a backport's old boat entity names become registry aliases
    when a world that has them loads, so saved boats keep their wood, chest and passengers. Using a boat is
    `entity_place`.

*   Game Drops Backport's requests: patch P41, a jukebox's comparator signal from the
    disc's own `int comparatorSignal()` (found by name; `mechanics/JukeboxSignal`); `GameEventTags.addDampener(Block)`;
    `GameEvent.BOUNCE` (frequency 2, in 1.20's vibration and warden lists); `StructureLocate.nearest(world, from,
    idOrTag, rings, skipClaimed[, claim])` and `locate.StructureClaims` (26.3's `exploration_map` search radius and
    `skip_existing_chunks`, claims saved per dimension); `structure.ModernItems`, today's item names to 1.12.2's item
    and metadata (table from the data fixers: `tools/flattening/items.py`); the abandoned camp, ancient city, desert
    pyramid, mineshaft and warm ocean ruins map sprites; `leaf_litter` owned by Tricky Trials.
*   Game Drops Backport's babies (stream 1): `mechanics.AgeLockable` (`isBaby`, `getAge`/`setAge`, `startAge`, the
    `AgeLocked` flag) for babies the golden dandelion locks that are not `EntityAgeable` or start at another age, and
    `VanillaRevisions.babyModels()` / `setBabyModelSwitch`, when a backport draws its babies with 26.1's models.

*   26.3's off-map player markers (P43, `map/MapFacing`; with a backport registering 26.3): a player beyond a map's
    edge (`player_off_map`) or far beyond it (`player_off_limits`) keeps their facing, as on the map (the Nether's
    spin included), drawn from 26.3's pointed sprites instead of 1.12.2's round dots.
*   API: `JigsawPools.placer(idOrType)`, the feature placer registered for an id, so a backport can wrap another's.
*   26.1's F3 (`ModernDebugLines`): "Day #n" split from Local Difficulty, "Speed: n blocks/tick", the spawn line by
    26.1's category abbreviations; Debug Options entries `day_count`, `player_speed` (26.1) and `entity_spawn_counts`
    (an entry's `since` hides newer ones from older looks). 26.3's centered, bold, underlined option headers
    (`VanillaRevisions.centeredOptionHeaders`).
*   Game Drops Backport's look-and-feel requests: 26.1's Exclusive Fullscreen (`backportcore:exclusive_fullscreen`,
    Video Settings' Display) and 26.3's borderless default, patch P42 on `Minecraft.toggleFullscreen`
    (`BorderlessFullscreen`: an undecorated window of the monitor's size through LWJGL 2's
    `org.lwjgl.opengl.Window.undecorated`; not shown under Cleanroom's LWJGL 3); 26.3's GUI Scale for the debug overlay
    (Debug Options' footer, Unchanged, Auto by default, 1 ...; `DebugScale`, no patch: F3's columns, the lagometer and
    the network charts at it, never larger than the game's). 26.3's creative tab mineral order is not built (reasons in
    `docs/PRESENTATION.md`). API: `ToggleOption.valueTooltips`, `ToggleOption.defaultFollows`,
    `PresentationOption.availableWhen`; `VanillaRevisions.exclusiveFullscreenOption`, `borderlessByDefault`,
    `borderlessPossible`, `debugGuiScale`.
*   Fixed `ArrayIndexOutOfBoundsException` in `Biome.getSpawnableList` with Alex's Mobs (Legacy) 1.7.0 (P36): its
    `AM_WATER_AMBIENT` type is added in pre-init, after C&C's and UA's constructors had initialized `Biome$1` (their
    `SwitchTables.grow`), and its own widener misses the anonymous `Biome$1`. The switch's table lookup now takes the
    default branch (Forge's `modSpawnableLists`) for any ordinal past the table's end.

# 1.4.3

*   Fixed red squares around a lit redstone torch's head with the 1.21 textures (Newest Look 1.21 or later): 1.21's
    texture has a 4 by 4 head whose corners only its own model's glow quads sample, and 1.12.2's torch draws the
    whole texture on crossed planes. The 1.21 texture layer now carries 1.21's standing and wall redstone torch models
    (a stick and six glow quads) under 1.12.2's names (`lit_redstone_torch`, `lit_redstone_torch_wall`).

# 1.4.1

*   Fixed a crash at startup with SRParasites (since 1.3.0): the sunrise color, sky color and cloud height patches
    (P15, P24) replaced vanilla's calls to `WorldProvider.calcSunriseSunsetColors`, `World.getSkyColor` and
    `WorldProvider.getCloudHeight`, so a mixin redirecting one of those calls (SRParasites' blizzard sky) found no
    target. The calls now stay in place and their results go through the fog pipeline afterward.
*   Fixed a white rectangle behind the book in a modded book screen (Village & Pillage's book and quill editor) in a
    world: 1.20.5's blurred menu background left the alpha test off (1.12.2's shader pass turns it off), so the
    book texture's transparent parts drew opaque white. The background now leaves it on, as vanilla's gradient does.

# 1.4.0

*   **Look & Feel page** (settings screen, under Backport Core): every switch that only changes how the game looks or
    feels, from Core and every installed backport, in one place. At the top **Use the Newer Look and Feel** (off: the
    game looks and feels as 1.12.2; each switch keeps its choice) and **Newest Look** (Latest, or the version the look
    stops at). Then sections, each switch with the versions it comes from: Loading Screens (World Loading Screens,
    Startup Screen), Title Screen (Title Screen, Panorama, Splash Texts), Menus and Buttons (Menus and Buttons, Options
    Screens), Video Settings, Chat, F3 and Debug, Toasts, Inventory and Creative Tabs, Sounds and Music, World and Text
    (Sky, Fog and Clouds, Textures, Vanilla Wording), and Whole Backports. Every row is the same setting as on its mod's
    page; they are Client settings, which a server operator never sets for a player. New `CoreConfig.lookAndFeel`
    (all on by default; existing files keep their values). Takes effect at once; the resources load again when a part
    that replaces vanilla's files changes.
*   `presentation.LookArea`, `Presentation.newest(LookArea)`, `isAtLeast(LookArea, version)`, `installed(LookArea)`,
    `installedNewest()`, `PresentationOption.area(...)`, `new OrderedSteps(LookArea)` and `@Setting.Look(section)`.
    `Presentation.newest()` and `isAtLeast(version)` now give the version the game looks like (1.12.2 with the newer look
    off, stopped at Newest Look); `installedNewest()` is the newest installed version for content.
    `presentation.panorama` and `lookAndFeel.newestLook` cycle through their choices on the settings screen.
*   **Game events and vibrations** (`gameevent.*`), shared by every backport: Wild Update Backport's dispatcher,
    emitters, 1.19.2 vibration listener, `avoid_vibration` trigger (now `backportcore:avoid_vibration`) and vibration
    particle, moved here; 1.20.6's vibration system (`VibrationSystem`: the per-tick selector, block-distance
    dispatch, the `listener` tag) for 1.20 backports; 1.20's events (mount, dismount, unequip, `entity_action`,
    `resonate_1`-`15`) and tags, chosen by `GameEvents.require(version, switch)`; mount/dismount, 1.20's
    equip/unequip and wolf-shake emitters; `GameEventTags.addResonator`; `SensorActivation`.
*   Ownership: Wild Update Backport's sculk sensor (Trails & Tales Backport copies it).
*   **The backports' requests** (Trails & Tales and Wild Update):
    *   **1.20.5's menus** (P31, `presentation.client.MenuBackground`): no dirt. Outside a world menus are the panorama,
        blurred, under `menu_background.png`; inside one the world, blurred, under `inworld_menu_background.png` (the
        pause menu too). Container, book and sign screens keep the gradient. Every list (`GuiSlot`) draws
        `menu_list_background.png`, its entries clipped to it, header and footer separators, no dirt or shadows. The blur
        is 1.20.6's six passes (`backportcore:shaders/post/menu_blur.json`, also used by `PanoramaRenderer.renderBlurred`)
        at Menu Background Blurriness x 10 (the backport's slider of that name, else 5). The textures are read when a pack
        has them; each is one color, which Core draws itself otherwise. The graphics presets now set a 0 to 100% blur
        slider to 50% and 20%, not 100%, and no longer count it as Custom.
    *   **Panorama motion as 1.20.5**: the pitch holds at 10 degrees and the view only turns, one spin for every screen
        that never restarts.
    *   **Narrator Hotkey** (1.20.2, P32): Core's option on Accessibility Settings; off, Ctrl + B no longer toggles the
        narrator. Its text in all 19 languages (Mojang's).
    *   **Adventuring Time** (`advancement.AdventuringTime`): the biomes vanilla's later lists add, as far as installed
        backports register them (Update Aquatic's oceans, Village & Pillage's bamboo jungle, Wild Update's deep dark and
        mangrove swamp, the cherry grove, the pale garden); in Caves & Cliffs' 1.18 terrain the whole list by today's ids,
        by the generator's 3D biomes. Core's criterion trigger `backportcore:biome`. Re-applied after `/reload`.
        `ModernGeneration.generates(id)` (default true) lets a generator leave out a biome it does not make.
    *   **F3 + 3** (1.20.2, `presentation.client.NetworkCharts`): the bandwidth and ping charts as 1.20.6 draws them,
        Core's own key from 1.20.2; the ping over Core's channel `backportcore_ping` (the tab list's latency on a server
        without Core); 1.20.2's "Debug charts: ..." line. `debugKey(key, null, action)`: a key with no F3 + Q line.
    *   **Water colors** (`water.WaterColors`): today's water and underwater fog colors by biome (1.20.6's, the pale
        garden's 1.21.4), registrations first, for the mod that draws 1.13's water.
*   **1.20's smithing** (`smithing.SmithingTemplates`, Trails & Tales request 1): template + base + addition.
    Transforms keep the base's tag and damage; trims go through `ArmorTrims`. A template mod registers the netherite
    upgrade template (`requireForUpgrades`, with its "needs the template" setting), a table owner says its table has
    the slot (`declareTableSupport`) and asks `find`; `isTemplate`/`isBase`/`isAddition` sort shift-clicks, `list`
    is for recipe viewers. While upgrades need the template, `SmithingUpgrades.find` and `list` answer nothing, so
    no two-slot table skips it; with no table declaring support nothing changes.
*   **Armor trims** (`smithing.ArmorTrims`): patterns (with their templates; each adds its trim recipe) and
    materials (palette, tooltip color, `darkerOn` for 1.20's `override_armor_materials`), stored as 1.20.4's
    `Trim: {pattern, material}`; unknown ids are kept and ignored. Client (`smithing.client`): 1.20's
    `paletted_permutations` built at runtime from the grayscale pattern and the palette (worn textures on first use,
    item overlays into the item atlas when it is stitched); every renderer's plain biped armor layer is replaced by
    one that draws armor, trim, then glint per piece (vanilla's `renderArmorLayer` still draws the armor, so other
    mods' armor hooks stay); another mod's armor layer subclass keeps its layer and gets a trim layer after it.
    Armor icons in vanilla's shapes (vanilla's, netherite mods', `drawOnIcon`) get the trim overlay through a
    wrapped model, by exact model name. Tooltip: "Upgrade:", pattern and material in the material's exact color
    (`ColoredTooltipText` draws any RGB over a placeholder line), at 1.20's place, hidden by `HideFlags` 128.
*   **Snow over structures** (`structure.FreezeTopLayer`): today's `freeze_top_layer` runs after the structures, so
    snow covers their tops like the terrain around them. 1.12.2 snowed before the family's structures were built, which
    left outposts, shipwrecks and ruins bare in snowy biomes. Every `ScatteredStructure` now gets a snow layer (and
    ice on still water) on the top block of each column its pieces cover; interiors are never touched. Today's rules:
    no light check while decorating (snow lies by a structure's torches, which melt it later). A chunk generator with
    today's temperatures implements `FreezeTopLayer.Climate`. `afterBuilding(world, structure, chunkX, chunkZ)` for a
    backport's own structure generator, `area(world, chunkX, chunkZ)` for a generator that snows before its
    structures.
*   **Ownership**: `smithing_table` is Village & Pillage's; amethyst, its buds and cluster, calcite and smooth
    basalt (blocks) and `amethyst_shard` (item) are Caves & Cliffs' (Trails & Tales copies them).

# 1.3.1

*   **`/seed`** (`command.SeedCommand`, replacing `CommandShowSeed` at `Presentation.isAtLeast("1.15")`): "Seed: [n]",
    green, click to copy, shift-click to insert. 1.12.2 has no `COPY_TO_CLIPBOARD`: the click runs
    `/backportcore:copy <text>`, which `presentation.client.CopyClick` puts on the clipboard from Forge's `ClientChatEvent`
    instead of sending. `chat.copy.click` in all 19 languages (Mojang's).
*   **`/locate`**: `LocateCommand` takes only `structure` and `biome`; 1.12.2's names and 1.13-1.18's bare ids are
    gone (a usage error), and so is their completion. `VanillaLocate` still answers today's ids with 1.12.2's searches.
*   **Sound channels** (`presentation.client.SoundChannels`): with `Presentation.isAtLeast("1.14")`, paulscode gets
    1.14's split of OpenAL Soft's 255 sources, 247 normal and 8 streaming (1.12.2: 28 and 4), set on Forge's
    `SoundSetupEvent`; a version registered later restarts the sound system at init.
*   **`attenuation_distance`** (`presentation.client.SoundDistances`): read from every pack's `sounds.json` at each
    resource load; a source's distance becomes `max(volume, 1) * attenuation_distance`, as 1.14's `SoundEngine.play`.
*   **P7 on Cleanroom**: its classes are compiled by a modern javac, which calls private methods with
    `INVOKEVIRTUAL` (JEP 181), so P7 found no `processKeyF3` call and skipped. `Asm.privateCalls` matches both
    opcodes; P7 and the title panorama's `renderSkybox` use it.

# 1.3.0

*   **Texture layers**: the modern pack is now one layer per release line (`backportcore_packs/modern` for 1.14,
    `modern-1.15` to `modern-26.3`), applied up to `Presentation.newest()` (`client.TextureLayers`,
    `client.LayeredPack`). Built from Mojang's client jars by `tools/textures/build.py`, which keeps only textures that
    still fit 1.12.2's models and UVs and lists the rest in `tools/textures/report.txt`. Self-tests: `textures` (server)
    and `BACKPORTCORE_TEXTURES=<version>` with `runClient -Pselftest`, which reads the block atlas back.
*   **Superflat worlds** (`worldgen.FlatWorlds`): what a superflat preset lists, and nothing else. `decoration(world)`,
    `structure(world, kind)` and `allows(world, option)` read the world's preset; no structure newer than 1.12 (pillager
    outposts included) generates in superflat. `ScatteredStructure` kinds, `Structures` locators and
    `/locate structure` follow it on their own.
*   **`/locate biome`**: today's biome form of `/locate` (`locate.BiomeLocate`), by today's ids (1.12.2's biomes as
    an upgraded world names them, the backports' biomes by their modern names), with 26.x's search, reply and
    tab completion; tags and a generator's own biomes through `BiomeLocate.tag` and `source`.
*   **The backports' requests** (Tricky Trials, and the same from others):
    *   Ownership: Caves & Cliffs Backport's tuff and copper set are in `BlockOwnership`'s table; a per-name
        `provides` switch; an owner may hand its own block to a pseudo-owner (`modid:switched_off`). New
        `ItemOwnership` for items and effects (copper ingot, raw copper, honeycomb, the ominous bottle, Bad Omen).
    *   `CopyRemapping`: a family mod's copies of another's blocks, items and effects become the owner's when the
        owner is added to a world (Rule 1's third bullet).
    *   `copper.Oxidation`: one oxidation and waxing table, and current Java's aging rule, for every mod's copper.
    *   `block.ModernWall`: the family's 1.16+ wall (none, low and tall sides), moved from Caves & Cliffs Backport.
*   **Look and feel for 1.21.x**:
    *   Menu tracks with a volume (`addMenuMusic(name, weight, volume)`); `removeMenuMusic("music/game/x")` without a
        namespace removes that path whichever mod plays it.
    *   Music Frequency, Music Toast and UI volume (Music and Sounds, from 1.21.6): Core's ticker waits by Music
        Frequency, music keeps playing while paused, the playing track's name shows at the top left (1.21.6's
        sprites, supplied by the backport), button clicks follow the UI slider. From 1.21.9, letting go of a volume
        slider outside a world plays a sample of that sound.
    *   Attack/Destroy and Use Item/Place Block can be Toggle (Controls, from 1.21.9).
    *   `CycleOption.valueTooltips(...)`; from 1.21.11 a slider's knob follows the mouse and snaps when let go.
    *   `PanoramaRenderer.renderBlurred(screen, radius)`: 1.20.5's blurred panorama, by 1.12.2's own blur shader.
    *   Patches P22 (menus at 60 frames a second from 1.21.2), P23 (1.21.2's slot highlight), P24 (the sunrise glow
        through `FogPipeline.Step.sunrise`) and P25 (clouds by world time, `Step.cloudsFollowWorldTime`).
    *   1.21.11's Video Settings: Display, Quality & Performance and Preferences sections, the Preset slider (Fast,
        Fancy and Fabulous! set the section's settings; Custom once one changes), See-Through Leaves (1.12.2's Fancy
        graphics), Weather Effect Radius (P27), Texture Filtering and Anisotropic Filtering (None or Anisotropic, 2x to
        8x), Show Vignette and Chunk Fade Time (P28); View Bobbing moves to Accessibility. 1.21.6's Cloud Distance, 2 to
        128 chunks (P26). A backport's option named after vanilla's lands in vanilla's place and follows the presets.
        With OptiFine (`OptiFineVideoScreen`): OptiFine's own screen in the same layout, its submenus as an OptiFine
        section; the options OptiFine has its own of (`VideoSections.OPTIFINE_HAS`: Texture and Anisotropic Filtering,
        Show Vignette, Chunk Fade Time, Biome Blend) are left to it. A Video Settings without a list no longer throws.
    *   1.18's Controls screen (Mouse Settings..., Key Binds..., the toggles and Auto-Jump) with 1.12.2's key list as Key
        Binds; from 1.21.9 Auto-Jump, Toggle Crouch and Toggle Sprint leave Accessibility, which gains "Controls...".
    *   1.21.9's F3: every part of the debug screen Off, In F3 or Always on Debug Options (F3 + F6, with its search
        and profiles), Always parts shown with F3 hidden, the renderers and the 3D crosshair as parts, F3's
        combinations in menus. 1.21.11's Debug key binds (P30).
    *   The 1.20 title logo layout (P29), drawn when a backport of 1.20 or later supplies `minecraft.png` and
        `edition.png`. New: `Contribution.replacedAssets()`, `SliderOption.valueText(...)`, `PresentationOption.path()`.

*   **Caves & Cliffs Backport's extended height**: `WorldHeights` answers its y -64 to 319 worlds (and their
    section slots), so structures and villages build at the right heights there. New `TerrainSource`: a chunk
    generator that says where its own surface is, asked first by `TerrainHeights.forWorld`. New
    `ModernGeneration`: a chunk generator that runs a newer version's world generation in full (its placed
    features and 3D biomes), so the backports' own coral, kelp and seagrass generators step aside in its worlds
    and their spawn rules read its biomes.

*   **Generators that decorate their own worlds** (`DecorationSource`): a chunk generator that places today's
    features itself says which, so a backport's 1.12 hook does not add the same feature twice (bee nests on
    trees Caves & Cliffs Backport's 1.18 generator already gave nests, for one).

*   **Structures where a world's generator starts them**: `StructureSource` / `StartRules`. A chunk generator can
    decide where today's structures start, whichever backport builds them; every `ScatteredStructure` (and its
    `/locate`) follows it, and `ruledStart` names the variant. Caves & Cliffs Backport's 1.18 generator answers
    for shipwrecks, ocean ruins, buried treasure, ruined portals and pillager outposts with 1.18's placement.

*   **Terrain adaptation** (`TerrainAdaptation`): a structure kind registers how its pieces meet the ground
    (today's `terrain_adaptation`) and lays them out ahead, so a generator with 1.18 terrain shapes the ground
    around them before the chunk exists.

*   **A backport's structure generator in a world generator's place** (`StructureGenerators`): a chunk generator
    that does not build its structure generators through Forge's `InitMapGenEvent` offers them here, and the
    backport that builds the kind puts its own in place (Village & Pillage's 1.14 villages in Caves & Cliffs
    Backport's 1.18 worlds). New `FeatureSource`: a generator that places a later version's features itself, so a
    backport's own feature generators step aside there.

*   **Waterlogging at every height** (patch P20): in Caves & Cliffs Backport's extended worlds, blocks below y 0
    and above y 255 hold water like any other. Fluidlogged API keeps a chunk's water in one store that only has
    room for y 0-255; in those worlds Core gives each chunk one store per 16-block section instead, saved with the
    chunk (y 0-255 still where Fluidlogged API reads it) and sent to players section by section. Every other world
    keeps Fluidlogged API's store. `Waterlogging.setWater(primer, ...)` now ignores y outside 0-255 rather than
    writing another column's water.

# 1.2.0

*   **Recipe unlocking** (`recipe.RecipeUnlocks`): every crafting recipe of a mod that requires Backport Core
    unlocks the way vanilla unlocks the same recipe, with 1.12.2's recipe toast, and then shows in the recipe
    book. The rules are current Java's (`assets/backportcore/recipes/unlocks.txt`, built by
    `tools/recipes/build_unlocks.py` from Minecraft 26.3's recipe advancements): a recipe is matched by its
    result, takes vanilla's trigger items that are ingredients of it, and falls back to any ingredient. No
    advancement files; a backport does nothing. `RecipeUnlocks.addMod(modid)` adds a mod that does not require
    Core. Setting `recipes.unlockRecipes` (server), in all 18 languages.

# 1.1.0

Fluidlogged API (3.3.3 or later) comes with Backport Core on CurseForge and only adds waterlogging.

*   **Fluidlogged API is optional** in code: Backport Core and the backports load and play without it, and their
    `Waterloggable` blocks are then as dry as before 1.13. `Waterloggable` no longer extends `IFluidloggable`;
    with Fluidlogged API installed, patch P19 adds it to every class that implements `Waterloggable`. New
    `Waterlogging.isAvailable()`. `WaterRules` moved to `waterlog.fluidlogged`. Without Fluidlogged API, older
    worlds' Fluidlogged API water is kept in their chunks for when it is installed again. The `@Mod` dependency is
    now `after:fluidlogged_api@[3.3.3,)`.
*   **Third person in a tunnel** (patch P18): crawling or swimming through a one-block tunnel and pressing F5 no
    longer shows the sky through the stone. As in 1.14, the game works out which chunks to draw from the camera,
    not from the player's eyes, and again whenever the camera moves.
*   **Threaded chunk rebuilds** (patch P17): blocks the server changes near the camera, such as a kelp column
    breaking one block a tick, no longer rebuild their chunk on the render thread every tick; only your own
    placing and breaking does. It is current vanilla's "Chunk Builder" setting, `rendering.blockUpdates` in
    `backportcore.cfg`: `NONE` ("Threaded"), `PLAYER_AFFECTED` ("Semi Blocking", the default) or `NEARBY`
    ("Fully Blocking", 1.12.2's rule). Changing it in game takes effect at once. With OptiFine, Celeritas,
    Vintagium or Nothirium it does nothing; they thread rebuilds themselves.
*   **Today's `/locate`**: `/locate structure <id>` finds the backports' structures by today's ids
    (`minecraft:shipwreck`, `minecraft:village_plains`, `minecraft:bastion_remnant` ...) and tags
    (`#minecraft:village` finds the nearest village of any type), searching in today's order and answering as
    today's game does: "The nearest minecraft:shipwreck is at [x, ~, z] (n blocks away)", the coordinates a click
    away from a teleport. Tab completion lists every installed backport's structures. 1.12.2's own names
    (`/locate Stronghold`, `Temple`, ...) still work, and 1.12.2's structures also answer to today's ids
    (`minecraft:stronghold`, `minecraft:fortress`, and with a 1.13 or later backport the four temples one by
    one). Nothing is generated or loaded to find a structure.
*   **Jigsaw structures** as 1.16 builds them, from Mojang's own pool files: bastion remnants first. For the
    same seed, a bastion is laid out piece for piece as in 1.16.5.
*   **Seed parity for nether structures**: with Nether Update Backport, bastions and nether fortresses share
    1.16's slots, so a seed puts a bastion or a fortress in the same chunks as vanilla 1.16.5.
    Fortresses already in a world stay where they are.
*   **Nether floors**: structures can be planned on the nether's floors, lava sea and caves included, before the
    chunks exist.
*   Ruined portals' weathering (moss, cracks, crying obsidian, blackstone in the nether) and the other structure
    processors of today's files.
*   Mobs in structure files spawn with their usual gear, and a backport can name its own mob for one of today's.
*   Ruined portals in the nether have the nether's own spacing (25 chunks, not 40), as in 1.16.
*   Structure pieces made of a single jigsaw block (a bastion's gold blocks) are placed; slabs in structures are the
    right half (or double), including the backports' own slabs and slabs a structure names without a type.
*   **Overworld seed check** for the backports (a developer tool): started with
    `-Dbackportcore.seeddump=<folder>`, a server writes its overworld's biome map, structure starts,
    strongholds, spawn search and slime chunks, for comparing with vanilla 1.13.2's and 1.14.4's own code
    (`tools/vanilla-oracle`). Without the setting nothing runs.
*   Nothing changes until a backport uses these; with Backport Core alone, worlds generate as before.
*   **Each version's look and feel**, following the newest installed backport as vanilla's did at that
    version: the title-screen panorama (sharp and turning, as 1.13 and later draw it), the world-loading
    screen (1.13's percentage, 1.14's colored chunk grid, 1.16's "Reading world data..."), the backports'
    options on the right options screens, 1.14's Accessibility Settings and Mouse Settings, the splash
    texts, the title-screen music, the F3 key combinations and the fog, built from every installed
    backport's additions and removals. A version's changed defaults are applied once and then left to you.
*   `presentation.panorama` in `config/backportcore.cfg`: `LATEST` (the newest backport's panorama), a
    version such as `1.14`, or `ROTATE` for a different one each time the game starts.
*   With Backport Core alone, the title screen and every other screen stay 1.12.2's.



*   **The backports' items in vanilla's creative tabs**: no backport has a tab of its own any more. Each block and
    item is in the tab vanilla 1.19.2 gives it (Building Blocks, Decoration Blocks, Redstone, Transportation,
    Miscellaneous, Foodstuffs, Tools, Combat, Brewing), next to its vanilla neighbor: stripped logs after the logs,
    new walls after the cobblestone wall, bee nests and beehives where 1.19.2 shows them, each spawn egg among the
    others in alphabetical order. The places follow whichever backports are installed.
*   Items newer than 1.19.2 are placed where today's game puts them (cherry wood after mangrove, the copper bulbs
    after the redstone lamp, the crafter after the dropper).
*   The search tab, JEI and other mods' items in those tabs are unchanged.
*   A developer check: `-Dbackportcore.creativeDump=<file>` writes every tab's list.
*   **Sea pickles belong to Update Aquatic Backport**, not Village & Pillage: when two backports need the same
    block, it belongs to the one it fits best. Blue ice stays Village & Pillage's.
*   **Requires Fluidlogged API** (3.3.3 or later), installed beside Backport Core on client and server.

*   **Waterlogging** for the backports' blocks: lanterns, sea pickles, kelp and the rest keep the water
    they are placed in, buckets fill and empty them, and water flows in and out of them, as in 1.13.
    Vanilla's own blocks keep Fluidlogged API's settings.
*   **Today's structure files**, Mojang's own, read into 1.12.2 blocks for the backports' structures:
    shipwrecks, ocean ruins and later ones. Structures are placed chunk by chunk without loading
    neighbors, and wall torches stay up at chunk edges.
*   Structures can be planned on the sea floor as well as the surface, on every terrain Backport Core
    already reads.
*   **In eighteen languages**, config screen included: English, Spanish (Spain and Latin America, including Argentina, Uruguay and Venezuela), Brazilian Portuguese, French, German, Russian, Simplified and Traditional Chinese, Japanese, Korean, Italian, Polish, Turkish, Ukrainian and Dutch. Block and item names use Minecraft's own translations.
*   The texture switch now shows its name, "1.14 Textures", in the config screen instead of `modernTextures`.
*   **1.14's player poses** for the backports to use: a swimming player is 0.6 blocks tall with their eyes at 0.4, a player with no room to stand crawls flat until there is room, and other players see both. Swimmers and crawlers are drawn lying along the swim, armor included, and the camera eases down to the new eye height instead of jumping. Nothing changes until a backport that swims is installed.
*   A small coremod of the library's own gives these the hooks 1.12.2 lacks. Each of its five patches does exactly what vanilla does unless a backport's swimming is on, and steps aside, keeping vanilla's behavior, when another mod has rewritten the same code.

# 1.0.0

First release: the code and textures the update backports share, in one library.

*   **1.14's Texture Update** for vanilla's blocks, items and mobs, and 1.15's enchantment glint, with the
    switch back to 1.12.2's look: `textures.modernTextures` in `config/backportcore.cfg`, or Backport Core's
    config screen. A setting made in an earlier mod's config is carried over the first time the game starts.
*   Moving a world's blocks and items over from another mod's copies, on demand or when that mod is removed.
*   Hiding duplicates when two mods add the same block: one of each pair keeps its recipe and creative tab.
*   Planning structures on vanilla, superflat, Open Terrain Generator, Biomes O' Plenty, Realistic Terrain
    Generation and 1.18-height terrain.
*   Registries other mods can add villager and wandering trader trades and smithing upgrades to.
