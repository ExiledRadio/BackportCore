package com.exiledradio.backportcore.worldgen.pack.host.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.client.NewWorldPacksClient;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.worldgen.pack.gen.Layers;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorldType;
import com.exiledradio.backportcore.worldgen.pack.host.Presets;
import com.google.gson.JsonElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiCreateFlatWorld;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiFlatPresets;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Create New World offers the world presets of the data packs chosen for it: World Type goes through them after
 * 1.12.2's types (with Shift or Alt held, those of today's {@code extended} tag too), and the superflat preset list
 * ends with the packs'.
 */
@SideOnly(Side.CLIENT)
public final class PresetsClient {
    private static final int WORLD_TYPE = 5;

    private static final Field SELECTED = ObfuscationReflectionHelper.findField(GuiCreateWorld.class, "field_146331_K");
    private static final Field PARENT = ObfuscationReflectionHelper.findField(GuiFlatPresets.class, "field_146432_g");
    private static final Field CREATE_WORLD = ObfuscationReflectionHelper.findField(GuiCreateFlatWorld.class, "field_146385_f");
    private static final Field TYPED = ObfuscationReflectionHelper.findField(GuiFlatPresets.class, "field_146433_u");

    /** The packs the lists below are of. */
    @Nullable
    private static List<String> from;
    private static List<String> normal = Collections.emptyList();
    private static List<String> extended = Collections.emptyList();
    private static List<String> flat = Collections.emptyList();
    @Nullable
    private static Layers data;

    @Nullable
    private List<Object> flatList;
    private Constructor<?> flatEntry;
    private final List<Object> added = new ArrayList<Object>();

    /** Reads what the packs of a Create New World screen have, if they are others than last time. */
    private static void look(GuiScreen gui) {
        List<PackRepository.Pack> packs = Collections.emptyList();
        if (PackRepository.active() && CoreConfig.dataPacks.worldGeneration) {
            NewWorldPacks chosen = NewWorldPacksClient.choice(gui);
            packs = (chosen == null ? new NewWorldPacks() : chosen).selected();
        }
        List<String> now = new ArrayList<String>();
        for (PackRepository.Pack p : packs) {
            now.add(p.file + " " + p.file.lastModified());
        }
        if (now.equals(from)) {
            return;
        }
        from = now;
        normal = extended = flat = Collections.emptyList();
        data = null;
        if (packs.isEmpty()) {
            return;
        }
        try {
            data = new Layers(DataPacks.layers(packs));
            normal = Presets.offered(data, "world_preset", "minecraft:normal");
            extended = Presets.offered(data, "world_preset", "minecraft:normal", "minecraft:extended");
            flat = Presets.offered(data, "flat_level_generator_preset", "minecraft:visible");
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("The data packs' world presets can't be read.", e);
        }
    }

    @Nullable
    private static WorldType type(GuiCreateWorld gui) throws IllegalAccessException {
        return WorldType.WORLD_TYPES[SELECTED.getInt(gui)];
    }

    private static boolean known(String options) {
        for (String id : flat) {
            if (options.equals(Presets.flat(id))) {
                return true;
            }
        }
        return extended.contains(options);
    }

    // ---- Create New World

