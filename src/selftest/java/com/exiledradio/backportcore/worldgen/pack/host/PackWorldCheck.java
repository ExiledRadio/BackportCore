package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.world.Pipeline;
import com.exiledradio.backportcore.worldgen.pack.world.Proto;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** For the self-test: a generator's chunks against the engine's own. */
public final class PackWorldCheck {
    private PackWorldCheck() {
    }

    /** A new chunk's snow on ice goes one by one, never a whole field in one call. @return what is wrong, or null */
    public static String snow(net.minecraft.world.WorldServer world) {
        net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(4000, 200, 4000);
        for (net.minecraft.util.math.BlockPos p : net.minecraft.util.math.BlockPos.getAllInBox(at, at.add(4, 0, 4))) {
            world.setBlockState(p, net.minecraft.init.Blocks.ICE.getDefaultState(), 2);
            world.setBlockState(p.up(), net.minecraft.init.Blocks.SNOW_LAYER.getDefaultState(), 2);
        }
        Later.over(world, at.add(2, 1, 2));
        int left = 0;
        for (net.minecraft.util.math.BlockPos p : net.minecraft.util.math.BlockPos.getAllInBox(at, at.add(4, 0, 4))) {
            left += world.getBlockState(p.up()).getBlock() == net.minecraft.init.Blocks.SNOW_LAYER ? 1 : 0;
        }
        boolean gone = world.isAirBlock(at.add(2, 1, 2));
        for (net.minecraft.util.math.BlockPos p : net.minecraft.util.math.BlockPos.getAllInBox(at, at.add(4, 1, 4))) {
            world.setBlockState(p, net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
        }
        return gone && left == 24 ? null : left + " of 24 left, its own gone: " + gone;
    }

    /**
     * Where a pack's mobs of today's water kinds go without a backport that has them: only where they count toward the cap.
     *
     * @return what is wrong, or null
     */
    public static String waterKinds() {
        for (String kind : new String[] {"water_ambient", "minecraft:underground_water_creature", "axolotls"}) {
            Object squid = WorldBiome.type(kind, net.minecraft.entity.passive.EntitySquid.class);
            Object pig = WorldBiome.type(kind, net.minecraft.entity.passive.EntityPig.class);
            if (squid != net.minecraft.entity.EnumCreatureType.WATER_CREATURE || pig != null) {
                return kind + ": squid " + squid + ", pig " + pig;
            }
        }
        return WorldBiome.type("minecraft:creature", net.minecraft.entity.passive.EntityPig.class) == net.minecraft.entity.EnumCreatureType.CREATURE
                && WorldBiome.type("misc", net.minecraft.entity.passive.EntityPig.class) == null ? null : "the kinds 1.12.2 has";
    }

    /** For {@link #otherMobs}: another mod's sea animal. */
    public static final class Eel extends net.minecraft.entity.passive.EntitySquid {
        public Eel(World world) {
            super(world);
        }
    }

    /** Another mod's mobs in the biomes the packs make: the sea's in every ocean, none on land, none twice. */
    public static String otherMobs() {
        net.minecraft.util.ResourceLocation name = new net.minecraft.util.ResourceLocation("sea_test", "eel");
        if (net.minecraftforge.fml.common.registry.EntityRegistry.getEntry(Eel.class) == null) {
            net.minecraftforge.registries.ForgeRegistry<net.minecraftforge.fml.common.registry.EntityEntry> all =
                    (net.minecraftforge.registries.ForgeRegistry<net.minecraftforge.fml.common.registry.EntityEntry>)
                            net.minecraftforge.fml.common.registry.ForgeRegistries.ENTITIES;
            all.unfreeze();
            all.register(new net.minecraftforge.fml.common.registry.EntityEntry(Eel.class, "eel").setRegistryName(name));
            all.freeze();
        }
        net.minecraft.entity.EnumCreatureType water = net.minecraft.entity.EnumCreatureType.WATER_CREATURE;
        net.minecraft.world.biome.Biome.SpawnListEntry eel = new net.minecraft.world.biome.Biome.SpawnListEntry(Eel.class, 7, 1, 2);
        net.minecraft.world.biome.Biome[] seas = {net.minecraft.init.Biomes.OCEAN, net.minecraft.init.Biomes.DEEP_OCEAN};
        for (net.minecraft.world.biome.Biome b : seas) {
            b.getSpawnableList(water).add(eel);
        }
        try {
            com.google.gson.JsonObject squid = new com.google.gson.JsonParser().parse("{\"temperature\":0.5,\"downfall\":0.5,\"spawners\":"
                    + "{\"water_creature\":[{\"type\":\"minecraft:squid\",\"weight\":1,\"minCount\":1,\"maxCount\":4}]}}").getAsJsonObject();
            java.util.Map<net.minecraft.entity.EnumCreatureType, java.util.List<net.minecraft.world.biome.Biome.SpawnListEntry>> file = WorldBiome.mobs(squid);
            String got = "" + OtherMobs.added(java.util.Arrays.asList(seas), file);
            if (!got.equals("{WATER_CREATURE=[" + eel + "]}")) {
                return "two seas that both have it: " + got;
            }
            file.get(water).add(eel);
            if (!OtherMobs.added(java.util.Arrays.asList(seas), file).isEmpty()) {
                return "a pack that lists it itself: again";
            }
            if (!OtherMobs.added(java.util.Collections.singletonList(net.minecraft.init.Biomes.PLAINS), file).isEmpty()) {
                return "plains";
            }
            if (!OtherMobs.from("minecraft:ocean", squid).contains(net.minecraft.init.Biomes.OCEAN)) {
                return "ocean: " + OtherMobs.from("minecraft:ocean", squid);
            }
            return null;
        } finally {
            for (net.minecraft.world.biome.Biome b : seas) {
                b.getSpawnableList(water).remove(eel);
            }
        }
    }

    /**
     * In a world the packs make: every ocean but the frozen one gets a mob another mod put in the ocean, no land biome does.
     *
     * @return what is wrong, or null
     */
    public static String otherMobs(PackGenerator g, StringBuilder said) {
        String wrong = otherMobs();
        if (wrong != null) {
            return wrong;
        }
        net.minecraft.entity.EnumCreatureType water = net.minecraft.entity.EnumCreatureType.WATER_CREATURE;
        net.minecraft.world.biome.Biome.SpawnListEntry eel = new net.minecraft.world.biome.Biome.SpawnListEntry(Eel.class, 7, 1, 2);
        net.minecraft.world.biome.Biome[] seas = {net.minecraft.init.Biomes.OCEAN, net.minecraft.init.Biomes.DEEP_OCEAN};
        for (net.minecraft.world.biome.Biome b : seas) {
            b.getSpawnableList(water).add(eel);
        }
        java.util.Set<String> oceans = PackWorlds.tag("worldgen/biome", "minecraft:is_ocean");
        int with = 0;
        int others = 0;
        try {
            for (com.exiledradio.backportcore.worldgen.pack.biome.PackBiome b : g.level.possible()) {
                java.util.List<net.minecraft.world.biome.Biome.SpawnListEntry> list = OtherMobs.with(b).get(water);
                boolean has = list != null && list.contains(eel);
                if (has != (oceans.contains(b.id) && !b.id.equals("minecraft:frozen_ocean"))) {
                    return b.id + (has ? " has it" : " lacks it") + ", from " + OtherMobs.from(b.id, b.json);
                }
                with += has ? 1 : 0;
                others += !has && !OtherMobs.from(b.id, b.json).isEmpty() ? 1 : 0;
            }
            // What the game's own spawner asks (WorldEntitySpawner), at an ocean of this world.
            g.mobs.clear();
            net.minecraft.world.WorldServer w = g.world;
            net.minecraft.util.math.BlockPos at = null;
            for (int r = 0; r < 400 && at == null; r++) {
                for (int i = -r; i <= r && at == null; i++) {
                    for (int[] p : new int[][] {{i, -r}, {i, r}, {-r, i}, {r, i}}) {
                        if (g.level.biome(p[0] * 64, 60, p[1] * 64).id.equals("minecraft:ocean")) {
                            at = new net.minecraft.util.math.BlockPos(p[0] * 64, 60, p[1] * 64);
                        }
                    }
                }
            }
            if (at == null) {
                said.append("no ocean near; ");
            } else {
                int drawn = 0;
                for (int i = 0; i < 1000; i++) {
                    net.minecraft.world.biome.Biome.SpawnListEntry e = w.getSpawnListEntryForTypeAt(water, at);
                    if (e != null && e.entityClass == Eel.class) {
                        drawn++;
                        if (!w.canCreatureTypeSpawnHere(water, e, at)) {
                            return "the spawner turns it down at " + at;
                        }
                    }
                }
                if (drawn == 0) {
                    return "never drawn at " + at + " in 1000";
                }
                said.append("drawn ").append(drawn).append(" of 1000 times at ").append(at).append("; ");
            }
        } finally {
            g.mobs.clear();
            for (net.minecraft.world.biome.Biome b : seas) {
                b.getSpawnableList(water).remove(eel);
            }
        }
        said.append(with).append(" oceans have it; ").append(others).append(" of the other ").append(g.level.possible().size() - with)
                .append(" biomes take from one of this game's");
        return null;
    }

    /** @return the first blocks that differ, or null */
    public static String compare(PackGenerator g, int chunkX, int chunkZ, int side) {
        ExecutorService one = Executors.newFixedThreadPool(4);
        World world = null;
        int wrong = 0;
        StringBuilder out = new StringBuilder();
        try {
            Pipeline again = new Pipeline(g.level(), one, g.building, (f, e) -> { }, null, 2000);
            for (int x = chunkX; x < chunkX + side; x++) {
                for (int z = chunkZ; z < chunkZ + side; z++) {
                    Proto p = again.finish(x, z);
                    Chunk c = g.generateChunk(x, z);
                    world = c.getWorld();
                    ExtendedBlockStorage[] slots = c.getBlockStorageArray();
                    for (int i = 0; i < 256 * p.blocks.height; i++) {
                        int column = i / p.blocks.height;
                        int y = p.blocks.minY + i % p.blocks.height;
                        State s = p.blocks.at(column, i % p.blocks.height);
                        if (y < WorldHeights.minY(c.getWorld()) + (WorldHeights.minY(c.getWorld()) > p.blocks.minY ? 5 : 0) || y >= WorldHeights.maxYExclusive(c.getWorld())) {
                            continue;
                        }
                        ExtendedBlockStorage slot = slots[WorldHeights.storageIndex(world, y)];
                        IBlockState is = slot == null ? net.minecraft.init.Blocks.AIR.getDefaultState() : slot.get(column >> 4, y & 15, column & 15);
                        IBlockState want = States.to(s).state;
                        if (is != want && wrong++ < 5) {
                            out.append(s).append(" at ").append((x << 4) + (column >> 4)).append(' ').append(y).append(' ').append((z << 4) + (column & 15))
                                    .append(" is ").append(is).append("; ");
                        }
                    }
                }
            }
        } finally {
            one.shutdownNow();
        }
        return wrong == 0 ? null : wrong + " differ: " + out;
    }

    /** Writes where every structure set starts something: id, chunk x, chunk z a line. @return how many */
    public static int starts(PackGenerator g, int radius, java.io.File to) throws java.io.IOException {
        List<String> out = new java.util.ArrayList<String>();
        Starts s = g.starts();
        for (Starts.Group group : s.groups.values()) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    String id = group.at(x, z);
                    if (id != null) {
                        out.add(id + " " + x + " " + z);
                    }
                }
            }
        }
        World world = g.world();
        for (com.exiledradio.backportcore.structure.DataStructures.SetDef set : com.exiledradio.backportcore.structure.DataStructures.sets().values()) {
            if (!PackWorlds.hasSet(world, set.id.toString()) || s.groups.containsKey(set.id.toString())) {
                continue;
            }
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (set.placement.rings() == null && !set.placement.grid().isCandidate(world.getSeed(), x, z)) {
                        continue;
                    }
                    com.exiledradio.backportcore.structure.DataStructures.Choice c = set.placement.rings() != null ? null
                            : com.exiledradio.backportcore.structure.DataStructures.choose(set, world, x, z);
                    if (c != null) {
                        out.add(c.def.id + " " + x + " " + z);
                    }
                }
            }
        }
        // The backports' own, by the rules Core gives them; those above are the same where both know one.
        for (String kind : new String[] {"trial_chambers", "ancient_city", "trail_ruins", "nether_fossil", "abandoned_camp"}) {
            com.exiledradio.backportcore.structure.ScatteredStructure own = com.exiledradio.backportcore.structure.ScatteredStructure.of(world, kind);
            for (int x = -radius; own != null && x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (own.startsAt(world, x, z)) {
                        out.add("built:" + own.ruledStart(world, x, z) + " " + x + " " + z);
                    }
                }
            }
        }
        java.util.Collections.sort(out);
        java.nio.file.Files.write(to.toPath(), out, java.nio.charset.StandardCharsets.UTF_8);
        return out.size();
    }

    private static final java.lang.reflect.Field LONGS = net.minecraftforge.fml.relauncher.ReflectionHelper.findField(net.minecraft.nbt.NBTTagLongArray.class, "data", "field_193587_b");

    /** One chunk of a 26.4 world by its sections' heights, or null where it has none that is finished. */
    private static java.util.Map<Integer, State[]> read(java.util.Map<java.io.File, net.minecraft.world.chunk.storage.RegionFile> files, java.io.File region, int cx, int cz) throws Exception {
        java.io.File file = new java.io.File(region, "r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
        if (!file.isFile()) {
            return null;
        }
        net.minecraft.world.chunk.storage.RegionFile rf = files.get(file);
        if (rf == null) {
            files.put(file, rf = new net.minecraft.world.chunk.storage.RegionFile(file));
        }
        java.io.DataInputStream in = rf.getChunkDataInputStream(cx & 31, cz & 31);
        net.minecraft.nbt.NBTTagCompound nbt = in == null ? null : net.minecraft.nbt.CompressedStreamTools.read(in);
        if (nbt == null || !nbt.getString("status").equals("minecraft:full")) {
            return null;
        }
        java.util.Map<Integer, State[]> out = new java.util.TreeMap<Integer, State[]>();
        net.minecraft.nbt.NBTTagList sections = nbt.getTagList("sections", 10);
        for (int n = 0; n < sections.tagCount(); n++) {
            net.minecraft.nbt.NBTTagCompound section = sections.getCompoundTagAt(n);
            if (!section.hasKey("block_states")) {
                continue;
            }
            net.minecraft.nbt.NBTTagCompound states = section.getCompoundTag("block_states");
            net.minecraft.nbt.NBTTagList palette = (net.minecraft.nbt.NBTTagList) states.getTag("palette");
            State[] theirs = new State[palette.tagCount()];
            for (int p = 0; p < theirs.length; p++) {
                // 26.4: a bare id, or {id, properties}; a bare id among those is {"": id}.
                net.minecraft.nbt.NBTBase one = palette.get(p);
                net.minecraft.nbt.NBTTagCompound e = one instanceof net.minecraft.nbt.NBTTagCompound ? (net.minecraft.nbt.NBTTagCompound) one
                        : new net.minecraft.nbt.NBTTagCompound();
                StringBuilder text = new StringBuilder(one.getId() == 8 ? palette.getStringTagAt(p) : e.hasKey("") ? e.getString("") : e.getString("id"));
                net.minecraft.nbt.NBTTagCompound props = e.getCompoundTag("properties");
                char sep = '[';
                for (String key : new java.util.TreeSet<String>(props.getKeySet())) {
                    text.append(sep).append(key).append('=').append(props.getString(key));
                    sep = ',';
                }
                theirs[p] = State.parse(sep == ',' ? text.append(']').toString() : text.toString());
            }
            long[] data = states.hasKey("data") ? (long[]) LONGS.get(states.getTag("data")) : null;
            int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(theirs.length - 1));
            int per = 64 / bits;
            State[] all = new State[4096];
            for (int i = 0; i < 4096; i++) {
                all[i] = theirs[data == null ? 0 : (int) (data[i / per] >>> i % per * bits & (1L << bits) - 1L)];
            }
            out.put((int) section.getByte("Y"), all);
        }
        return out;
    }

    /**
     * The biomes of a real world's blocks against this one's. 26.4's are the seed's alone, so there is one to compare with.
     */
    public static String biomes(World world, java.io.File region, int x0, int z0, int side) throws Exception {
        java.util.Map<String, Integer> pairs = new java.util.HashMap<String, Integer>();
        java.util.Map<java.io.File, net.minecraft.world.chunk.storage.RegionFile> files = new java.util.HashMap<java.io.File, net.minecraft.world.chunk.storage.RegionFile>();
        java.util.Set<String> seen = new java.util.TreeSet<String>();
        net.minecraft.util.math.BlockPos.MutableBlockPos pos = new net.minecraft.util.math.BlockPos.MutableBlockPos();
        int low = WorldHeights.minY(world);
        int high = WorldHeights.maxYExclusive(world);
        long all = 0;
        long wrong = 0;
        for (int cx = x0; cx < x0 + side; cx++) {
            for (int cz = z0; cz < z0 + side; cz++) {
                java.io.File file = new java.io.File(region, "r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
                net.minecraft.world.chunk.storage.RegionFile rf = files.get(file);
                if (rf == null) {
                    files.put(file, rf = new net.minecraft.world.chunk.storage.RegionFile(file));
                }
                java.io.DataInputStream in = rf.getChunkDataInputStream(cx & 31, cz & 31);
                if (in == null) {
                    continue;
                }
                net.minecraft.nbt.NBTTagList sections = net.minecraft.nbt.CompressedStreamTools.read(in).getTagList("sections", 10);
                for (int n = 0; n < sections.tagCount(); n++) {
                    net.minecraft.nbt.NBTTagCompound section = sections.getCompoundTagAt(n);
                    int sy = section.getByte("Y") << 4;
                    if (!section.hasKey("biomes") || sy < low || sy >= high) {
                        continue;
                    }
                    net.minecraft.nbt.NBTTagCompound b = section.getCompoundTag("biomes");
                    net.minecraft.nbt.NBTTagList palette = b.getTagList("palette", 8);
                    long[] data = b.hasKey("data") ? (long[]) LONGS.get(b.getTag("data")) : null;
                    int bits = Math.max(1, 32 - Integer.numberOfLeadingZeros(palette.tagCount() - 1));
                    int per = 64 / bits;
                    for (int i = 0; i < 4096; i++) {
                        String theirs = palette.getStringTagAt(data == null ? 0 : (int) (data[i / per] >>> i % per * bits & (1L << bits) - 1L));
                        theirs = theirs.indexOf(':') < 0 ? "minecraft:" + theirs : theirs;
                        String ours = com.exiledradio.backportcore.advancement.AdventuringTime.standingIn(world, pos.setPos(cx << 4 | i & 15, sy + (i >> 8), cz << 4 | i >> 4 & 15));
                        if (!PackWorlds.generator(world).generates(theirs)) {
                            // put there by a command of the comparison
                            continue;
                        }
                        all++;
                        seen.add(theirs);
                        if (!theirs.equals(ours)) {
                            wrong++;
                            pairs.merge(theirs + " -> " + ours, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        return wrong + " of " + all + " blocks have another biome; 26.4 has " + seen + (pairs.isEmpty() ? "" : "; " + pairs);
    }

    private static boolean same(State theirs, IBlockState is) {
        IBlockState wanted = States.to(theirs).state;
        return is == wanted || net.minecraft.block.Block.getStateId(is) == net.minecraft.block.Block.getStateId(wanted);
    }

    /**
     * A world against those real 26.4 made of the same seed and packs. 26.4 decorates chunks in the order its threads
     * come to them, so two of its worlds differ where features of two chunks meet: a block is only wrong when none of
     * them has it.
     *
     * @param regions 26.4's region folders, the first the one to compare with
     * @return what differs: how many blocks and columns, then the commonest pairs
     */
    public static String real(World world, List<java.io.File> regions, int x0, int z0, int side) throws Exception {
        java.util.Map<String, Integer> pairs = new java.util.HashMap<String, Integer>();
        java.util.Map<String, String> where = new java.util.HashMap<String, String>();
        java.util.Set<Integer> columns = new java.util.HashSet<Integer>();
        java.util.Map<java.io.File, net.minecraft.world.chunk.storage.RegionFile> files = new java.util.HashMap<java.io.File, net.minecraft.world.chunk.storage.RegionFile>();
        StringBuilder list = new StringBuilder();
        long all = 0;
        long first = 0;
        long self = 0;
        long wrong = 0;
        long floor = 0;
        long solid = 0;
        int missing = 0;
        int low = WorldHeights.minY(world);
        int high = WorldHeights.maxYExclusive(world);
        net.minecraft.util.math.BlockPos.MutableBlockPos pos = new net.minecraft.util.math.BlockPos.MutableBlockPos();
        for (int cx = x0; cx < x0 + side; cx++) {
            for (int cz = z0; cz < z0 + side; cz++) {
                List<java.util.Map<Integer, State[]>> real = new ArrayList<java.util.Map<Integer, State[]>>();
                for (java.io.File region : regions) {
                    java.util.Map<Integer, State[]> one = read(files, region, cx, cz);
                    if (one != null) {
                        real.add(one);
                    }
                }
                if (real.isEmpty()) {
                    missing++;
                    continue;
                }
                Chunk chunk = world.getChunkProvider().provideChunk(cx, cz);
                for (java.util.Map.Entry<Integer, State[]> section : real.get(0).entrySet()) {
                    int sy = section.getKey() << 4;
                    if (sy < low || sy >= high) {
                        continue;
                    }
                    for (int i = 0; i < 4096; i++) {
                        State theirs = section.getValue()[i];
                        int y = sy + (i >> 8);
                        IBlockState is = chunk.getBlockState(pos.setPos(cx << 4 | i & 15, y, cz << 4 | i >> 4 & 15));
                        all++;
                        solid += theirs.air ? 0 : 1;
                        boolean right = same(theirs, is);
                        first += right ? 0 : 1;
                        boolean agree = true;
                        for (int k = 1; k < real.size(); k++) {
                            State other = real.get(k).get(section.getKey())[i];
                            agree &= other == theirs;
                            right |= same(other, is);
                        }
                        self += agree ? 0 : 1;
                        if (right) {
                            continue;
                        }
                        if (y < low + 5 && is.getBlock() == net.minecraft.init.Blocks.BEDROCK && low > real.get(0).keySet().iterator().next() << 4) {
                            floor++;
                            continue;
                        }
                        wrong++;
                        columns.add((cx - x0 << 4 | i & 15) << 16 | (cz - z0 << 4 | i >> 4 & 15));
                        String pair = theirs.toString().replaceAll("waterlogged=false,?", "").replace(",]", "]") + " -> " + is + (agree ? "" : " ~");
                        pairs.merge(pair, 1, Integer::sum);
                        list.append(pos.getX()).append(' ').append(pos.getY()).append(' ').append(pos.getZ()).append(' ').append(pair).append('\n');
                        where.merge(pair, pos.getX() + " " + pos.getY() + " " + pos.getZ(), (a, b) -> a.length() < 60 ? a + "; " + b : a);
                    }
                }
            }
        }
        java.nio.file.Files.write(new java.io.File("packworlds-wrong-" + world.provider.getDimension() + ".txt").toPath(),
                list.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        List<String> order = new java.util.ArrayList<String>(pairs.keySet());
        order.sort((a, b) -> pairs.get(b) - pairs.get(a));
        StringBuilder out = new StringBuilder().append(wrong).append(" of ").append(all).append(" blocks are in none of ").append(regions.size())
                .append(" worlds (").append(solid).append(" not air), in ").append(columns.size()).append(" of ").append(side * side * 256)
                .append(" columns; ").append(first).append(" differ from the first, which differs from the others in ").append(self).append("; ").append(floor)
                .append(" are the floor of bedrock; ").append(missing).append(" chunks missing");
        for (int i = 0; i < Math.min(60, order.size()); i++) {
            out.append("\n    ").append(pairs.get(order.get(i))).append(" x ").append(order.get(i)).append(" at ").append(where.get(order.get(i)));
        }
        return out.toString();
    }
}
