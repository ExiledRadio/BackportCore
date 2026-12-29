package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.boat.EntityWoodBoat;
import com.exiledradio.backportcore.emulated.EntityDisplay;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.mcfunction.entity.EntityInteraction;
import com.exiledradio.backportcore.supply.SuppliedBlocks;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketDestroyEntities;
import net.minecraft.network.play.server.SPacketEffect;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.network.play.server.SPacketParticles;
import net.minecraft.network.play.server.SPacketRespawn;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.network.play.server.SPacketSpawnObject;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.GameData;
import net.minecraftforge.registries.RegistryManager;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What players without Core are sent and send back ({@code join/}): every block and item Core or a pack adds has a
 * vanilla one near it that a player stands on or walks through alike, stacks come back whole, and packets read as a
 * vanilla client reads them. Group {@code join}; with {@code join,supplied} over every supplied block.
 */
public final class JoinViewTests {

    /** The self-test runner's own methods, which only its package sees. */
    public interface Report {
        boolean check(String name, boolean ok, Object detail);
    }

    private static Report report;

    private JoinViewTests() {
    }

    private static boolean check(String name, boolean ok, Object detail) {
        return report.check("join: " + name, ok, detail);
    }

    private static Map<String, String> mods(String... without) {
        Map<String, String> out = new HashMap<String, String>();
        for (Map.Entry<String, net.minecraftforge.fml.common.ModContainer> e : Loader.instance().getIndexedModList().entrySet()) {
            out.put(e.getKey(), e.getValue().getVersion());
        }
        for (String w : without) {
            out.remove(w);
        }
        return out;
    }

    public static void run(WorldServer world, Report to) throws Exception {
        report = to;
        ClientViews.clear();
        ClientView vanilla = ClientViews.of((Map<String, String>) null);
        ClientView forge = ClientViews.of(mods("backportcore", "backportcore_selftest"));
        Map<String, String> old = mods();
        old.put("backportcore", "1.8.1");
        ClientView before = ClientViews.of(old);
        Map<String, String> now = mods();
        now.put("backportcore", "1.9.0");
        check("a client with this Core is not translated", ClientViews.of(now) == null && ClientViews.of(mods()) == null, now.get("backportcore"));
        check("the others are", vanilla.kind == ClientView.Kind.VANILLA && forge.kind == ClientView.Kind.FORGE && before.kind == ClientView.Kind.OLD_CORE, ClientViews.keys());
        blocks(vanilla, forge);
        handshake(forge, before);
        items(vanilla, "vanilla");
        items(forge, "forge");
        texts(vanilla, forge);
        chunks(world, vanilla);
        packets(world, vanilla);
        entities(world, vanilla);
        refusals();
        sounds(vanilla);
    }

    // ---- tables

