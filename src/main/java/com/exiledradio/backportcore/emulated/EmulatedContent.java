package com.exiledradio.backportcore.emulated;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.structure.ModernPalette;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;

import javax.annotation.Nullable;

/**
 * Data packs Phase 8: content today's packs use that 1.12.2 lacks, emulated by Core. The marker entity
 * ({@link EntityMarker}), the display entities ({@link EntityDisplay}) and the light block ({@link BlockModernLight}),
 * registered with {@code dataPacks.enabled} (default on); today's ids ({@code minecraft:marker},
 * {@code minecraft:light[level=12]}) map to them, so packs, structures and commands that name them find them.
 * Dialogs are {@code emulated.dialog.Dialogs}.
 *
 * <p>Entity network ids 20-23 (Core's own: 0-3 are boats, the falling speleothem and the goat).
 *
 * @since 1.9.0
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class EmulatedContent {

    public static final ResourceLocation MARKER = new ResourceLocation(BackportCore.MOD_ID, "marker");
    public static final ResourceLocation BLOCK_DISPLAY = new ResourceLocation(BackportCore.MOD_ID, "block_display");
    public static final ResourceLocation ITEM_DISPLAY = new ResourceLocation(BackportCore.MOD_ID, "item_display");
    public static final ResourceLocation TEXT_DISPLAY = new ResourceLocation(BackportCore.MOD_ID, "text_display");
    public static final ResourceLocation LIGHT = new ResourceLocation(BackportCore.MOD_ID, "light");

    @Nullable
    private static BlockModernLight light;
    @Nullable
    private static Item lightItem;
    private static boolean entities;

    private EmulatedContent() {
    }

    /** @return whether Core registers the emulated content (decided once, at registration) */
    public static boolean active() {
        return CoreConfig.dataPacks.enabled;
    }

    /** @return Core's light block, or null when not registered */
    @Nullable
    public static BlockModernLight light() {
        return light;
    }

    /** @return Core's light item, or null */
    @Nullable
    public static Item lightItem() {
        return lightItem;
    }

    /** @return whether the marker and display entities are registered */
    public static boolean entities() {
        return entities;
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (!active()) {
            return;
        }
        light = new BlockModernLight();
        light.setRegistryName(LIGHT);
        light.setTranslationKey(BackportCore.MOD_ID + ".light");
        event.getRegistry().register(light);
        ModernPalette.map("minecraft:light", props -> {
            IBlockState s = light.getDefaultState();
            String level = props.get("level");
            if (level != null) {
                try {
                    s = s.withProperty(BlockModernLight.LEVEL, Math.max(0, Math.min(15, Integer.parseInt(level))));
                } catch (NumberFormatException ignored) {
                    // today's game refuses it; the default level stays
                }
            }
            return s;
        });
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (light == null) {
            return;
        }
        lightItem = new ItemBlock(light) {
            @Override
            public int getMetadata(int damage) {
                return damage & 15;
            }

            @Override
            public String getItemStackDisplayName(ItemStack stack) {
                // "Light" with its level, as today's item names it ("Light 12" is the block_state component's).
                String name = super.getItemStackDisplayName(stack);
                return stack.getMetadata() == 15 ? name : name + " " + stack.getMetadata();
            }
        }.setHasSubtypes(true);
        lightItem.setRegistryName(LIGHT);
        lightItem.setTranslationKey(BackportCore.MOD_ID + ".light");
        event.getRegistry().register(lightItem);
    }

    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        if (!active()) {
            return;
        }
        // Never sent to clients, as today's marker is not.
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityMarker.class).id(MARKER, 20)
                // Without a rate of its own the tracker divides by zero on the marker's first tick.
                .name(BackportCore.MOD_ID + ".marker").tracker(1, Integer.MAX_VALUE, false).build());
        register(event, EntityDisplay.BlockDisplay.class, BLOCK_DISPLAY, 21);
        register(event, EntityDisplay.ItemDisplay.class, ITEM_DISPLAY, 22);
        register(event, EntityDisplay.TextDisplay.class, TEXT_DISPLAY, 23);
        for (ResourceLocation id : new ResourceLocation[] {MARKER, BLOCK_DISPLAY, ITEM_DISPLAY, TEXT_DISPLAY}) {
            ModernPalette.entity("minecraft:" + id.getPath(), id);
        }
        entities = true;
        BackportCore.LOGGER.info("Data packs: marker, display entities and the light block registered.");
    }

    private static void register(RegistryEvent.Register<EntityEntry> event, Class<? extends Entity> type, ResourceLocation id, int network) {
        // Today's displays are tracked 10 chunks out and sent every tick.
        event.getRegistry().register(EntityEntryBuilder.create().entity(type).id(id, network).name(BackportCore.MOD_ID + "." + id.getPath())
                .tracker(160, 1, false).build());
    }
}
