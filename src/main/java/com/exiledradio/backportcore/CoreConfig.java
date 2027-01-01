package com.exiledradio.backportcore;

import com.exiledradio.backportcore.settings.Setting;
import com.exiledradio.backportcore.waterlog.BucketUse;
import com.exiledradio.backportcore.waterlog.KeptLiquids;

import net.minecraftforge.common.config.Config;

/**
 * Settings that belong to the whole family rather than to one backport.
 *
 * <p>Each category is its own class extending {@code Object}: Forge 1.12's config manager only
 * treats a field as a category when its type's superclass is exactly {@code Object}.
 *
 * <p>A setting that used to live in one backport's config is read across from there once, the
 * first time this file is written - see {@link com.exiledradio.backportcore.config.ConfigImport}.
 */
@Config(modid = BackportCore.MOD_ID, name = BackportCore.MOD_ID)
public final class CoreConfig {

    @Setting.Feature(icon = "minecraft:painting")
    @Config.LangKey("config.backportcore.textures")
    @Config.Comment("Vanilla's textures as the newest installed backport's version has them.")
    public static final Textures textures = new Textures();

    @Setting.Feature(icon = "minecraft:map")
    @Config.LangKey("config.backportcore.presentation")
    @Config.Comment("The parts of the game's look that follow the newest installed backport, as vanilla's did at that version.")
    public static final PresentationSettings presentation = new PresentationSettings();

    @Setting.Feature(icon = "minecraft:item_frame", toggle = "newerLook")
    @Config.LangKey("config.backportcore.lookAndFeel")
    @Config.Comment("The newer look and feel the installed backports bring, part by part. Also on the Look & Feel page.")
    public static final LookAndFeelSettings lookAndFeel = new LookAndFeelSettings();

    @Setting.Feature(icon = "minecraft:compass")
    @Config.LangKey("config.backportcore.features")
    @Config.Comment("Single newer features, on or off whatever the look version. Also on the Look & Feel page.")
    public static final FeatureSettings features = new FeatureSettings();

    @Setting.Feature(icon = "minecraft:grass")
    @Config.LangKey("config.backportcore.rendering")
    @Config.Comment("How the world's chunks are rebuilt when blocks change, as later versions do it.")
    public static final Rendering rendering = new Rendering();

    @Setting.Feature(icon = "minecraft:knowledge_book", toggle = "unlockRecipes")
    @Config.LangKey("config.backportcore.recipes")
    @Config.Comment("The backports' crafting recipes in the recipe book, unlocked the way vanilla unlocks its own.")
    public static final Recipes recipes = new Recipes();

    @Setting.Feature(icon = "minecraft:command_block")
    @Config.LangKey("config.backportcore.commands")
    @Config.Comment("Commands later versions added, as today's game has them. Each takes effect when a world loads.")
    public static final Commands commands = new Commands();

    @Setting.Feature(icon = "minecraft:structure_block", toggle = "dataStructures")
    @Config.LangKey("config.backportcore.structure")
    @Config.Comment("Structures read from today's data files (data/<namespace>/worldgen), in mod jars and in config/backportcore/datapacks.")
    public static final StructureSettings structure = new StructureSettings();

    @Setting.Feature(icon = "minecraft:snowball")
    @Config.LangKey("config.backportcore.freezing")
    @Config.Comment("Freeze ticks (1.17's frozen counter, with 26.4's rules), shared by the backports that freeze things.")
    public static final Freezing freezing = new Freezing();

    @Setting.Feature(icon = "minecraft:name_tag")
    @Config.LangKey("config.backportcore.tags")
    @Config.Comment("Today's tags (data/<namespace>/tags), read from mod jars and config/backportcore/datapacks.")
    public static final TagSettings tags = new TagSettings();

    @Setting.Feature(icon = "minecraft:book")
    @Config.LangKey("config.backportcore.dataPacks")
    @Config.Comment("Data packs of today's versions: config/backportcore/datapacks, and each world's datapacks folder.")
    public static final DataPackSettings dataPacks = new DataPackSettings();

    @Setting.Feature(icon = "minecraft:fish")
    @Config.LangKey("config.backportcore.movement")
    @Config.Comment("How players move, as later versions have it, for games without a backport that brings its own setting.")
    public static final Movement movement = new Movement();

    @Setting.Feature(icon = "minecraft:water_bucket")
    @Config.LangKey("config.backportcore.waterlogging")
    @Config.Comment("Which blocks hold water, and whose waterlogging holds it.")
    public static final WaterloggingSettings waterlogging = new WaterloggingSettings();

    @Setting.Feature(icon = "minecraft:sapling")
    @Config.LangKey("config.backportcore.biomes")
    @Config.Comment("How often the backports' biomes generate. Also on the Biome Weights page.")
    public static final BiomeSettings biomes = new BiomeSettings();

    @Setting.Feature(icon = "minecraft:torch")
    @Config.LangKey("config.backportcore.lighting")
    @Config.Comment("How the game works out light: Core's light engine, with the light bugs later versions fixed.")
    public static final Lighting lighting = new Lighting();

    @Setting.Feature(icon = "minecraft:clock")
    @Config.LangKey("config.backportcore.simulation")
    @Config.Comment("1.18's Simulation Distance: how far from players the world keeps ticking.")
    public static final Simulation simulation = new Simulation();

    @Setting.Feature(icon = "minecraft:jukebox")
    @Config.LangKey("config.backportcore.assets")
    @Config.Comment("Mojang's own sound and music files, downloaded from Mojang's servers instead of shipped in the backports' jars.")
    public static final Assets assets = new Assets();

