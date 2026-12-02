package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.SuppliedTable;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.RegistryNamespaced;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.registry.GameRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The supplied blocks with a tile entity, and the torches (Core 1.6.0): which class each shape is, each tile's id, and
 * the tile id renames between Core's copies and their owners' ({@link TileIds}, patch P97).
 *
 * <h2>Tile ids</h2>
 * Each owner's tile has its own id, so Core has one tile class per owner tile, saved as
 * {@code backportcore:supplied/<owner>/<the owner's id>} ({@code backportcore:supplied/villagerbackport/barrel}). Every
 * one is registered in every game, so a world that holds one always loads it. Each reads and writes its owner's keys.
 * <ul>
 * <li>The owner's tile is not registered (the owner is absent or its blocks are off): the owner's saved tiles load as
 * Core's.</li>
 * <li>The owner's tile is registered and Core supplies none of the blocks that use it: Core's saved tiles load as the
 * owner's, as their blocks become the owner's ({@code SuppliedBlocks.missingBlocks}).</li>
 * </ul>
 * When Core still supplies some of an owner tile's blocks (Trails &amp; Tales without Nether Update has no crimson
 * hanging sign), both ids stay as they are.
 *
 * @since 1.6.0
 */
public final class SuppliedTiles {

    /** One owner tile and Core's class for it. */
    public static final class Kind {
        public final ResourceLocation core;
        public final ResourceLocation owner;
        public final Class<? extends TileEntity> tile;

        Kind(String owner, String ownerId, Class<? extends TileEntity> tile) {
            this.core = new ResourceLocation(BackportCore.MOD_ID, BackportCore.MOD_ID.equals(owner) ? "supplied/" + ownerId
                    : "supplied/" + owner + "/" + ownerId);
            this.owner = new ResourceLocation(owner, ownerId);
            this.tile = tile;
        }
    }

    private static final Map<String, Kind> KINDS = new LinkedHashMap<String, Kind>();

    static {
        kind("villagerbackport", "wood_sign", SuppliedSigns.TileVillage.class);
        kind("netherupdatebackport", "nether_sign", SuppliedSigns.TileNether.class);
        kind("wildupdatebackport", "mangrove_sign", SuppliedSigns.TileMangrove.class);
        kind("trailsandtalesbackport", "sign", SuppliedSigns.TileTrails.class);
        kind("trickytrialsbackport", "sign", SuppliedSigns.TileTricky.class);
        kind("gamedropsbackport", "sign", SuppliedSigns.TileDrops.class);
        kind("trailsandtalesbackport", "hanging_sign", SuppliedSigns.TileHanging.class);
        // Hanging signs no backport has (pale oak): Core's alone, never renamed.
        kind(BackportCore.MOD_ID, "hanging_sign", SuppliedSigns.TileHangingCore.class);
        kind("villagerbackport", "barrel", SuppliedContainers.BarrelTile.class);
        kind("villagerbackport", "smoker", SuppliedContainers.SmokerTile.class);
        kind("villagerbackport", "blast_furnace", SuppliedContainers.BlastFurnaceTile.class);
        kind("villagerbackport", "lectern", SuppliedFurniture.LecternTile.class);
        kind("villagerbackport", "bell", SuppliedFurniture.BellTile.class);
        kind("buzzybeesbackport", "beehive", SuppliedFurniture.HiveTile.class);
        kind("trailsandtalesbackport", "chiseled_bookshelf", SuppliedFurniture.BookshelfTile.class);
        kind("trickytrialsbackport", "shelf", SuppliedFurniture.ShelfTile.class);
        kind("trailsandtalesbackport", "decorated_pot", SuppliedArchaeology.PotTile.class);
        kind("trailsandtalesbackport", "brushable_block", SuppliedArchaeology.BrushableTile.class);
        kind("trickytrialsbackport", "copper_chest", SuppliedContainers.CopperChestTile.class);
        kind("netherupdatebackport", "soul_campfire", SuppliedLights.SoulCampfireTile.class);
    }

    private static boolean registered;

    private SuppliedTiles() {
    }

    private static void kind(String owner, String ownerId, Class<? extends TileEntity> tile) {
        Kind k = new Kind(owner, ownerId, tile);
        KINDS.put(k.owner.toString(), k);
    }

    /** @return every owner tile Core has a class for, by the owner's id */
    public static Map<String, Kind> kinds() {
        return Collections.unmodifiableMap(KINDS);
    }

