package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.recipe.WorldRecipes;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.GameData;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraftforge.registries.RegistryManager;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What one kind of client that lacks some of this server's registry entries is shown in their place. One is shared by
 * every player of that kind ({@link ClientViews}). Numbers are the server's on both sides of every table: vanilla's
 * entries have vanilla's numbers here too, and a Forge client takes the server's numbers as it joins.
 *
 * @since 1.9.0
 */
public final class ClientView {

    /** Which entries a client is taken to have. */
    public enum Kind {
        /** No Forge: exactly vanilla's. */
        VANILLA,
        /** Forge or Cleanroom without Core: all but Core's, the packs' and those of mods it does not have. */
        FORGE,
        /** A Core older than 1.9.0: all but the packs' and what 1.9.0 added. */
        OLD_CORE
    }

    /** Registered by Core 1.9.0 and no earlier one. */
    private static final Set<String> NEW_IN_190 = new HashSet<String>(Arrays.asList("light", "marker", "block_display", "item_display",
            "text_display", "interaction", "test_block", "test_instance_block"));

    public final Kind kind;
    /** Ids of this server's mods the client does not have (none for {@link Kind#VANILLA}: every mod). */
    final Set<String> absent;

    private final Set<String> enchantmentNames;
    private final Map<ResourceLocation, Set<ResourceLocation>> worldNames;
    private final Set<ResourceLocation> worldRecipes;

    /** By {@code Block.BLOCK_STATE_IDS} number ({@code id << 4 | meta}): what is sent. */
    private final int[] states = new int[65536];
    private final BitSet hiddenBlocks = new BitSet();
    private final BitSet hiddenItems = new BitSet();
    final BitSet hiddenEnchantments = new BitSet();
    private final BitSet hiddenPotions = new BitSet();
    /** Those the client has: {@code /reload} can add more later, which it lacks too. */
    private final BitSet knownRecipes = new BitSet();
    private final BitSet hiddenEntities = new BitSet();
    private final BitSet hiddenSerializers = new BitSet();
    /** By number; only unknown sounds are in it, -1 for none near enough. */
    private final Map<Integer, Integer> sounds = new HashMap<Integer, Integer>();
    private final byte[] biomes = new byte[256];
    private final Map<Integer, int[]> items = new ConcurrentHashMap<Integer, int[]>();

    ClientView(Kind kind, Set<String> absent) {
        this.kind = kind;
        this.absent = Collections.unmodifiableSet(new HashSet<String>(absent));
        this.enchantmentNames = new HashSet<String>(ModernEnchantments.writeNumbers().getKeySet());
        this.worldNames = WorldEntries.names();
        this.worldRecipes = new HashSet<ResourceLocation>(WorldRecipes.ids().keySet());
        hide(GameData.BLOCKS, this.hiddenBlocks);
        hide(GameData.ITEMS, this.hiddenItems);
        hide(GameData.ENCHANTMENTS, this.hiddenEnchantments);
        hide(GameData.POTIONS, this.hiddenPotions);
        BitSet hiddenRecipes = new BitSet();
        hide(GameData.RECIPES, hiddenRecipes);
        ForgeRegistry<?> recipes = RegistryManager.ACTIVE.getRegistry(GameData.RECIPES);
        for (ResourceLocation id : recipes.getKeys()) {
            int number = recipes.getID(id);
            if (number >= 0 && !hiddenRecipes.get(number)) {
                this.knownRecipes.set(number);
            }
        }
        hide(GameData.ENTITIES, this.hiddenEntities);
        hide(GameData.SERIALIZERS, this.hiddenSerializers);
        states();
        sounds();
        biomes();
    }

    // ---- what is hidden

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void hide(ResourceLocation registry, BitSet into) {
        ForgeRegistry reg = RegistryManager.ACTIVE.getRegistry(registry);
        for (ResourceLocation id : (Set<ResourceLocation>) reg.getKeys()) {
            int number = reg.getID(id);
            if (number >= 0 && hidden(registry, id, number)) {
                into.set(number);
            }
        }
    }

