package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Tile entity ids that follow their blocks' renames (patch P97, {@code TileEntity.create}).
 *
 * <p>1.12.2 has no missing-mapping event for tile entities: a tile saved under an id nothing registers is dropped with
 * its contents. A supplied block's tile is saved as Core's ({@code backportcore:supplied_barrel}); when the owning
 * backport is added later, the block becomes the owner's ({@code SuppliedBlocks.missingBlocks}) and so must its tile, to
 * the owner's id. When the owner is removed, its tiles become Core's. The tiles read and write the same keys either
 * way (supply/tile/SuppliedTiles), so a rename of the id is all a tile needs.
 *
 * @since 1.6.0
 */
public final class TileIds {

    private static volatile Map<String, String> renames = Collections.emptyMap();
    /** By the id a tile is renamed to: what its data needs on the way (today's sherd names to the owner's items). */
    private static volatile Map<String, java.util.function.Consumer<NBTTagCompound>> fixes = Collections.emptyMap();
    /** For the self-test and the log. */
    public static volatile int renamed;

    private TileIds() {
    }

    /** Saved tiles with id {@code from} load as {@code to} in this game. */
    public static synchronized void put(ResourceLocation from, ResourceLocation to) {
        Map<String, String> next = new HashMap<String, String>(renames);
        next.put(from.toString(), to.toString());
        renames = Collections.unmodifiableMap(next);
    }

    /** A tile renamed to {@code to} has its data passed to {@code fix} first. */
    public static synchronized void fix(ResourceLocation to, java.util.function.Consumer<NBTTagCompound> fix) {
        Map<String, java.util.function.Consumer<NBTTagCompound>> next = new HashMap<String, java.util.function.Consumer<NBTTagCompound>>(fixes);
        next.put(to.toString(), fix);
        fixes = Collections.unmodifiableMap(next);
    }

    /** @return every rename this game makes, from to to */
    public static Map<String, String> renames() {
        return renames;
    }

    /** Patch P97's hook, at the head of {@code TileEntity.create}: the saved id, renamed in place. */
    public static void rename(NBTTagCompound nbt) {
        Map<String, String> map = renames;
        if (nbt == null || map.isEmpty()) {
            return;
        }
        String id = nbt.getString("id");
        if (id.isEmpty()) {
            return;
        }
        String to = map.get(id.indexOf(':') < 0 ? "minecraft:" + id : id);
        if (to != null) {
            nbt.setString("id", to);
            java.util.function.Consumer<NBTTagCompound> f = fixes.get(to);
            if (f != null) {
                f.accept(nbt);
            }
            if (renamed++ < 3) {
                BackportCore.LOGGER.info("Supplied blocks: tile entity {} is now {}.", id, to);
            }
        }
    }
}
