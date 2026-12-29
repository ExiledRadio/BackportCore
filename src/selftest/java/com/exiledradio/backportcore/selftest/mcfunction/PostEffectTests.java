package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Functions;
import com.exiledradio.backportcore.mcfunction.PostEffects;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.selftest.command.CommandTests;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import net.minecraft.command.ICommand;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 26.3's {@code /posteffect} ({@code mcfunction/cmd/PostEffectCommands}, {@code mcfunction/PostEffects}), with a
 * cut-down Enchantments Encore: its eight vision functions are {@code execute as @a if items entity @s armor.head
 * ...[enchantments~...] run \} then {@code posteffect add @s <id>} on the next line, and the {@code unless} and
 * {@code remove} pair. Checks they load, that all eight ids parse and run, that the state is kept and sent (the packet's
 * list, read on the server), that remove and clear take it away, that it survives a relog and a death, and today's
 * feedback and errors. Group {@code posteffect} (also run with {@code datapacks} and {@code functions}).
 */
public final class PostEffectTests {

    static final String NS = "bcst_pfx";
    static final String[] IDS = {"minecraft:invert", "minecraft:creeper", "minecraft:spider", "enchantencore:nightvision", "enchantencore:blur",
            "enchantencore:achromatopsia", "enchantencore:mirror_h", "enchantencore:void_warp"};
    static final String HELMET = "#minecraft:head_armor[minecraft:enchantments~[{enchantments:\"minecraft:respiration\",level:1}]]";

    private PostEffectTests() {
    }

    static MinecraftServer server() {
        return FunctionTests.server();
    }

    static File pack() {
        return new File(PackRepository.globalFolder(), NS);
    }

    static void write(String path, String text) throws IOException {
        File f = new File(pack(), path);
        File dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("could not make " + dir);
        }
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    static void fn(String name, String... lines) throws IOException {
        write("data/" + NS + "/function/" + name + ".mcfunction", String.join("\n", lines) + "\n");
    }

    static boolean parsed(String id) {
        Functions f = Functions.get();
        return f != null && f.function(Functions.id(id)) != null;
    }

    static List<String> failedHere() {
        Functions f = Functions.get();
        List<String> out = new ArrayList<String>();
        if (f == null) {
            out.add("no functions");
            return out;
        }
        for (Map.Entry<ResourceLocation, String> e : f.failed.entrySet()) {
            if (NS.equals(e.getKey().getNamespace())) {
                out.add(e.getKey() + ": " + e.getValue());
            }
        }
        return out;
    }

    static int runAs(EntityPlayerMP p, String line) {
        Engine e = Engine.get();
        return e == null ? Integer.MIN_VALUE : e.run(Source.entity(p, 2), line);
    }

    /** The error's own text (no "at position" context), or "ok N" when it ran. */
    static String error(Source s, String line) {
        Engine e = Engine.get();
        if (e == null) {
            return "no engine";
        }
        try {
            return "ok " + e.runOrThrow(s, line);
        } catch (CommandSyntaxException ex) {
            return ex.getRawMessage().getString();
        }
    }

