package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.VanillaRevisions;

import com.google.common.collect.Ordering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.input.Mouse;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.BooleanSupplier;

import javax.imageio.ImageIO;

/**
 * The active effects beside an inventory as 1.18 and 1.21.11 draw them ({@link VanillaRevisions#effectsBesideInventory},
 * {@link VanillaRevisions#effectsFitText}; 26.3's {@code EffectsInInventory}), for every 1.12.2
 * {@code InventoryEffectRenderer} (the survival and creative inventories, and other mods' that extend it): a column
 * right of the inventory, which stays centered.
 *
 * <p>Patch P57 sends {@code InventoryEffectRenderer.drawScreen}'s {@code drawActivePotionEffects()} here; before 1.18
 * it runs 1.12.2's own. The backgrounds are the {@code container/inventory/effect_background*} sprites when a backport
 * supplies them, else the effect background of {@code container/inventory.png} (whichever texture layer drew it)
 * sliced as the sprites are; the icons are {@code inventory.png}'s, and Forge's {@code Potion.renderInventoryEffect}
 * still runs for mods' own effects.
 *
 * <p>Core's {@code lookAndFeel.inventoryEffects} picks the place ({@link CoreConfig.InventoryEffectsPlacement}). On
 * AUTO the column is compact (icons only) while JEI's or HEI's item list is shown, as modern JEI makes vanilla's
 * ({@code compactInventoryEffects}, by Forge's {@code ScreenEvent.RenderInventoryMobEffects}), and JEI keeps its list
 * clear of the compact backgrounds; on LEFT and in 1.12.2's look, of 1.12.2's column, so its bookmarks do.
 */
@SideOnly(Side.CLIENT)
public final class InventoryEffects {

    private static final ResourceLocation INVENTORY = new ResourceLocation("textures/gui/container/inventory.png");
    static final String SPRITE = "textures/gui/sprites/container/inventory/effect_background.png";
    static final String SPRITE_AMBIENT = "textures/gui/sprites/container/inventory/effect_background_ambient.png";
    static final String SPRITE_LARGE = "textures/gui/sprites/container/inventory/effect_background_large.png";
    static final String SPRITE_SMALL = "textures/gui/sprites/container/inventory/effect_background_small.png";

    /** The background's width in {@code inventory.png}: 140 in 1.12.2's, 120 in vanilla's since 1.14; a resource pack's can be either. */
    private static int sourceWidth = 140;

    private static Method vanilla;

    /** For the client self-test: effects drawn by Core, and the last frame's backgrounds (x, y, width each). */
    private static volatile int drawn;
    private static volatile int[] lastBackgrounds = new int[0];

    /** JEI's or HEI's item list is on screen; set by {@code compat/InventoryEffectsJei} when JEI's runtime starts. */
    private static volatile BooleanSupplier itemListShown;

    private static Field hasEffects;

    private InventoryEffects() {
    }

    private static CoreConfig.InventoryEffectsPlacement placement() {
        CoreConfig.InventoryEffectsPlacement p = CoreConfig.lookAndFeel.inventoryEffects;
        return p == null ? CoreConfig.InventoryEffectsPlacement.AUTO : p;
    }

    /** The column right of the inventory, 1.18's place: on AUTO from the 1.18 look on, or chosen. */
    public static boolean right() {
        switch (placement()) {
            case RIGHT:
            case COMPACT:
                return true;
            case AUTO:
                return VanillaRevisions.effectsBesideInventory();
            default:
                return false;
        }
    }

    /**
     * 1.12.2's column left of the inventory, for which the creative inventory moves right (the survival one's recipe book
     * centers it again): on AUTO before the 1.18 look, or chosen.
     */
    public static boolean left() {
        CoreConfig.InventoryEffectsPlacement p = placement();
        return p == CoreConfig.InventoryEffectsPlacement.LEFT
                || p == CoreConfig.InventoryEffectsPlacement.AUTO && !VanillaRevisions.effectsBesideInventory();
    }

    /** JEI (or HEI) is installed and AUTO may draw the right column compact for its item list. */
    private static boolean compactForJei() {
        return placement() == CoreConfig.InventoryEffectsPlacement.AUTO && itemListShown != null;
    }