    private static void blocks(ClientView vanilla, ClientView forge) throws Exception {
        List<String> unknown = new ArrayList<String>();
        List<String> through = new ArrayList<String>();
        List<String> held = new ArrayList<String>();
        List<String> badItems = new ArrayList<String>();
        int hidden = 0;
        File list = new File("join-nearest.txt");
        try (PrintWriter w = new PrintWriter(list, "UTF-8")) {
            for (Block b : ForgeRegistries.BLOCKS) {
                int id = Block.getIdFromBlock(b);
                if (vanilla.block(id)) {
                    continue;
                }
                hidden++;
                StringBuilder line = new StringBuilder(b.getRegistryName().toString());
                for (int meta = 0; meta < 16; meta++) {
                    IBlockState real = Block.BLOCK_STATE_IDS.getByValue(id << 4 | meta);
                    if (real == null) {
                        continue;
                    }
                    IBlockState shown = vanilla.shown(real);
                    Block s = shown.getBlock();
                    if (RegistryManager.VANILLA.getRegistry(GameData.BLOCKS).getID(s.getRegistryName()) != Block.getIdFromBlock(s)) {
                        unknown.add(real + " as " + shown);
                    }
                    boolean solid = !NearestBlocks.walkable(real);
                    if (solid && NearestBlocks.walkable(shown)) {
                        through.add(real + " as " + shown);
                    }
                    if (!solid && !NearestBlocks.walkable(shown)) {
                        held.add(real + " as " + shown);
                    }
                    if (real.getBlock().getStateFromMeta(meta) == real) {
                        line.append(meta == 0 ? "\t" : " | ").append(shown);
                    }
                }
                w.println(line);
            }
            w.println();
            for (Item item : ForgeRegistries.ITEMS) {
                int id = Item.getIdFromItem(item);
                if (vanilla.item(id)) {
                    continue;
                }
                int[] near = vanilla.nearestItem(item, 0);
                ItemStack shown = new ItemStack(Item.getItemById(near[0]), 1, near[1]);
                w.println(item.getRegistryName() + "\t" + shown + "\t" + shown.getDisplayName());
                if (!vanilla.item(near[0]) || shown.isEmpty()) {
                    badItems.add(item.getRegistryName() + " as " + shown);
                }
            }
        }
        check("blocks vanilla lacks: each is shown as one it has", hidden > 0 && unknown.isEmpty(), hidden + " blocks, wrong " + unknown);
        check("no block to fall through", through.isEmpty(), through);
        check("no block in the way that is not there", held.isEmpty(), held);
        check("items vanilla lacks: each is shown as one it has", badItems.isEmpty(), badItems);
        int same = 0;
        for (Block b : RegistryManager.VANILLA.getRegistry(Block.class)) {
            int id = Block.getIdFromBlock(b);
            same += vanilla.block(id) && vanilla.state(id << 4) == id << 4 ? 1 : 0;
        }
        check("a recipe added later is one the client lacks", !vanilla.recipe(30000) && !forge.recipe(30000) && vanilla.recipe(1), "");
        check("vanilla's blocks stay", same == RegistryManager.VANILLA.getRegistry(Block.class).getKeys().size(), same);
        int hiddenInForge = 0;
        for (Block b : SuppliedBlocks.blocks().values()) {
            hiddenInForge += forge.block(Block.getIdFromBlock(b)) ? 0 : 1;
        }
        check("without Core: every supplied block is translated", hiddenInForge == SuppliedBlocks.blocks().size(), hiddenInForge);
    }

    private static void handshake(ClientView forge, ClientView before) {
        Map<ResourceLocation, ForgeRegistry.Snapshot> all = forge.handshake(RegistryManager.ACTIVE.takeSnapshot(false));
        List<String> left = new ArrayList<String>();
        int recipes = 0;
        for (Map.Entry<ResourceLocation, ForgeRegistry.Snapshot> e : all.entrySet()) {
            for (ResourceLocation id : e.getValue().ids.keySet()) {
                if (id.getNamespace().startsWith("backportcore") || id.getNamespace().startsWith("bcst_ench")) {
                    left.add(e.getKey() + " " + id);
                }
            }
        }
        check("without Core: Forge is told of nothing the client lacks", left.isEmpty(), left);
        ForgeRegistry.Snapshot blocks = all.get(GameData.BLOCKS);
        check("and of all of vanilla's", blocks.ids.size() >= 254 && blocks.ids.get(new ResourceLocation("stone")) == 1, blocks.ids.size() + " blocks");
        all = before.handshake(RegistryManager.ACTIVE.takeSnapshot(false));
        boolean supplied = SuppliedBlocks.blocks().isEmpty();
        for (ResourceLocation id : all.get(GameData.BLOCKS).ids.keySet()) {
            supplied |= "backportcore".equals(id.getNamespace());
        }
        boolean pack = false;
        for (ResourceLocation id : all.get(GameData.ENCHANTMENTS).ids.keySet()) {
            pack |= "bcst_ench".equals(id.getNamespace());
        }
        check("an older Core keeps the blocks it has, without pack enchantments", supplied && !pack, all.get(GameData.BLOCKS).ids.size());
    }

    // ---- stacks

    private static Enchantment packEnchantment() {
        for (Enchantment e : ForgeRegistries.ENCHANTMENTS) {
            if ("bcst_ench".equals(e.getRegistryName().getNamespace())) {
                return e;
            }
        }
        return null;
    }

    /** The stack as the client gets it, over the wire. */
    private static ItemStack sent(final ClientView view, final ItemStack stack) throws Exception {
        final PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        JoinHooks.with(view, () -> b.writeItemStack(stack));
        return b.readItemStack();
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.areItemStacksEqual(a, b);
    }

