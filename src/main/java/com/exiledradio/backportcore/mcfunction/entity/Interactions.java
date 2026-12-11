package com.exiledradio.backportcore.mcfunction.entity;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;

/**
 * Registers {@code backportcore:interaction} (Core's entity id 30), which today's {@code minecraft:interaction} names
 * resolve to. Always registered, as a world's interactions must load wherever they were saved.
 *
 * @since 1.9.0
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class Interactions {

    public static final ResourceLocation ID = new ResourceLocation(BackportCore.MOD_ID, "interaction");

    private Interactions() {
    }

    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().register(EntityEntryBuilder.create()
                .entity(EntityInteraction.class)
                .id(ID, 30)
                .name(BackportCore.MOD_ID + ".interaction")
                .tracker(10, 20, false)
                .build());
    }
}
