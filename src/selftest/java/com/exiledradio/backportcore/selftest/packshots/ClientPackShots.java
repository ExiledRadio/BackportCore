package com.exiledradio.backportcore.selftest.packshots;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.client.DataPackScreen;
import com.exiledradio.backportcore.gamerules.client.GameRulesClient;
import com.exiledradio.backportcore.presentation.client.CreateWorldTabs;
import com.exiledradio.backportcore.worldgen.UndergroundBiomes;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiWorldSelection;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeColorHelper;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** {@link PackShotsMod}'s steps, one every ten ticks once the main menu is up. */
@SideOnly(Side.CLIENT)
final class ClientPackShots {

    private static final String WORLD = "packworld";
    private static final File DIR = new File("config/backportcore/packshots");
    private static final Pattern PLACE = Pattern.compile("(-?\\d+),? +(?:~|-?\\d+),? +(-?\\d+)");
    private static final String[] NAMES = {"nether", "overworld", "end"};

    static boolean active() {
        return DIR.isDirectory();
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientPackShots());
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;
    private int pass;
    private int fail;
    private GuiCreateWorld create;
    private long since;
    /** A leg on foot or in the air: how long is left, in ticks. */
    private int moving;
    private boolean flying;
    private int turns;
    private final List<Long> frames = new ArrayList<Long>();
    private final List<Long> serverTicks = new ArrayList<Long>();
    private long lastFrame;
    private long tickStart;
    private Vec3d from;
    private float red;
    private float green;
    private float blue;
    private List<String> kept;
    private BlockPos keptAt;
    private int keptDimension;

    private ClientPackShots() {
        if (new File(DIR, "keep").isFile()) {
            // The world of the last run, perhaps with other mods.
            add(null, () -> {
                this.mc.launchIntegratedServer(WORLD, WORLD, null);
                return true;
            });
            add(null, this::inWorld);
            add(null, () -> {
                this.mc.gameSettings.hideGUI = true;
                return true;
            });
            settle();
            script();
            add(null, this::leave);
            add(null, this::closed);
            return;
        }
        add(null, () -> {
            try {
                FileUtils.deleteDirectory(new File(this.mc.gameDir, "saves/" + WORLD));
            } catch (IOException e) {
                failed("delete world", e);
            }
            this.mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            this.create = new GuiCreateWorld(new GuiWorldSelection(new GuiMainMenu()));
            this.mc.displayGuiScreen(this.create);
            text("worldNameField", "field_146333_g", "worldName", "field_146330_J", WORLD);
            text("worldSeedField", "field_146335_h", "worldSeed", "field_146329_I", "777");
            try {
                ReflectionHelper.findMethod(GuiCreateWorld.class, "calcSaveDirName", "func_146314_g").invoke(this.create);
                ReflectionHelper.findField(GuiCreateWorld.class, "gameType", "field_146342_r").set(this.create, "creative");
                ReflectionHelper.findField(GuiCreateWorld.class, "allowCheats", "field_146340_t").set(this.create, true);
            } catch (Exception e) {
                failed("world options", e);
            }
            click(CreateWorldTabs.tabButtons(this.create).get(2));
            return true;
        });
        add("1-more-tab", () -> true);
        add(null, () -> {
            click(CreateWorldTabs.dataPacksButton(this.create));
            DataPackScreen s = (DataPackScreen) this.mc.currentScreen;
            try {
                for (File f : DIR.listFiles()) {
                    if (f.getName().endsWith(".zip")) {
                        FileUtils.copyFileToDirectory(f, s.packs.madeFolder());
                    }
                }
            } catch (IOException e) {
                failed("copy the packs", e);
            }
            s.reload();
            return true;
        });
        for (File f : DIR.listFiles()) {
            if (!f.getName().endsWith(".zip")) {
                continue;
            }
            final String id = "file/" + f.getName();
            add(null, () -> {
                DataPackScreen s = (DataPackScreen) this.mc.currentScreen;
                PackRepository.Pack p = s.packs.find(id);
                check("the Data Packs screen has " + id, p != null, s.packs.available());
                if (p != null) {
                    s.select(p);
                }
                if (this.mc.currentScreen instanceof GuiYesNo) {
                    BackportCore.LOGGER.info("PACK WORLD {} asks first", id);
                    click(byId(this.mc.currentScreen, 0));
                }
                return true;
            });
        }
        add("2-data-packs", () -> {
            BackportCore.LOGGER.info("PACK WORLD selected {}", ((DataPackScreen) this.mc.currentScreen).packs.selected());
            return true;
        });
        add(null, () -> {
            click(byId(this.mc.currentScreen, 0));
            this.since = System.nanoTime();
            click(byId(this.create, 0));
            return true;
        });
        add(null, this::inWorld);
        add(null, () -> {
            BackportCore.LOGGER.info("PACK WORLD in the new world after {} s, seed {}", seconds(), server().getWorld(0).getSeed());
            command("gamerule doMobSpawning false");
            command("gamerule doWeatherCycle false");
            command("weather clear");
            command("gamerule doDaylightCycle false");
            command("time set 4000");
            this.mc.gameSettings.hideGUI = true;
            return true;
        });
        settle();
        if (new File(DIR, "script.txt").isFile()) {
            script();
            add(null, this::leave);
            add(null, this::closed);
            return;
        }
        add("3-overworld-spawn", () -> look(30.0F, 5.0F));
        world("overworld", "spawn");
        map("overworld");
        leg("overworld on foot", false, 200, 0.0F);
        add("4-overworld-walked", () -> true);
        add(null, () -> put(this.mc.player.posX, 130.0D, this.mc.player.posZ));
        leg("overworld in the air", true, 700, -90.0F);
        add("5-overworld-flown", () -> look(-90.0F, 35.0F));
        settle();
        world("overworld", "after the flight");
        biomes(0);

        go(-1, 0, 0);
        add("7-nether", () -> look(45.0F, 5.0F));
        world("nether", "arrival");
        map("nether");
        leg("nether in the air", true, 500, 0.0F);
        settle();
        add("8-nether-flown", () -> look(0.0F, 5.0F));
        world("nether", "after the flight");
        biomes(-1);

        go(1, 100, 40);
        add("9-end", () -> look(90.0F, 10.0F));
        world("end", "main island");
        go(1, 3000, 0);
        leg("end in the air", true, 500, -90.0F);
        settle();
        add("9-end-flown", () -> look(-90.0F, 25.0F));
        world("end", "after the flight");
        biomes(1);

        go(0, 200, 200);
        add("a-before-saving", () -> look(60.0F, 12.0F));
        add(null, () -> {
            this.keptAt = new BlockPos(this.mc.player);
            this.keptDimension = this.mc.player.dimension;
            this.kept = sample(this.keptAt);
            this.since = System.nanoTime();
            return leave();
        });
        add(null, this::closed);
        add(null, () -> {
            BackportCore.LOGGER.info("PACK WORLD saved and closed after {} s", seconds());
            this.since = System.nanoTime();
            this.mc.launchIntegratedServer(WORLD, WORLD, null);
            return true;
        });
        add(null, this::inWorld);
        add(null, () -> {
            BackportCore.LOGGER.info("PACK WORLD reopened after {} s", seconds());
            return true;
        });
        settle();
        add("b-reopened", () -> look(60.0F, 12.0F));
        add(null, () -> {
            check("reopened: the player is where they were", this.mc.player.dimension == this.keptDimension
                    && this.mc.player.getDistanceSq(this.keptAt) < 9.0D, new BlockPos(this.mc.player) + " was " + this.keptAt);
            List<String> now = sample(this.keptAt);
            int other = 0;
            for (int i = 0; i < now.size(); i++) {
                other += now.get(i).equals(this.kept.get(i)) ? 0 : 1;
            }
            check("reopened: the same blocks and biomes", other < 40, other + " of " + now.size() + " differ");
            return true;
        });
        world("overworld", "reopened");
        go(-1, 0, 0);
        add("c-reopened-nether", () -> look(45.0F, 5.0F));
        world("nether", "reopened");
        go(1, 3000, 0);
        add("d-reopened-end", () -> look(-90.0F, 25.0F));
        world("end", "reopened");
        add(null, this::leave);
        add(null, this::closed);
    }

