package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.structure.ConcentricRings;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataPlacement;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.structure.DecorationRegion;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.BiomeNumbers;
import com.exiledradio.backportcore.worldgen.UndergroundBiomes;
import com.exiledradio.backportcore.worldgen.WideBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.BiomeSet;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.biome.Source;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.Layer;
import com.exiledradio.backportcore.worldgen.pack.gen.Layers;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.gen.Vanilla;
import com.exiledradio.backportcore.worldgen.pack.world.Level;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.AbstractSkeleton;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityHusk;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntityWitherSkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.DimensionType;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The open world's data packs' dimensions, biomes and terrain (since 1.9.0). As a world opens, before it loads, this
 * reads which dimensions its packs describe: new ones ({@code dimension/<name>.json}), and which of the game's three
 * their files change. Those are made by a {@link PackGenerator}.
 *
 * <p>One of the game's dimensions that has chunks already keeps the generator it was made with, whatever packs are
 * added later, and the other way round; {@code <world>/backportcore/worldgen.json} says which, with the new
 * dimensions' numbers and the biomes the world knows.
 */
public final class PackWorlds {
    private static final String FILE = "backportcore/worldgen.json";
    private static final String[] VANILLA = {"minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"};
    private static final int[] VANILLA_NUMBERS = {0, -1, 1};
    /** Below these most mods put theirs. */
    private static final int FIRST_NUMBER = 2600;

    private static final Map<Integer, PackDimension> DIMENSIONS = new LinkedHashMap<Integer, PackDimension>();
    private static final Set<Integer> REGISTERED = new HashSet<Integer>();
    @Nullable
    private static volatile Layers data;
    /** The same, only while packs make a dimension. */
    private static volatile Layers active;
    private static final Map<String, Optional<DataPlacement>> PLACEMENTS =
            new ConcurrentHashMap<String, Optional<DataPlacement>>();
    private static volatile Map<String, Tags> tags = Collections.emptyMap();
    /** Whether these are a server's, told to this client. */
    private static boolean remote;

    private PackWorlds() {
    }

    /** Core's pre-init. */
    public static void init() {
        Own.register();
        Presets.init();
        for (int i = 0; i < PackProvider.TYPES.length; i++) {
            PackProvider.TYPES[i] = DimensionType.register("data_pack_" + (i + 1), "_data_pack", FIRST_NUMBER + i, PackProvider.class, false);
        }
        String[] names = {"nether", "overworld", "end"};
        for (int i = 0; i < 3; i++) {
            PackProvider.CHANGED[i] = DimensionType.register("data_pack_" + names[i], "_data_pack", FIRST_NUMBER - 3 + i, i == 2 ? PackEnd.class
                    : PackProvider.class, false);
        }
        MinecraftForge.EVENT_BUS.register(new Events());
        MinecraftForge.EVENT_BUS.register(new Later());
        MinecraftForge.EVENT_BUS.register(new WorldSpawn());
        MinecraftForge.EVENT_BUS.register(new Chunk112());
        MinecraftForge.EVENT_BUS.register(new WideBiomes.Events());
        PackBiomeProvider.locate();
    }

    // ---- asking

    /** @return a dimension the open world's (on a client: the server's) packs make, or null. Any thread. */
    @Nullable
    public static PackDimension dimension(int number) {
        synchronized (DIMENSIONS) {
            return DIMENSIONS.get(number);
        }
    }

    /** @param id today's, with its namespace */
    @Nullable
    public static PackDimension dimension(String id) {
        synchronized (DIMENSIONS) {
            for (PackDimension d : DIMENSIONS.values()) {
                if (d.id.equals(id)) {
                    return d;
                }
            }
        }
        return null;
    }

    public static List<PackDimension> dimensions() {
        synchronized (DIMENSIONS) {
            return new ArrayList<PackDimension>(DIMENSIONS.values());
        }
    }

    /** @return the generator of a world its packs make, or null */
    @Nullable
    public static PackGenerator generator(World world) {
        world = DecorationRegion.real(world);
        if (!(world instanceof WorldServer) || ((WorldServer) world).getChunkProvider() == null) {
            return null;
        }
        IChunkGenerator g = ((WorldServer) world).getChunkProvider().chunkGenerator;
        return g instanceof PackGenerator ? (PackGenerator) g : null;
    }

    /**
     * For a mod that gives worlds other heights: those a dimension's packs ask for.
     *
     * @return lowest y and one above the highest, or null where packs do not make the dimension
     */
    @Nullable
    public static int[] heights(int number) {
        PackDimension d = dimension(number);
        return d == null ? null : new int[] {d.minY, d.minY + d.height};
    }

