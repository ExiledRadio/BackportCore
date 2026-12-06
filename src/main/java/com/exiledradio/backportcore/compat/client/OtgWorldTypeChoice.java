package com.exiledradio.backportcore.compat.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Patch P132's hooks ({@code asm.OtgWorldTypeTransformer}): the overworld's "Preset" button on Open Terrain
 * Generator's world settings screen cycles the world type. First the preset (an OTG world, as OTG makes it), then
 * every other world type that can be created. Create makes the world with the type shown. OTG's other dimensions
 * keep their settings whatever the overworld's type. Only while creating a world from the main menu.
 */
@SideOnly(Side.CLIENT)
public final class OtgWorldTypeChoice {

    private static final String DIMENSION_LIST = "com.pg85.otg.forge.gui.dimensions.OTGGuiDimensionList";
    private static final String PRESET_LIST = "com.pg85.otg.forge.gui.presets.OTGGuiPresetList";

    /** The chosen world type; null for the preset (OTG). */
    @Nullable
    private static WorldType chosen;
    private static boolean warned;

    private OtgWorldTypeChoice() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new OtgWorldTypeChoice());
    }

    /** A new create-world visit starts on the preset. */
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        GuiScreen gui = event.getGui();
        if (gui instanceof GuiMainMenu || gui != null && gui.getClass().getName().endsWith(".OTGGuiWorldSelection")) {
            chosen = null;
        }
    }

    /** KeyEntry.drawEntry: the overworld's Preset button is usable, and shows the choice. */
    public static boolean showButtons(boolean show, Object entry) {
        try {
            if (!overworldPreset(entry)) {
                return show;
            }
            GuiButton button = (GuiButton) field(entry, "btnSettingEntry");
            Object setting = field(entry, "settingEntry");
            button.displayString = chosen != null ? I18n.format(chosen.getTranslationKey())
                    : String.valueOf(setting.getClass().getMethod("getValueString").invoke(setting));
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
            return show;
        }
    }

    /** KeyEntry.mousePressed: the overworld's preset list is not opened; the choice moves on instead. */
    public static void display(Minecraft mc, GuiScreen screen) {
        try {
            if (screen != null && PRESET_LIST.equals(screen.getClass().getName()) && mc.world == null) {
                Object dimensions = field(screen, "previousMenu");
                if (dimensions != null && DIMENSION_LIST.equals(dimensions.getClass().getName())
                        && ((Number) field(dimensions, "selectedDimensionIndex")).intValue() == 0) {
                    set(dimensions, "selectingPresetForDimension", false);
                    set(dimensions, "selectPresetForDimensionMenu", null);
                    chosen = next(chosen);
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
        mc.displayGuiScreen(screen);
    }

    /** OTGGuiDimensionList.confirmClicked: the type the world is made with. */
    public static WorldType worldType(WorldType otg) {
        return chosen != null ? chosen : otg;
    }

    /** OTGGuiDimensionList.confirmClicked: OTG's generator options only for an OTG world. */
    public static String generatorOptions(String otg) {
        return chosen != null ? "" : otg;
    }

    /** @return the type after this one, or null (the preset) after the last */
    @Nullable
    static WorldType next(@Nullable WorldType current) {
        List<WorldType> types = new ArrayList<WorldType>();
        for (WorldType t : WorldType.WORLD_TYPES) {
            if (t != null && t.canBeCreated() && !"OTG".equals(t.getName())) {
                types.add(t);
            }
        }
        int at = current == null ? -1 : types.indexOf(current);
        return at + 1 < types.size() ? types.get(at + 1) : null;
    }

    private static boolean overworldPreset(Object entry) throws ReflectiveOperationException {
        if (Minecraft.getMinecraft().world != null) {
            return false;
        }
        Object setting = field(entry, "settingEntry");
        if (setting == null || !"Preset".equals(field(setting, "name"))) {
            return false;
        }
        Object settings = field(entry, "parent");
        Object dimensions = settings == null ? null : field(settings, "controlsScreen");
        return dimensions != null && ((Number) field(dimensions, "selectedDimensionIndex")).intValue() == 0;
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field f = find(owner.getClass(), name);
        return f.get(owner);
    }

    private static void set(Object owner, String name, Object value) throws ReflectiveOperationException {
        find(owner.getClass(), name).set(owner, value);
    }

    private static Field find(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // superclass next
            }
        }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }

    private static void warn(Exception e) {
        if (!warned) {
            warned = true;
            BackportCore.LOGGER.warn("OTG world type choice: this OTG version's screen could not be read ({})", e.toString());
        }
    }
}
