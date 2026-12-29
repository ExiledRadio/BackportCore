package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.nbt.ItemComponents;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.BlockNbt;
import com.exiledradio.backportcore.structure.ModernExport;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.google.gson.JsonObject;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Today's {@code item_stack}, {@code item_predicate}, {@code block_state} and {@code block_predicate}, written in any
 * version's form ({@code stick{display:{Name:'"A"'}}}, 1.20.5's {@code stick[custom_name='"A"']}). Ids are resolved
 * when the command runs, so a function naming something 1.12.2 lacks still loads and only that command fails, saying so.
 *
 * @since 1.9.0
 */
public final class Things {

    private Things() {
    }

    // ---- items

    /** An item as written: id, components, NBT. */
    public static final class ItemInput {
        public final ResourceLocation id;
        public final NBTTagCompound components;
        @Nullable
        public final NBTTagCompound nbt;

        ItemInput(ResourceLocation id, NBTTagCompound components, @Nullable NBTTagCompound nbt) {
            this.id = id;
            this.components = components;
            this.nbt = nbt;
        }

        /**
         * As {@link #create}, but {@code minecraft:air} (with any components) is the empty stack, as today's
         * {@code ItemInput.createItemStack} gives it: what {@code item replace ... with minecraft:air} puts in a slot.
         */
        public ItemStack createOrEmpty(int count) throws CommandSyntaxException {
            if ("minecraft".equals(id.getNamespace()) && "air".equals(id.getPath())) {
                return ItemStack.EMPTY;
            }
            return create(count);
        }

        /** @return the stack, or fails naming the item 1.12.2 and the installed backports lack */
        public ItemStack create(int count) throws CommandSyntaxException {
            NBTTagCompound modern = new NBTTagCompound();
            modern.setString("id", id.toString());
            modern.setInteger("count", count);
            if (!components.isEmpty()) {
                modern.setTag("components", components);
            }
            if (nbt != null) {
                modern.setTag("tag", nbt);
            }
            ItemStack s = EntityNbt.stack(modern);
            if (s.isEmpty()) {
                throw Errors.UNKNOWN_ITEM.create(id);
            }
            s.setCount(count);
            return s;
        }

        @Override
        public String toString() {
            return id.toString();
        }
    }

    public static ArgumentType<ItemInput> item() {
        return r -> {
            ResourceLocation id = Ids.read(r);
            NBTTagCompound components = new NBTTagCompound();
            if (r.canRead() && r.peek() == '[') {
                r.skip();
                r.skipWhitespace();
                while (r.canRead() && r.peek() != ']') {
                    boolean remove = false;
                    if (r.peek() == '!') {
                        r.skip();
                        remove = true;
                    }
                    ResourceLocation key = Ids.read(r);
                    r.skipWhitespace();
                    if (remove) {
                        components.setTag("!" + key, new NBTTagCompound());
                    } else {
                        r.expect('=');
                        r.skipWhitespace();
                        components.setTag(key.toString(), Snbt.readValue(r));
                    }
                    r.skipWhitespace();
                    if (r.canRead() && r.peek() == ',') {
                        r.skip();
                        r.skipWhitespace();
                    } else if (!r.canRead() || r.peek() != ']') {
                        throw Errors.simple("Expected ',' or ']'").createWithContext(r);
                    }
                }
                r.expect(']');
            }
            NBTTagCompound nbt = null;
            if (r.canRead() && r.peek() == '{') {
                nbt = Snbt.readCompound(r);
            }
            return new ItemInput(id, components, nbt);
        };
    }