    /** @return true for a shape this class builds */
    public static boolean handles(String shape) {
        switch (shape) {
            case "sign":
            case "wall_sign":
            case "hanging_sign":
            case "wall_hanging_sign":
            case "barrel":
            case "furnace":
            case "lectern":
            case "bell":
            case "beehive":
            case "chiseled_bookshelf":
            case "shelf":
            case "decorated_pot":
            case "brushable":
            case "copper_chest":
            case "campfire":
            case "torch":
                return true;
            default:
                return false;
        }
    }

    /** The owner tile a row's block uses, or null (torches have none). */
    @Nullable
    public static Kind kindOf(SuppliedTable.Row row) {
        String owner;
        String id;
        switch (row.shape) {
            case "sign":
            case "wall_sign":
                owner = row.owner == null ? "trailsandtalesbackport" : row.owner;
                id = "villagerbackport".equals(owner) ? "wood_sign" : "netherupdatebackport".equals(owner) ? "nether_sign"
                        : "wildupdatebackport".equals(owner) ? "mangrove_sign" : "sign";
                break;
            case "hanging_sign":
            case "wall_hanging_sign":
                owner = row.owner == null ? BackportCore.MOD_ID : "trailsandtalesbackport";
                id = "hanging_sign";
                break;
            case "furnace":
                owner = "villagerbackport";
                id = row.name;
                break;
            case "beehive":
                owner = "buzzybeesbackport";
                id = "beehive";
                break;
            case "brushable":
                owner = "trailsandtalesbackport";
                id = "brushable_block";
                break;
            case "campfire":
                owner = "netherupdatebackport";
                id = "soul_campfire";
                break;
            case "torch":
                return null;
            default:
                owner = row.owner;
                id = row.shape;
        }
        return owner == null ? null : KINDS.get(owner + ":" + id);
    }

    // ---- blocks

    /** @return a new block for a row this class handles (unregistered, without the row's numbers), or null */
    @Nullable
    public static Block create(SuppliedTable.Row row, SoundType sound) {
        Kind kind = kindOf(row);
        Block b;
        switch (row.shape) {
            case "sign":
                b = "trickytrialsbackport".equals(row.owner) ? new SuppliedSigns.Standing(supplier(kind))
                        : new SuppliedSigns.WetStanding(supplier(kind));
                break;
            case "wall_sign":
                b = "trickytrialsbackport".equals(row.owner) ? new SuppliedSigns.Wall(supplier(kind)) : new SuppliedSigns.WetWall(supplier(kind));
                break;
            case "hanging_sign":
                b = new SuppliedSigns.Ceiling(sound, row.owner != null);
                break;
            case "wall_hanging_sign":
                b = new SuppliedSigns.WallHanging(sound, row.owner != null);
                break;
            case "barrel":
                b = new SuppliedContainers.Barrel();
                break;
            case "furnace":
                b = new SuppliedContainers.Furnace("smoker".equals(row.name));
                break;
            case "copper_chest":
                b = new SuppliedContainers.CopperChest(SuppliedContainers.stage(row.name), color(row.mapColor));
                break;
            case "lectern":
                b = new SuppliedFurniture.Lectern();
                break;
            case "bell":
                b = new SuppliedFurniture.Bell();
                break;
            case "beehive":
                b = new SuppliedFurniture.Hive();
                break;
            case "chiseled_bookshelf":
                b = new SuppliedFurniture.Bookshelf();
                break;
            case "shelf":
                b = new SuppliedFurniture.Shelf();
                break;
            case "decorated_pot":
                b = new SuppliedArchaeology.Pot();
                break;
            case "brushable":
                b = new SuppliedArchaeology.Brushable(row.name.contains("gravel") ? Material.GROUND : Material.SAND, color(row.mapColor));
                break;
            case "campfire":
                b = new SuppliedLights.SoulCampfire();
                break;
            case "torch":
                b = new SuppliedLights.Torch(row.name.startsWith("soul"));
                break;
            default:
                return null;
        }
        // Block.setSoundType is protected; the field is what it sets.
        ObfuscationReflectionHelper.setPrivateValue(Block.class, b, sound, "field_149762_H");
        return b;
    }

    private static MapColor color(int id) {
        MapColor c = id >= 0 && id < MapColor.COLORS.length ? MapColor.COLORS[id] : null;
        return c == null ? MapColor.STONE : c;
    }

