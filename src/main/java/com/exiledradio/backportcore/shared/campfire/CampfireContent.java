package com.exiledradio.backportcore.shared.campfire;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.creative.CreativePlacement;
import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * 1.14's campfire, Backport Core's since 1.5.1 ({@code backportcore:campfire}; docs/SHARED_BLOCKS.md): Village &amp;
 * Pillage Backport's block, tile entity, cooking and smoke, moved here unchanged, because Buzzy Bees Backport needs it
 * too (a lit campfire under a hive calms bees) and kept its own copy, {@code buzzybeesbackport:campfire}, whenever V&amp;P
 * was absent. A world that had either one opened with the other stopped at Forge's missing-blocks prompt.
 *
 * <h2>Older names</h2>
 * Blocks and items: Core owns {@code campfire} in the ownership table, so {@code ownership.CopyRemapping} renames
 * {@code villagerbackport:campfire} and {@code buzzybeesbackport:campfire} to Core's (same states, same metadata: lit,
 * signal fire, facing). Tile entities have no missing-mapping event in 1.12.2, so each old tile entity id is registered
 * here with a subclass ({@link Legacy}) that loads what was cooking and saves under Core's id from then on.
 *
 * <h2>Settings</h2>
 * Cook time and the extra and excluded foods stay in V&amp;P's and Buzzy Bees' configs ({@code campfire.*}); each mod
 * hands its values here with {@link #settings}. V&amp;P's win when both are installed. With neither, 1.14's defaults.
 *
 * @since 1.5.1
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class CampfireContent {

    public static final ResourceLocation ID = new ResourceLocation(BackportCore.MOD_ID, "campfire");

    /** Older tile entity ids, each loaded as Core's ({@link Legacy}). */
    public static final String[] OLD_MODS = {ModIds.VILLAGE_AND_PILLAGE, ModIds.BUZZY_BEES};

    @Nullable
    public static BlockCampfire campfire;

    @Nullable
    public static SoundEvent crackle;

    /** Whether Core registers the campfire in this game; false beside an older V&P or Buzzy Bees (shared/SharedBlocks). */
    private static boolean active = true;

    private static final Map<String, Settings> SETTINGS = new LinkedHashMap<String, Settings>();
    @Nullable
    private static Consumer<EntityPlayer> cookStat;

    private static SimpleNetworkWrapper channel;

    private CampfireContent() {
    }

    /** From SharedBlocks.preInit. */
    public static void setActive(boolean registering) {
        active = registering;
    }

    /** @return true if Core registers the campfire in this game */
    public static boolean active() {
        return active;
    }

    // ---- settings other mods keep

    private static final class Settings {
        final IntSupplier cookTime;
        final Supplier<String[]> extraFoods;
        final Supplier<String[]> excludedFoods;

        Settings(IntSupplier cookTime, Supplier<String[]> extraFoods, Supplier<String[]> excludedFoods) {
            this.cookTime = cookTime;
            this.extraFoods = extraFoods;
            this.excludedFoods = excludedFoods;
        }
    }

    /** A mod's campfire settings, read each time they are used. Call from pre-init. */
    public static synchronized void settings(String modId, IntSupplier cookTime, Supplier<String[]> extraFoods,
                                             Supplier<String[]> excludedFoods) {
        SETTINGS.put(modId, new Settings(cookTime, extraFoods, excludedFoods));
    }

    @Nullable
    private static synchronized Settings current() {
        Settings vp = SETTINGS.get(ModIds.VILLAGE_AND_PILLAGE);
        if (vp != null) {
            return vp;
        }
        return SETTINGS.isEmpty() ? null : SETTINGS.values().iterator().next();
    }

    /**
     * @return true if a mod keeps the campfire's settings (Village &amp; Pillage or Buzzy Bees); false: 1.14's defaults
     * @since 1.9.0
     */
    public static boolean hasSettings() {
        return current() != null;
    }

    /** @return ticks food takes to cook (1.14: 600) */
    public static int cookTime() {
        Settings s = current();
        return s == null ? 600 : s.cookTime.getAsInt();
    }

    static String[] extraFoods() {
        Settings s = current();
        return s == null ? new String[0] : s.extraFoods.get();
    }

    static String[] excludedFoods() {
        Settings s = current();
        return s == null ? new String[0] : s.excludedFoods.get();
    }

    /** V&amp;P's "interact with campfire" statistic, awarded when a player puts food on one. */
    public static void cookStat(Consumer<EntityPlayer> award) {
        cookStat = award;
    }

    static void awardCookStat(EntityPlayer player) {
        if (cookStat != null) {
            cookStat.accept(player);
        }
    }

    // ---- network: the dowsing burst

    /** From Core's pre-init, both sides. */
    public static void initNetwork() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("backportcore_fire");
        channel.registerMessage(PacketCampfireDowse.Handler.class, PacketCampfireDowse.class, 0, Side.CLIENT);
    }

    @Nullable
    static SimpleNetworkWrapper channel() {
        return channel;
    }

    // ---- registration

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (!active) {
            return;
        }
        campfire = new BlockCampfire();
        campfire.setRegistryName(ID);
        campfire.setTranslationKey(BackportCore.MOD_ID + ".campfire");
        CreativePlacement.place(campfire);
        event.getRegistry().register(campfire);

        GameRegistry.registerTileEntity(TileEntityCampfire.class, ID);
        for (String mod : OLD_MODS) {
            Class<? extends TileEntityCampfire> legacy = mod.equals(ModIds.VILLAGE_AND_PILLAGE) ? LegacyVillagerBackport.class
                    : LegacyBuzzyBees.class;
            // Straight to the tile registry: GameRegistry's prefix check warns "Potentially Dangerous alternative prefix"
            // for every alias that isn't Core's, and these old mods' ids are deliberate (old worlds' tiles).
            TileEntity.register(new ResourceLocation(mod, "campfire").toString(), legacy);
        }
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (campfire == null) {
            return;
        }
        ItemBlock item = new ItemBlock(campfire);
        item.setRegistryName(campfire.getRegistryName());
        event.getRegistry().register(item);
    }

    /** 1.14's recipe: three sticks and a coal or charcoal over three logs. */
    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        if (campfire == null) {
            return;
        }
        event.getRegistry().register(new ShapedOreRecipe(ID, new ItemStack(campfire),
                " S ", "SCS", "LLL", 'S', "stickWood", 'L', "logWood",
                'C', new ItemStack(Items.COAL, 1, OreDictionary.WILDCARD_VALUE))
                .setRegistryName(ID));
    }

    @SubscribeEvent
    public static void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        if (!active) {
            return;
        }
        ResourceLocation id = new ResourceLocation(BackportCore.MOD_ID, "block.campfire.crackle");
        crackle = new SoundEvent(id).setRegistryName(id);
        event.getRegistry().register(crackle);
    }

    /**
     * A campfire saved under an older id ({@code villagerbackport:campfire}, {@code buzzybeesbackport:campfire}): loads
     * as Core's, contents and all, and is saved under Core's id, so the next load makes Core's own class.
     */
    public static class Legacy extends TileEntityCampfire {
        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound compound) {
            NBTTagCompound out = super.writeToNBT(compound);
            out.setString("id", ID.toString());
            return out;
        }
    }

    /** One class per older id: 1.12.2's tile entity registry maps each class to a single name. */
    public static final class LegacyVillagerBackport extends Legacy {
    }

    public static final class LegacyBuzzyBees extends Legacy {
    }
}
