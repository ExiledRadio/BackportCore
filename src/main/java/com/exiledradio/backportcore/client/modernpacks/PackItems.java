package com.exiledradio.backportcore.client.modernpacks;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Item models the picked later packs choose by what a stack carries, drawn as today's game draws them. Which model an
 * item has is its {@code item_model} component, else its id: the definition {@code assets/<ns>/items/<path>.json} of the
 * top pack that has one (1.21.4 and later), or a model's {@code overrides} (1.14 to 1.21.3). {@link ModernItemModels}
 * turns what it can of a definition into 1.12.2's own models; this reads all of it, for each stack as it is drawn, and
 * takes over every item a picked pack defines and every stack with {@code item_model}.
 *
 * <p>Definitions are read as the block atlas is stitched, so the textures their models name get on it
 * ({@link PackSprite}); models are baked when first drawn. {@code RenderItem} asks {@link #model} for a stack's model and
 * hands back what it got to draw (patch P195, {@link ItemModelHooks}).
 */
@SideOnly(Side.CLIENT)
public final class PackItems {

    /** 1.21.4, the first format with item model definitions. */
    private static final int DEFINITIONS = 46;
    /** 1.21.2, the first with equipment assets. */
    private static final int EQUIPMENT = 42;
    /** 1.21.6, the first whose menus cut an item off at its slot unless {@code oversized_in_gui}. */
    private static final int CUT = 63;

    /** One item's model, whole. */
    static final class Definition {
        final PackItemNode root;
        /** Whether a menu shows no more of it than its slot. */
        final boolean cut;
        final boolean handAnimation;
        final float swapScale;

        Definition(PackItemNode root, boolean cut, boolean handAnimation, float swapScale) {
            this.root = root;
            this.cut = cut;
            this.handAnimation = handAnimation;
            this.swapScale = swapScale;
        }
    }

    /** Definitions by id ({@code ns:path}), packs' alone. */
    private static Map<String, Definition> definitions = new HashMap<>();
    /** Models reached only by {@code item_model} in 1.21.2 and 1.21.3, where it named a model. */
    private static final Map<String, Definition> LOOSE = new HashMap<>();
    private static final Map<String, PackGeometry> GEOMETRY = new HashMap<>();
    private static final Map<String, PackSprite> SPRITES = new LinkedHashMap<>();
    /** Items' ids by damage value, as drawn. */
    private static final Map<Item, Map<Integer, String>> IDS = new IdentityHashMap<>();
    private static PackGeometry missing;
    private static int generation;
    private static boolean equipment;

    private PackItems() {
    }

    // ---- reading the packs

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onStitch(TextureStitchEvent.Pre event) {
        if (event.getMap() != Minecraft.getMinecraft().getTextureMapBlocks() && !"textures".equals(event.getMap().getBasePath())) {
            return;
        }
        read(event.getMap());
    }

    private static void read(TextureMap map) {
        definitions = new HashMap<>();
        LOOSE.clear();
        GEOMETRY.clear();
        SPRITES.clear();
        IDS.clear();
        generation++;
        equipment = false;
        PackItemSpecial.clear();
        missing = new PackGeometry("missing", PackGeometry.Kind.MISSING, ItemStack.EMPTY, null, Collections.<String, PackSprite>emptyMap());
        List<ModernPack> packs = ModernPacks.topDown();
        if (packs.isEmpty()) {
            return;
        }
        for (ModernPack p : packs) {
            if (p.newest >= EQUIPMENT) {
                Set<String> ids = new TreeSet<>();
                p.list(p.newest < DEFINITIONS ? "models/equipment/" : "equipment/", ".json", ids);
                equipment |= !ids.isEmpty();
            }
        }
        for (ModernPack p : packs) {
            if (p.newest >= DEFINITIONS) {
                Set<String> ids = new TreeSet<>();
                p.list("items/", ".json", ids);
                for (String id : ids) {
                    if (!definitions.containsKey(id)) {
                        Definition d = definition(p, id);
                        if (d != null) {
                            definitions.put(id, d);
                        }
                    }
                }
            }
        }
        // A pack of 1.14 to 1.21.3: each item model file is the model of the item of that name. The top pack with
        // the file gives its overrides; a later pack's definition of the item, wherever it lies, stays.
        Set<String> seen = new TreeSet<>();
        for (ModernPack p : packs) {
            Set<String> ids = new TreeSet<>();
            p.list("models/item/", ".json", ids);
            for (String id : ids) {
                if (seen.add(id) && p.newest < DEFINITIONS && !definitions.containsKey(id)) {
                    overrides(p, id);
                }
            }
        }
        for (PackSprite s : SPRITES.values()) {
            map.setTextureEntry(s);
        }
        if (!definitions.isEmpty() || !LOOSE.isEmpty()) {
            BackportCore.LOGGER.info("Modern item models: {} items by definition or overrides, {} models, {} textures.", definitions.size(),
                    GEOMETRY.size(), SPRITES.size());
        }
    }

    @Nullable
    private static Definition definition(ModernPack p, String id) {
        int c = id.indexOf(':');
        String f = p.find(id.substring(0, c), "items/" + id.substring(c + 1) + ".json");
        if (f == null) {
            return null;
        }
        try {
            JsonObject o = p.json(f).getAsJsonObject();
            boolean big = o.has("oversized_in_gui") && o.get("oversized_in_gui").getAsBoolean();
            return new Definition(PackItemNode.read(o.get("model"), p.newest, 0), p.newest >= CUT && !big,
                    !o.has("hand_animation_on_swap") || o.get("hand_animation_on_swap").getAsBoolean(),
                    o.has("swap_animation_scale") ? o.get("swap_animation_scale").getAsFloat() : 1);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern item models: {} in {} does not read ({}); it is drawn as the missing model.", f, p.getPackName(), e.toString());
            return new Definition(new PackItemNode.Model(missing, new ArrayList<PackItemTint>()), false, true, 1);
        }
    }

    /** Predicates 1.12.2 tells apart itself: overrides of these alone stay with {@link ModernItemModels}. */
    private static final Set<String> NATIVE = new TreeSet<>(Arrays.asList("pulling", "pull", "blocking", "cast", "angle", "time", "broken",
            "damage", "damaged", "lefthanded", "cooldown"));

    private static void overrides(ModernPack p, String id) {
        int c = id.indexOf(':');
        String name = id.substring(0, c) + ":item/" + id.substring(c + 1);
        String f = p.find(id.substring(0, c), "models/item/" + id.substring(c + 1) + ".json");
        try {
            JsonObject o = f == null ? null : p.json(f).getAsJsonObject();
            if (o == null) {
                return;
            }
            JsonArray overrides = o.has("overrides") && o.get("overrides").isJsonArray() ? o.getAsJsonArray("overrides") : null;
            boolean takes = false;
            if (overrides != null) {
                for (JsonElement e : overrides) {
                    for (Map.Entry<String, JsonElement> w : e.getAsJsonObject().getAsJsonObject("predicate").entrySet()) {
                        takes |= !NATIVE.contains(PackItemNode.strip(w.getKey()));
                    }
                }
            }
            boolean vanilla = id.startsWith("minecraft:");
            if (vanilla && !takes) {
                return;
            }
            Definition d = new Definition(new PackItemNode.Overrides(geometry(name), overrides), false, true, 1);
            if (takes) {
                definitions.put(id, d);
            } else {
                LOOSE.put(id, d);
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern item models: {} in {} does not read ({})", f, p.getPackName(), e.toString());
        }
    }

    static PackGeometry missing() {
        return missing;
    }

    /** @return model {@code name} ({@code ns:item/x}), read once; its textures are put on the atlas */
    static PackGeometry geometry(String name) {
        String id = ResourceIds.full(name);
        PackGeometry g = GEOMETRY.get(id);
        if (g == null) {
            g = read(id);
            GEOMETRY.put(id, g);
        }
        return g;
    }

    private static PackGeometry read(String id) {
        JsonObject flat = flat(id);
        ItemStack game = game(id);
        if (flat == null) {
            if (!game.isEmpty()) {
                return PackGeometry.game(id, game);
            }
            BackportCore.LOGGER.warn("Modern item models: no pack has model {}", id);
            return new PackGeometry(id, PackGeometry.Kind.MISSING, ItemStack.EMPTY, null, Collections.<String, PackSprite>emptyMap());
        }
        if (!flat.has("elements") && flat.has("parent") && flat.get("parent").getAsString().endsWith("builtin/entity")) {
            return new PackGeometry(id, PackGeometry.Kind.BUILTIN, ItemStack.EMPTY, flat, Collections.<String, PackSprite>emptyMap());
        }
        JsonObject textures = flat.getAsJsonObject("textures");
        Map<String, PackSprite> sprites = new HashMap<>();
        IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        boolean owned = owned(id);
        for (Map.Entry<String, JsonElement> e : textures.entrySet()) {
            String t = PackFlatModels.resolve(textures, "#" + e.getKey());
            if (t == null || sprites.containsKey(t)) {
                continue;
            }
            int c = t.indexOf(':');
            String ns = c < 0 ? "minecraft" : t.substring(0, c);
            String path = t.substring(c + 1);
            if (!owned && !game.isEmpty() && !PackSprite.exists(manager, ns, path)) {
                // Vanilla's model of a thing 1.12.2 or a backport draws with other pictures: that item's own look.
                return PackGeometry.game(id, game);
            }
            String key = ns + ":" + path;
            PackSprite s = SPRITES.get(key);
            if (s == null) {
                s = new PackSprite(ns, path);
                SPRITES.put(key, s);
            }
            sprites.put(t, s);
        }
        return new PackGeometry(id, PackGeometry.Kind.QUADS, ItemStack.EMPTY, flat, sprites);
    }

    /** @return whether a picked pack has model {@code id} itself */
    private static boolean owned(String id) {
        int c = id.indexOf(':');
        for (ModernPack p : ModernPacks.topDown()) {
            if (p.find(id.substring(0, c), "models/" + id.substring(c + 1) + ".json") != null) {
                return true;
            }
        }
        return false;
    }

    /** @return the item vanilla's model {@code minecraft:item/x} or {@code block/x} is of, or empty */
    private static ItemStack game(String id) {
        if (!id.startsWith("minecraft:item/") && !id.startsWith("minecraft:block/")) {
            return ItemStack.EMPTY;
        }
        ItemStack s = ModernItems.stack("minecraft:" + id.substring(id.indexOf('/') + 1));
        return s == null ? ItemStack.EMPTY : s;
    }

    @Nullable
    private static JsonObject raw(String id) {
        int c = id.indexOf(':');
        String ns = id.substring(0, c);
        String path = id.substring(c + 1);
        for (ModernPack p : ModernPacks.topDown()) {
            String f = p.find(ns, "models/" + path + ".json");
            if (f != null) {
                try {
                    return p.json(f).getAsJsonObject();
                } catch (IOException | RuntimeException e) {
                    BackportCore.LOGGER.warn("Modern item models: {} in {} does not read ({})", f, p.getPackName(), e.toString());
                    return null;
                }
            }
        }
        JsonObject v = ModernBlockModels.vanillaModel(ns + "/" + path);
        v = v == null && ns.equals("minecraft") ? more(path) : v;
        if (v != null) {
            return v;
        }
        // A model only the game itself or a mod has.
        try (IResource r = Minecraft.getMinecraft().getResourceManager().getResource(new ResourceLocation(ns, "models/" + path + ".json"));
             InputStream in = r.getInputStream()) {
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static JsonObject more;

    /** @return vanilla's model {@code name} ({@code item/x}), of those {@link ModernBlockModels} leaves out (tools/textures/more_items.py) */
    @Nullable
    private static JsonObject more(String name) {
        if (more == null) {
            try (InputStream in = PackItems.class.getResourceAsStream("/assets/backportcore/modernpacks/vanilla/more_items.json")) {
                more = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String plain : new String[] {"generated", "handheld", "handheld_rod"}) {
                    for (JsonElement n : more.getAsJsonArray(plain)) {
                        JsonObject t = new JsonObject();
                        t.addProperty("layer0", "minecraft:item/" + n.getAsString());
                        JsonObject m = new JsonObject();
                        m.addProperty("parent", "minecraft:item/" + plain);
                        m.add("textures", t);
                        more.getAsJsonObject("models").add("item/" + n.getAsString(), m);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return more.getAsJsonObject("models").getAsJsonObject(name);
    }

    /** @return the model with its parents merged in, the nearest first; null when one is nowhere */
    @Nullable
    private static JsonObject flat(String id) {
        JsonObject out = new JsonObject();
        JsonObject textures = new JsonObject();
        JsonObject display = new JsonObject();
        String m = id;
        for (int depth = 0; ; depth++) {
            JsonObject j = depth < 64 ? raw(m) : null;
            if (j == null) {
                if (depth > 0) {
                    BackportCore.LOGGER.warn("Modern item models: {} has no parent {}", id, m);
                }
                return null;
            }
            for (Map.Entry<String, JsonElement> e : j.entrySet()) {
                String k = e.getKey();
                JsonObject into = "textures".equals(k) ? textures : "display".equals(k) ? display : null;
                if (into != null && e.getValue().isJsonObject()) {
                    for (Map.Entry<String, JsonElement> te : e.getValue().getAsJsonObject().entrySet()) {
                        if (!into.has(te.getKey())) {
                            into.add(te.getKey(), te.getValue());
                        }
                    }
                } else if (into == null && !"parent".equals(k) && !out.has(k)) {
                    out.add(k, e.getValue());
                }
            }
            if (!j.has("parent")) {
                break;
            }
            String p = j.get("parent").getAsString();
            if (PackItemNode.strip(p).startsWith("builtin/")) {
                if (!out.has("elements")) {
                    out.addProperty("parent", p);
                }
                if (p.endsWith("generated") && !out.has("gui_light")) {
                    out.addProperty("gui_light", "front");
                }
                break;
            }
            m = ResourceIds.full(p);
        }
        out.add("textures", textures);
        out.add("display", display);
        return out;
    }

    // ---- which model a stack has

    /** @return the stack's {@code item_model} component, or null */
    @Nullable
    private static String itemModel(ItemStack stack) {
        NBTBase n = stack.hasTagCompound() ? Components.kept(stack, "minecraft:item_model") : null;
        return n instanceof NBTTagString ? Components.full(((NBTTagString) n).getString()) : null;
    }

    private static String id(ItemStack stack) {
        Map<Integer, String> ids = IDS.get(stack.getItem());
        if (ids == null) {
            ids = new HashMap<>();
            IDS.put(stack.getItem(), ids);
        }
        Integer meta = stack.getItem().getHasSubtypes() ? stack.getMetadata() : 0;
        String id = ids.get(meta);
        if (id == null) {
            id = Components.modernId(stack);
            ids.put(meta, id);
        }
        return id;
    }

    /** @return whether a pack that is on defines {@code item_model} {@code id} */
    static boolean defined(String id) {
        return definitions.containsKey(id);
    }

    /** @return the definition that draws the stack, or null when 1.12.2 does */
    @Nullable
    static Definition definition(ItemStack stack) {
        String named = itemModel(stack);
        if (named == null) {
            return definitions.isEmpty() ? null : definitions.get(id(stack));
        }
        Definition d = definitions.get(named);
        if (d == null) {
            d = LOOSE.get(named);
        }
        if (d == null && !named.equals(id(stack))) {
            // Vanilla's definition of another item, with no pack's: that item's own look; else no model at all.
            ItemStack game = named.startsWith("minecraft:") ? ModernItems.stack(named) : ItemStack.EMPTY;
            PackGeometry g = game.isEmpty() ? missing : PackGeometry.game(named, game);
            if (g == null) {
                return null;
            }
            d = new Definition(new PackItemNode.Model(g, new ArrayList<PackItemTint>()), false, true, 1);
            LOOSE.put(named, d);
        }
        return d;
    }

    /** @return the model to draw the stack with, or null for 1.12.2's */
    @Nullable
    public static IBakedModel model(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder) {
        if (stack.isEmpty() || definitions.isEmpty() && !stack.hasTagCompound()) {
            return null;
        }
        Definition d = definition(stack);
        return d == null ? null : new PackItemModel(d, stack, world, holder);
    }

    /** @return the picture of a stack's crumbs, its model's as it lies on the ground, or null for 1.12.2's */
    @Nullable
    static TextureAtlasSprite crumbs(ItemStack stack, @Nullable World world) {
        Definition d = stack.isEmpty() || definitions.isEmpty() && !stack.hasTagCompound() ? null : definition(stack);
        return d == null ? null : new PackItemModel(d, stack, world, null).crumb();
    }

    /** @return whether any item is drawn with a pack's model */
    static boolean modelled() {
        return !definitions.isEmpty() || !LOOSE.isEmpty();
    }

    /** Adds what draws {@code c}'s stack, an item in another (a bundle's). */
    static void layers(PackItemNode.Context c, @Nullable Matrix4f under, List<PackItemNode.Layer> out) {
        Definition d = definition(c.stack);
        if (d != null) {
            d.root.add(c, under, out);
        } else {
            out.add(new PackItemNode.Layer(PackGeometry.game("item", c.stack), under, null, null, c.stack));
        }
    }

    /** @return false for a stack whose definition swaps it into the hand with no dip ({@code hand_animation_on_swap}) */
    static boolean handAnimation(ItemStack stack) {
        Definition d = stack.isEmpty() ? null : definition(stack);
        return d == null || d.handAnimation;
    }

    static float swapScale(ItemStack stack) {
        Definition d = stack.isEmpty() ? null : definition(stack);
        return d == null ? 1 : d.swapScale;
    }

    // ---- worn equipment

    /** @return a number that changes when the packs are read again */
    public static int generation() {
        return generation;
    }

    /** @return whether a picked pack has equipment assets (1.21.2 and later) */
    public static boolean hasEquipment() {
        return equipment;
    }

    /** @return the picked packs' equipment asset {@code id}, or null */
    @Nullable
    public static JsonObject equipment(String id) throws IOException {
        int c = id.indexOf(':');
        for (ModernPack p : ModernPacks.topDown()) {
            String f = p.newest < EQUIPMENT ? null : p.find(id.substring(0, c), (p.newest < DEFINITIONS ? "models/equipment/" : "equipment/")
                    + id.substring(c + 1) + ".json");
            if (f != null) {
                return p.json(f).getAsJsonObject();
            }
        }
        return null;
    }

    /** @return the newest resource format the pack with equipment asset {@code id} is for, 0 for none */
    public static int equipmentFormat(String id) {
        int c = id.indexOf(':');
        for (ModernPack p : ModernPacks.topDown()) {
            if (p.newest >= EQUIPMENT && p.find(id.substring(0, c), (p.newest < DEFINITIONS ? "models/equipment/" : "equipment/")
                    + id.substring(c + 1) + ".json") != null) {
                return p.newest;
            }
        }
        return 0;
    }

    /** @return the top pack's picture {@code <ns>:<file>} itself, or null */
    @Nullable
    public static BufferedImage image(ResourceLocation file) throws IOException {
        for (ModernPack p : ModernPacks.topDown()) {
            String f = p.find(file.getNamespace(), file.getPath());
            if (f != null) {
                return p.image(f);
            }
        }
        return null;
    }

    /** @return the top pack's picture {@code textures/<path>.png} as it is, or null */
    @Nullable
    public static ResourceLocation picture(String ns, String path) {
        return PackItemSpecial.raw(ns, path);
    }

    /** @return how many items the picked packs define (self-tests) */
    public static int size() {
        return definitions.size();
    }

    /**
     * @return what a stack is drawn with, for self-tests: a model's name, then {@code *} and its tints, {@code @} for a
     *         special model; null where 1.12.2 draws it
     */
    @Nullable
    public static List<String> describe(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder,
                                        ItemCameraTransforms.TransformType type) {
        IBakedModel m = model(stack, world, holder);
        return m == null ? null : ((PackItemModel) ((PackItemModel) m).handlePerspective(type).getLeft()).describe();
    }
}