    /** Before the screen's own button texts are made. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onInit(GuiScreenEvent.InitGuiEvent.Pre event) {
        try {
            if (event.getGui() instanceof GuiCreateWorld) {
                GuiCreateWorld gui = (GuiCreateWorld) event.getGui();
                look(gui);
                PackWorldType.setShown(normal.isEmpty() ? null : normal.get(0));
                if (type(gui) == Presets.TYPE) {
                    if (known(gui.chunkProviderSettingsJson)) {
                        PackWorldType.setShown(gui.chunkProviderSettingsJson);
                    } else {
                        // Its pack was taken out again.
                        SELECTED.setInt(gui, WorldType.DEFAULT.getId());
                        gui.chunkProviderSettingsJson = "";
                    }
                }
            } else if (event.getGui() instanceof GuiFlatPresets) {
                this.list((GuiFlatPresets) event.getGui());
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCore.LOGGER.error("Create New World can't offer the data packs' presets.", e);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        try {
            if (event.getGui() instanceof GuiFlatPresets) {
                if (event.getButton().id == 0 && event.getButton().enabled && take((GuiFlatPresets) event.getGui())) {
                    event.setCanceled(true);
                }
                return;
            }
            if (!(event.getGui() instanceof GuiCreateWorld) || event.getButton().id != WORLD_TYPE || !event.getButton().enabled) {
                return;
            }
            GuiCreateWorld gui = (GuiCreateWorld) event.getGui();
            List<String> all = GuiScreen.isShiftKeyDown() || GuiScreen.isAltKeyDown() ? extended : normal;
            if (type(gui) != Presets.TYPE) {
                PackWorldType.setShown(all.isEmpty() ? null : all.get(0));
                return;
            }
            int next = all.indexOf(gui.chunkProviderSettingsJson) + 1;
            if (next > 0 && next < all.size()) {
                PackWorldType.setShown(all.get(next));
                gui.chunkProviderSettingsJson = all.get(next);
                ObfuscationReflectionHelper.findMethod(GuiCreateWorld.class, "func_146319_h", void.class).invoke(gui);
                event.getButton().playPressSound(Minecraft.getMinecraft().getSoundHandler());
                event.setCanceled(true);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCore.LOGGER.error("The data packs' presets can't be gone through.", e);
        }
    }

    /** 1.12.2 went to the next type, and emptied the options. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onActionDone(GuiScreenEvent.ActionPerformedEvent.Post event) {
        if (event.getGui() instanceof GuiCreateWorld && event.getButton().id == WORLD_TYPE && PackWorldType.shown() != null) {
            GuiCreateWorld gui = (GuiCreateWorld) event.getGui();
            try {
                if (type(gui) == Presets.TYPE && gui.chunkProviderSettingsJson.isEmpty()) {
                    gui.chunkProviderSettingsJson = PackWorldType.shown();
                }
            } catch (IllegalAccessException e) {
                BackportCore.LOGGER.error("The data packs' preset can't be chosen.", e);
            }
        }
    }

    // ---- superflat presets

    @SuppressWarnings("unchecked")
    private void list(GuiFlatPresets gui) throws ReflectiveOperationException {
        look((GuiScreen) CREATE_WORLD.get(PARENT.get(gui)));
        if (this.flatList == null) {
            this.flatList = (List<Object>) ObfuscationReflectionHelper.findField(GuiFlatPresets.class, "field_146431_f").get(null);
            this.flatEntry = this.flatList.get(0).getClass().getDeclaredConstructor(Item.class, int.class, String.class, String.class);
            this.flatEntry.setAccessible(true);
        }
        this.flatList.removeIf(o -> this.added.stream().anyMatch(a -> a == o));
        this.added.clear();
        for (String id : flat) {
            JsonElement file = data == null ? null : data.json("flat_level_generator_preset", id);
            JsonElement display = file == null ? null : file.getAsJsonObject().get("display");
            ItemStack icon = display == null ? null
                    : ModernItems.stack(display.isJsonObject() ? display.getAsJsonObject().get("id").getAsString() : display.getAsString());
            if (icon == null || icon.isEmpty()) {
                icon = new ItemStack(Blocks.BARRIER);
            }
            String name = I18n.format("flat_world_preset." + id.replace(':', '.').replace('/', '.'));
            Object entry = this.flatEntry.newInstance(icon.getItem(), icon.getMetadata(), name, id);
            this.flatList.add(entry);
            this.added.add(entry);
        }
    }

    /** Use Preset, with a pack's id in the box: the world is that preset's as it is, so it leaves the superflat screens. */
    private static boolean take(GuiFlatPresets gui) throws ReflectiveOperationException {
        String id = ((GuiTextField) TYPED.get(gui)).getText().trim();
        if (!flat.contains(id)) {
            return false;
        }
        GuiCreateWorld create = (GuiCreateWorld) CREATE_WORLD.get(PARENT.get(gui));
        SELECTED.setInt(create, Presets.TYPE.getId());
        create.chunkProviderSettingsJson = Presets.flat(id);
        Minecraft.getMinecraft().displayGuiScreen(create);
        return true;
    }
}
