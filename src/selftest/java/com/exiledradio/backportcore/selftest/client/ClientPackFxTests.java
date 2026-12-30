package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.posteffect.PackEffects;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.mcfunction.PostEffects;
import com.exiledradio.backportcore.mcfunction.client.PostEffectsClient;
import com.exiledradio.backportcore.mechanics.Jukeboxes;
import com.exiledradio.backportcore.mechanics.client.JukeboxClient;
import com.exiledradio.backportcore.selftest.datapack.WorldPackTests;

import net.minecraft.block.BlockJukebox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Dev only, environment variable {@code BACKPORTCORE_PACKFX=songs}, {@code effects} or {@code core} with {@code runClient
 * -Pselftest=all}, in a game directory that already has real packs: data packs in {@code config/backportcore/datapacks}
 * or {@code datapacks}, resource packs picked in {@code options.txt}. Plays every song of the packs in jukeboxes with
 * real clicks; puts every post effect the client knows on the player with {@code /posteffect}, alone and several at
 * once, and takes a picture of each ({@code screenshots/fx-*.png}). Quits at the end; {@code PACKFX DONE} in the log.
 */
@SideOnly(Side.CLIENT)
public final class ClientPackFxTests {

    private static final String WORLD = "bc-packfx";
    private static final BlockPos BOX = new BlockPos(0, 4, 3);

    interface Act {
        void run(Minecraft mc) throws Exception;
    }

    private static final class Step {
        final int after;
        final Act act;

        Step(int after, Act act) {
            this.after = after;
            this.act = act;
        }
    }

