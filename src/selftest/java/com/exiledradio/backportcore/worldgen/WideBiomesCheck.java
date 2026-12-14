package com.exiledradio.backportcore.worldgen;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.event.world.ChunkDataEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** {@link WideBiomes} and {@link IdsSections} on a chunk of no world. */
public final class WideBiomesCheck {
    private static final List<String> WRONG = new ArrayList<String>();

    private WideBiomesCheck() {
    }

    private static void check(String what, boolean right) {
        if (!right) {
            WRONG.add(what);
        }
    }

    private static NBTTagCompound saved(Chunk chunk) {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound level = new NBTTagCompound();
        level.setByteArray("Biomes", chunk.getBiomeArray().clone());
        root.setTag("Level", level);
        new WideBiomes.Events().onSave(new ChunkDataEvent.Save(chunk, root));
        return root;
    }

    /** @return what is wrong, nothing when all is right */
    public static List<String> all(WorldServer world) {
        WRONG.clear();
        sections();
        numbers(world);
        return WRONG;
    }

    private static void numbers(WorldServer world) {
        if (!WideBiomes.on()) {
            check("biomes past 255: another mod has them", com.exiledradio.backportcore.worldgen.pack.host.Chunk112.others());
            return;
        }
        Chunk chunk = new Chunk(world, 5000, 5000);
        Arrays.fill(chunk.getBiomeArray(), (byte) 4);
        check("biomes past 255: a chunk without them saves as ever", saved(chunk).getKeySet().size() == 1);
        int[] ids = new int[256];
        for (int i = 0; i < 256; i++) {
            ids[i] = i < 128 ? 300 + i : 2;
        }
        WideBiomes.set(chunk, ids, n -> 7);
        check("biomes past 255: the chunk has them", Arrays.equals(WideBiomes.get(chunk), ids));
        check("biomes past 255: the bytes have a similar one", chunk.getBiomeArray()[5] == 7 && chunk.getBiomeArray()[200] == 2);
        check("biomes past 255: a number without a biome is the similar one",
                chunk.getBiome(new BlockPos(80005, 64, 80000), world.getBiomeProvider()) == Biome.getBiome(7));
        chunk.getBiomeArray()[5] = 12;
        check("biomes past 255: another mod's change counts", WideBiomes.get(chunk)[5] == 12 && WideBiomes.get(chunk)[6] == 306);

        NBTTagCompound root = saved(chunk);
        Chunk again = new Chunk(world, 5000, 5000);
        again.setBiomeArray(root.getCompoundTag("Level").getByteArray("Biomes"));
        new WideBiomes.Events().onLoad(new ChunkDataEvent.Load(again, root));
        check("biomes past 255: saved and loaded", Arrays.equals(WideBiomes.get(again), WideBiomes.get(chunk)));
        int[] kept = WideBiomes.kept(root.getIntArray("backportcore_biomes"), root.getCompoundTag("Level").getByteArray("Biomes"));
        check("biomes past 255: handed to Roughly Enough IDs", Arrays.equals(kept, WideBiomes.get(chunk)));

        NBTTagCompound theirs = new NBTTagCompound();
        NBTTagCompound level = new NBTTagCompound();
        int[] wide = ids.clone();
        wide[9] = -1;
        level.setIntArray("Biomes", wide);
        theirs.setTag("Level", level);
        Chunk from = new Chunk(world, 5000, 5000);
        new WideBiomes.Events().onLoad(new ChunkDataEvent.Load(from, theirs));
        int[] got = WideBiomes.get(from);
        check("biomes past 255: taken from Roughly Enough IDs", got[8] == 308 && got[9] == 255 && got[200] == 2);
    }

    private static void sections() {
        int[] palette = {0, 1 << 4, 35 << 4 | 14, 300 << 4 | 3, 70000};
        NBTTagCompound one = new NBTTagCompound();
        byte[] blocks = new byte[4096];
        byte[] data = new byte[2048];
        for (int i = 0; i < 4096; i++) {
            data[i >> 1] |= (byte) (i % 5 << ((i & 1) << 2));
        }
        one.setByteArray("Blocks", blocks);
        one.setByteArray("Data", data);
        one.setIntArray("Palette", palette);
        NBTTagList list = new NBTTagList();
        list.appendTag(one);
        NBTTagCompound level = new NBTTagCompound();
        level.setTag("Sections", list);
        IdsSections.read(level);
        ExtendedBlockStorage storage = new ExtendedBlockStorage(0, true);
        byte[] b = one.getByteArray("Blocks");
        byte[] d = one.getByteArray("Data");
        byte[] a = one.getByteArray("Add");
        boolean right = a.length == 2048 && !one.hasKey("Palette");
        for (int i = 0; i < 4096 && right; i++) {
            int shift = (i & 1) << 2;
            int id = (a[i >> 1] >> shift & 15) << 12 | (b[i] & 255) << 4 | d[i >> 1] >> shift & 15;
            right = id == (i % 5 == 4 ? 0 : palette[i % 5]);
        }
        check("a section Roughly Enough IDs saved is read without it", right && storage.isEmpty());
        NBTTagCompound plain = new NBTTagCompound();
        plain.setByteArray("Blocks", blocks);
        NBTTagList plains = new NBTTagList();
        plains.appendTag(plain);
        NBTTagCompound mine = new NBTTagCompound();
        mine.setTag("Sections", plains);
        NBTTagCompound before = mine.copy();
        IdsSections.read(mine);
        check("a section of this game stays", mine.equals(before));
    }
}
