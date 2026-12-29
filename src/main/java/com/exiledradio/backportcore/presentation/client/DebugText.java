package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.OrderedSteps;

import com.exiledradio.backportcore.terrain.WorldHeights;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * One ordered pipeline for the debug screen's (F3) text, as {@link FogPipeline} is for the fog: each version's
 * edits to the left and right columns run in version order, each seeing the lines as vanilla and the versions
 * before left them (1.13 adds "Targeted Block", 1.15 drops "chunk updates", 1.16 adds the mob spawning line and
 * the block's coordinates), so two backports never fight over a line.
 *
 * <p>A backport adds its version's step from client code:
 * <pre>{@code
 * DebugText.add("1.15", "no chunk updates", lines -> lines.replaceLeft(1, s -> s.replaceFirst(" \\(\\d+ chunk updates\\)", "")));
 * }</pre>
 * It runs on Forge's {@code RenderGameOverlayEvent.Text} (no patch) at the highest priority, before other mods
 * add their own lines, and only while the debug screen shows.
 */
@SideOnly(Side.CLIENT)
public final class DebugText {

    /** One version's edit of the debug text. */
    public interface Step {
        void edit(Lines lines);
    }

    /** The two columns, as vanilla's {@code GuiOverlayDebug} wrote them, for the steps to change in place. */
    public static final class Lines {
        public final List<String> left;
        public final List<String> right;
        public final Minecraft mc;
        public final float partialTicks;

        public Lines(List<String> left, List<String> right, Minecraft mc, float partialTicks) {
            this.left = left;
            this.right = right;
            this.mc = mc;
            this.partialTicks = partialTicks;
        }

        /** @return the index of the first line of {@code column} starting with {@code prefix}, or -1 */
        public static int find(List<String> column, String prefix) {
            for (int i = 0; i < column.size(); i++) {
                String s = column.get(i);
                if (s != null && s.startsWith(prefix)) {
                    return i;
                }
            }
            return -1;
        }

        /** Replaces line {@code i} of the left column, if there is one. */
        public void replaceLeft(int i, UnaryOperator<String> change) {
            if (i >= 0 && i < this.left.size() && this.left.get(i) != null) {
                this.left.set(i, change.apply(this.left.get(i)));
            }
        }
    }

    private static final OrderedSteps<Step> STEPS = new OrderedSteps<Step>(LookArea.DEBUG);
    /** For the client self-test: frames edited. */
    private static volatile int frames;

    private DebugText() {
    }

    /** Adds a step of {@code version}; steps run oldest version first, then in the order added. */
    public static void add(String version, String name, Step step) {
        STEPS.add(version, name, step);
    }

    public static OrderedSteps<Step> steps() {
        return STEPS;
    }

    /** Runs every step at the newest installed version over these columns. */
    public static void apply(Lines lines) {
        insideWorld(lines);
        for (Step s : STEPS.steps()) {
            s.edit(lines);
        }
    }

    /**
     * 1.12.2 writes "Outside of world..." below y 0 and from y 256 up, in a taller world (Caves &amp; Cliffs' -64 to 320)
     * too. There, its own biome, light and difficulty lines instead, for the steps to change as anywhere else.
     */
    static void insideWorld(Lines lines) {
        int at = Lines.find(lines.left, "Outside of world");
        Entity e = lines.mc.getRenderViewEntity();
        if (at < 0 || e == null || lines.mc.world == null) {
            return;
        }
        World world = lines.mc.world;
        BlockPos pos = new BlockPos(e.posX, e.getEntityBoundingBox().minY, e.posZ);
        if (pos.getY() < WorldHeights.minY(world) || pos.getY() >= WorldHeights.maxYExclusive(world) || !world.isBlockLoaded(pos)) {
            return;
        }
        Chunk chunk = world.getChunk(pos);
        if (chunk.isEmpty()) {
            lines.left.set(at, "Waiting for chunk...");
            return;
        }
        DifficultyInstance d = world.getDifficultyForLocation(pos);
        if (lines.mc.isIntegratedServerRunning() && lines.mc.getIntegratedServer() != null && lines.mc.player != null) {
            EntityPlayerMP p = lines.mc.getIntegratedServer().getPlayerList().getPlayerByUUID(lines.mc.player.getUniqueID());
            if (p != null) {
                d = p.world.getDifficultyForLocation(new BlockPos(p));
            }
        }
        lines.left.set(at, "Biome: " + chunk.getBiome(pos, world.getBiomeProvider()).getBiomeName());
        lines.left.add(at + 1, "Light: " + chunk.getLightSubtracted(pos, 0) + " (" + chunk.getLightFor(EnumSkyBlock.SKY, pos) + " sky, "
                + chunk.getLightFor(EnumSkyBlock.BLOCK, pos) + " block)");
        lines.left.add(at + 2, String.format("Local Difficulty: %.2f // %.2f (Day %d)", d.getAdditionalDifficulty(),
                d.getClampedAdditionalDifficulty(), world.getWorldTime() / 24000L));
    }

    /** Forge's handler; registered by Core's client init. */
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onText(RenderGameOverlayEvent.Text event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.gameSettings.showDebugInfo) {
                apply(new Lines(event.getLeft(), event.getRight(), mc, event.getPartialTicks()));
                frames++;
            }
            // 1.21.9: only the parts that are on (and the Always ones with F3 hidden), before other mods add theirs.
            if (DebugEntries.active()) {
                DebugScreen.text(event);
            }
        }
    }

    /** For Core's self-tests: {@link #frames}. */
    public static int framesForTests() {
        return frames;
    }
}
