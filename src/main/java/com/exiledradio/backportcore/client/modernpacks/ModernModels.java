package com.exiledradio.backportcore.client.modernpacks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.model.AdultRabbitModel;
import com.exiledradio.backportcore.client.modernpacks.model.BatModel;
import com.exiledradio.backportcore.client.modernpacks.model.ModernCowModel;
import com.exiledradio.backportcore.client.modernpacks.model.ModernZombifiedPiglinModel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderBat;
import net.minecraft.client.renderer.entity.RenderCow;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderMooshroom;
import net.minecraft.client.renderer.entity.RenderPigZombie;
import net.minecraft.client.renderer.entity.RenderRabbit;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntityRabbit;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Mobs a later version remodeled, drawn with the later model while a modern pack serves the later texture.
 *
 * <p>A modern pack's 1.21.5 cow has a muzzle of its own, its 26.1 rabbit and 1.20.3 bat are new models, its zombified
 * piglin is a piglin: no 1.12.2 layout fits them. For each such texture Core has the later model, and while vanilla's
 * renderer of the mob is in place (no other mod draws it) it <em>claims</em> the texture: a modern view then serves the
 * pack's later file as it is ({@link ModernPack}), and at every resource load the mob is drawn with the later model
 * exactly when a modern view is what serves that texture. Otherwise the older look shows, as before. The vex is
 * {@code vex.client.VexLook}'s, which asks {@link #servedLater}.
 */
@SideOnly(Side.CLIENT)
public final class ModernModels {

    /** A 1.12.2 texture's later files: the first the pack has, at or after its format, is the later look. */
    static final class Later {
        final String[] names;
        final int[] formats;

        Later(Object... nameFormat) {
            names = new String[nameFormat.length / 2];
            formats = new int[names.length];
            for (int i = 0; i < names.length; i++) {
                names[i] = (String) nameFormat[2 * i];
                formats[i] = (Integer) nameFormat[2 * i + 1];
            }
        }
    }

    /** 1.12.2 texture -> its later files; formats: 1.19.3 12, 1.20.3 22, 1.21.5 55, 26.1 76 (0: the name says it). */
    private static final Map<String, Later> LATER = new LinkedHashMap<>();
    private static final String[] RABBITS = {"brown", "white", "black", "white_splotched", "gold", "salt", "caerbannog", "toast"};

    static {
        LATER.put("entity/cow/cow", new Later("entity/cow/cow_temperate", 0, "entity/cow/temperate_cow", 0));
        LATER.put("entity/cow/mooshroom", new Later("entity/cow/mooshroom_red", 0, "entity/cow/red_mooshroom", 55));
        for (String r : RABBITS) {
            LATER.put("entity/rabbit/" + r, new Later("entity/rabbit/rabbit_" + r, 0));
        }
        LATER.put("entity/bat", new Later("entity/bat/bat", 0, "entity/bat", 22));
        LATER.put("entity/zombie_pigman", new Later("entity/piglin/zombified_piglin", 0));
        LATER.put("entity/illager/vex", new Later("entity/illager/vex", 12));
        LATER.put("entity/illager/vex_charging", new Later("entity/illager/vex_charging", 12));
        // 1.14's horses (horse.client.HorseLook draws them): same names, 1.14's layout (format 4 is 1.13 too: from 1.15's 5);
        // the armor moved in 1.21.2.
        for (String h : new String[] {"horse_black", "horse_brown", "horse_chestnut", "horse_creamy", "horse_darkbrown", "horse_gray",
                "horse_white", "horse_markings_white", "horse_markings_whitefield", "horse_markings_whitedots", "horse_markings_blackdots",
                "donkey", "mule", "horse_skeleton", "horse_zombie"}) {
            LATER.put("entity/horse/" + h, new Later("entity/horse/" + h, 5));
        }
        for (String a : new String[] {"iron", "gold", "diamond"}) {
            LATER.put("entity/horse/armor/horse_armor_" + a, new Later("entity/equipment/horse_body/" + a, 0,
                    "entity/horse/armor/horse_armor_" + a, 5));
        }
    }

    /** Textures Core draws with the later model: what the views serve as the later file. */
    private static final Map<String, Boolean> CLAIMED = new ConcurrentHashMap<>();
    /** Textures a modern view serves as the later file, as of the last resource load. */
    private static volatile Map<String, Boolean> later = Collections.emptyMap();
    private static final List<Runnable> SWITCHES = new ArrayList<>();
    private static boolean installed;

    private ModernModels() {
    }

    /** @return the later files of 1.12.2 texture {@code name} while Core claims it, else null */
    @Nullable
    static Later claimed(String name) {
        return CLAIMED.containsKey(name) ? LATER.get(name) : null;
    }

    /** Claims {@code name} for a later model Core draws (the vex's look calls this when it draws vexes). */
    public static void claim(String name) {
        if (LATER.containsKey(name)) {
            CLAIMED.put(name, Boolean.TRUE);
        }
    }

