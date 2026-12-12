package com.exiledradio.backportcore.entity;

import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Iron golems step up a whole block, as today's do (their {@code step_height} is 1). 1.12.2's 0.6 made them jump at
 * every block, and in water the jump ended before it cleared one: they could not walk out (see {@link WaterFloorPath}).
 *
 * @since 1.9.0
 */
public final class GolemStep {

    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (event.getEntity() instanceof EntityIronGolem && event.getEntity().stepHeight < 1.0F) {
            event.getEntity().stepHeight = 1.0F;
        }
    }
}
