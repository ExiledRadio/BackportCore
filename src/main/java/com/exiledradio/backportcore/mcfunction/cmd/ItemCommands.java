package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Coords;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Slots;
import com.exiledradio.backportcore.mcfunction.arg.Things;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * Today's {@code /item} (1.17) and {@code /loot} (1.14), on 1.12.2's containers, entity slots and loot tables. Item
 * modifiers are read by Core's loot reader ({@link ModernLoot#modify}), by id or written inline.
 *
 * @since 1.9.0
 */
public final class ItemCommands {

    static final DynamicCommandExceptionType NOT_CONTAINER = Errors.dynamic("Target position %s is not a container");
    static final DynamicCommandExceptionType SOURCE_NOT_CONTAINER = Errors.dynamic("Source position %s is not a container");
    static final DynamicCommandExceptionType NO_SLOT = Errors.dynamic("Source does not have slot %s");
    static final DynamicCommandExceptionType NO_TARGETS = Errors.dynamic("No targets accepted item into slot %s");
    static final DynamicCommandExceptionType UNKNOWN_MODIFIER = Errors.dynamic("Unknown item modifier '%s'");
    static final DynamicCommandExceptionType NO_LOOT_TABLE = Errors.dynamic("Entity %s has no loot table");
    static final DynamicCommandExceptionType NO_HAND = Errors.dynamic("Entity %s can't hold items");
    static final DynamicCommandExceptionType NOT_LIVING = Errors.dynamic("%s is not a living entity");

    private ItemCommands() {
    }

    public static void register(CommandDispatcher<Source> d) {
        registerItem(d);
        registerLoot(d);
    }

    // ---- item modifiers

    /** An item modifier argument: an id, or the modifier written out as SNBT. */
    public static final class Modifier {
        @Nullable
        final ResourceLocation id;
        @Nullable
        final JsonElement inline;

        Modifier(@Nullable ResourceLocation id, @Nullable JsonElement inline) {
            this.id = id;
            this.inline = inline;
        }

        ItemStack apply(Source s, ItemStack stack) throws CommandSyntaxException {
            JsonElement json = inline;
            com.exiledradio.backportcore.datapack.PackFormat format = null;
            if (json == null) {
                PackFiles.Found f = ModernLoot.itemModifier(id.toString());
                if (f == null) {
                    throw UNKNOWN_MODIFIER.create(id);
                }
                json = f.json;
                format = f.format;
            }
            return ModernLoot.modify(json, stack, s.world, s.entity, s.pos, format);
        }
    }

    public static ArgumentType<Modifier> modifier() {
        return r -> {
            if (r.canRead() && (r.peek() == '{' || r.peek() == '[')) {
                return new Modifier(null, json(Snbt.readValue(r)));
            }
            return new Modifier(Ids.read(r), null);
        };
    }