    private static void stack(ClientView view, String who, String what, ItemStack stack) throws Exception {
        NBTTagCompound untouched = stack.writeToNBT(new NBTTagCompound());
        ItemStack shown = sent(view, stack);
        check(who + ": " + what + ": the server's stack is as it was", untouched.equals(stack.writeToNBT(new NBTTagCompound())), untouched);
        check(who + ": " + what + ": the client knows what it gets", view.item(Item.getIdFromItem(shown.getItem())) && clean(view, shown), shown + " " + shown.getTagCompound());
        ItemStack back = JoinItems.in(shown);
        check(who + ": " + what + ": comes back whole", same(stack, back), back.writeToNBT(new NBTTagCompound()));
        ItemStack fewer = shown.copy();
        fewer.setCount(1);
        ItemStack one = stack.copy();
        one.setCount(1);
        check(who + ": " + what + ": and in another number", same(one, JoinItems.in(fewer)), JoinItems.in(fewer));
    }

    private static boolean clean(ClientView view, ItemStack shown) {
        for (String key : new String[] {"ench", "StoredEnchantments"}) {
            NBTTagList l = shown.hasTagCompound() ? shown.getTagCompound().getTagList(key, 10) : new NBTTagList();
            for (int i = 0; i < l.tagCount(); i++) {
                if (!view.enchantment(l.getCompoundTagAt(i).getShort("id"))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void items(ClientView view, String who) throws Exception {
        Enchantment zap = packEnchantment();
        if (!check(who + ": a pack enchantment is there", zap != null && !view.enchantment(Enchantment.getEnchantmentID(zap)), zap)) {
            return;
        }
        ItemStack plain = new ItemStack(Items.IRON_PICKAXE);
        plain.addEnchantment(Enchantments.EFFICIENCY, 3);
        check(who + ": a stack the client knows is sent as it is", JoinItems.out(view, plain) == plain, plain);

        ItemStack pick = new ItemStack(Items.IRON_PICKAXE, 1, 37);
        pick.addEnchantment(zap, 2);
        stack(view, who, "pack enchantment alone", pick);
        ItemStack shown = sent(view, pick);
        NBTTagList lore = shown.getSubCompound("display").getTagList("Lore", 8);
        check(who + ": it reads as a line", lore.tagCount() == 1 && lore.getStringTagAt(0).startsWith("§r") && lore.getStringTagAt(0).contains(zap.getTranslatedName(2)), lore);
        check(who + ": and glints", shown.isItemEnchanted() && shown.getItemDamage() == 37 && !shown.hasDisplayName(), shown.getTagCompound());

        pick.addEnchantment(Enchantments.EFFICIENCY, 4);
        NBTTagList own = new NBTTagList();
        own.appendTag(new NBTTagString("Its own line"));
        pick.getOrCreateSubCompound("display").setTag("Lore", own);
        pick.setStackDisplayName("Old Faithful");
        pick.getTagCompound().setInteger("RepairCost", 3);
        stack(view, who, "with vanilla's, a name and lore", pick);
        shown = sent(view, pick);
        check(who + ": vanilla's enchantment, the name and the lore stay", shown.getTagCompound().getTagList("ench", 10).tagCount() == 1
                && "Old Faithful".equals(shown.getDisplayName()) && shown.getSubCompound("display").getTagList("Lore", 8).tagCount() == 2, shown.getTagCompound());

        pick.getTagCompound().setInteger("HideFlags", 1);
        check(who + ": hidden enchantments stay hidden", sent(view, pick).getSubCompound("display").getTagList("Lore", 8).tagCount() == 1, pick.getTagCompound());

        // A data pack's own item: paper with a model only resource packs draw.
        ItemStack gem = com.exiledradio.backportcore.datapack.component.Components.apply(new ItemStack(Items.PAPER, 4), new com.google.gson.JsonParser().parse(
                "{\"item_model\":\"bcst:gem\",\"custom_model_data\":{\"floats\":[7]},\"item_name\":\"Gem\",\"lore\":[\"Shiny\"]}").getAsJsonObject(),
                com.exiledradio.backportcore.datapack.PackFormat.of(107));
        stack(view, who, "an item with a pack's model", gem);
        shown = sent(view, gem);
        check(who + ": it is paper with its name and lore", shown.getItem() == Items.PAPER && shown.getCount() == 4 && "Gem".equals(shown.getDisplayName())
                && "Shiny".equals(shown.getSubCompound("display").getTagList("Lore", 8).getStringTagAt(0)), shown.getTagCompound());
        String key = "commands.posteffect.list.empty";
        gem = com.exiledradio.backportcore.datapack.component.Components.apply(gem, new com.google.gson.JsonParser().parse("{\"lore\":[{\"translate\":\"" + key
                + "\",\"color\":\"green\"},{\"translate\":\"bcst.no.such.key\"},\"v1.2\"]}").getAsJsonObject(), com.exiledradio.backportcore.datapack.PackFormat.of(107));
        stack(view, who, "lore that is a translation key", gem);
        lore = sent(view, gem).getSubCompound("display").getTagList("Lore", 8);
        check(who + ": it reads as the server's words", lore.tagCount() == 3 && lore.getStringTagAt(0).equals("§a" + net.minecraft.util.text.translation.I18n.translateToLocal(key))
                && lore.getStringTagAt(0).contains(" ") && "bcst.no.such.key".equals(lore.getStringTagAt(1)) && "v1.2".equals(lore.getStringTagAt(2)), lore);

        ItemStack book = net.minecraft.item.ItemEnchantedBook.getEnchantedItemStack(new net.minecraft.enchantment.EnchantmentData(zap, 1));
        stack(view, who, "enchanted book", book);

        ItemStack again = JoinItems.out(view, pick);
        check(who + ": two alike still stack, and only alike", ItemStack.areItemStackTagsEqual(again, JoinItems.out(view, pick.copy()))
                && !ItemStack.areItemStackTagsEqual(again, JoinItems.out(view, book)), "");

        com.exiledradio.backportcore.smithing.ArmorTrims.Pattern pattern = com.exiledradio.backportcore.smithing.ArmorTrims.patterns().isEmpty() ? null
                : com.exiledradio.backportcore.smithing.ArmorTrims.patterns().iterator().next();
        if (pattern != null && !com.exiledradio.backportcore.smithing.ArmorTrims.materials().isEmpty()) {
            ItemStack trimmed = com.exiledradio.backportcore.smithing.ArmorTrims.apply(new ItemStack(Items.IRON_CHESTPLATE), pattern,
                    com.exiledradio.backportcore.smithing.ArmorTrims.materials().iterator().next());
            stack(view, who, "trimmed armor", trimmed);
            NBTTagList lines = sent(view, trimmed).getOrCreateSubCompound("display").getTagList("Lore", 8);
            check(who + ": its trim in the tooltip", lines.tagCount() == (view.kind == ClientView.Kind.OLD_CORE ? 0 : 3), lines);
        }
        String song = com.exiledradio.backportcore.datapack.registry.JukeboxSongs.REGISTRY.contains("minecraft:cat") ? "minecraft:cat" : null;
        if (song != null) {
            ItemStack disc = new ItemStack(Items.RECORD_13);
            disc.setTagCompound(JsonToNBT.getTagFromJson("{BCComponents:{\"minecraft:jukebox_playable\":\"" + song + "\"}}"));
            stack(view, who, "a disc with another song", disc);
        }
        for (Block b : SuppliedBlocks.blocks().values()) {
            Item item = Item.getItemFromBlock(b);
            if (item == Items.AIR) {
                continue;
            }
            ItemStack s = new ItemStack(item, 5);
            s.setTagInfo("BlockEntityTag", JsonToNBT.getTagFromJson("{Items:[{id:\"minecraft:diamond\",Count:3b,Slot:0b}]}"));
            ItemStack c = sent(view, s);
            if (!same(s, JoinItems.in(c)) || c.getCount() != 5 || !view.item(Item.getIdFromItem(c.getItem())) || !c.getDisplayName().contains(s.getDisplayName())
                    || c.getSubCompound("BlockEntityTag") != null) {
                check(who + ": " + item.getRegistryName() + " there and back", false, c + " " + c.getTagCompound());
            }
        }
        if (!SuppliedBlocks.blocks().isEmpty()) {
            Block b = SuppliedBlocks.blocks().values().iterator().next();
            ItemStack s = new ItemStack(Item.getItemFromBlock(b), 64);
            stack(view, who, "supplied block", s);
            ItemStack c = sent(view, s);
            check(who + ": an anvil's box: its own name is no new one", JoinItems.anvilName(c.getDisplayName(), s).isEmpty(), c.getDisplayName());
            check(who + ": a name typed after it keeps no codes", "My Block".equals(JoinItems.anvilName("§rMy Block", s))
                    && "Other".equals(JoinItems.anvilName("Other", s)), JoinItems.anvilName("§rMy Block", s));
            NBTTagList in = new NBTTagList();
            for (ItemStack each : new ItemStack[] {s, pick, new ItemStack(Items.DIAMOND, 3)}) {
                NBTTagCompound one = each.writeToNBT(new NBTTagCompound());
                one.setByte("Slot", (byte) (in.tagCount() * 2));
                in.appendTag(one);
            }
            ItemStack box = new ItemStack(net.minecraft.init.Blocks.PURPLE_SHULKER_BOX);
            box.getOrCreateSubCompound("BlockEntityTag").setTag("Items", in);
            stack(view, who, "a full shulker box", box);
            NBTTagList listed = sent(view, box).getSubCompound("BlockEntityTag").getTagList("Items", 10);
            ItemStack first = new ItemStack(listed.getCompoundTagAt(0));
            check(who + ": its tooltip lists what is in it", listed.tagCount() == 3 && !first.isEmpty() && view.item(Item.getIdFromItem(first.getItem()))
                    && first.getCount() == 64 && first.getDisplayName().contains(s.getDisplayName()) && listed.getCompoundTagAt(1).getByte("Slot") == 2
                    && new ItemStack(listed.getCompoundTagAt(2)).getItem() == Items.DIAMOND, listed);
            ItemStack forged = new ItemStack(Items.STICK);
            NBTTagCompound tag = new NBTTagCompound();
            NBTTagCompound none = new NBTTagCompound();
            none.setString("id", "nobody:nothing");
            tag.setTag(JoinItems.REAL, none);
            forged.setTagCompound(tag);
            check(who + ": an item that is not there comes back as nothing", JoinItems.in(forged).isEmpty(), "");
        }
        check(who + ": an empty hand", sent(view, ItemStack.EMPTY).isEmpty() && JoinItems.in(ItemStack.EMPTY).isEmpty(), "");
    }

    private static void texts(ClientView vanilla, ClientView forge) throws Exception {
        ITextComponent kept = new TextComponentTranslation("death.attack.arrow", new TextComponentString("A"), new TextComponentTranslation("entity.Zombie.name"));
        check("a text vanilla has words for is sent as it is", JoinText.out(vanilla, kept) == kept, kept);
        ITextComponent modern = new TextComponentTranslation("death.attack.arrow", new TextComponentString("A"), new TextComponentTranslation("item.minecraft.trident"));
        ITextComponent out = JoinText.out(vanilla, modern);
        check("today's names go out in words, the rest as keys", out instanceof TextComponentTranslation && out.getUnformattedText().contains("Trident")
                && !ITextComponent.Serializer.componentToJson(out).contains("item.minecraft.trident"), ITextComponent.Serializer.componentToJson(out));
        check("the server's own text is as it was", ITextComponent.Serializer.componentToJson(modern).contains("item.minecraft.trident"), "");
        ITextComponent shown = JoinText.out(forge, new TextComponentTranslation("commands.dialog.show.single", "Alex"));
        check("Core's words for a key without its name, to a game with Forge", "Displayed dialog to Alex".equals(shown.getUnformattedText())
                && !(shown instanceof TextComponentTranslation), ITextComponent.Serializer.componentToJson(shown));
        Enchantment zap = packEnchantment();
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        pick.addEnchantment(zap, 2);
        String json = ITextComponent.Serializer.componentToJson(JoinText.out(forge, pick.getTextComponent()));
        check("a stack in a chat line reads the same", json.contains("Lore") && !json.contains(JoinItems.REAL), json);
    }

    // ---- the world

    private static void chunks(WorldServer world, ClientView vanilla) throws Exception {
        List<Block> mine = new ArrayList<Block>(SuppliedBlocks.blocks().values());
        if (mine.isEmpty()) {
            mine.add(Block.getBlockFromName("backportcore:light"));
        }
        Chunk chunk = new Chunk(world, 3000, 3000);
        chunk.setTerrainPopulated(true);
        int n = 0;
        // One section with a handful of states, one with more than a palette holds.
        for (int i = 0; i < 4096; i++) {
            BlockPos pos = new BlockPos(i & 15, i >> 8, i >> 4 & 15);
            chunk.setBlockState(pos, i % 7 == 0 ? mine.get(i % Math.min(5, mine.size())).getDefaultState() : Blocks.STONE.getDefaultState());
            IBlockState any = Block.BLOCK_STATE_IDS.getByValue((i % 250 + 1) * 16 + i % 3);
            chunk.setBlockState(pos.up(16), i % 3 == 0 ? mine.get(i % mine.size()).getDefaultState() : any == null ? Blocks.STONE.getDefaultState() : any);
        }
        SPacketChunkData packet = new SPacketChunkData(chunk, 65535);
        PacketView view = new PacketView(vanilla);
        List<ByteBuf> out = view.rewrite(packet);
        for (int i = 0; i < 200; i++) {
            view.rewrite(packet);
        }
        long start = System.nanoTime();
        for (int i = 0; i < 100; i++) {
            view.rewrite(packet);
        }
        long took = (System.nanoTime() - start) / 100;
        check("a chunk is rewritten", !PacketView.same(out) && out.size() == 1, took / 1000 + " us each, once warm");
        PacketBuffer in = opened(out.get(0), packet);
        check("the same chunk", in.readInt() == 3000 && in.readInt() == 3000 && in.readBoolean(), "");
        int sections = in.readVarInt();
        PacketBuffer data = new PacketBuffer(Unpooled.wrappedBuffer(in.readByteArray()));
        List<String> wrong = new ArrayList<String>();
        int wide = 0;
        for (int s = 0; s < 16; s++) {
            if ((sections & 1 << s) == 0) {
                continue;
            }
            int bits = data.getByte(data.readerIndex());
            if (bits > 8) {
                wide = bits;
            }
            int[] got = read(data);
            data.skipBytes(4096);
            for (int i = 0; i < 4096; i++) {
                IBlockState real = chunk.getBlockStorageArray()[s].get(i & 15, i >> 8, i >> 4 & 15);
                IBlockState is = Block.BLOCK_STATE_IDS.getByValue(got[i]);
                if (is != vanilla.shown(real)) {
                    wrong.add(real + " came as " + is);
                }
            }
            n++;
        }
        check("each of its blocks is the nearest", n == 2 && wrong.isEmpty(), n + " sections, " + wrong.size() + " wrong " + (wrong.isEmpty() ? "" : wrong.get(0)));
        check("numbered as vanilla numbers them", wide == 13, wide + " bits");
        check("its biomes follow, and no more", data.readableBytes() == 256, data.readableBytes());
        check("a chunk of another layout is left alone", ChunkSections.rewrite(vanilla, new byte[] {1, 2, 3, 4}, 1, true, new PacketBuffer(Unpooled.buffer())) == null, "");
    }

    /** A section's 4096 state numbers, read as the client does. */
    private static int[] read(PacketBuffer in) {
        int bits = in.readUnsignedByte();
        int[] palette = new int[in.readVarInt()];
        for (int i = 0; i < palette.length; i++) {
            palette[i] = in.readVarInt();
        }
        long[] longs = new long[in.readVarInt()];
        for (int i = 0; i < longs.length; i++) {
            longs[i] = in.readLong();
        }
        net.minecraft.util.BitArray array = new net.minecraft.util.BitArray(bits, 4096);
        System.arraycopy(longs, 0, array.getBackingLongArray(), 0, longs.length);
        int[] out = new int[4096];
        for (int i = 0; i < 4096; i++) {
            out[i] = palette.length == 0 ? array.getAt(i) : palette[array.getAt(i)];
        }
        return out;
    }

    private static PacketBuffer opened(ByteBuf b, Packet<?> kind) throws Exception {
        PacketBuffer in = new PacketBuffer(b);
        int id = in.readVarInt();
        if (id != EnumConnectionState.PLAY.getPacketId(EnumPacketDirection.CLIENTBOUND, kind)) {
            throw new IllegalStateException("packet " + id);
        }
        return in;
    }

    private static void packets(WorldServer world, ClientView vanilla) throws Exception {
        PacketView view = new PacketView(vanilla);
        Block b = SuppliedBlocks.blocks().isEmpty() ? Block.getBlockFromName("backportcore:light") : SuppliedBlocks.blocks().values().iterator().next();
        IBlockState real = b.getDefaultState();
        IBlockState shown = vanilla.shown(real);
        BlockPos pos = new BlockPos(8, 200, 8);
        world.setBlockState(pos, real, 2);
        SPacketBlockChange change = new SPacketBlockChange(world, pos);
        PacketBuffer in = opened(view.rewrite(change).get(0), change);
        check("a block change", in.readBlockPos().equals(pos) && Block.BLOCK_STATE_IDS.getByValue(in.readVarInt()) == shown && !in.isReadable(), shown);
        SPacketMultiBlockChange many = new SPacketMultiBlockChange(2, new short[] {(short) (8 << 12 | 8 << 8 | 200), (short) (8 << 12 | 8 << 8 | 201)}, world.getChunk(pos));
        in = opened(view.rewrite(many).get(0), many);
        in.readLong();
        check("many", in.readVarInt() == 2 && in.readShort() != 0 && Block.BLOCK_STATE_IDS.getByValue(in.readVarInt()) == shown && in.readShort() != 0
                && in.readVarInt() == 0 && !in.isReadable(), "");
        world.setBlockToAir(pos);
        SPacketEffect broken = new SPacketEffect(2001, pos, Block.getStateId(real), false);
        in = opened(view.rewrite(broken).get(0), broken);
        in.readInt();
        in.readLong();
        check("a block breaking", Block.getStateById(in.readInt()) == shown, "");
        SPacketParticles dust = new SPacketParticles(EnumParticleTypes.BLOCK_DUST, false, 1, 2, 3, 0, 0, 0, 0, 1, Block.getStateId(real));
        in = opened(view.rewrite(dust).get(0), dust);
        in.skipBytes(4 + 1 + 28 + 4);
        check("its dust", Block.getStateById(in.readVarInt()) == shown && !in.isReadable(), "");
        SPacketSpawnObject falling = new SPacketSpawnObject(new net.minecraft.entity.item.EntityFallingBlock(world, 1, 2, 3, real), 70, Block.getStateId(real));
        in = opened(view.rewrite(falling).get(0), falling);
        in.readVarInt();
        in.skipBytes(16 + 1 + 24 + 2);
        check("it falling", Block.getStateById(in.readInt()) == shown, "");
        view.rewrite(new SPacketRespawn(0, EnumDifficulty.EASY, WorldType.DEFAULT, GameType.SURVIVAL));
        check("a respawn in the same world is one", view.rewrite(new SPacketRespawn(0, EnumDifficulty.EASY, WorldType.DEFAULT, GameType.SURVIVAL)).size() == 1, "");
        check("into a dimension vanilla has no number for, it leaves the old world first",
                view.rewrite(new SPacketRespawn(77, EnumDifficulty.EASY, WorldType.DEFAULT, GameType.SURVIVAL)).size() == 2, "");
    }

    private static void sounds(ClientView vanilla) throws Exception {
        PacketView view = new PacketView(vanilla);
        int near = 0;
        int none = 0;
        for (SoundEvent s : ForgeRegistries.SOUND_EVENTS) {
            if (!"backportcore".equals(s.getRegistryName().getNamespace())) {
                continue;
            }
            SPacketSoundEffect p = new SPacketSoundEffect(s, SoundCategory.BLOCKS, 1, 2, 3, 1, 1);
            List<ByteBuf> out = view.rewrite(p);
            if (out.isEmpty()) {
                none++;
            } else {
                int id = opened(out.get(0), p).readVarInt();
                SoundEvent to = SoundEvent.REGISTRY.getObjectById(id);
                near += to != null && "minecraft".equals(to.getRegistryName().getNamespace()) ? 1 : 0;
            }
        }
        check("Core's sounds are vanilla's nearest", near > none, near + " near, " + none + " left out");
    }

    private static PacketBuffer message(Entity e) throws Exception {
        net.minecraftforge.fml.common.registry.EntityRegistry.EntityRegistration er = net.minecraftforge.fml.common.registry.EntityRegistry.instance()
                .lookupModSpawn(e.getClass(), false);
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        b.writeByte(2);
        b.writeInt(e.getEntityId());
        net.minecraftforge.fml.common.network.ByteBufUtils.writeUTF8String(b, er.getContainer().getModId());
        b.writeInt(er.getModEntityId());
        UUID u = e.getUniqueID();
        b.writeLong(u.getMostSignificantBits());
        b.writeLong(u.getLeastSignificantBits());
        b.writeDouble(e.posX);
        b.writeDouble(e.posY);
        b.writeDouble(e.posZ);
        b.writeByte(0);
        b.writeByte(0);
        b.writeByte(0);
        e.getDataManager().writeEntries(b);
        b.writeInt(0);
        return b;
    }

    private static List<ByteBuf> spawned(PacketView view, Entity e) throws Exception {
        return view.rewrite(new net.minecraft.network.play.server.SPacketCustomPayload("FML", message(e)));
    }

    private static int object(ByteBuf b) throws Exception {
        PacketBuffer in = opened(b.duplicate(), new SPacketSpawnObject());
        in.readVarInt();
        in.skipBytes(16);
        return in.readByte();
    }

    private static void entities(WorldServer world, ClientView vanilla) throws Exception {
        PacketView view = new PacketView(vanilla);
        net.minecraft.entity.ai.attributes.AttributeMap map = new net.minecraft.entity.ai.attributes.AttributeMap();
        map.registerAttribute(net.minecraft.entity.player.EntityPlayer.REACH_DISTANCE);
        map.registerAttribute(net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH).setBaseValue(30);
        net.minecraft.network.play.server.SPacketEntityProperties sent = new net.minecraft.network.play.server.SPacketEntityProperties(7, map.getAllAttributes());
        PacketBuffer attributes = opened(view.rewrite(sent).get(0), sent);
        check("attributes vanilla throws at are left out", attributes.readVarInt() == 7 && attributes.readInt() == 1
                && "generic.maxHealth".equals(attributes.readString(64)) && attributes.readDouble() == 30 && attributes.readVarInt() == 0 && !attributes.isReadable(), "");
        EntityWoodBoat boat = new EntityWoodBoat(world, 1, 70, 1, com.exiledradio.backportcore.boat.BoatWood.get("minecraft:birch"));
        List<ByteBuf> out = spawned(view, boat);
        check("a boat is a boat", out.size() == 2 && object(out.get(0)) == 1, out.size());
        PacketBuffer in = opened(out.get(1), new net.minecraft.network.play.server.SPacketEntityMetadata());
        in.readVarInt();
        Metadata m = Metadata.read(in);
        check("of its wood, with no data a boat lacks", Integer.valueOf(2).equals(m.entries.get(9).value) && Collections.max(m.entries.keySet()) <= 11, m.entries.keySet());

        EntityDisplay block = (EntityDisplay) create(world, "block_display", "{block_state:{Name:\"minecraft:stone\"}}");
        out = spawned(view, block);
        check("a block display is the block", out.size() == 2 && object(out.get(0)) == 70, out.size());
        EntityDisplay item = (EntityDisplay) create(world, "item_display", "{item:{id:\"minecraft:diamond\",count:1}}");
        out = spawned(view, item);
        check("an item display is a stand that wears it", out.size() == 3 && object(out.get(0)) == 78, out.size());
        NBTTagCompound lines = new NBTTagCompound();
        lines.setString("text", "\"one\\ntwo\"");
        EntityDisplay text = (EntityDisplay) create(world, "text_display", lines.toString());
        out = spawned(view, text);
        check("a text display is a name a line", out.size() == 4 && object(out.get(0)) == 78 && object(out.get(2)) == 78, out.size() + " " + text.modernNbt());
        in = opened(view.rewrite(new SPacketDestroyEntities(text.getEntityId())).get(0), new SPacketDestroyEntities());
        check("and goes with every line", in.readVarInt() == 2, "");

        EntityInteraction click = (EntityInteraction) create(world, "interaction", "{width:2f,height:1f}");
        out = spawned(view, click);
        check("an interaction is as wide", out.size() == 8 && object(out.get(0)) == 70, out.size());
        in = opened(out.get(2).duplicate(), new SPacketSpawnObject());
        int part = in.readVarInt();
        check("each part of it is it", part < 0 && view.stands.real(part) == click.getEntityId() && view.stands.real(5) == 5, part);
        out = view.rewrite(new net.minecraft.network.play.server.SPacketEntityTeleport(click));
        check("it moves whole", out.size() == 4, out.size());
    }

    private static Entity create(WorldServer world, String name, String nbt) throws Exception {
        Entity e = net.minecraft.entity.EntityList.createEntityByIDFromName(new ResourceLocation("backportcore", name), world);
        NBTTagCompound tag = new NBTTagCompound();
        e.setPosition(4.5, 100, 4.5);
        e.writeToNBT(tag);
        tag.merge(JsonToNBT.getTagFromJson(nbt));
        e.readFromNBT(tag);
        return e;
    }

    private static void refusals() {
        Map<String, String> none = new LinkedHashMap<String, String>();
        String text = Refusals.sample(none, "backportcore");
        check("a refusal names the mod and version", text.contains("Backport Core ") && text.startsWith("this mod:"), text);
        String vanilla = Refusals.vanilla("x");
        boolean accepted = net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.isVanillaAccepted(Side.CLIENT);
        check("Forge's text stays when no mod needs the client, else it lists them", accepted ? "x".equals(vanilla)
                : vanilla.startsWith("This server needs mods") && vanilla.contains("Install Forge"), vanilla);
        check("nor one with Forge", Refusals.modded(null, none, Side.CLIENT) == null, "");
    }

    /** For the log: what is in the game. */
    public static String content() {
        return SuppliedBlocks.blocks().size() + " supplied blocks, " + ModernEnchantments.writeNumbers().getKeySet().size() + " pack enchantments";
    }
}