    private static java.util.function.Supplier<SuppliedSigns.Tile> supplier(@Nullable Kind kind) {
        Class<? extends TileEntity> c = kind == null ? SuppliedSigns.TileTrails.class : kind.tile;
        return () -> {
            try {
                return (SuppliedSigns.Tile) c.newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    /**
     * The item of one of Core's tile blocks, or null to take an {@code ItemBlock}; a wall sign's is its floor sign's
     * (so none of its own).
     *
     * @param blocks every block Core registered, by path
     * @return the item, {@link #NO_ITEM} for none, or null
     */
    @Nullable
    public static Item item(SuppliedTable.Row row, Block block, Function<String, Block> blocks) {
        switch (row.shape) {
            case "sign": {
                Block wall = blocks.apply(row.name.substring(0, row.name.length() - "_sign".length()) + "_wall_sign");
                return wall instanceof SuppliedSigns.Wall ? new SuppliedSigns.SignItem((SuppliedSigns.Standing) block, (SuppliedSigns.Wall) wall) : NO_ITEM;
            }
            case "hanging_sign": {
                Block wall = blocks.apply(row.name.substring(0, row.name.length() - "_hanging_sign".length()) + "_wall_hanging_sign");
                return wall instanceof SuppliedSigns.WallHanging
                        ? new SuppliedSigns.HangingItem((SuppliedSigns.Ceiling) block, (SuppliedSigns.WallHanging) wall) : NO_ITEM;
            }
            case "wall_sign":
            case "wall_hanging_sign":
                return NO_ITEM;
            case "decorated_pot":
                return new SuppliedArchaeology.PotItem((SuppliedArchaeology.Pot) block);
            default:
                return null;
        }
    }

    /** {@link #item}'s answer for a block with no item of its own. */
    public static final Item NO_ITEM = new Item();

    /** @return the floor block a wall sign drops and picks as (its item is the floor sign's), or null */
    @Nullable
    public static String floorOf(SuppliedTable.Row row) {
        return "wall_sign".equals(row.shape) || "wall_hanging_sign".equals(row.shape) ? row.drop : null;
    }

    /**
     * Tile data for properties a structure's state has that 1.12.2's block keeps in its tile (as the owner does): a
     * hanging sign's {@code attached}, a hive's {@code honey_level}.
     */
    @Nullable
    public static NBTTagCompound tileFromProps(Block block, Map<String, String> props) {
        if (block instanceof SuppliedSigns.Ceiling && props.containsKey("attached")) {
            NBTTagCompound t = new NBTTagCompound();
            t.setBoolean("Attached", "true".equals(props.get("attached")));
            return t;
        }
        if (block instanceof SuppliedFurniture.Hive && props.containsKey("honey_level")) {
            NBTTagCompound t = new NBTTagCompound();
            try {
                t.setInteger("HoneyLevel", Integer.parseInt(props.get("honey_level")));
            } catch (NumberFormatException e) {
                return null;
            }
            return t;
        }
        return null;
    }

    // ---- tile ids

    /** Every one of Core's tile classes under its id, in every game, once. */
    public static synchronized void registerTiles() {
        if (registered) {
            return;
        }
        registered = true;
        for (Kind k : KINDS.values()) {
            GameRegistry.registerTileEntity(k.tile, k.core);
        }
    }

    /** At load complete, when every mod's tiles are in: which saved ids load as which ({@link TileIds}). */
    public static void renames() {
        RegistryNamespaced<ResourceLocation, Class<? extends TileEntity>> reg = registry();
        Map<Kind, Boolean> supplies = new LinkedHashMap<Kind, Boolean>();
        for (Map.Entry<String, Block> e : SuppliedBlocks.blocks().entrySet()) {
            SuppliedTable.Row row = SuppliedTable.rows().get(e.getKey());
            Kind k = row == null ? null : kindOf(row);
            if (k != null) {
                supplies.put(k, Boolean.TRUE);
            }
        }
        List<String> log = new ArrayList<String>();
        for (Kind k : KINDS.values()) {
            if (BackportCore.MOD_ID.equals(k.owner.getNamespace())) {
                continue;
            }
            boolean ownerTile = Loader.isModLoaded(k.owner.getNamespace()) && reg != null && reg.getObject(k.owner) != null
                    && reg.getObject(k.owner) != k.tile;
            if (!ownerTile) {
                TileIds.put(k.owner, k.core);
                log.add(k.owner + " > Core's");
            } else if (!supplies.containsKey(k)) {
                TileIds.put(k.core, k.owner);
                log.add("Core's > " + k.owner);
                if (k.tile == SuppliedArchaeology.PotTile.class) {
                    TileIds.fix(k.owner, ModernTileData::sherds);
                } else if (k.tile == SuppliedFurniture.HiveTile.class) {
                    TileIds.fix(k.owner, ModernTileData::beeIds);
                }
            }
        }
        BackportCore.LOGGER.debug("Supplied tiles: {}", log);
    }

    @Nullable
    private static RegistryNamespaced<ResourceLocation, Class<? extends TileEntity>> registry() {
        try {
            return ObfuscationReflectionHelper.getPrivateValue(TileEntity.class, null, "field_190562_f");
        } catch (RuntimeException e) {
            return null;
        }
    }
}