    /** @return true for an entry this client lacks (or, without Forge, has under another number) */
    public boolean hidden(ResourceLocation registry, ResourceLocation id, int number) {
        if (this.kind == Kind.VANILLA) {
            ForgeRegistry<?> vanilla = RegistryManager.VANILLA.getRegistry(registry);
            return vanilla == null || !vanilla.containsKey(id) || vanilla.getID(id) != number;
        }
        if (GameData.ENCHANTMENTS.equals(registry) && this.enchantmentNames.contains(id.toString())) {
            return true;
        }
        Set<ResourceLocation> world = this.worldNames.get(registry);
        if (world != null && world.contains(id)) {
            return true;
        }
        if (this.kind == Kind.OLD_CORE) {
            return BackportCore.MOD_ID.equals(id.getNamespace()) && NEW_IN_190.contains(id.getPath());
        }
        return this.absent.contains(id.getNamespace()) || GameData.RECIPES.equals(registry) && this.worldRecipes.contains(id);
    }

    public boolean block(int number) {
        return !this.hiddenBlocks.get(number);
    }

    public boolean item(int number) {
        return !this.hiddenItems.get(number);
    }

    public boolean potion(int number) {
        return !this.hiddenPotions.get(number);
    }

    public boolean recipe(int number) {
        return number >= 0 && this.knownRecipes.get(number);
    }

    public boolean entity(int number) {
        return !this.hiddenEntities.get(number);
    }

    public boolean enchantment(int number) {
        return number < 0 || !this.hiddenEnchantments.get(number);
    }

    /** @return whether the client can read entity data of this serializer; vanilla's are 0 to 13 */
    public boolean serializer(int number) {
        return number < 0 ? false : !this.hiddenSerializers.get(number);
    }

    public boolean particle(int number) {
        return this.kind != Kind.VANILLA || number <= 48;
    }

    // ---- blocks

    private void states() {
        for (int i = 0; i < this.states.length; i++) {
            this.states[i] = i;
        }
        for (int b = this.hiddenBlocks.nextSetBit(0); b >= 0 && b < 4096; b = this.hiddenBlocks.nextSetBit(b + 1)) {
            for (int meta = 0; meta < 16; meta++) {
                IBlockState state = Block.BLOCK_STATE_IDS.getByValue(b << 4 | meta);
                this.states[b << 4 | meta] = state == null ? 0 : number(nearest(state));
            }
        }
    }

    private static int number(IBlockState state) {
        return Math.max(0, Block.BLOCK_STATE_IDS.get(state));
    }

