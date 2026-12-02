package com.exiledradio.backportcore.goat.client;

import com.exiledradio.backportcore.goat.EntityGoat;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.function.BiFunction;

/**
 * The goat's client half: its renderer, 1.17's model and texture. A backport may wrap it (Caves &amp; Cliffs draws its
 * 26.1 kids through {@link #setWrapper}), from its client pre-init; the renderer is made after every pre-init.
 */
@SideOnly(Side.CLIENT)
public final class GoatClient {

    @Nullable
    private static BiFunction<RenderManager, Render<EntityGoat>, Render<EntityGoat>> wrapper;

    private GoatClient() {
    }

    /** From Core's client pre-init. A renderer for an entity that is never registered costs nothing. */
    public static void preInit() {
        RenderingRegistry.registerEntityRenderingHandler(EntityGoat.class, manager -> {
            Render<EntityGoat> adult = new RenderGoat(manager);
            return wrapper == null ? adult : wrapper.apply(manager, adult);
        });
    }

    /** Wraps the goat's renderer, for a backport that draws more (kids); the last one set is used. */
    public static void setWrapper(@Nullable BiFunction<RenderManager, Render<EntityGoat>, Render<EntityGoat>> wrap) {
        wrapper = wrap;
    }
}
