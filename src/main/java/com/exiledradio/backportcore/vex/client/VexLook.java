package com.exiledradio.backportcore.vex.client;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.Level;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.TextureLayers;
import com.exiledradio.backportcore.client.modernpacks.ModernModels;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.util.BackportCheck;
import com.exiledradio.backportcore.util.ModOwner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderVex;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityVex;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The vex's newer look: 1.19.3's model and textures (22w45a; the same through 26.x, 1.19.4 changed only the charging
 * arms). Its 32x32 textures are in Core's 1.19 texture layer, which serves from a 1.19 look on with Core's modern
 * textures on. While the vex textures the game reads are those (Core's modern pack serves both from that layer; the
 * 1.14 layer's vex is 1.14's, laid out as 1.12.2's), vexes are drawn with
 * {@link ModernVexModel}, laid out for them; otherwise (textures off, an older look, a resource pack's own vex) vanilla's
 * renderer draws 1.12.2's model as before. Asked again on every resource load, which a look or textures change brings.
 *
 * <p>Vanilla's renderer stays in the render map: its drawing is cancelled at the start ({@link RenderLivingEvent.Pre},
 * highest priority) and the newer renderer draws instead; vanilla still draws the shadow. A vex another mod draws (its
 * own renderer in the map, or a layer of its own on vanilla's) is left to that mod with 1.12.2's model, and the 1.19.3
 * textures are withheld ({@link TextureLayers#withhold}): a "Backport check: vex look" line names the mod.
 */
@SideOnly(Side.CLIENT)
public final class VexLook {

    /** The version that remade the vex (22w45a). */
    public static final String VERSION = "1.19.3";
    /** The version whose charging arms follow the hands' items (1.19.4). */
    public static final String EMPTY_HANDS_POSE = "1.19.4";

    private static final List<String> FILES = Arrays.asList("assets/minecraft/textures/entity/illager/vex.png",
            "assets/minecraft/textures/entity/illager/vex_charging.png");
    private static final ResourceLocation[] TEXTURES = {new ResourceLocation("textures/entity/illager/vex.png"),
            new ResourceLocation("textures/entity/illager/vex_charging.png")};
    /** Vanilla's own layers on its vex renderer: 1.19.3's draws only the held items (its own layer). */
    private static final Set<String> VANILLA_LAYERS = new HashSet<String>(Arrays.asList(
            "net.minecraft.client.renderer.entity.layers.LayerCustomHead",
            "net.minecraft.client.renderer.entity.layers.LayerElytra",
            "net.minecraft.client.renderer.entity.layers.LayerHeldItem"));

    private static ModernVexRender modern;
    @Nullable
    private static String foreign;
    private static volatile boolean withheld;
    /** Whether Core's modern pack serves both vex textures, as of the last resource load. */
    private static volatile boolean served;
    private static boolean checked;
    private static int layerCount = -1;

    private VexLook() {
    }

    /** Client pre-init: the event, the texture hold and the resource-load check. */
    public static void preInit() {
        MinecraftForge.EVENT_BUS.register(new VexLook());
        TextureLayers.withhold(file -> withheld && FILES.contains(file));
        IResourceManager rm = Minecraft.getMinecraft().getResourceManager();
        if (rm instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) rm).registerReloadListener(VexLook::onReload);
        }
    }

    /** Load complete: every mod has put its renderers in the map. */
    public static void loadComplete() {
        modern = new ModernVexRender(Minecraft.getMinecraft().getRenderManager());
        refresh("at load complete");
        if (foreign == null) {
            // Vanilla's renderer draws vexes, so the newer model can: a modern pack's 1.19.3+ vex is served as it is.
            ModernModels.claim("entity/illager/vex");
            ModernModels.claim("entity/illager/vex_charging");
        }
        onReload(Minecraft.getMinecraft().getResourceManager());
    }

    /** @return true while vexes are drawn with 1.19.3's model: Core serves its textures and vanilla's renderer draws */
    public static boolean active() {
        return modern != null && served && foreign == null;
    }

    private static void onReload(IResourceManager rm) {
        // The 1.14 layer has a vex too (1.14's, laid out as 1.12.2's): only the 1.19 layer's fit the newer model.
        boolean all = true;
        for (int i = 0; i < TEXTURES.length; i++) {
            // A modern resource pack's 1.19.3+ vex (client.modernpacks.ModernModels) fits the newer model too.
            String path = TEXTURES[i].getPath();
            if (ModernModels.servedLater(rm,
                    path.substring("textures/".length(), path.length() - ".png".length()))) {
                continue;
            }
            TextureLayers.Layer layer = TextureLayers.layerFor(FILES.get(i), Presentation.newest(LookArea.TEXTURES));
            boolean ok = layer != null && layer.since != null && layer.since.isAtLeast("1.19");
            try (IResource r = rm.getResource(TEXTURES[i])) {
                ok &= (BackportCore.MOD_ID + ":modern").equals(r.getResourcePackName());
            } catch (Exception e) {
                // A texture that cannot be read is not the modern one.
                ok = false;
            }
            all &= ok;
        }
        if (all != served || !checked) {
            checked = true;
            served = all;
            BackportCore.LOGGER.info("Vex look: {} (textures look {}).", all ? "1.19.3's model" : "1.12.2's model",
                    Presentation.newest(LookArea.TEXTURES));
        }
    }

    private static void refresh(String when) {
        Render<?> current = Minecraft.getMinecraft().getRenderManager().entityRenderMap.get(EntityVex.class);
        apply(foreignReason(current), when);
    }

    private static synchronized void apply(@Nullable String why, String when) {
        boolean was = withheld;
        foreign = why;
        withheld = why != null;
        if (why != null) {
            BackportCheck.log(Level.INFO, "vex-look", "vex look: the vex " + why + " (" + when
                    + "); Backport Core leaves it 1.12.2's model and textures.");
        }
        if (was != withheld) {
            reload();
        }
    }

    /** Reads the vex textures again, if they were loaded already, so a hold or its end shows. */
    private static void reload() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getTextureManager() == null) {
            return;
        }
        Map<ResourceLocation, ITextureObject> all;
        try {
            all = ObfuscationReflectionHelper.getPrivateValue(TextureManager.class,
                    mc.getTextureManager(), "field_110585_a");
        } catch (RuntimeException e) {
            return;
        }
        for (ResourceLocation rl : TEXTURES) {
            ITextureObject t = all.get(rl);
            if (t != null) {
                try {
                    t.loadTexture(mc.getResourceManager());
                } catch (Exception e) {
                    BackportCore.LOGGER.warn("Vex look: could not read {} again", rl, e);
                }
            }
        }
        onReload(mc.getResourceManager());
    }

    /** @return why another mod draws the vex, or null when vanilla's renderer does (and the newer model may) */
    @Nullable
    private static String foreignReason(@Nullable Render<?> current) {
        if (current == null) {
            return "has no renderer";
        }
        if (current.getClass() != RenderVex.class) {
            return "is drawn by " + current.getClass().getName() + " from " + ModOwner.ofClass(current.getClass());
        }
        List<LayerRenderer<?>> layers = layers(current);
        layerCount = layers == null ? 0 : layers.size();
        if (layers != null) {
            for (LayerRenderer<?> layer : layers) {
                String name = layer.getClass().getName();
                if (!VANILLA_LAYERS.contains(name)) {
                    return "has a render layer " + name + " from " + ModOwner.ofClassName(name) + " for 1.12.2's model";
                }
            }
        }
        return null;
    }

    @Nullable
    private static List<LayerRenderer<?>> layers(Render<?> render) {
        if (!(render instanceof RenderLivingBase)) {
            return null;
        }
        try {
            return ObfuscationReflectionHelper.getPrivateValue(RenderLivingBase.class, (RenderLivingBase<?>) render, "field_177097_h");
        } catch (RuntimeException e) {
            return null;
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.getWorld().isRemote && modern != null) {
            refresh("on joining a world");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onRender(RenderLivingEvent.Pre<EntityLivingBase> event) {
        EntityLivingBase entity = event.getEntity();
        if (modern == null || entity.getClass() != EntityVex.class || event.getRenderer().getClass() != RenderVex.class) {
            return;
        }
        List<LayerRenderer<?>> layers = layers(event.getRenderer());
        if ((layers == null ? 0 : layers.size()) != layerCount) {
            // A layer added after load complete: another mod's hands the vex back to vanilla's model.
            apply(foreignReason(event.getRenderer()), "on drawing one");
        }
        if (!active()) {
            return;
        }
        modern.model().emptyHandsPose = Presentation.isAtLeast(LookArea.TEXTURES, EMPTY_HANDS_POSE);
        modern.setRenderOutlines(outlines(event.getRenderer()));
        event.setCanceled(true);
        modern.doRender((EntityVex) entity, event.getX(), event.getY(), event.getZ(), entity.rotationYaw,
                event.getPartialRenderTick());
    }

    private static boolean outlines(Render<?> renderer) {
        try {
            Boolean on = ObfuscationReflectionHelper.getPrivateValue(Render.class, renderer, "field_188301_f");
            return on != null && on;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** For the self-test: the textures held back from Core's packs right now. */
    public static Set<String> withheldFiles() {
        return withheld ? new HashSet<String>(FILES) : Collections.<String>emptySet();
    }
}
