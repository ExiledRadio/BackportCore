package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.JoinShield;
import com.exiledradio.backportcore.presentation.LoadingRevision;
import com.exiledradio.backportcore.presentation.LoadingStatus;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.SpawnProgress;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenWorking;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.ViewFrustum;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 1.21.9's world-loading screen through the join, for a singleplayer world that prepared no spawn chunks (1.21.9's
 * rule; {@link SpawnProgress}'s player stage). 1.21.9's {@code LevelLoadingScreen} stays up from the server's start
 * until the player's own chunk section is ready on the client ({@code LevelLoadTracker}), the grid following the chunks
 * loading around the player. 1.12.2's {@code launchIntegratedServer} instead opens {@code GuiScreenWorking} as soon as
 * the server runs, then {@code GuiDownloadTerrain}, which closes on the player's position packet, before the server has
 * sent a chunk. So this takes {@code GuiScreenWorking}'s place, keeps {@code GuiDownloadTerrain} and the close away, and
 * draws the same frames as {@link WorldLoadingScreen} until {@code LevelLoadTracker} would let the player in:
 *
 * <ul>
 * <li>every chunk of the player's 7 by 7 that the server will send ({@link SpawnProgress#comes}: at render distance 2 and
 * 3 it never finishes the outer rows) has reached the client ({@code PrepareSpawnTask}, before 1.21.9 places the
 * player: 1.12.2's server sends a chunk only once it is populated and lit, so this is the server's "full"), and</li>
 * <li>the camera's 16 by 16 by 16 section has been built on the client ({@code isSectionCompiled}), or the camera is
 * outside the build height, the player a spectator or dead, or the section is still unbuilt 2 seconds after the
 * chunks came in ({@link #SECTION_GRACE_MS}: a renderer that builds nothing behind a screen);</li>
 * <li>or nothing has moved for 60 seconds ({@link #STALL_TIMEOUT_MS}: no new chunk of the 7 by 7 on the client and
 * none loaded on the server), or for 10 with the ground around the player there ({@link #NEAR_STALL_MS}), or 10 minutes
 * have passed since the join ({@link #MAX_WAIT_MS}), whatever else;</li>
 * <li>then 500 ms more ({@code LEVEL_LOAD_CLOSE_DELAY_MS}, as {@code doWorldLoad} makes its tracker).</li>
 * </ul>
 *
 * <p>The grid's chunks and percentage come from the server ({@link SpawnProgress}), but the close does not wait for
 * them: a server that missed chunk events, or a camera section that never got built, once kept the screen up (at 100%,
 * or at 16%) until the timeout while the player was already in the world. While the screen is up the player is not
 * ticked and takes no damage, as 1.21.4 on ({@link JoinShield}; the client's own player in {@link Events}).
 *
 * <p>No fixed 30 seconds: 1.21.9 makes the player's chunks before it places the player, so its 30 second client wait
 * only covers the client. Here the server makes them after the join, and in a large pack the first world of a game
 * session can take minutes (every mod's world generation classes load and warm up then). A fixed timeout let the
 * player in mid-generation, over the void or under water. The screen now waits as long as chunks keep coming.
 *
 * <p>It never pauses the game (the server must go on loading) and Escape does nothing, as 1.21.9's. Another screen
 * opened meanwhile (a disconnect, a death screen, a mod's) takes over as usual.
 */
@SideOnly(Side.CLIENT)
public final class JoinLoadingScreen extends GuiScreen {

    /** How long the screen waits with no chunk arriving on the client and none loading on the server. */
    public static final long STALL_TIMEOUT_MS = 60000L;
    /** The same once the 3 by 3 around the player is in: there is ground to stand on, so a missing far chunk is not worth a minute. */
    public static final long NEAR_STALL_MS = 10000L;
    /** The longest the screen stays up after the join, however the loading goes. */
    public static final long MAX_WAIT_MS = 600000L;
    /** {@code LevelLoadTracker.LEVEL_LOAD_CLOSE_DELAY_MS}, which singleplayer's {@code doWorldLoad} uses. */
    static final long CLOSE_DELAY_MS = 500L;
    /** How long the camera's section may stay unbuilt once the player's chunks are in: some renderers build nothing behind a screen. */
    static final long SECTION_GRACE_MS = 2000L;

    /** For the client self-test. */
    private static volatile int opened;
    private static volatile int framesDrawn;
    private static volatile int framesInWorld;
    private static volatile boolean timedOut;
    private static volatile boolean closedReady;
    /** True when the close went ahead without the camera's section built ({@link #SECTION_GRACE_MS}). */
    private static volatile boolean sectionGraceUsed;
    /** The client's own player's living ticks skipped while the screen was up. */
    private static volatile int playerTicksHeld;
    /** The world's sounds not played while the screen was up. */
    private static volatile int soundsHeld;
    /** At the close: the grid's center, the chunks of the player's 7 by 7 tracked, the percentage, how long it was up. */
    private static volatile ChunkPos centerAtClose;
    private static volatile int playerAreaAtClose;
    private static volatile int percentAtClose;
    /** At the close: the chunks of the 7 by 7 full, the cells drawn in all, and the cells drawn outside the square. */
    private static volatile int fullAtClose;
    private static volatile int shownAtClose;
    private static volatile int outsideAtClose;
    private static volatile long upMs;
    /**
     * For the client self-test: until this time ({@code Minecraft.getSystemTime}), the screen counts the player's chunks
     * as missing while still loading, as a slow first join does.
     */
    private static volatile long testHoldUntil;

    private static Field viewFrustum;
    private static Method renderChunkAt;
    private static boolean sectionsUnreadable;

    private final String title = I18n.format("menu.loadingLevel");
    private final long openedAt = Minecraft.getSystemTime();
    private long joinedAt = -1L;
    private long lastProgressAt = -1L;
    private int lastClientChunks = -1;
    private int lastServerChunks = -1;
    private long readyAt = -1L;
    private long chunksInAt = -1L;
    private boolean closing;

    private JoinLoadingScreen() {
    }

    public static void resetStats() {
        opened = 0;
        framesDrawn = 0;
        framesInWorld = 0;
        timedOut = false;
        closedReady = false;
        sectionGraceUsed = false;
        playerTicksHeld = 0;
        soundsHeld = 0;
        centerAtClose = null;
        playerAreaAtClose = 0;
        percentAtClose = 0;
        fullAtClose = 0;
        shownAtClose = 0;
        outsideAtClose = 0;
        upMs = 0L;
    }

    /** @return true while a singleplayer world is loading and Core's screen should stay up through the join */
    static boolean wanted(Minecraft mc) {
        return SpawnProgress.isPlayerStage() && (mc.loadingScreen instanceof WorldLoadingScreen || WorldLoadingScreen.drawnThisLoad)
                && mc.getIntegratedServer() != null
                && Presentation.loadingRevision().ordinal() >= LoadingRevision.GRID_1_14.ordinal()
                && LoadingScreens.drawer(Presentation.loadingRevision()) != null;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        // LevelLoadingScreen.shouldCloseOnEsc: false.
    }

    @Override
    public void updateScreen() {
        if (this.mc.player == null || this.mc.world == null) {
            return;
        }
        long now = Minecraft.getSystemTime();
        if (this.joinedAt < 0L) {
            // From the client's level being made (handleJoinGame).
            this.joinedAt = now;
            this.lastProgressAt = now;
        }
        if (this.readyAt < 0L) {
            boolean held = now < testHoldUntil;
            int client = this.playerChunksCount();
            int server = SpawnProgress.chunksLoaded();
            if (client > this.lastClientChunks || server != this.lastServerChunks || held) {
                // Still loading: a chunk reached the client, or the server loaded (or let go of) one.
                this.lastClientChunks = Math.max(this.lastClientChunks, client);
                this.lastServerChunks = server;
                this.lastProgressAt = now;
            }
            long patience = this.chunksWithin(1) == 9 && this.playerSectionReady() ? NEAR_STALL_MS : STALL_TIMEOUT_MS;
            boolean stalled = now > this.lastProgressAt + patience;
            if (stalled || now > this.joinedAt + MAX_WAIT_MS) {
                BackportCore.LOGGER.warn("Timed out while waiting for the client to load chunks ({} of the player's chunks in, {}), "
                        + "letting the player into the world anyway",
                        client, stalled ? "nothing loaded for " + patience / 1000L + " s" : "up " + MAX_WAIT_MS / 60000L + " min");
                timedOut = true;
                this.readyAt = now;
            } else if (!held && this.playerChunksIn()) {
                if (this.chunksInAt < 0L) {
                    this.chunksInAt = now;
                }
                boolean section = this.playerSectionReady();
                if (section || now >= this.chunksInAt + SECTION_GRACE_MS) {
                    sectionGraceUsed = !section;
                    closedReady = true;
                    this.readyAt = now;
                }
            }
        }
        if (this.readyAt >= 0L && now >= this.readyAt + CLOSE_DELAY_MS) {
            this.close();
        }
    }

    /**
     * @return true once every chunk of the 7 by 7 around the player that is to come has reached the client (or the player is a
     * spectator or dead, which 1.21.9 lets in at once)
     */
    private boolean playerChunksIn() {
        if (this.mc.player.isSpectator() || !this.mc.player.isEntityAlive()) {
            return true;
        }
        int r = SpawnProgress.PLAYER_RADIUS;
        int cx = MathHelper.floor(this.mc.player.posX) >> 4;
        int cz = MathHelper.floor(this.mc.player.posZ) >> 4;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                if (SpawnProgress.comes(x, z, 1) && !this.chunkIn(x, z)) {
                    return false;
                }
            }
        }
        return this.chunkIn(cx, cz);
    }

    /** @return how many chunks of the 7 by 7 around the player have reached the client */
    private int playerChunksCount() {
        return this.chunksWithin(SpawnProgress.PLAYER_RADIUS);
    }

    private boolean chunkIn(int x, int z) {
        Chunk chunk = this.mc.world.getChunkProvider().getLoadedChunk(x, z);
        return chunk != null && !chunk.isEmpty();
    }

    /** @return how many chunks up to r from the player's have reached the client */
    private int chunksWithin(int r) {
        int cx = MathHelper.floor(this.mc.player.posX) >> 4;
        int cz = MathHelper.floor(this.mc.player.posZ) >> 4;
        int in = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (this.chunkIn(cx + dx, cz + dz)) {
                    in++;
                }
            }
        }
        return in;
    }

    /** {@code WaitingForPlayerChunk.isReady} without the timeout. */
    private boolean playerSectionReady() {
        Entity camera = this.mc.getRenderViewEntity() != null ? this.mc.getRenderViewEntity() : this.mc.player;
        BlockPos pos = new BlockPos(camera);
        if (pos.getY() < 0 || pos.getY() >= 256 || this.mc.player.isSpectator() || !this.mc.player.isEntityAlive()) {
            return true;
        }
        if (this.mc.world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            return false;
        }
        return sectionCompiled(this.mc.renderGlobal, pos);
    }

    /**
     * 1.12.2's {@code RenderChunk} at the position has been built ({@code isSectionCompiled}). A renderer that replaces
     * 1.12.2's (Celeritas, Nothirium) has no view frustum to read: the chunk having arrived then counts.
     */
    private static boolean sectionCompiled(RenderGlobal renderGlobal, BlockPos pos) {
        if (sectionsUnreadable) {
            return true;
        }
        try {
            if (viewFrustum == null) {
                viewFrustum = ReflectionHelper.findField(RenderGlobal.class, "viewFrustum", "field_175008_n");
                renderChunkAt = ReflectionHelper.findMethod(ViewFrustum.class, "getRenderChunk", "func_178161_a", BlockPos.class);
            }
            Object frustum = viewFrustum.get(renderGlobal);
            if (frustum == null) {
                return false;
            }
            RenderChunk chunk = (RenderChunk) renderChunkAt.invoke(frustum, pos);
            return chunk == null || chunk.getCompiledChunk() != CompiledChunk.DUMMY;
        } catch (Throwable t) {
            sectionsUnreadable = true;
            BackportCore.LOGGER.debug("Loading screen: no chunk sections to read ({}); the player's chunk arriving counts", t.toString());
            return true;
        }
    }

    private void close() {
        centerAtClose = SpawnProgress.center();
        playerAreaAtClose = playerAreaTracked();
        percentAtClose = SpawnProgress.percent();
        countCells();
        upMs = Minecraft.getSystemTime() - this.openedAt;
        BackportCore.LOGGER.info("Loading screen: the player's chunks are ready after {} ms ({} of the 7 by 7 full, {} cells shown, {}%{})",
                upMs, fullAtClose, shownAtClose, percentAtClose, timedOut ? ", timed out" : sectionGraceUsed ? ", section not built" : "");
        this.closing = true;
        JoinShield.screenClosed();
        SpawnProgress.release();
        this.mc.displayGuiScreen(null);
    }

    @Override
    public void onGuiClosed() {
        // Another screen took over: the player stage is over all the same.
        JoinShield.screenClosed();
        SpawnProgress.release();
    }

    /** Counts, for the self-test, the 7 by 7's full chunks and the cells drawn in and outside the player's square. */
    private static void countCells() {
        int full = 0;
        int shown = 0;
        int outside = 0;
        int r = SpawnProgress.GRID_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                LoadingStatus s = SpawnProgress.status(dx, dz);
                if (s == null) {
                    continue;
                }
                shown++;
                int d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d > SpawnProgress.PLAYER_VIEW_RADIUS) {
                    outside++;
                }
                if (d <= SpawnProgress.PLAYER_RADIUS && s == LoadingStatus.FULL) {
                    full++;
                }
            }
        }
        fullAtClose = full;
        shownAtClose = shown;
        outsideAtClose = outside;
    }

    /** @return how many of the 7 by 7 around the grid's center have loaded */
    static int playerAreaTracked() {
        int r = SpawnProgress.PLAYER_RADIUS;
        int tracked = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (SpawnProgress.status(dx, dz) != null) {
                    tracked++;
                }
            }
        }
        return tracked;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        LoadingScreens.Drawer drawer = LoadingScreens.drawer(Presentation.loadingRevision());
        if (drawer == null) {
            drawDefaultBackground();
            return;
        }
        LoadingScreens.Frame frame = LoadingScreens.frame(this.title, "");
        drawer.draw(this.mc, this.width, this.height, frame);
        WorldLoadingScreen.countFrame(frame);
        framesDrawn++;
        if (this.mc.world != null) {
            framesInWorld++;
        }
    }

    /** Registered on Forge's event bus by Core's client. */
    public static final class Events {

        @SubscribeEvent(priority = EventPriority.LOW)
        public void onOpen(GuiOpenEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            GuiScreen gui = event.getGui();
            GuiScreen current = mc.currentScreen;
            if (current instanceof JoinLoadingScreen && !((JoinLoadingScreen) current).closing) {
                // handleJoinGame's "Loading terrain..." and handlePlayerPosLook's close: 1.21.9's screen stays.
                if (gui == null || gui instanceof GuiDownloadTerrain) {
                    event.setCanceled(true);
                }
                return;
            }
            if (gui != null && gui.getClass() == GuiScreenWorking.class && wanted(mc)) {
                opened++;
                BackportCore.LOGGER.info("Loading screen: no spawn chunks prepared, so it stays up through the join (1.21.9)");
                JoinShield.screenOpened();
                event.setGui(new JoinLoadingScreen());
            }
        }

        /**
         * The world is not heard before it is seen: 1.21.9 places the player once the chunks are there, so nothing is
         * sent to hear until then. Music and the menus' clicks go on.
         */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onSound(PlaySoundEvent event) {
            if (!(Minecraft.getMinecraft().currentScreen instanceof JoinLoadingScreen) || event.getSound() == null) {
                return;
            }
            SoundCategory category = event.getSound().getCategory();
            if (category != SoundCategory.MASTER && category != SoundCategory.MUSIC) {
                event.setResultSound(null);
                soundsHeld++;
            }
        }

        /** 1.21.4 on: the client does not tick its player until the level has loaded (the server side is {@link JoinShield}). */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null && event.getEntityLiving() == mc.player && mc.currentScreen instanceof JoinLoadingScreen) {
                event.setCanceled(true);
                playerTicksHeld++;
            }
        }
    }

    /** For Core's self-tests: {@link #opened}. */
    public static int openedForTests() {
        return opened;
    }

    /** For Core's self-tests: {@link #framesDrawn}. */
    public static int framesDrawnForTests() {
        return framesDrawn;
    }

    /** For Core's self-tests: {@link #framesInWorld}. */
    public static int framesInWorldForTests() {
        return framesInWorld;
    }

    /** For Core's self-tests: {@link #timedOut}. */
    public static boolean timedOutForTests() {
        return timedOut;
    }

    /** For Core's self-tests: {@link #closedReady}. */
    public static boolean closedReadyForTests() {
        return closedReady;
    }

    /** For Core's self-tests: {@link #sectionGraceUsed}. */
    public static boolean sectionGraceUsedForTests() {
        return sectionGraceUsed;
    }

    /** For Core's self-tests: {@link #playerTicksHeld}. */
    public static int playerTicksHeldForTests() {
        return playerTicksHeld;
    }

    /** For Core's self-tests: {@link #soundsHeld}. */
    public static int soundsHeldForTests() {
        return soundsHeld;
    }

    /** For Core's self-tests: {@link #centerAtClose}. */
    public static ChunkPos centerAtCloseForTests() {
        return centerAtClose;
    }

    /** For Core's self-tests: {@link #playerAreaAtClose}. */
    public static int playerAreaAtCloseForTests() {
        return playerAreaAtClose;
    }

    /** For Core's self-tests: {@link #percentAtClose}. */
    public static int percentAtCloseForTests() {
        return percentAtClose;
    }

    /** For Core's self-tests: {@link #fullAtClose}. */
    public static int fullAtCloseForTests() {
        return fullAtClose;
    }

    /** For Core's self-tests: {@link #shownAtClose}. */
    public static int shownAtCloseForTests() {
        return shownAtClose;
    }

    /** For Core's self-tests: {@link #outsideAtClose}. */
    public static int outsideAtCloseForTests() {
        return outsideAtClose;
    }

    /** For Core's self-tests: {@link #upMs}. */
    public static long upMsForTests() {
        return upMs;
    }

    /** For Core's self-tests: {@link #testHoldUntil}. */
    public static void holdUntilForTests(long value) {
        testHoldUntil = value;
    }
}