    /**
     * {@code config/backportcore/packshots/script.txt}, a step a line: {@code cmd} a command run as and at the player,
     * {@code in} a dimension to be in within a minute, {@code wait} ticks, {@code settle} for the chunks, {@code look} yaw
     * and pitch, {@code shot} a name, {@code world} a name for the checks, {@code relog}, {@code die} and respawn,
     * {@code visit} a dimension's number and a biome, {@code biome} the one to be in, {@code dump} and {@code same} a name for the biomes around, {@code back}
     * to where a dump was, {@code resend} the chunks,
     * {@code hud} a name for a picture with the HUD.
     * With a file {@code keep} there the last run's world is opened.
     */
    private void script() {
        List<String> lines = new ArrayList<String>();
        try {
            lines = FileUtils.readLines(new File(DIR, "script.txt"), "UTF-8");
        } catch (IOException e) {
            failed("script.txt", e);
        }
        for (String line : lines) {
            final int space = line.indexOf(' ');
            final String what = space < 0 ? line.trim() : line.substring(0, space);
            final String rest = space < 0 ? "" : line.substring(space + 1).trim();
            if (what.equals("cmd")) {
                add(null, () -> {
                    final Asker asker = new Asker(player());
                    onServer(() -> server().getCommandManager().executeCommand(asker, "execute as " + player().getName() + " at @s run " + rest));
                    BackportCore.LOGGER.info("PACK WORLD {} -> {}", rest, asker.said);
                    return true;
                });
            } else if (what.equals("in")) {
                add(null, () -> {
                    this.waited = 0;
                    return true;
                });
                add(null, () -> {
                    boolean there = this.mc.player != null && rest.equals(dimension(this.mc.player.dimension));
                    if (!there && ++this.waited < 120) {
                        return false;
                    }
                    check("the player is in " + rest, there, this.mc.player == null ? null : dimension(this.mc.player.dimension) + " at " + new BlockPos(this.mc.player));
                    return true;
                });
            } else if (what.equals("wait")) {
                for (int i = 0; i < Integer.parseInt(rest) / 10; i++) {
                    add(null, () -> true);
                }
            } else if (what.equals("settle")) {
                settle();
            } else if (what.equals("look")) {
                add(null, () -> look(Float.parseFloat(rest.split(" ")[0]), Float.parseFloat(rest.split(" ")[1])));
            } else if (what.equals("shot")) {
                add(rest, () -> true);
            } else if (what.equals("chat")) {
                // Everything said so far, as the chat shows it when it is open.
                add(rest, () -> {
                    this.mc.gameSettings.hideGUI = false;
                    this.mc.displayGuiScreen(new net.minecraft.client.gui.GuiChat());
                    return true;
                });
                add(null, () -> {
                    this.mc.gameSettings.hideGUI = true;
                    this.mc.displayGuiScreen(null);
                    return true;
                });
            } else if (what.equals("world")) {
                world(rest, "script");
            } else if (what.equals("hud")) {
                // A picture with the HUD, for maps.
                add(null, () -> {
                    this.mc.gameSettings.hideGUI = false;
                    return true;
                });
                for (int i = 0; i < 4; i++) {
                    add(null, () -> true);
                }
                add(rest, () -> true);
                add(null, () -> {
                    this.mc.gameSettings.hideGUI = true;
                    return true;
                });
            } else if (what.equals("visit")) {
                visit(Integer.parseInt(rest.split(" ")[0]), rest.split(" ")[1]);
            } else if (what.equals("biome")) {
                biome(rest);
            } else if (what.equals("dump") || what.equals("same")) {
                add(null, () -> {
                    File f = new File("config/backportcore/packworld-" + rest + ".txt");
                    try {
                        final List<String> then = what.equals("dump") ? null : FileUtils.readLines(f, "UTF-8");
                        List<String> now = onServer(() -> columns(then == null ? player().chunkCoordX - 6 : Integer.parseInt(then.get(0).split(" ")[0]),
                                then == null ? player().chunkCoordZ - 6 : Integer.parseInt(then.get(0).split(" ")[1])));
                        if (what.equals("dump")) {
                            FileUtils.writeLines(f, "UTF-8", now);
                            check("dump " + rest, true, new TreeSet<String>(now));
                            return true;
                        }
                        java.util.Map<String, Integer> other = new java.util.TreeMap<String, Integer>();
                        for (int i = 0; i < then.size(); i++) {
                            if (!then.get(i).equals(now.get(i))) {
                                other.merge(then.get(i) + " > " + now.get(i), 1, Integer::sum);
                            }
                        }
                        check("the same biomes as in " + rest, other.isEmpty(), other + " of " + then.size());
                    } catch (IOException e) {
                        failed(what + " " + rest, e);
                    }
                    return true;
                });
            } else if (what.equals("back")) {
                add(null, () -> {
                    try {
                        String[] w = FileUtils.readLines(new File("config/backportcore/packworld-" + rest + ".txt"), "UTF-8").get(0).split(" ");
                        final int x = (Integer.parseInt(w[0]) + 6) * 16;
                        final int z = (Integer.parseInt(w[1]) + 6) * 16;
                        final String dim = w[2];
                        onServer(() -> server().getCommandManager().executeCommand(server(), "execute in " + dim + " run tp " + player().getName() + " "
                                + x + " 120 " + z));
                    } catch (IOException e) {
                        failed("back " + rest, e);
                    }
                    return true;
                });
                for (int i = 0; i < 6; i++) {
                    add(null, () -> true);
                }
                add(null, () -> this.mc.player != null && this.mc.currentScreen == null);
                settle();
            } else if (what.equals("resend")) {
                add(null, () -> onServer(() -> {
                    WorldServer w = (WorldServer) player().world;
                    for (int x = -3; x <= 3; x++) {
                        for (int z = -3; z <= 3; z++) {
                            player().connection.sendPacket(new net.minecraft.network.play.server.SPacketChunkData(
                                    w.getChunk(player().chunkCoordX + x, player().chunkCoordZ + z), 65535));
                        }
                    }
                    return true;
                }));
                settle();
            } else if (what.equals("relog")) {
                add(null, () -> {
                    this.keptAt = new BlockPos(this.mc.player);
                    this.keptDimension = this.mc.player.dimension;
                    return leave();
                });
                add(null, this::closed);
                add(null, () -> {
                    this.mc.launchIntegratedServer(WORLD, WORLD, null);
                    return true;
                });
                add(null, this::inWorld);
                settle();
                add(null, () -> {
                    check("relog: the player is where they were", this.mc.player.dimension == this.keptDimension && this.mc.player.getDistanceSq(this.keptAt) < 64.0D,
                            dimension(this.mc.player.dimension) + " " + new BlockPos(this.mc.player) + " was " + dimension(this.keptDimension) + " " + this.keptAt);
                    return true;
                });
            } else if (what.equals("die")) {
                add(null, () -> {
                    onServer(() -> {
                        player().attackEntityFrom(net.minecraft.util.DamageSource.OUT_OF_WORLD, 10000.0F);
                        return null;
                    });
                    return true;
                });
                add(null, () -> this.mc.player.getHealth() <= 0.0F);
                add(null, () -> {
                    this.mc.player.respawnPlayer();
                    this.mc.displayGuiScreen(null);
                    return true;
                });
                add(null, () -> this.inWorld() && this.mc.player.getHealth() > 0.0F);
                add(null, () -> {
                    check("died and came back", true, dimension(this.mc.player.dimension) + " " + new BlockPos(this.mc.player));
                    return true;
                });
            } else if (!what.isEmpty()) {
                failed("script line " + line, new IllegalArgumentException(what));
            }
        }
    }