    private final Deque<Step> steps = new ArrayDeque<Step>();
    private int ticks;
    private int stage;
    private String shot;
    private int frames;
    private int pass;
    private int fail;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_PACKFX") != null;
    }

    private static boolean registered;

    /** Once, though SelfTestMod and PackFxMod both may ask. */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        MinecraftForge.EVENT_BUS.register(new ClientPackFxTests());
    }

    void check(String what, boolean ok, Object detail) {
        if (ok) {
            this.pass++;
        } else {
            this.fail++;
        }
        BackportCore.LOGGER.info("PACKFX {} {} ({})", ok ? "PASS" : "FAIL", what, detail);
    }

    void then(int after, Act act) {
        this.steps.add(new Step(after, act));
    }

    void shoot(String name) {
        then(4, mc -> {
            mc.ingameGUI.getChatGUI().clearChatMessages(true);
            mc.getToastGui().clear();
            this.shot = name;
        });
    }

    static void server(Minecraft mc, Act act) throws Exception {
        MinecraftServer s = mc.getIntegratedServer();
        s.callFromMainThread((Callable<Object>) () -> {
            act.run(mc);
            return null;
        }).get();
    }

    static EntityPlayerMP player(Minecraft mc) {
        return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
    }

    static void command(Minecraft mc, String command) throws Exception {
        server(mc, m -> m.getIntegratedServer().getCommandManager().executeCommand(player(m), command));
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            if (this.stage == 0) {
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    if (GL11.glGetString(GL11.GL_VERSION) != null) {
                        BackportCore.LOGGER.info("PACKFX GL {} on {}", GL11.glGetString(GL11.GL_VERSION), GL11.glGetString(GL11.GL_RENDERER));
                    }
                    if (System.getenv("BACKPORTCORE_PACKFX_DEBUG") != null) {
                        GlErrors.watch();
                    }
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.gameSettings.pauseOnLostFocus = false;
                    mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261213L, GameType.CREATIVE, false, false, WorldType.FLAT).enableCommands());
                    this.stage = 1;
                    this.ticks = 0;
                }
            } else if (this.stage == 1) {
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 60) {
                    server(mc, m -> {
                        WorldServer w = m.getIntegratedServer().getWorld(0);
                        for (String r : new String[] {"doDaylightCycle", "doMobSpawning", "doWeatherCycle"}) {
                            w.getGameRules().setOrCreateGameRule(r, "false");
                        }
                        w.setWorldTime(3000L);
                        scene(w);
                        player(m).connection.setPlayerLocation(0.5, 4.0, 0.5, 0.0F, 10.0F);
                    });
                    this.stage = 2;
                    this.ticks = 0;
                    String what = System.getenv("BACKPORTCORE_PACKFX");
                    if (what.contains("songs")) {
                        songs();
                    }
                    if (what.contains("effects")) {
                        effects(mc);
                    }
                    if (what.contains("versions")) {
                        versions();
                    }
                    if (what.contains("reload")) {
                        reload();
                    }
                    if (what.contains("items")) {
                        new ClientItemModelTests(this).items();
                    }
                    if (what.contains("gear")) {
                        new ClientItemModelTests(this).gear("", false);
                    }
                    if (what.contains("look")) {
                        new ClientItemModelTests(this).look();
                    }
                    if (what.contains("core")) {
                        core();
                    }
                    then(20, m -> {
                        BackportCore.LOGGER.info("PACKFX DONE pass {} fail {}", this.pass, this.fail);
                        this.stage = 3;
                        m.shutdown();
                    });
                }
            } else if (this.stage == 2 && !this.steps.isEmpty() && this.ticks > this.steps.peek().after) {
                this.ticks = 0;
                this.steps.poll().act.run(mc);
            }
        } catch (Throwable e) {
            this.fail++;
            BackportCore.LOGGER.error("PACKFX FAIL stage " + this.stage, e);
            if (this.stage < 2) {
                BackportCore.LOGGER.info("PACKFX DONE pass {} fail {}", this.pass, this.fail);
                mc.shutdown();
            }
        }
    }

    /** Colors, light and depth to look at, and two jukeboxes. */
    private static void scene(WorldServer w) {
        for (int i = 0; i < 16; i++) {
            BlockPos at = new BlockPos(i - 8, 4, 12);
            for (int y = 0; y < 3; y++) {
                w.setBlockState(at.up(y), Blocks.CONCRETE.getDefaultState().withProperty(net.minecraft.block.BlockColored.COLOR, EnumDyeColor.byMetadata(i)));
            }
        }
        w.setBlockState(new BlockPos(-5, 4, 7), Blocks.GLOWSTONE.getDefaultState());
        w.setBlockState(new BlockPos(5, 4, 7), Blocks.SEA_LANTERN.getDefaultState());
        w.setBlockState(new BlockPos(5, 5, 9), Blocks.LEAVES.getDefaultState());
        w.setBlockState(new BlockPos(5, 4, 9), Blocks.LOG.getDefaultState());
        w.setBlockState(BOX, Blocks.JUKEBOX.getDefaultState());
        w.setBlockState(BOX.east(3), Blocks.JUKEBOX.getDefaultState());
        EntityPig pig = new EntityPig(w);
        pig.setLocationAndAngles(-3.0, 4.0, 6.0, 160.0F, 0.0F);
        pig.setNoAI(true);
        w.spawnEntity(pig);
        EntityCreeper creeper = new EntityCreeper(w);
        creeper.setLocationAndAngles(3.5, 4.0, 8.0, 180.0F, 0.0F);
        creeper.setNoAI(true);
        creeper.setCustomNameTag("watched");
        w.spawnEntity(creeper);
    }

    // ---- songs

    private static ISound playing(Minecraft mc, BlockPos at) {
        Map<BlockPos, ISound> sounds = ObfuscationReflectionHelper.getPrivateValue(RenderGlobal.class, mc.renderGlobal, "field_147593_P");
        ISound s = sounds.get(at);
        return s != null && mc.getSoundHandler().isSoundPlaying(s) ? s : null;
    }

    private static boolean has(Minecraft mc, BlockPos at) {
        return mc.world.getBlockState(at).getValue(BlockJukebox.HAS_RECORD);
    }

    private static void click(Minecraft mc, BlockPos at) {
        mc.playerController.processRightClickBlock(mc.player, mc.world, at, EnumFacing.NORTH, new Vec3d(at).add(0.5, 0.5, 0.0), EnumHand.MAIN_HAND);
    }

    private void songs() throws Exception {
        List<String> ids = new ArrayList<String>();
        for (String id : JukeboxSongs.REGISTRY.ids()) {
            if (!id.startsWith("minecraft:")) {
                ids.add(id);
            }
        }
        check("songs from the packs", ids.size() > 1, ids);
        final String[] give = {System.getenv("BACKPORTCORE_PACKFX_GIVE")};
        int n = 0;
        for (String id : ids) {
            if (n++ >= 4) {
                break;
            }
            boolean first = n == 1;
            then(5, mc -> {
                command(mc, "clear @p");
                command(mc, "give @p stick[jukebox_playable=\"" + id + "\"]");
            });
            then(10, mc -> {
                mc.player.inventory.currentItem = 0;
                ItemStack held = mc.player.getHeldItemMainhand();
                check(id + " given", id.equals(JukeboxSongs.songId(held)), held + " " + held.getTagCompound());
                check(id + " tooltip", held.getTooltip(mc.player, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL).size() > 1,
                        held.getTooltip(mc.player, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL));
                click(mc, BOX);
            });
            then(15, mc -> {
                check(id + " in the jukebox for the client", has(mc, BOX) && JukeboxClient.lastPlayed() != null, JukeboxClient.lastPlayed());
                ISound s = playing(mc, BOX);
                check(id + " sounds", s != null, s == null ? "silent" : s.getSoundLocation() + " " + s.getSound());
                server(mc, m -> {
                    BlockJukebox.TileEntityJukebox t = (BlockJukebox.TileEntityJukebox) m.getIntegratedServer().getWorld(0).getTileEntity(BOX);
                    JukeboxSongs.Song song = JukeboxSongs.REGISTRY.get(id);
                    check(id + " on the server", Jukeboxes.isPlaying(t) && id.equals(JukeboxSongs.songId(t.getRecord())), t.getRecord().getTagCompound());
                    int out = t.getWorld().getBlockState(BOX).getComparatorInputOverride(t.getWorld(), BOX);
                    check(id + " comparator", song != null && out == song.comparatorOutput, out);
                });
            });
            if (first) {
                shoot("song-now-playing");
                String other = ids.get(1);
                then(5, mc -> {
                    command(mc, "clear @p");
                    command(mc, "give @p stick[jukebox_playable=\"" + other + "\"]");
                });
                then(10, mc -> click(mc, BOX.east(3)));
                then(15, mc -> {
                    ISound a = playing(mc, BOX);
                    ISound b = playing(mc, BOX.east(3));
                    check("two jukeboxes at once", a != null && b != null && !a.getSoundLocation().equals(b.getSoundLocation()),
                            (a == null ? null : a.getSoundLocation()) + " " + (b == null ? null : b.getSoundLocation()));
                });
                then(1, mc -> click(mc, BOX.east(3)));
                then(10, mc -> check("taking one out leaves the other", playing(mc, BOX) != null && playing(mc, BOX.east(3)) == null && !has(mc, BOX.east(3)), ""));
            }
            then(5, mc -> {
                command(mc, "clear @p");
                click(mc, BOX);
            });
            then(10, mc -> check(id + " stops", playing(mc, BOX) == null && !has(mc, BOX), ""));
        }
        if (give[0] != null) { // a pack's own way: its loot tables, its function
            then(5, mc -> {
                command(mc, "clear @p");
                command(mc, give[0]);
            });
            then(20, mc -> {
                int discs = 0;
                for (ItemStack s : mc.player.inventory.mainInventory) {
                    discs += JukeboxSongs.custom(s) ? 1 : 0;
                }
                check("the pack gives its discs (" + give[0] + ")", discs > 1, discs);
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.player));
            });
            shoot("song-discs");
            then(5, mc -> mc.displayGuiScreen(null));
        }
        if (!ids.isEmpty()) { // kept through leaving the world
            String id = ids.get(0);
            then(5, mc -> {
                command(mc, "clear @p");
                command(mc, "give @p stick[jukebox_playable=\"" + id + "\"]");
            });
            then(10, mc -> {
                mc.player.inventory.currentItem = 0;
                click(mc, BOX);
            });
            then(20, mc -> {
                mc.world.sendQuittingDisconnectingPacket();
                mc.loadWorld(null);
                mc.displayGuiScreen(new GuiMainMenu());
            });
            then(60, mc -> mc.launchIntegratedServer(WORLD, WORLD, null));
            then(160, mc -> {
                check("a client that joins sees the disc", mc.world != null && has(mc, BOX), "");
                server(mc, m -> {
                    BlockJukebox.TileEntityJukebox t = (BlockJukebox.TileEntityJukebox) m.getIntegratedServer().getWorld(0).getTileEntity(BOX);
                    check("saved in the jukebox, still playing", id.equals(JukeboxSongs.songId(t.getRecord())) && Jukeboxes.isPlaying(t),
                            t.getRecord().getTagCompound() + " at " + Jukeboxes.ticks(t));
                });
                click(mc, BOX);
            });
            then(10, mc -> check("and takes it out", !has(mc, BOX), ""));
        }
    }

    // ---- /reload

    private static void packFile(Minecraft mc, String path, String text) throws Exception {
        FileUtils.write(new File(mc.gameDir, "saves/" + WORLD + "/datapacks/bcfx/" + path), text, "UTF-8");
    }

    private static boolean stoneAt(Minecraft mc, int x, int z) {
        return mc.world.getBlockState(new BlockPos(x, 6, z)).getBlock() == Blocks.STONE;
    }

    /** A pack put into an open world, changed, and the world opened again: what comes when. */
    private void reload() {
        then(1, mc -> {
            packFile(mc, "pack.mcmeta", "{\"pack\":{\"pack_format\":107,\"min_format\":107,\"max_format\":107,\"description\":\"reload\"}}");
            packFile(mc, "data/bcfx/function/hi.mcfunction", "setblock 0 8 9 minecraft:gold_block");
            packFile(mc, "data/bcfx/loot_table/gift.json", "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"item\",\"name\":\"minecraft:apple\"}]}]}");
            packFile(mc, "data/bcfx/jukebox_song/late.json", "{\"sound_event\":\"minecraft:music_disc.cat\",\"description\":\"Late\","
                    + "\"length_in_seconds\":5.0,\"comparator_output\":3}");
            WorldPackTests.template(new File(mc.gameDir, "saves/" + WORLD + "/datapacks/bcfx/data/bcfx/structure/row.nbt"), 2);
            command(mc, "clear @p");
            command(mc, "reload");
            command(mc, "function bcfx:hi");
            command(mc, "loot give @p loot bcfx:gift");
            command(mc, "place template bcfx:row -2 6 9");
        });
        then(20, mc -> {
            check("reload: a new pack's function", mc.world.getBlockState(new BlockPos(0, 8, 9)).getBlock() == Blocks.GOLD_BLOCK, "");
            check("reload: its loot table", mc.player.inventory.hasItemStack(new ItemStack(net.minecraft.init.Items.APPLE)), "");
            check("reload: its template", stoneAt(mc, -2, 9) && stoneAt(mc, -1, 9) && !stoneAt(mc, 0, 9), "");
            check("reload: its song waits for the world to open", JukeboxSongs.REGISTRY.get("bcfx:late") == null, "");
            WorldPackTests.template(new File(mc.gameDir, "saves/" + WORLD + "/datapacks/bcfx/data/bcfx/structure/row.nbt"), 4);
            packFile(mc, "data/bcfx/function/hi.mcfunction", "setblock 1 8 9 minecraft:diamond_block");
            command(mc, "reload");
            command(mc, "function bcfx:hi");
            command(mc, "place template bcfx:row -2 6 10");
        });
        then(20, mc -> {
            check("reload: the changed function", mc.world.getBlockState(new BlockPos(1, 8, 9)).getBlock() == Blocks.DIAMOND_BLOCK, "");
            check("reload: the changed template", stoneAt(mc, 1, 10) && !stoneAt(mc, 2, 10), "");
        });
        shoot("reload");
        then(5, mc -> {
            mc.world.sendQuittingDisconnectingPacket();
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
        });
        then(60, mc -> mc.launchIntegratedServer(WORLD, WORLD, null));
        then(160, mc -> check("reload: the song is there once the world opens again", JukeboxSongs.REGISTRY.get("bcfx:late") != null, ""));
    }

    // ---- effects

    private static long sum(Minecraft mc) {
        java.awt.image.BufferedImage im = ScreenShotHelper.createScreenshot(mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        long r = 0;
        for (int y = 0; y < im.getHeight(); y += 7) {
            for (int x = 0; x < im.getWidth(); x += 7) {
                r = r * 31 + (im.getRGB(x, y) & 0xFFFFFF);
            }
        }
        return r;
    }

    private static List<String> applied() throws Exception {
        java.lang.reflect.Field f = PostEffectsClient.class.getDeclaredField("applied");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<String> l = (List<String>) f.get(null);
        return l;
    }

    private void effect(String name, String... ids) {
        then(3, mc -> {
            command(mc, "posteffect clear @p");
            for (String id : ids) {
                command(mc, "posteffect add @p " + id);
            }
        });
        then(10, mc -> {
            List<String> on = new ArrayList<String>(applied());
            on.remove("minecraft:end_of_frame");
            check("effect " + name, on.equals(Arrays.asList(ids)), applied() + ", world " + Long.toHexString(sum(mc)));
        });
        shoot("fx-" + name);
    }

    private void effects(Minecraft mc0) {
        List<String> ids = new ArrayList<String>(PackEffects.ids());
        ids.remove("minecraft:entity_outline"); // a target post effects may not use
        ids.remove("minecraft:transparency");
        ids.remove("minecraft:end_of_frame");
        BackportCore.LOGGER.info("PACKFX effects {}, end of frame {}", ids, PackEffects.inPack("minecraft:end_of_frame"));
        then(1, mc -> mc.gameSettings.hideGUI = false);
        shoot("fx-none");
        for (String id : ids) {
            effect(id.replace(':', '-').replace('/', '-'), id);
        }
        List<String> packs = new ArrayList<String>();
        for (String id : ids) {
            if (!id.startsWith("minecraft:")) {
                packs.add(id);
            }
        }
        String one = packs.isEmpty() ? "minecraft:invert" : packs.get(0);
        effect("two", one, "minecraft:invert");
        effect("mirror", "enchantencore:mirror_h"); // Core's own, without its pack
        effect("three", "minecraft:creeper", "minecraft:invert", one);
        then(3, mc -> check("the server suggests this client's effects", PostEffects.known(player(mc)).containsAll(packs), PostEffects.known(player(mc))));
        // 1.12.2 resizes on a drag of the window; effects follow.
        then(3, mc -> mc.resize(1000, 600));
        then(10, mc -> check("effects after a resize", applied().size() >= 3, applied()));
        shoot("fx-resized");
        then(3, mc -> mc.resize(org.lwjgl.opengl.Display.getWidth(), org.lwjgl.opengl.Display.getHeight()));
        then(3, mc -> {
            command(mc, "posteffect clear @p");
            command(mc, "posteffect add @p nothere:effect");
            command(mc, "posteffect add @p minecraft:entity_outline");
        });
        then(10, mc -> check("missing and unusable effects show nothing", !applied().contains("nothere:effect") && !applied().contains("minecraft:entity_outline"), applied()));
        then(3, mc -> {
            command(mc, "posteffect clear @p");
            for (Entity e : mc.world.loadedEntityList) {
                if (e instanceof EntityCreeper) {
                    mc.setRenderViewEntity(e);
                }
            }
        });
        shoot("fx-creeper-view");
        then(10, mc -> {
            check("a creeper's view has its shader", mc.entityRenderer.getShaderGroup() != null || applied().contains("minecraft:creeper"), applied());
            mc.setRenderViewEntity(mc.player);
        });
        then(10, mc -> check("cleared", applied().isEmpty() || applied().equals(Arrays.asList("minecraft:end_of_frame")), applied()));
        shoot("fx-none-again");
        then(5, mc -> {
            int e = GL11.glGetError();
            check("no GL error left", e == 0, e);
        });
    }

    // ---- packs of every version (tools/shaders/version_packs.py)

    private static final String[] FOUR = {"blur", "creeper", "invert", "spider"};

    /** Each {@code bc-*.zip} in the resource pack folder in turn, and none: the scene, the game's effects, an outline; errors by the log. */
    private void versions() {
        List<String> packs = new ArrayList<String>();
        packs.add("");
        File[] all = new File(Minecraft.getMinecraft().gameDir, "resourcepacks").listFiles();
        for (File f : all == null ? new File[0] : all) {
            if (f.getName().startsWith("bc-") && f.getName().endsWith(".zip")) {
                packs.add(f.getName());
            }
        }
        java.util.Collections.sort(packs);
        then(5, mc -> {
            server(mc, m -> coreScene(m.getIntegratedServer().getWorld(0)));
            mc.gameSettings.hideGUI = false;
            mc.gameSettings.heldItemTooltips = false;
            mc.gameSettings.clouds = 2;
        });
        for (String pack : packs) {
            String name = pack.isEmpty() ? "none" : pack.substring(3, pack.length() - 4);
            then(40, mc -> {
                net.minecraft.client.resources.ResourcePackRepository r = mc.getResourcePackRepository();
                r.updateRepositoryEntriesAll();
                List<net.minecraft.client.resources.ResourcePackRepository.Entry> picked = new ArrayList<net.minecraft.client.resources.ResourcePackRepository.Entry>();
                for (net.minecraft.client.resources.ResourcePackRepository.Entry e : r.getRepositoryEntriesAll()) {
                    if (e.getResourcePackName().equals(pack)) {
                        picked.add(e);
                    }
                }
                check("pack " + name, picked.size() == (pack.isEmpty() ? 0 : 1), picked.size());
                r.setRepositories(picked);
                BackportCore.LOGGER.info("PACKFX VERSION {}", name);
                mc.refreshResources();
                mc.player.rotationYaw = 0.0F;
                mc.player.rotationPitch = 0.0F;
                command(mc, "posteffect clear @p");
                com.exiledradio.backportcore.client.posteffect.CoreShaders.USED.clear();
            });
            then(40, mc -> { });
            shoot("v-" + name + "-world");
            then(2, mc -> mc.player.rotationPitch = -30.0F);
            shoot("v-" + name + "-sky");
            then(2, mc -> {
                mc.player.rotationYaw = -60.0F;
                mc.player.rotationPitch = 20.0F;
            });
            shoot("v-" + name + "-portal");
            then(2, mc -> {
                mc.player.rotationYaw = 0.0F;
                mc.player.rotationPitch = 0.0F;
                mc.displayGuiScreen(new GuiContainerCreative(mc.player));
            });
            shoot("v-" + name + "-gui");
            then(2, mc -> mc.displayGuiScreen(null));
            used(name);
            for (String id : FOUR) {
                then(2, mc -> {
                    command(mc, "posteffect clear @p");
                    command(mc, "posteffect add @p minecraft:" + id);
                });
                then(6, mc -> check(name + " " + id, applied().contains("minecraft:" + id), applied() + (PackEffects.inPack("minecraft:" + id) ? ", the pack's" : "")));
                shoot("v-" + name + "-" + id);
            }
        }
    }

    // ---- core shaders

    /** One of each thing today's core shaders draw. */
    private static void coreScene(WorldServer w) {
        for (int x = -2; x <= 2; x++) {
            w.setBlockState(new BlockPos(x, 3, 9), Blocks.WATER.getDefaultState());
            w.setBlockState(new BlockPos(x - 6, 4, 10), Blocks.STAINED_GLASS.getDefaultState()
                    .withProperty(net.minecraft.block.BlockStainedGlass.COLOR, EnumDyeColor.byMetadata(x + 5)));
            w.setBlockState(new BlockPos(x + 8, 3, 6), Blocks.END_PORTAL.getDefaultState());
            for (int z = 0; z < 3; z++) {
                w.setBlockState(new BlockPos(x + 14, 3, 18 + z), Blocks.IRON_BLOCK.getDefaultState());
            }
        }
        w.setBlockState(new BlockPos(14, 4, 19), Blocks.BEACON.getDefaultState());
        w.setBlockState(new BlockPos(-3, 4, 4), Blocks.CHEST.getDefaultState());
        net.minecraft.entity.item.EntityArmorStand stand = new net.minecraft.entity.item.EntityArmorStand(w, 1.5, 4.0, 7.0);
        stand.rotationYaw = 180.0F;
        ItemStack chest = new ItemStack(net.minecraft.init.Items.DIAMOND_CHESTPLATE);
        chest.addEnchantment(net.minecraft.init.Enchantments.PROTECTION, 1);
        stand.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST, chest);
        stand.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD, new ItemStack(net.minecraft.init.Items.IRON_HELMET));
        w.spawnEntity(stand);
        net.minecraft.entity.passive.EntityCow cow = new net.minecraft.entity.passive.EntityCow(w);
        cow.setLocationAndAngles(-0.8, 4.0, 11.0, 150.0F, 0.0F);
        cow.setNoAI(true);
        cow.setGlowing(true);
        w.spawnEntity(cow);
        ItemStack sword = new ItemStack(net.minecraft.init.Items.DIAMOND_SWORD);
        sword.addEnchantment(net.minecraft.init.Enchantments.SHARPNESS, 1);
        for (ItemStack it : new ItemStack[] {sword, new ItemStack(Blocks.PUMPKIN)}) {
            net.minecraft.entity.item.EntityItem e = new net.minecraft.entity.item.EntityItem(w, it == sword ? 1.4 : -1.2, 4.0, 4.6, it);
            e.motionX = 0.0;
            e.motionZ = 0.0;
            e.setInfinitePickupDelay();
            w.spawnEntity(e);
        }
    }

    private void used(String what, String... any) {
        then(2, mc -> {
            List<String> have = new ArrayList<String>(com.exiledradio.backportcore.client.posteffect.CoreShaders.USED);
            java.util.Collections.sort(have);
            int e = GL11.glGetError();
            check("no GL error left by " + what, e == 0, e);
            BackportCore.LOGGER.info("PACKFX USED {} {}", what, have);
            com.exiledradio.backportcore.client.posteffect.CoreShaders.USED.clear();
        });
    }

    private void core() {
        then(5, mc -> {
            server(mc, m -> {
                coreScene(m.getIntegratedServer().getWorld(0));
                player(m).inventory.setInventorySlotContents(0, new ItemStack(net.minecraft.init.Items.IRON_PICKAXE));
                player(m).inventory.setInventorySlotContents(1, new ItemStack(Blocks.STONE, 12));
            });
            mc.gameSettings.hideGUI = false;
            mc.gameSettings.heldItemTooltips = false;
        });
        then(60, mc -> com.exiledradio.backportcore.client.posteffect.CoreShaders.USED.clear());
        shoot("core-world");
        used("world");
        then(5, mc -> mc.player.rotationPitch = 35.0F); // the jukebox's outline
        shoot("core-outline");
        used("outline");
        then(5, mc -> mc.player.rotationPitch = -35.0F);
        shoot("core-sky");
        used("sky");
        then(5, mc -> {
            mc.player.rotationPitch = 10.0F;
            command(mc, "effect @e[type=pig] instant_health 1 0");
            command(mc, "effect @e[type=pig] instant_damage 1 0");
        });
        then(3, mc -> this.shot = "core-hurt");
        then(5, mc -> {
            mc.player.rotationYaw = -60.0F;
            mc.player.rotationPitch = 20.0F;
        });
        shoot("core-portal");
        used("portal");
        then(5, mc -> {
            mc.player.rotationYaw = 0.0F;
            mc.player.rotationPitch = 10.0F;
            command(mc, "weather rain 10000");
        });
        then(120, mc -> { });
        shoot("core-rain");
        then(5, mc -> {
            command(mc, "weather clear 10000");
            command(mc, "time set 18000");
        });
        then(80, mc -> { });
        shoot("core-night");
        used("rain and night");
        then(5, mc -> {
            command(mc, "time set 3000");
            mc.displayGuiScreen(new GuiContainerCreative(mc.player));
        });
        shoot("core-gui");
        then(5, mc -> mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu()));
        shoot("core-menu");
        used("screens");
        then(5, mc -> mc.displayGuiScreen(null));
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null || ++this.frames < 4) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        this.shot = null;
        this.frames = 0;
    }
}