    private CoreConfig() {
    }

    public static final class Assets {

        @Config.Comment({
                "The backports' modern sounds and music are Mojang's files and are not in Core's jar. They are",
                "downloaded once from Mojang's own server (resources.download.minecraft.net, the one the launcher",
                "uses). Only the files the installed backports use and do not bring themselves are",
                "downloaded, each checked against Mojang's SHA-1, and kept in backportcore/assets in the game folder. The",
                "launcher's own assets folder is used when it already has a file. While a file is missing, its sound plays",
                "as in 1.12.2, or not at all where 1.12.2 has none.",
                "ALWAYS (default): they are downloaded when the game starts. ASK: a chat message says so, and a click in",
                "it downloads them. OFF: no message and no download.",
                "",
                "Client only; a server ignores it and downloads nothing."
        })
        @Setting.Client
        public PackResourceMode downloadSounds = PackResourceMode.ALWAYS;
    }

    public static final class Simulation {

        @Config.Comment({
                "Dedicated servers: use simulation-distance from server.properties (default 10) even when no",
                "1.18 or newer backport is installed. Entities, block entities, block ticks and random ticks then",
                "run only that far from a player; entities farther out only check whether they despawn. Forced",
                "and spawn chunks still tick. Off: the distance applies only with a 1.18+ backport installed, and",
                "without one the server ticks as 1.12.2 does. The game's own world always follows the Simulation",
                "Distance video setting.",
                "",
                "Takes effect the next time the server starts."
        })
        @Setting.Server
        @Config.RequiresWorldRestart
        public boolean forceOnServers = false;
    }

    public static final class Lighting {

