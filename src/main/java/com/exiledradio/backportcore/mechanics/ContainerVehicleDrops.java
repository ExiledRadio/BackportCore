package com.exiledradio.backportcore.mechanics;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecartContainer;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 26.4 Release Candidate 1's {@code ContainerEntity.chestVehicleRemoved} (MC-312690): chest and hopper minecarts and
 * chest boats drop their contents when removed for good only while {@code doEntityDrops} is on. 1.12.2's
 * {@code EntityMinecartContainer.setDead} drops them regardless (only {@code killMinecart} checks the rule), so each
 * container minecart's {@code dropContentsWhenDead} follows the rule: set as it joins a world and again when the rule
 * changes. Core's chest boat asks {@link #drops} itself. Server only; with a 26.4 backport installed.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class ContainerVehicleDrops {

    /** Each world's {@code doEntityDrops} as last applied. */
    private static final Map<World, Boolean> APPLIED = new WeakHashMap<World, Boolean>();

    private ContainerVehicleDrops() {
    }

    /** Whether a container vehicle removed for good in this world drops its contents. */
    public static boolean drops(World world) {
        return !active() || world.getGameRules().getBoolean("doEntityDrops");
    }

    private static boolean active() {
        return Presentation.installedNewest().isAtLeast("26.4");
    }

    @SubscribeEvent
    public static void join(EntityJoinWorldEvent event) {
        if (!event.getWorld().isRemote && event.getEntity() instanceof EntityMinecartContainer && active()) {
            ((EntityMinecartContainer) event.getEntity()).setDropItemsWhenDead(drops(event.getWorld()));
        }
    }

    @SubscribeEvent
    public static void worldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote || !active()) {
            return;
        }
        boolean drops = drops(event.world);
        Boolean applied = APPLIED.put(event.world, drops);
        if (applied == null || applied != drops) {
            for (Entity entity : event.world.loadedEntityList) {
                if (entity instanceof EntityMinecartContainer && !entity.isDead) {
                    ((EntityMinecartContainer) entity).setDropItemsWhenDead(drops);
                }
            }
        }
    }
}
