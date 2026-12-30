package com.exiledradio.backportcore.entity;

import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.common.base.Predicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Item frames and paintings as today's game has them, for structures and commands written for it. The hooks are patch
 * P191's ({@code asm.ItemFrameTransformer}). Since 1.9.0.
 *
 * <ul>
 *   <li>{@link #toLegacy}: today's {@code Facing} (a frame's is an index of six sides, 1.12.2's of four),
 *       {@code block_pos} and painting {@code variant} in 1.12.2's terms;</li>
 *   <li>an item frame may share its place with one that faces another way, as on two sides of a corner; 1.12.2
 *       dropped both;</li>
 *   <li>frames keep {@code Invisible} (1.16: only the item is drawn) and {@code Fixed} (1.16: needs no wall, and only
 *       creative players change or break it).</li>
 * </ul>
 */
public final class HangingRules {

    /** Update Aquatic Backport's frame for floors and ceilings: its {@code Facing} is today's. */
    private static final ResourceLocation FLOOR_FRAME = new ResourceLocation(ModIds.UPDATE_AQUATIC, "item_frame");
    private static final ResourceLocation MODERN_PAINTING = new ResourceLocation(ModIds.TRICKY_TRIALS, "painting");
    private static final String FIXED = "BackportCoreFixed";

    private static boolean frame(String id) {
        return "minecraft:item_frame".equals(id) || "minecraft:glow_item_frame".equals(id);
    }

    /** @return true for today's id of an entity {@link #toLegacy} reads */
    public static boolean handles(String id) {
        return frame(id) || "minecraft:painting".equals(id);
    }

    /**
     * Puts what a frame or painting hangs on into 1.12.2's terms.
     *
     * @param id     today's entity id, with its namespace
     * @param modern today's data
     * @param out    the same in 1.12.2's form, its {@code id} set; changed in place
     * @return false if nothing installed can hang there: a frame on a floor without Update Aquatic Backport
     */
    public static boolean toLegacy(String id, NBTTagCompound modern, NBTTagCompound out) {
        if (modern.hasKey("block_pos", 11) && modern.getIntArray("block_pos").length == 3) {
            int[] at = modern.getIntArray("block_pos");
            out.setInteger("TileX", at[0]);
            out.setInteger("TileY", at[1]);
            out.setInteger("TileZ", at[2]);
            out.removeTag("block_pos");
        }
        if (frame(id)) {
            if (!modern.hasKey("Facing", 99)) {
                return true;
            }
            EnumFacing facing = EnumFacing.byIndex(modern.getByte("Facing"));
            if (facing.getAxis().isHorizontal()) {
                out.setByte("Facing", (byte) facing.getHorizontalIndex());
                return true;
            }
            if (!ForgeRegistries.ENTITIES.containsKey(FLOOR_FRAME)) {
                return false;
            }
            out.setString("id", FLOOR_FRAME.toString());
            out.setByte("Facing", (byte) facing.getIndex());
            return true;
        }
        if ("minecraft:painting".equals(id)) {
            // Four sides in both; 1.17 changed the tag's name.
            if (modern.hasKey("facing", 99)) {
                out.setByte("Facing", modern.getByte("facing"));
                out.removeTag("facing");
            }
            String variant = modern.getString(modern.hasKey("variant", 8) ? "variant" : "Motive");
            if (!variant.isEmpty()) {
                String full = ResourceIds.full(variant);
                for (EntityPainting.EnumArt art : EntityPainting.EnumArt.values()) {
                    if (full.equals(variant(art.title))) {
                        out.setString("Motive", art.title);
                        out.removeTag("variant");
                        return true;
                    }
                }
                if (ForgeRegistries.ENTITIES.containsKey(MODERN_PAINTING)) {
                    out.setString("id", MODERN_PAINTING.toString());
                    out.setString("variant", full);
                    out.removeTag("Motive");
                }
            }
        }
        return true;
    }

    /** @return today's id of 1.12.2's painting {@code Motive} ({@code SkullAndRoses}) */
    public static String variant(String motive) {
        return "minecraft:" + motive.replaceAll("(?<=.)([A-Z])", "_$1").toLowerCase(Locale.ROOT);
    }

    /** What {@code /data merge} and the like write to a frame or painting in the world. */
    public static void write(Entity e, NBTTagCompound modern, NBTTagCompound now, NBTTagCompound legacy) {
        if (e instanceof EntityItemFrame) {
            EnumFacing facing = EnumFacing.byIndex(modern.getByte("Facing"));
            boolean floor = FLOOR_FRAME.equals(EntityList.getKey(e));
            if (floor || facing.getAxis().isHorizontal()) {
                legacy.setByte("Facing", (byte) (floor ? facing.getIndex() : facing.getHorizontalIndex()));
            } else {
                legacy.setByte("Facing", now.getByte("Facing"));
            }
        } else if (e instanceof EntityPainting) {
            toLegacy("minecraft:painting", modern, legacy);
        }
    }

    /** @return the side a frame or painting's 1.12.2 data says it faces */
    public static EnumFacing facing(NBTTagCompound legacy) {
        byte b = legacy.getByte("Facing");
        return FLOOR_FRAME.toString().equals(legacy.getString("id")) ? EnumFacing.byIndex(b) : EnumFacing.byHorizontalIndex(b);
    }

    public static void setFacing(NBTTagCompound legacy, EnumFacing facing) {
        legacy.setByte("Facing", (byte) (FLOOR_FRAME.toString().equals(legacy.getString("id")) ? facing.getIndex()
                : facing.getHorizontalIndex()));
    }

    // ---- P191

    /** In {@code EntityHanging.onValidSurface}, for {@code world.getEntitiesInAABBexcluding(hanging, box, any hanging)}. */
    public static List<Entity> inTheWay(World world, @Nullable Entity self, AxisAlignedBB box, @Nullable Predicate<? super Entity> hanging) {
        List<Entity> found = world.getEntitiesInAABBexcluding(self, box, hanging);
        if (found.isEmpty() || !(self instanceof EntityItemFrame)) {
            return found;
        }
        List<Entity> out = new ArrayList<Entity>();
        for (Entity e : found) {
            if (!(e instanceof EntityHanging) || ((EntityHanging) e).facingDirection == ((EntityHanging) self).facingDirection) {
                out.add(e);
            }
        }
        return out;
    }

    /** At the head of {@code onValidSurface}. */
    public static boolean isFixed(EntityHanging e) {
        return e instanceof EntityItemFrame && e.getEntityData().getBoolean(FIXED);
    }

    /** At the head of {@code EntityItemFrame.attackEntityFrom}. @return true if the frame takes no harm from this */
    public static boolean guarded(EntityItemFrame e, DamageSource source) {
        return isFixed(e) && !source.canHarmInCreative()
                && !(source.getTrueSource() instanceof EntityPlayer && ((EntityPlayer) source.getTrueSource()).capabilities.isCreativeMode);
    }

    public static void write(EntityItemFrame e, NBTTagCompound tag) {
        if (e.isInvisible()) {
            tag.setBoolean("Invisible", true);
        }
        if (isFixed(e)) {
            tag.setBoolean("Fixed", true);
        }
    }

    public static void read(EntityItemFrame e, NBTTagCompound tag) {
        e.setInvisible(tag.getBoolean("Invisible"));
        if (tag.getBoolean("Fixed")) {
            e.getEntityData().setBoolean(FIXED, true);
        } else {
            e.getEntityData().removeTag(FIXED);
        }
    }

    /** Today's renderer draws the item of an invisible frame on the wall itself, not on the frame's back. */
    public static float depth(float own, Entity e) {
        return e.isInvisible() ? 0.5F : own;
    }

    /** Today's fixed frame takes no item, gives none and does not turn it, for a creative player either. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof EntityItemFrame && isFixed((EntityItemFrame) event.getTarget())) {
            event.setCanceled(true);
        }
    }
}
