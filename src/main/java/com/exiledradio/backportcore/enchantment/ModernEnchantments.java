package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Data-driven enchantments (1.21's {@code data/<ns>/enchantment/<path>.json}) on 1.12.2's enchantment registry.
 *
 * <ul>
 * <li><b>Built-in pack.</b> Core ships today's vanilla files ({@code backportcore_data/enchantment/}, made by
 *     {@code tools/enchantments}): 1.12.2's enchantments and the backports' (Swift Sneak, Density, Loyalty, ...) as
 *     today's game writes them. They describe what the code already does: they change nothing by themselves.</li>
 * <li><b>Changing an enchantment.</b> A data pack's file for an enchantment the game has (1.12.2's, a backport's, any
 *     mod's) changes the fields where it differs from the built-in file: max level, weight, costs, anvil cost (as
 *     1.12.2's rarity), supported and primary items, exclusive set, slots, and effect components. The enchantment keeps
 *     its code and its numeric id. Enchantment tags a pack adds to ({@code in_enchanting_table}, {@code treasure},
 *     {@code curse}, {@code exclusive_set/...}) count the same way. A world's pack changes values on that world.</li>
 * <li><b>New enchantments.</b> An id the game lacks becomes a {@link DataEnchantment} at startup, from the mod jars and
 *     {@code config/backportcore/datapacks/} (both sides need the pack, as with a mod). Its effects run through
 *     {@link EnchantmentEffects}. Forge keeps each world's numeric ids, and an id once registered is remembered in
 *     {@code config/backportcore/data_enchantments.txt}: if its pack goes away, a placeholder keeps the id, so the
 *     enchanted items and books of a world never turn into another enchantment.</li>
 * </ul>
 *
 * The values reach 1.12.2's code through patch P150 (every {@code Enchantment} subclass's getters) and P151 (an
 * enchanting table entry's weight); effects through P152 (melee damage) and P153 (item damage) and events.
 *
 * @since 1.9.0
 */
public final class ModernEnchantments {

    static final String FOLDER = "enchantment";
    private static final String BUILTIN = "/backportcore_data/enchantment/";
    private static final String SEEN_FILE = "backportcore/data_enchantments.txt";

    /** The effect components Core runs ({@link EnchantmentEffects}, {@link EnchantmentEvents}). */
    static final Set<String> SUPPORTED = new HashSet<String>(Arrays.asList("damage", "damage_protection", "attributes",
            "post_attack", "tick", "location_changed", "hit_block", "projectile_spawned", "damage_immunity",
            "block_experience", "mob_experience", "item_damage", "armor_effectiveness", "knockback", "repair_with_xp"));

    private static Map<String, JsonObject> builtin;
    private static final List<DataEnchantment> DATA = new java.util.concurrent.CopyOnWriteArrayList<DataEnchantment>();
    /** Made for some world this game, by id: the same objects when a world has them again. */
    private static final Map<String, DataEnchantment> MADE = new LinkedHashMap<String, DataEnchantment>();
    /** In {@link #DATA} for the open world (or the server this client is on) only. */
    private static final Set<DataEnchantment> FOR_WORLD = new LinkedHashSet<DataEnchantment>();
    /** Client, on a server: the server's packs' files by id, in place of this client's; else null. */
    @Nullable
    private static volatile Map<ResourceLocation, Copy> remote;
    /** Client: took enchantments from a server. */
    private static boolean joined;
    private static volatile State state = new State();

    private ModernEnchantments() {
    }

    /** What the last load worked out; replaced whole on each load. */
    static final class State {
        final Map<Enchantment, Change> changes = new IdentityHashMap<Enchantment, Change>();
        /** The definition in force for every enchantment that has one (built-in, a jar's, a pack's). */
        final Map<Enchantment, EnchantmentDef> defs = new IdentityHashMap<Enchantment, EnchantmentDef>();
        /** The effect components Core runs, per enchantment. */
        final Map<Enchantment, Map<String, JsonElement>> engine = new IdentityHashMap<Enchantment, Map<String, JsonElement>>();
        final Set<String> components = new HashSet<String>();
        final Set<String> touchedTags = new HashSet<String>();
        final List<String> notes = new ArrayList<String>();
        int changed;
    }

    /** One code enchantment's changes from a data pack: which fields the pack's file sets differently. */
    static final class Change {
        final EnchantmentDef def;
        boolean maxLevel;
        boolean cost;
        boolean weight;
        boolean anvil;
        boolean supported;
        boolean primary;
        boolean exclusive;
        boolean slots;
        boolean damage;
        boolean protection;
        @Nullable
        Enchantment.Rarity codeRarity;

        Change(EnchantmentDef def) {
            this.def = def;
        }

        boolean any() {
            return maxLevel || cost || weight || anvil || supported || primary || exclusive || slots || damage || protection;
        }
    }

    // ---- asking

    /** @return true if data-driven enchantments are on ({@code dataPacks.enabled} and {@code dataPacks.enchantments}) */
    public static boolean enabled() {
        return PackRepository.active() && CoreConfig.dataPacks.enchantments;
    }

    /**
     * @return this game's enchantment for today's id: the registered one of that name ({@code minecraft:sharpness}, a
     *         pack's own), 1.12.2's {@code sweeping} for {@code sweeping_edge}, else a backport's of that path
     *         ({@code minecraft:swift_sneak}); null if none
     */
    @Nullable
    public static Enchantment resolve(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String name = id.startsWith("#") ? id.substring(1) : id;
        name = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        if ("minecraft:sweeping_edge".equals(name)) {
            name = "minecraft:sweeping";
        }
        ResourceLocation rl;
        try {
            int colon = name.indexOf(':');
            rl = new ResourceLocation(name.substring(0, colon), name.substring(colon + 1));
        } catch (RuntimeException e) {
            return null;
        }
        Enchantment e = ForgeRegistries.ENCHANTMENTS.getValue(rl);
        if (e == null && "minecraft".equals(rl.getNamespace())) {
            e = Tags.familyEnchantment(name);
        }
        return e;
    }

    /** @return today's id of an enchantment ({@code minecraft:sweeping_edge}, {@code minecraft:swift_sneak}) */
    public static String modernId(Enchantment e) {
        ResourceLocation rl = e.getRegistryName();
        if (rl == null) {
            return "";
        }
        if ("minecraft".equals(rl.getNamespace())) {
            return "sweeping".equals(rl.getPath()) ? "minecraft:sweeping_edge" : rl.toString();
        }
        String modern = "minecraft:" + rl.getPath();
        return builtin().containsKey(modern) && resolve(modern) == e ? modern : rl.toString();
    }

    /** @return the definition in force for an enchantment (a pack's, a jar's or Core's built-in), or null */
    @Nullable
    public static EnchantmentDef definition(Enchantment e) {
        return state.defs.get(e);
    }

    /** @return the enchantments packs added (placeholders of removed ones included) */
    public static List<DataEnchantment> dataEnchantments() {
        return Collections.unmodifiableList(DATA);
    }

    /** @return true if some loaded enchantment has an effect component Core runs ({@code tick}, {@code post_attack}) */
    public static boolean hasComponent(String component) {
        return state.components.contains(component);
    }

    /** @return the component's effects Core runs for this enchantment, or null */
    @Nullable
    static JsonElement engine(Enchantment e, String component) {
        Map<String, JsonElement> m = state.engine.get(e);
        return m == null ? null : m.get(component);
    }

    @Nullable
    static Change change(Enchantment e) {
        State s = state;
        return s.changes.isEmpty() ? null : s.changes.get(e);
    }

    /** @return true if a data pack adds to or replaces this enchantment tag (or one it includes) */
    static boolean tagTouched(String tag) {
        return state.touchedTags.contains(normalize(tag));
    }

    /** @return what the last load noted (fields and effects that cannot apply), for the report */
    public static List<String> notes() {
        return Collections.unmodifiableList(state.notes);
    }

    /** @return how many enchantments the last load changed */
    public static int changedCount() {
        return state.changed;
    }

    // ---- built-in pack

    /** Today's vanilla files, by id. */
    static synchronized Map<String, JsonObject> builtin() {
        if (builtin == null) {
            Map<String, JsonObject> out = new LinkedHashMap<String, JsonObject>();
            InputStream index = ModernEnchantments.class.getResourceAsStream(BUILTIN + "index.txt");
            if (index != null) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(index, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty() || line.startsWith("#")) {
                            continue;
                        }
                        String path = line.substring(line.indexOf(':') + 1);
                        InputStream in = ModernEnchantments.class.getResourceAsStream(BUILTIN + path + ".json");
                        if (in != null) {
                            try (Reader jr = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                                out.put(line, new JsonParser().parse(jr).getAsJsonObject());
                            }
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    BackportCore.LOGGER.error("Could not read Backport Core's built-in enchantments.", e);
                }
            }
            builtin = out;
        }
        return builtin;
    }

    // ---- registering new ones (startup)

    /** Pre-init: the registrar and the effect events. */
    public static void preInit() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Registrar());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new EnchantmentEvents());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Missing());
    }

    /** Registered on the mod event bus in pre-init; runs after every mod has registered its enchantments. */
    public static final class Registrar {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void register(RegistryEvent.Register<Enchantment> event) {
            ModernEnchantments.register(event);
        }
    }

    /**
     * Joining a server whose packs add enchantments this client lacks: Forge would refuse the connection. The server
     * names them before its first chunk ({@link #readNumbers}); one it does not name shows no line on items.
     */
    public static final class Missing {
        @SubscribeEvent
        public void missing(RegistryEvent.MissingMappings<Enchantment> event) {
            if (!net.minecraftforge.fml.common.FMLCommonHandler.instance().getEffectiveSide().isClient()) {
                return;
            }
            for (RegistryEvent.MissingMappings.Mapping<Enchantment> m : event.getAllMappings()) {
                BackportCore.LOGGER.info("The server has the enchantment {}, which this client lacks: its data packs name it.", m.key);
                m.ignore();
            }
        }
    }

    static void register(RegistryEvent.Register<Enchantment> event) {
        Map<String, Integer> seen = readSeen(seenFile());
        Set<String> registered = new HashSet<String>();
        if (enabled()) {
            for (ResourceLocation id : DataPacks.list(FOLDER, ".json").keySet()) {
                if (resolve(id.toString()) != null) {
                    continue;
                }
                Copy top = top(id, false);
                if (top == null) {
                    continue;
                }
                try {
                    EnchantmentDef def = new EnchantmentDef(id, top.json.getAsJsonObject(), top.format, top.source);
                    DataEnchantment e = new DataEnchantment(id, def);
                    event.getRegistry().register(e);
                    DATA.add(e);
                    registered.add(id.toString());
                    seen.put(id.toString(), def.maxLevel);
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Data pack enchantment {} ({}) cannot be read: {}", id, top.source, ex.toString());
                }
            }
        }
        // An id a world may still hold: keep its numeric id with a placeholder.
        for (Map.Entry<String, Integer> s : seen.entrySet()) {
            if (registered.contains(s.getKey()) || resolve(s.getKey()) != null) {
                continue;
            }
            ResourceLocation id = new ResourceLocation(s.getKey());
            DataEnchantment e = new DataEnchantment(id, null);
            e.placeholderLevel = Math.max(1, s.getValue());
            event.getRegistry().register(e);
            DATA.add(e);
        }
        writeSeen(seenFile(), seen);
        if (!DATA.isEmpty()) {
            int placeholders = 0;
            for (DataEnchantment e : DATA) {
                placeholders += e.isPlaceholder() ? 1 : 0;
            }
            BackportCore.LOGGER.info("Data pack enchantments: {} registered{}.", DATA.size() - placeholders,
                    placeholders == 0 ? "" : ", " + placeholders + " placeholders for enchantments whose pack is gone");
        }
    }

    private static File seenFile() {
        return new File(net.minecraftforge.fml.common.Loader.instance().getConfigDir(), SEEN_FILE);
    }

    // ---- one world's (since 1.9.0)

    /**
     * Server, before the world loads: registers the new enchantments of the world's packs, as today's game does when a
     * world opens, until it closes. {@code <world>/backportcore/data_enchantments.txt} keeps every one it ever had
     * registered (as a placeholder once its pack is gone), so its enchanted items keep their numbers. The values
     * follow in {@link #load}.
     */
    public static synchronized void worldOpened(File world) {
        File file = new File(world, SEEN_FILE);
        Map<String, Integer> seen = readSeen(file);
        Set<String> before = new HashSet<String>(seen.keySet());
        if (enabled()) {
            Set<ResourceLocation> ids = new LinkedHashSet<ResourceLocation>(DataPacks.list(FOLDER, ".json").keySet());
            ids.addAll(WorldFiles.list(FOLDER, ".json").keySet());
            for (ResourceLocation id : ids) {
                if (here(id.toString())) {
                    continue;
                }
                Copy top = top(id, true);
                if (top == null || !top.pack()) {
                    continue;
                }
                try {
                    seen.put(id.toString(), new EnchantmentDef(id, top.json.getAsJsonObject(), top.format, top.source).maxLevel);
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Data pack enchantment {} ({}) cannot be read: {}", id, top.source, ex.toString());
                }
            }
        }
        for (Map.Entry<String, Integer> s : seen.entrySet()) {
            if (!here(s.getKey())) {
                DataEnchantment e = made(s.getKey(), s.getValue());
                com.exiledradio.backportcore.datapack.WorldEntries.add(ForgeRegistries.ENCHANTMENTS, e);
                join(e);
            }
        }
        if (!seen.keySet().equals(before)) {
            writeSeen(file, seen);
        }
        if (!FOR_WORLD.isEmpty()) {
            BackportCore.LOGGER.info("Data pack enchantments: {} registered for this world.", FOR_WORLD.size());
        }
    }

    /** @return true for an enchantment of the game; one a closed world left in the registry is not */
    private static boolean here(String id) {
        Enchantment e = resolve(id);
        return e != null && (e != MADE.get(id) || DATA.contains(e));
    }

    private static DataEnchantment made(String id, int level) {
        DataEnchantment e = MADE.get(id);
        if (e == null) {
            e = new DataEnchantment(com.exiledradio.backportcore.util.ResourceIds.of(id), null);
            MADE.put(id, e);
        }
        e.placeholderLevel = Math.max(1, level);
        return e;
    }

    private static void join(DataEnchantment e) {
        if (FOR_WORLD.add(e)) {
            DATA.add(e);
        }
    }

    /** The world closed, or the client left the server. The caller loads the values again. */
    public static synchronized void worldClosed() {
        DATA.removeAll(FOR_WORLD);
        FOR_WORLD.clear();
    }

    /** @return the enchantments that are here for the open world (or the server this client is on) only */
    public static synchronized List<DataEnchantment> forWorld() {
        return new ArrayList<DataEnchantment>(FOR_WORLD);
    }

    /** Server: the numbers of every enchantment packs added, for clients (a client may lack the global packs too). */
    public static synchronized net.minecraft.nbt.NBTTagCompound writeNumbers() {
        net.minecraft.nbt.NBTTagCompound out = new net.minecraft.nbt.NBTTagCompound();
        for (DataEnchantment e : DATA) {
            out.setIntArray(String.valueOf(e.getRegistryName()), new int[] {Enchantment.getEnchantmentID(e), e.getMaxLevel()});
        }
        return out;
    }

    /** Client, before the server's first chunk: its packs' enchantments this client lacks, at its numbers. */
    public static synchronized void readNumbers(net.minecraft.nbt.NBTTagCompound tag) {
        for (String id : tag.getKeySet()) {
            int[] n = tag.getIntArray(id);
            if (n.length == 2 && resolve(id) == null) {
                DataEnchantment e = made(id, n[1]);
                com.exiledradio.backportcore.datapack.WorldEntries.addRemote(ForgeRegistries.ENCHANTMENTS, e, n[0]);
                joined = true;
                join(e);
            }
        }
    }

    /** Core's pre-init: clients get the server's packs' enchantment files, for names, levels, costs and tooltips. */
    public static void initSync() {
        com.exiledradio.backportcore.datapack.WorldPackSync.register("enchantments", new com.exiledradio.backportcore.datapack.WorldPackSync.Part() {
            @Override
            public net.minecraft.nbt.NBTTagCompound write() {
                return writeFiles();
            }

            @Override
            public void read(net.minecraft.nbt.NBTTagCompound tag) {
                readFiles(tag);
            }

            @Override
            public void clear() {
                if (remote != null || joined) {
                    remote = null;
                    joined = false;
                    worldClosed();
                    load(false);
                }
            }
        });
    }

    /** @return the server's packs' enchantment files as clients get them */
    public static net.minecraft.nbt.NBTTagCompound writeFiles() {
        net.minecraft.nbt.NBTTagCompound out = new net.minecraft.nbt.NBTTagCompound();
        if (!enabled()) {
            return out;
        }
        Set<ResourceLocation> ids = new LinkedHashSet<ResourceLocation>(DataPacks.list(FOLDER, ".json").keySet());
        ids.addAll(WorldFiles.list(FOLDER, ".json").keySet());
        for (ResourceLocation id : ids) {
            Copy top = top(id, true);
            if (top == null || !top.pack()) {
                continue;
            }
            net.minecraft.nbt.NBTTagCompound f = new net.minecraft.nbt.NBTTagCompound();
            f.setString("json", top.json.toString());
            if (top.format != null) {
                f.setInteger("major", top.format.major);
                f.setInteger("minor", top.format.minor);
            }
            out.setTag(id.toString(), f);
        }
        return out;
    }

    /** Client: the server's files in place of its own packs', until it leaves. */
    public static void readFiles(net.minecraft.nbt.NBTTagCompound tag) {
        Map<ResourceLocation, Copy> files = new LinkedHashMap<ResourceLocation, Copy>();
        for (String id : tag.getKeySet()) {
            net.minecraft.nbt.NBTTagCompound f = tag.getCompoundTag(id);
            try {
                files.put(com.exiledradio.backportcore.util.ResourceIds.of(id), new Copy(new JsonParser().parse(f.getString("json")).getAsJsonObject(),
                        f.hasKey("major") ? new PackFormat(f.getInteger("major"), f.getInteger("minor")) : null, "the server's " + id, true));
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Data pack enchantment {} from the server does not read here: {}", id, e.toString());
            }
        }
        remote = files;
        load(false);
    }

    private static Map<String, Integer> readSeen(File f) {
        Map<String, Integer> out = new TreeMap<String, Integer>();
        if (!f.isFile()) {
            return out;
        }
        try {
            for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\s+");
                try {
                    out.put(new ResourceLocation(parts[0]).toString(), parts.length > 1 ? Integer.parseInt(parts[1]) : 1);
                } catch (RuntimeException ignored) {
                    // a hand-edited line
                }
            }
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not read {}.", f, e);
        }
        return out;
    }

    private static void writeSeen(File f, Map<String, Integer> seen) {
        if (seen.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# Enchantments data packs have added, with their max level. Backport Core keeps each one registered\n");
        sb.append("# (a placeholder once its pack is gone), so worlds' enchanted items keep their numeric ids.\n");
        sb.append("# Delete a line only if no world has that enchantment.\n");
        for (Map.Entry<String, Integer> e : seen.entrySet()) {
            sb.append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
        try {
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not write {}.", f, e);
        }
    }

    // ---- the files

    /** One copy of an enchantment file. */
    static final class Copy {
        final JsonElement json;
        @Nullable
        final PackFormat format;
        final String source;
        final boolean world;

        Copy(JsonElement json, @Nullable PackFormat format, String source, boolean world) {
            this.json = json;
            this.format = format;
            this.source = source;
            this.world = world;
        }

        /** A data pack's copy (a global or world pack), not a mod jar's. */
        boolean pack() {
            return this.world || this.format != null;
        }
    }

    /** @return the topmost copy of an enchantment file: the world's packs, then the global packs, then mod jars */
    @Nullable
    static Copy top(ResourceLocation id, boolean withWorld) {
        Map<ResourceLocation, Copy> server = remote;
        if (server != null && server.containsKey(id)) {
            return server.get(id);
        }
        if (withWorld) {
            WorldFiles.Sourced w = WorldFiles.dataSourced(FOLDER, id, ".json");
            if (w != null) {
                JsonElement json = readFile(w.file);
                if (json != null && json.isJsonObject()) {
                    return new Copy(json, w.format, w.file.getPath(), true);
                }
            }
        }
        List<DataPacks.Sourced> copies = DataPacks.jsonAllSourced(path(id));
        for (int i = copies.size() - 1; i >= 0; i--) {
            DataPacks.Sourced c = copies.get(i);
            if (c.json.isJsonObject() && (server == null || c.format == null)) {
                return new Copy(c.json, c.format, path(id) + (c.format == null ? " (a mod jar)" : " (a data pack)"), false);
            }
        }
        return null;
    }

    /** @return the base copy a pack's file is compared with: Core's built-in file, else a mod jar's */
    @Nullable
    static JsonObject base(ResourceLocation id) {
        JsonObject b = builtin().get(id.toString());
        if (b != null) {
            return b;
        }
        List<DataPacks.Sourced> copies = DataPacks.jsonAllSourced(path(id));
        for (int i = copies.size() - 1; i >= 0; i--) {
            DataPacks.Sourced c = copies.get(i);
            if (c.format == null && c.json.isJsonObject()) {
                return c.json.getAsJsonObject();
            }
        }
        return null;
    }

    static String path(ResourceLocation id) {
        return "data/" + id.getNamespace() + "/" + FOLDER + "/" + id.getPath() + ".json";
    }

    @Nullable
    private static JsonElement readFile(File file) {
        try (Reader r = new InputStreamReader(com.exiledradio.backportcore.datapack.PackFolders.open(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read data pack file {}.", file, e);
            return null;
        }
    }

    // ---- loading values

    /**
     * Works out every enchantment's values again: at load complete (global packs), when a server starts (its world's
     * packs too), on {@code /reload}, and when it stops.
     *
     * @param withWorld read the running world's packs
     */
    public static synchronized void load(boolean withWorld) {
        State s = new State();
        if (enabled()) {
            try {
                build(s, withWorld);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Data pack enchantments could not be read; 1.12.2's values stay.", e);
                return;
            }
        }
        state = s;
        for (DataEnchantment d : DATA) {
            d.refresh();
        }
        EnchantmentEvents.reloaded();
        if (s.changed > 0 || !DATA.isEmpty() || !s.notes.isEmpty()) {
            BackportCore.LOGGER.info("Data pack enchantments: {} changed, {} added{}.", s.changed, DATA.size(),
                    s.notes.isEmpty() ? "" : ", " + s.notes.size() + " notes (/datapack report)");
            for (String n : s.notes) {
                BackportCore.LOGGER.debug("Data pack enchantments: {}", n);
            }
        }
    }

    private static void build(State s, boolean withWorld) {
        // Tags first: which enchantment tags a pack touches.
        for (String tag : Tags.ids(com.exiledradio.backportcore.tag.TagRegistry.ENCHANTMENT)) {
            if (touched(tag, new HashSet<String>())) {
                s.touchedTags.add(normalize(tag));
            }
        }
        Set<ResourceLocation> ids = new LinkedHashSet<ResourceLocation>();
        for (String b : builtin().keySet()) {
            ids.add(new ResourceLocation(b));
        }
        ids.addAll(DataPacks.list(FOLDER, ".json").keySet());
        if (withWorld) {
            ids.addAll(WorldFiles.list(FOLDER, ".json").keySet());
        }
        if (remote != null) {
            ids.addAll(remote.keySet());
        }
        for (ResourceLocation id : ids) {
            Enchantment e = resolve(id.toString());
            Copy top = top(id, withWorld);
            JsonObject base = base(id);
            if (e == null) {
                if (top != null && top.pack()) {
                    s.notes.add(id + ": not in this game yet; a new enchantment is registered as its world opens, so close and open the world");
                }
                continue;
            }
            if (e instanceof DataEnchantment) {
                if (top == null) {
                    continue;
                }
                EnchantmentDef def = new EnchantmentDef(id, top.json.getAsJsonObject(), top.format, top.source);
                s.defs.put(e, def);
                engine(s, e, def, def.effects.keySet());
                continue;
            }
            if (top == null || !top.pack()) {
                if (base != null) {
                    s.defs.put(e, new EnchantmentDef(id, base, null, "built-in"));
                }
                continue;
            }
            EnchantmentDef def;
            try {
                def = new EnchantmentDef(id, top.json.getAsJsonObject(), top.format, top.source);
            } catch (RuntimeException ex) {
                s.notes.add(id + ": cannot be read (" + ex + ")");
                continue;
            }
            s.defs.put(e, def);
            Change c = diff(s, e, def, base == null ? new JsonObject() : base, base == null);
            if (c.any()) {
                s.changes.put(e, c);
            }
        }
        // A code enchantment named in a touched exclusive set tag: its exclusive set is the tag's.
        for (Map.Entry<Enchantment, EnchantmentDef> d : s.defs.entrySet()) {
            String tag = d.getValue().exclusiveTag();
            if (tag != null && s.touchedTags.contains(normalize(tag)) && !(d.getKey() instanceof DataEnchantment)) {
                Change c = s.changes.get(d.getKey());
                if (c == null) {
                    c = new Change(d.getValue());
                    s.changes.put(d.getKey(), c);
                }
                c.exclusive = true;
            }
        }
        s.changed = s.changes.size();
    }

    /** The fields where a pack's file differs from the base. */
    private static Change diff(State s, Enchantment e, EnchantmentDef def, JsonObject base, boolean noBase) {
        JsonObject p = def.json;
        Change c = new Change(def);
        c.maxLevel = differs(p, base, "max_level", noBase);
        c.cost = differs(p, base, "min_cost", noBase) || differs(p, base, "max_cost", noBase);
        c.weight = differs(p, base, "weight", noBase);
        c.anvil = differs(p, base, "anvil_cost", noBase);
        c.supported = differs(p, base, "supported_items", noBase);
        c.primary = differs(p, base, "primary_items", noBase) || (c.supported && !p.has("primary_items"));
        c.exclusive = differs(p, base, "exclusive_set", noBase);
        c.slots = differs(p, base, "slots", noBase);
        if (c.anvil) {
            c.codeRarity = codeRarity(e);
        }
        if (differs(p, base, "description", noBase)) {
            s.notes.add(def.id + ": description - a code enchantment keeps its name");
        }
        JsonObject pe = EnchantmentDef.obj(p, "effects");
        JsonObject be = EnchantmentDef.obj(base, "effects");
        Set<String> changed = new LinkedHashSet<String>();
        Map<String, JsonElement> pn = normalizedKeys(pe);
        Map<String, JsonElement> bn = normalizedKeys(be);
        Set<String> keys = new LinkedHashSet<String>(pn.keySet());
        keys.addAll(bn.keySet());
        for (String k : keys) {
            if (!same(pn.get(k), bn.get(k))) {
                changed.add(k);
                if (bn.containsKey(k) && !"damage".equals(k) && !"damage_protection".equals(k)) {
                    s.notes.add(def.id + ": effect " + k + " - the enchantment's own code still does it; the pack's runs as well");
                }
            }
        }
        c.damage = changed.contains("damage");
        c.protection = changed.contains("damage_protection");
        engine(s, e, def, changed);
        return c;
    }

    /** Puts the components Core runs for an enchantment in the state, noting those it cannot run. */
    private static void engine(State s, Enchantment e, EnchantmentDef def, Set<String> components) {
        Map<String, JsonElement> run = new LinkedHashMap<String, JsonElement>();
        for (String k : components) {
            JsonElement fx = def.effects.get(k);
            if (fx == null) {
                continue;
            }
            if (SUPPORTED.contains(k)) {
                run.put(k, fx);
                s.components.add(k);
            } else {
                s.notes.add(def.id + ": effect " + k + " - not on 1.12.2 yet");
            }
        }
        if (!run.isEmpty()) {
            s.engine.put(e, run);
        }
    }

    private static Map<String, JsonElement> normalizedKeys(JsonObject o) {
        Map<String, JsonElement> out = new LinkedHashMap<String, JsonElement>();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            out.put(com.exiledradio.backportcore.loot.ModernLoot.name(e.getKey()), e.getValue());
        }
        return out;
    }

    private static boolean differs(JsonObject pack, JsonObject base, String key, boolean noBase) {
        if (noBase) {
            return pack.has(key);
        }
        return !same(pack.get(key), base.get(key));
    }

    /** JSON equality with {@code minecraft:} left out of names and numbers compared by value. */
    static boolean same(@Nullable JsonElement a, @Nullable JsonElement b) {
        if (a == null || a.isJsonNull()) {
            return b == null || b.isJsonNull();
        }
        if (b == null || b.isJsonNull()) {
            return false;
        }
        if (a.isJsonPrimitive() && b.isJsonPrimitive()) {
            JsonPrimitive x = a.getAsJsonPrimitive();
            JsonPrimitive y = b.getAsJsonPrimitive();
            if (x.isNumber() && y.isNumber()) {
                return x.getAsDouble() == y.getAsDouble();
            }
            if (x.isString() && y.isString()) {
                return normalize(x.getAsString()).equals(normalize(y.getAsString()));
            }
            return x.equals(y);
        }
        if (a.isJsonArray() && b.isJsonArray()) {
            if (a.getAsJsonArray().size() != b.getAsJsonArray().size()) {
                return false;
            }
            for (int i = 0; i < a.getAsJsonArray().size(); i++) {
                if (!same(a.getAsJsonArray().get(i), b.getAsJsonArray().get(i))) {
                    return false;
                }
            }
            return true;
        }
        if (a.isJsonObject() && b.isJsonObject()) {
            Map<String, JsonElement> x = normalizedKeys(a.getAsJsonObject());
            Map<String, JsonElement> y = normalizedKeys(b.getAsJsonObject());
            if (!x.keySet().equals(y.keySet())) {
                return false;
            }
            for (Map.Entry<String, JsonElement> e : x.entrySet()) {
                if (!same(e.getValue(), y.get(e.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    /** {@code minecraft:x} and {@code x} as one; {@code #minecraft:x} as {@code #x}. */
    static String normalize(String s) {
        if (s.startsWith("#minecraft:")) {
            return "#" + s.substring("#minecraft:".length());
        }
        return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
    }

    /** @return true if a data pack (not a mod jar) has a copy of this enchantment tag or of a tag it includes */
    private static boolean touched(String tag, Set<String> visiting) {
        String id = tag.indexOf(':') < 0 ? "minecraft:" + tag : tag;
        if (!visiting.add(id)) {
            return false;
        }
        int colon = id.indexOf(':');
        String path = "data/" + id.substring(0, colon) + "/tags/" + FOLDER + "/" + id.substring(colon + 1) + ".json";
        for (DataPacks.Sourced c : DataPacks.jsonAllSourced(path)) {
            if (c.format != null) {
                return true;
            }
            if (c.json.isJsonObject() && c.json.getAsJsonObject().has("values") && c.json.getAsJsonObject().get("values").isJsonArray()) {
                for (JsonElement v : c.json.getAsJsonObject().getAsJsonArray("values")) {
                    String ref = v.isJsonObject() ? (v.getAsJsonObject().has("id") ? v.getAsJsonObject().get("id").getAsString() : "")
                            : v.getAsString();
                    if (ref.startsWith("#") && touched(ref.substring(1), visiting)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---- 1.12.2 fields

    @Nullable
    private static Field rarityField;

    @Nullable
    static Enchantment.Rarity codeRarity(Enchantment e) {
        try {
            if (rarityField == null) {
                rarityField = ObfuscationReflectionHelper.findField(Enchantment.class, "field_77333_a");
            }
            return (Enchantment.Rarity) rarityField.get(e);
        } catch (Exception ex) {
            return null;
        }
    }

    /** For self-tests: the state's touched tags. */
    static Set<String> touchedTags() {
        return Collections.unmodifiableSet(state.touchedTags);
    }

    /** For the dumps and report: every changed enchantment's id and what changed. */
    public static Map<String, String> describeChanges() {
        Map<String, String> out = new TreeMap<String, String>();
        for (Map.Entry<Enchantment, Change> e : state.changes.entrySet()) {
            Change c = e.getValue();
            List<String> f = new ArrayList<String>();
            if (c.maxLevel) f.add("max_level");
            if (c.cost) f.add("cost");
            if (c.weight) f.add("weight");
            if (c.anvil) f.add("anvil_cost");
            if (c.supported) f.add("supported_items");
            if (c.primary) f.add("primary_items");
            if (c.exclusive) f.add("exclusive_set");
            if (c.slots) f.add("slots");
            if (c.damage) f.add("damage");
            if (c.protection) f.add("damage_protection");
            out.put(String.valueOf(e.getKey().getRegistryName()), String.join(", ", f));
        }
        return out;
    }
}