    /** SNBT read as today's game reads a modifier written inline: bytes 0 and 1 as booleans. */
    static JsonElement json(NBTBase t) {
        if (t instanceof NBTTagCompound) {
            JsonObject o = new JsonObject();
            NBTTagCompound c = (NBTTagCompound) t;
            for (String k : c.getKeySet()) {
                o.add(k, json(c.getTag(k)));
            }
            return o;
        }
        if (t instanceof NBTTagList) {
            JsonArray a = new JsonArray();
            NBTTagList l = (NBTTagList) t;
            for (int i = 0; i < l.tagCount(); i++) {
                a.add(json(l.get(i)));
            }
            return a;
        }
        if (t instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) t).getString());
        }
        if (t instanceof NBTTagByte && (((NBTTagByte) t).getByte() == 0 || ((NBTTagByte) t).getByte() == 1)) {
            return new JsonPrimitive(((NBTTagByte) t).getByte() == 1);
        }
        if (t instanceof NBTPrimitive) {
            byte id = t.getId();
            NBTPrimitive p = (NBTPrimitive) t;
            return id == 5 || id == 6 ? new JsonPrimitive(p.getDouble()) : new JsonPrimitive(p.getLong());
        }
        return new JsonPrimitive(t.toString());
    }

    // ---- slots of a target

    private static TileEntity container(Source s, BlockPos pos, DynamicCommandExceptionType error) throws CommandSyntaxException {
        TileEntity te = s.world.getTileEntity(pos);
        if (!(te instanceof IInventory)) {
            throw error.create(pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
        }
        return te;
    }

    private static Slots.Slot blockSlot(Source s, BlockPos pos, Slots.Range range, DynamicCommandExceptionType error) throws CommandSyntaxException {
        List<Slots.Slot> slots = Slots.of(container(s, pos, error), range);
        if (slots.isEmpty()) {
            throw NO_SLOT.create(range.text);
        }
        return slots.get(0);
    }

    @Nullable
    private static Slots.Slot entitySlot(Entity e, Slots.Range range) {
        List<Slots.Slot> slots = Slots.of(e, range);
        return slots.isEmpty() ? null : slots.get(0);
    }

    private static String stackName(ItemStack stack) {
        return stack.isEmpty() ? "Air" : "[" + stack.getDisplayName() + "]";
    }

    // ---- /item

    /** What a source slot gives: a stack read from a block or an entity. */
    @FunctionalInterface
    private interface Supplier {
        ItemStack get(CommandContext<Source> ctx) throws CommandSyntaxException;
    }

    private static void registerItem(CommandDispatcher<Source> d) {
        ArgumentBuilder<Source, ?> replace = literal("replace");
        ArgumentBuilder<Source, ?> modify = literal("modify");
        for (String kind : new String[] {"block", "entity"}) {
            boolean block = kind.equals("block");
            ArgumentBuilder<Source, ?> target = block ? argument("pos", Coords.blockPos()) : argument("targets", EntityArg.entities());
            ArgumentBuilder<Source, ?> slot = argument("slot", Slots.range(false));
            slot.then(literal("with").then(argument("item", Things.item())
                    .executes(ctx -> replace(ctx, block, Things.item(ctx, "item").createOrEmpty(1)))
                    .then(argument("count", IntegerArgumentType.integer(1, 99))
                            .executes(ctx -> replace(ctx, block, Things.item(ctx, "item").createOrEmpty(IntegerArgumentType.getInteger(ctx, "count")))))));
            ArgumentBuilder<Source, ?> from = literal("from");
            Supplier fromBlock = ctx -> blockSlot(ctx.getSource(), Coords.loadedBlockPos(ctx, "source"), Slots.range(ctx, "sourceSlot"), SOURCE_NOT_CONTAINER).get().copy();
            Supplier fromEntity = ctx -> {
                Entity e = EntityArg.getEntity(ctx, "source");
                Slots.Slot sl = entitySlot(e, Slots.range(ctx, "sourceSlot"));
                if (sl == null) {
                    throw NO_SLOT.create(Slots.range(ctx, "sourceSlot").text);
                }
                return sl.get().copy();
            };
            from.then(literal("block").then(argument("source", Coords.blockPos()).then(argument("sourceSlot", Slots.range(false))
                    .executes(ctx -> replace(ctx, block, fromBlock.get(ctx)))
                    .then(argument("modifier", modifier()).executes(ctx -> replace(ctx, block,
                            ctx.getArgument("modifier", Modifier.class).apply(ctx.getSource(), fromBlock.get(ctx))))))));
            from.then(literal("entity").then(argument("source", EntityArg.entity()).then(argument("sourceSlot", Slots.range(false))
                    .executes(ctx -> replace(ctx, block, fromEntity.get(ctx)))
                    .then(argument("modifier", modifier()).executes(ctx -> replace(ctx, block,
                            ctx.getArgument("modifier", Modifier.class).apply(ctx.getSource(), fromEntity.get(ctx))))))));
            slot.then(from);
            replace.then(literal(kind).then(target.then(slot)));

            ArgumentBuilder<Source, ?> mTarget = block ? argument("pos", Coords.blockPos()) : argument("targets", EntityArg.entities());
            modify.then(literal(kind).then(mTarget.then(argument("slot", modifySlot())
                    .then(argument("modifier", modifier()).executes(ctx -> modify(ctx, block))))));
        }
        d.register(literal("item").requires(level(2)).then(replace).then(modify));
    }

    private static int replace(CommandContext<Source> ctx, boolean block, ItemStack stack) throws CommandSyntaxException {
        Source s = ctx.getSource();
        Slots.Range range = Slots.range(ctx, "slot");
        if (block) {
            BlockPos pos = Coords.loadedBlockPos(ctx, "pos");
            Slots.Slot slot = blockSlot(s, pos, range, NOT_CONTAINER);
            if (!slot.set(stack.copy())) {
                throw NO_TARGETS.create(range.text);
            }
            s.success(msg("Replaced a slot at %s, %s, %s with %s", pos.getX(), pos.getY(), pos.getZ(), stackName(stack)), true);
            return 1;
        }
        List<Entity> changed = new ArrayList<Entity>();
        for (Entity e : EntityArg.getEntities(ctx, "targets")) {
            Slots.Slot slot = entitySlot(e, range);
            if (slot != null && slot.set(stack.copy())) {
                changed.add(e);
                if (e instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) e).inventoryContainer.detectAndSendChanges();
                }
            }
        }
        if (changed.isEmpty()) {
            throw NO_TARGETS.create(range.text);
        }
        s.success(changed.size() == 1 ? msg("Replaced a slot on %s with %s", changed.get(0).getName(), stackName(stack))
                : msg("Replaced a slot on %s entities with %s", changed.size(), stackName(stack)), true);
        return changed.size();
    }

    /** {@code item modify}'s slot: a slot name, or (26.x) a slot source by id or written out. */
    static final class ModifySlot {
        @Nullable
        final Slots.Range range;
        @Nullable
        final ResourceLocation source;
        @Nullable
        final JsonElement inline;
        final String text;

        ModifySlot(@Nullable Slots.Range range, @Nullable ResourceLocation source, @Nullable JsonElement inline, String text) {
            this.range = range;
            this.source = source;
            this.inline = inline;
            this.text = text;
        }
    }

    static final DynamicCommandExceptionType UNKNOWN_SLOT_SOURCE = Errors.dynamic("Unknown slot source '%s'");

    static ArgumentType<ModifySlot> modifySlot() {
        return r -> {
            int start = r.getCursor();
            if (r.canRead() && (r.peek() == '{' || r.peek() == '[')) {
                JsonElement inline = json(Snbt.readValue(r));
                return new ModifySlot(null, null, inline, r.getString().substring(start, r.getCursor()));
            }
            try {
                Slots.Range range = Slots.range(false).parse(r);
                return new ModifySlot(range, null, null, range.text);
            } catch (CommandSyntaxException e) {
                r.setCursor(start);
                String word = Ids.readWord(r);
                r.setCursor(start);
                if (word.indexOf(':') < 0) {
                    throw e;
                }
                ResourceLocation id = Ids.read(r);
                return new ModifySlot(null, id, null, id.toString());
            }
        };
    }

    private static int modify(CommandContext<Source> ctx, boolean block) throws CommandSyntaxException {
        Source s = ctx.getSource();
        ModifySlot target = ctx.getArgument("slot", ModifySlot.class);
        Modifier m = ctx.getArgument("modifier", Modifier.class);
        if (target.range == null) {
            return modifySources(ctx, block, target, m);
        }
        Slots.Range range = target.range;
        if (block) {
            BlockPos pos = Coords.loadedBlockPos(ctx, "pos");
            Slots.Slot slot = blockSlot(s, pos, range, NOT_CONTAINER);
            ItemStack out = m.apply(s, slot.get());
            slot.set(out);
            s.success(msg("Modified item in slot %s at %s, %s, %s", range.text, pos.getX(), pos.getY(), pos.getZ()), true);
            return 1;
        }
        List<Entity> changed = new ArrayList<Entity>();
        for (Entity e : EntityArg.getEntities(ctx, "targets")) {
            Slots.Slot slot = entitySlot(e, range);
            if (slot != null && slot.set(m.apply(s, slot.get()))) {
                changed.add(e);
                if (e instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) e).inventoryContainer.detectAndSendChanges();
                }
            }
        }
        if (changed.isEmpty()) {
            throw NO_TARGETS.create(range.text);
        }
        s.success(changed.size() == 1 ? msg("Modified item in slot %s of %s", range.text, changed.get(0).getName())
                : msg("Modified item in slot %s of %s entities", range.text, changed.size()), true);
        return changed.size();
    }

    /** 26.x: every slot a slot source gives, on each target. */
    private static int modifySources(CommandContext<Source> ctx, boolean block, ModifySlot slot, Modifier m) throws CommandSyntaxException {
        Source s = ctx.getSource();
        JsonElement json = slot.inline;
        com.exiledradio.backportcore.datapack.PackFormat format = null;
        if (json == null) {
            PackFiles.Found f = com.exiledradio.backportcore.mcfunction.arg.SlotSources.find(slot.source.toString());
            if (f == null) {
                throw UNKNOWN_SLOT_SOURCE.create(slot.source);
            }
            json = f.json;
            format = f.format;
        }
        int changed = 0;
        if (block) {
            BlockPos pos = Coords.loadedBlockPos(ctx, "pos");
            TileEntity te = container(s, pos, NOT_CONTAINER);
            for (Slots.Slot sl : com.exiledradio.backportcore.mcfunction.arg.SlotSources.slots(json, null, te, format)) {
                if (sl.set(m.apply(s, sl.get()))) {
                    changed++;
                }
            }
        } else {
            for (Entity e : EntityArg.getEntities(ctx, "targets")) {
                for (Slots.Slot sl : com.exiledradio.backportcore.mcfunction.arg.SlotSources.slots(json, e, null, format)) {
                    if (sl.set(m.apply(s, sl.get()))) {
                        changed++;
                    }
                }
                if (e instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) e).inventoryContainer.detectAndSendChanges();
                }
            }
        }
        if (changed == 0) {
            throw NO_TARGETS.create(slot.text);
        }
        s.success(msg("Modified %s items in %s", changed, slot.text), true);
        return changed;
    }

    // ---- /loot

    /** Rolls the items of a {@code /loot} source. */
    @FunctionalInterface
    private interface LootSource {
        List<ItemStack> roll(CommandContext<Source> ctx) throws CommandSyntaxException;
    }

    /** Puts the rolled items somewhere. */
    @FunctionalInterface
    private interface LootTarget {
        int drop(CommandContext<Source> ctx, List<ItemStack> items) throws CommandSyntaxException;
    }

    private static void registerLoot(CommandDispatcher<Source> d) {
        com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder<Source> root = literal("loot");
        root.requires(level(2));
        LootTarget give = (ctx, items) -> give(ctx, EntityArg.getPlayers(ctx, "players"), items);
        root.then(literal("give").then(sources(argument("players", EntityArg.players()), give)));
        root.then(literal("insert").then(sources(argument("targetPos", Coords.blockPos()), ItemCommands::insert)));
        root.then(literal("spawn").then(sources(argument("targetPos", Coords.vec3()), ItemCommands::spawn)));
        ArgumentBuilder<Source, ?> replace = literal("replace");
        ArgumentBuilder<Source, ?> slotB = argument("slot", Slots.range(false));
        sources(slotB, (ctx, items) -> replaceBlock(ctx, items, -1));
        slotB.then(sources(argument("count", IntegerArgumentType.integer(0)), (ctx, items) -> replaceBlock(ctx, items, IntegerArgumentType.getInteger(ctx, "count"))));
        replace.then(literal("block").then(argument("targetPos", Coords.blockPos()).then(slotB)));
        ArgumentBuilder<Source, ?> slotE = argument("slot", Slots.range(false));
        sources(slotE, (ctx, items) -> replaceEntities(ctx, items, -1));
        slotE.then(sources(argument("count", IntegerArgumentType.integer(0)), (ctx, items) -> replaceEntities(ctx, items, IntegerArgumentType.getInteger(ctx, "count"))));
        replace.then(literal("entity").then(argument("entities", EntityArg.entities()).then(slotE)));
        root.then(replace);
        d.register(root);
    }

    /** Adds the four sources under a target node. */
    private static ArgumentBuilder<Source, ?> sources(ArgumentBuilder<Source, ?> node, LootTarget target) {
        node.then(literal("loot").then(argument("lootTable", Ids.id())
                .executes(ctx -> target.drop(ctx, table(ctx.getSource(), Ids.id(ctx, "lootTable"), null, null, 0)))));
        node.then(literal("kill").then(argument("target", EntityArg.entity())
                .executes(ctx -> target.drop(ctx, kill(ctx.getSource(), EntityArg.getEntity(ctx, "target"))))));
        ArgumentBuilder<Source, ?> fish = argument("pos", Coords.blockPos());
        tools(fish, (ctx, tool) -> target.drop(ctx, fish(ctx, tool)));
        node.then(literal("fish").then(argument("lootTable", Ids.id()).then(fish)));
        ArgumentBuilder<Source, ?> mine = argument("pos", Coords.blockPos());
        tools(mine, (ctx, tool) -> target.drop(ctx, mine(ctx, tool)));
        node.then(literal("mine").then(mine));
        return node;
    }

    @FunctionalInterface
    private interface WithTool {
        int run(CommandContext<Source> ctx, ItemStack tool) throws CommandSyntaxException;
    }

    /** {@code [<tool>|mainhand|offhand]} after a position; nothing is an empty hand. */
    private static void tools(ArgumentBuilder<Source, ?> node, WithTool run) {
        node.executes(ctx -> run.run(ctx, ItemStack.EMPTY));
        node.then(argument("tool", Things.item()).executes(ctx -> run.run(ctx, Things.item(ctx, "tool").createOrEmpty(1))));
        node.then(literal("mainhand").executes(ctx -> run.run(ctx, hand(ctx.getSource(), EnumHand.MAIN_HAND))));
        node.then(literal("offhand").executes(ctx -> run.run(ctx, hand(ctx.getSource(), EnumHand.OFF_HAND))));
    }

    private static ItemStack hand(Source s, EnumHand hand) throws CommandSyntaxException {
        if (s.entity == null) {
            throw Errors.NOT_ENTITY.create();
        }
        if (!(s.entity instanceof EntityLivingBase)) {
            throw NO_HAND.create(s.entity.getName());
        }
        return ((EntityLivingBase) s.entity).getHeldItem(hand).copy();
    }

    private static List<ItemStack> table(Source s, ResourceLocation id, @Nullable Entity looted, @Nullable DamageSource damage, float luck)
            throws CommandSyntaxException {
        LootTable table = s.world.getLootTableManager().getLootTableFromLocation(id);
        if (table == LootTable.EMPTY_LOOT_TABLE && com.exiledradio.backportcore.loot.PackLootTables.find(id.toString()) == null) {
            throw Errors.UNKNOWN_LOOT_TABLE.create(id);
        }
        LootContext.Builder b = new LootContext.Builder(s.world).withLuck(luck);
        if (looted != null) {
            b.withLootedEntity(looted);
        }
        if (damage != null) {
            b.withDamageSource(damage);
        }
        if (s.entity instanceof EntityPlayer) {
            b.withPlayer((EntityPlayer) s.entity).withLuck(luck + ((EntityPlayer) s.entity).getLuck());
        }
        return table.generateLootForPools(s.world.rand, b.build());
    }

    private static List<ItemStack> kill(Source s, Entity e) throws CommandSyntaxException {
        if (!(e instanceof EntityLiving)) {
            throw NO_LOOT_TABLE.create(e.getName());
        }
        ResourceLocation id = lootTable((EntityLiving) e);
        if (id == null) {
            throw NO_LOOT_TABLE.create(e.getName());
        }
        DamageSource damage = s.entity instanceof EntityPlayer ? DamageSource.causePlayerDamage((EntityPlayer) s.entity)
                : s.entity instanceof EntityLivingBase ? DamageSource.causeMobDamage((EntityLivingBase) s.entity) : DamageSource.GENERIC;
        return table(s, id, e, damage, 0);
    }

    private static Method lootTableMethod;

    @Nullable
    private static ResourceLocation lootTable(EntityLiving e) {
        try {
            ResourceLocation set = net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(EntityLiving.class, e, "field_184659_bA");
            if (set != null) {
                return set;
            }
        } catch (RuntimeException ignored) {
            // no deathLootTable field by that name: ask the entity
        }
        try {
            if (lootTableMethod == null) {
                for (Method m : EntityLiving.class.getDeclaredMethods()) {
                    if ((m.getName().equals("getLootTable") || m.getName().equals("func_184647_J")) && m.getParameterCount() == 0) {
                        m.setAccessible(true);
                        lootTableMethod = m;
                    }
                }
            }
            return lootTableMethod == null ? null : (ResourceLocation) lootTableMethod.invoke(e);
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    private static List<ItemStack> fish(CommandContext<Source> ctx, ItemStack tool) throws CommandSyntaxException {
        Coords.loadedBlockPos(ctx, "pos");
        float luck = EnchantmentHelper.getEnchantmentLevel(Enchantments.LUCK_OF_THE_SEA, tool);
        return table(ctx.getSource(), Ids.id(ctx, "lootTable"), null, null, luck);
    }

    private static Method silkDrop;

    private static List<ItemStack> mine(CommandContext<Source> ctx, ItemStack tool) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos pos = Coords.loadedBlockPos(ctx, "pos");
        WorldServer w = s.world;
        IBlockState state = w.getBlockState(pos).getActualState(w, pos);
        Block block = state.getBlock();
        EntityPlayer player = s.entity instanceof EntityPlayer ? (EntityPlayer) s.entity : null;
        int fortune = EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, tool);
        boolean silk = EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0 && block.canSilkHarvest(w, pos, state, player);
        NonNullList<ItemStack> drops = NonNullList.create();
        if (silk) {
            ItemStack drop = silkDrop(block, state);
            if (!drop.isEmpty()) {
                drops.add(drop);
            }
        } else {
            block.getDrops(drops, w, pos, state, fortune);
        }
        List<ItemStack> list = new ArrayList<ItemStack>(drops);
        net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(list, w, pos, state, fortune, 1.0F, silk, player);
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack st : list) {
            if (!st.isEmpty()) {
                out.add(st);
            }
        }
        return out;
    }

    private static ItemStack silkDrop(Block block, IBlockState state) {
        try {
            if (silkDrop == null) {
                for (Method m : Block.class.getDeclaredMethods()) {
                    if ((m.getName().equals("getSilkTouchDrop") || m.getName().equals("func_180643_i")) && m.getParameterCount() == 1) {
                        m.setAccessible(true);
                        silkDrop = m;
                    }
                }
            }
            return (ItemStack) silkDrop.invoke(block, state);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return new ItemStack(block, 1, block.damageDropped(state));
        }
    }

    // ---- targets

    private static int dropped(Source s, List<ItemStack> items) {
        int total = 0;
        for (ItemStack st : items) {
            total += st.getCount();
        }
        s.success(items.size() == 1 ? msg("Dropped %s %s", items.get(0).getCount(), stackName(items.get(0))) : msg("Dropped %s items", total), false);
        return items.size();
    }

    private static int give(CommandContext<Source> ctx, Collection<EntityPlayerMP> players, List<ItemStack> items) {
        for (EntityPlayerMP p : players) {
            for (ItemStack st : items) {
                ItemStack copy = st.copy();
                if (!p.inventory.addItemStackToInventory(copy) || !copy.isEmpty()) {
                    EntityItem drop = p.dropItem(copy, false);
                    if (drop != null) {
                        drop.setNoPickupDelay();
                        drop.setOwner(p.getName());
                    }
                }
            }
            p.inventoryContainer.detectAndSendChanges();
        }
        return dropped(ctx.getSource(), items);
    }

    private static int insert(CommandContext<Source> ctx, List<ItemStack> items) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos pos = Coords.loadedBlockPos(ctx, "targetPos");
        IInventory inv = (IInventory) container(s, pos, NOT_CONTAINER);
        List<ItemStack> in = new ArrayList<ItemStack>();
        for (ItemStack st : items) {
            ItemStack left = st.copy();
            int before = left.getCount();
            for (int i = 0; i < inv.getSizeInventory() && !left.isEmpty(); i++) {
                if (!inv.isItemValidForSlot(i, left)) {
                    continue;
                }
                ItemStack there = inv.getStackInSlot(i);
                int max = Math.min(inv.getInventoryStackLimit(), left.getMaxStackSize());
                if (there.isEmpty()) {
                    ItemStack put = left.splitStack(Math.min(max, left.getCount()));
                    inv.setInventorySlotContents(i, put);
                } else if (ItemStack.areItemsEqual(there, left) && ItemStack.areItemStackTagsEqual(there, left) && there.getCount() < max) {
                    int move = Math.min(max - there.getCount(), left.getCount());
                    there.grow(move);
                    left.shrink(move);
                }
            }
            if (left.getCount() < before) {
                ItemStack done = st.copy();
                done.setCount(before - left.getCount());
                in.add(done);
            }
        }
        inv.markDirty();
        return dropped(s, in);
    }

    private static int spawn(CommandContext<Source> ctx, List<ItemStack> items) {
        Source s = ctx.getSource();
        Vec3d at = Coords.vec3(ctx, "targetPos");
        for (ItemStack st : items) {
            EntityItem e = new EntityItem(s.world, at.x, at.y, at.z, st.copy());
            e.setDefaultPickupDelay();
            s.world.spawnEntity(e);
        }
        return dropped(s, items);
    }

    private static List<Slots.Slot> slotsFrom(List<Slots.Slot> all, int first, int count) {
        if (first < 0 || first >= all.size()) {
            return Collections.emptyList();
        }
        return all.subList(first, count < 0 ? first + 1 : Math.min(all.size(), first + count));
    }

    /** The slot a range names and the ones after it, as today's {@code loot replace} fills them. */
    private static List<Slots.Slot> run(List<Slots.Slot> family, Slots.Range range, int count) {
        int first = range.index < 0 ? 0 : range.index;
        int n = count < 0 ? (range.index < 0 ? family.size() : 1) : count;
        return slotsFrom(family, first, n);
    }

    private static int fill(List<Slots.Slot> slots, List<ItemStack> items) {
        int set = 0;
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).set(i < items.size() ? items.get(i).copy() : ItemStack.EMPTY)) {
                set++;
            }
        }
        return set;
    }

    private static int replaceBlock(CommandContext<Source> ctx, List<ItemStack> items, int count) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos pos = Coords.loadedBlockPos(ctx, "targetPos");
        Slots.Range range = Slots.range(ctx, "slot");
        TileEntity te = container(s, pos, NOT_CONTAINER);
        List<Slots.Slot> family = Slots.of(te, whole(range));
        if (fill(run(family, range, count), items) == 0) {
            throw NO_TARGETS.create(range.text);
        }
        return dropped(s, items);
    }

    private static int replaceEntities(CommandContext<Source> ctx, List<ItemStack> items, int count) throws CommandSyntaxException {
        Source s = ctx.getSource();
        Slots.Range range = Slots.range(ctx, "slot");
        int changed = 0;
        for (Entity e : EntityArg.getEntities(ctx, "entities")) {
            List<Slots.Slot> family = Slots.of(e, whole(range));
            if (family.isEmpty()) {
                family = Slots.of(e, range);
            }
            if (fill(run(family, range, count), items) > 0) {
                changed++;
                if (e instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) e).inventoryContainer.detectAndSendChanges();
                }
            }
        }
        if (changed == 0) {
            throw NO_TARGETS.create(range.text);
        }
        return dropped(s, items);
    }

    /** The whole family a slot belongs to ({@code container.3} → {@code container.*}). */
    private static Slots.Range whole(Slots.Range r) {
        return Slots.family(r);
    }
}
