package com.exiledradio.backportcore.horse.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.Level;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.ModernTextures;
import com.exiledradio.backportcore.client.TextureLayers;
import com.exiledradio.backportcore.util.BackportCheck;
import com.exiledradio.backportcore.util.ModOwner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderAbstractHorse;
import net.minecraft.client.renderer.entity.RenderHorse;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityDonkey;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityMule;
import net.minecraft.entity.passive.EntitySkeletonHorse;
import net.minecraft.entity.passive.EntityZombieHorse;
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
 * The horse family's newer look: 1.13's model (18w03a; 1.14.4's {@code HorseModel}, which only added the armor's
 * inflate) with 1.14's textures (18w43a) and 1.14's armor layer (19w08a). With Core's modern textures on (the 1.14 layer,
 * {@link ModernTextures#isActive}), horses, donkeys, mules, skeleton horses and zombie horses are drawn with that model
 * ({@link ModernHorseModel}) and the modern pack's 1.14 textures, which are laid out for it. With them off vanilla's
 * renderers draw as before, with 1.12.2's textures. Off at once when the switch turns off; the textures follow on the
 * resource reload that switch brings.
 *
 * <p>Vanilla's renderers stay in the render map: their drawing is cancelled at the start
 * ({@link RenderLivingEvent.Pre}, highest priority) and the newer renderer draws instead, so a renderer that wraps
 * vanilla's (Game Drops Backport's babies) and a layer on vanilla's (Village &amp; Pillage Backport's leather horse armor
 * on 1.12.2's model) keep working, and vanilla still draws the leash and shadow.
 *
 * <p>A horse another mod draws (its own renderer in the map, or a layer of its own on vanilla's) is left to that mod,
 * with 1.12.2's model, and 1.14's textures for it are withheld ({@link TextureLayers#withhold}) so its model keeps
 * 1.12.2's: a "Backport check: horse look" line names the mod.
 *
 * <p>The same goes for a kind with a texture in a resource pack the player picked (or the server sent): it sits above
 * the modern pack and is laid out for 1.12.2's model, which on the newer one draws only scraps (no body, the head and
 * legs apart). Asked again after each resource reload.
 */
@SideOnly(Side.CLIENT)
public final class HorseLook {

    /** The version of the textures the model is drawn with (1.13 remade the model, 18w03a). */
    public static final String VERSION = "1.14";

    private static final String TEXTURES = "assets/minecraft/textures/entity/horse/";
    /** Layers of vanilla's horse renderer that are fine to leave out on the newer model, which draws its own armor. */
    private static final Set<String> KNOWN_LAYERS = new HashSet<String>(java.util.Arrays.asList(
            "com.exiledradio.villagerbackport.flora.client.LayerLeatherHorseArmor",
            "com.exiledradio.backportcore.worn.client.GearLayer"));

    /** @return today's picture of vanilla's horse armor {@code name}, null where only 1.12.2's is there, for its own model */
    @Nullable
    public static ResourceLocation armor(String name) {
        switch (name) {
            case "leather":
                return ModernHorseArmorLayer.LEATHER;
            case "netherite":
                return ModernHorseArmorLayer.NETHERITE;
            case "iron":
            case "gold":
            case "diamond":
                return active() ? new ResourceLocation("textures/entity/horse/armor/horse_armor_" + name + ".png") : null;
            default:
                return null;
        }
    }

    /** @return the horse armor a horse wears, as the client knows it */
    public static net.minecraft.item.ItemStack armor(EntityHorse horse) {
        return ModernHorseArmorLayer.armor(horse);
    }

    private enum Kind {
        HORSE(EntityHorse.class, RenderHorse.class, "horse"),
        DONKEY(EntityDonkey.class, RenderAbstractHorse.class, "donkey"),
        MULE(EntityMule.class, RenderAbstractHorse.class, "mule"),
        SKELETON(EntitySkeletonHorse.class, RenderAbstractHorse.class, "skeleton horse"),
        ZOMBIE(EntityZombieHorse.class, RenderAbstractHorse.class, "zombie horse");

        final Class<? extends AbstractHorse> entity;
        final Class<?> vanilla;
        final String name;

        Kind(Class<? extends AbstractHorse> entity, Class<?> vanilla, String name) {
            this.entity = entity;
            this.vanilla = vanilla;
            this.name = name;
        }

        /** @return the modern pack's files for this kind, {@code assets/minecraft/textures/...} */
        List<String> files() {
            List<String> out = new ArrayList<String>();
            switch (this) {
                case HORSE:
                    for (String coat : ModernHorseRender.COATS) {
                        out.add(TEXTURES + "horse_" + coat + ".png");
                    }
                    for (String marking : ModernHorseRender.MARKINGS) {
                        if (marking != null) {
                            out.add(TEXTURES + "horse_markings_" + marking + ".png");
                        }
                    }
                    for (String armor : new String[] {"iron", "gold", "diamond"}) {
                        out.add(TEXTURES + "armor/horse_armor_" + armor + ".png");
                    }
                    break;
                case DONKEY:
                    out.add(TEXTURES + "donkey.png");
                    break;
                case MULE:
                    out.add(TEXTURES + "mule.png");
                    break;
                case SKELETON:
                    out.add(TEXTURES + "horse_skeleton.png");
                    break;
                default:
                    out.add(TEXTURES + "horse_zombie.png");
                    break;
            }
            return out;
        }
    }

    private static final Map<Class<?>, Kind> BY_ENTITY = new IdentityHashMap<Class<?>, Kind>();
    private static final Map<Kind, ModernHorseRender> MODERN = new LinkedHashMap<Kind, ModernHorseRender>();
    private static final Map<Kind, ModernHorseRender> FACES = new java.util.EnumMap<Kind, ModernHorseRender>(Kind.class);
    /** The kinds another mod draws, with why. */
    private static final Map<Kind, String> FOREIGN = new LinkedHashMap<Kind, String>();
    /** Layer counts last checked on each vanilla renderer. */
    private static final Map<Render<?>, Integer> CHECKED = new IdentityHashMap<Render<?>, Integer>();
    private static volatile Set<String> withheld = Collections.emptySet();
    private static boolean built;
    private static boolean applied;

    static {
        for (Kind k : Kind.values()) {
            BY_ENTITY.put(k.entity, k);
        }
    }

    private HorseLook() {
    }

    /** Client pre-init: the event and the texture hold. */
    public static void preInit() {
        MinecraftForge.EVENT_BUS.register(new HorseLook());
        TextureLayers.withhold(file -> withheld.contains(file));
    }

    /** Load complete: every mod has put its renderers in the map. */
    public static void loadComplete() {
        build();
        refresh("at load complete");
    }

    /**
     * @return true when horses look like 1.14: while the modern pack serves its 1.14 layer (Core's textures switch and
     *         the newer look on), the layer that has 1.14's horse textures
     */
    public static boolean active() {
        return ModernTextures.isActive() || modernPack;
    }

    /** Whether a modern resource pack serves 1.14's horse textures (client.modernpacks.ModernModels), as of the last reload. */
    private static volatile boolean modernPack;

    /** Claims each kind's textures for the modern views (1.14's files as they are) unless another mod draws it. */
    private static void claim(Map<Kind, String> foreign) {
        IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        boolean any = false;
        for (Kind k : Kind.values()) {
            for (String file : k.files()) {
                String name = file.substring("assets/minecraft/textures/".length(), file.length() - ".png".length());
                if (foreign.containsKey(k)) {
                    com.exiledradio.backportcore.client.modernpacks.ModernModels.release(name);
                } else {
                    com.exiledradio.backportcore.client.modernpacks.ModernModels.claim(name);
                    any |= com.exiledradio.backportcore.client.modernpacks.ModernModels.servedLater(manager, name);
                }
            }
        }
        modernPack = any;
    }

    private static void build() {
        if (built) {
            return;
        }
        built = true;
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        MODERN.put(Kind.HORSE, new ModernHorseRender(rm, new ModernHorseModel(0.0F), 1.1F, null));
        MODERN.put(Kind.DONKEY, new ModernHorseRender(rm, new ModernChestedHorseModel(0.0F), 0.87F,
                new ResourceLocation("textures/entity/horse/donkey.png")));
        MODERN.put(Kind.MULE, new ModernHorseRender(rm, new ModernChestedHorseModel(0.0F), 0.92F,
                new ResourceLocation("textures/entity/horse/mule.png")));
        MODERN.put(Kind.SKELETON, new ModernHorseRender(rm, new ModernHorseModel(0.0F), 1.0F,
                new ResourceLocation("textures/entity/horse/horse_skeleton.png")));
        MODERN.put(Kind.ZOMBIE, new ModernHorseRender(rm, new ModernHorseModel(0.0F), 1.0F,
                new ResourceLocation("textures/entity/horse/horse_zombie.png")));
        // A resource pack picked or dropped since: whose textures each kind has may have changed.
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager())
                    .registerReloadListener(manager -> refresh("after a resource reload"));
        }
    }

    /** Looks again at who draws each kind; textures held back or let through since are read again. */
    private static void refresh(String when) {
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        Map<Kind, String> foreign = new LinkedHashMap<Kind, String>();
        for (Kind k : Kind.values()) {
            Render<?> current = unwrap(rm.entityRenderMap.get(k.entity));
            String why = foreignReason(k, current);
            if (why != null) {
                foreign.put(k, why);
            }
        }
        apply(foreign, when);
    }

    private static synchronized void apply(Map<Kind, String> foreign, String when) {
        claim(foreign);
        if (applied && foreign.equals(FOREIGN)) {
            return;
        }
        applied = true;
        Set<Kind> changed = new HashSet<Kind>(FOREIGN.keySet());
        changed.addAll(foreign.keySet());
        Set<Kind> both = new HashSet<Kind>(FOREIGN.keySet());
        both.retainAll(foreign.keySet());
        changed.removeAll(both);
        FOREIGN.clear();
        FOREIGN.putAll(foreign);
        Set<String> held = new HashSet<String>();
        for (Kind k : foreign.keySet()) {
            held.addAll(k.files());
        }
        withheld = Collections.unmodifiableSet(held);
        List<String> mine = new ArrayList<String>();
        for (Kind k : Kind.values()) {
            if (!foreign.containsKey(k)) {
                mine.add(k.name);
            }
        }
        BackportCore.LOGGER.info("Horse look: the newer horse model draws {} ({}){}.", mine.isEmpty() ? "no horses" : String.join(", ", mine),
                when, active() ? "" : "; off while Core's modern textures are off");
        for (Map.Entry<Kind, String> e : foreign.entrySet()) {
            BackportCheck.log(Level.INFO, "horse-look:" + e.getKey(), "horse look: the " + e.getKey().name + " " + e.getValue()
                    + "; Backport Core leaves it 1.12.2's model and textures.");
        }
        if (!changed.isEmpty()) {
            reload(changed);
        }
    }

    /** Reads the changed kinds' textures again, if they were loaded already. */
    private static void reload(Set<Kind> kinds) {
        Minecraft mc = Minecraft.getMinecraft();
        TextureManager tm = mc.getTextureManager();
        if (tm == null) {
            return;
        }
        Map<ResourceLocation, ITextureObject> all;
        try {
            all = ObfuscationReflectionHelper.getPrivateValue(TextureManager.class, tm, "field_110585_a");
        } catch (RuntimeException e) {
            return;
        }
        Set<String> files = new HashSet<String>();
        for (Kind k : kinds) {
            files.addAll(k.files());
        }
        for (Map.Entry<ResourceLocation, ITextureObject> e : new ArrayList<Map.Entry<ResourceLocation, ITextureObject>>(all.entrySet())) {
            ResourceLocation rl = e.getKey();
            String file = "assets/" + rl.getNamespace() + "/" + rl.getPath();
            // The layered horse textures (vanilla's horse/..., Core's backportcore:horse/...) are made of these files.
            boolean layered = kinds.contains(Kind.HORSE) && rl.getPath().startsWith("horse/");
            if (files.contains(file) || layered) {
                try {
                    e.getValue().loadTexture(mc.getResourceManager());
                } catch (Exception ex) {
                    BackportCore.LOGGER.warn("Horse look: could not read {} again", rl, ex);
                }
            }
        }
    }

    /** @return why another mod draws this kind, or null when vanilla's renderer does (and the newer model may) */
    @Nullable
    private static String foreignReason(Kind k, @Nullable Render<?> current) {
        if (current == null) {
            return "has no renderer";
        }
        if (current.getClass() != k.vanilla) {
            return "is drawn by " + current.getClass().getName() + " from " + ModOwner.ofClass(current.getClass());
        }
        String layer = foreignLayer(current);
        if (layer != null) {
            return "has a render layer " + layer + " from " + ModOwner.ofClassName(layer) + " for 1.12.2's model";
        }
        String pack = overridingPack(k);
        if (pack != null) {
            return "has its textures from " + pack + ", laid out for 1.12.2's model";
        }
        return null;
    }

    @Nullable
    private static String foreignLayer(Render<?> render) {
        List<LayerRenderer<?>> layers = layers(render);
        if (layers == null) {
            return null;
        }
        for (LayerRenderer<?> layer : layers) {
            if (!KNOWN_LAYERS.contains(layer.getClass().getName())) {
                return layer.getClass().getName();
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

    /**
     * @param own the renderer in the map for it, unwrapped
     * @return for a map mod (P275): a renderer with the newer horse's face alone as its model, when the newer look
     *         draws this one; null otherwise
     */
    @Nullable
    static Render<?> face(Entity entity, @Nullable Render<?> own) {
        Kind kind = BY_ENTITY.get(entity.getClass());
        if (!built || kind == null || own == null || own.getClass() != kind.vanilla || FOREIGN.containsKey(kind) || !active()) {
            return null;
        }
        ModernHorseRender face = FACES.get(kind);
        if (face == null) {
            face = MODERN.get(kind).face();
            FACES.put(kind, face);
        }
        return face;
    }

    /** Game Drops Backport's baby wrapper (or another family wrapper) around vanilla's renderer. */
    @Nullable
    static Render<?> unwrap(@Nullable Render<?> render) {
        if (render != null && render.getClass().getSimpleName().equals("BabyWrapper")) {
            try {
                Object inner = render.getClass().getMethod("vanilla").invoke(render);
                if (inner instanceof Render) {
                    return (Render<?>) inner;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                BackportCheck.failedOnce("horse-unwrap", "horse look: could not see under " + render.getClass().getName(), e);
            }
        }
        return render;
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.getWorld().isRemote && built) {
            refresh("on joining a world");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onRender(RenderLivingEvent.Pre<EntityLivingBase> event) {
        if (!built) {
            return;
        }
        EntityLivingBase entity = event.getEntity();
        Kind kind = BY_ENTITY.get(entity.getClass());
        if (kind == null) {
            return;
        }
        Render<?> renderer = event.getRenderer();
        if (renderer.getClass() != kind.vanilla || FOREIGN.containsKey(kind) || !active()) {
            return;
        }
        if (layersChanged(kind, renderer)) {
            return;
        }
        ModernHorseRender modern = MODERN.get(kind);
        modern.setRenderOutlines(outlines(renderer));
        event.setCanceled(true);
        ((Render) modern).doRender((Entity) entity, event.getX(), event.getY(), event.getZ(), entity.rotationYaw,
                event.getPartialRenderTick());
    }

    /**
     * A layer added to vanilla's renderer after load complete (Village &amp; Pillage adds its leather layer on the
     * first horse drawn): a known one changes nothing; another mod's hands the kind back to vanilla's model.
     */
    private static boolean layersChanged(Kind kind, Render<?> renderer) {
        List<LayerRenderer<?>> layers = layers(renderer);
        int size = layers == null ? 0 : layers.size();
        Integer seen = CHECKED.get(renderer);
        if (seen != null && seen == size) {
            return false;
        }
        CHECKED.put(renderer, size);
        String why = foreignReason(kind, renderer);
        if (why == null) {
            return false;
        }
        Map<Kind, String> foreign = new LinkedHashMap<Kind, String>(FOREIGN);
        foreign.put(kind, why);
        apply(foreign, "on drawing one");
        return true;
    }

    /**
     * @return the resource pack the player picked (or the server sent) that has one of this kind's textures, and so
     *         serves it over the modern pack, laid out for 1.12.2's model; null when none has
     */
    @Nullable
    private static String overridingPack(Kind kind) {
        ResourcePackRepository repository = Minecraft.getMinecraft().getResourcePackRepository();
        List<IResourcePack> packs = new ArrayList<IResourcePack>();
        for (ResourcePackRepository.Entry entry : repository.getRepositoryEntries()) {
            // What the game reads: a modern pack's view never serves horses (client.modernpacks.ModernPack).
            packs.add(com.exiledradio.backportcore.client.modernpacks.ModernPacks.view(entry.getResourcePack()));
        }
        if (repository.getServerResourcePack() != null) {
            packs.add(com.exiledradio.backportcore.client.modernpacks.ModernPacks.view(repository.getServerResourcePack()));
        }
        String prefix = "assets/minecraft/";
        for (IResourcePack pack : packs) {
            for (String file : kind.files()) {
                ResourceLocation location = new ResourceLocation("minecraft", file.substring(prefix.length()));
                String name = location.getPath().substring("textures/".length(), location.getPath().length() - ".png".length());
                try {
                    // A modern pack's 1.14 file, which the newer model draws, is no override.
                    if (pack.resourceExists(location) && !com.exiledradio.backportcore.client.modernpacks.ModernModels.servesLater(pack, name)) {
                        return pack.getPackName() + " (" + location.getPath() + ")";
                    }
                } catch (RuntimeException e) {
                    // An unreadable pack overrides nothing.
                }
            }
        }
        return null;
    }

    private static boolean outlines(Render<?> renderer) {
        try {
            Boolean on = ObfuscationReflectionHelper.getPrivateValue(Render.class, renderer, "field_188301_f");
            return on != null && on;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
