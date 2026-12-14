package com.exiledradio.backportcore.selftest.details;

import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.TemplatePlacement;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Every detail today's blocks, block entities and entities carry, and what is left of each once a structure, a command
 * or loot puts it in this game: the block state properties of {@code details/states.tsv} through {@link ModernPalette},
 * and the saved fields of {@code details/fields.tsv}, two values each, placed by a structure file and by
 * {@code /setblock} or {@code /summon} and read back as {@code /data get} shows them. Both lists come from today's
 * server jar ({@code tools/details/generate.py}). Only blocks and mobs something here has are checked.
 *
 * <p>A loss is listed in {@code details/accepted.tsv} with the reason no mod can keep it, or the check fails; a line
 * there that nothing loses any more is reported too. {@code -PselftestOnly=details} runs it for Core alone;
 * {@code gradlew detailsCheckJar reobfDetailsCheckJar -Pselftest=all} builds it for a server with the whole family,
 * where {@code -Dbackportcore.details=true} runs it. Both write {@code details-report.tsv}.
 */
@Mod(modid = "backportcore_details", name = "Backport Core details check", version = "1", dependencies = "after:*", acceptableRemoteVersions = "*")
public final class DetailsCheck {

    private static final String RESOURCES = "/assets/backportcore_selftest/details/";
    private static final ResourceLocation TEMPLATE = new ResourceLocation("bcst", "details");
    private static final BlockPos SPOT = new BlockPos(8, 200, 8);
    /** More states than this, and properties are tried with the others at their defaults and one changed. */
    private static final int ALL_COMBINATIONS = 128;

    /** kind, id, detail (property or field), how, what was lost */
    static final class Loss {
        final String kind;
        final String id;
        final String detail;
        final String how;
        final String what;

        Loss(String kind, String id, String detail, String how, String what) {
            this.kind = kind;
            this.id = id;
            this.detail = detail;
            this.how = how;
            this.what = what;
        }

        @Override
        public String toString() {
            return kind + '\t' + id + '\t' + detail + '\t' + how + '\t' + what;
        }
    }

    private boolean armed;

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        if (Boolean.getBoolean("backportcore.details")) {
            this.armed = true;
            MinecraftForge.EVENT_BUS.register(this);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (!this.armed || event.phase != TickEvent.Phase.END) {
            return;
        }
        this.armed = false;
        try {
            List<String> problems = run(DimensionManager.getWorld(0));
            for (String p : problems) {
                System.out.println("DETAILS FAIL " + p);
            }
            System.out.println("DETAILS done, " + problems.size() + " problems");
        } catch (Throwable t) {
            t.printStackTrace();
            System.out.println("DETAILS done, crashed: " + t);
        }
        FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
    }

    private static final List<String> MISSING = new ArrayList<String>();