    /** The right column is icons only this frame: COMPACT, or AUTO beside JEI's shown item list. */
    static boolean compact() {
        if (placement() == CoreConfig.InventoryEffectsPlacement.COMPACT) {
            return true;
        }
        if (!compactForJei()) {
            return false;
        }
        try {
            return itemListShown.getAsBoolean();
        } catch (LinkageError e) {
            // A JEI older than its 4.16 API.
            itemListShown = null;
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** P57: {@code InventoryEffectRenderer.drawScreen}'s {@code drawActivePotionEffects()}. */
    public static void draw(InventoryEffectRenderer gui) {
        if (left()) {
            drawVanilla(gui);
            return;
        }
        if (!right()) {
            lastBackgrounds = new int[0];
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int mouseX = Mouse.getX() * gui.width / mc.displayWidth;
        int mouseY = gui.height - Mouse.getY() * gui.height / mc.displayHeight - 1;
        render(gui, mc, mouseX, mouseY);
    }

    private static void drawVanilla(InventoryEffectRenderer gui) {
        try {
            if (vanilla == null) {
                vanilla = ReflectionHelper.findMethod(InventoryEffectRenderer.class, "drawActivePotionEffects", "func_147044_g");
            }
            vanilla.invoke(gui);
        } catch (Exception e) {
            BackportCore.LOGGER.error("Inventory effects: vanilla's drawActivePotionEffects failed", e);
        }
    }

    /** 26.3's {@code canSeeEffects}: at least 32 pixels right of the inventory. */
    public static boolean canSeeEffects(GuiContainer gui) {
        return gui.width - (gui.getGuiLeft() + gui.getXSize() + 2) >= 32;
    }

    /** The effects drawn, in 26.3's order (Forge's {@code shouldRender} leaves some out). */
    private static List<PotionEffect> shown(Minecraft mc) {
        Collection<PotionEffect> active = mc.player.getActivePotionEffects();
        List<PotionEffect> shown = new ArrayList<PotionEffect>();
        for (PotionEffect e : Ordering.natural().sortedCopy(active)) {
            if (e.getPotion().shouldRender(e)) {
                shown.add(e);
            }
        }
        return shown;
    }

    /**
     * 1.21.11: as wide as the text, at most the room less 7; 1.18: 120 when 120 fit; both 32 (compact) under 120, or
     * when {@code compact} (Forge's {@code RenderInventoryMobEffects.setCompact}, which modern JEI sets).
     */
    static int maxWidth(int available, boolean compact) {
        return available >= 120 && !compact ? (VanillaRevisions.effectsFitText() ? available - 7 : 120) : 32;
    }

    /** One effect's background width within {@link #maxWidth}: 26.3's {@code extractBackground}. */
    static int width(FontRenderer font, PotionEffect effect, int maxWidth) {
        if (!VanillaRevisions.effectsFitText()) {
            return maxWidth;
        }
        String name = name(effect);
        String duration = Potion.getPotionDurationString(effect, 1.0F);
        return Math.min(maxWidth, Math.max(32 + font.getStringWidth(name) + 7, 32 + font.getStringWidth(duration) + 7));
    }

    /**
     * Where this screen draws its effects: x, y, width and height (32) of each background, nothing when it draws none.
     * JEI's and HEI's item list and bookmarks keep clear of these ({@code compat/InventoryEffectsJei}), as modern JEI
     * does of vanilla's. Where AUTO compacts the column for JEI these are the compact backgrounds whether or not they
     * are compact this frame, as modern JEI's {@code InventoryEffectRendererGuiHandler} measures them: the list's
     * layout then never depends on itself.
     */
    public static int[] areas(InventoryEffectRenderer gui) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || !drawsEffects(gui)) {
            return new int[0];
        }
        if (left()) {
            return leftAreas(gui, mc);
        }
        if (!right()) {
            return new int[0];
        }
        int x = gui.getGuiLeft() + gui.getXSize() + 2;
        int available = gui.width - x;
        List<PotionEffect> shown = shown(mc);
        if (shown.isEmpty() || available < 32) {
            return new int[0];
        }
        int step = shown.size() > 5 ? 132 / (shown.size() - 1) : 33;
        int maxWidth = maxWidth(available, compactForJei() || placement() == CoreConfig.InventoryEffectsPlacement.COMPACT);
        int[] areas = new int[shown.size() * 4];
        for (int i = 0; i < shown.size(); i++) {
            areas[i * 4] = x;
            areas[i * 4 + 1] = gui.getGuiTop() + i * step;
            areas[i * 4 + 2] = width(mc.fontRenderer, shown.get(i), maxWidth);
            areas[i * 4 + 3] = 32;
        }
        return areas;
    }

    /** 1.12.2's {@code drawActivePotionEffects}: 140 by 32 from {@code guiLeft - 124}, spaced by all active effects. */
    private static int[] leftAreas(InventoryEffectRenderer gui, Minecraft mc) {
        Collection<PotionEffect> active = mc.player.getActivePotionEffects();
        List<PotionEffect> shown = shown(mc);
        if (shown.isEmpty()) {
            return new int[0];
        }
        int step = active.size() > 5 ? 132 / (active.size() - 1) : 33;
        int[] areas = new int[shown.size() * 4];
        for (int i = 0; i < shown.size(); i++) {
            areas[i * 4] = gui.getGuiLeft() - 124;
            areas[i * 4 + 1] = gui.getGuiTop() + i * step;
            areas[i * 4 + 2] = 140;
            areas[i * 4 + 3] = 32;
        }
        return areas;
    }

    /**
     * {@code InventoryEffectRenderer.hasActivePotionEffects}: drawScreen draws the effects only then (the survival
     * inventory clears it while the recipe book is open).
     */
    private static boolean drawsEffects(InventoryEffectRenderer gui) {
        try {
            if (hasEffects == null) {
                hasEffects = ReflectionHelper.findField(InventoryEffectRenderer.class, "hasActivePotionEffects", "field_147045_u");
            }
            return hasEffects.getBoolean(gui);
        } catch (Exception e) {
            return true; // another mod changed the field: as if there were effects
        }
    }

    static void render(GuiContainer gui, Minecraft mc, int mouseX, int mouseY) {
        int x = gui.getGuiLeft() + gui.getXSize() + 2;
        int available = gui.width - x;
        List<PotionEffect> shown = shown(mc);
        if (shown.isEmpty() || available < 32) {
            lastBackgrounds = new int[0];
            return;
        }
        int step = 33;
        if (shown.size() > 5) {
            step = 132 / (shown.size() - 1);
        }
        boolean fit = VanillaRevisions.effectsFitText();
        int maxWidth = maxWidth(available, compact());
        FontRenderer font = mc.fontRenderer;
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        int y = gui.getGuiTop();
        int[] backgrounds = new int[shown.size() * 3];
        List<String> tooltip = null;
        for (int i = 0; i < shown.size(); i++) {
            PotionEffect effect = shown.get(i);
            Potion potion = effect.getPotion();
            String name = name(effect);
            String duration = Potion.getPotionDurationString(effect, 1.0F);
            int width = width(font, effect, maxWidth);
            background(mc, x, y, width, effect.getIsAmbient() && fit);
            backgrounds[i * 3] = x;
            backgrounds[i * 3 + 1] = y;
            backgrounds[i * 3 + 2] = width;
            boolean wide = !fit && width == 120;
            if (potion.hasStatusIcon()) {
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                mc.getTextureManager().bindTexture(INVENTORY);
                int index = potion.getStatusIconIndex();
                gui.drawTexturedModalRect(x + (wide ? 6 : 7), y + 7, index % 8 * 18, 198 + index / 8 * 18, 18, 18);
            }
            potion.renderInventoryEffect(effect, gui, x, y, 0.0F);
            boolean compact;
            if (fit) {
                int maxText = width - 32 - 7;
                if (maxText > 0 && potion.shouldRenderInvText(effect)) {
                    boolean clip = font.getStringWidth(name) > maxText;
                    font.drawStringWithShadow(clip ? font.trimStringToWidth(name, maxText) : name, x + 32, y + 7, 0xFFFFFF);
                    font.drawStringWithShadow(duration, x + 32, y + 7 + 9, 0x808080);
                    compact = clip;
                } else {
                    compact = maxText <= 0;
                }
            } else if (wide) {
                if (potion.shouldRenderInvText(effect)) {
                    // 1.18's renderLabels: name at x + 28, y + 6, time 10 below in 0x7F7F7F.
                    font.drawStringWithShadow(name, x + 10 + 18, y + 6, 0xFFFFFF);
                    font.drawStringWithShadow(duration, x + 10 + 18, y + 6 + 10, 0x7F7F7F);
                }
                compact = false;
            } else {
                compact = true;
            }
            if (compact && mouseX >= x && mouseX <= x + (fit ? width : 33) && mouseY >= y && mouseY <= y + step) {
                tooltip = Arrays.asList(name, duration);
            }
            y += step;
        }
        GlStateManager.enableDepth();
        lastBackgrounds = backgrounds;
        drawn++;
        if (tooltip != null) {
            gui.drawHoveringText(tooltip, mouseX, mouseY);
            GlStateManager.disableLighting();
        }
    }

    /** 1.12.2's name with 26.3's levels: II to X ({@code enchantment.level.2} to {@code .10}) for amplifiers 1 to 9. */
    public static String name(PotionEffect effect) {
        String name = I18n.format(effect.getPotion().getName());
        int amplifier = effect.getAmplifier();
        if (VanillaRevisions.effectsFitText() ? amplifier >= 1 && amplifier <= 9 : amplifier >= 1 && amplifier <= 3) {
            name = name + " " + I18n.format("enchantment.level." + (amplifier + 1));
        }
        return name;
    }

    /**
     * One effect's background, {@code width} by 32: the supplied sprite (1.21.11's nine-slice, or 1.20.2's large and
     * small ones), else {@code inventory.png}'s 32 high background sliced with 4 pixel edges.
     */
    private static void background(Minecraft mc, int x, int y, int width, boolean ambient) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0.0F);
        String nine = ambient && Presentation.asset(SPRITE_AMBIENT) != null ? SPRITE_AMBIENT : SPRITE;
        if (VanillaRevisions.effectsFitText() && Presentation.asset(nine) != null) {
            mc.getTextureManager().bindTexture(new ResourceLocation(nine));
            SystemToasts.nineSlice(width, 32, 0, 0, 32, 32, 32, 32, 4, 4, 4, 4);
        } else if (width == 120 && Presentation.asset(SPRITE_LARGE) != null) {
            mc.getTextureManager().bindTexture(new ResourceLocation(SPRITE_LARGE));
            SystemToasts.nineSlice(120, 32, 0, 0, 120, 32, 120, 32, 4, 4, 4, 4);
        } else if (width == 32 && Presentation.asset(SPRITE_SMALL) != null) {
            mc.getTextureManager().bindTexture(new ResourceLocation(SPRITE_SMALL));
            SystemToasts.nineSlice(32, 32, 0, 0, 32, 32, 32, 32, 4, 4, 4, 4);
        } else {
            mc.getTextureManager().bindTexture(INVENTORY);
            SystemToasts.nineSlice(width, 32, 0, 166, sourceWidth, 32, 256, 256, 4, 4, 4, 4);
        }
        GlStateManager.popMatrix();
    }

    /** On each resource reload: {@link #sourceWidth} from the picture in use, by whether its strip goes on after 120. */
    static void measure(IResourceManager manager) {
        sourceWidth = 140;
        try (IResource resource = manager.getResource(INVENTORY)) {
            BufferedImage image = ImageIO.read(resource.getInputStream());
            if (image != null && image.getRGB(image.getWidth() * 130 / 256, image.getHeight() * 182 / 256) >>> 24 == 0) {
                sourceWidth = 120;
            }
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Inventory effects: {} could not be read: {}", INVENTORY, e.toString());
        }
    }

    /** For Core's self-tests: {@link #sourceWidth}. */
    public static int sourceWidthForTests() {
        return sourceWidth;
    }

    /** Forge's handler; registered by Core's client init. */
    public static final class Events {
        /**
         * From 1.18 the inventory no longer moves right for the effects (Forge's own way to keep it centered); only
         * 1.12.2's left column moves it.
         */
        @SubscribeEvent
        public void onShift(GuiScreenEvent.PotionShiftEvent event) {
            if (!left()) {
                event.setCanceled(true);
            }
        }
    }

    /** For Core's self-tests: {@link #drawn}. */
    public static int drawnForTests() {
        return drawn;
    }

    /** For Core's self-tests: {@link #lastBackgrounds}. */
    public static int[] lastBackgroundsForTests() {
        return lastBackgrounds;
    }

    /** JEI's or HEI's item list: whether it is on screen. */
    public static void setItemList(BooleanSupplier value) {
        itemListShown = value;
    }

    /** For Core's self-tests: {@link #itemListShown}. */
    public static BooleanSupplier itemListShownForTests() {
        return itemListShown;
    }
}
