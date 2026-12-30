package com.exiledradio.backportcore.horse.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import javax.annotation.Nullable;

import org.apache.logging.log4j.Level;

import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.util.BackportCheck;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.util.ModOwner;
import com.exiledradio.backportcore.worn.client.GearLayer;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.HorseArmorType;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.14's {@code HorseArmorLayer} (19w08a): the horse's armor drawn on a copy of the model grown by 0.1, untinted when
 * the horse is hurt and shown on an invisible horse, and leather in its dye color. Before 1.14 the armor is baked into
 * the horse's texture ({@link #asLayer}); leather, tinted, is always this layer's.
 *
 * <p>Iron, gold and diamond take 1.14's textures by their 1.12.2 names, which the modern pack serves; leather horse
 * armor (Village &amp; Pillage Backport's {@code leather_horse_armor}) takes 1.14's leather texture and netherite horse armor
 * (Tricky Trials Backport's {@code netherite_horse_armor}) 26.3's netherite one, both shipped by Core. Another
 * mod's horse armor names its own texture ({@code Item#getHorseArmorTexture}), laid out for 1.12.2's model: it would
 * not fit this one, so it is not drawn here, and a "Backport check" line names it once.
 */
@SideOnly(Side.CLIENT)
class ModernHorseArmorLayer implements LayerRenderer<AbstractHorse> {

    static final ResourceLocation LEATHER = new ResourceLocation("backportcore", "textures/entity/horse/armor/horse_armor_leather.png");
    /** 1.21.11's netherite horse armor (Tricky Trials Backport's {@code netherite_horse_armor}), 26.3's {@code horse_body/netherite}. */
    static final ResourceLocation NETHERITE = new ResourceLocation("backportcore", "textures/entity/horse/armor/horse_armor_netherite.png");
    /** 1.14's leather default ({@code DyeableLeatherItem}, 10511680). */
    private static final int LEATHER_DEFAULT = 0xA06540;

    @Nullable
    private static DataParameter<ItemStack> armorStack;
    private static boolean looked;
    private static final Set<Item> UNFIT = new HashSet<Item>();

    private final ModernHorseRender renderer;
    private final ModernHorseModel model = new ModernHorseModel(0.1F);

    ModernHorseArmorLayer(ModernHorseRender renderer) {
        this.renderer = renderer;
    }

    @Override
    public void doRenderLayer(AbstractHorse entity, float limbSwing, float limbSwingAmount, float partialTicks,
                              float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        if (!(entity instanceof EntityHorse)) {
            return;
        }
        EntityHorse horse = (EntityHorse) entity;
        ItemStack stack = armor(horse);
        ResourceLocation texture = texture(horse, stack);
        if (texture == null || texture != LEATHER && !asLayer()) {
            // Baked into the horse's texture (ModernHorseRender), as before 1.14.
            return;
        }
        this.model.setModelAttributes(this.renderer.getMainModel());
        this.model.setLivingAnimations(horse, limbSwing, limbSwingAmount, partialTicks);
        this.renderer.bindTexture(texture);
        if (texture == LEATHER) {
            int color = leatherColor(stack);
            GlStateManager.color((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
        } else {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
        this.model.render(horse, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static Method villageArmorLayer;
    private static boolean villageLooked;

    /**
     * @return true when horse armor is drawn as a layer, 1.14's (19w08a) way: Village &amp; Pillage Backport's
     *         {@code mechanics.horseArmorLayer} decides when it is installed, else whether a backport of 1.14 or later
     *         is; otherwise the armor is baked into the horse's texture, as 1.13 did (it reddens with the horse when
     *         hurt and hides with an invisible horse)
     */
    static boolean asLayer() {
        if (!villageLooked) {
            villageLooked = true;
            if (Loader.isModLoaded(ModIds.VILLAGE_AND_PILLAGE)) {
                try {
                    villageArmorLayer = Class.forName("com.exiledradio.villagerbackport.mechanics.client.HorseArmorClient")
                            .getMethod("active");
                } catch (ReflectiveOperationException | RuntimeException e) {
                    BackportCheck.failedOnce("horse-armor-layer", "horse armor: could not ask Village & Pillage Backport"
                            + " whether horse armor is a layer; it is, as in 1.14", e);
                }
            }
        }
        if (villageArmorLayer != null) {
            try {
                return (Boolean) villageArmorLayer.invoke(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                villageArmorLayer = null;
            }
        }
        return Presentation.installedNewest().isAtLeast("1.14");
    }

    /** @return the armor's texture for the newer model, or null for none (or one laid out for 1.12.2's model) */
    @Nullable
    static ResourceLocation texture(EntityHorse horse, ItemStack stack) {
        if (GearLayer.instead(horse, false)) {
            return null;
        }
        HorseArmorType type;
        if (stack.isEmpty()) {
            // A vanilla server syncs only the armor type.
            type = horse.getHorseArmorType();
        } else {
            Item item = stack.getItem();
            if (item == Items.IRON_HORSE_ARMOR) {
                type = HorseArmorType.IRON;
            } else if (item == Items.GOLDEN_HORSE_ARMOR) {
                type = HorseArmorType.GOLD;
            } else if (item == Items.DIAMOND_HORSE_ARMOR) {
                type = HorseArmorType.DIAMOND;
            } else if (item.getRegistryName() != null && "leather_horse_armor".equals(item.getRegistryName().getPath())) {
                return LEATHER;
            } else if (item.getRegistryName() != null && "netherite_horse_armor".equals(item.getRegistryName().getPath())) {
                return NETHERITE;
            } else {
                return modded(horse, stack);
            }
        }
        switch (type) {
            case IRON:
                return vanilla("iron");
            case GOLD:
                return vanilla("gold");
            case DIAMOND:
                return vanilla("diamond");
            default:
                return null;
        }
    }

    private static ResourceLocation vanilla(String name) {
        return new ResourceLocation("textures/entity/horse/armor/horse_armor_" + name + ".png");
    }

    @Nullable
    private static ResourceLocation modded(EntityLiving horse, ItemStack stack) {
        String name = stack.getItem().getHorseArmorTexture(horse, stack);
        if (name == null) {
            return null;
        }
        ResourceLocation location = new ResourceLocation(name);
        if ("minecraft".equals(location.getNamespace()) && location.getPath().startsWith("textures/entity/horse/armor/horse_armor_")) {
            // A vanilla armor's texture under another item: the modern pack serves 1.14's.
            return location;
        }
        if (UNFIT.add(stack.getItem())) {
            BackportCheck.log(Level.INFO, "horse-armor:" + stack.getItem().getRegistryName(), "horse armor "
                    + stack.getItem().getRegistryName() + " from " + ModOwner.ofClass(stack.getItem().getClass())
                    + " has a texture for 1.12.2's horse model (" + name + "), which does not fit the newer one; Backport Core"
                    + " does not draw it on the newer horse model. Turn off Core's modern textures to see it.");
        }
        return null;
    }

    private static int leatherColor(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && tag.hasKey("display", 10) && tag.getCompoundTag("display").hasKey("color", 3)) {
            return tag.getCompoundTag("display").getInteger("color");
        }
        return LEATHER_DEFAULT;
    }

    /** The armor stack, from Forge's synced {@code HORSE_ARMOR_STACK}, which has no getter. */
    @SuppressWarnings("unchecked")
    static ItemStack armor(EntityHorse horse) {
        if (!looked) {
            looked = true;
            try {
                Field field = ReflectionHelper.findField(EntityHorse.class, "HORSE_ARMOR_STACK");
                field.setAccessible(true);
                armorStack = (DataParameter<ItemStack>) field.get(null);
            } catch (Exception e) {
                BackportCheck.failedOnce("horse-armor-stack", "horse armor: no HORSE_ARMOR_STACK on EntityHorse; only"
                        + " vanilla armor types are drawn on the newer horse model", e);
            }
        }
        return armorStack == null ? ItemStack.EMPTY : horse.getDataManager().get(armorStack);
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
