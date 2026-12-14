package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.world.Pipeline;
import com.exiledradio.backportcore.worldgen.pack.world.Proto;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** For the self-test: a generator's chunks against the engine's own. */
public final class PackWorldCheck {
    private PackWorldCheck() {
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
                        State s = p.blocks.at(i);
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
        java.util.List<String> out = new java.util.ArrayList<String>();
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
        java.util.Collections.sort(out);
        java.nio.file.Files.write(to.toPath(), out, java.nio.charset.StandardCharsets.UTF_8);
        return out.size();
    }

    /**
     * A world against the one real 26.4 made of the same seed and packs.
     *
     * @param region 26.4's region folder
     * @return what differs: how many blocks and columns, then the commonest pairs
     */
    public static String real(World world, java.io.File region, int x0, int z0, int side) throws Exception {
        java.lang.reflect.Field longs = net.minecraftforge.fml.relauncher.ReflectionHelper.findField(net.minecraft.nbt.NBTTagLongArray.class, "data", "field_193587_b");
        java.util.Map<String, Integer> pairs = new java.util.HashMap<String, Integer>();
        java.util.Map<String, String> where = new java.util.HashMap<String, String>();
        java.util.Set<Integer> columns = new java.util.HashSet<Integer>();
        java.util.Map<String, net.minecraft.world.chunk.storage.RegionFile> files = new java.util.HashMap<String, net.minecraft.world.chunk.storage.RegionFile>();
        long all = 0;
        long wrong = 0;
        long solid = 0;
        int missing = 0;
        int low = WorldHeights.minY(world);
        int high = WorldHeights.maxYExclusive(world);
        net.minecraft.util.math.BlockPos.MutableBlockPos pos = new net.minecraft.util.math.BlockPos.MutableBlockPos();
        for (int cx = x0; cx < x0 + side; cx++) {
            for (int cz = z0; cz < z0 + side; cz++) {
                String name = "r." + (cx >> 5) + "." + (cz >> 5) + ".mca";
                net.minecraft.world.chunk.storage.RegionFile rf = files.get(name);
                if (rf == null) {
                    files.put(name, rf = new net.minecraft.world.chunk.storage.RegionFile(new java.io.File(region, name)));
                }
                java.io.DataInputStream in = rf.getChunkDataInputStream(cx & 31, cz & 31);
                net.minecraft.nbt.NBTTagCompound nbt = in == null ? null : net.minecraft.nbt.CompressedStreamTools.read(in);
                if (nbt == null || !nbt.getString("status").equals("minecraft:full")) {
                    missing++;
                    continue;
                }
                Chunk chunk = world.getChunkProvider().provideChunk(cx, cz);
                net.minecraft.nbt.NBTTagList sections = nbt.getTagList("sections", 10);
                for (int n = 0; n < sections.tagCount(); n++) {
                    net.minecraft.nbt.NBTTagCompound section = sections.getCompoundTagAt(n);
                    int sy = section.getByte("Y") << 4;
                    if (sy < low || sy >= high || !section.hasKey("block_states")) {
                        continue;
                    }
                    net.minecraft.nbt.NBTTagCompound states = section.getCompoundTag("block_states");
                    net.minecraft.nbt.NBTTagList palette = (net.minecraft.nbt.NBTTagList) states.getTag("palette");
                    State[] theirs = new State[palette.tagCount()];
                    IBlockState[] wanted = new IBlockState[theirs.length];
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
                        wanted[p] = States.to(theirs[p]).state;
                    }
                    long[] data = states.hasKey("data") ? (long[]) longs.get(states.getTag("data")) : null;
                    int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(theirs.length - 1));
                    int per = 64 / bits;
                    for (int i = 0; i < 4096; i++) {
                        int p = data == null ? 0 : (int) (data[i / per] >>> i % per * bits & (1L << bits) - 1L);
                        IBlockState is = chunk.getBlockState(pos.setPos(cx << 4 | i & 15, sy + (i >> 8), cz << 4 | i >> 4 & 15));
                        all++;
                        solid += theirs[p].air ? 0 : 1;
                        if (is != wanted[p] && net.minecraft.block.Block.getStateId(is) != net.minecraft.block.Block.getStateId(wanted[p])) {
                            wrong++;
                            columns.add((cx - x0 << 4 | i & 15) << 16 | (cz - z0 << 4 | i >> 4 & 15));
                            String pair = theirs[p] + " -> " + is;
                            pairs.merge(pair, 1, Integer::sum);
                            where.putIfAbsent(pair, pos.getX() + " " + pos.getY() + " " + pos.getZ());
                        }
                    }
                }
            }
        }
        java.util.List<String> order = new java.util.ArrayList<String>(pairs.keySet());
        order.sort((a, b) -> pairs.get(b) - pairs.get(a));
        StringBuilder out = new StringBuilder().append(wrong).append(" of ").append(all).append(" blocks differ (").append(solid).append(" not air), in ")
                .append(columns.size()).append(" of ").append(side * side * 256).append(" columns; ").append(missing).append(" chunks missing");
        for (int i = 0; i < Math.min(60, order.size()); i++) {
            out.append("\n    ").append(pairs.get(order.get(i))).append(" x ").append(order.get(i)).append(" at ").append(where.get(order.get(i)));
        }
        return out.toString();
    }
}