    /** @return the chunk a world its packs make has its middle in, or null in any other world */
    @Nullable
    public static ChunkPos origin(World world) {
        PackGenerator g = generator(world);
        return g == null ? null : new ChunkPos(g.level.origin()[0], g.level.origin()[1]);
    }

    /** @return the rings' chunks in a world its packs make with one biome, or null in any other world */
    @Nullable
    public static List<ChunkPos> rings(World world, ConcentricRings rings) {
        PackGenerator g = generator(world);
        return g == null || g.level.fixed() == null ? null : rings.generate(g.level.flat() ? 0L : world.getSeed(), null, g.level.fixed());
    }

    /** @return false in a world its packs make that has none of these biomes anywhere */
    public static boolean canHave(World world, Set<String> biomes) {
        PackGenerator g = generator(world);
        return g == null || g.canHave(biomes);
    }

    /** @return false in a flat world its packs make whose settings name other structure sets than this one */
    public static boolean hasSet(World world, String set) {
        PackGenerator g = generator(world);
        return g == null || g.level.hasSet(set);
    }

    /**
     * Whether the open world's packs, or 26.4 under them, have such a file; false where no packs make a dimension.
     *
     * @param folder {@code worldgen/biome}, {@code tags/worldgen/biome}
     * @param id with its namespace
     */
    public static boolean knows(String folder, String id) {
        Layers l = active;
        return l != null && id.indexOf(':') > 0 && l.other(folder, id) != null;
    }

    /** The ids of every such file, none where no packs make a dimension. */
    public static List<String> ids(String folder) {
        Layers l = active;
        return l == null ? Collections.<String>emptyList() : l.all(folder);
    }

    /** What a tag of {@code worldgen/biome} or {@code worldgen/structure} holds in 26.4 and the packs; empty where no packs make a dimension. */
    public static Set<String> tag(String kind, String id) {
        Tags t = tags.get(kind);
        return t == null ? Collections.<String>emptySet() : t.get(id);
    }