    private IBlockState nearest(IBlockState state) {
        try {
            IBlockState near = NearestBlocks.of(state);
            if (block(Block.getIdFromBlock(near.getBlock()))) {
                return near;
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("No nearest block for {}: {}", state, e.toString());
        }
        return state.getMaterial().blocksMovement() ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState();
    }

    /** @return the number to send for a {@code BLOCK_STATE_IDS} number (chunks, block changes) */
    public int state(int number) {
        return number >= 0 && number < this.states.length ? this.states[number] : this.kind == Kind.VANILLA ? 0 : number;
    }

    /** The same for {@code Block.getStateId}'s numbers ({@code meta << 12 | id}): effects, particles, falling blocks. */
    public int stateId(int id) {
        int sent = state((id & 4095) << 4 | id >> 12 & 15);
        return sent >> 4 | (sent & 15) << 12;
    }

    /** @return the state this client sees in place of {@code state} */
    public IBlockState shown(IBlockState state) {
        int n = Block.BLOCK_STATE_IDS.get(state);
        int sent = state(n);
        IBlockState out = sent == n ? state : Block.BLOCK_STATE_IDS.getByValue(sent);
        return out == null ? Blocks.AIR.getDefaultState() : out;
    }

    // ---- items

    /** @return {item, damage} to send for an item this client lacks */
    int[] nearestItem(Item item, int damage) {
        int id = Item.getIdFromItem(item);
        int key = id << 16 | (item.getHasSubtypes() ? damage & 65535 : 0);
        int[] out = this.items.get(key);
        if (out == null) {
            out = NearestItems.of(item, damage);
            if (!item(out[0])) {
                out = new int[] {Item.getIdFromItem(Items.PAPER), 0};
            }
            this.items.put(key, out);
        }
        return out;
    }

    // ---- sounds and biomes

    private void sounds() {
        ForgeRegistry<SoundEvent> reg = RegistryManager.ACTIVE.getRegistry(GameData.SOUNDEVENTS);
        for (ResourceLocation id : reg.getKeys()) {
            int number = reg.getID(id);
            if (number >= 0 && hidden(GameData.SOUNDEVENTS, id, number)) {
                ResourceLocation near = NearestSounds.of(id);
                int n = near == null || !reg.containsKey(near) ? -1 : reg.getID(near);
                this.sounds.put(number, n >= 0 && !hidden(GameData.SOUNDEVENTS, near, n) ? n : -1);
            }
        }
    }

    /** @return the number to send for a sound, or -1 to leave it out */
    public int sound(int number) {
        Integer n = this.sounds.get(number);
        return n == null ? number : n;
    }

    private void biomes() {
        for (int i = 0; i < 256; i++) {
            this.biomes[i] = (byte) i;
            Biome b = Biome.getBiome(i);
            if (b != null && b.getRegistryName() != null && hidden(GameData.BIOMES, b.getRegistryName(), i)) {
                this.biomes[i] = (byte) nearestBiome(b);
            }
        }
    }

    /** The biome of the closest temperature, rain and snow: the client takes its grass, leaves, sky and weather from it. */
    private int nearestBiome(Biome b) {
        int best = 1;
        float bestDistance = Float.MAX_VALUE;
        for (Biome o : ForgeRegistries.BIOMES) {
            int id = Biome.getIdForBiome(o);
            if (id < 0 || id > 255 || hidden(GameData.BIOMES, o.getRegistryName(), id)) {
                continue;
            }
            float d = Math.abs(o.getDefaultTemperature() - b.getDefaultTemperature()) + Math.abs(o.getRainfall() - b.getRainfall())
                    + (o.canRain() == b.canRain() ? 0 : 2) + (o.getEnableSnow() == b.getEnableSnow() ? 0 : 2) + (o.isMutation() ? 0.01F : 0)
                    + (o.getTempCategory() == b.getTempCategory() ? 0 : 0.5F);
            if (d < bestDistance) {
                bestDistance = d;
                best = id;
            }
        }
        return best;
    }

    public byte biome(byte number) {
        return this.biomes[number & 255];
    }

    // ---- dimensions

    /**
     * @return the dimension the client is told: without Forge one of vanilla's, for data packs' to every client; with sky
     *         light where this one has it (its chunks hold sky light only then)
     */
    public int dimension(int dim) {
        if (PackWorlds.dimension(dim) != null) {
            WorldServer world = DimensionManager.getWorld(dim);
            boolean sky = world == null ? dim != -1 && dim != 1 : world.provider.hasSkyLight();
            return dim >= -1 && dim <= 1 && sky == (dim == 0) ? dim : sky ? 0 : -1;
        }
        if (this.kind != Kind.VANILLA || dim == 0 || dim == -1 || dim == 1) {
            return dim;
        }
        WorldServer world = DimensionManager.getWorld(dim);
        if (world != null) {
            return world.provider.hasSkyLight() ? 0 : world.provider.getDimensionType() == DimensionType.THE_END ? 1 : -1;
        }
        return 0;
    }

    // ---- the Forge handshake

    /** Takes the entries this client lacks out of what it is told as it joins: Forge would refuse or blank them. */
    public Map<ResourceLocation, ForgeRegistry.Snapshot> handshake(Map<ResourceLocation, ForgeRegistry.Snapshot> all) {
        for (Map.Entry<ResourceLocation, ForgeRegistry.Snapshot> e : all.entrySet()) {
            ForgeRegistry.Snapshot s = e.getValue();
            Set<ResourceLocation> out = new HashSet<ResourceLocation>();
            for (Map.Entry<ResourceLocation, Integer> entry : s.ids.entrySet()) {
                if (hidden(e.getKey(), entry.getKey(), entry.getValue())) {
                    out.add(entry.getKey());
                }
            }
            s.ids.keySet().removeAll(out);
            s.dummied.removeAll(out);
            s.overrides.keySet().removeAll(out);
            s.aliases.keySet().removeAll(out);
            s.aliases.values().removeAll(out);
        }
        return all;
    }

    /** @return the server's mods (ids) that a client with these mods lacks */
    static Set<String> absent(Map<String, String> mods) {
        Set<String> out = new HashSet<String>(Loader.instance().getIndexedModList().keySet());
        out.removeAll(mods.keySet());
        out.remove("minecraft");
        out.remove("forge");
        out.remove("fml");
        return out;
    }

    /** @return how many blocks, items and enchantments are translated (for the log) */
    String summary() {
        return this.hiddenBlocks.cardinality() + " blocks, " + this.hiddenItems.cardinality() + " items, "
                + this.hiddenEnchantments.cardinality() + " enchantments";
    }
}
