package com.exiledradio.backportcore.boat;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * One backport's boat woods: registers each with {@link BoatWood}, makes its {@link ItemWoodBoat}s under the backport's
 * names ({@code cherry_boat}, {@code bamboo_raft}, {@code cherry_chest_boat}, {@code bamboo_chest_raft}) and adds the
 * recipes: five planks in a U make a boat (or raft); a boat and a chest, shapeless, make the chest form.
 *
 * <p>Game Drops, Trails &amp; Tales and Tricky Trials each had this loop, and an enum of their woods, until Core 1.6.0.
 * The owner keeps its registry event handlers, its config switches and its old-name renames ({@link Boats#renamed});
 * it calls {@link #registerItems} and {@link #registerRecipes} from them.
 *
 * <pre>{@code
 * static final BoatItems BOATS = new BoatItems(MOD_ID)
 *         .wood("cherry", false, () -> planks("cherry_planks"), () -> ModConfig.cherry.enabled);
 * }</pre>
 */
public final class BoatItems {

    /** The owner's item helper ({@code Content.item}): names, registers and returns an item in its namespace. */
    public interface ItemRegistrar {
        Item item(IForgeRegistry<Item> registry, String name, Item item);
    }

    private static final class Wood {
        final String name;
        final boolean raft;
        final Supplier<ItemStack> planks;
        final BooleanSupplier present;

        Wood(String name, boolean raft, Supplier<ItemStack> planks, BooleanSupplier present) {
            this.name = name;
            this.raft = raft;
            this.planks = planks;
            this.present = present;
        }
    }

    private final String namespace;
    private final List<Wood> woods = new ArrayList<Wood>();
    private final Map<String, Item> items = new HashMap<String, Item>();

    /** @param namespace the owner's mod id: its items, recipes, textures and Core wood ids are named in it */
    public BoatItems(String namespace) {
        this.namespace = namespace;
    }

    /**
     * Adds a wood, in registration order.
     *
     * @param name    {@code "cherry"}: the Core wood is {@code <namespace>:cherry}, the textures
     *                {@code <namespace>:textures/entity/boat/cherry.png} and {@code .../chest_boat/cherry.png}
     * @param raft    1.20's raft (bamboo): its model, its seat, and {@code _raft} item names
     * @param planks  one of the wood's planks, or null when its planks are not in this game (no recipe then)
     * @param present whether this wood's boats are in this game (its stream is on)
     */
    public BoatItems wood(String name, boolean raft, Supplier<ItemStack> planks, BooleanSupplier present) {
        this.woods.add(new Wood(name, raft, planks, present));
        return this;
    }

    /** {@code "poplar_boat"}, {@code "bamboo_raft"}; with a chest {@code "poplar_chest_boat"}, {@code "bamboo_chest_raft"} */
    public static String itemName(String name, boolean raft, boolean chest) {
        return name + (chest ? "_chest" : "") + (raft ? "_raft" : "_boat");
    }

    private ResourceLocation id(String path) {
        return new ResourceLocation(this.namespace, path);
    }

    /**
     * Registers each present wood with Core and its items. Call it from the owner's {@code RegistryEvent.Register<Item>}.
     *
     * @param chestBoats whether chest boats exist in this game (Wild Update owns them, 1.19)
     */
    public void registerItems(IForgeRegistry<Item> registry, ItemRegistrar registrar, boolean chestBoats) {
        for (final Wood w : this.woods) {
            if (!w.present.getAsBoolean()) {
                continue;
            }
            BoatWood wood = BoatWood.register(id(w.name), w.planks, w.raft)
                    .setTextures(id("textures/entity/boat/" + w.name + ".png"), id("textures/entity/chest_boat/" + w.name + ".png"));
            for (boolean chest : chestBoats ? new boolean[] {false, true} : new boolean[] {false}) {
                String name = itemName(w.name, w.raft, chest);
                Item item = registrar.item(registry, name, new ItemWoodBoat(wood, chest));
                this.items.put(name, item);
                if (chest) {
                    wood.setChestBoatItem(item);
                } else {
                    wood.setBoatItem(item);
                }
            }
        }
    }

    /** Adds each registered boat's recipes. Call it from the owner's {@code RegistryEvent.Register<IRecipe>}. */
    public void registerRecipes(IForgeRegistry<IRecipe> registry) {
        for (Wood w : this.woods) {
            Item boat = item(w.name, false);
            Item chestBoat = item(w.name, true);
            ItemStack planks = w.planks.get();
            if (boat == null || planks == null) {
                continue;
            }
            ResourceLocation id = id(itemName(w.name, w.raft, false));
            registry.register(new ShapedOreRecipe(id, new ItemStack(boat), "# #", "###", '#', planks).setRegistryName(id));
            if (chestBoat == null) {
                continue;
            }
            ResourceLocation cid = id(itemName(w.name, w.raft, true));
            registry.register(new ShapelessOreRecipe(cid, new ItemStack(chestBoat), Blocks.CHEST, boat).setRegistryName(cid));
        }
    }

    /** @return the item of a wood's boat or chest boat, or null if it is not in this game */
    @Nullable
    public Item item(String wood, boolean chest) {
        for (Wood w : this.woods) {
            if (w.name.equals(wood)) {
                return this.items.get(itemName(w.name, w.raft, chest));
            }
        }
        return null;
    }

    /** @return Core's wood {@code <namespace>:<wood>}, or null when its boats are not in this game */
    @Nullable
    public BoatWood core(String wood) {
        return BoatWood.find(this.namespace + ":" + wood);
    }
}
