package com.exiledradio.backportcore.item;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * 1.13's debug stick for every backport install: {@code backportcore:debug_stick} ({@link ItemDebugStick}). Since Core
 * 1.5.1; Update Aquatic Backport had it ({@code updateaquaticbackport:debug_stick}) until its 1.3.1.
 *
 * <h2>Older Update Aquatic jars</h2>
 * Registered late, after every other mod's items: when an Update Aquatic before 1.3.1 has registered its own stick,
 * Core registers none, so the game has one debug stick either way. The two names follow whichever is registered, by
 * {@code MissingMappings}: a world's {@code updateaquaticbackport:debug_stick} stacks become Core's, and (an older
 * Update Aquatic put back) Core's become Update Aquatic's. Both items keep their selections in the same
 * {@code DebugProperty} tag, so a stick carries over as it is.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class DebugStick {

    public static final ResourceLocation ID = new ResourceLocation(BackportCore.MOD_ID, "debug_stick");
    /** Update Aquatic Backport's stick, before its 1.3.1. */
    public static final ResourceLocation LEGACY_ID = new ResourceLocation(ModIds.UPDATE_AQUATIC, "debug_stick");

    @Nullable
    private static ItemDebugStick item;

    /** For the self-test and the log: names remapped since start. */
    private static volatile int remapped;

    private DebugStick() {
    }

    /** @return Core's debug stick, or null when an older Update Aquatic Backport registered its own */
    @Nullable
    public static ItemDebugStick coreItem() {
        return item;
    }

    /** @return the game's debug stick: Core's, or an older Update Aquatic Backport's; null if neither is registered */
    @Nullable
    public static Item item() {
        if (item != null) {
            return item;
        }
        Item legacy = ForgeRegistries.ITEMS.getValue(LEGACY_ID);
        return legacy != null && LEGACY_ID.equals(legacy.getRegistryName()) ? legacy : null;
    }

    /** Last, so an older Update Aquatic Backport's stick is in by now. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (event.getRegistry().containsKey(LEGACY_ID)) {
            item = null;
            BackportCore.LOGGER.info("Debug stick: {} is registered (Update Aquatic Backport before 1.3.1), so Core registers none.", LEGACY_ID);
            return;
        }
        item = new ItemDebugStick();
        item.setRegistryName(ID);
        item.setTranslationKey(BackportCore.MOD_ID + ".debug_stick");
        item.setCreativeTab(null);
        event.getRegistry().register(item);
    }

    /**
     * Attacking a block with Core's stick selects a property: 1.14's {@code canPlayerBreakBlockWhileHolding}, which
     * 1.12.2 lacks. Cancelled on both sides, so the block is never broken (or broken and put back on the client). An
     * older Update Aquatic's stick is its own class, which its own handler takes.
     */
    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        ItemStack held = event.getEntityPlayer().getHeldItemMainhand();
        if (event.getHand() != EnumHand.MAIN_HAND || !(held.getItem() instanceof ItemDebugStick)) {
            return;
        }
        event.setCanceled(true);
        if (!event.getWorld().isRemote) {
            ((ItemDebugStick) held.getItem()).handleClick(event.getEntityPlayer(), event.getWorld().getBlockState(event.getPos()),
                    event.getWorld(), event.getPos(), false, held);
        }
    }

    /** Every mod's missing names: the old one is under Update Aquatic's id, not Core's. */
    @SubscribeEvent
    public static void missingItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> m : event.getAllMappings()) {
            ResourceLocation to = ID.equals(m.key) ? LEGACY_ID : LEGACY_ID.equals(m.key) ? ID : null;
            Item target = to == null ? null : ForgeRegistries.ITEMS.getValue(to);
            if (target != null && to.equals(target.getRegistryName())) {
                m.remap(target);
                remapped++;
                BackportCore.LOGGER.info("Debug stick: saved {} stacks now load as {}.", m.key, to);
            }
        }
    }

    public static int remapped() {
        return remapped;
    }
}