        @Config.Comment({
                "Core's light engine, in place of 1.12.2's: light checks queue and are worked when the light is",
                "needed, with no range limit and none lost while chunks around are missing. Fixes light left",
                "behind under large platforms, worldgen light sources that light nothing, and light seams. With",
                "Alfheim, Phosphor or Hesperus installed it takes over from them (their lighting changes are",
                "switched off). Steps aside for Cubic Chunks. Off: 1.12.2's light.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean engine = true;

        @Config.Comment({
                "With the light engine on: when a chunk generates, sky light that comes in sideways (under",
                "overhangs and cliffs, inside the chunk and across its borders) is worked out at once. 1.12.2",
                "lights a new chunk's columns straight down and leaves the rest until a player is near, so",
                "generated land has dark seams and patches until then.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean worldgenSky = true;

        @Config.Comment({
                "With the light engine on: the client lights its own world with it too (light the client works",
                "out for block changes before the server's arrives), a few milliseconds of each frame at most,",
                "so large changes don't freeze a frame.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Client
        @Config.RequiresMcRestart
        public boolean client = true;

        @Config.Comment({
                "With the light engine on: when a chunk generates, the light sources its terrain was made with",
                "(lava at the bottom of the world, the Nether's lava and glowstone) are lit. 1.12.2 leaves them dark",
                "until the chunk ticks near a player.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean worldgenSources = true;
    }

    public static final class StructureSettings {

        @Config.Comment({
                "Generate the jigsaw structures today's data files describe: every structure set in",
                "data/<namespace>/worldgen/structure_set of a mod jar, or of a structure pack (a folder, .zip or",
                ".jar laid out like a datapack) in config/backportcore/structures. Off: none of them start.",
                "",
                "Only changes chunks generated after it is changed. Takes effect the next time the game starts."
        })
        @Setting.Server
        @Setting.NewChunks
        @Config.RequiresMcRestart
        public boolean dataStructures = true;

        @Config.Comment({
                "Structure or structure set ids that are not generated, such as 'examplemod:tower' or",
                "'examplemod:towers'; 'examplemod:*' leaves out every one of that namespace.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Setting.NewChunks
        @Setting.ListOf(Setting.Kind.ANY)
        @Config.RequiresMcRestart
        public String[] blacklist = {};

        @Config.Comment({
                "When the structure block saves a structure (<world>/structures/<name>.nbt), also save a copy in today's format to",
                "<world>/generated/minecraft/structure/<name>.nbt, which today's Java Edition loads with a structure block. The 1.12.2 file is",
                "unchanged. /backportcore export-structure converts structures saved before."
        })
        @Setting.Server
        public boolean exportModern = true;

        @Config.Comment({
                "Structure spacing: other mods' structures placed as today's game places structures, each set on its",
                "own grid (spacing, separation, salt) and kept away from other structures. Sets are files in",
                "config/structurespacing/sets/<namespace>/<name>.json. Off: other mods place their structures as",
                "they always have.",
                "",
                "Only changes chunks generated after it is changed. Takes effect the next time the game starts."
        })
        @Setting.Server
        @Setting.NewChunks
        @Config.RequiresMcRestart
        public boolean spacing = true;

        @Config.Comment({
                "Structure spacing in worlds made before it was installed. Off: those worlds keep every mod's own",
                "placement, so no seam runs along the edge of the land already generated.",
                "",
                "Decided once per world, the first time the world loads with structure spacing."
        })
        @Setting.Server
        @Setting.NewChunks
        public boolean spacingExistingWorlds = false;
    }

    public static final class Commands {

        @Config.Comment({
                "1.20.3's /tick (operators, permission level 3): query, rate, freeze, unfreeze, step and sprint. Freezing stops everything but players",
                "and what they ride, and the client follows the server's tick rate. Off: no /tick, and the server runs at 20 ticks per second."
        })
        @Setting.Server
        public boolean tick = true;

        @Config.Comment({
                "Modern 26.3 command syntax accepted alongside 1.12.2's: /effect (with infinite durations), /experience, /tp facing, /enchant, /clear,",
                "/weather, /setworldspawn, /spawnpoint, /defaultgamemode, /difficulty, /tag and /team. The old forms still work. Off: vanilla's",
                "commands."
        })
        @Setting.Server
        public boolean modernSyntax = true;

        @Config.Comment("1.20.2's /random: random value, random roll and random reset, with saved sequences.")
        @Setting.Server
        public boolean random = true;

        @Config.Comment("1.16's /attribute: read and change an entity's attributes and modifiers, by today's names (permission level 2).")
        @Setting.Server
        public boolean attribute = true;

        @Config.Comment("1.19.4's /ride: ride mount and ride dismount (permission level 2).")
        @Setting.Server
        public boolean ride = true;

        @Config.Comment("1.21.2's /rotate: turn an entity to a rotation or to face a position or entity (permission level 2).")
        @Setting.Server
        public boolean rotate = true;

        @Config.Comment("1.15's /spectate: watch an entity in spectator mode, or stop (permission level 2).")
        @Setting.Server
        public boolean spectate = true;

        @Config.Comment("1.14's /teammsg and its alias /tm: a message to your own team (everyone may use it).")
        @Setting.Server
        public boolean teamMsg = true;

        @Config.Comment("26.3's /swing: make entities swing an arm, with an animation and a duration (permission level 2).")
        @Setting.Server
        public boolean swing = true;

        @Config.Comment({
                "1.21.5's /test (permission level 2): run, create, locate, reset, clear and stop tests built from test instance blocks and data pack",
                "test instances. Off: no /test; the test blocks stay."
        })
        @Setting.Server
        public boolean test = true;

        @Config.Comment({
                "1.21.11's game rule names: /gamerule suggests, lists and answers with advance_time, spawn_phantoms and the rest from the 1.21.11 look",
                "on. The old names (doDaylightCycle) still work when typed, and worlds keep them. Off: the old names are shown; the new ones still",
                "work."
        })
        @Setting.Server
        public boolean gameRuleNames = true;
    }

    /** How vanilla's blocks hold water with Fluidlogged API ({@code waterlog.fluidlogged.WaterRules}). */
    public enum WaterloggingMode {
        /** Current Java: doors, fence gates, buttons, pressure plates and the rest stay dry. */
        VANILLA,
        /** As VANILLA, but a player who sneaks while placing one (or emptying a bucket into one) keeps the water. */
        SNEAK,
        /** Fluidlogged API's own list decides, as without Backport Core. */
        ALWAYS
    }

    public static final class WaterloggingSettings {

        @Config.Comment({
                "How vanilla's blocks, and other mods' blocks built on them, hold water. VANILLA: as in current Java. Doors, fence gates, buttons,",
                "pressure plates, levers, redstone, heads and the rest stay dry, and a door placed in water leaves an air pocket; stairs, slabs,",
                "fences, walls, panes, trapdoors, signs, chests, ladders, rails and leaves take only water sources. SNEAK: the same, but sneak while",
                "placing one of the dry blocks, or while emptying a bucket into it, and it keeps the water. ALWAYS: Fluidlogged API's own list decides.",
                "The backports' own blocks follow current Java either way. With Backport Core's own waterlogging, ALWAYS adds the doors, fence gates",
                "and the rest to the blocks holding water. Blocks already holding water keep it."
        })
        @Setting.Server
        public WaterloggingMode vanillaBlocks = WaterloggingMode.VANILLA;

        @Config.Comment({
                "Without Fluidlogged API: Backport Core's own waterlogging, in every world and at every height. Saved",
                "as Fluidlogged API saves it, so a world keeps its water when Fluidlogged API is added or removed. With",
                "Fluidlogged API installed it always does the waterlogging and this does nothing. Off: blocks hold no",
                "water without Fluidlogged API, as before Backport Core 1.7.0. Takes effect on restart.",
                "",
                "On a server, the server's value decides: a client with it on draws no kept water and guesses no bucket",
                "fills while the server has it off. A client needs it on itself (and a restart) to see the water of a",
                "server that has it on; its log says so."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean builtIn = true;

        @Config.Comment({
                "Which liquids blocks can hold, with Backport Core's own waterlogging. WATER: as in current Java. ALL: lava and other mods' liquids",
                "too. A bucket puts them in, a block placed into a source keeps it, and they run out of the block's open sides. Lava in a block glows",
                "and burns, and water beside it cools it away. With Fluidlogged API installed, its own settings decide."
        })
        @Setting.Server
        public KeptLiquids liquids = KeptLiquids.WATER;

        @Config.Comment({
                "Liquids run into blocks that can hold them, through their open sides, and stand there at their own level, with Backport Core's own",
                "waterlogging. Off: as in current Java, where a block holds only a full source."
        })
        @Setting.Server
        public boolean flowingLiquids = false;

        @Config.Comment({
                "When a bucket fills or empties the block you point at, with Backport Core's own waterlogging. ALWAYS: as in current Java. NOT_SNEAKING",
                "and SNEAKING: only then; otherwise the bucket pours beside the block."
        })
        @Setting.Server
        public BucketUse bucketUse = BucketUse.ALWAYS;

        @Config.Comment("Blocks that burn, such as wood, are eaten away in time by lava they hold (game rule doFireTick).")
        @Setting.Server
        public boolean lavaBurnsBlocks = true;

        @Config.Comment("Lava hardens beside a block that holds water through a closed side too, as in current Java. Off: only where they can touch.")
        @Setting.Server
        public boolean mixThroughClosedSides = true;

        @Config.Comment({
                "Many blocks of other mods hold liquids too: pipes, machines, lamps, slabs and more of about 140 mods, from the public domain lists",
                "Fluidlogged API's community made. Off: only the shapes current Java waterlogs, and what data packs name. A server and its players need",
                "the same choice."
        })
        @Setting.Server
        public boolean otherModsBlocks = true;
    }

    public static final class BiomeSettings {

        @Config.RequiresWorldRestart
        @Config.Comment({"How often each of the backports' biomes generates, as 'modid:biome=number': 1 is the default, 2",
                "doubles it, 0.5 halves it, 0 turns it off. Only chunks generated from now on change; chunks already",
                "generated keep their biomes. A line for a mod that isn't installed does nothing; a missing line is 1.",
                "Until Backport Core 1.6.0 each backport had its own list;",
                "Core read those into this one once. Nether Update's nether biomes: 1 is 1.16's map for the seed, more",
                "grows a biome, less shrinks it, 0 removes it."})
        @Setting.NewChunks
        @Config.LangKey("config.backportcore.biomes.weights")
        public String[] weights = {
                "cavesandcliffsbackport:lush_caves=1",
                "cavesandcliffsbackport:dripstone_caves=1",
                "wildupdatebackport:mangrove_swamp=1",
                "wildupdatebackport:deep_dark=1",
                "updateaquaticbackport:warm_ocean=1",
                "updateaquaticbackport:lukewarm_ocean=1",
                "updateaquaticbackport:deep_lukewarm_ocean=1",
                "updateaquaticbackport:cold_ocean=1",
                "updateaquaticbackport:deep_cold_ocean=1",
                "updateaquaticbackport:frozen_ocean=1",
                "updateaquaticbackport:deep_frozen_ocean=1",
                "villagerbackport:bamboo_jungle=1",
                "trailsandtalesbackport:cherry_grove=1",
                "trickytrialsbackport:pale_garden=1",
                "gamedropsbackport:dappled_forest=1",
                "gamedropsbackport:sulfur_caves=1",
                "gamedropsbackport:ice_caves=1",
                "netherupdatebackport:nether_wastes=1",
                "netherupdatebackport:crimson_forest=1",
                "netherupdatebackport:warped_forest=1",
                "netherupdatebackport:soul_sand_valley=1",
                "netherupdatebackport:basalt_deltas=1"};
    }

    public static final class Freezing {

        @Config.Comment({
                "Mobs that never freeze, by id (modid:name), besides 26.4's: polar bears, snow golems and every undead mob. Freeze ticks are shared by",
                "the family: Caves & Cliffs' powder snow and Game Drops' Freezing effect both add to them."
        })
        @Setting.Server
        public String[] freezeImmuneMobs = new String[0];

        @Config.Comment("Mobs that take five times the freeze damage, besides blazes, magma cubes and striders.")
        @Setting.Server
        public String[] freezeHurtsExtraMobs = new String[0];

        @Config.Comment("Armor items that keep their wearer from freezing, by id, besides every piece of leather armor.")
        @Setting.Server
        public String[] freezeImmuneWearables = new String[0];
    }

    public static final class TagSettings {

        @Config.Comment({
                "Make tags from the Ore Dictionary: #ore:<name> for each name as it is (#ore:ingotiron), and today's #forge: and #c: tags for the names",
                "that have one (ingotIron is #forge:ingots/iron and #c:ingots/iron). A tag file with \"replace\": true takes their place. Off: only tag",
                "files count."
        })
        @Setting.Server
        public boolean oreDictionaryTags = true;

        @Config.Comment({
                "The other way: a data pack's item tags give their members to the Ore Dictionary name they stand for",
                "(#c:ingots/silver and #forge:ingots/silver to ingotSilver, #minecraft:planks to plankWood), so other",
                "mods' recipes take them. Only tags a data pack has; a mod's own tag files are left alone.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean packTagsToOreDictionary = true;
    }

    public static final class DataPackSettings {

        @Config.Comment({
                "Read data packs as today's game does: each folder, .zip or .jar in config/backportcore/datapacks",
                "(config/backportcore/structures, its old name, still counts) and in a world's datapacks folder,",
                "with its pack.mcmeta overlays for the newest installed backport's version and its filter.",
                "/datapack lists the packs, switches them on and off, and writes a report of what Core reads.",
                "Off: only config/backportcore/structures is read, as before, and there is no /datapack.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean enabled = true;

        @Config.Comment({
                "Off (default): a data pack's loot table replaces the table outright, as today's game does. On: the backports still add their own items",
                "to it (sherds, smithing templates and the rest), as they do to vanilla's table."
        })
        @Setting.Server
        public boolean keepFamilyLootAdditions = false;

        @Config.Comment({
                "Today's data-driven enchantments: a data pack's enchantment files change the values of the game's",
                "enchantments (levels, costs, items, exclusive sets, effects), and an enchantment the game lacks is",
                "added from config/backportcore/datapacks (players need the same pack, as with a mod).",
                "Enchantments once added keep their place, so worlds' enchanted items never change.",
                "",
                "Takes effect the next time the game starts."
        })
        @Setting.Server
        @Config.RequiresMcRestart
        public boolean enchantments = true;

        @Config.Comment({
                "Run data packs' functions (.mcfunction) with today's command engine: #minecraft:load after every",
                "load and /reload, #minecraft:tick every tick, /function, /schedule and the rest. Chat and command",
                "blocks keep 1.12.2's syntax; /modern <command> runs one line of today's.",
                "",
                "Takes effect the next time a world loads."
        })
        @Setting.Server
        public boolean functions = true;

        @Config.Comment({
                "Make the world as its data packs describe it: new dimensions (dimension/), today's biomes and their",
                "features, and the overworld, the nether or the end where a pack changes how they are made. Those",
                "are then generated as in today's game from top to bottom, not only the pack's part. One that has",
                "chunks already keeps the generator it was made with.",
                "Off: packs' structures, functions and the rest still work, and no world is generated differently.",
                "",
                "Takes effect the next time a world loads."
        })
        @Setting.Server
        public boolean worldGeneration = true;

        @Config.Comment({
                "true: packs also make new chunks of an overworld, nether or end that has chunks already, as today's game does.",
                "Old chunks stay, so a border shows where they meet. false: such a dimension goes on as it was made.",
                "",
                "Takes effect the next time a world loads."
        })
        @Setting.Server
        public boolean existingWorlds = false;
    }

    public static final class Movement {

        @Config.Comment({
                "1.13's swimming: sprint with your head under water to swim, lying flat in a 0.6-block-tall shape, moving faster and following where",
                "you look, through one-block gaps. With Update Aquatic Backport installed, its swimming.enabled decides instead. On a server, the",
                "server's setting counts."
        })
        @Setting.Server
        public boolean swimming = true;

        @Config.Comment({
                "1.14's crawling: with no room to stand or crouch, such as under a trapdoor, you lie flat and crawl. With Village & Pillage Backport or",
                "Update Aquatic Backport installed, their Crawling setting decides instead. On a server, the server's setting counts, for players with",
                "Backport Core 1.6.1 or later."
        })
        @Setting.Server
        public boolean crawling = true;

        @Config.Comment({
                "1.14's shorter crouch: crouching makes you 1.5 blocks tall, so you fit through 1.5-block gaps. With Village & Pillage Backport",
                "installed, its Short Crouch setting decides instead. On a server, the server's setting counts, for players with Backport Core 1.6.1 or",
                "later."
        })
        @Setting.Server
        public boolean shortCrouch = true;

        @Config.Comment({
                "How the Crawl key works (Options > Controls > Backport Core; unbound by default): on, a press starts",
                "crawling and the next press stops it; off, you crawl while you hold it. It works where crawling is",
                "on, on land, and on a server only if the server has Backport Core 1.8.0 or later.",
                "",
                "Client only; a server ignores it. Not shown with Aqua Acrobatics installed, which has its own."
        })
        @Setting.Client
        public boolean crawlKeyToggle = true;

        @Config.Comment({
                "1.14's smooth camera height (MC-48401): when your eye height changes, as when you crouch, swim, crawl",
                "or glide, the camera glides to it over a few ticks instead of jumping. Works with swimming, crawling",
                "and the shorter crouch off.",
                "",
                "Client only; a server ignores it. Off by itself with Aqua Acrobatics or RandomPatches installed,",
                "which have their own."
        })
        @Setting.Client
        public boolean smoothCameraHeight = true;
    }

    public static final class Recipes {

        @Config.Comment({
                "Unlock the backports' crafting recipes the way vanilla unlocks its own: holding an iron",
                "ingot gives the smithing table's recipe, a stick or coal the campfire's. The recipe toast",
                "shows and the recipe appears in the recipe book. Off: the recipes still craft but never",
                "show in the recipe book.",
                "",
                "Recipes already unlocked stay unlocked."
        })
        @Setting.Server
        public boolean unlockRecipes = true;

        @Config.Comment({
                "When two crafting recipes fit the same grid, pick the one today's game picks: recipes sorted by id (path, then namespace), the",
                "first that fits. Off (default): 1.12.2's pick, the first registered, so existing modpacks craft as they always have."
        })
        @Setting.Server
        public boolean modernRecipeOrder = false;
    }

    /** Current vanilla's "Chunk Builder" video setting ({@code prioritizeChunkUpdates}, from 1.18.2), by its own value names. */
    public enum BlockUpdates {
        /** "Threaded": every rebuild goes to the chunk builder threads (current vanilla's default). */
        NONE,
        /** "Semi Blocking": only chunks the player changed are rebuilt at once. */
        PLAYER_AFFECTED,
        /** "Fully Blocking": also every changed chunk near the camera, the only rule before 1.18.2. */
        NEARBY
    }

    /** Where the active status effects show beside an inventory ({@code lookAndFeel.inventoryEffects}). */
    public enum InventoryEffectsPlacement {
        /** The inventory look's place; from 1.18's, compact while JEI's or HEI's item list is shown. */
        AUTO,
        /** Right of the inventory (1.18 on), full width wherever it fits. */
        RIGHT,
        /** Right of the inventory, 32 wide, icon only. */
        COMPACT,
        /** 1.12.2's column left of the inventory. */
        LEFT,
        /** None. */
        HIDDEN
    }

    public static final class Rendering {

        @Config.Comment({
                "Which changed chunks the game rebuilds at once, holding up the frame, instead of on the",
                "chunk builder threads. Current vanilla's \"Chunk Builder\" video setting (1.18.2 on):",
                "  NONE - none; every rebuild is threaded (\"Threaded\", current vanilla's default; a block",
                "    you break can leave a hole for a frame),",
                "  PLAYER_AFFECTED - only chunks you changed yourself, by placing or breaking a block",
                "    (\"Semi Blocking\"),",
                "  NEARBY - also every changed chunk within about 28 blocks of the camera (\"Fully Blocking\",",
                "    the only rule before 1.18.2). Blocks the server changes nearby, such as a kelp or sugar",
                "    cane column breaking, then cost a rebuild on the render thread every tick.",
                "",
                "Client only; a server ignores it. Takes effect at once. OptiFine, Celeritas, Vintagium and",
                "Nothirium replace this part of the game with their own threaded rebuilds; with them it does nothing."
        })
        @Setting.Client
        public BlockUpdates blockUpdates = BlockUpdates.PLAYER_AFFECTED;

        @Config.Comment({
                "With OptiFine (HD U G5): while you move fast, the land near you is drawn first. 1.12.2's search for chunks to draw stops at a",
                "chunk not built yet, so land that has arrived below you fills in one chunk section per build and shows holes for up to a second;",
                "with OptiFine (HD U G5), its build queue is also put nearest the camera first. Measured flying at 19 blocks a second with",
                "OptiFine: no holes within 2 chunks (81% of frames had one before), at about 15-20% fewer frames per second while flying. Off:",
                "1.12.2's and OptiFine's order. Without OptiFine it does nothing. Client only; a server ignores it. Takes effect at once."
        })
        @Setting.Client
        public boolean fillNearbyFirst = true;

        @Config.Comment({"Cobblestone walls and mods' walls join as from 1.16: no gap under a second row, no post in the middle of a straight",
                "wall with a block on it. Looks only. Only with a backport of 1.16 or later. Client only."})
        @Setting.Client
        public boolean modernWalls = true;
    }

    public static final class PresentationSettings {

        @Config.Comment({
                "Which panorama the title screen shows behind its buttons:",
                "  LATEST - the custom panorama if there is one, otherwise the newest installed backport's (vanilla's choice),",
                "  CUSTOM - the custom panorama: six faces in config/backportcore/panorama, a mod's, or a resource pack's",
                "           (docs/CUSTOM_PANORAMA.md),",
                "  a version, such as 1.14 - that version's, if a backport of it is installed (1.12.2 for 1.12.2's own),",
                "  ROTATE - a different one each time the game starts, the custom one included.",
                "",
                "Client only; a server ignores it. Takes effect the next time the game starts."
        })
        @Setting.Client
        @Config.RequiresMcRestart
        public String panorama = "LATEST";

        @Config.Comment({
                "Where the pause menu's Report Bugs button goes. By default, the backports' Discord.",
                "A modpack can point it at its own page. Leave it empty to hide the button.",
                "",
                "Client only; a server ignores it."
        })
        @Setting.Client
        public String reportBugsLink = "https://discord.gg/kxQvMDJBTN";

        @Config.Comment({
                "Where the pause menu's Give Feedback button goes. By default, the backports' Discord.",
                "A modpack can point it at its own page. Leave it empty for Mojang's feedback site.",
                "",
                "Client only; a server ignores it."
        })
        @Setting.Client
        public String giveFeedbackLink = "https://discord.gg/kxQvMDJBTN";

        @Config.Comment({
                "For modpacks: a version the game looks like even without a backport of it installed, such as 1.16",
                "or 26.4: Backport Core's own pieces of each version up to it (panorama, menus, options screens,",
                "splashes, chat, F3). Content still comes only from installed backports. A newer installed backport",
                "still sets the look, and Newest Look and the Look & Feel switches still apply. Empty: none.",
                "",
                "Client only; a server ignores it. Takes effect the next time the game starts."
        })
        @Setting.Client
        @Config.RequiresMcRestart
        public String lookVersion = "";
    }

    /**
     * The Look &amp; Feel page's switches ({@link com.exiledradio.backportcore.presentation.LookArea}). Client only: each
     * player picks their own look, and a server ignores these. Off puts that part back to 1.12.2's; the backports stay
     * installed and their content is unchanged.
     */
    public static final class LookAndFeelSettings {

        @Config.Comment({
                "Use the newer look and feel the installed backports bring. Off: everything below looks and",
                "feels as 1.12.2, and each switch keeps its own choice for when this is on again.",
                "",
                "Client only; a server ignores it."
        })
        @Setting.Client
        public boolean newerLook = true;

        @Config.Comment({
                "The newest version whose look is used: Latest (the newest installed backport), or a version",
                "such as 1.16 to stop there even with later backports installed.",
                "",
                "Client only; a server ignores it."
        })
        @Setting.Client
        public String newestLook = "LATEST";

        @Config.Comment("The newer world-loading screens: the spawn-area percentage, the chunk grid, the panorama behind it. Off: 1.12.2's.")
        @Setting.Client
        public boolean loadingScreens = true;

        @Config.Comment("The Mojang Studios screen when resources load. Off: none, as 1.12.2.")
        @Setting.Client
        public boolean startupScreen = true;

        @Config.Comment({
                "While the game starts, show what Forge shows in the Minecraft version the game looks like (from 1.20.1 its red window with the memory",
                "bar and the anvil), with this start's own numbers. Off: Forge 1.12.2's bars. Needs Startup Screen on, and Forge's own splash",
                "(config/splash.properties)."
        })
        @Setting.Client
        public boolean forgeStartScreen = true;

        @Config.Comment("The newer title screen: panorama, logo, fade-in and Accessibility button. Off: 1.12.2's.")
        @Setting.Client
        public boolean titleScreen = true;

        @Config.Comment("The newer versions' splash texts. Off: 1.12.2's list.")
        @Setting.Client
        public boolean splashes = true;

        @Config.Comment("Newer menus and buttons: backgrounds, button text, the pause and death screens, world backups. Off: 1.12.2's.")
        @Setting.Client
        public boolean menus = true;

        @Config.Comment({
                "A dark title bar on the game's window, as 26.3's has in Windows' dark mode. Off: as Windows draws it. Windows only. Client only; a",
                "server ignores it."
        })
        @Setting.Client
        public boolean darkTitleBar = false;

        @Config.Comment("The newer options screens (Accessibility, Mouse, Controls, Key Binds) and the options on them. Off: 1.12.2's.")
        @Setting.Client
        public boolean optionsScreens = true;

        @Config.Comment("The newer Video Settings: layout, sections, preset and its options. Off: 1.12.2's.")
        @Setting.Client
        public boolean videoSettings = true;

        @Config.Comment("Command suggestions and the newer chat options. Off: 1.12.2's Tab completion and chat.")
        @Setting.Client
        public boolean chat = true;

        @Config.Comment("The newer F3 screen, F3 keys, Debug Options and charts. Off: 1.12.2's.")
        @Setting.Client
        public boolean debug = true;

        @Config.Comment("The music toast and the newer toast textures. Off: 1.12.2's.")
        @Setting.Client
        public boolean toasts = true;

        @Config.Comment("The creative order, slot highlights and newer container textures. Off: 1.12.2's.")
        @Setting.Client
        public boolean inventory = true;

        @Config.Comment({
                "Draw your player in the survival inventory and the creative Inventory tab. Off: no player there. For mods that crash while the",
                "inventory draws the player (Core already stops drawing it for the rest of the session when that happens). Client only; a server",
                "ignores it."
        })
        @Setting.Client
        public boolean inventoryPlayer = true;

        @Config.Comment({
                "Where the active status effects show beside an inventory:",
                "  AUTO - where the inventory look puts them: right of the inventory from the 1.18 look on,",
                "    icons only while JEI's or HEI's item list is shown (as modern JEI does); else 1.12.2's",
                "    column on the left,",
                "  RIGHT - right of the inventory, with names wherever they fit, even beside JEI's list,",
                "  COMPACT - right of the inventory, icons only; hover one for its name and time,",
                "  LEFT - 1.12.2's column left of the inventory (the creative inventory moves right for it),",
                "  HIDDEN - none; the inventory stays centered.",
                "",
                "Client only; a server ignores it. Takes effect when an inventory next opens."
        })
        @Setting.Client
        public InventoryEffectsPlacement inventoryEffects = InventoryEffectsPlacement.AUTO;

        @Config.Comment("The newer menu music, in-game music and music options. Off: 1.12.2's.")
        @Setting.Client
        public boolean music = true;

        @Config.Comment({
                "The sounds of vanilla's blocks, mobs, weather and water as the installed backports' versions have them: quieter grass, gravel and",
                "chests, rain and thunder, new recordings. Off: 1.12.2's. Resource packs' own sounds always play as the pack made them. On a server,",
                "its own setting decides what it plays (pitches, how far thunder is heard) and yours how loud you hear it."
        })
        public boolean sounds = true;

        @Config.Comment("Each version's fog, sky, clouds and sunrise. Off: 1.12.2's.")
        @Setting.Client
        public boolean sky = true;

        @Config.Comment("Vanilla's text as the newer versions word it. Off: 1.12.2's wording.")
        @Setting.Client
        public boolean wording = true;

        @Config.Comment({
                "Air bubbles stay on screen after you surface, while your air refills (1.13 on). Off: they show only under water, as 1.12.2. Client",
                "only; a server ignores it."
        })
        @Setting.Client
        public boolean airAfterSurfacing = true;

        @Config.Comment({
                "When a HUD mod draws a bar itself (Classic Bars, Better UX, RPG-Hud; Mantle for hearts), the backports' version of that bar steps",
                "aside instead of drawing a second one: air bubbles, frozen hearts, the locator bar. Off: the backports do not look for them. Client",
                "only; a server ignores it."
        })
        @Setting.Client
        public boolean hudModsStepAside = true;
    }

    /** A single feature's setting ({@link com.exiledradio.backportcore.presentation.Features}). */
    public enum FeatureSetting {
        /** Follows the look: on from the version that added it, as today. */
        DEFAULT,
        /** On at any look version. */
        ON,
        /** Off at any look version. */
        OFF
    }

    /**
     * Single newer features ({@link com.exiledradio.backportcore.presentation.Feature}): DEFAULT follows the look version,
     * ON turns one on below its version, OFF turns it off. Client only; a server ignores these.
     */
    public static final class FeatureSettings {

        @Config.Comment({"1.15's Sneak and Sprint: Hold or Toggle (Accessibility Settings).", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting sneakSprintToggles = FeatureSetting.DEFAULT;

        @Config.Comment({"1.16's game mode switcher on F3 + F4.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting gameModeSwitcher = FeatureSetting.DEFAULT;

        @Config.Comment({"1.18's autosave indicator: \"Saving world\" at the bottom right while a save runs.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting autosaveIndicator = FeatureSetting.DEFAULT;

        @Config.Comment({"1.19.3's default skins: Steve, Alex, Ari, Efe, Kai, Makena, Noor, Sunny and Zuri, slim and wide,",
                "for players with no skin (offline). Picked from the UUID as modern vanilla does, so a player gets the same",
                "default as in modern versions. DEFAULT follows the look (Textures); ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting defaultSkins = FeatureSetting.DEFAULT;

        @Config.Comment({"1.19.4's Notification Time: how long toasts, subtitles and the held item's name stay.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting notificationTime = FeatureSetting.DEFAULT;

        @Config.Comment({"1.20.2's F3 + 1 and F3 + 2 charts in place of the lagometer.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting frameCharts = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.2's Reduce FPS When: a lower frame rate while away or minimized (Video Settings).", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting reduceFpsWhenInactive = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.2's High Contrast Block Outlines (Accessibility Settings).", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting highContrastOutline = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.2's air bubbles that pop, with a sound, as air runs out.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting airBubblePop = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.2's item names colored by rarity in tooltips.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting itemRarityTooltips = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.6's locator bar: other players as dots on the experience bar. Hidden when the",
                "locatorBar game rule is false. DEFAULT: on with a 1.21.6 or later backport installed; ON and OFF", "ignore it. Client only; the server sends positions to the players who show the bar."})
        @Setting.Look("features")
        public FeatureSetting locatorBar = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.6's fog: far land gets a pale haze before the fog at the edge of the render distance, and",
                "far clouds thin out into the sky. Shader packs, and mods with their own way to draw the land, keep", "their own. DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting modernFog = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.9's Invert Mouse X (Mouse Settings).", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting invertMouseX = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.9's Sprint Window: double-tap forward to sprint, in ticks (Controls).", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting sprintWindow = FeatureSetting.DEFAULT;

        @Config.Comment({"1.21.9's Save Unsent Chats: a message closed with Escape stays as a draft.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting chatDrafts = FeatureSetting.DEFAULT;

        @Config.Comment({"26.4's Repeat Recipe: R places the recipe book's last recipe again.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting repeatRecipe = FeatureSetting.DEFAULT;

        @Config.Comment({"26.4's Other Players screen on P: mute players' chat.", "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting otherPlayers = FeatureSetting.DEFAULT;

        @Config.Comment({"26.4's Improved Fog: the edge of the land fades into the sky behind it (Video Settings). Needs Modern Fog.",
                "DEFAULT follows the look; ON and OFF ignore it. Client only."})
        @Setting.Look("features")
        public FeatureSetting improvedFog = FeatureSetting.DEFAULT;

        @Config.Comment({"1.13's attaching: torches, redstone torches, buttons and levers go on the sides of glass,",
                "stained glass, glowstone, ice, sea lanterns, beacons and leaves. Off: 1.12.2, where they don't.",
                "",
                "Server setting; takes effect at once."})
        @Setting.Server
        public boolean attachToFullBlocks = true;
    }

    public static final class Textures {

        @Config.Comment({
                "Give vanilla's blocks, items and mobs the textures of the newest installed backport's",
                "version: 1.14's Texture Update to begin with, then every later version's retextures up",
                "to that one, such as 1.17's ores with Caves & Cliffs Backport. Off keeps 1.12.2's, and",
                "also puts back 1.12.2's look for the backports' own copies of things 1.12.2 already had",
                "(the tuxedo, red and Siamese cats). Blocks drawn on the other netherrack follow it: other",
                "mods' nether ores and Biomes O' Plenty's overgrown netherrack take the modern one when on,",
                "the backports' nylium and nether gold ore take 1.12.2's when off.",
                "",
                "Client only; a server ignores it. Resource packs you pick, and other mods that change a",
                "vanilla texture on purpose, still win over it. Villagers, horses and water keep 1.12.2's",
                "textures either way, and a texture a later version redrew for a new model keeps its older",
                "look: those don't fit 1.12.2's models or colors.",
                "",
                "Changing it in game reloads resources, as F3+T does."
        })
        @Setting.Client
        public boolean modernTextures = true;

        @Config.Comment({
                "Read resource packs made for 1.13 to 26.x: their textures under today's names stand in for",
                "1.12.2's (and for the backports' own blocks and items of the same name), their lang .json",
                "files and renamed sounds are read, overlays apply, and the pack list stops marking them as",
                "made for a newer version. Block states, models, shaders and textures a later version laid",
                "out for a new model are left out. Off reads them as plain 1.12.2 does.",
                "",
                "Client only; a server ignores it. Takes effect the next time the game starts."
        })
        @Setting.Client
        @Config.RequiresMcRestart
        public boolean modernResourcePacks = true;

        @Config.Comment({
                "Some data packs give their items pictures that lie in a resource pack of their own. Without it those",
                "items have missing textures.",
                "ALWAYS (default): when such a resource pack is not on, it is found and turned on: from the resourcepacks",
                "folder, from the data pack itself, or, for packs from Modrinth, as a download from there. Once you turn",
                "it off yourself, a chat message asks instead. On a server, your Server Resource Packs setting for that",
                "server counts: Enabled gets it, Prompt asks, Disabled does nothing.",
                "ASK: a chat message names the data pack, and a click in it gets the resource pack.",
                "OFF: no message; the server's log still names the packs.",
                "",
                "Client only; a server ignores it."
        })
        @Setting.Client
        public PackResourceMode downloadResourcePacks = PackResourceMode.ALWAYS;
    }

    /** What happens when a data pack's resource pack is not on, or vanilla's shader or sound files are missing. */
    public enum PackResourceMode {
        ASK, ALWAYS, OFF
    }
}