    /** @return what is lost and not accounted for, and accepted lines nothing needs */
    public static List<String> run(WorldServer world) throws Exception {
        MISSING.clear();
        List<Loss> losses = new ArrayList<Loss>();
        Map<String, Integer> counts = new TreeMap<String, Integer>();
        boolean restoring = world.restoringBlockSnapshots;
        world.restoringBlockSnapshots = true;
        try {
            states(world, losses, counts);
            fields(world, losses, counts);
        } finally {
            world.restoringBlockSnapshots = restoring;
            clear(world);
        }

        String setup = Loader.isModLoaded("gamedropsbackport") && Loader.isModLoaded("updateaquaticbackport") ? "family" : "core";
        List<String[]> accepted = new ArrayList<String[]>();
        for (String[] a : table("accepted.tsv")) {
            if ("any".equals(a[0]) || setup.equals(a[0])) {
                accepted.add(a);
            }
        }
        Set<String[]> used = Collections.newSetFromMap(new java.util.IdentityHashMap<String[], Boolean>());
        List<String> problems = new ArrayList<String>();
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Paths.get("details-report.tsv"), StandardCharsets.UTF_8))) {
            out.println("# " + setup + " " + counts);
            for (Loss l : losses) {
                String reason = null;
                for (String[] a : accepted) {
                    if (l.kind.equals(a[1]) && glob(a[2], l.id) && glob(a[3], l.detail) && glob(a[4], l.how)) {
                        reason = a[5];
                        used.add(a);
                        break;
                    }
                }
                out.println((reason == null ? "OPEN" : "accepted") + '\t' + l + (reason == null ? "" : '\t' + reason));
                if (reason == null) {
                    problems.add(l.toString().replace('\t', ' '));
                }
            }
            for (String m : MISSING) {
                out.println("MISSING\t" + m); // not in this setup: nothing to lose
            }
            for (String[] a : accepted) {
                if ("family".equals(setup) && !used.contains(a)) {
                    out.println("UNUSED\t" + String.join("\t", a));
                }
            }
        }
        return problems;
    }

    private static boolean glob(String globs, String text) {
        for (String g : globs.split(",")) {
            if (Pattern.matches(g.trim().replace(".", "\\.").replace("*", ".*"), text)) {
                return true;
            }
        }
        return false;
    }

    private static List<String[]> table(String name) throws Exception {
        List<String[]> out = new ArrayList<String[]>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(DetailsCheck.class.getResourceAsStream(RESOURCES + name), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty() && line.charAt(0) != '#') {
                    out.add(line.split("\t", -1));
                }
            }
        }
        return out;
    }

    private static void count(Map<String, Integer> counts, String key) {
        Integer n = counts.get(key);
        counts.put(key, n == null ? 1 : n + 1);
    }

    // ---- block states

    private static void states(WorldServer world, List<Loss> losses, Map<String, Integer> counts) throws Exception {
        for (String[] row : table("states.tsv")) {
            String block = row[0];
            Map<String, String> defaults = new LinkedHashMap<String, String>();
            if (!"-".equals(row[1])) {
                for (String e : row[1].split(",")) {
                    defaults.put(e.substring(0, e.indexOf('=')), e.substring(e.indexOf('=') + 1));
                }
            }
            ModernPalette.Resolved base = ModernPalette.resolve(block, defaults, Integer.MAX_VALUE);
            if (base.state == null) {
                count(counts, "blocks missing");
                MISSING.add("block\t" + block);
                continue;
            }
            if (base.via != null && base.via.startsWith("stand-in")) {
                count(counts, "blocks with a stand-in");
                MISSING.add("block\t" + block + "\t" + base.via);
                continue;
            }
            count(counts, "blocks");
            if ("-".equals(row[2])) {
                continue;
            }
            Map<String, String[]> props = new LinkedHashMap<String, String[]>();
            long all = 1;
            for (String e : row[2].split(";")) {
                String[] values = e.substring(e.indexOf('=') + 1).split("\\|");
                props.put(e.substring(0, e.indexOf('=')), values);
                all *= values.length;
            }
            List<Map<String, String>> contexts = all <= ALL_COMBINATIONS ? combinations(props) : around(defaults, props);
            for (Map.Entry<String, String[]> p : props.entrySet()) {
                count(counts, "properties");
                property(world, block, p.getKey(), p.getValue(), contexts, losses);
            }
        }
    }

    private static List<Map<String, String>> combinations(Map<String, String[]> props) {
        List<Map<String, String>> out = new ArrayList<Map<String, String>>();
        out.add(new LinkedHashMap<String, String>());
        for (Map.Entry<String, String[]> p : props.entrySet()) {
            List<Map<String, String>> next = new ArrayList<Map<String, String>>();
            for (Map<String, String> m : out) {
                for (String v : p.getValue()) {
                    Map<String, String> n = new LinkedHashMap<String, String>(m);
                    n.put(p.getKey(), v);
                    next.add(n);
                }
            }
            out = next;
        }
        return out;
    }

    private static List<Map<String, String>> around(Map<String, String> defaults, Map<String, String[]> props) {
        Set<Map<String, String>> out = new LinkedHashSet<Map<String, String>>();
        out.add(defaults);
        for (Map.Entry<String, String[]> p : props.entrySet()) {
            for (String v : p.getValue()) {
                Map<String, String> n = new LinkedHashMap<String, String>(defaults);
                n.put(p.getKey(), v);
                out.add(n);
            }
        }
        return new ArrayList<Map<String, String>>(out);
    }

    private static void property(WorldServer world, String block, String prop, String[] values, List<Map<String, String>> contexts, List<Loss> losses) {
        Set<String> alwaysSame = null;
        Set<String> sometimesSame = new TreeSet<String>();
        Set<String> wrong = new TreeSet<String>();
        boolean derived = true;
        Set<Map<String, String>> seen = new HashSet<Map<String, String>>();
        for (Map<String, String> context : contexts) {
            Map<String, String> rest = new LinkedHashMap<String, String>(context);
            rest.remove(prop);
            if (!seen.add(rest)) {
                continue;
            }
            Map<String, List<String>> groups = new LinkedHashMap<String, List<String>>();
            Set<String> full = new HashSet<String>();
            for (String v : values) {
                Map<String, String> p = new LinkedHashMap<String, String>(rest);
                p.put(prop, v);
                ModernPalette.Resolved r = ModernPalette.resolve(block, p, Integer.MAX_VALUE);
                String kept;
                if (r.state == null) {
                    kept = "nothing";
                    full.add(kept);
                } else {
                    Block b = r.state.getBlock();
                    IBlockState saved = b.getStateFromMeta(b.getMetaFromState(r.state));
                    boolean water = r.water && (Waterlogging.canHoldWater(r.state, world, SPOT) || r.state.getMaterial() == net.minecraft.block.material.Material.WATER);
                    kept = b.getRegistryName() + "/" + b.getMetaFromState(r.state) + "/" + r.tile + "/" + water;
                    if (b instanceof net.minecraft.block.BlockChest) {
                        // Which half a chest is goes into its tile entity as it is placed.
                        world.setBlockToAir(SPOT);
                        world.setBlockState(SPOT, r.state, 2);
                        com.exiledradio.backportcore.structure.ModernTemplate.pairChest(world, SPOT, block, p,
                                net.minecraft.util.Mirror.NONE, net.minecraft.util.Rotation.NONE);
                        net.minecraft.tileentity.TileEntity te = world.getTileEntity(SPOT);
                        kept += te == null ? "" : "/" + te.getTileData();
                        world.setBlockToAir(SPOT);
                    }
                    full.add(r.state + "/" + r.tile + "/" + water);
                    String now = value(saved, prop);
                    String meant = value(r.state, prop);
                    // Only where this game has the property and can hold the value: not a name that means something else.
                    if (!"waterlogged".equals(prop) && now != null && meant != null && now.equals(meant) && !now.equals(v) && has(saved, prop, v)) {
                        wrong.add(v + " is " + now);
                    }
                }
                List<String> g = groups.get(kept);
                if (g == null) {
                    g = new ArrayList<String>();
                    groups.put(kept, g);
                }
                g.add(v);
            }
            derived &= full.size() == values.length;
            Set<String> same = new TreeSet<String>();
            for (List<String> g : groups.values()) {
                for (int i = 0; i < g.size(); i++) {
                    for (int j = i + 1; j < g.size(); j++) {
                        same.add(g.get(i) + "=" + g.get(j));
                    }
                }
            }
            sometimesSame.addAll(same);
            if (alwaysSame == null) {
                alwaysSame = same;
            } else {
                alwaysSame.retainAll(same);
            }
        }
        if (alwaysSame != null && !alwaysSame.isEmpty()) {
            losses.add(new Loss("state", block, prop, derived ? "worked out" : "lost", String.join(" ", alwaysSame)));
        } else if (!sometimesSame.isEmpty()) {
            losses.add(new Loss("state", block, prop, "sometimes", String.join(" ", sometimesSame)));
        }
        if (!wrong.isEmpty()) {
            losses.add(new Loss("state", block, prop, "wrong", String.join(", ", wrong)));
        }
    }

    private static String value(IBlockState state, String name) {
        for (IProperty<?> p : state.getPropertyKeys()) {
            if (p.getName().equals(name)) {
                return name(p, state);
            }
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String name(IProperty p, IBlockState state) {
        return p.getName(state.getValue(p));
    }

    private static boolean has(IBlockState state, String name, String value) {
        for (IProperty<?> p : state.getPropertyKeys()) {
            if (p.getName().equals(name)) {
                return p.parseValue(value).isPresent();
            }
        }
        return false;
    }

    // ---- fields

    private static void fields(WorldServer world, List<Loss> losses, Map<String, Integer> counts) throws Exception {
        Map<String, List<String[]>> types = new LinkedHashMap<String, List<String[]>>();
        for (String[] row : table("fields.tsv")) {
            String key = row[0] + " " + row[1] + " " + row[2];
            List<String[]> list = types.get(key);
            if (list == null) {
                list = new ArrayList<String[]>();
                types.put(key, list);
            }
            list.add(row);
        }
        for (List<String[]> rows : types.values()) {
            String[] first = rows.get(0);
            boolean entity = "entity".equals(first[0]);
            String id = entity ? first[1] : first[1] + "@" + first[2].substring(first[2].indexOf(':') + 1);
            for (String how : new String[] {"structure", "command"}) {
                Holder holder = entity ? new EntityHolder(world, first[1], how) : new BlockHolder(world, first[1], first[2], how);
                NBTTagCompound one;
                try {
                    one = holder.put(new NBTTagCompound());
                } catch (Throwable t) {
                    losses.add(new Loss(first[0], id, "-", how + " error", t + " at " + t.getStackTrace()[0]));
                    continue;
                }
                if (one == null) {
                    count(counts, first[0] + " types missing (" + how + ")");
                    MISSING.add(first[0] + "\t" + id + "\t" + how);
                    continue;
                }
                count(counts, first[0] + " types (" + how + ")");
                // What differs between two of the same is chance, not a kept field.
                Set<String> noise = new HashSet<String>();
                for (int i = 0; i < 4; i++) {
                    noise.addAll(different(one, holder.put(new NBTTagCompound())));
                }
                for (String[] row : rows) {
                    count(counts, "fields (" + how + ")");
                    String problem;
                    try {
                        problem = field(holder, row[3], Snbt.value(row[5]), Snbt.value(row[6]), Snbt.compound("-".equals(row[7]) ? "{}" : "{" + row[7] + "}"), noise);
                    } catch (Throwable t) {
                        problem = "error\t" + t;
                    }
                    if (problem != null) {
                        String[] p = problem.split("\t", 2);
                        losses.add(new Loss(first[0], id, row[3], how + " " + p[0], p.length > 1 ? p[1] : ""));
                    }
                }
            }
        }
    }

    /** @return null when both values are kept and shown; "lost", "stored" (only for {@code /data}), or "shown" with how the view differs */
    private static String field(Holder holder, String field, NBTBase a, NBTBase b, NBTTagCompound with, Set<String> noise) throws Exception {
        if ("block_pos".equals(field)) {
            a = b = new NBTTagIntArray(new int[] {SPOT.getX(), SPOT.getY(), SPOT.getZ()}); // a structure puts it where it is
        }
        NBTTagCompound tagA = with.copy();
        tagA.setTag(field, a.copy());
        NBTTagCompound tagB = with.copy();
        tagB.setTag(field, b.copy());
        NBTTagCompound rawA = holder.put(tagA);
        NBTBase viewA = rawA == null ? null : holder.view(field);
        NBTTagCompound rawB = holder.put(tagB);
        NBTBase viewB = rawB == null ? null : holder.view(field);
        if (rawA == null || rawB == null) {
            return "refused\t" + (rawA == null ? a : b);
        }
        String shown = null;
        if (!contains(a, viewA, field)) {
            shown = text(a) + " shows " + text(viewA);
        } else if (!contains(b, viewB, field)) {
            shown = text(b) + " shows " + text(viewB);
        }
        if (shown == null) {
            // Put by for /data to read, with nothing here that acts on it.
            return rawA.getCompoundTag("ForgeData").getCompoundTag("backportcore:kept").hasKey(field) ? "stored\t" + text(a) : null;
        }
        Set<String> changed = different(rawA, rawB);
        changed.removeAll(noise);
        return (changed.isEmpty() ? "lost\t" : "shown\t") + shown + (changed.isEmpty() ? "" : " (kept in " + changed + ")");
    }

    private static String text(NBTBase t) {
        String s = t == null ? "nothing" : t.toString();
        return (s.length() > 220 ? s.substring(0, 220) + "..." : s).replace('\t', ' ').replace('\n', ' ');
    }

    private static Set<String> different(NBTTagCompound a, NBTTagCompound b) {
        Set<String> out = new TreeSet<String>();
        if (a == null || b == null) {
            return out;
        }
        different("", a, b, out);
        return out;
    }

    private static void different(String path, NBTTagCompound a, NBTTagCompound b, Set<String> out) {
        Set<String> keys = new TreeSet<String>(a.getKeySet());
        keys.addAll(b.getKeySet());
        for (String k : keys) {
            NBTBase x = a.getTag(k);
            NBTBase y = b.getTag(k);
            if (x instanceof NBTTagCompound && y instanceof NBTTagCompound) {
                different(path + k + ".", (NBTTagCompound) x, (NBTTagCompound) y, out);
            } else if (x == null || !x.equals(y)) {
                out.add(path + k);
            }
        }
    }

    /** Today's {@code NbtUtils.compareNbt(pattern, tag, true)}, numbers by value and text in any of its forms. */
    private static boolean contains(NBTBase want, NBTBase have, String key) {
        if (want instanceof NBTPrimitive && have == null && ((NBTPrimitive) want).getDouble() == 0.0D && want.getId() == 1) {
            return true; // a flag that is off need not be written down
        }
        if (want instanceof NBTPrimitive) {
            return have instanceof NBTPrimitive && Math.abs(((NBTPrimitive) want).getDouble() - ((NBTPrimitive) have).getDouble()) < 1.0E-4D;
        }
        if (!(want instanceof NBTTagCompound) && have instanceof NBTTagCompound && ((NBTTagCompound) have).hasKey("raw")) {
            return Texts.plain(want).equals(Texts.plain(((NBTTagCompound) have).getTag("raw"))); // a book's text, filtered or not
        }
        if (isText(key) && want != null && have != null) {
            return Texts.plain(want).equals(Texts.plain(have));
        }
        if (want instanceof NBTTagString) {
            if (!(have instanceof NBTTagString)) {
                return false;
            }
            String w = ((NBTTagString) want).getString();
            String h = ((NBTTagString) have).getString();
            return w.equals(h) || ("minecraft:" + w).equals(h);
        }
        if (want instanceof NBTTagCompound) {
            if (!(have instanceof NBTTagCompound)) {
                return false;
            }
            for (String k : ((NBTTagCompound) want).getKeySet()) {
                if (!contains(((NBTTagCompound) want).getTag(k), ((NBTTagCompound) have).getTag(k), k)) {
                    return false;
                }
            }
            return true;
        }
        List<NBTBase> w = elements(want);
        List<NBTBase> h = elements(have);
        if (w == null || h == null) {
            return want == have;
        }
        if (w.isEmpty()) {
            return h.isEmpty();
        }
        for (NBTBase x : w) {
            boolean found = false;
            for (NBTBase y : h) {
                found |= contains(x, y, "messages".equals(key) || "pages".equals(key) ? "text" : "");
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static boolean isText(String key) {
        return Arrays.asList("CustomName", "custom_name", "minecraft:custom_name", "text", "description", "LastOutput").contains(key);
    }

    private static List<NBTBase> elements(NBTBase t) {
        List<NBTBase> out = new ArrayList<NBTBase>();
        if (t instanceof NBTTagList) {
            for (int i = 0; i < ((NBTTagList) t).tagCount(); i++) {
                out.add(((NBTTagList) t).get(i));
            }
        } else if (t instanceof NBTTagIntArray) {
            for (int i : ((NBTTagIntArray) t).getIntArray()) {
                out.add(new net.minecraft.nbt.NBTTagInt(i));
            }
        } else if (t instanceof NBTTagByteArray) {
            for (byte i : ((NBTTagByteArray) t).getByteArray()) {
                out.add(new net.minecraft.nbt.NBTTagByte(i));
            }
        } else if (t == null || t instanceof NBTTagLongArray) {
            return null;
        } else {
            return null;
        }
        return out;
    }

    // ---- what holds the fields

    private interface Holder {
        /** @return this game's own NBT of the thing made with that data, or null when nothing was made */
        NBTTagCompound put(NBTTagCompound modern) throws Exception;

        /** @return what {@code /data get} shows of the last one */
        NBTBase view(String field);
    }

    private static void clear(WorldServer world) {
        for (Entity e : new ArrayList<Entity>(world.loadedEntityList)) {
            if (!(e instanceof net.minecraft.entity.player.EntityPlayer)) {
                world.removeEntityDangerously(e);
            }
        }
        if (world.getTileEntity(SPOT) != null) {
            world.setBlockState(SPOT, Blocks.BARRIER.getDefaultState(), 4);
        }
        world.setBlockState(SPOT, Blocks.AIR.getDefaultState(), 4);
    }

    private static NBTTagCompound template(String block, NBTTagCompound blockNbt, NBTTagCompound entityNbt) throws Exception {
        NBTTagCompound t = Snbt.compound("{DataVersion:" + DATA_VERSION + ",size:[1,1,1],palette:[],blocks:[],entities:[]}");
        if (block != null) {
            Map<String, String> none = Collections.emptyMap();
            NBTTagCompound p = new NBTTagCompound();
            p.setString("Name", block);
            NBTTagList palette = new NBTTagList();
            palette.appendTag(p);
            t.setTag("palette", palette);
            NBTTagCompound b = Snbt.compound("{pos:[0,0,0],state:0}");
            b.setTag("nbt", blockNbt);
            NBTTagList blocks = new NBTTagList();
            blocks.appendTag(b);
            t.setTag("blocks", blocks);
        }
        if (entityNbt != null) {
            NBTTagCompound e = Snbt.compound("{pos:[0.5d,0.0d,0.5d],blockPos:[0,0,0]}");
            e.setTag("nbt", entityNbt);
            NBTTagList entities = new NBTTagList();
            entities.appendTag(e);
            t.setTag("entities", entities);
        }
        return t;
    }

    /** 26.4's. */
    private static final int DATA_VERSION = 5136;

    private static final class EntityHolder implements Holder {
        private final WorldServer world;
        private final String id;
        private final String how;
        private Entity last;

        EntityHolder(WorldServer world, String id, String how) {
            this.world = world;
            this.id = id;
            this.how = how;
        }

        @Override
        public NBTTagCompound put(NBTTagCompound modern) throws Exception {
            clear(this.world);
            this.last = null;
            boolean hangs = this.id.endsWith("painting") || this.id.endsWith("item_frame") || this.id.endsWith("cushion");
            if (hangs) {
                this.world.setBlockState(SPOT.north(), Blocks.STONE.getDefaultState(), 4);
                this.world.setBlockState(SPOT.down(), Blocks.STONE.getDefaultState(), 4);
            }
            Set<Entity> before = Collections.newSetFromMap(new java.util.IdentityHashMap<Entity, Boolean>());
            before.addAll(this.world.loadedEntityList);
            NBTTagCompound nbt = modern.copy();
            if (this.id.equals("minecraft:item") && !nbt.hasKey("Item")) {
                nbt.setTag("Item", Snbt.compound("{id:\"minecraft:bread\",count:2}")); // gone at once without one, as in today's game
            }
            if (hangs && !nbt.hasKey("facing") && !nbt.hasKey("Facing")) {
                nbt.setByte(this.id.endsWith("painting") ? "facing" : "Facing", (byte) (this.id.endsWith("painting") ? 0 : 3));
            }
            this.world.restoringBlockSnapshots = false; // Forge spawns no item while it is set
            if ("structure".equals(this.how)) {
                nbt.setString("id", this.id);
                ModernTemplate.read(TEMPLATE, template(null, null, nbt)).place(this.world, SPOT, TemplatePlacement.of(Rotation.NONE, Mirror.NONE).entities(true));
            } else {
                try {
                    Engine.get().runOrThrow(Source.server(this.world.getMinecraftServer()).withSilent(),
                            "summon " + this.id + " 8.5 200.0 8.5" + (nbt.isEmpty() ? "" : " " + Snbt.write(nbt)));
                } catch (com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException e) {
                    MISSING.add("entity\t" + this.id + "\tcommand\t" + e.getMessage());
                    return null;
                }
            }
            this.world.restoringBlockSnapshots = true;
            for (Entity e : this.world.loadedEntityList) {
                if (!before.contains(e) && !(e.isRiding())) {
                    this.last = e;
                    break;
                }
            }
            return this.last == null ? null : this.last.writeToNBT(new NBTTagCompound());
        }

        @Override
        public NBTBase view(String field) {
            return EntityNbt.read(this.last).getTag(field);
        }
    }

    /** What {@code /data get block} shows, also of a Core from before {@code BlockNbt}, for a list to compare with. */
    private static NBTTagCompound blockView(TileEntity te) {
        try {
            return (NBTTagCompound) Class.forName("com.exiledradio.backportcore.structure.BlockNbt").getMethod("view", TileEntity.class).invoke(null, te);
        } catch (ClassNotFoundException before) {
            return EntityNbt.blockToModern(te.writeToNBT(new NBTTagCompound()));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e.getCause() == null ? e : e.getCause());
        }
    }

    private static final class BlockHolder implements Holder {
        private final WorldServer world;
        private final String type;
        private final String block;
        private final String how;
        private TileEntity last;

        BlockHolder(WorldServer world, String type, String block, String how) {
            this.world = world;
            this.type = type;
            this.block = block;
            this.how = how;
        }

        @Override
        public NBTTagCompound put(NBTTagCompound modern) throws Exception {
            clear(this.world);
            this.last = null;
            NBTTagCompound nbt = modern.copy();
            if ("structure".equals(this.how)) {
                nbt.setString("id", this.type);
                ModernPalette.Resolved r = ModernPalette.resolve(this.block);
                if (r.state == null || r.via != null && r.via.startsWith("stand-in")) {
                    return null;
                }
                ModernTemplate.read(TEMPLATE, template(this.block, nbt, null)).place(this.world, SPOT,
                        TemplatePlacement.of(Rotation.NONE, Mirror.NONE).keepJigsaws(true));
            } else {
                try {
                    Engine.get().runOrThrow(Source.server(this.world.getMinecraftServer()).withSilent(),
                            "setblock 8 200 8 " + this.block + (nbt.isEmpty() ? "" : Snbt.write(nbt)));
                } catch (com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException e) {
                    return null;
                }
            }
            this.last = this.world.getTileEntity(SPOT);
            return this.last == null ? null : this.last.writeToNBT(new NBTTagCompound());
        }

        @Override
        public NBTBase view(String field) {
            return blockView(this.last).getTag(field);
        }
    }
}
