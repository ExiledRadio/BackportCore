package com.exiledradio.backportcore.mcfunction.entity.client;

import com.exiledradio.backportcore.mcfunction.entity.EntityInteraction;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.registry.RenderingRegistry;

import javax.annotation.Nullable;

/** An interaction draws nothing (F3+B shows its box). */
public final class InteractionClient {

    private InteractionClient() {
    }

    /** From Core's pre-init on a client. */
    public static void preInit() {
        RenderingRegistry.registerEntityRenderingHandler(EntityInteraction.class, Nothing::new);
    }

    private static final class Nothing extends Render<EntityInteraction> {
        Nothing(RenderManager manager) {
            super(manager);
        }

        @Override
        public void doRender(EntityInteraction entity, double x, double y, double z, float yaw, float partialTicks) {
        }

        @Nullable
        @Override
        protected ResourceLocation getEntityTexture(EntityInteraction entity) {
            return null;
        }
    }
}