    /** 13 by 13 chunks of the player's dimension, a column each 2 blocks, and where that is. */
    private List<String> columns(int cx, int cz) {
        List<String> out = new ArrayList<String>();
        WorldServer w = (WorldServer) player().world;
        int x0 = cx * 16;
        int z0 = cz * 16;
        out.add(cx + " " + cz + " " + dimension(player().dimension));
        for (int x = 0; x < 208; x += 2) {
            for (int z = 0; z < 208; z += 2) {
                out.add(String.valueOf(w.getBiome(new BlockPos(x0 + x, 70, z0 + z)).getRegistryName()));
            }
        }
        return out;
    }

    /** Everything that asks a chunk for the biome the player stands in. */
    private void biome(String wanted) {
        add(null, () -> {
            final BlockPos p = new BlockPos(this.mc.player);
            final net.minecraft.world.biome.Biome client = this.mc.world.getBiome(p);
            // A nether place is under others: * is any of a pack.
            final String id = wanted.equals("*") ? String.valueOf(client.getRegistryName()) : wanted;
            int number = net.minecraft.world.biome.Biome.getIdForBiome(client);
            int[] bytes = {-1, -1};
            bytes[0] = this.mc.world.getChunk(p).getBiomeArray()[(p.getZ() & 15) << 4 | p.getX() & 15] & 255;
            check(id + ": the client's biome here", id.equals(String.valueOf(client.getRegistryName())), client.getRegistryName() + " number " + number + " byte "
                    + bytes[0] + " " + net.minecraft.world.biome.Biome.getBiome(bytes[0]).getRegistryName());
            String server = onServer(() -> {
                net.minecraft.world.biome.Biome b = player().world.getBiome(p);
                WorldServer w = (WorldServer) player().world;
                StringBuilder mobs = new StringBuilder();
                boolean same = true;
                for (net.minecraft.entity.EnumCreatureType t : net.minecraft.entity.EnumCreatureType.values()) {
                    List<net.minecraft.world.biome.Biome.SpawnListEntry> can = w.getChunkProvider().getPossibleCreatures(t, p);
                    List<net.minecraft.world.biome.Biome.SpawnListEntry> should = b.getSpawnableList(t);
                    same &= can != null && new HashSet<String>(strings(can)).containsAll(strings(should));
                    mobs.append(t).append(' ').append(can == null ? 0 : can.size()).append(" of ").append(should.size()).append(", ");
                }
                check(id + ": the mobs are the biome's", same, mobs);
                return String.valueOf(b.getRegistryName());
            });
            check(id + ": the server's biome here", id.equals(server), server);
            boolean f3 = false;
            List<String> lines = new ArrayList<String>();
            boolean was = this.mc.gameSettings.showDebugInfo;
            this.mc.gameSettings.showDebugInfo = true;
            net.minecraftforge.client.event.RenderGameOverlayEvent.Text e = new net.minecraftforge.client.event.RenderGameOverlayEvent.Text(
                    new net.minecraftforge.client.event.RenderGameOverlayEvent(0.0F, new net.minecraft.client.gui.ScaledResolution(this.mc)),
                    new ArrayList<String>(), new ArrayList<String>());
            try {
                lines.addAll(debugLines());
            } catch (ReflectiveOperationException x) {
                lines.add(x.toString());
            }
            e.getLeft().addAll(lines);
            MinecraftForge.EVENT_BUS.post(e);
            lines.addAll(e.getLeft());
            this.mc.gameSettings.showDebugInfo = was;
            String biome = "";
            for (String l : lines) {
                if (l != null && l.startsWith("Biome:")) {
                    biome = l;
                    f3 |= l.toLowerCase(java.util.Locale.ROOT).contains(id.substring(id.indexOf(':') + 1).replace('_', ' '))
                            || l.contains(id);
                }
            }
            check(id + ": F3", f3, biome.isEmpty() ? lines : biome);
            com.exiledradio.backportcore.worldgen.pack.host.Looks looks = com.exiledradio.backportcore.worldgen.pack.host.PackBiomes.looks(client);
            Vec3d sky = this.mc.world.getSkyColor(this.mc.player, 0.0F);
            BlockPos top = this.mc.world.getHeight(p);
            BackportCore.LOGGER.info("PACK WORLD COLORS {}: grass {} of {}, leaves {} of {}, water {} of {}, sky {} of {}, fog {} of {}, music {}", id,
                    hex(BiomeColorHelper.getGrassColorAtPos(this.mc.world, top)), hex(client.getGrassColorAtPos(top)),
                    hex(BiomeColorHelper.getFoliageColorAtPos(this.mc.world, top)), hex(client.getFoliageColorAtPos(top)),
                    hex(BiomeColorHelper.getWaterColorAtPos(this.mc.world, top)), hex(client.getWaterColor()), hex(sky.x, sky.y, sky.z),
                    looks == null ? null : hex(looks.color("visual/sky_color", "sky_color")), hex(this.red, this.green, this.blue),
                    looks == null ? null : hex(looks.color("visual/fog_color", "fog_color")), looks == null ? null : looks.effect("music") + " " + looks.attribute("audio/background_music"));
            return true;
        });
    }

