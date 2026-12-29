package com.example.backportexample;

import com.exiledradio.backportcore.waterlog.WaterloggingEvent;

import net.minecraft.init.Blocks;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Core's events for water going into a block and out of it. This one keeps buckets from filling chests. */
@Mod.EventBusSubscriber(modid = ExampleMod.MOD_ID)
public final class ExampleWater {

    private ExampleWater() {
    }

    @SubscribeEvent
    public static void fill(WaterloggingEvent.Fill event) {
        if (event.getState().getBlock() == Blocks.CHEST) {
            event.setCanceled(true);
        }
    }
}
