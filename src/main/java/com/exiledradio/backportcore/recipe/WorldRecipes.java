package com.exiledradio.backportcore.recipe;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.supply.SuppliedRecipes;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.common.collect.BiMap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.server.SPacketRecipeBook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.RecipeBook;
import net.minecraft.stats.RecipeBookServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.GameData;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraftforge.registries.RegistryManager;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Phase 9: recipes from a world's own data packs ({@code <world>/datapacks/<pack>/data/<ns>/recipe/}), read when the
 * world loads and again on {@code /reload}, as today's game does. Crafting recipes (shaped, shapeless, transmute) go
 * into the recipe registry; smelting into the furnace list. Both come out again on {@code /reload} and when the world
 * closes, so another world in the same game never sees them.
 *
 * <p>A world recipe of a new id gets a free registry id. What each client makes of it:
 * <ul>
 * <li>A vanilla client: Forge leaves recipes it lacks out of its recipe book packets.</li>
 * <li>A Forge client without Core (or with an older Core): Forge's login registry list names the id, and the client
 * holds a placeholder there (Forge's own {@code DummyRecipe} for a recipe it lacks, never shown). Recipes added by a
 * later {@code /reload} are ids it never heard of: patch P155 leaves them out of its recipe book packets.</li>
 * <li>A client with Core 1.9.0 or later gets each recipe in {@code datapack.WorldPackSync}'s packet, builds it and puts
 * it at the server's id (over the placeholder), and answers; the server then sends that player's unlocked world
 * recipes ({@link #sendBook}).</li>
 * </ul>
 * Crafting itself is the server's: every client sees the result the server puts in the output slot.
 *
 * <p>A world recipe with an existing id replaces that recipe in place (same registry id, so nothing changes for a
 * client without Core but its recipe book's picture). One that is off ({@code neoforge:false}) or makes nothing, or a
 * {@code backportcore/removed_recipes.json} entry, puts a recipe that matches nothing in place of the old one.
 * Blasting, smoking, campfire, stonecutting and smithing recipes are {@link MachineRecipes}'.
 *
 * <p>In a world that has its own choice of drop-in packs, what startup did for a pack that is off there is taken back
 * while the world is open, and the recipes of one that is on only there go in ({@link #worldChoice}).
 *
 * @since 1.9.0
 */
public final class WorldRecipes {

    /** For the report and the self-test. */
    private static volatile int added;
    private static volatile int replaced;
    private static volatile int removed;
    private static volatile int smelting;
    /** The world's own packs' blasting, smoking, campfire, stonecutting and smithing recipes. */
    private static volatile int machines;
    public static final List<String> SKIPPED = Collections.synchronizedList(new ArrayList<String>());

    /** Ids this load added (not in the registry before), in registry order. */
    private static final Map<ResourceLocation, IRecipe> ADDED = new LinkedHashMap<ResourceLocation, IRecipe>();
    /** Ids this load replaced in place, to the recipe that was there. */
    private static final Map<ResourceLocation, IRecipe> REPLACED = new LinkedHashMap<ResourceLocation, IRecipe>();
    /** The owner Forge has each replaced recipe under. */
    private static final Map<ResourceLocation, String> REPLACED_OWNER = new HashMap<ResourceLocation, String>();
    /** What the clients are told: id to the recipe's JSON (null: matches nothing) and format. */
    private static final Map<ResourceLocation, Synced> SYNCED = new LinkedHashMap<ResourceLocation, Synced>();
    /** The added recipes, for the recipe book filter (P155), which runs on the server thread. */
    private static volatile Set<IRecipe> addedSet = Collections.emptySet();

    /** Furnace entries this load removed (input to output) and the inputs it added. */
    private static final Map<ItemStack, ItemStack> SMELT_REMOVED = new LinkedHashMap<ItemStack, ItemStack>();
    private static final List<ItemStack> SMELT_ADDED = new ArrayList<ItemStack>();

    private WorldRecipes() {
    }

    private static final class Synced {
        final int number;
        @Nullable
        final String json;
        @Nullable
        final PackFormat format;

        Synced(int number, @Nullable String json, @Nullable PackFormat format) {
            this.number = number;
            this.json = json;
            this.format = format;
        }
    }

    // ---- server

    /**
     * Server: reads the world's packs' recipes and puts them in (after taking out the last load's). Players online
     * keep the world recipes they had unlocked, by id.
     */
    public static synchronized void load(@Nullable MinecraftServer server) {
        Map<EntityPlayerMP, List<ResourceLocation>> unlocked = lockAll(server);
        unloadServer();
        worldChoice();
        supplied();
        Map<ResourceLocation, PackRecipes.Pending> files = read();
        for (ResourceLocation id : removals()) {
            IRecipe old = registry().getValue(id);
            if (old != null && registry().containsKey(id)) {
                disable(id);
                removed++;
            }
        }
        for (PackRecipes.Pending p : files.values()) {
            try {
                apply(p);
            } catch (RuntimeException e) {
                skip(p.id, "does not read: " + e);
            }
        }
        machines = MachineRecipes.world(files.values(), WorldRecipes::skip);
        publish();
        relock(unlocked);
        if (added + replaced + removed + smelting + machines > 0 || !SKIPPED.isEmpty()) {
            BackportCore.LOGGER.info("World data pack recipes: {} added, {} replaced, {} removed, {} smelting, {} machine, {} skipped.", added,
                    replaced, removed, smelting, machines, SKIPPED.size());
        }
    }

    /** Server: takes the world's recipes out again (the world closes, or {@code /reload} reads them again). */
    public static synchronized void unload(@Nullable MinecraftServer server) {
        relock(lockAll(server));
        unloadServer();
        MachineRecipes.restore();
        publish();
    }

    /** Vanilla's recipes for the blocks Core registered for this world alone (supply/SuppliedRecipes). */
    private static void supplied() {
        SuppliedRecipes.makeForWorld(new SuppliedRecipes.Sink() {
            @Override
            public void craft(ResourceLocation id, IRecipe recipe, JsonObject json) {
                PackRecipes.name(recipe, id);
                int number = put(recipe, -1);
                json.addProperty(SUPPLIED, true);
                SYNCED.put(id, new Synced(number, json.toString(), null));
            }

            @Override
            public void smelt(ItemStack in, ItemStack out, float xp) {
                FurnaceRecipes.instance().addSmeltingRecipe(in, out.copy(), xp);
                SMELT_ADDED.add(in);
            }
        });
    }

    /** In a synced recipe: its names are the supplied table's. */
    private static final String SUPPLIED = "backportcore:supplied";

    /** The world's recipe files, the topmost world pack's copy of each id ({@code recipe/} over {@code recipes/}). */
    private static Map<ResourceLocation, PackRecipes.Pending> read() {
        Map<ResourceLocation, PackRecipes.Pending> out = new LinkedHashMap<ResourceLocation, PackRecipes.Pending>();
        for (String folder : new String[] {"recipes", "recipe"}) {
            for (ResourceLocation id : WorldFiles.list(folder, ".json").keySet()) {
                WorldFiles.Sourced s = WorldFiles.dataSourced(folder, id, ".json");
                JsonElement json = s == null ? null : json(s.file);
                if (json != null && json.isJsonObject()) {
                    out.put(id, new PackRecipes.Pending(id, json.getAsJsonObject(), s.format));
                }
            }
        }
        return out;
    }

    private static List<ResourceLocation> removals() {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        for (Map.Entry<ResourceLocation, File> e : WorldFiles.list("backportcore", ".json").entrySet()) {
            if (!"removed_recipes".equals(e.getKey().getPath())) {
                continue;
            }
            JsonElement json = json(e.getValue());
            if (json != null && json.isJsonObject() && json.getAsJsonObject().has("recipes")) {
                for (JsonElement r : json.getAsJsonObject().getAsJsonArray("recipes")) {
                    String s = r.getAsString();
                    out.add(ResourceIds.of(s));
                }
            }
        }
        return out;
    }

    /** The world's own choice of drop-in packs: startup's recipes of the packs that are off here go, newest first. */
    private static void worldChoice() {
        if (!PackRepository.worldChoosesGlobal()) {
            return;
        }
        Map<ResourceLocation, PackRecipes.Pending> now = PackRecipes.read();
        Map<ResourceLocation, PackRecipes.Pending> startup = PackRecipes.startup();
        List<ResourceLocation> removals = PackRecipes.removals();
        List<PackRecipes.Done> done = PackRecipes.done();
        Set<ResourceLocation> startupRemovals = new HashSet<ResourceLocation>();
        int undone = 0;
        for (int i = done.size() - 1; i >= 0; i--) {
            PackRecipes.Done d = done.get(i);
            if (d.id == null) {
                startupRemovals.add(d.oldId);
            }
            boolean still = d.id == null ? removals.contains(d.oldId) : sameFile(now.get(d.id), startup.get(d.id));
            if (!still) {
                undo(d);
                undone++;
            }
        }
        int more = 0;
        for (ResourceLocation id : removals) {
            if (!startupRemovals.contains(id) && registry().containsKey(id) && !gone(registry().getValue(id))) {
                disable(id);
                more++;
            }
        }
        for (PackRecipes.Pending p : now.values()) {
            if (!sameFile(p, startup.get(p.id))) {
                try {
                    apply(p);
                    more++;
                } catch (RuntimeException e) {
                    skip(p.id, "does not read: " + e);
                }
            }
        }
        if (undone + more > 0) {
            BackportCore.LOGGER.info("This world's choice of drop-in data packs: {} recipe changes taken back, {} made.", undone, more);
        }
    }

    private static boolean sameFile(@Nullable PackRecipes.Pending a, @Nullable PackRecipes.Pending b) {
        return a != null && b != null && a.json.equals(b.json) && Objects.equals(a.format, b.format);
    }

    /** @return true for a recipe that only holds a removed one's place */
    private static boolean gone(@Nullable IRecipe r) {
        return r instanceof PackRecipes.Retired || r instanceof Disabled;
    }

    /** Takes back one change startup made for a pack, as far as nothing replaced it since. */
    private static void undo(PackRecipes.Done d) {
        boolean back = true;
        if (d.made != null) {
            back = registry().getValue(d.id) == d.made;
            if (back && !d.id.equals(d.oldId)) {
                disable(d.id);
            }
        }
        if (back && d.old != null && (d.id != null && d.id.equals(d.oldId) && d.made != null || gone(registry().getValue(d.oldId)))) {
            put(d.old, -1, Registry.owner(d.old, d.oldId));
            SYNCED.remove(d.oldId);
        }
        Map<ItemStack, ItemStack> list = FurnaceRecipes.instance().getSmeltingList();
        boolean had = false;
        for (ItemStack key : d.smeltAdded) {
            // The furnace list's keys are the stacks themselves (ItemStack has no equals).
            ItemStack result = list.remove(key);
            if (result != null) {
                SMELT_REMOVED.put(key, result);
                had = true;
            }
        }
        if (had) {
            for (Map.Entry<ItemStack, ItemStack> e : d.smeltRemoved.entrySet()) {
                list.put(e.getKey(), e.getValue());
                SMELT_ADDED.add(e.getKey());
            }
        }
    }

    private static void apply(PackRecipes.Pending p) {
        JsonObject json = p.json;
        String type = ModernLoot.name(ModernLoot.string(json, "type", ""));
        switch (type) {
            case "smelting":
                smelt(p);
                return;
            case "crafting_shaped":
            case "crafting_shapeless":
            case "crafting_transmute":
                break;
            case "blasting":
            case "smoking":
            case "campfire_cooking":
            case "stonecutting":
            case "smithing":
            case "smithing_transform":
                // MachineRecipes, below in load.
                return;
            default:
                if (!type.startsWith("crafting_special") && !"crafting_decorated_pot".equals(type) && !"crafting_dye".equals(type)
                        && !"crafting_imbue".equals(type) && !"smithing_trim".equals(type)) {
                    skip(p.id, "type " + type + " is not read");
                }
                return;
        }
        boolean off = PackRecipes.off(json);
        IRecipe made = off ? null : PackRecipes.build(type, json, p.format);
        IRecipe old = registry().containsKey(p.id) ? registry().getValue(p.id) : made == null ? null : PackRecipes.same(registry(), made);
        if (made == null) {
            if (off || PackRecipes.makesNothing(json, p.format)) {
                if (old != null && old.getRegistryName() != null) {
                    disable(old.getRegistryName());
                    removed++;
                }
            } else {
                skip(p.id, "names an item this game does not have");
            }
            return;
        }
        if (old != null && old.getRegistryName() != null && !old.getRegistryName().equals(p.id)) {
            // The same recipe under 1.12.2's id: that one goes, the pack's comes in under its own id.
            disable(old.getRegistryName());
        }
        boolean existed = registry().containsKey(p.id);
        PackRecipes.name(made, p.id);
        int number = put(made, -1);
        SYNCED.put(p.id, new Synced(number, json.toString(), p.format));
        if (existed) {
            replaced++;
        } else {
            added++;
        }
    }

    /** Puts a recipe that matches nothing in place of {@code id}. */
    private static void disable(ResourceLocation id) {
        int number = put(new Disabled(id), -1);
        SYNCED.put(id, new Synced(number, null, null));
    }

    /** @return the registry id it went to */
    private static int put(IRecipe recipe, int number) {
        return put(recipe, number, BackportCore.MOD_ID);
    }

    private static int put(IRecipe recipe, int number, String owner) {
        ResourceLocation id = recipe.getRegistryName();
        IRecipe old = registry().containsKey(id) ? registry().getValue(id) : null;
        if (old != null) {
            if (!REPLACED.containsKey(id) && !ADDED.containsKey(id)) {
                REPLACED.put(id, old);
                REPLACED_OWNER.put(id, Registry.owner(old, id));
            }
        } else {
            ADDED.put(id, recipe);
        }
        if (ADDED.containsKey(id)) {
            ADDED.put(id, recipe);
        }
        return Registry.add(recipe, old != null ? -1 : number, owner);
    }

    private static void unloadServer() {
        undoRegistry();
        // The furnace list is not reverted by Forge when a world closes: put back what this load changed.
        Map<ItemStack, ItemStack> list = FurnaceRecipes.instance().getSmeltingList();
        for (ItemStack in : SMELT_ADDED) {
            for (Iterator<ItemStack> it = list.keySet().iterator(); it.hasNext(); ) {
                if (it.next() == in) {
                    it.remove();
                }
            }
        }
        list.putAll(SMELT_REMOVED);
        SMELT_ADDED.clear();
        SMELT_REMOVED.clear();
        added = replaced = removed = smelting = machines = 0;
        SKIPPED.clear();
    }

    /** Takes out what {@link #ADDED} and {@link #REPLACED} put in: on both sides. */
    private static void undoRegistry() {
        List<ResourceLocation> ids = new ArrayList<ResourceLocation>(ADDED.keySet());
        Collections.reverse(ids);
        for (ResourceLocation id : ids) {
            if (registry().getValue(id) == ADDED.get(id)) {
                Registry.remove(id);
            }
        }
        for (Map.Entry<ResourceLocation, IRecipe> e : REPLACED.entrySet()) {
            // Forge may have put the registry back already (a local game's server stopped).
            if (registry().getValue(e.getKey()) != e.getValue()) {
                // Under its own owner: Forge keeps one object per owner and name.
                Registry.add(e.getValue(), -1, REPLACED_OWNER.get(e.getKey()));
            }
        }
        ADDED.clear();
        REPLACED.clear();
        REPLACED_OWNER.clear();
        SYNCED.clear();
    }

    private static void publish() {
        Set<IRecipe> set = Collections.newSetFromMap(new IdentityHashMap<IRecipe, Boolean>());
        set.addAll(ADDED.values());
        addedSet = set;
    }

    /** @return the registry ids of the world's added recipes now (what a client joining now holds a placeholder for) */
    public static synchronized Set<Integer> addedNumbers() {
        Set<Integer> out = new HashSet<Integer>();
        for (ResourceLocation id : ADDED.keySet()) {
            out.add(registry().getID(id));
        }
        return out;
    }

    /**
     * Locks every added world recipe in the recipe books of the players online (their registry ids go away), and
     * remembers which each had.
     */
    private static Map<EntityPlayerMP, List<ResourceLocation>> lockAll(@Nullable MinecraftServer server) {
        Map<EntityPlayerMP, List<ResourceLocation>> out = new IdentityHashMap<EntityPlayerMP, List<ResourceLocation>>();
        if (server == null || ADDED.isEmpty()) {
            return out;
        }
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            List<ResourceLocation> had = new ArrayList<ResourceLocation>();
            RecipeBook book = player.getRecipeBook();
            for (Map.Entry<ResourceLocation, IRecipe> e : ADDED.entrySet()) {
                if (book.isUnlocked(e.getValue())) {
                    had.add(e.getKey());
                    book.lock(e.getValue());
                }
            }
            out.put(player, had);
        }
        return out;
    }

    private static void relock(Map<EntityPlayerMP, List<ResourceLocation>> unlocked) {
        for (Map.Entry<EntityPlayerMP, List<ResourceLocation>> e : unlocked.entrySet()) {
            for (ResourceLocation id : e.getValue()) {
                IRecipe r = registry().getValue(id);
                if (r != null && registry().containsKey(id)) {
                    e.getKey().getRecipeBook().unlock(r);
                }
            }
        }
    }

    // ---- smelting

    private static void smelt(PackRecipes.Pending p) {
        if (PackRecipes.off(p.json)) {
            return;
        }
        ItemStack result = PackRecipes.result(p.json.get("result"), p.json, p.format);
        Ingredient input = PackRecipes.ingredient(p.json.get("ingredient"), p.format);
        if (result.isEmpty() || input == null) {
            skip(p.id, "names an item this game does not have");
            return;
        }
        float xp = p.json.has("experience") ? p.json.get("experience").getAsFloat() : 0.0F;
        Map<ItemStack, ItemStack> list = FurnaceRecipes.instance().getSmeltingList();
        for (ItemStack in : input.getMatchingStacks()) {
            for (Iterator<Map.Entry<ItemStack, ItemStack>> it = list.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<ItemStack, ItemStack> e = it.next();
                ItemStack key = e.getKey();
                if (key.getItem() == in.getItem() && (key.getMetadata() == OreDictionary.WILDCARD_VALUE || in.getMetadata() == OreDictionary.WILDCARD_VALUE
                        || key.getMetadata() == in.getMetadata())) {
                    if (!SMELT_ADDED.contains(key)) {
                        SMELT_REMOVED.put(key, e.getValue());
                    }
                    it.remove();
                }
            }
            ItemStack key = in.copy();
            FurnaceRecipes.instance().addSmeltingRecipe(key, result.copy(), xp);
            // addSmeltingRecipe keeps the stack it is given as the key.
            SMELT_ADDED.add(key);
            smelting++;
        }
    }

    // ---- what clients see

    /**
     * Patch P155 ({@code ForgeHooks.sendRecipeBook}): the recipe book packet's recipes without the world's added ones
     * whose registry id the player's client has never heard of (added by a {@code /reload} after it joined and not
     * synced to it). A local game's client shares the server's registry.
     */
    public static List<IRecipe> visible(NetHandlerPlayServer connection, List<IRecipe> recipes) {
        Set<IRecipe> set = addedSet;
        if (set.isEmpty() || recipes.isEmpty() || connection.player == null || connection.getNetworkManager().isLocalChannel()) {
            return recipes;
        }
        List<IRecipe> out = null;
        for (int i = 0; i < recipes.size(); i++) {
            IRecipe r = recipes.get(i);
            boolean keep = !set.contains(r) || WorldPackSync.knows(connection.player, registry().getID(r));
            if (!keep && out == null) {
                out = new ArrayList<IRecipe>(recipes.subList(0, i));
            } else if (keep && out != null) {
                out.add(r);
            }
        }
        return out == null ? recipes : out;
    }

    /** After a client answered the sync: its recipe book gets the world recipes the player has unlocked. */
    public static void sendBook(EntityPlayerMP player) {
        Set<IRecipe> set = addedSet;
        if (set.isEmpty()) {
            return;
        }
        RecipeBookServer book = player.getRecipeBook();
        // RecipeBook.isNew, isGuiOpen and isFilteringCraftable are not on a dedicated server; what the book saves is.
        NBTTagCompound saved = book.write();
        Set<String> isNew = new HashSet<String>();
        NBTTagList newIds = saved.getTagList("toBeDisplayed", 8);
        for (int i = 0; i < newIds.tagCount(); i++) {
            isNew.add(newIds.getStringTagAt(i));
        }
        List<IRecipe> unlocked = new ArrayList<IRecipe>();
        List<IRecipe> fresh = new ArrayList<IRecipe>();
        for (IRecipe r : set) {
            if (book.isUnlocked(r)) {
                unlocked.add(r);
                if (isNew.contains(String.valueOf(r.getRegistryName()))) {
                    fresh.add(r);
                }
            }
        }
        if (!unlocked.isEmpty()) {
            // INIT adds to the client's book without toasts.
            player.connection.sendPacket(new SPacketRecipeBook(SPacketRecipeBook.State.INIT, unlocked, fresh, saved.getBoolean("isGuiOpen"),
                    saved.getBoolean("isFilteringCraftable")));
        }
    }

    /** @return the sync packet's recipe part: {@code recipes: [{id, n, json?, major?, minor?}]} */
    public static synchronized NBTTagCompound write() {
        NBTTagCompound out = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (Map.Entry<ResourceLocation, Synced> e : SYNCED.entrySet()) {
            NBTTagCompound r = new NBTTagCompound();
            r.setString("id", e.getKey().toString());
            r.setInteger("n", registry().getID(e.getKey()));
            if (e.getValue().json != null) {
                r.setString("json", e.getValue().json);
            }
            if (e.getValue().format != null) {
                r.setInteger("major", e.getValue().format.major);
                r.setInteger("minor", e.getValue().format.minor);
            }
            list.appendTag(r);
        }
        out.setTag("recipes", list);
        return out;
    }

    /** @return the world recipes that are in, by id (for the self-test and {@code /backportdump}) */
    public static synchronized Map<ResourceLocation, Integer> ids() {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<ResourceLocation, Integer>();
        for (ResourceLocation id : SYNCED.keySet()) {
            out.put(id, registry().getID(id));
        }
        return out;
    }

    // ---- client

    /**
     * Client (a remote server's world): the server's world recipes in place of the last ones, each at the server's
     * registry id. A recipe this client cannot build (it lacks an item) takes its id as one that matches nothing, so
     * every later id still agrees. Run on the client thread, after the world tags.
     *
     * @param book the player's recipe book, or null: the world recipes it had are locked first
     */
    public static synchronized void readClient(NBTTagCompound tag, @Nullable RecipeBook book) {
        forgetClient(book);
        NBTTagList list = tag.getTagList("recipes", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound r = list.getCompoundTagAt(i);
            ResourceLocation id = new ResourceLocation(r.getString("id"));
            int number = r.getInteger("n");
            // The server may have given this id to another recipe since this client joined (a /reload): the
            // placeholder of a recipe that is gone gives the id up.
            IRecipe there = number >= 0 ? registry().getValue(number) : null;
            if (there != null && there.getRegistryName() != null && !there.getRegistryName().equals(id) && placeholder(there)) {
                Registry.remove(there.getRegistryName());
            }
            IRecipe made = null;
            if (r.hasKey("json")) {
                try {
                    JsonObject json = new JsonParser().parse(r.getString("json")).getAsJsonObject();
                    PackFormat format = r.hasKey("major") ? new PackFormat(r.getInteger("major"), r.getInteger("minor")) : null;
                    made = json.has(SUPPLIED) ? SuppliedRecipes.read(json)
                            : PackRecipes.build(ModernLoot.name(ModernLoot.string(json, "type", "")), json, format);
                } catch (RuntimeException e) {
                    BackportCore.LOGGER.warn("World data pack recipe {} from the server does not read here: {}", id, e.toString());
                }
            }
            if (made == null) {
                made = new Disabled(id);
            } else {
                PackRecipes.name(made, id);
            }
            int got = put(made, number);
            SYNCED.put(id, new Synced(got, null, null));
            if (got != number) {
                BackportCore.LOGGER.warn("World data pack recipe {} took registry id {}, the server's is {}; its recipe book entry may differ.", id, got,
                        number);
            }
        }
        publish();
    }

    /**
     * Client: the world recipes go (left a server, or a new sync). The registry itself is put back by Forge when the
     * client leaves; this undoes it for a new sync on the same server.
     */
    public static synchronized void forgetClient(@Nullable RecipeBook book) {
        if (book != null) {
            for (ResourceLocation id : SYNCED.keySet()) {
                IRecipe r = registry().getValue(id);
                if (r != null && registry().containsKey(id)) {
                    book.lock(r);
                }
            }
        }
        undoRegistry();
        publish();
    }

    /** Client: left the server; Forge has put the registry back already, so only the bookkeeping goes. */
    public static synchronized void leftServer() {
        ADDED.clear();
        REPLACED.clear();
        REPLACED_OWNER.clear();
        SYNCED.clear();
        publish();
    }

    // ---- helpers

    /**
     * Puts a placeholder that matches nothing at {@code id} and registry id {@code number}: what Forge's login registry
     * list leaves on a client for a recipe it lacks. For the self-test's client side.
     *
     * @return the registry id it went to
     */
    public static int placeholderAt(ResourceLocation id, int number) {
        return Registry.add(new Disabled(id), number);
    }

    /** Takes a recipe out of the registry and frees its id (the self-test's client side). */
    public static void removeFromRegistry(ResourceLocation id) {
        Registry.remove(id);
    }

    /** @return true for Forge's stand-in for a recipe a client lacks, or Core's recipe that matches nothing */
    static boolean placeholder(IRecipe r) {
        return r instanceof Disabled || r.getClass().getName().endsWith("GameData$RecipeCallbacks$DummyRecipe");
    }

    @SuppressWarnings("unchecked")
    static ForgeRegistry<IRecipe> registry() {
        return (ForgeRegistry<IRecipe>) RegistryManager.ACTIVE.<IRecipe>getRegistry(GameData.RECIPES);
    }

    @Nullable
    private static JsonElement json(File file) {
        try (Reader r = new InputStreamReader(PackFolders.open(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read world data pack file {}.", file, e);
            return null;
        }
    }

    private static void skip(ResourceLocation id, String why) {
        SKIPPED.add(id + ": " + why);
        BackportCore.LOGGER.info("World data pack recipe {} skipped: {}", id, why);
    }

    /** A recipe that matches nothing: what a removed recipe's id holds while the world's packs are in. */
    public static final class Disabled extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {
        public Disabled(ResourceLocation id) {
            PackRecipes.name(this, id);
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return false;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canFit(int width, int height) {
            return false;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isDynamic() {
            // Never shown in a recipe book.
            return true;
        }
    }

    /**
     * Changes to the frozen recipe registry: Forge freezes it after startup, but it is modifiable, and world recipes
     * come and go with the world. Adds at a given id (the server's, on a client) and frees an id when removing, so the
     * same packs give the same ids after a {@code /reload}.
     */
    static final class Registry {
        private static Method add;
        private static Field owners;
        private static Field ownerName;
        private static Field availability;

        private Registry() {
        }

        /** @return the owner (mod id) Forge has this object of the name under; the name's namespace if unknown */
        static String owner(IRecipe value, ResourceLocation id) {
            try {
                if (owners == null) {
                    owners = ForgeRegistry.class.getDeclaredField("owners");
                    owners.setAccessible(true);
                }
                Object key = ((BiMap<?, ?>) owners.get(registry())).inverse().get(value);
                if (key != null) {
                    if (ownerName == null) {
                        ownerName = key.getClass().getDeclaredField("owner");
                        ownerName.setAccessible(true);
                    }
                    return (String) ownerName.get(key);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                BackportCore.LOGGER.debug("Recipe registry owner of {} not read: {}", id, e.toString());
            }
            return id.getNamespace();
        }

        static int add(IRecipe recipe, int number) {
            return add(recipe, number, BackportCore.MOD_ID);
        }

        static int add(IRecipe recipe, int number, String owner) {
            ForgeRegistry<IRecipe> reg = registry();
            boolean locked = reg.isLocked();
            ModContainer before = Loader.instance().activeModContainer();
            try {
                if (locked) {
                    reg.unfreeze();
                }
                if (number >= 0 && reg.getValue(number) == null) {
                    bits(reg).clear(number);
                }
                // An override needs an owner: Core's.
                Loader.instance().setActiveModContainer(Loader.instance().getIndexedModList().get(BackportCore.MOD_ID));
                if (add == null) {
                    add = ForgeRegistry.class.getDeclaredMethod("add", int.class, IForgeRegistryEntry.class, String.class);
                    add.setAccessible(true);
                }
                return (Integer) add.invoke(reg, number, recipe, owner);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot add to the recipe registry", e);
            } finally {
                Loader.instance().setActiveModContainer(before);
                if (locked) {
                    reg.freeze();
                }
            }
        }

        static void remove(ResourceLocation id) {
            ForgeRegistry<IRecipe> reg = registry();
            boolean locked = reg.isLocked();
            try {
                if (locked) {
                    reg.unfreeze();
                }
                int number = reg.getID(id);
                reg.remove(id);
                if (number >= 0) {
                    bits(reg).clear(number);
                }
            } finally {
                if (locked) {
                    reg.freeze();
                }
            }
        }

        private static BitSet bits(ForgeRegistry<IRecipe> reg) {
            try {
                if (availability == null) {
                    availability = ForgeRegistry.class.getDeclaredField("availabilityMap");
                    availability.setAccessible(true);
                }
                return (BitSet) availability.get(reg);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot read the recipe registry's ids", e);
            }
        }
    }

    public static int added() {
        return added;
    }

    public static int replaced() {
        return replaced;
    }

    public static int removed() {
        return removed;
    }

    public static int smelting() {
        return smelting;
    }

    public static int machines() {
        return machines;
    }
}
