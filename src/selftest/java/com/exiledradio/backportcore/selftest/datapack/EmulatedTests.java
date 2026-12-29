package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.emulated.BlockModernLight;
import com.exiledradio.backportcore.emulated.EmulatedContent;
import com.exiledradio.backportcore.emulated.EntityDisplay;
import com.exiledradio.backportcore.emulated.EntityMarker;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.emulated.dialog.Dialogs;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * What Core emulates for data packs: the marker, the light block, the block, item and text displays, and dialogs. Group
 * {@code emulated} (also in {@code datapacks}).
 */
public final class EmulatedTests {

    private static final String PACK = "bcst_p8";

    private EmulatedTests() {
    }

    private static File pack() {
        return new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/" + PACK);
    }

    private static void write(File f, String text) {
        try {
            f.getParentFile().mkdirs();
            Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                delete(c);
            }
        }
        f.delete();
    }

    private static NBTTagCompound nbt(String snbt) {
        try {
            return JsonToNBT.getTagFromJson(snbt);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Entity make(World world, ResourceLocation id, String snbt, BlockPos at) {
        Entity e = EntityList.createEntityByIDFromName(id, world);
        if (e == null) {
            return null;
        }
        NBTTagCompound tag = e.writeToNBT(new NBTTagCompound());
        NBTTagCompound extra = nbt(snbt);
        for (String k : extra.getKeySet()) {
            tag.setTag(k, extra.getTag(k));
        }
        e.readFromNBT(tag);
        e.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return e;
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 1.0E-4F;
    }

    public static void schedule() {
        then(1, "emulated: marker, light, displays", world -> {
            check("emulated: content registered", EmulatedContent.entities() && EmulatedContent.light() != null && EmulatedContent.lightItem() != null, "");
            check("emulated: today's ids map to Core's", EmulatedContent.MARKER.toString().equals(ModernPalette.entity("minecraft:marker"))
                    && EmulatedContent.TEXT_DISPLAY.toString().equals(ModernPalette.entity("minecraft:text_display")), ModernPalette.entity("minecraft:marker"));

            BlockPos base = world.getSpawnPoint().up(40);

            // Marker: data survives a save; it never ticks.
            Entity marker = make(world, EmulatedContent.MARKER, "{data:{name:\"spot\",n:3}}", base);
            check("emulated: marker made", marker instanceof EntityMarker, marker);
            if (marker instanceof EntityMarker) {
                NBTTagCompound saved = marker.writeToNBT(new NBTTagCompound());
                saved.setString("id", EmulatedContent.MARKER.toString());
                Entity again = EntityList.createEntityFromNBT(saved, world);
                check("emulated: marker data survives a save", again instanceof EntityMarker
                        && "spot".equals(((EntityMarker) again).data().getString("name")) && ((EntityMarker) again).data().getInteger("n") == 3, saved);
                world.spawnEntity(marker);
                marker.onUpdate();
                check("emulated: marker does not tick, nor collide", marker.ticksExisted == 0 && !marker.canBeCollidedWith() && marker.width == 0.0F,
                        marker.ticksExisted);
                marker.setDead();
            }

            // Light: today's state, its level, light in the world.
            ModernPalette.Resolved r = ModernPalette.resolveUpToDate("minecraft:light", Collections.singletonMap("level", "7"));
            check("emulated: minecraft:light[level=7] maps", r.state != null && r.state.getBlock() == EmulatedContent.light()
                    && r.state.getValue(BlockModernLight.LEVEL) == 7, r.state);
            if (r.state != null) {
                BlockPos lp = base.up(4);
                world.setBlockState(lp, r.state, 3);
                world.checkLight(lp);
                com.exiledradio.backportcore.waterlog.Waterlogging.setWater(world, lp, true, 2);
                check("emulated: light block holds water",
                        com.exiledradio.backportcore.waterlog.Waterlogging.hasWaterSource(world, lp)
                                && world.getBlockState(lp).getBlock() == EmulatedContent.light(), world.getBlockState(lp));
                com.exiledradio.backportcore.waterlog.Waterlogging.setWater(world, lp, false, 2);
                check("emulated: light block gives level 7", world.getLightFor(EnumSkyBlock.BLOCK, lp) == 7, world.getLightFor(EnumSkyBlock.BLOCK, lp));
                check("emulated: light block is replaceable and not solid", world.getBlockState(lp).getBlock().isReplaceable(world, lp)
                        && world.getBlockState(lp).getCollisionBoundingBox(world, lp) == null, "");
                check("emulated: light block drops nothing", world.getBlockState(lp).getBlock().getDrops(world, lp, world.getBlockState(lp), 0).isEmpty(), "");
                world.setBlockToAir(lp);
            }

            // Matrices: decomposed, and today's row-major list.
            float[] m = EntityDisplay.matrix(nbt("{translation:[1f,2f,3f],left_rotation:[0f,0f,0f,1f],scale:[2f,2f,2f],right_rotation:{angle:0f,axis:[0f,1f,0f]}}"));
            check("emulated: decomposed transformation", near(m[0], 2) && near(m[5], 2) && near(m[10], 2) && near(m[12], 1) && near(m[13], 2) && near(m[14], 3)
                    && near(m[15], 1), java.util.Arrays.toString(m));
            float[] q = EntityDisplay.matrix(nbt("{translation:[0f,0f,0f],left_rotation:[0f,0.70710677f,0f,0.70710677f],scale:[1f,1f,1f],right_rotation:[0f,0f,0f,1f]}"));
            // 90 degrees about y: x goes to -z. (#FF0000 below is nearest dark_red, AA0000, not red, FF5555.)
            check("emulated: quaternion rotation", near(q[0], 0) && near(q[2], -1) && near(q[8], 1), java.util.Arrays.toString(q));
            float[] l = EntityDisplay.matrix(nbt("{t:[1f,0f,0f,5f,0f,1f,0f,6f,0f,0f,1f,7f,0f,0f,0f,1f]}").getTag("t"));
            check("emulated: row-major list becomes column-major", near(l[12], 5) && near(l[13], 6) && near(l[14], 7) && near(l[3], 0), java.util.Arrays.toString(l));

            // Block display.
            Entity block = make(world, EmulatedContent.BLOCK_DISPLAY, "{block_state:{Name:\"minecraft:oak_log\",Properties:{axis:\"x\"}},billboard:\"center\","
                    + "brightness:{block:15,sky:4},transformation:[1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f]}", base);
            check("emulated: block display made", block instanceof EntityDisplay.BlockDisplay, block);
            if (block instanceof EntityDisplay) {
                NBTTagCompound d = block.getDataManager().get(EntityDisplay.DRAW);
                IBlockState s = Block.getStateById(d.getInteger("state"));
                check("emulated: block display draws today's state", s.getBlock() == Blocks.LOG && s.getValue(net.minecraft.block.BlockLog.LOG_AXIS)
                        == net.minecraft.block.BlockLog.EnumAxis.X, s);
                check("emulated: billboard and light sent", "center".equals(d.getString("billboard")) && d.getInteger("light") == ((15 << 4) | (4 << 20)), d);
                NBTTagCompound saved = block.writeToNBT(new NBTTagCompound());
                check("emulated: display keeps today's keys", saved.getCompoundTag("block_state").getString("Name").equals("minecraft:oak_log")
                        && "center".equals(saved.getString("billboard")), saved);
                ((EntityDisplay) block).merge(nbt("{billboard:\"vertical\"}"));
                check("emulated: merge resends", "vertical".equals(block.getDataManager().get(EntityDisplay.DRAW).getString("billboard")), "");
            }

            // Item display.
            Entity item = make(world, EmulatedContent.ITEM_DISPLAY, "{item:{id:\"minecraft:diamond\",count:3},item_display:\"ground\"}", base);
            if (item instanceof EntityDisplay) {
                NBTTagCompound d = item.getDataManager().get(EntityDisplay.DRAW);
                ItemStack st = new ItemStack(d.getCompoundTag("item"));
                check("emulated: item display draws its stack", st.getItem() == Items.DIAMOND && st.getCount() == 3 && "ground".equals(d.getString("mode")), st);
            } else {
                check("emulated: item display made", false, item);
            }

            // Text display, and the text converter.
            Entity text = make(world, EmulatedContent.TEXT_DISPLAY, "{text:\"{\\\"text\\\":\\\"Hi\\\",\\\"color\\\":\\\"#FF0000\\\",\\\"bold\\\":true}\",line_width:80,"
                    + "background:0,see_through:1b,alignment:\"left\"}", base);
            if (text instanceof EntityDisplay) {
                NBTTagCompound d = text.getDataManager().get(EntityDisplay.DRAW);
                ITextComponent c = ITextComponent.Serializer.jsonToComponent(d.getString("text"));
                check("emulated: text display text", c != null && "Hi".equals(c.getUnformattedText()) && c.getStyle().getColor() == TextFormatting.DARK_RED
                        && c.getStyle().getBold(), d.getString("text"));
                check("emulated: text display settings", d.getInteger("width") == 80 && d.getInteger("background") == 0 && d.getBoolean("seeThrough")
                        && "left".equals(d.getString("alignment")), d);
            } else {
                check("emulated: text display made", false, text);
            }
            ITextComponent hover = Texts.parse("{\"text\":\"a\",\"extra\":[{\"text\":\"b\",\"click_event\":{\"action\":\"run_command\",\"command\":\"say hi\"},"
                    + "\"hover_event\":{\"action\":\"show_text\",\"value\":\"tip\"}}]}");
            ITextComponent b = hover.getSiblings().isEmpty() ? null : hover.getSiblings().get(0);
            check("emulated: modern click and hover events", b != null && b.getStyle().getClickEvent() != null
                    && "/say hi".equals(b.getStyle().getClickEvent().getValue()) && b.getStyle().getHoverEvent() != null, hover);
        });

        then(1, "emulated: dialogs", world -> {
            delete(pack());
            write(new File(pack(), "pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"selftest\"}}");
            write(new File(pack(), "data/bcst/dialog/hello.json"), "{\"type\":\"minecraft:notice\",\"title\":\"Hello\","
                    + "\"body\":{\"type\":\"minecraft:plain_message\",\"contents\":\"Welcome\"},"
                    + "\"action\":{\"label\":\"Go\",\"action\":{\"type\":\"run_command\",\"command\":\"say hi\"}}}");
            write(new File(pack(), "data/bcst/dialog/menu.json"), "{\"type\":\"minecraft:multi_action\",\"title\":\"Menu\","
                    + "\"inputs\":[{\"type\":\"minecraft:text\",\"key\":\"name\",\"label\":\"Name\"}],"
                    + "\"actions\":[{\"label\":\"Hello\",\"action\":{\"type\":\"show_dialog\",\"dialog\":\"bcst:hello\"}},"
                    + "{\"label\":\"Greet\",\"action\":{\"type\":\"dynamic/run_command\",\"template\":\"say $(name)\"}}],"
                    + "\"exit_action\":{\"label\":\"Back\"}}");
            write(new File(pack(), "data/bcst/dialog/list.json"), "{\"type\":\"minecraft:dialog_list\",\"title\":\"All\",\"dialogs\":\"#bcst:all\"}");
            write(new File(pack(), "data/bcst/tags/dialog/all.json"), "{\"values\":[\"bcst:hello\",\"bcst:menu\"]}");
            // Two dialogs that lead to each other, one through a list by its tag.
            write(new File(pack(), "data/bcst/dialog/there.json"), "{\"type\":\"minecraft:notice\",\"title\":\"There\","
                    + "\"action\":{\"label\":\"On\",\"action\":{\"type\":\"minecraft:show_dialog\",\"dialog\":\"bcst:back\"}}}");
            write(new File(pack(), "data/bcst/dialog/back.json"), "{\"type\":\"minecraft:dialog_list\",\"title\":\"Back\",\"dialogs\":\"#bcst:loop\"}");
            write(new File(pack(), "data/bcst/tags/dialog/loop.json"), "{\"values\":[\"bcst:there\"]}");
            com.exiledradio.backportcore.datapack.PackRepository.reload();

            check("emulated: dialog ids listed", Dialogs.ids().contains(new ResourceLocation("bcst", "hello")), Dialogs.ids());
            JsonObject menu = Dialogs.parse("bcst:menu");
            JsonObject inner = menu == null ? null : menu.getAsJsonArray("actions").get(0).getAsJsonObject().getAsJsonObject("action");
            check("emulated: a named dialog is put in place", inner != null && inner.get("dialog").isJsonObject()
                    && "Hello".equals(inner.getAsJsonObject("dialog").get("title").getAsString()), menu);
            JsonObject list = Dialogs.parse("bcst:list");
            check("emulated: dialog_list reads its tag", list != null && list.getAsJsonArray("dialogs").size() == 2, list);
            check("emulated: a dialog with all it names in place is sent without a table", menu != null && !menu.toString().contains("backportcore:named"), menu);
            JsonObject on = Dialogs.parse("bcst:there");
            int steps = 0;
            while (on != null && steps < 20) {
                boolean there = "There".equals(on.get("title").getAsString());
                JsonElement next = there ? on.getAsJsonObject("action").getAsJsonObject("action").get("dialog") : on.getAsJsonArray("dialogs").get(0);
                on = Dialogs.open(on, next);
                steps++;
            }
            check("emulated: dialogs that lead to each other do so for as long as they are asked", steps == 20 && on != null, steps + " steps, " + on);
            JsonObject inline = Dialogs.parse("{type:\"minecraft:confirmation\",title:\"Sure?\",yes:{label:\"Yes\"},no:{label:\"No\"}}");
            check("emulated: a dialog written out (SNBT-ish)", inline != null && "confirmation".equals(Dialogs.type(inline)), inline);
            check("emulated: an unknown dialog", Dialogs.parse("bcst:nope") == null, "");
            Map<String, String> values = new HashMap<String, String>();
            values.put("name", "Alex");
            check("emulated: template filled", "say Alex and ".equals(Dialogs.fill("say $(name) and $(missing)", values)), Dialogs.fill("say $(name) and $(missing)", values));
            List<ITextComponent> chat = Dialogs.asChat(Dialogs.parse("bcst:hello"));
            check("emulated: dialog as chat for clients without Core", chat.size() == 3 && "Welcome".equals(chat.get(1).getUnformattedText())
                    && chat.get(2).getSiblings().get(0).getStyle().getClickEvent() != null, chat);
            List<ITextComponent> beside = Dialogs.asChat(Dialogs.parse("{type:\"minecraft:notice\",title:\"T\",body:[{type:\"minecraft:item\","
                    + "item:{id:\"minecraft:compass\"},description:{contents:{text:\"Pick one\"}}},{type:\"minecraft:item\",item:{id:\"minecraft:stick\"}}]}"));
            check("emulated: the text beside an item in chat", beside.size() == 2 && "Pick one".equals(beside.get(1).getUnformattedText()), beside);
            AtomicReference<String> got = new AtomicReference<String>();
            // The host's own game shares the server's packs, but has a screen as any player with Core; a player without Core gets chat.
            for (boolean local : new boolean[] {true, false}) {
                List<net.minecraft.network.Packet<?>> sent = new java.util.ArrayList<net.minecraft.network.Packet<?>>();
                net.minecraft.network.NetworkManager line = new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND) {
                    private final io.netty.channel.Channel channel = new io.netty.channel.embedded.EmbeddedChannel(new io.netty.channel.ChannelInboundHandlerAdapter());

                    @Override
                    public io.netty.channel.Channel channel() {
                        return channel;
                    }

                    @Override
                    public boolean isLocalChannel() {
                        return local;
                    }

                    @Override
                    public void sendPacket(net.minecraft.network.Packet<?> packet) {
                        sent.add(packet);
                    }
                };
                net.minecraftforge.common.util.FakePlayer p = new net.minecraftforge.common.util.FakePlayer((net.minecraft.world.WorldServer) world,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), local ? "BcstHost" : "BcstPlain")) {
                    @Override
                    public void sendMessage(ITextComponent text) {
                        sent.add(new net.minecraft.network.play.server.SPacketChat(text));
                    }
                };
                p.connection = new net.minecraft.network.NetHandlerPlayServer(world.getMinecraftServer(), line, p);
                int screen = Dialogs.sentScreenForTests();
                int inChat = Dialogs.sentChatForTests();
                Dialogs.show(p, Dialogs.parse("bcst:hello"));
                check(local ? "emulated: the host of a local game gets the dialog's screen" : "emulated: a player without Core gets the dialog as chat",
                        Dialogs.sentScreenForTests() - screen == (local ? 1 : 0) && Dialogs.sentChatForTests() - inChat == (local ? 0 : 1) && sent.isEmpty() == local, sent.size());
            }
            Dialogs.onCustom((player, message) -> got.set(message.id + " " + message.payload));
            Dialogs.custom(null, new Dialogs.Custom("bcst:pressed", "{\"name\":\"Alex\"}"));
            check("emulated: custom action reaches listeners", "bcst:pressed {\"name\":\"Alex\"}".equals(got.get()), got.get());

            delete(pack());
            com.exiledradio.backportcore.datapack.PackRepository.reload();
        });
    }
}