    /** A file in the jar (client assets included), or null. */
    static String resource(String path) {
        try (java.io.InputStream in = PostEffects.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    static List<String> state(EntityPlayerMP p) {
        List<String> out = new ArrayList<String>();
        for (ResourceLocation id : PostEffects.get(p)) {
            out.add(id.toString());
        }
        return out;
    }

    /** The end of the player's tick: a changed list is sent then. */
    static void endTick(EntityPlayerMP p) {
        new PostEffects.Events().tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
    }

    static ITextComponent line(CommandTests.Recorder r, String key) {
        for (ITextComponent c : r.lines) {
            if (c instanceof TextComponentTranslation && key.equals(((TextComponentTranslation) c).getKey())) {
                return c;
            }
        }
        return null;
    }

    static String args(ITextComponent c) {
        if (!(c instanceof TextComponentTranslation)) {
            return String.valueOf(c);
        }
        List<String> out = new ArrayList<String>();
        for (Object o : ((TextComponentTranslation) c).getFormatArgs()) {
            out.add(o instanceof ITextComponent ? ((ITextComponent) o).getUnformattedText() : String.valueOf(o));
        }
        return out.toString();
    }

    static int run(CommandTests.Recorder r, String line) {
        r.keys.clear();
        r.lines.clear();
        Engine e = Engine.get();
        return e == null ? Integer.MIN_VALUE : e.run(Source.of(r), line);
    }

    public static void schedule() {
        then(1, "posteffect: setup", world -> {
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":129,\"description\":\"posteffect self-test\"}}");
            // Enchantments Encore's night_vision.mcfunction without its 9t reschedule, the enchantment swapped for one 1.12.2 has (trailing spaces kept).
            fn("night_vision",
                    "execute as @a if items entity @s armor.head " + HELMET + " run \\",
                    "    posteffect add @s enchantencore:nightvision",
                    "",
                    "execute as @a unless items entity @s armor.head " + HELMET + " run \\",
                    "    posteffect remove @s enchantencore:nightvision  ");
            List<String> add = new ArrayList<String>();
            List<String> remove = new ArrayList<String>();
            for (String id : IDS) {
                add.add("execute as @a if items entity @s armor.head " + HELMET + " run \\");
                add.add("    posteffect add @s " + id);
                remove.add("execute as @a unless items entity @s armor.head " + HELMET + " run \\");
                remove.add("    posteffect remove @s " + id + "  ");
            }
            fn("all_add", add.toArray(new String[0]));
            fn("all_remove", remove.toArray(new String[0]));
            fn("forms", "posteffect add @s invert", "posteffect remove @s invert", "posteffect clear @s", "posteffect list @s");
            FunctionTests.reload();
        });
        then(3, "posteffect: functions load", world -> {
            List<String> failed = failedHere();
            check("pfx: Encore-style functions load (0 failed)", failed.isEmpty() && parsed(NS + ":night_vision") && parsed(NS + ":all_add")
                    && parsed(NS + ":all_remove") && parsed(NS + ":forms"), failed);
        });
        then(1, "posteffect: run", world -> {
            MinecraftServer server = server();
            WorldServer ws = (WorldServer) world;
            EntityPlayerMP a = PoseTests.player(ws, "Pfx");
            EntityPlayerMP b = PoseTests.player(ws, "Pfx2");
            List<EntityPlayerMP> added = Arrays.asList(a, b);
            for (EntityPlayerMP p : added) {
                p.setPosition(world.getSpawnPoint().getX() + 0.5, 230, world.getSpawnPoint().getZ() + 0.5);
                server.getPlayerList().getPlayers().add(p);
                ws.playerEntities.add(p);
            }
            try {
                runPlayers(server, ws, a, b);
            } finally {
                for (EntityPlayerMP p : added) {
                    server.getPlayerList().getPlayers().remove(p);
                    ws.playerEntities.remove(p);
                }
            }
        });
        then(1, "posteffect: shader files", world -> {
            List<String> sources = com.exiledradio.backportcore.client.posteffect.SelftestShaderSources.run();
            check("posteffect: today's shaders of every version translate", sources.isEmpty(), sources);
            for (String[] shaders : PostEffects.SHADERS.values()) {
                for (String shader : shaders) {
                    ResourceLocation rl = new ResourceLocation(shader);
                    if (!"backportcore".equals(rl.getNamespace())) {
                        // 1.12.2's own shaders come from the asset index, not a jar on this classpath.
                        continue;
                    }
                    String post = "/assets/" + rl.getNamespace() + "/" + rl.getPath();
                    String text = resource(post);
                    check("pfx: " + shader + " is in the jar", text != null, post);
                    if (text == null) {
                        continue;
                    }
                    com.google.gson.JsonObject json = new com.google.gson.JsonParser().parse(text).getAsJsonObject();
                    for (com.google.gson.JsonElement pass : json.getAsJsonArray("passes")) {
                        String name = pass.getAsJsonObject().get("name").getAsString();
                        if (!name.startsWith("backportcore_")) {
                            continue;
                        }
                        String program = resource("/assets/minecraft/shaders/program/" + name + ".json");
                        boolean ok = program != null;
                        if (ok) {
                            com.google.gson.JsonObject pj = new com.google.gson.JsonParser().parse(program).getAsJsonObject();
                            ok = resource("/assets/minecraft/shaders/program/" + pj.get("vertex").getAsString() + ".vsh") != null
                                    && resource("/assets/minecraft/shaders/program/" + pj.get("fragment").getAsString() + ".fsh") != null;
                            java.util.Set<String> declared = new java.util.HashSet<String>();
                            for (com.google.gson.JsonElement u : pj.getAsJsonArray("uniforms")) {
                                declared.add(u.getAsJsonObject().get("name").getAsString());
                            }
                            if (pass.getAsJsonObject().has("uniforms")) {
                                for (com.google.gson.JsonElement u : pass.getAsJsonObject().getAsJsonArray("uniforms")) {
                                    ok &= declared.contains(u.getAsJsonObject().get("name").getAsString());
                                }
                            }
                        }
                        check("pfx: " + shader + " pass " + name + ": program, shaders and uniforms exist", ok, "");
                    }
                }
            }
            String nv = resource("/assets/backportcore/shaders/post/nightvision.json");
            check("pfx: night vision does not use color_convolve (its Saturation 1.8 made it solid green)",
                    nv != null && !nv.contains("color_convolve") && nv.contains("backportcore_nightvision"), "");
        });
        then(1, "posteffect: cleanup", world -> {
            FunctionTests.deleteTree(pack());
            FunctionTests.reload();
            check("pfx: pack gone after reload", !parsed(NS + ":night_vision"), "");
        });
    }

    static void runPlayers(MinecraftServer server, WorldServer world, EntityPlayerMP a, EntityPlayerMP b) {
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        helmet.addEnchantment(Enchantment.getEnchantmentByLocation("respiration"), 1);
        a.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet);
        b.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        Engine e = Engine.get();
        Source loop = Source.gameLoop(server);

        // Encore's night_vision: a has the helmet, b does not.
        int r = e.run(loop, "function " + NS + ":night_vision");
        check("pfx: night_vision adds to the wearer only", state(a).equals(Collections.singletonList("enchantencore:nightvision"))
                && state(b).isEmpty(), state(a) + " / " + state(b) + ", r " + r);
        check("pfx: the change waits for the end of the player's tick", PostEffects.dirty(a) && !PostEffects.dirty(b), "");
        endTick(a);
        endTick(b);
        check("pfx: end of tick sends the list", Collections.singletonList("enchantencore:nightvision").equals(PostEffects.lastSent(a))
                && !PostEffects.dirty(a) && PostEffects.lastSent(b) == null, PostEffects.lastSent(a) + " / " + PostEffects.lastSent(b));
        e.run(loop, "function " + NS + ":night_vision");
        check("pfx: running it again changes nothing", state(a).equals(Collections.singletonList("enchantencore:nightvision")) && !PostEffects.dirty(a), state(a));
        a.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        e.run(loop, "function " + NS + ":night_vision");
        endTick(a);
        check("pfx: taking the helmet off removes it and sends an empty list", state(a).isEmpty() && PostEffects.lastSent(a) != null
                && PostEffects.lastSent(a).isEmpty(), state(a) + " / " + PostEffects.lastSent(a));

        // The client run's steps: the helmet replaced by air through the engine, then Encore's function.
        a.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet.copy());
        Source as = Source.entity(a, 2);
        check("pfx: if items armor.head #head_armor[enchantments~[...]] is true for the enchanted helmet",
                e.run(as, "execute if items entity @s armor.head " + HELMET) == 1, a.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
        e.run(loop, "function " + NS + ":night_vision");
        endTick(a);
        check("pfx: helmet on: night vision on", state(a).equals(Collections.singletonList("enchantencore:nightvision")), state(a));
        // The client run: a helmet with one enchantment matched all of Encore's other vision checks (key~value tested presence only)
        check("pfx: if items [enchantments~[{enchantments:<another id>}]] is false for a helmet with a different enchantment",
                e.run(as, "execute if items entity @s armor.head #minecraft:head_armor[minecraft:enchantments~[{enchantments:\"minecraft:aqua_affinity\",level:1}]]") == 0
                        && e.run(as, "execute if items entity @s armor.head *[enchantments~[{enchantments:\"minecraft:respiration\",levels:{min:2}}]]") == 0
                        && e.run(as, "execute if items entity @s armor.head *[enchantments~[{enchantments:[\"minecraft:thorns\",\"minecraft:respiration\"]}]]") == 1
                        && e.run(as, "execute if items entity @s armor.head *[!enchantments~[{enchantments:\"minecraft:thorns\"}]]") == 1
                        && e.run(as, "execute if items entity @s armor.head *[damage~{damage:{max:0}}]") == 1, "");
        r = e.run(as, "item replace entity @s armor.head with minecraft:air");
        check("pfx: item replace armor.head with minecraft:air empties it", r == 1 && a.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty(),
                r + " " + a.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
        check("pfx: if items armor.head #head_armor[enchantments~[...]] is false for an empty head",
                e.run(as, "execute if items entity @s armor.head " + HELMET) == 0 && e.run(as, "execute unless items entity @s armor.head " + HELMET) == 1, "");
        check("pfx: if items armor.head * is false for an empty head", e.run(as, "execute if items entity @s armor.head *") == 0, "");
        e.run(loop, "function " + NS + ":night_vision");
        endTick(a);
        check("pfx: helmet off: night vision removed and an empty list sent", state(a).isEmpty() && PostEffects.lastSent(a).isEmpty(), state(a));
        a.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        check("pfx: if items is false for a helmet without the enchantment", e.run(as, "execute if items entity @s armor.head " + HELMET) == 0, "");
        check("pfx: item replace ... with minecraft:air 5 empties it too", e.run(as, "item replace entity @s armor.head with minecraft:air 5") == 1
                && a.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty(), a.getItemStackFromSlot(EntityEquipmentSlot.HEAD));

        // All eight of Encore's ids, in order of adding.
        a.setItemStackToSlot(EntityEquipmentSlot.HEAD, helmet);
        e.run(loop, "function " + NS + ":all_add");
        endTick(a);
        check("pfx: all eight ids add, in order", state(a).equals(Arrays.asList(IDS)) && Arrays.asList(IDS).equals(PostEffects.lastSent(a)), state(a));
        for (String id : IDS) {
            check("pfx: posteffect add parses " + id, error(Source.entity(a, 2), "posteffect add @s " + id)
                    .equals("Player already has the specified post effect"), "");
        }
        a.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        e.run(loop, "function " + NS + ":all_remove");
        endTick(a);
        check("pfx: all eight remove", state(a).isEmpty() && PostEffects.lastSent(a).isEmpty(), state(a));

        // Feedback and results, as 26.3's CommandResponseTracker.
        CommandTests.Recorder rec = new CommandTests.Recorder(server, 4, null);
        r = run(rec, "posteffect add " + a.getName() + " enchantencore:blur");
        ITextComponent single = line(rec, "commands.posteffect.add.success.single");
        check("pfx: add one player: 1, 'Added post effect %s to %s'", r == 1 && single != null
                && args(single).equals("[enchantencore:blur, " + a.getName() + "]"), r + " " + rec.keys + " " + args(single));
        r = run(rec, "posteffect add @a enchantencore:blur");
        single = line(rec, "commands.posteffect.add.success.single");
        check("pfx: add to two where one has it: counts the one changed (single message, b)", r == 1 && single != null
                && args(single).equals("[enchantencore:blur, " + b.getName() + "]"), r + " " + rec.keys + " " + args(single));
        r = run(rec, "posteffect add @a minecraft:invert");
        ITextComponent multiple = line(rec, "commands.posteffect.add.success.multiple");
        check("pfx: add to two: 2, 'Added post effect %s to %s players'", r == 2 && multiple != null
                && args(multiple).equals("[minecraft:invert, 2]"), r + " " + rec.keys + " " + args(multiple));
        r = run(rec, "posteffect list " + a.getName());
        ITextComponent list = line(rec, "commands.posteffect.list.success");
        check("pfx: list: count and ids in order", r == 2 && list != null
                && args(list).equals("[" + a.getName() + ", 2, enchantencore:blur, minecraft:invert]"), r + " " + args(list));
        r = run(rec, "posteffect remove @a enchantencore:blur");
        multiple = line(rec, "commands.posteffect.remove.success.multiple");
        check("pfx: remove from two: 2", r == 2 && multiple != null && args(multiple).equals("[enchantencore:blur, 2]"), r + " " + rec.keys);
        r = run(rec, "posteffect clear " + b.getName());
        single = line(rec, "commands.posteffect.clear.success.single");
        check("pfx: clear one: 1, 'Removed all post effects from %s'", r == 1 && single != null
                && args(single).equals("[" + b.getName() + "]") && state(b).isEmpty() && state(a).equals(Collections.singletonList("minecraft:invert")),
                r + " " + rec.keys + " " + state(a));
        r = run(rec, "posteffect list " + b.getName());
        ITextComponent empty = line(rec, "commands.posteffect.list.empty");
        check("pfx: list of none: 0, 'Player %s does not have any post effects'", r == 0 && empty != null
                && args(empty).equals("[" + b.getName() + "]") && rec.keys.size() == 1, r + " " + rec.keys);
        check("pfx: messages are in Core's lang", "Player %s does not have any post effects".equals(
                net.minecraft.util.text.translation.I18n.translateToLocal("commands.posteffect.list.empty")),
                net.minecraft.util.text.translation.I18n.translateToLocal("commands.posteffect.list.empty"));

        // Errors, word for word.
        Source sa = Source.entity(a, 2);
        check("pfx: add again: 'Player already has the specified post effect'",
                error(sa, "posteffect add @s minecraft:invert").equals("Player already has the specified post effect"), error(sa, "posteffect add @s minecraft:invert"));
        check("pfx: remove missing: 'Player does not have the specified post effect'",
                error(sa, "posteffect remove @s minecraft:spider").equals("Player does not have the specified post effect"), "");
        run(rec, "posteffect clear @a");
        check("pfx: clear of none: 'Player does not have any post effects to remove'",
                error(sa, "posteffect clear @a").equals("Player does not have any post effects to remove"), "");
        check("pfx: selector with mobs: 'Only players may be affected...'",
                error(sa, "posteffect add @e[type=minecraft:pig] minecraft:invert").equals(Errors.ONLY_PLAYERS.create().getRawMessage().getString()),
                error(sa, "posteffect add @e[type=minecraft:pig] minecraft:invert"));
        check("pfx: list of @a: 'Only one player is allowed...'",
                error(sa, "posteffect list @a").equals(Errors.TOO_MANY_PLAYERS.create().getRawMessage().getString()), error(sa, "posteffect list @a"));
        check("pfx: no player matched: 'No player was found'",
                error(sa, "posteffect add @a[name=bcst_nobody] minecraft:invert").equals(Errors.NO_PLAYERS.create().getRawMessage().getString()),
                error(sa, "posteffect add @a[name=bcst_nobody] minecraft:invert"));
        check("pfx: permission level 2", !error(sa.withLevel(1), "posteffect list @s").startsWith("ok")
                && error(sa.withLevel(2), "posteffect list @s").startsWith("ok"), error(sa.withLevel(1), "posteffect list @s"));
        check("pfx: any id is taken (26.3's server checks none)", runAs(a, "posteffect add @s bcst_pfx:not_a_shader") == 1
                && state(a).contains("bcst_pfx:not_a_shader"), state(a));
        check("pfx: a bare id is minecraft's", runAs(a, "posteffect add @s spider") == 1 && state(a).contains("minecraft:spider"), state(a));

        // Relog (saved with the player) and respawn (Forge copies PlayerPersisted, as 26.3 copies the list).
        List<String> before = state(a);
        NBTTagCompound saved = a.writeToNBT(new NBTTagCompound());
        EntityPlayerMP relogged = PoseTests.player(world, "Pfx");
        relogged.readFromNBT(saved);
        check("pfx: kept through a relog", state(relogged).equals(before), state(relogged) + " vs " + before);
        EntityPlayerMP respawned = PoseTests.player(world, "Pfx");
        respawned.copyFrom(a, false);
        check("pfx: kept through death", state(respawned).equals(before), state(respawned));
        new PostEffects.Events().respawn(new PlayerEvent.PlayerRespawnEvent(respawned, false));
        check("pfx: respawn sends the list", before.equals(PostEffects.lastSent(respawned)), PostEffects.lastSent(respawned));
        new PostEffects.Events().dimension(new PlayerEvent.PlayerChangedDimensionEvent(relogged, 0, -1));
        check("pfx: a dimension change sends the list", before.equals(PostEffects.lastSent(relogged)), PostEffects.lastSent(relogged));

        // Typed in chat: 1.12.2's command runs today's.
        ICommand chat = server.getCommandManager().getCommands().get("posteffect");
        check("pfx: /posteffect is a chat command", chat != null && chat.getClass().getName().endsWith("PostEffectChat"), chat);
        if (chat != null) {
            rec.run("posteffect clear " + a.getName());
            check("pfx: /posteffect clear from chat", state(a).isEmpty() && rec.keys.contains("commands.posteffect.clear.success.single"), rec.keys);
            List<String> tab = chat.getTabCompletions(server, rec, new String[] {"add", a.getName(), "enchantencore:n"}, null);
            List<String> tab2 = chat.getTabCompletions(server, rec, new String[] {"add", a.getName(), "inv"}, null);
            check("pfx: chat suggests ids", tab.contains("enchantencore:nightvision") && tab2.contains("minecraft:invert"), tab + " / " + tab2);
            CommandTests.Recorder low = new CommandTests.Recorder(server, 1, null);
            low.run("posteffect add " + a.getName() + " minecraft:invert");
            check("pfx: chat needs level 2", state(a).isEmpty(), low.keys);
        }
        endTick(a);
        endTick(b);
    }
}
