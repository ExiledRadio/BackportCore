package com.exiledradio.backportcore.mcfunction.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.mcfunction.PostEffects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * {@code /posteffect} on the client: 26.3's {@code LocalPlayer.setActivePostEffects} and the part of
 * {@code GameRenderer} that draws them, on 1.12.2's {@code EntityRenderer}, which holds one shader group.
 * <ul>
 * <li>26.3 draws every requested effect in turn (the player's, in order of adding, then the spectated mob's). Here only
 * one can show: the most recently added one that loads, the one 26.3 draws last of the player's. Removing it brings
 * back the one before.</li>
 * <li>A shader group Core did not load (1.12.2's own for a spectated creeper, spider or enderman, or another mod's)
 * is left alone and wins: 26.3 draws the spectated mob's effect after the player's. Core's comes back once the slot is
 * free (1.12.2 also drops the group on F5 and on a resource reload; it is loaded again the next tick).</li>
 * <li>Each id goes through {@link PostEffects#SHADERS}; an id with no entry loads {@code ns:shaders/post/path.json} if
 * a resource pack has one. An id that loads nothing is warned about once and skipped until the next resource reload,
 * as 26.3's {@code failedPostEffects}.</li>
 * <li>F4 is 1.12.2's shader on/off key: it hides Core's effect too, until the effect changes.</li>
 * </ul>
 */
public final class PostEffectsClient {

    /** What the server last sent ({@code LocalPlayer.postEffects}). */
    static List<String> active = Collections.emptyList();
    /** Ids that loaded nothing, until the next resource reload. */
    static final Set<String> FAILED = new HashSet<String>();
    /** The group Core loaded, while it is still the renderer's. */
    static ShaderGroup ours;
    static String oursId;

    private PostEffectsClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new PostEffectsClient());
        PostEffects.client = ids -> {
            List<String> copy = new ArrayList<String>(ids);
            Minecraft.getMinecraft().addScheduledTask(() -> {
                active = copy;
                update();
            });
        };
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager())
                    .registerReloadListener((IResourceManagerReloadListener) manager -> FAILED.clear());
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            update();
        }
    }

    static void update() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityRenderer r = mc.entityRenderer;
        if (r == null) {
            return;
        }
        ShaderGroup current = r.getShaderGroup();
        if (ours != null && current != ours) {
            // Replaced or dropped by 1.12.2 (F5, spectating, a reload) or another mod: no longer Core's to delete.
            ours = null;
            oursId = null;
        }
        if (mc.world == null || mc.player == null) {
            if (!active.isEmpty()) {
                active = Collections.emptyList();
            }
            stop(r);
            return;
        }
        if (current != null && current != ours) {
            return;
        }
        if (!OpenGlHelper.shadersSupported) {
            stop(r);
            return;
        }
        for (int i = active.size() - 1; i >= 0; i--) {
            String id = active.get(i);
            if (FAILED.contains(id)) {
                continue;
            }
            if (id.equals(oursId)) {
                return;
            }
            stop(r);
            if (load(r, id)) {
                return;
            }
            FAILED.add(id);
        }
        stop(r);
    }

    private static void stop(EntityRenderer r) {
        if (ours != null && r.getShaderGroup() == ours) {
            r.stopUseShader();
        }
        ours = null;
        oursId = null;
    }

    /** Loads the id's first 1.12.2 shader that works; false (with 26.3's warning) when none does. */
    private static boolean load(EntityRenderer r, String id) {
        List<ResourceLocation> shaders = shaders(id);
        if (shaders.isEmpty()) {
            BackportCore.LOGGER.warn("Requested post effect does not exist: {}", id);
            return false;
        }
        for (ResourceLocation shader : shaders) {
            try {
                r.loadShader(shader);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Post effect {}: {} did not load", id, shader, e);
                continue;
            }
            if (r.getShaderGroup() != null) {
                ours = r.getShaderGroup();
                oursId = id;
                BackportCore.LOGGER.info("Post effect {}: {}", id, shader);
                return true;
            }
            BackportCore.LOGGER.info("Post effect {}: {} did not load, trying the next", id, shader);
        }
        BackportCore.LOGGER.warn("Failed to load post effect {} ({})", id, shaders);
        return false;
    }

    static List<ResourceLocation> shaders(String id) {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        String[] mapped = PostEffects.SHADERS.get(id);
        if (mapped != null) {
            for (String s : mapped) {
                out.add(new ResourceLocation(s));
            }
            return out;
        }
        int colon = id.indexOf(':');
        ResourceLocation own = new ResourceLocation(colon < 0 ? "minecraft" : id.substring(0, colon),
                "shaders/post/" + id.substring(colon + 1) + ".json");
        try (IResource ignored = Minecraft.getMinecraft().getResourceManager().getResource(own)) {
            out.add(own);
        } catch (IOException | RuntimeException e) {
            // No such shader: nothing to load.
        }
        return out;
    }
}