    public static ItemInput item(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, ItemInput.class);
    }

    /** An item test as written. */
    public static final class ItemTest implements Predicate<ItemStack> {
        final String text;
        final Predicate<ItemStack> test;

        ItemTest(String text, Predicate<ItemStack> test) {
            this.text = text;
            this.test = test;
        }

        @Override
        public boolean test(ItemStack s) {
            return test.test(s);
        }

        @Override
        public String toString() {
            return text;
        }
    }

    public static ArgumentType<ItemTest> itemPredicate() {
        return r -> {
            int start = r.getCursor();
            Predicate<ItemStack> base;
            if (r.canRead() && r.peek() == '*') {
                r.skip();
                base = s -> !s.isEmpty();
            } else {
                Ids.Tagged t = Ids.readTagged(r);
                if (t.tag) {
                    String tag = t.id.toString();
                    base = s -> !s.isEmpty() && Tags.item(tag).contains(s);
                } else {
                    base = isItem(t.id.toString());
                }
            }
            Predicate<ItemStack> test = base;
            if (r.canRead() && r.peek() == '[') {
                Predicate<ItemStack> comps = componentTests(r);
                Predicate<ItemStack> b = test;
                test = s -> b.test(s) && comps.test(s);
            }
            if (r.canRead() && r.peek() == '{') {
                NBTTagCompound pattern = Snbt.readCompound(r);
                Predicate<ItemStack> b = test;
                test = s -> b.test(s) && NbtPath.matches(pattern, EntityNbt.itemView(s).getCompoundTag("tag"));
            }
            return new ItemTest(r.getString().substring(start, r.getCursor()), test);
        };
    }

    public static ItemTest itemPredicate(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, ItemTest.class);
    }

    /** True for a stack of today's item (and its metadata, for items 1.13 split out of one). */
    public static Predicate<ItemStack> isItem(String id) {
        return s -> {
            if (s.isEmpty()) {
                return false;
            }
            ItemStack want = ModernItems.stack(id);
            if (!want.isEmpty()) {
                return want.getItem() == s.getItem() && (!want.getHasSubtypes() || want.getMetadata() == s.getMetadata())
                        && ModernItems.sameEgg(want, s);
            }
            Item item = Item.REGISTRY.getObject(ResourceIds.of(id));
            return item != null && item == s.getItem();
        };
    }

    /** 1.20.5's {@code [damage=5, !enchantments, count=2..|custom_data~{a:1}]}. */
    private static Predicate<ItemStack> componentTests(StringReader r) throws CommandSyntaxException {
        r.expect('[');
        List<Predicate<ItemStack>> all = new ArrayList<Predicate<ItemStack>>();
        r.skipWhitespace();
        while (r.canRead() && r.peek() != ']') {
            List<Predicate<ItemStack>> any = new ArrayList<Predicate<ItemStack>>();
            while (true) {
                r.skipWhitespace();
                boolean not = false;
                if (r.canRead() && r.peek() == '!') {
                    r.skip();
                    not = true;
                }
                ResourceLocation key = Ids.read(r);
                r.skipWhitespace();
                Predicate<ItemStack> one;
                if (r.canRead() && (r.peek() == '=' || r.peek() == '~')) {
                    boolean sub = r.read() == '~';
                    r.skipWhitespace();
                    if (key.toString().equals("minecraft:count")) {
                        Range range = Range.read(r, true);
                        one = s -> range.test(s.getCount());
                    } else {
                        NBTBase value = Snbt.readValue(r);
                        String k = key.toString();
                        if (sub) {
                            // key~value is an item sub-predicate (26.x): the value is tested, not just the component's presence
                            JsonObject test = new JsonObject();
                            test.add(k, Texts.nbtToJson(value, false));
                            one = s -> !s.isEmpty() && Components.matchesPredicates(s, test, null);
                        } else {
                            one = s -> has(s, k, value);
                        }
                    }
                } else {
                    String k = key.toString();
                    one = s -> has(s, k, null);
                }
                Predicate<ItemStack> o = one;
                any.add(not ? s -> !o.test(s) : one);
                r.skipWhitespace();
                if (r.canRead() && r.peek() == '|') {
                    r.skip();
                    continue;
                }
                break;
            }
            all.add(s -> {
                for (Predicate<ItemStack> p : any) {
                    if (p.test(s)) {
                        return true;
                    }
                }
                return false;
            });
            r.skipWhitespace();
            if (r.canRead() && r.peek() == ',') {
                r.skip();
            }
            r.skipWhitespace();
        }
        r.expect(']');
        return s -> {
            for (Predicate<ItemStack> p : all) {
                if (!p.test(s)) {
                    return false;
                }
            }
            return true;
        };
    }

    private static boolean has(ItemStack s, String component, @Nullable NBTBase value) {
        if (s.isEmpty()) {
            return false;
        }
        if (component.equals("minecraft:damage") && value == null) {
            return s.isItemStackDamageable();
        }
        return ItemComponents.get().has(s, component, value);
    }

    // ---- blocks

    /** A block state as written: name, properties, NBT. */
    public static final class BlockInput {
        public final String name;
        public final Map<String, String> props;
        @Nullable
        public final NBTTagCompound nbt;
        final boolean tag;

        BlockInput(String name, Map<String, String> props, @Nullable NBTTagCompound nbt, boolean tag) {
            this.name = name;
            this.props = props;
            this.nbt = nbt;
            this.tag = tag;
        }

        /** @return 1.12.2's state, or fails naming the block 1.12.2 and the installed backports lack */
        public ModernPalette.Resolved resolve() throws CommandSyntaxException {
            ModernPalette.Resolved r = ModernPalette.resolve(name, props, Integer.MAX_VALUE);
            if (r.state == null) {
                throw Errors.UNKNOWN_BLOCK.create(name);
            }
            return r;
        }

        /** Places it, with its NBT (and the tile data 1.13 moved into names). */
        public boolean place(World w, BlockPos pos, int flags) throws CommandSyntaxException {
            ModernPalette.Resolved r = resolve();
            if (!put(w, pos, r, flags)) {
                return false;
            }
            if (r.tile != null || nbt != null) {
                TileEntity te = w.getTileEntity(pos);
                if (te != null) {
                    BlockNbt.load(te, nbt == null ? new NBTTagCompound() : nbt, r.tile, 0, true);
                }
            }
            ModernTemplate.pairChest(w, pos, name.indexOf(':') < 0 ? "minecraft:" + name : name, props,
                    Mirror.NONE, Rotation.NONE);
            return true;
        }

        /** The block with its water ({@code waterlogged=true}, or a block that is always in water), or dry. */
        private static boolean put(World w, BlockPos pos, ModernPalette.Resolved r, int flags) {
            Block kind = r.state.getBlock();
            boolean wet = r.water || kind instanceof Waterloggable
                    && ((Waterloggable) kind).waterNeed(r.state) == Waterloggable.Need.REQUIRED;
            if (r.state.getMaterial().isLiquid() || !wet) {
                return !Waterlogging.hasWaterSource(w, pos) || kind instanceof BlockLiquid
                        ? w.setBlockState(pos, r.state, flags) : Waterlogging.placeDry(w, pos, r.state, flags);
            }
            return Waterlogging.placeWithWater(w, pos, r.state, flags) || w.getBlockState(pos) == r.state;
        }

        /** True when the position already holds this block, wet or dry as asked. */
        public boolean isThere(World w, BlockPos pos) throws CommandSyntaxException {
            ModernPalette.Resolved r = resolve();
            return w.getBlockState(pos) == r.state && (r.state.getMaterial().isLiquid()
                    || Waterlogging.hasWaterSource(w, pos) == r.water
                    || r.water && !Waterlogging.canHoldWater(r.state, w, pos));
        }

        @Nullable
        private Set<IBlockState> legacy;

        /** True when the state is one 1.12.2 state of this block (any properties): cached per argument. */
        boolean sameBlock(IBlockState state) {
            Set<IBlockState> set = legacy;
            if (set == null) {
                set = new HashSet<IBlockState>(ModernPalette.legacyStates(name));
                ModernPalette.Resolved r = ModernPalette.resolveUpToDate(name, Collections.<String, String>emptyMap());
                if (r.state != null) {
                    set.add(r.state);
                }
                legacy = set;
            }
            if (set.contains(state)) {
                return true;
            }
            // A block whose metadata says nothing of its kind (stairs' facing): any state of that block.
            for (IBlockState s : set) {
                if (s.getBlock() == state.getBlock() && set.size() == 1 && !hasVariantMeta(s)) {
                    return true;
                }
            }
            for (IBlockState s : set) {
                if (s.getBlock() == state.getBlock() && s.getBlock().getMetaFromState(s) == state.getBlock().getMetaFromState(state)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** True for a block whose metadata picks a kind (stone's granite), not a shape or facing. */
    private static boolean hasVariantMeta(IBlockState s) {
        for (IProperty<?> p : s.getPropertyKeys()) {
            String n = p.getName();
            if (n.equals("variant") || n.equals("type") || n.equals("color")) {
                return true;
            }
        }
        return false;
    }

    private static BlockInput readBlock(StringReader r, boolean allowTag) throws CommandSyntaxException {
        boolean tag = false;
        if (allowTag && r.canRead() && r.peek() == '#') {
            r.skip();
            tag = true;
        }
        ResourceLocation id = Ids.read(r);
        Map<String, String> props = new LinkedHashMap<String, String>();
        if (r.canRead() && r.peek() == '[') {
            r.skip();
            r.skipWhitespace();
            while (r.canRead() && r.peek() != ']') {
                r.skipWhitespace();
                String k = r.readString();
                r.skipWhitespace();
                r.expect('=');
                r.skipWhitespace();
                String v = r.readString();
                props.put(k, v);
                r.skipWhitespace();
                if (r.canRead() && r.peek() == ',') {
                    r.skip();
                }
                r.skipWhitespace();
            }
            r.expect(']');
        }
        NBTTagCompound nbt = null;
        if (r.canRead() && r.peek() == '{') {
            nbt = Snbt.readCompound(r);
        }
        return new BlockInput(id.toString(), props, nbt, tag);
    }

    public static ArgumentType<BlockInput> block() {
        return r -> readBlock(r, false);
    }

    public static BlockInput block(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, BlockInput.class);
    }

    /** A block test: the state at a position (with its block entity's NBT for {@code {...}}). */
    public interface BlockTest {
        boolean test(World w, BlockPos pos);
    }

    public static ArgumentType<BlockTest> blockPredicate() {
        return r -> {
            BlockInput in = readBlock(r, true);
            return (w, pos) -> testBlock(in, w, pos);
        };
    }

    public static BlockTest blockPredicate(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, BlockTest.class);
    }

    /** Reads the {@code [k=v,...]} part of a modern state string into {@code props}. */
    static void stateProps(String text, Map<String, String> props) {
        int open = text.indexOf('[');
        int close = text.lastIndexOf(']');
        if (open < 0 || close < open) {
            return;
        }
        for (String pair : text.substring(open + 1, close).split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                props.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
            }
        }
    }

    static boolean testBlock(BlockInput in, World w, BlockPos pos) {
        IBlockState state = w.getBlockState(pos);
        if (in.tag) {
            if (!Tags.block(in.name).contains(state)) {
                return false;
            }
        }
        if (!in.tag && !in.sameBlock(state)) {
            return false;
        }
        if (!in.props.isEmpty()) {
            IBlockState actual = state.getActualState(w, pos);
            Map<String, String> have = new LinkedHashMap<String, String>();
            stateProps(ModernExport.modernStateText(state, actual), have);
            for (Map.Entry<String, String> p : in.props.entrySet()) {
                if ("waterlogged".equals(p.getKey())) {
                    boolean wet = !state.getMaterial().isLiquid() && Waterlogging.hasWaterSource(w, pos);
                    if (wet != "true".equals(p.getValue())) {
                        return false;
                    }
                    continue;
                }
                String v = have.get(p.getKey());
                if (v != null && !v.equals(p.getValue())) {
                    return false;
                }
                if (v == null && !legacyHas(state, p.getKey(), p.getValue())) {
                    return false;
                }
            }
        }
        if (in.nbt != null) {
            TileEntity te = w.getTileEntity(pos);
            if (te == null || !NbtPath.matches(in.nbt, BlockNbt.view(te))) {
                return false;
            }
        }
        return true;
    }

    private static boolean legacyHas(IBlockState state, String key, String value) {
        for (IProperty<?> p : state.getPropertyKeys()) {
            if (p.getName().equals(key)) {
                return value.equals(String.valueOf(state.getValue(p)).toLowerCase(Locale.ROOT));
            }
        }
        // A property 1.12.2's block does not have (waterlogged=false): true only for its default.
        return "false".equals(value) || "none".equals(value);
    }
}