    private static List<String> strings(List<?> in) {
        List<String> out = new ArrayList<String>();
        for (Object o : in) {
            net.minecraft.world.biome.Biome.SpawnListEntry e = (net.minecraft.world.biome.Biome.SpawnListEntry) o;
            out.add(e.entityClass.getName() + " " + e.itemWeight + " " + e.minGroupCount + " " + e.maxGroupCount);
        }
        return out;
    }

    private List<String> debugLines() throws ReflectiveOperationException {
        for (java.lang.reflect.Method m : net.minecraft.client.gui.GuiOverlayDebug.class.getDeclaredMethods()) {
            if (m.getParameterCount() == 0 && m.getReturnType() == List.class) {
                m.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<String> out = (List<String>) m.invoke(new net.minecraft.client.gui.GuiOverlayDebug(this.mc));
                boolean left = false;
                for (String l : out) {
                    left |= l.startsWith("XYZ") || l.startsWith("Biome");
                }
                if (left) {
                    return out;
                }
            }
        }
        return new ArrayList<String>();
    }

    private static String dimension(int number) {
        for (com.exiledradio.backportcore.worldgen.pack.host.PackDimension d : com.exiledradio.backportcore.worldgen.pack.host.PackWorlds.dimensions()) {
            if (d.number == number) {
                return d.id;
            }
        }
        return number == 0 ? "minecraft:overworld" : number == -1 ? "minecraft:the_nether" : number == 1 ? "minecraft:the_end" : String.valueOf(number);
    }

