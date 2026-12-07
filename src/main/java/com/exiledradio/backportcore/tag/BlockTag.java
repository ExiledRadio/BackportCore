package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernPalette;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A block tag. An entry is a block ({@code minecraft:wool}), one metadata of it ({@code minecraft:wool@14}), or the
 * metadata whose state has some properties ({@code minecraft:log[variant=oak]}, every axis of oak logs). Properties
 * are matched on the state each metadata reads as, so only properties kept in metadata narrow an entry. A
 * {@code minecraft:} name 1.12.2 lacks is read as today's ({@code minecraft:podzol} is dirt 2), through the Flattening
 * table and the backports that own today's blocks.
 *
 * @since 1.6.0
 */
public final class BlockTag extends Tag<Block> {

    BlockTag(ResourceLocation id) {
        super(TagRegistry.BLOCK, id);
    }

    /** @return true if this state's metadata is in the tag */
    public boolean contains(IBlockState state) {
        if (state == null) {
            return false;
        }
        Block block = state.getBlock();
        return contains(block, block.getMetaFromState(state));
    }

    @Override
    protected boolean add(TagEntry entry, Contents<Block> out) {
        // A data pack's vanilla id is that release's name, read through the catalog before 1.12.2's registry: a 1.20
        // pack's minecraft:grass is today's short grass, and its minecraft:stone is not granite.
        String today = Tags.todayName(entry, true);
        if (today != null && addModern(today, out)) {
            return true;
        }
        ResourceLocation rl = Tags.location(entry.id);
        if (!ForgeRegistries.BLOCKS.containsKey(rl)) {
            return entry.properties == null && entry.meta == TagEntry.ANY && "minecraft".equals(rl.getNamespace())
                    && addModern(entry.id, out);
        }
        Block block = ForgeRegistries.BLOCKS.getValue(rl);
        if (entry.properties == null) {
            if (entry.meta == TagEntry.ANY) {
                out.addWhole(block);
            } else {
                out.addMeta(block, entry.meta);
            }
            return true;
        }
        Map<String, String> wanted = new HashMap<String, String>();
        for (String kv : entry.properties.split(",")) {
            int eq = kv.indexOf('=');
            if (eq < 0) {
                BackportCore.LOGGER.error("Tag entry {} ({}): {} is not key=value.", entry, entry.source, kv);
                return false;
            }
            wanted.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
        }
        boolean any = false;
        for (int meta = 0; meta < 16; meta++) {
            IBlockState state;
            try {
                state = block.getStateFromMeta(meta);
                if (state.getBlock() != block || block.getMetaFromState(state) != meta) {
                    continue;
                }
            } catch (RuntimeException e) {
                continue;
            }
            if (matches(state, wanted)) {
                out.addMeta(block, meta);
                any = true;
            }
        }
        if (!any) {
            BackportCore.LOGGER.warn("Tag entry {} ({}) matches no metadata of {}.", entry, entry.source, rl);
        }
        return any;
    }

    /**
     * A name of today's game 1.12.2 lacks ({@code minecraft:coarse_dirt}, {@code minecraft:bamboo}): the states it
     * became ({@link ModernPalette#legacyStates}). A 1.12.2 block counts with those metadata only; a backport's or
     * Core's own block with every metadata. Since 1.7.1.
     */
    static boolean addModern(String id, Contents<Block> out) {
        List<IBlockState> states = ModernPalette.legacyStates(id);
        for (IBlockState state : states) {
            Block block = state.getBlock();
            ResourceLocation name = block.getRegistryName();
            if (name != null && "minecraft".equals(name.getNamespace())) {
                out.addMeta(block, block.getMetaFromState(state));
            } else {
                out.addWhole(block);
            }
        }
        return !states.isEmpty();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean matches(IBlockState state, Map<String, String> wanted) {
        for (Map.Entry<String, String> w : wanted.entrySet()) {
            boolean ok = false;
            for (IProperty p : state.getPropertyKeys()) {
                if (p.getName().equals(w.getKey())) {
                    ok = p.getName(state.getValue(p)).equals(w.getValue());
                    break;
                }
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