    /** The placement of a structure set as the open world's packs have it; null where no packs make a dimension. */
    @Nullable
    public static DataPlacement placement(String set) {
        Layers l = active;
        if (l == null) {
            return null;
        }
        return PLACEMENTS.computeIfAbsent(set, id -> {
            JsonElement e = l.other("worldgen/structure_set", id);
            if (e == null) {
                return Optional.empty();
            }
            try {
                return Optional.of(DataPlacement.readAny(e.getAsJsonObject().getAsJsonObject("placement")));
            } catch (RuntimeException bad) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Whether data packs make this world's terrain: it has 26.4's caves, ores, biomes and ground under its structures already. Since 1.9.0. */
    public static boolean makes(World world) {
        return generator(world) != null;
    }

    /**
     * What a data pack's dimension, its timelines and the biome at a block say of a yes-or-no attribute. Since 1.9.0.
     *
     * @param attribute without its namespace, {@code gameplay/can_start_raid}
     * @param field the dimension type's older field for it, or null; with a {@code !} before it, one that says the opposite
     * @param other what the game itself says; the answer in a world no pack has touched
     */
    public static boolean allows(World world, BlockPos pos, String attribute, @Nullable String field, boolean other) {
        PackDimension d = DIMENSIONS.isEmpty() ? null : dimension(world.provider.getDimension());
        if (d == null || d.vanilla() && !d.changed) {
            return other;
        }
        boolean not = field != null && field.startsWith("!");
        boolean is = d.looks.attribute(attribute) != null || field == null ? d.looks.yes(attribute, null, other)
                : not != d.looks.yes(null, not ? field.substring(1) : field, not != other);
        Looks l = PackBiomes.looks(UndergroundBiomes.biomeAt(world, pos));
        is = l == null ? is : l.yes(attribute, null, is);
        return d.timeline.at(attribute, is, (double) world.getWorldTime());
    }

    /** A column of the bare ground of a world its packs make, from {@link #columnBottom} up: 0 air, 1 a fluid, 2 the ground. Since 1.9.0. */
    public static byte[] column(World world, int x, int z) {
        return generator(world).level().whole(x, z);
    }

    /** @return the lowest y, the height and the sea level of the terrain its packs make, or null where they make none. Since 1.9.0. */
    @Nullable
    public static int[] terrain(World world) {
        PackGenerator g = generator(world);
        Numbers.Heights h = g == null ? null : g.level().heights();
        return h == null ? null : new int[] {h.minY, h.height, h.seaLevel};
    }

    /** The lowest y of {@link #column}. Since 1.9.0. */
    public static int columnBottom(World world) {
        return generator(world).level().minY;
    }

    /** Whether 26.4 has snow at a block of a world its packs make, by the biome there before it is blended. Since 1.9.0. */
    public static boolean cold(World world, BlockPos pos) {
        Level level = generator(world).level();
        return level.coarse(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).cold(pos.getX(), pos.getY(), pos.getZ(), level.seaLevel());
    }

    /** Where 26.4 lays the nether fossil of a chunk of a world its packs make, or null. Since 1.9.0. */
    @Nullable
    public static BlockPos fossil(World world, int chunkX, int chunkZ) {
        PackGenerator g = generator(world);
        Starts s = g == null ? null : g.starts();
        return s == null ? null : s.fossil(chunkX, chunkZ);
    }

    /** The game's structures a world its packs make builds itself; empty in any other world. */
    public static Set<String> built(World world) {
        PackGenerator g = generator(world);
        Starts s = g == null ? null : g.starts();
        return s == null ? Collections.<String>emptySet() : s.built();
    }

    /** {@link Starts#locate}, of a world with {@link #built} structures. */
    @Nullable
    public static StructureLocate.Found locate(WorldServer world, BlockPos from, Set<String> wanted,
                            List<StructureLocate.Placement> grids, List<Set<String>> ids) {
        return generator(world).starts().locate(from, wanted, grids, ids);
    }

    // ---- a world opens

    /** Before the world loads, its packs in force. */
    public static void worldOpened(File world, MinecraftServer server) {
        closed();
        File file = new File(world, FILE);
        JsonObject saved = read(file);
        boolean on = PackRepository.active() && CoreConfig.dataPacks.worldGeneration;
        if (!on && saved == null) {
            return;
        }
        JsonObject had = object(saved, "dimensions");
        JsonObject now = new JsonObject();
        List<Layer> folders = on ? DataPacks.layers() : Collections.<Layer>emptyList();
        Layers layers = new Layers(folders);
        Set<String> names = new LinkedHashSet<String>();
        Collections.addAll(names, VANILLA);
        names.addAll(layers.packed("dimension"));
        for (Map.Entry<String, JsonElement> e : had.entrySet()) {
            names.add(e.getKey());
        }
        String named = saved != null && saved.has("preset") ? saved.get("preset").getAsString() : null;
        String preset = named != null ? named : preset(world, server);
        JsonObject stems = Presets.dimensions(layers, preset);
        boolean packed = Presets.packed(layers, preset);
        if (named == null && packed && !new File(world, "level.dat").isFile()) {
            // level.dat has no place for a server's level-type that is a preset's id.
            named = preset;
        }
        if (packed) {
            BackportCore.LOGGER.info("This world is made from the data packs' preset {}.", preset);
            for (Map.Entry<String, JsonElement> e : stems.entrySet()) {
                names.add(ResourceIds.full(e.getKey()));
            }
        } else if (on && preset != null && stems.entrySet().isEmpty()) {
            BackportCore.LOGGER.error("No data pack has the world preset \"{}\"; the world is made without it.", preset);
        }
        Map<String, JsonObject> biomes = new LinkedHashMap<String, JsonObject>();
        List<List<String>> each = new ArrayList<List<String>>();
        Set<Integer> taken = new HashSet<Integer>();
        for (Map.Entry<String, JsonElement> e : had.entrySet()) {
            taken.add(e.getValue().getAsJsonObject().get("number").getAsInt());
        }
        for (String name : names) {
            try {
                one(name, layers, folders.isEmpty(), had, now, world, stems, packed, preset == null, biomes, each, taken);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("The data packs' dimension {} can't be made: {}", name, e.toString(), e);
                if (had.has(name)) {
                    now.add(name, had.get(name));
                }
            }
        }
        JsonObject known = object(saved, "biomes");
        savedBiomes(layers, known, biomes);
        if (!now.entrySet().isEmpty() || saved != null) {
            openBiomes(world, layers, biomes, known, each);
        }
        data = layers;
        if (!now.entrySet().isEmpty()) {
            use(layers);
        }
        if (now.entrySet().isEmpty() && saved == null && named == null) {
            return;
        }
        JsonObject out = new JsonObject();
        if (named != null) {
            out.addProperty("preset", named);
        }
        out.add("dimensions", now);
        JsonObject kept = new JsonObject();
        Map<String, String> missed = PackBiomes.missed();
        if (!missed.isEmpty()) {
            BackportCore.LOGGER.warn("{} of the {} biomes of this world's data packs did not fit into this game's {} biome numbers; a similar biome is in each"
                    + " one's place. Roughly Enough IDs (REID) or Just Enough IDs (JEID) adds room: {}", missed.size(), biomes.size(), Chunk112.most() + 1,
                            missed);
        }
        int made = 0;
        out.addProperty("missed", told(saved));
        for (Map.Entry<String, JsonObject> e : biomes.entrySet()) {
            if (!missed.containsKey(e.getKey()) && PackBiomes.biome(e.getKey()) instanceof WorldBiome) {
                // What a world without the pack needs to go on showing it.
                JsonObject few = fewFields(e.getValue());
                kept.add(e.getKey(), few);
                made++;
            }
        }
        if (made > 0) {
            BackportCore.LOGGER.info("Data pack biomes: {} with a number of their own, {} that this game has; {} of {} numbers are left.", made,
                    biomes.size() - made - missed.size(), WorldEntries.room(
                            ForgeRegistries.BIOMES, Chunk112.most()), Chunk112.most() + 1);
        }
        out.add("biomes", kept);
        if (!out.equals(saved)) {
            write(file, out);
        }
        state = out;
        stateFile = file;
    }

    /** Gives the packs' biomes their numbers. */
    private static void openBiomes(File world, Layers layers, Map<String, JsonObject> biomes, JsonObject known, List<List<String>> each) {
        Map<String, JsonObject> own = new LinkedHashMap<String, JsonObject>();
        for (String id : Vanilla.get().ids("worldgen/biome")) {
            own.put(id, layers.json("biome", id).getAsJsonObject());
        }
        List<String> had112 = new ArrayList<String>();
        for (Map.Entry<String, JsonElement> e : known.entrySet()) {
            had112.add(e.getKey());
        }
        PackBiomes.open(biomes, new HashSet<String>(layers.packed("worldgen/biome")), had112, each, own,
                BiomeNumbers.unusable(world));
    }

    /** From here on the world is made from these layers. */
    private static void use(Layers layers) {
        Map<String, Tags> kinds = new HashMap<String, Tags>();
        for (String kind : new String[] {"worldgen/biome", "worldgen/structure"}) {
            kinds.put(kind, new Tags(layers, kind));
        }
        tags = kinds;
        PLACEMENTS.clear();
        active = layers;
        DataTags.clear();
    }

    /** The fields a biome keeps in the save. */
    private static JsonObject fewFields(JsonObject biome) {
        JsonObject few = new JsonObject();
        for (String key : new String[] {"temperature", "downfall", "has_precipitation", "precipitation", "effects"}) {
            if (biome.has(key)) {
                few.add(key, biome.get(key));
            }
        }
        return few;
    }

    /** The biomes the save knows and no dimension names any more. */
    private static void savedBiomes(Layers layers, JsonObject known, Map<String, JsonObject> biomes) {
        for (Map.Entry<String, JsonElement> e : known.entrySet()) {
            if (!biomes.containsKey(e.getKey())) {
                JsonElement f = layers.json("biome", e.getKey());
                biomes.put(e.getKey(), (f == null ? e.getValue() : f).getAsJsonObject());
            }
        }
    }

    /** What worldgen.json says of the open world, and where that file is. */
    private static JsonObject state;
    private static File stateFile;

    /** Of how many biomes that did not fit someone has been told. */
    private static int told(@Nullable JsonObject saved) {
        return saved != null && saved.has("missed") ? saved.get("missed").getAsInt() : 0;
    }

    private static JsonObject object(@Nullable JsonObject in, String key) {
        return in != null && in.has(key) ? in.getAsJsonObject(key) : new JsonObject();
    }

    private static void one(String name, Layers layers, boolean none, JsonObject had, JsonObject now, File world, JsonObject stems, boolean packed,
            boolean none112,
                            Map<String, JsonObject> biomes, List<List<String>> each, Set<Integer> taken) {
        int vanilla = Arrays.asList(VANILLA).indexOf(name);
        JsonObject before = had.has(name) ? had.getAsJsonObject(name) : null;
        JsonElement file = layers.other("dimension", name);
        boolean ofPreset = false;
        if (file == null && !none && (vanilla >= 0 || packed)) {
            file = stems.get(name);
            ofPreset = packed && file != null && !file.equals(Presets.own(name));
            if (file == null && vanilla > 0 && none112) {
                // A world type no preset is like has the usual nether and end.
                file = Presets.dimensions(layers, "minecraft:normal").get(name);
            }
        }
        if (file == null || !file.isJsonObject() || !file.getAsJsonObject().has("generator")) {
            if (before != null) {
                now.add(name, before);
                if (vanilla < 0) {
                    // Its pack is gone: the number stays, and the place is empty.
                    add(new PackDimension(name, before.get("number").getAsInt(), before.getAsJsonObject("type"), null));
                }
            }
            return;
        }
        JsonObject stem = file.getAsJsonObject();
        JsonObject generator = stem.getAsJsonObject("generator");
        JsonElement t = stem.get("type");
        JsonElement type = t != null && t.isJsonObject() ? t : layers.other("dimension_type", t == null ? name : t.getAsString());
        if (type == null) {
            throw new IllegalArgumentException("no such dimension type: " + t);
        }
        type = timelines(type.getAsJsonObject(), layers);
        BiomeSet set = new BiomeSet(layers);
        Reach reach = new Reach(layers).from(generator);
        Collection<PackBiome> possible = Source.read(Level.biomes(generator), set, layers).biomes;
        for (PackBiome b : possible) {
            reach.file("worldgen/biome", b.id);
        }
        boolean chosen = before != null;
        if (vanilla >= 0 && !chosen) {
            File folder = vanilla == 0 ? world : new File(world, "DIM" + VANILLA_NUMBERS[vanilla]);
            boolean packs = ofPreset || reach.pack != null || layers.packed("dimension").contains(name)
                    || t != null && t.isJsonPrimitive() && layers.packed("dimension_type").contains(ResourceIds.full(t.getAsString()));
            if (!packs) {
                return;
            }
            if (made(folder) && !CoreConfig.dataPacks.existingWorlds) {
                BackportCore.LOGGER.info("Data packs change how {} is made, but this world's has chunks already: it stays as it was "
                        + "(dataPacks.existingWorlds).", name);
                return;
            }
            BackportCore.LOGGER.info("Data packs make this world's {} ({}).", name, reach.pack == null ? "its own file" : reach.pack);
        }
        int number = vanilla >= 0 ? VANILLA_NUMBERS[vanilla] : chosen ? before.get("number").getAsInt() : free(taken);
        taken.add(number);
        PackDimension d = new PackDimension(name, number, type.getAsJsonObject(), generator);
        if (vanilla >= 0) {
            Layers plain = new Layers(Collections.<Layer>emptyList());
            d.against(timelines(plain.other("dimension_type", name).getAsJsonObject(), plain));
        }
        JsonObject entry = new JsonObject();
        entry.addProperty("number", number);
        entry.add("type", type);
        now.add(name, entry);
        List<String> ids = new ArrayList<String>();
        for (PackBiome b : possible) {
            biomes.put(b.id, b.json);
            ids.add(b.id);
        }
        each.add(ids);
        add(d);
    }

    /** A type with its timelines written out; 26.4's own go by name, as this game does what they do. */
    private static JsonObject timelines(JsonObject type, Layers layers) {
        JsonElement named = type.get("timelines");
        if (named == null) {
            return type;
        }
        JsonArray out = new JsonArray();
        Set<String> seen = new HashSet<String>();
        for (JsonElement e : named.isJsonArray() ? named.getAsJsonArray() : one(named)) {
            timeline(e, layers, out, seen);
        }
        JsonObject copy = new JsonObject();
        for (Map.Entry<String, JsonElement> e : type.entrySet()) {
            copy.add(e.getKey(), e.getKey().equals("timelines") ? out : e.getValue());
        }
        return copy;
    }

    private static JsonArray one(JsonElement e) {
        JsonArray out = new JsonArray();
        out.add(e);
        return out;
    }

    private static void timeline(JsonElement e, Layers layers, JsonArray out, Set<String> seen) {
        if (e.isJsonObject() && !e.getAsJsonObject().has("id")) {
            out.add(e);
            return;
        }
        String id = e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString();
        boolean tag = id.startsWith("#");
        String key = ResourceIds.full(tag ? id.substring(1) : id);
        if (!seen.add((tag ? "#" : "") + key)) {
            return;
        }
        if (tag) {
            List<JsonElement> files = layers.tags("timeline", key);
            int from = 0;
            for (int i = 0; i < files.size(); i++) {
                JsonObject o = files.get(i).getAsJsonObject();
                from = o.has("replace") && o.get("replace").getAsBoolean() ? i : from;
            }
            for (JsonElement file : files.subList(from, files.size())) {
                for (JsonElement v : file.getAsJsonObject().getAsJsonArray("values")) {
                    timeline(v, layers, out, seen);
                }
            }
        } else if (key.startsWith("minecraft:") && !layers.packed("timeline").contains(key)) {
            out.add(new JsonPrimitive(key));
        } else if (layers.other("timeline", key) != null) {
            out.add(layers.other("timeline", key));
        }
    }

    private static int free(Set<Integer> taken) {
        int n = FIRST_NUMBER;
        while (taken.contains(n) || DimensionManager.isDimensionRegistered(n)) {
            n++;
        }
        return n;
    }

    private static void add(PackDimension d) {
        synchronized (DIMENSIONS) {
            if (!d.vanilla() && d.slot < 0) {
                int used = 0;
                for (PackDimension other : DIMENSIONS.values()) {
                    used += other.vanilla() ? 0 : 1;
                }
                d.slot = Math.min(used, PackProvider.TYPES.length - 1);
            }
            DIMENSIONS.put(d.number, d);
        }
        if (d.changed) {
            provider(d.number, d.provider());
        }
        if (!d.vanilla()) {
            if (DimensionManager.isDimensionRegistered(d.number)) {
                if (DimensionManager.getProviderType(d.number) != d.slot()) {
                    BackportCore.LOGGER.error("Dimension number {} is another mod's now; the data packs' {} can't be entered.", d.number, d.id);
                }
                return;
            }
            DimensionManager.registerDimension(d.number, d.slot());
            // As today: a dimension is there for as long as the server runs.
            DimensionManager.keepDimensionLoaded(d.number, true);
            REGISTERED.add(d.number);
        }
    }

    /** Another provider for one of the game's own dimensions, before its world is made. */
    private static void provider(int number, DimensionType type) {
        if (DimensionManager.isDimensionRegistered(number)) {
            DimensionManager.unregisterDimension(number);
        }
        DimensionManager.registerDimension(number, type);
    }

    /** Whether a dimension's folder has chunks. */
    private static boolean made(File folder) {
        String[] files = new File(folder, "region").list();
        if (files != null) {
            for (String f : files) {
                if (f.endsWith(".mca")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Today's preset for the world's type; null for a type no preset is like. */
    @Nullable
    private static String preset(File world, MinecraftServer server) {
        String type = null;
        String options = null;
        File level = new File(world, "level.dat");
        if (level.isFile()) {
            try (FileInputStream in = new FileInputStream(level)) {
                NBTTagCompound tag = CompressedStreamTools.readCompressed(in).getCompoundTag("Data");
                type = tag.getString("generatorName");
                options = tag.getString("generatorOptions");
                if (type.equals(Presets.TYPE.getName())) {
                    return options;
                }
            } catch (IOException e) {
                BackportCore.LOGGER.warn("level.dat can't be read: {}", e.toString());
            }
        }
        if ((type == null || type.isEmpty()) && server.isDedicatedServer()) {
            type = ((DedicatedServer) server).getStringProperty("level-type", "DEFAULT");
            options = ((DedicatedServer) server).getStringProperty("generator-settings", "");
            if (type.equalsIgnoreCase(Presets.TYPE.getName())) {
                return options;
            }
        }
        return Presets.of(type == null ? "default" : type, options);
    }

    // ---- files

    @Nullable
    private static JsonObject read(File file) {
        if (!file.isFile()) {
            return null;
        }
        try {
            return new JsonParser().parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("{} can't be read.", file, e);
            return null;
        }
    }

    private static void write(File file, JsonObject json) {
        try {
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), new GsonBuilder().setPrettyPrinting().create().toJson(json).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            BackportCore.LOGGER.error("{} can't be written.", file, e);
        }
    }

    private static final Set<Integer> KEPT = new HashSet<Integer>();

    /**
     * A command or function works in a dimension: it stays open until the server stops, as every dimension of today's
     * game does. 1.12.2 closes one without players at once, so a pack's every tick would open it anew.
     */
    public static void keep(int number) {
        if (number != 0 && KEPT.add(number)) {
            DimensionManager.keepDimensionLoaded(number, true);
        }
    }

    /** The world is closed, or the client left the server. */
    public static void closed() {
        state = null;
        remote = false;
        for (PackDimension d : dimensions()) {
            if (d.changed) {
                provider(d.number, DimensionType.getById(d.number));
            }
        }
        synchronized (DIMENSIONS) {
            DIMENSIONS.clear();
        }
        for (int number : REGISTERED) {
            if (DimensionManager.isDimensionRegistered(number)) {
                DimensionManager.keepDimensionLoaded(number, false);
                DimensionManager.unregisterDimension(number);
            }
        }
        REGISTERED.clear();
        for (int number : KEPT) {
            DimensionManager.keepDimensionLoaded(number, false);
        }
        KEPT.clear();
        PackBiomes.closed();
        WorldBiome.forgetMobs();
        States.clear();
        data = null;
        if (active != null) {
            active = null;
            tags = Collections.emptyMap();
            DataTags.clear();
        }
    }

    // ---- the generator

    private static final Field BIOMES = ObfuscationReflectionHelper.findField(WorldProvider.class, "field_76578_c");

    /** {@code WorldServer.createChunkProvider}, in place of the provider's {@code createChunkGenerator}. */
    public static IChunkGenerator generator(WorldProvider provider, WorldServer world) {
        PackDimension d = dimension(provider.getDimension());
        if (d == null || d.generator == null || data == null) {
            return provider.createChunkGenerator();
        }
        try {
            int minY = d.minY;
            int top = d.minY + d.height;
            if (d.flat()) {
                // Layers from the lowest block up: the world's own lowest, or they would be cut off.
                minY = Math.max(minY, WorldHeights.minY(world));
                top = Math.max(minY + 16, Math.min(top, WorldHeights.maxYExclusive(world)));
            }
            if (WorldHeights.minY(world) > minY || WorldHeights.maxYExclusive(world) < top) {
                BackportCore.LOGGER.warn("{} runs from y {} to {} in its data pack and from {} to {} here: what is outside is cut off.", d.id, d.minY,
                        d.minY + d.height - 1, WorldHeights.minY(world), WorldHeights.maxYExclusive(world) - 1);
            }
            Steps.aside();
            Level level = new Level(d.id, d.generator, data, world.getSeed(), minY, top - minY);
            PackBiomeProvider biomes = new PackBiomeProvider(level);
            BIOMES.set(provider, biomes);
            // 1.12.2 never finishes the light of, and so never sends, a chunk whose sea is below y 0
            world.setSeaLevel(Math.max(0, level.seaLevel()));
            // Not getChunkSaveLocation: the world has no chunk loader yet.
            File folder = world.getSaveHandler().getWorldDirectory();
            String own = provider.getSaveFolder();
            return new PackGenerator(world, d, level, biomes, own == null ? folder : new File(folder, own));
        } catch (RuntimeException | IllegalAccessException e) {
            BackportCore.LOGGER.error("The data packs' {} can't be made; the game's own is.", d.id, e);
            return provider.createChunkGenerator();
        }
    }

    /** Saves and closes generators with their worlds. */
    private static final class Events {
        /** Once a world, and again if it becomes another number: whoever can install a mod. */
        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            int missed = PackBiomes.missed().size();
            MinecraftServer server = event.player.getServer();
            if (state == null || missed == told(state) || server == null
                    || !server.isSinglePlayer() && !server.getPlayerList().canSendCommands(event.player.getGameProfile())) {
                return;
            }
            if (missed > 0) {
                event.player.sendMessage(new TextComponentTranslation("backportcore.datapacks.biomes_missed", missed, Chunk112.most() + 1)
                        .setStyle(new Style().setColor(TextFormatting.YELLOW)));
            }
            state.addProperty("missed", missed);
            write(stateFile, state);
        }

        @SubscribeEvent
        public void onTick(TickEvent.WorldTickEvent event) {
            PackGenerator g = event.phase == TickEvent.Phase.END && !DIMENSIONS.isEmpty() ? generator(event.world) : null;
            if (g != null) {
                g.tick();
            }
        }

        @SubscribeEvent
        public void onSave(WorldEvent.Save event) {
            PackGenerator g = generator(event.getWorld());
            if (g != null) {
                g.save();
            }
        }

        /** The light a dimension's type lets monsters start in. Where this game's own rule wants less of it, that stays. */
        @SubscribeEvent
        public void onSpawn(LivingSpawnEvent.CheckSpawn event) {
            World world = event.getWorld();
            PackDimension d = world.isRemote ? null : dimension(world.provider.getDimension());
            if (d == null || d.vanilla() && !d.changed || !(event.getEntityLiving() instanceof EntityMob)
                    || event.getEntityLiving() instanceof EntityBlaze) {
                return;
            }
            int most = d.monsterLight(world.rand);
            BlockPos pos = new BlockPos(event.getX(), event.getY(), event.getZ());
            int block = world.getLightFor(EnumSkyBlock.BLOCK, pos);
            if (d.monsterBlockLight() < 15 && block > d.monsterBlockLight()
                    || most >= 0 && Math.max(block, world.getLightFor(EnumSkyBlock.SKY, pos) - (world.isThundering() ? 10
                            : world.getSkylightSubtracted())) > most) {
                event.setResult(Event.Result.DENY);
            }
        }

        /**
         * Joining a server whose packs have biomes this client lacks, where Forge would refuse the connection: the server
         * tells of them right after ({@link #read}). A save's, whose packs are gone, are no loss either.
         */
        @SubscribeEvent
        public void onMissing(RegistryEvent.MissingMappings<Biome> event) {
            for (RegistryEvent.MissingMappings.Mapping<Biome> m : event.getAllMappings()) {
                if (!Loader.isModLoaded(m.key.getNamespace()) || m.key.getNamespace().equals("minecraft")) {
                    m.ignore();
                }
            }
        }

        /** {@code gameplay/bed_rule}: when a bed lets the player sleep, and wakes them. */
        @SubscribeEvent
        public void onSleep(SleepingTimeCheckEvent event) {
            WorldProvider provider = event.getEntityPlayer().world.provider;
            int sleeps = provider instanceof PackProvider ? ((PackProvider) provider).sleeps() : -1;
            if (sleeps >= 0) {
                event.setResult(sleeps == 1 ? Event.Result.ALLOW
                        : Event.Result.DENY);
            }
        }

        /** {@code gameplay/monsters_burn} where it isn't day: the undead burn under the sky. By day they do anyway. */
        @SubscribeEvent
        public void onBurn(LivingEvent.LivingUpdateEvent event) {
            EntityLivingBase e = event.getEntityLiving();
            if (DIMENSIONS.isEmpty() || e.world.isRemote || !(e instanceof EntityZombie && !(e instanceof EntityHusk)
                    && !(e instanceof EntityPigZombie) || e instanceof AbstractSkeleton
                    && !(e instanceof EntityWitherSkeleton)) || e.isChild() || e.world.isDaytime()) {
                return;
            }
            PackDimension d = dimension(e.world.provider.getDimension());
            if (d == null || d.vanilla() && !d.changed) {
                return;
            }
            BlockPos pos = new BlockPos(e.posX, e.posY + e.getEyeHeight(), e.posZ);
            Looks l = PackBiomes.looks(UndergroundBiomes.biomeAt(e.world, pos));
            boolean burns = d.looks.yes("gameplay/monsters_burn", null, false);
            burns = l == null ? burns : l.yes("gameplay/monsters_burn", null, burns);
            burns = d.timeline.at("gameplay/monsters_burn", burns, (double) e.world.getWorldTime());
            float light = burns ? e.getBrightness() : 0.0F;
            if (light > 0.5F && e.getRNG().nextFloat() * 30.0F < (light - 0.4F) * 2.0F && e.world.canSeeSky(pos)) {
                ItemStack hat = e.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
                if (hat.isEmpty()) {
                    e.setFire(8);
                } else if (hat.isItemStackDamageable()) {
                    hat.setItemDamage(hat.getItemDamage() + e.getRNG().nextInt(2));
                    if (hat.getItemDamage() >= hat.getMaxDamage()) {
                        e.renderBrokenItemStack(hat);
                        e.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
                    }
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onUnload(WorldEvent.Unload event) {
            PackGenerator g = generator(event.getWorld());
            if (g != null) {
                g.save();
                g.close();
            }
        }
    }

    // ---- clients

    /** What a client has to know before it enters any of them. */
    public static NBTTagCompound write() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound dimensions = new NBTTagCompound();
        for (PackDimension d : dimensions()) {
            NBTTagCompound one = new NBTTagCompound();
            one.setInteger("number", d.number);
            one.setInteger("slot", d.slot);
            one.setBoolean("changed", d.changed);
            one.setString("type", d.type.toString());
            dimensions.setTag(d.id, one);
        }
        root.setTag("dimensions", dimensions);
        root.setTag("biomes", PackBiomes.write());
        return root;
    }

    /** Server: whether a client has to be told anything. */
    public static boolean told() {
        return !dimensions().isEmpty() || PackBiomes.told();
    }

    /** Client: left the server. A local game's own go when its server stops. */
    public static void clearRemote() {
        if (remote) {
            closed();
        }
    }

    /** Client, before the join packet. */
    public static void read(NBTTagCompound root) {
        closed();
        remote = true;
        NBTTagCompound dimensions = root.getCompoundTag("dimensions");
        for (String id : dimensions.getKeySet()) {
            NBTTagCompound one = dimensions.getCompoundTag(id);
            PackDimension d = new PackDimension(id, one.getInteger("number"), new JsonParser().parse(one.getString("type")).getAsJsonObject(), null);
            d.slot = one.getInteger("slot");
            d.changed = one.getBoolean("changed");
            add(d);
        }
        PackBiomes.read(root.getCompoundTag("biomes"));
    }
}