    private boolean inWorld() {
        boolean in = this.mc.world != null && this.mc.player != null && this.mc.currentScreen == null;
        this.outside = in ? 0 : this.outside + 1;
        if (this.outside > 0 && this.outside % 120 == 0) {
            BackportCore.LOGGER.warn("PACK WORLD waits: world {}, player {}, screen {}", this.mc.world, this.mc.player, this.mc.currentScreen);
        }
        return in;
    }

    private int outside;

    private boolean leave() {
        this.mc.world.sendQuittingDisconnectingPacket();
        this.mc.loadWorld(null);
        this.mc.displayGuiScreen(new GuiMainMenu());
        return true;
    }

    private boolean closed() {
        return this.mc.getIntegratedServer() == null || this.mc.getIntegratedServer().isServerStopped();
    }

    private double seconds() {
        return (System.nanoTime() - this.since) / 100000000L / 10.0D;
    }

    // ---- scenes

    /** Until every chunk the player can see is there, at most a minute, and then some for drawing them. */
    private void settle() {
        add(null, () -> {
            this.waited = 0;
            return true;
        });
        add(null, () -> {
            int missing = missing();
            if (++this.waited > 120) {
                check("all chunks in sight came within a minute", missing == 0, missing + " missing");
                return true;
            }
            return missing == 0 && this.waited > 6;
        });
        // Forge keeps the sky's color until the player stands on another column: one from before the chunk came would stay.
        add(null, () -> put(this.mc.player.posX + 1.0D, this.mc.player.posY + 1.0D, this.mc.player.posZ));
        for (int i = 0; i < 8; i++) {
            add(null, () -> true);
        }
    }

