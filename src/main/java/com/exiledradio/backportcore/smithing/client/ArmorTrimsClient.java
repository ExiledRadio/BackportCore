package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.registry.PackTrims;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.worn.client.WornEquipment;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.registries.IRegistryDelegate;
import org.apache.commons.lang3.tuple.Pair;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

/**
 * The client half of {@link ArmorTrims}: trims drawn on worn armor and on item icons, and the tooltip lines.
 *
 * <ul>
 * <li><b>Worn</b>: every renderer with a biped armor layer (players, zombies, skeletons, armor stands, other mods'
 * bipeds) gets {@link TrimmedArmorLayer} in its place, which draws each piece as 1.20 does: armor, trim, then the
 * enchantment glint over both. A renderer whose armor layer is some mod's own subclass keeps it, and gets
 * {@link TrimLayer} after it (the trim is drawn over that layer's glint).</li>
 * <li><b>Icons</b>: armor items drawn in vanilla's shapes ({@link ArmorTrims#drawsOnIcon}) get a model that adds
 * the trim's item layer above their own, as 1.20's {@code layer1}/{@code layer2}; the four overlays in every
 * palette are built into the item atlas when it is stitched.</li>
 * <li><b>Tooltip</b>: "Upgrade:", then the pattern and the material in the material's color, after the item's own
 * lines and before its enchantments (1.20's order).</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class ArmorTrimsClient {

    private static boolean layersInstalled;

    private ArmorTrimsClient() {
    }

    /** From Core's client pre-init. */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(new ArmorTrimsClient());
    }

    /** From Core's load-complete: every renderer exists by then (mods' included). */
    public static void loadComplete() {
        installLayers();
    }

    // ---------------------------------------------------------------------------------------------
    // Worn armor
    // ---------------------------------------------------------------------------------------------

    static void installLayers() {
        if (layersInstalled) {
            return;
        }
        layersInstalled = true;
        RenderManager manager = Minecraft.getMinecraft().getRenderManager();
        List<Render<?>> renderers = new ArrayList<Render<?>>(manager.entityRenderMap.values());
        renderers.addAll(manager.getSkinMap().values());
        int[] counts = new int[2];
        for (Render<?> r : renderers) {
            if (r instanceof RenderLivingBase) {
                install((RenderLivingBase<?>) r, counts);
            }
        }
        BackportCore.LOGGER.info("Armor trims: {} armor layers replaced, {} trim layers added.", counts[0], counts[1]);
    }

    /**
     * One renderer's armor layers: a vanilla one becomes a {@link TrimmedArmorLayer}; any other gets a {@link TrimLayer},
     * added at the end of the list so no other layer moves (Mo' Bends puts layers back by index); a trim layer whose
     * armor layer is gone (swapped out) goes too.
     */
    private static void install(RenderLivingBase<?> r, int[] counts) {
        List<LayerRenderer<?>> layers = layers(r);
        if (layers == null) {
            return;
        }
        Set<LayerRenderer<?>> followed = Collections.newSetFromMap(
                new IdentityHashMap<LayerRenderer<?>, Boolean>());
        for (int i = 0; i < layers.size(); i++) {
            LayerRenderer<?> layer = layers.get(i);
            if (layer instanceof TrimLayer) {
                LayerArmorBase<?> armor = ((TrimLayer) layer).armor();
                boolean present = false;
                for (LayerRenderer<?> l : layers) {
                    present |= l == armor;
                }
                if (!present || !followed.add(armor)) {
                    layers.remove(i);
                    i--;
                }
            }
        }
        int size = layers.size();
        for (int i = 0; i < size; i++) {
            LayerRenderer<?> layer = layers.get(i);
            if (!(layer instanceof LayerArmorBase) || layer instanceof TrimmedArmorLayer || followed.contains(layer)) {
                continue;
            }
            if (layer instanceof LayerBipedArmor && TrimmedArmorLayer.canReplace((LayerBipedArmor) layer)) {
                layers.set(i, new TrimmedArmorLayer(r, (LayerBipedArmor) layer));
                counts[0]++;
            } else {
                layers.add(new TrimLayer(r, (LayerArmorBase<?>) layer));
                followed.add(layer);
                counts[1]++;
            }
        }
    }

    /** Each renderer's armor layer as last seen: a mod that swaps it later (Mo' Bends, on first render) is followed. */
    private static final Map<RenderLivingBase<?>, LayerRenderer<?>> SEEN = new WeakHashMap<RenderLivingBase<?>, LayerRenderer<?>>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void beforeRender(RenderLivingEvent.Pre<?> event) {
        if (!layersInstalled) {
            return;
        }
        RenderLivingBase<?> r = event.getRenderer();
        List<LayerRenderer<?>> layers = layers(r);
        if (layers == null) {
            return;
        }
        LayerRenderer<?> armor = null;
        for (LayerRenderer<?> l : layers) {
            if (l instanceof LayerArmorBase) {
                armor = l;
                break;
            }
        }
        if (SEEN.containsKey(r) && SEEN.get(r) == armor) {
            return;
        }
        int[] counts = new int[2];
        install(r, counts);
        SEEN.put(r, armor);
        if (counts[0] + counts[1] > 0) {
            BackportCore.LOGGER.info("Armor trims: {}'s armor layer changed to {}; {} replaced, {} trim layers added.",
                    r.getClass().getSimpleName(), armor == null ? null : armor.getClass().getName(), counts[0], counts[1]);
        }
    }

    private static Field layerField;

    @SuppressWarnings("unchecked")
    private static List<LayerRenderer<?>> layers(RenderLivingBase<?> renderer) {
        try {
            if (layerField == null) {
                layerField = ObfuscationReflectionHelper.findField(RenderLivingBase.class, "field_177097_h");
            }
            return (List<LayerRenderer<?>>) layerField.get(renderer);
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Armor trims: no layer list on {}", renderer.getClass().getName(), e);
            return null;
        }
    }

    /** Draws the trim of a worn item that is no armor of its own ({@code equippable}), on the posed model of its slot. */
    public static void drawWorn(RenderLivingBase<?> renderer, EntityLivingBase entity,
                                ItemStack stack, EntityEquipmentSlot slot, ModelBase model,
                                float limbSwing, float limbSwingAmount, float age, float yaw, float pitch, float scale) {
        ArmorTrims.Trim trim = ArmorTrims.carried(stack);
        if (trim != null) {
            TrimLayer.draw(renderer, entity, stack, slot, trim, model, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
        }
    }

    /** The texture for a trim on this piece, built on first use ({@link PalettedTexture}). */
    static ResourceLocation armorTexture(ArmorTrims.Trim trim, ItemStack armor, boolean leggings) {
        return texture(trim, armor, leggings ? "humanoid_leggings" : "humanoid");
    }

    /** @return the texture of a trim on an equipment layer {@code type}, after its asset's {@code trim_overrides} */
    public static ResourceLocation texture(ArmorTrims.Trim trim, ItemStack armor, String type) {
        ResourceLocation[] t = WornEquipment.trim(trim, armor);
        ResourceLocation pattern = t[0];
        ResourceLocation palette = t[1];
        String path = type.equals("humanoid") ? "models/armor/" + pattern.getPath() : type.equals("humanoid_leggings")
                ? "models/armor/" + pattern.getPath() + "_leggings" : "entity/" + type + "/" + pattern.getPath();
        ResourceLocation id = new ResourceLocation(pattern.getNamespace(), "textures/trims/" + path + "_"
                + (palette == null ? "plain" : palette.getNamespace() + "_" + palette.getPath()) + ".png");
        PalettedTexture.ensure(id, new ResourceLocation(pattern.getNamespace(), "textures/trims/" + path + ".png"), palette);
        return id;
    }

    // ---------------------------------------------------------------------------------------------
    // Icons
    // ---------------------------------------------------------------------------------------------

    /** helmet, chestplate, leggings, boots: the names of 1.20's {@code trims/items/<x>_trim}. */
    static String slotName(EntityEquipmentSlot slot) {
        switch (slot) {
            case HEAD:
                return "helmet";
            case CHEST:
                return "chestplate";
            case LEGS:
                return "leggings";
            default:
                return "boots";
        }
    }

    /** The item atlas sprite for one slot's overlay in one palette. */
    static ResourceLocation iconSprite(EntityEquipmentSlot slot, ResourceLocation palette) {
        return new ResourceLocation(BackportCore.MOD_ID, "trims/items/" + slotName(slot) + "_trim_"
                + palette.getNamespace() + "_" + palette.getPath());
    }

    @SubscribeEvent
    public void stitch(TextureStitchEvent.Pre event) {
        TextureMap map = event.getMap();
        if (map != Minecraft.getMinecraft().getTextureMapBlocks()) {
            return;
        }
        // The registered palettes, the packs' (read from their files: this first stitch comes before load complete
        // registers the packs' materials) and the white one a palette stitched nowhere is tinted from.
        Map<ResourceLocation, Integer> packs = PackTrims.packPalettes();
        Palettes.packColors = packs;
        Set<ResourceLocation> palettes = new LinkedHashSet<ResourceLocation>(ArmorTrims.palettes());
        palettes.addAll(packs.keySet());
        palettes.add(Palettes.WHITE);
        for (ResourceLocation palette : palettes) {
            for (EntityEquipmentSlot slot : new EntityEquipmentSlot[] {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST,
                    EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET}) {
                ResourceLocation name = iconSprite(slot, palette);
                ResourceLocation source = new ResourceLocation(BackportCore.MOD_ID, "textures/trims/items/" + slotName(slot) + "_trim.png");
                map.setTextureEntry(new PalettedSprite(name.toString(), source, palette));
            }
        }
        // The overlays fitted to other mods' armor icons, in every palette too.
        TrimIcons.load();
        for (String fitted : TrimIcons.overlays()) {
            for (ResourceLocation palette : palettes) {
                map.setTextureEntry(new PalettedSprite(TrimIcons.sprite(fitted, palette).toString(), TrimIcons.source(fitted), palette));
            }
        }
    }

    /** Other mods' armor icons read at the last bake: {cover, overlap} ({@link IconShapes}). */
    private static final Map<Item, double[]> FITS = new HashMap<Item, double[]>();

    /** For the self-tests and trim shots: an armor icon's fit to vanilla's shapes, or null (vanilla's own, or unread). */
    public static double[] iconFit(Item item) {
        return FITS.get(item);
    }

    /** For the self-tests and trim shots: the fallback clip of an armor icon ({@link IconShapes#clip}), or null. */
    public static boolean[] fallbackClip(Item item) {
        if (!(item instanceof ItemArmor) || item.getRegistryName() == null) {
            return null;
        }
        IBakedModel model = Minecraft.getMinecraft().getRenderItem().getItemModelMesher().getItemModel(new ItemStack(item));
        if (model instanceof TrimmedItemModel) {
            model = ((TrimmedItemModel) model).base();
        }
        return model == null ? null : IconShapes.clip(model, ((ItemArmor) item).armorType);
    }

    /** For the self-tests and trim shots: whether this armor's icon shows a trim (with Trims on Modded Armor for other mods'). */
    public static boolean iconTakesTrim(Item item) {
        if (ArmorTrims.drawsOnIcon(item)) {
            return true;
        }
        String fitted = TrimIcons.get(item.getRegistryName());
        if (fitted != null) {
            return !TrimIcons.NONE.equals(fitted);
        }
        double[] f = FITS.get(item);
        return f != null && f[0] >= IconShapes.MIN_COVER && f[1] >= IconShapes.MIN_OVERLAP;
    }

    @SubscribeEvent
    public void bake(ModelBakeEvent event) {
        Map<Pair<IRegistryDelegate<Item>, Integer>, ModelResourceLocation> custom = customModels();
        IconShapes.reset();
        ProjectedTrim.reset();
        FITS.clear();
        int wrapped = 0;
        int modded = 0;
        for (Item item : ForgeRegistries.ITEMS) {
            try {
                if (!(item instanceof ItemArmor)) {
                    continue;
                }
                boolean vanillaShape = ArmorTrims.drawsOnIcon(item);
                String fitted = vanillaShape ? null : TrimIcons.get(item.getRegistryName());
                if (TrimIcons.NONE.equals(fitted)) {
                    continue;
                }
                ModelResourceLocation mrl = custom == null ? null : custom.get(Pair.of(item.delegate, 0));
                if (mrl == null) {
                    mrl = new ModelResourceLocation(item.getRegistryName(), "inventory");
                }
                // One model by its exact name: VintageFix bakes on demand, so never walk the registry's keys.
                IBakedModel model = event.getModelRegistry().getObject(mrl);
                if (model == null || model instanceof TrimmedItemModel || model.isBuiltInRenderer()) {
                    continue;
                }
                EntityEquipmentSlot slot = ((ItemArmor) item).armorType;
                if (!vanillaShape && fitted == null) {
                    // Another mod's armor: only an icon in vanilla's shape takes the overlay, and only with the setting on.
                    double[] fit = slot.getSlotType() == EntityEquipmentSlot.Type.ARMOR ? IconShapes.fit(model, slot) : null;
                    if (fit != null) {
                        FITS.put(item, fit);
                    }
                    if (fit == null || fit[0] < IconShapes.MIN_COVER || fit[1] < IconShapes.MIN_OVERLAP) {
                        continue;
                    }
                    modded++;
                }
                if (fitted != null) {
                    modded++;
                }
                // Another mod's icon with no fitted overlay and an outline not exactly vanilla's: vanilla's overlay, kept on
                // the armor's body only. An outline that is vanilla's own takes the overlay as it is.
                double[] fitNow = FITS.get(item);
                boolean[] clip = !vanillaShape && fitted == null && fitNow != null && fitNow[1] < 0.999D ? IconShapes.clip(model, slot) : null;
                event.getModelRegistry().putObject(mrl, new TrimmedItemModel(model, slot, !vanillaShape, fitted, clip));
                wrapped++;
            } catch (RuntimeException e) {
                // Another mod's model that answers in ways vanilla's never do: leave that item without trims.
                BackportCore.LOGGER.warn("Armor trims: skipped {} ({}).", item.getRegistryName(), e.toString());
            }
        }
        BackportCore.LOGGER.info("Armor trims: {} armor item models take trims ({} of them other mods' armor in vanilla's"
                + " shapes, shown by ArmorTrims.moddedArmor()).", wrapped, modded);
    }

    @SuppressWarnings("unchecked")
    private static Map<Pair<IRegistryDelegate<Item>, Integer>, ModelResourceLocation> customModels() {
        try {
            return (Map<Pair<IRegistryDelegate<Item>, Integer>, ModelResourceLocation>)
                    ObfuscationReflectionHelper.getPrivateValue(ModelLoader.class, null, "customModels");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * @return true when this other mod's armor shows its trim beyond 1.20 (an icon not in vanilla's shapes, a model of
     * its own): never with {@link ArmorTrims.ModdedArmor#OFF}, when checked by eye ({@link TrimIcons#checked}) with
     * {@code CHECKED}, always with {@code ALL}
     */
    static boolean moddedArmor(Item item) {
        switch (ArmorTrims.moddedArmor()) {
            case OFF:
                return false;
            case ALL:
                return true;
            default:
                return TrimIcons.checked(item.getRegistryName());
        }
    }

    static TextureAtlasSprite sprite(ResourceLocation name) {
        return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(name.toString());
    }

    /** @return the sprite stitched under this name, or null (the atlas answers its missing sprite for any other) */
    @Nullable
    static TextureAtlasSprite stitched(ResourceLocation name) {
        TextureMap map = Minecraft.getMinecraft().getTextureMapBlocks();
        TextureAtlasSprite s = map.getAtlasSprite(name.toString());
        return s == null || s == map.getMissingSprite() || !name.toString().equals(s.getIconName()) ? null : s;
    }

    // ---------------------------------------------------------------------------------------------
    // Tooltip
    // ---------------------------------------------------------------------------------------------

    /** 1.20's {@code ArmorTrim.appendUpgradeHoverText}, at 1.20's place in the tooltip. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ArmorTrims.Trim trim = ArmorTrims.get(stack);
        if (trim == null || !ArmorTrims.showsInTooltip(stack)) {
            return;
        }
        List<String> list = event.getToolTip();
        int at = Math.min(list.size(), 1 + ownLines(event, stack));
        int color = trim.material.color;
        list.add(at, TextFormatting.GRAY + I18n.format("item.minecraft.smithing_template.upgrade"));
        list.add(at + 1, ColoredTooltipText.line(" " + PackTrims.name(PackTrims.PATTERNS, trim.pattern.id, trim.pattern.translationKey()), color));
        list.add(at + 2, ColoredTooltipText.line(" " + PackTrims.name(PackTrims.MATERIALS, trim.material.id, trim.material.translationKey()), color));
    }

    /** How many lines the item's own {@code addInformation} wrote, which 1.20 puts above the trim. */
    private static int ownLines(ItemTooltipEvent event, ItemStack stack) {
        int flags = stack.hasTagCompound() ? stack.getTagCompound().getInteger("HideFlags") : 0;
        if ((flags & 32) != 0) {
            return 0;
        }
        List<String> own = new ArrayList<String>();
        try {
            stack.getItem().addInformation(stack, event.getEntityPlayer() == null ? null : event.getEntityPlayer().world,
                    own, event.getFlags());
        } catch (RuntimeException e) {
            return 0;
        }
        return own.size();
    }

}