    /** Gives up {@code name}: another mod draws the mob with 1.12.2's model, so the views serve 1.12.2's file again. */
    public static void release(String name) {
        CLAIMED.remove(name);
    }

    /** @return whether {@code pack} (a pack in the game's list) is a modern view serving 1.12.2 texture {@code name} as its later file */
    public static boolean servesLater(IResourcePack pack, String name) {
        return pack instanceof ModernPack && ((ModernPack) pack).later(name) != null;
    }

    /** @return whether a modern view serves 1.12.2 texture {@code name} (as {@code entity/bat}) as its later file */
    public static boolean servedLater(String name) {
        return later.containsKey(name);
    }

    /** @return whether the pack {@code manager} reads 1.12.2 texture {@code name} from is a modern view serving its later file */
    public static boolean servedLater(IResourceManager manager, String name) {
        try (IResource r = manager.getResource(new ResourceLocation("textures/" + name + ".png"))) {
            ModernPack view = ModernPacks.viewNamed(r.getResourcePackName());
            return view != null && view.later(name) != null;
        } catch (Exception e) {
            return false; // not served: the older look
        }
    }

    /** Load complete, every mod's renderers in the map: claims the mobs vanilla's renderer still draws. */
    public static void install() {
        if (installed || !ModernPacks.enabled()) {
            return;
        }
        installed = true;
        Minecraft mc = Minecraft.getMinecraft();
        RenderManager rm = mc.getRenderManager();
        Map<Class<? extends Entity>, Render<? extends Entity>> map = rm.entityRenderMap;
        swapModel(map, EntityCow.class, RenderCow.class, new ModernCowModel(), "entity/cow/cow");
        swapModel(map, EntityMooshroom.class, RenderMooshroom.class, new ModernCowModel(), "entity/cow/mooshroom");
        swapModel(map, EntityPigZombie.class, RenderPigZombie.class, new ModernZombifiedPiglinModel(), "entity/zombie_pigman");
        wrap(map, rm, EntityRabbit.class, RenderRabbit.class, new AdultRabbitModel(), 0.3F, RABBITS_PREFIX);
        wrap(map, rm, EntityBat.class, RenderBat.class, new BatModel(), 0.25F, "entity/bat");
        IResourceManager manager = mc.getResourceManager();
        if (manager instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) manager).registerReloadListener(ModernModels::reload);
        }
        reload(manager);
    }

    private static final String RABBITS_PREFIX = "entity/rabbit/";

    /** A renderer whose main model is swapped: the later model while the texture is served later. */
    private static void swapModel(Map<Class<? extends Entity>, Render<? extends Entity>> map, Class<? extends Entity> entity,
            Class<?> vanilla, ModelBase model, String texture) {
        Render<?> r = map.get(entity);
        if (r == null || r.getClass() != vanilla) {
            BackportCore.LOGGER.info("Modern resource packs: {} has renderer {}, not vanilla's; it keeps 1.12.2's model.",
                    entity.getSimpleName(), r == null ? "none" : r.getClass().getName());
            return;
        }
        final RenderLivingBase<?> living = (RenderLivingBase<?>) r;
        final ModelBase old = living.getMainModel();
        claim(texture);
        SWITCHES.add(() -> ObfuscationReflectionHelper.setPrivateValue(RenderLivingBase.class, living,
                servedLater(texture) ? model : old, "field_77045_g"));
    }

    /** A renderer put behind a wrapper that draws the later model for each mob whose texture is served later. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void wrap(Map<Class<? extends Entity>, Render<? extends Entity>> map, RenderManager rm,
            Class<? extends Entity> entity, Class<?> vanilla, ModelBase model, float shadow, String texture) {
        Render<?> r = map.get(entity);
        if (r == null || r.getClass() != vanilla) {
            BackportCore.LOGGER.info("Modern resource packs: {} has renderer {}, not vanilla's; it keeps 1.12.2's model.",
                    entity.getSimpleName(), r == null ? "none" : r.getClass().getName());
            return;
        }
        for (String name : LATER.keySet()) {
            if (name.equals(texture) || texture.endsWith("/") && name.startsWith(texture)) {
                claim(name);
            }
        }
        map.put(entity, new LaterModelRender(rm, (Render) r, model, shadow));
    }

    private static void reload(IResourceManager manager) {
        Map<String, Boolean> now = new ConcurrentHashMap<>();
        for (String name : CLAIMED.keySet()) {
            if (servedLater(manager, name)) {
                now.put(name, Boolean.TRUE);
            }
        }
        later = now;
        ModernWater.reload(manager);
        for (Runnable s : SWITCHES) {
            s.run();
        }
        if (!now.isEmpty()) {
            BackportCore.LOGGER.info("Modern resource packs: later models for {}.", now.keySet());
        }
    }
}