    /** A world's own server sends one ring fewer than the render distance, around where the player was up to eight blocks ago. */
    private int missing() {
        int r = this.mc.gameSettings.renderDistanceChunks - 2;
        int out = 0;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                out += this.mc.world.getChunk(this.mc.player.chunkCoordX + x, this.mc.player.chunkCoordZ + z).isEmpty() ? 1 : 0;
            }
        }
        return out;
    }

    private void go(int dimension, int x, int z) {
        add(null, () -> {
            place(dimension, x, z);
            return true;
        });
        add(null, () -> this.mc.player != null && this.mc.player.dimension == dimension && this.mc.currentScreen == null);
        settle();
    }

    /** Above the ground there, or in the nether in an open place under the roof. */
    private void place(int dimension, int x, int z) {
        onServer(() -> {
            WorldServer w = server().getWorld(dimension);
            int y = 0;
            int px = x;
            for (int d = 0; d < 40 && y == 0; d++) {
                px = x + d * 5;
                y = dimension == -1 ? open(w, px, z) : ground(w, px, z);
            }
            check("a place to stand at " + x + ", " + z + " of " + dimension, y != 0, y);
            if (y != 0) {
                server().getCommandManager().executeCommand(server(), "execute in " + (dimension == -1 ? "minecraft:the_nether"
                        : dimension == 1 ? "minecraft:the_end" : "minecraft:overworld") + " run tp " + player().getName() + " " + (px + 0.5D) + " " + y
                        + " " + (z + 0.5D));
            }
            player().capabilities.isFlying = true;
            player().sendPlayerAbilities();
            return null;
        });
    }

    private static int ground(WorldServer w, int x, int z) {
        w.getChunk(x >> 4, z >> 4);
        int top = w.getHeight(new BlockPos(x, 0, z)).getY();
        return top > 5 ? Math.max(top, w.provider.getDimension() == 0 ? 63 : 0) + 10 : 0;
    }

    private static int open(WorldServer w, int x, int z) {
        for (int at = 100; at > 33; at--) {
            BlockPos p = new BlockPos(x, at, z);
            boolean free = !w.isAirBlock(p.down());
            for (int up = 0; up < 12 && free; up++) {
                free = w.isAirBlock(p.up(up)) && w.isAirBlock(p.up(up).south(up)) && w.isAirBlock(p.up(up / 2).east(up));
            }
            if (free) {
                return at + 6;
            }
        }
        return 0;
    }

    private void biomes(int dimension) {
        File f = new File(DIR, "biomes.txt");
        List<String> lines = new ArrayList<String>();
        try {
            if (f.isFile()) {
                lines = FileUtils.readLines(f, "UTF-8");
            }
        } catch (IOException e) {
            failed("biomes.txt", e);
        }
        for (String line : lines) {
            final String[] w = line.trim().split(" +");
            if (w.length < 2 || !w[0].equals(String.valueOf(dimension))) {
                continue;
            }
            visit(dimension, w[1]);
            add("biome-" + NAMES[dimension + 1] + "-" + w[1].replace(':', '-'), () -> look(135.0F, 12.0F));
            world(NAMES[dimension + 1], w[1]);
        }
    }

    /** To the nearest place of a biome of the dimension the player is in. */
    private void visit(int dimension, String biome) {
        add(null, () -> {
            final Asker asker = new Asker(player());
            long start = System.nanoTime();
            onServer(() -> server().getCommandManager().executeCommand(asker, "locate biome " + biome));
            Matcher m = PLACE.matcher(asker.said.toString());
            boolean found = m.find();
            check("/locate biome " + biome, found, asker.said + " (" + (System.nanoTime() - start) / 1000000L + " ms)");
            if (found) {
                place(dimension, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            }
            return true;
        });
        settle();
    }

    /** The checks that need no eyes, here. */
    private void world(String name, String where) {
        add(null, () -> {
            models(name + ", " + where);
            BlockPos p = new BlockPos(this.mc.player);
            Random random = new Random(1L);
            boolean deep = name.equals("overworld");
            List<BlockPos> at = new ArrayList<BlockPos>();
            for (int i = 0; i < 2000; i++) {
                at.add(new BlockPos(p.getX() + random.nextInt(160) - 80, random.nextInt(deep ? 300 : 128) - (deep ? 60 : 0), p.getZ() + random.nextInt(160) - 80));
            }
            List<String> theirs = onServer(() -> biomes(player().world, at));
            List<String> ours = biomes(this.mc.world, at);
            int other = 0;
            String first = "";
            for (int i = 0; i < at.size(); i++) {
                if (!ours.get(i).equals(theirs.get(i))) {
                    first = other++ == 0 ? at.get(i) + " " + ours.get(i) + " for " + theirs.get(i) : first;
                }
            }
            check(name + ", " + where + ": the client has the server's biomes", other == 0, other + " of " + at.size() + " differ " + first
                    + " " + new TreeSet<String>(theirs));
            Vec3d sky = this.mc.world.getSkyColor(this.mc.player, 0.0F);
            BlockPos top = this.mc.world.getHeight(p);
            BackportCore.LOGGER.info("PACK WORLD LOOK {}, {} at {}: {} grass {} leaves {} water {} sky {} fog {}", name, where, p,
                    UndergroundBiomes.biomeAt(this.mc.world, p).getRegistryName(), hex(BiomeColorHelper.getGrassColorAtPos(this.mc.world, top)),
                    hex(BiomeColorHelper.getFoliageColorAtPos(this.mc.world, top)), hex(BiomeColorHelper.getWaterColorAtPos(this.mc.world, top)),
                    hex(sky.x, sky.y, sky.z), hex(this.red, this.green, this.blue));
            return true;
        });
    }

    private void models(String where) {
        IBakedModel none = this.mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getMissingModel();
        Set<IBlockState> seen = new HashSet<IBlockState>();
        int r = this.mc.gameSettings.renderDistanceChunks;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                Chunk c = this.mc.world.getChunk(this.mc.player.chunkCoordX + x, this.mc.player.chunkCoordZ + z);
                for (ExtendedBlockStorage s : c.getBlockStorageArray()) {
                    for (int i = 0; s != Chunk.NULL_BLOCK_STORAGE && i < 4096; i++) {
                        seen.add(s.get(i & 15, i >> 8, i >> 4 & 15));
                    }
                }
            }
        }
        TreeSet<String> missing = new TreeSet<String>();
        TreeSet<String> blocks = new TreeSet<String>();
        for (IBlockState state : seen) {
            blocks.add(String.valueOf(state.getBlock().getRegistryName()));
            if (state.getRenderType() != EnumBlockRenderType.MODEL) {
                continue;
            }
            IBakedModel m = this.mc.getBlockRendererDispatcher().getModelForState(state);
            if (m == none || m.getParticleTexture().getIconName().contains("missingno")) {
                missing.add(state.toString());
            }
        }
        check(where + ": every block has its model", missing.isEmpty(), missing + " of " + seen.size() + " states, " + blocks.size() + " blocks");
    }

    private static List<String> biomes(World w, List<BlockPos> at) {
        List<String> out = new ArrayList<String>();
        for (BlockPos p : at) {
            out.add(String.valueOf(UndergroundBiomes.biomeAt(w, p).getRegistryName()));
        }
        return out;
    }

    /** What the server has in the chunks around, for a comparison after the world was closed. */
    private List<String> sample(BlockPos middle) {
        return onServer(() -> {
            WorldServer w = (WorldServer) player().world;
            List<String> out = new ArrayList<String>();
            for (int x = -40; x < 40; x++) {
                for (int z = -40; z < 40; z++) {
                    for (int y = -60; y < 160; y += 3) {
                        BlockPos p = new BlockPos(middle.getX() + x, y, middle.getZ() + z);
                        out.add(w.getBlockState(p) + (y % 12 == 0 ? " " + UndergroundBiomes.biomeAt(w, p).getRegistryName() : ""));
                    }
                }
            }
            return out;
        });
    }

    private void map(String name) {
        add(null, () -> onServer(() -> {
            EntityPlayerMP p = player();
            p.setHeldItem(EnumHand.MAIN_HAND, ItemMap.setupNewMap(p.world, p.posX, p.posZ, (byte) 0, true, false));
            return true;
        }));
        for (int i = 0; i < 16; i++) {
            add(null, () -> true);
        }
        add("map-" + name, () -> {
            this.mc.gameSettings.hideGUI = false;
            ItemStack held = this.mc.player.getHeldItemMainhand();
            MapData data = held.getItem() == Items.FILLED_MAP ? Items.FILLED_MAP.getMapData(held, this.mc.world) : null;
            int drawn = 0;
            TreeSet<Integer> colors = new TreeSet<Integer>();
            if (data != null) {
                for (byte b : data.colors) {
                    if ((b & 255) / 4 != 0) {
                        drawn++;
                        colors.add((b & 255) / 4);
                    }
                }
            }
            check(name + ": the map is drawn", drawn > 8000, drawn + " of 16384, colors " + colors);
            return look(0.0F, 50.0F);
        });
        add(null, () -> onServer(() -> {
            this.mc.gameSettings.hideGUI = true;
            player().setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
            return true;
        }));
    }

    /** Forward for so many ticks, as with the keys. */
    private void leg(String name, boolean fly, int length, float yaw) {
        add(null, () -> {
            look(yaw, 10.0F);
            this.mc.player.capabilities.isFlying = fly;
            this.mc.player.sendPlayerAbilities();
            this.flying = fly;
            this.turns = 0;
            this.frames.clear();
            synchronized (this.serverTicks) {
                this.serverTicks.clear();
            }
            this.from = this.mc.player.getPositionVector();
            this.since = System.nanoTime();
            this.moving = length;
            return true;
        });
        add(null, () -> this.moving <= 0);
        add(null, () -> {
            double s = seconds();
            long[] f = sorted(this.frames);
            long[] t;
            synchronized (this.serverTicks) {
                t = sorted(this.serverTicks);
            }
            BackportCore.LOGGER.info("PACK WORLD SPEED {}: {} blocks away in {} s, {} turns; {} frames a second, frame 99% {} ms, longest {} ms; server tick"
                            + " mean {} ms, 95% {} ms, longest {} ms, {} ticks; {} chunks in sight missing", name,
                    (int) this.mc.player.getPositionVector().distanceTo(this.from), s, this.turns, (int) (f.length / s), at(f, 0.99D), at(f, 1.0D),
                    mean(t), at(t, 0.95D), at(t, 1.0D), t.length, missing());
            return true;
        });
    }

    private static long[] sorted(List<Long> in) {
        long[] out = new long[in.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = in.get(i);
        }
        Arrays.sort(out);
        return out;
    }

    private static double at(long[] sorted, double share) {
        return sorted.length == 0 ? 0 : sorted[Math.min(sorted.length - 1, (int) (sorted.length * share))] / 100000L / 10.0D;
    }

    private static double mean(long[] in) {
        long sum = 0;
        for (long l : in) {
            sum += l;
        }
        return in.length == 0 ? 0 : sum / in.length / 100000L / 10.0D;
    }

    // ---- tools

    private MinecraftServer server() {
        return this.mc.getIntegratedServer();
    }

    private EntityPlayerMP player() {
        return server().getPlayerList().getPlayerByUUID(this.mc.player.getUniqueID());
    }

    private <T> T onServer(Callable<T> what) {
        try {
            return server().callFromMainThread(what).get();
        } catch (Exception e) {
            failed("on the server", e);
            return null;
        }
    }

    private void command(String line) {
        onServer(() -> server().getCommandManager().executeCommand(server(), line));
    }

    private boolean put(double x, double y, double z) {
        onServer(() -> {
            player().capabilities.isFlying = true;
            player().sendPlayerAbilities();
            player().connection.setPlayerLocation(x, y, z, 0.0F, 10.0F);
            return null;
        });
        return true;
    }

    private boolean look(float yaw, float pitch) {
        this.mc.player.rotationYaw = yaw;
        this.mc.player.prevRotationYaw = yaw;
        this.mc.player.rotationPitch = pitch;
        this.mc.player.prevRotationPitch = pitch;
        return true;
    }

    private static String hex(int color) {
        return String.format("#%06x", color & 0xFFFFFF);
    }

    private static String hex(double r, double g, double b) {
        return hex((int) (r * 255.0D) << 16 | (int) (g * 255.0D) << 8 | (int) (b * 255.0D));
    }

    private void text(String field, String srgField, String value, String srgValue, String text) {
        try {
            ((GuiTextField) ReflectionHelper.findField(GuiCreateWorld.class, field, srgField).get(this.create)).setText(text);
            ReflectionHelper.findField(GuiCreateWorld.class, value, srgValue).set(this.create, text);
        } catch (Exception e) {
            failed(field, e);
        }
    }

    private static GuiButton byId(GuiScreen g, int id) {
        for (GuiButton b : GameRulesClient.buttons(g)) {
            if (b.id == id) {
                return b;
            }
        }
        throw new IllegalStateException("no button " + id + " on " + g);
    }

    private void click(GuiButton b) {
        int x = b.x + b.width / 2;
        int y = b.y + b.height / 2;
        try {
            this.mc.currentScreen.drawScreen(x, y, 0.0F);
            ReflectionHelper.findMethod(GuiScreen.class, "mouseClicked", "func_73864_a", int.class, int.class, int.class).invoke(this.mc.currentScreen, x, y, 0);
        } catch (Exception e) {
            failed("click " + x + "," + y, e);
        }
    }

    private void add(String name, Supplier<Boolean> what) {
        this.names.add(name);
        this.steps.add(what);
    }

    private void check(String what, boolean ok, Object detail) {
        if (ok) {
            this.pass++;
            BackportCore.LOGGER.info("PACK WORLD PASS {} ({})", what, detail);
        } else {
            this.fail++;
            BackportCore.LOGGER.error("PACK WORLD FAIL {} ({})", what, detail);
        }
    }

    private void failed(String what, Throwable t) {
        this.fail++;
        BackportCore.LOGGER.error("PACK WORLD FAIL " + what, t);
    }

    /** The player, asking the server, whose answers are kept. */
    private static final class Asker implements ICommandSender {
        private final EntityPlayerMP player;
        private final StringBuffer said = new StringBuffer();

        Asker(EntityPlayerMP player) {
            this.player = player;
        }

        @Override
        public String getName() {
            return this.player.getName();
        }

        @Override
        public ITextComponent getDisplayName() {
            return new TextComponentString(this.player.getName());
        }

        @Override
        public void sendMessage(ITextComponent c) {
            this.said.append(c.getUnformattedText()).append(' ');
        }

        @Override
        public boolean canUseCommand(int level, String command) {
            return true;
        }

        @Override
        public BlockPos getPosition() {
            return new BlockPos(this.player);
        }

        @Override
        public Vec3d getPositionVector() {
            return this.player.getPositionVector();
        }

        @Override
        public World getEntityWorld() {
            return this.player.world;
        }

        @Override
        public Entity getCommandSenderEntity() {
            return null;
        }

        @Override
        public boolean sendCommandFeedback() {
            return true;
        }

        @Override
        public void setCommandStat(CommandResultStats.Type type, int amount) {
        }

        @Override
        public MinecraftServer getServer() {
            return this.player.getServer();
        }
    }

    // ---- the clock

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        long now = System.nanoTime();
        if (event.phase == TickEvent.Phase.START) {
            this.tickStart = now;
        } else if (this.moving > 0) {
            synchronized (this.serverTicks) {
                this.serverTicks.add(now - this.tickStart);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onColors(EntityViewRenderEvent.FogColors event) {
        this.red = event.getRed();
        this.green = event.getGreen();
        this.blue = event.getBlue();
    }

    private void move() {
        boolean go = --this.moving > 0;
        KeyBinding.setKeyBindState(this.mc.gameSettings.keyBindForward.getKeyCode(), go);
        KeyBinding.setKeyBindState(this.mc.gameSettings.keyBindSprint.getKeyCode(), go);
        KeyBinding.setKeyBindState(this.mc.gameSettings.keyBindJump.getKeyCode(), go && !this.flying && this.mc.player.collidedHorizontally);
        if (go && this.mc.player.collidedHorizontally && (this.flying || this.moving % 30 == 0)) {
            this.mc.player.rotationYaw += 70.0F;
            this.turns++;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (this.step < 0) {
            if (this.mc.currentScreen instanceof com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.Screen) {
                this.mc.displayGuiScreen(new GuiMainMenu());
            } else if (this.mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                this.mc.gameSettings.pauseOnLostFocus = false;
                this.step = 0;
                this.ticks = 0;
                run();
            }
            return;
        }
        if (this.moving > 0 && this.mc.player != null) {
            move();
        }
        if (this.shot != null || ++this.ticks < 10) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("PACK WORLD DONE pass={} fail={}", this.pass, this.fail);
            this.mc.shutdown();
            return;
        }
        run();
    }

    private void run() {
        boolean done;
        try {
            done = this.steps.get(this.step).get();
        } catch (RuntimeException e) {
            failed("step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        this.shot = this.names.get(this.step);
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        long now = System.nanoTime();
        if (this.moving > 0) {
            this.frames.add(now - this.lastFrame);
        }
        this.lastFrame = now;
        if (this.shot == null || ++this.ticks < 25) {
            return;
        }
        ScreenShotHelper.saveScreenshot(this.mc.gameDir, "packworld-" + this.shot + ".png", this.mc.displayWidth, this.mc.displayHeight, this.mc.getFramebuffer());
        BackportCore.LOGGER.info("PACK WORLD SHOT {}", this.shot);
        this.shot = null;
        this.ticks = 0;
    }
}
