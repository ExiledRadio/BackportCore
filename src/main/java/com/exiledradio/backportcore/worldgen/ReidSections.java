package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.BackportCore;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * Chunks saved with Roughly Enough IDs or Just Enough IDs, in a game without them: their sections hold numbers into a list of
 * the section's own ({@code Palette}), which this game takes for blocks. Patch P260 has them as this game's before it reads them.
 */
public final class ReidSections {
    private static boolean told;
    private static boolean lost;

    private ReidSections() {
    }

    /** P260: the start of {@code AnvilChunkLoader.readChunkFromNBT}; every list of sections, a backport's for other heights too. */
    public static void read(NBTTagCompound level) {
        for (String key : level.getKeySet()) {
            if (!level.hasKey(key, 9) || !key.endsWith("Sections")) {
                continue;
            }
            NBTTagList list = level.getTagList(key, 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound one = list.getCompoundTagAt(i);
                if (one.hasKey("Palette", 11)) {
                    section(one);
                }
            }
        }
    }

    static void section(NBTTagCompound tag) {
        int[] palette = tag.getIntArray("Palette");
        byte[] blocks = tag.getByteArray("Blocks");
        byte[] data = tag.getByteArray("Data");
        if (blocks.length != 4096 || data.length != 2048) {
            return;
        }
        if (!told) {
            told = true;
            BackportCore.LOGGER.info("This world was saved with Roughly Enough IDs or Just Enough IDs. "
                    + "Its chunks are read without them, and saved as this game's.");
        }
        byte[] add = null;
        byte[] toBlocks = new byte[4096];
        byte[] toData = new byte[2048];
        for (int i = 0; i < 4096; i++) {
            int shift = (i & 1) << 2;
            int at = (blocks[i] & 255) << 4 | data[i >> 1] >> shift & 15;
            int id = at < palette.length ? palette[at] : 0;
            if (id >>> 16 != 0) {
                id = 0;
                if (!lost) {
                    lost = true;
                    BackportCore.LOGGER.warn("This world has blocks with numbers only Roughly Enough IDs or Just Enough IDs can hold. "
                            + "Without it they are gone.");
                }
            }
            toBlocks[i] = (byte) (id >> 4);
            toData[i >> 1] |= (byte) ((id & 15) << shift);
            if (id >> 12 != 0) {
                add = add == null ? new byte[2048] : add;
                add[i >> 1] |= (byte) (id >> 12 << shift);
            }
        }
        tag.setByteArray("Blocks", toBlocks);
        tag.setByteArray("Data", toData);
        if (add == null) {
            tag.removeTag("Add");
        } else {
            tag.setByteArray("Add", add);
        }
        tag.removeTag("Palette");
    }
}
