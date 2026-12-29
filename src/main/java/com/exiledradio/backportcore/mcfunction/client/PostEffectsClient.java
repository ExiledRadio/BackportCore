package com.exiledradio.backportcore.mcfunction.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.PackItems;
import com.exiledradio.backportcore.client.posteffect.CoreShaders;
import com.exiledradio.backportcore.client.posteffect.OutlineChain;
import com.exiledradio.backportcore.client.posteffect.PackEffects;
import com.exiledradio.backportcore.datapack.client.LoreText;
import com.exiledradio.backportcore.mcfunction.PostEffects;
import com.exiledradio.backportcore.worn.client.GearLayer;
import com.exiledradio.backportcore.worn.client.WornEquipment;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Post effects on the client: 26.4's {@code LocalPlayer.setActivePostEffects} and {@code GameRenderer}'s
 * {@code requestedPostEffects}. Each frame with a world, after the hand and the outlines and before the GUI (patch P193),
 * every one of these is drawn, one on top of the other:
 * <ol>
 * <li>{@code minecraft:end_of_frame}, when a resource pack has it;</li>
 * <li>the player's ({@code /posteffect}), in order of adding;</li>
 * <li>the spectated creeper's, spider's or enderman's: 1.12.2's own shader, as ever after Core's, or a resource pack's
 * {@code post_effect} file of that name. F4 hides this one only.</li>
 * </ol>
 * An id is a resource pack's {@code post_effect} file ({@link PackEffects}), else vanilla's, else one of
 * {@link PostEffects#SHADERS} (Core's stand-ins for a pack whose resources are not here). One that does not exist or does
 * not work is warned about once and skipped until the next resource reload, as {@code failedPostEffects}.
 */
public final class PostEffectsClient {

    private static final String END_OF_FRAME = "minecraft:end_of_frame";

    /** What the server last sent ({@code LocalPlayer.postEffects}). */
    static List<String> active = Collections.emptyList();
    /** Skipped until the next resource reload. */
    static final Set<String> FAILED = new HashSet<String>();
    /** The ids drawn last frame ({@code appliedPostEffects}). */
    static volatile List<String> applied = Collections.emptyList();

    /** Stand-ins in use: 1.12.2's shader groups. */
    private static final Map<String, ShaderGroup> GROUPS = new HashMap<String, ShaderGroup>();
    private static int groupWidth;
    private static int groupHeight;
    /** The spectated mob whose 1.12.2 shader gave way to a pack's, and the pack's. */
    private static Entity spectated;
    private static String spectatedEffect;
    private static boolean reflected = true;
    private static List<String> sent = Collections.emptyList();

    /** {@code getAppliedPostEffects}: F3's "Post Effects". */
    public static List<String> applied() {
        return applied;
    }

    private PostEffectsClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new PostEffectsClient());
        CoreShaders.init();
        MinecraftForge.EVENT_BUS.register(PackItems.class);
        MinecraftForge.EVENT_BUS.register(LoreText.class);
        MinecraftForge.EVENT_BUS.register(new WornEquipment());
        MinecraftForge.EVENT_BUS.register(new GearLayer.Events());
        PostEffects.setClient(ids -> {
            List<String> copy = new ArrayList<String>(ids);
            Minecraft.getMinecraft().addScheduledTask(() -> active = copy);
        });
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager())
                    .registerReloadListener((IResourceManagerReloadListener) manager -> reload());
        }
    }

    /** Shaders and effects are read again: resources changed, or vanilla's shader files came. */
    public static void reload() {
        FAILED.clear();
        PackEffects.clear();
        CoreShaders.reload();
        groups();
        spectated = null;
        sent = Collections.emptyList();
    }

    private static void groups() {
        for (ShaderGroup g : GROUPS.values()) {
            g.deleteShaderGroup();
        }
        GROUPS.clear();
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        OutlineChain.install(mc);
        if (mc.world == null || mc.player == null) {
            active = Collections.emptyList();
            applied = Collections.emptyList();
            spectated = null;
            return;
        }
        // The server suggests what this client can draw, as 26.4's own client does.
        if (sent.isEmpty() && mc.player.ticksExisted > 20) {
            List<String> ids = new ArrayList<String>(PackEffects.ids());
            for (String id : PostEffects.SHADERS.keySet()) {
                if (!ids.contains(id) && id.startsWith("minecraft:")) {
                    ids.add(id);
                }
            }
            sent = ids;
            PostEffects.available(ids);
        }
    }

    @SubscribeEvent
    public void left(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            active = Collections.emptyList();
            sent = Collections.emptyList();
        });
    }

    /** {@code requestedPostEffects} without the failed ones. */
    private static List<String> requested(Minecraft mc) {
        List<String> out = new ArrayList<String>();
        if (PackEffects.inPack(END_OF_FRAME)) {
            out.add(END_OF_FRAME);
        }
        out.addAll(active);
        if (spectatedEffect != null && spectated != null && mc.getRenderViewEntity() == spectated && useShader(mc.entityRenderer)) {
            out.add(spectatedEffect);
        }
        out.removeAll(FAILED);
        return out;
    }

    /** The world's depth, for effects that read it: 1.12.2 clears it for the hand right after this event. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void worldDrawn(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && OpenGlHelper.shadersSupported && OpenGlHelper.isFramebufferEnabled()) {
            for (String id : requested(mc)) {
                if (PackEffects.usesDepth(id)) {
                    PackEffects.captureDepth();
                    return;
                }
            }
        }
    }

    /** P193, every frame with a world. */
    public static void draw() {
        CoreShaders.worldDone();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            return;
        }
        try {
            spectate(mc);
            List<String> ids = requested(mc);
            if (ids.isEmpty() && applied.isEmpty()) {
                return;
            }
            List<String> drawn = new ArrayList<String>();
            if (!OpenGlHelper.shadersSupported || !OpenGlHelper.isFramebufferEnabled()) {
                for (String id : ids) {
                    BackportCore.LOGGER.warn("Post effect {}: this game draws without framebuffers (Video Settings, or the driver), so it does not show", id);
                    FAILED.add(id);
                }
                ids = Collections.emptyList();
            }
            if (!GROUPS.isEmpty() && (groupWidth != mc.displayWidth || groupHeight != mc.displayHeight)) {
                groups();
            }
            for (String id : ids) {
                if (one(mc, id)) {
                    drawn.add(id);
                } else {
                    FAILED.add(id);
                }
            }
            for (String id : applied) {
                if (!drawn.contains(id)) {
                    PackEffects.closeTargets(id);
                    ShaderGroup g = GROUPS.remove(id);
                    if (g != null) {
                        g.deleteShaderGroup();
                    }
                }
            }
            applied = drawn;
        } finally {
            PackEffects.endFrame();
        }
    }

    private static boolean one(Minecraft mc, String id) {
        if (PackEffects.exists(id)) {
            if (PackEffects.draw(id)) {
                return true;
            }
        } else if (!PostEffects.SHADERS.containsKey(id)) {
            BackportCore.LOGGER.warn("Requested post effect does not exist: {}", id);
            return false;
        }
        ShaderGroup g = GROUPS.get(id);
        if (g == null) {
            g = load(mc, id);
            if (g == null) {
                return false;
            }
            GROUPS.put(id, g);
        }
        GlStateManager.matrixMode(5890);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        g.render(mc.getRenderPartialTicks());
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(5888);
        mc.getFramebuffer().bindFramebuffer(true);
        return true;
    }

    /** The id's first 1.12.2 stand-in that works, or null. */
    private static ShaderGroup load(Minecraft mc, String id) {
        String[] shaders = PostEffects.SHADERS.get(id);
        if (shaders == null || shaders.length == 0) {
            return null;
        }
        for (String s : shaders) {
            ResourceLocation shader = new ResourceLocation(s);
            try (IResource ignored = mc.getResourceManager().getResource(shader)) {
                ShaderGroup g = new ShaderGroup(mc.getTextureManager(), mc.getResourceManager(), mc.getFramebuffer(), shader);
                g.createBindFramebuffers(mc.displayWidth, mc.displayHeight);
                groupWidth = mc.displayWidth;
                groupHeight = mc.displayHeight;
                BackportCore.LOGGER.info("Post effect {}: {}", id, shader);
                return g;
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.info("Post effect {}: {} did not load ({})", id, shader, e.toString());
            }
        }
        BackportCore.LOGGER.warn("Failed to load post effect {}", id);
        return null;
    }

    /** {@code checkEntityPostEffect}: a pack's own creeper, spider or invert file for the spectated mob. */
    private static void spectate(Minecraft mc) {
        Entity e = mc.getRenderViewEntity();
        if (spectated != null && e != spectated) {
            spectated = null;
        }
        EntityRenderer r = mc.entityRenderer;
        if (r.getShaderGroup() == null || e == null || e == mc.player) {
            return;
        }
        String id = e instanceof EntityCreeper ? "minecraft:creeper" : e instanceof EntitySpider ? "minecraft:spider"
                : e instanceof EntityEnderman ? "minecraft:invert" : null;
        if (id != null && PackEffects.inPack(id) && !FAILED.contains(id)) {
            r.stopUseShader();
            spectated = e;
            spectatedEffect = id;
        }
    }

    /** F4 ({@code spectatedEntityEffectActive}). */
    private static boolean useShader(EntityRenderer r) {
        if (reflected) {
            try {
                return Boolean.TRUE.equals(ObfuscationReflectionHelper.getPrivateValue(EntityRenderer.class, r, "field_175083_ad"));
            } catch (RuntimeException e) {
                reflected = false;
            }
        }
        return true;
    }
}
