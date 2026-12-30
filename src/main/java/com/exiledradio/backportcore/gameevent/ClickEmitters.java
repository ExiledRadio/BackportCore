package com.exiledradio.backportcore.gameevent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockJukebox;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAreaEffectCloud;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.effect.EntityWeatherEffect;
import net.minecraft.entity.item.EntityEnderEye;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityFireworkRocket;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityEvokerFangs;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemArmorStand;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBoat;
import net.minecraft.item.ItemEndCrystal;
import net.minecraft.item.ItemHangingEntity;
import net.minecraft.item.ItemMinecart;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Game events of what a player's right-click did, found by comparing the clicked blocks with themselves at the end of the tick,
 * and of the containers it opened. {@link GameEventEmitters} lists them all.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class ClickEmitters {

    /** Per player: the last block they right-clicked, for container events. */
    private static final Map<EntityPlayer, BlockPos> LAST_CLICK = Collections.synchronizedMap(new WeakHashMap<EntityPlayer, BlockPos>());
    /** Right-clicked blocks this tick, compared at the tick's end. */
    private static final List<Click> CLICKS = new ArrayList<Click>();
    /** Entities that joined a world this tick and may have been placed by a used item (a cushion, a modded boat). */
    private static final List<Entity> JOINED = new ArrayList<Entity>();
    /** Items a backport adds that place an entity when used (its boats): their use is {@code entity_place}. */
    private static final List<Predicate<ItemStack>> ENTITY_PLACERS = new CopyOnWriteArrayList<Predicate<ItemStack>>();

    private ClickEmitters() {
    }

    /** Adds a backport's entity-placing items (boats and the like, the ones vanilla's classes don't cover). */
    static void addEntityPlacer(Predicate<ItemStack> items) {
        ENTITY_PLACERS.add(items);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        World world = event.getWorld();
        if (world.isRemote || event.isCanceled() || !GameEvents.active()) {
            return;
        }
        BlockPos pos = event.getPos();
        CLICKS.add(new Click(world, event.getEntityPlayer(), pos, world.getBlockState(pos), event.getItemStack()));
        LAST_CLICK.put(event.getEntityPlayer(), pos);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getWorld().isRemote && !event.isCanceled() && GameEvents.active() && placesEntity(event.getItemStack())) {
            EntityPlayer p = event.getEntityPlayer();
            CLICKS.add(new Click(event.getWorld(), p, new BlockPos(p), event.getWorld().getBlockState(new BlockPos(p)), event.getItemStack()));
        }
    }

    @SubscribeEvent
    public static void containerOpen(PlayerContainerEvent.Open event) {
        EntityPlayer p = event.getEntityPlayer();
        if (!p.world.isRemote) {
            containerEvent(p, GameEvent.CONTAINER_OPEN);
        }
    }

    @SubscribeEvent
    public static void containerClose(PlayerContainerEvent.Close event) {
        EntityPlayer p = event.getEntityPlayer();
        if (!p.world.isRemote && event.getContainer() != p.inventoryContainer) {
            containerEvent(p, GameEvent.CONTAINER_CLOSE);
        }
    }

    /** An entity joined the world: a used item may have placed it. */
    static void entityJoined(Entity e) {
        if (placeable(e)) {
            JOINED.add(e);
        }
    }

    /** Compares the tick's right-clicked blocks with themselves. */
    static void settle() {
        List<Entity> joined = new ArrayList<Entity>(JOINED);
        JOINED.clear();
        if (CLICKS.isEmpty()) {
            return;
        }
        List<Click> clicks = new ArrayList<Click>(CLICKS);
        CLICKS.clear();
        Set<BlockPos> done = new HashSet<BlockPos>();
        for (Click c : clicks) {
            IBlockState now = c.world.getBlockState(c.pos);
            boolean used = c.used() || c.player.capabilities.isCreativeMode;
            if (placesEntity(c.heldCopy) && used) {
                GameEventEmitters.emit(c.world, GameEvent.ENTITY_PLACE, new Vec3d(c.pos).add(0.5D, 1.0D, 0.5D), c.player, null);
                continue;
            }
            if (c.heldCopy.getItem() == Items.ENDER_EYE) {
                continue; // an eye into an end portal frame is not heard (1.19's EnderEyeItem posts nothing)
            }
            if (isBoneMeal(c.heldCopy)) {
                // 1.20.2's BoneMealItem.useOn: item_interact_finish from the player; the plant itself grows silently
                // (1.19 posts nothing).
                if ((c.used() || c.player.capabilities.isCreativeMode && now != c.before) && GameEvents.isAtLeast("1.20")) {
                    GameEventEmitters.emit(c.world, GameEvent.ITEM_INTERACT_FINISH, GameEventEmitters.at(c.player), c.player, null);
                }
                continue;
            }
            if (used && !(c.heldCopy.getItem() instanceof ItemBlock)) {
                Entity placed = placedNear(joined, c);
                if (placed != null) {
                    // An item placing an entity its class does not tell (a cushion, another mod's boat).
                    joined.remove(placed);
                    GameEventEmitters.emit(c.world, GameEvent.ENTITY_PLACE, GameEventEmitters.at(placed), c.player, null);
                    continue;
                }
            }
            if (now == c.before || BlockEmitters.wasHandled(c.world, c.pos) || !done.add(c.pos)) {
                continue; // unchanged, or a place or break event (or the mod itself) already posted it
            }
            if (now.getBlock() != c.before.getBlock()) {
                // Placed or broken: Forge's own events covered it. Otherwise one block became another in place,
                // which 1.19 posts as a block change: stripping a log, tilling, making a path, a daylight detector.
                if (swapped(c, now)) {
                    GameEvents.emit(c.world, GameEvent.BLOCK_CHANGE, c.pos, GameEventContext.of(c.player, now));
                }
                continue;
            }
            GameEvent event2 = changeEvent(c.before, now);
            if (event2 != null) {
                GameEvents.emit(c.world, event2, c.pos, GameEventContext.of(c.player, now));
            }
        }
    }

    /** @return true if a right-click turned one block into another in place, with no place or break event */
    private static boolean swapped(Click c, IBlockState now) {
        Material before = c.before.getMaterial();
        Material after = now.getMaterial();
        return before != Material.AIR && after != Material.AIR && !before.isLiquid() && !after.isLiquid();
    }

    private static boolean isBoneMeal(ItemStack stack) {
        return stack.getItem() == Items.DYE && EnumDyeColor.byDyeDamage(stack.getMetadata())
                == EnumDyeColor.WHITE;
    }

    private static boolean placesEntity(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ItemBoat || stack.getItem() instanceof ItemMinecart
                || stack.getItem() instanceof ItemArmorStand || stack.getItem() instanceof ItemHangingEntity
                || stack.getItem() instanceof ItemEndCrystal || stack.getItem() instanceof ItemMonsterPlacer
                || placedByBackport(stack));
    }

    private static boolean placedByBackport(ItemStack stack) {
        for (Predicate<ItemStack> p : ENTITY_PLACERS) {
            if (p.test(stack)) {
                return true;
            }
        }
        return false;
    }

    /** @return an entity that joined this tick next to the clicked face, or null */
    private static Entity placedNear(List<Entity> joined, Click c) {
        Vec3d center = new Vec3d(c.pos).add(0.5D, 0.5D, 0.5D);
        for (Entity e : joined) {
            if (e.world == c.world && !e.isDead && e.getDistanceSq(center.x, center.y, center.z) <= 4.0D) {
                return e;
            }
        }
        return null;
    }

    /** Entities that a used item may have placed: none of the kinds that come from anything else. */
    private static boolean placeable(Entity e) {
        return !(e instanceof EntityLivingBase) && !(e instanceof EntityItem) && !(e instanceof EntityXPOrb)
                && !(e instanceof IProjectile) && !(e instanceof EntityWeatherEffect)
                && !(e instanceof EntityFallingBlock) && !(e instanceof EntityTNTPrimed) && !(e instanceof EntityFireworkRocket)
                && !(e instanceof EntityEnderEye) && !(e instanceof EntityFishHook) && !(e instanceof EntityAreaEffectCloud)
                && !(e instanceof EntityLeashKnot) && !(e instanceof EntityEvokerFangs);
    }

    /** @return what a player's right-click that changed a block's state is, as 1.19 names it */
    private static GameEvent changeEvent(IBlockState before, IBlockState now) {
        Block block = now.getBlock();
        if (block instanceof BlockDoor || block instanceof BlockTrapDoor || block instanceof BlockFenceGate) {
            Boolean open = bool(now, "open");
            if (open != null && !open.equals(bool(before, "open"))) {
                return open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE;
            }
        }
        if (block instanceof BlockButton || block instanceof BlockLever) {
            Boolean powered = bool(now, "powered");
            if (powered != null && !powered.equals(bool(before, "powered"))) {
                return powered ? GameEvent.BLOCK_ACTIVATE : GameEvent.BLOCK_DEACTIVATE;
            }
        }
        if (block instanceof BlockJukebox) {
            return now.getValue(BlockJukebox.HAS_RECORD) ? GameEvent.JUKEBOX_PLAY : GameEvent.JUKEBOX_STOP_PLAY;
        }
        return GameEvent.BLOCK_CHANGE;
    }

    private static Boolean bool(IBlockState state, String name) {
        for (IProperty<?> p : state.getPropertyKeys()) {
            if (p instanceof PropertyBool && p.getName().equals(name)) {
                return state.getValue((PropertyBool) p);
            }
        }
        return null;
    }

    private static void containerEvent(EntityPlayer p, GameEvent event) {
        BlockPos clicked = LAST_CLICK.get(p);
        TileEntity tile = clicked != null && clicked.distanceSq(p.getPosition()) < 100 ? p.world.getTileEntity(clicked) : null;
        if (tile != null) {
            GameEvents.emit(p.world, event, clicked, GameEventContext.of(p, p.world.getBlockState(clicked)));
        } else {
            GameEventEmitters.emit(p.world, event, GameEventEmitters.at(p), p, null);
        }
    }

    private static final class Click {
        final World world;
        final EntityPlayer player;
        final BlockPos pos;
        final IBlockState before;
        final ItemStack held;
        /** The held stack as clicked: a stack used up by the click reads as air afterwards. */
        final ItemStack heldCopy;
        final int heldCount;

        Click(World world, EntityPlayer player, BlockPos pos, IBlockState before, ItemStack held) {
            this.world = world;
            this.player = player;
            this.pos = pos;
            this.before = before;
            this.held = held;
            this.heldCopy = held.copy();
            this.heldCount = held.getCount();
        }

        boolean used() {
            return this.held.getCount() < this.heldCount;
        }
    }
}
