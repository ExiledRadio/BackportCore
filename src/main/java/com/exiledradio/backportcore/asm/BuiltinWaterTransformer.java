package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Patches P106 to P118 (docs/PATCHES.md): Backport Core's built-in waterlogging, only when Fluidlogged API is not
 * installed (with it, Fluidlogged API does the waterlogging and nothing here is applied). Every hook answers as
 * unpatched until the built-in waterlogging starts ({@code waterlog.builtin.BuiltinWater.active()}), so turning the
 * setting off leaves vanilla's behavior.
 * <ul>
 *   <li>P106 the fluid view: in {@code BlockLiquid}, {@code BlockDynamicLiquid}, {@code BlockStaticLiquid}, {@code
 *       BlockFluidRenderer}, {@code BlockFarmland.hasWater}, {@code BlockReed.canPlaceBlockAt}, {@code
 *       BlockConcretePowder.tryTouchWater}, {@code BlockLilyPad.canBlockStay}, {@code ItemLilyPad} and {@code
 *       ItemGlassBottle.onItemRightClick} and {@code BlockSponge.absorb}, each {@code getBlockState} reads kept water
 *       as still water ({@code WaterHooks.view}).</li>
 *   <li>P107 {@code World.setBlockState}: head ({@code beforeSet}) and every return ({@code afterSet}).</li>
 *   <li>P107b {@code WorldClient.invalidateRegionAndSetBlock}: head ({@code serverSets}), so the client tells the
 *       server's blocks from its own player's.</li>
 *   <li>P107c {@code ForgeHooks.onBlockBreakEvent}: the state of its first packet ({@code brokenState}) and after it
 *       ({@code toldBroken}).</li>
 *   <li>P108 {@code Block}: heads of Forge's {@code isEntityInsideMaterial}, {@code isAABBInsideMaterial}, {@code
 *       isAABBInsideLiquid}, {@code getBlockLiquidHeight}, {@code getStateAtViewpoint} and vanilla's {@code
 *       modifyAcceleration}.</li>
 *   <li>P109 every class declaring {@code canRenderInLayer(IBlockState, BlockRenderLayer)}: head ({@code
 *       extraLayer}).</li>
 *   <li>P110 {@code BlockRendererDispatcher.renderBlock}: head ({@code WaterRender.renderBlock}).</li>
 *   <li>P111 {@code BlockLiquid.shouldSideBeRendered}: head ({@code WaterRender.liquidSide}).</li>
 *   <li>P112 {@code RenderChunk.rebuildChunk}: its {@code getRenderType} checks ({@code WaterRender.renderType}).</li>
 *   <li>P118 {@code BlockDynamicLiquid.updateTick}: marks the ticking liquid's position, so {@code WaterHooks.view} hides
 *   kept water whose face toward it is closed (a closed trapdoor's bottom, 26.3's {@code canPassThroughWall}), and
 *   clears it on every return and anything thrown.</li>
 *   <li>P113 {@code BlockSponge.absorb}: its {@code setBlockState} ({@code WaterHooks.spongeSet}).</li>
 *   <li>P115 {@code SwimNodeProcessor}, {@code WalkNodeProcessor}: their block reads see the water kept in a block
 *   with no collision box (kelp, seagrass) as water ({@code WaterHooks.pathView}), as 26.3's node evaluators read
 *   the fluid.</li>
 *   <li>P116 {@code BlockDynamicLiquid.isBlocked}: flowing water does not wash away a block that can hold water
 *   ({@code WaterHooks.blocksFlow}), as 26.3's water never replaces a waterloggable block.</li>
 *   <li>P117 the light engine's reads of a block's opacity in {@code World} and {@code Chunk}: a block keeping water
 *   dims light at least as water does ({@code WaterHooks.lightOpacity}, {@code chunkOpacity}); the block's own
 *   {@code getLightOpacity} answers as before. P117c: the same read in Phosphor's and Alfheim's {@code
 *   LightingEngine.getPosOpacity}, when installed.</li>
 *   <li>P114 {@code BlockPistonBase.doMove}: its {@code setBlockState} calls ({@code WaterHooks.pistonSet}), so a
 *       pushed block carries its water.</li>
 * </ul>
 */
public final class BuiltinWaterTransformer implements IClassTransformer {

    private static final String HOOKS = "com/exiledradio/backportcore/waterlog/builtin/WaterHooks";
    private static final String CLIENT = "com/exiledradio/backportcore/waterlog/builtin/client/WaterRender";
    private static final String FLUIDLOGGED = "git/jbredwards/fluidlogged_api/api/block/IFluidloggable.class";

    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
    private static final String POS = "Lnet/minecraft/util/math/BlockPos;";
    private static final String ACCESS = "Lnet/minecraft/world/IBlockAccess;";
    private static final String WORLD = "Lnet/minecraft/world/World;";
    private static final String GET_STATE = "(" + POS + ")" + STATE;
    private static final String SET_STATE = "(" + POS + STATE + "I)Z";
    private static final String LAYER_DESC = "(" + STATE + "Lnet/minecraft/util/BlockRenderLayer;)Z";
    private static final byte[] LAYER_NAME = "canRenderInLayer".getBytes(StandardCharsets.UTF_8);

    private static Boolean off;

    static synchronized boolean off() {
        if (off == null) {
            off = Launch.classLoader != null && Launch.classLoader.findResource(FLUIDLOGGED) != null;
            Asm.LOG.info("P106-P114 built-in waterlogging: {}.", off ? "Fluidlogged API installed, not applied" : "applied");
            if (off) {
                for (String p : new String[] {"P106", "P107", "P108", "P109", "P110", "P111", "P112", "P113", "P114"}) {
                    Asm.STATE.put(p, "Fluidlogged API installed");
                }
            }
        }
        return off;
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        switch (transformedName) {
            case "net.minecraft.block.BlockLiquid":
            case "net.minecraft.block.BlockDynamicLiquid":
            case "net.minecraft.block.BlockStaticLiquid":
            case "net.minecraft.client.renderer.BlockFluidRenderer":
            case "net.minecraft.block.BlockFarmland":
            case "net.minecraft.block.BlockReed":
            case "net.minecraft.block.BlockConcretePowder":
            case "net.minecraft.block.BlockLilyPad":
            case "net.minecraft.item.ItemLilyPad":
            case "net.minecraft.item.ItemGlassBottle":
            case "net.minecraft.block.BlockSponge":
            case "net.minecraft.world.World":
            case "net.minecraft.client.multiplayer.WorldClient":
            case "net.minecraftforge.common.ForgeHooks":
            case "net.minecraft.block.Block":
            case "net.minecraft.client.renderer.BlockRendererDispatcher":
            case "net.minecraft.client.renderer.chunk.RenderChunk":
            case "net.minecraft.block.BlockPistonBase":
            case "net.minecraft.pathfinding.SwimNodeProcessor":
            case "net.minecraft.pathfinding.WalkNodeProcessor":
            case "net.minecraft.world.chunk.Chunk":
            case "me.jellysquid.mods.phosphor.mod.world.lighting.LightingEngine":
            case "dev.redstudio.alfheim.lighting.LightingEngine":
                if (off()) {
                    return basicClass;
                }
                return patch(transformedName, basicClass);
            default:
                if (transformedName.startsWith("com.exiledradio.backportcore.asm.") || !contains(basicClass, LAYER_NAME)
                        || off()) {
                    return basicClass;
                }
                return layers(transformedName, basicClass);
        }
    }

    /** Patches one of the classes {@link #transform} names: each step's doc says which patch it is. */
    private static byte[] patch(String className, byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        switch (className) {
            case "net.minecraft.block.BlockLiquid": {
                int reads = liquidViews(node);
                liquidSides(node);
                return viewed(className, node, reads);
            }
            case "net.minecraft.block.BlockDynamicLiquid":
                blockedFlow(node);
                tickingLiquid(node);
                return viewed(className, node, flowViews(node));
            case "net.minecraft.block.BlockStaticLiquid":
                return viewed(className, node, flowViews(node));
            case "net.minecraft.client.renderer.BlockFluidRenderer":
                return viewed(className, node, rendererViews(node));
            case "net.minecraft.block.BlockFarmland":
                return viewed(className, node, viewsIn(node, "hasWater", "func_176530_e"));
            case "net.minecraft.block.BlockReed":
                return viewed(className, node, viewsIn(node, "canPlaceBlockAt", "func_176196_c"));
            case "net.minecraft.block.BlockConcretePowder":
                return viewed(className, node, viewsIn(node, "tryTouchWater", "func_192425_e"));
            case "net.minecraft.block.BlockLilyPad":
                return viewed(className, node, viewsIn(node, "canBlockStay", "func_180671_f"));
            case "net.minecraft.item.ItemLilyPad":
            case "net.minecraft.item.ItemGlassBottle":
                return viewed(className, node, viewsIn(node, "onItemRightClick", "func_77659_a"));
            case "net.minecraft.block.BlockSponge":
                return viewed(className, node, spongeViews(node));
            case "net.minecraft.block.BlockPistonBase":
                return pushedWater(node) ? Asm.write(node) : bytes;
            case "net.minecraft.pathfinding.SwimNodeProcessor":
            case "net.minecraft.pathfinding.WalkNodeProcessor":
                return pathViews(className, node) ? Asm.write(node) : bytes;
            case "me.jellysquid.mods.phosphor.mod.world.lighting.LightingEngine":
            case "dev.redstudio.alfheim.lighting.LightingEngine":
                return engineOpacity(className, node) ? Asm.write(node) : bytes;
            case "net.minecraft.world.chunk.Chunk":
                return columnOpacity(node) ? Asm.write(node) : bytes;
            case "net.minecraft.world.World":
                return keptWithBlocks(node) ? Asm.write(node) : bytes;
            case "net.minecraftforge.common.ForgeHooks":
                return brokenBlocks(node) ? Asm.write(node) : bytes;
            case "net.minecraft.client.multiplayer.WorldClient":
                return clientBlocks(node) ? Asm.write(node) : bytes;
            case "net.minecraft.block.Block":
                waterQuestions(node);
                layerHead(node, className);
                return Asm.write(node);
            case "net.minecraft.client.renderer.BlockRendererDispatcher":
                return drawnWater(node) ? Asm.write(node) : bytes;
            case "net.minecraft.client.renderer.chunk.RenderChunk":
                return blocksWithoutModel(node) ? Asm.write(node) : bytes;
            default:
                return bytes;
        }
    }

    /** P106's end: logs how many reads of the class now see kept water. */
    private static byte[] viewed(String className, ClassNode node, int reads) {
        if (reads > 0) {
            Asm.applied("P106", "the fluid view (" + className + ", " + reads + " reads)");
        }
        return Asm.write(node);
    }

    /** P106 in {@code BlockLiquid}: every read, with the block that asks except in {@code checkForMixing}. */
    private static int liquidViews(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            boolean mixing = named(m.name, "checkForMixing", "func_176365_e");
            n += views(m, (m.access & Opcodes.ACC_STATIC) == 0 && !mixing);
        }
        return n;
    }

    /** P111 {@code BlockLiquid.shouldSideBeRendered}: the faces of kept water. */
    private static void liquidSides(ClassNode node) {
        MethodNode side = Asm.method(node, "shouldSideBeRendered", "func_176225_a",
                "(" + STATE + ACCESS + POS + "Lnet/minecraft/util/EnumFacing;)Z");
        if (side != null) {
            headInt(side, CLIENT, "liquidSide", "(" + STATE + ACCESS + POS + "Lnet/minecraft/util/EnumFacing;)I", 1, 2, 3, 4);
            Asm.applied("P111", "kept water's faces (BlockLiquid.shouldSideBeRendered)");
        } else if (FMLLaunchHandler.side().isServer()) {
            // The method only draws: Forge has taken it out of a dedicated server's class, so nothing is wrong there.
            Asm.STATE.put("P111", "no shouldSideBeRendered (a dedicated server)");
        } else {
            Asm.skipped("P111", "kept water's faces", "shouldSideBeRendered not found");
        }
    }

    /** P116 {@code BlockDynamicLiquid.isBlocked}: a block that can hold water stops flowing water. */
    private static void blockedFlow(ClassNode node) {
        MethodNode blocked = Asm.method(node, "isBlocked", "func_176372_g", "(" + WORLD + POS + STATE + ")Z");
        if (blocked != null) {
            headInt(blocked, HOOKS, "blocksFlow", "(Lnet/minecraft/block/Block;" + STATE + ")I", 0, 3);
            Asm.applied("P116", "flowing water stops at blocks that can hold water (BlockDynamicLiquid.isBlocked)");
        } else {
            Asm.skipped("P116", "flowing water stops at blocks that can hold water", "isBlocked not found");
        }
    }

    /** P118 {@code BlockDynamicLiquid.updateTick}: marks the liquid that ticks, until the method ends in any way. */
    private static void tickingLiquid(ClassNode node) {
        MethodNode tick = Asm.method(node, "updateTick", "func_180650_b",
                "(" + WORLD + POS + STATE + "Ljava/util/Random;)V");
        if (tick != null) {
            markTicking(tick);
            Asm.applied("P118", "flowing water does not see kept water through a closed face (BlockDynamicLiquid.updateTick)");
        } else {
            Asm.skipped("P118", "flowing water does not see kept water through a closed face", "updateTick not found");
        }
    }

    /** From the head of an {@code updateTick} (its position is local 2) to its end, returned or thrown: {@code enterLiquid}, {@code leaveLiquid}. */
    static void markTicking(MethodNode tick) {
        // The liquid ticking here, for WaterHooks.view: kept water behind a closed face is not its neighbor.
        LabelNode start = new LabelNode();
        LabelNode end = new LabelNode();
        LabelNode handler = new LabelNode();
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "enterLiquid", "(" + POS + ")V", false));
        head.add(start);
        tick.instructions.insert(head);
        for (AbstractInsnNode insn : tick.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                tick.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "leaveLiquid", "()V", false));
            }
        }
        // try/finally: anything thrown out of the tick leaves too (and is rethrown), so no stale
        // position is left for later views on this thread. The handler needs no locals.
        InsnList tail = new InsnList();
        tail.add(end);
        tail.add(handler);
        tail.add(new FrameNode(Opcodes.F_FULL, 0, new Object[0], 1, new Object[] {"java/lang/Throwable"}));
        tail.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "leaveLiquid", "()V", false));
        tail.add(new InsnNode(Opcodes.ATHROW));
        tick.instructions.add(tail);
        tick.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, null));
    }

    /** P106 in {@code BlockDynamicLiquid} and {@code BlockStaticLiquid}: every read, with the block that asks. */
    private static int flowViews(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            n += views(m, (m.access & Opcodes.ACC_STATIC) == 0);
        }
        return n;
    }

    /** P106 in {@code BlockFluidRenderer}: every read, with the fluid that is drawn. */
    private static int rendererViews(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            n += fluidViews(m);
        }
        return n;
    }

    /** P106 and P113 in {@code BlockSponge.absorb}: a sponge sees kept water and drains it. */
    private static int spongeViews(ClassNode node) {
        int n = 0;
        int s = 0;
        for (MethodNode m : node.methods) {
            if (named(m.name, "absorb", "func_176312_d")) {
                // spongeView: kept water reads as water once WaterloggingEvent.Drain (SPONGE) allows it
                n += views(m, "spongeView");
                s += swapSet(m, "spongeSet");
            }
        }
        if (s > 0) {
            Asm.applied("P113", "sponges drain kept water (BlockSponge.absorb)");
        } else {
            Asm.skipped("P113", "sponges drain kept water", "no setBlockState in absorb");
        }
        return n;
    }

    /** P114 {@code BlockPistonBase.doMove}: a pushed block carries its water. */
    private static boolean pushedWater(ClassNode node) {
        int s = 0;
        for (MethodNode m : node.methods) {
            if (named(m.name, "doMove", "func_176319_a")) {
                s += swapSet(m, "pistonSet");
            }
        }
        if (s > 0) {
            Asm.applied("P114", "pushed blocks carry their water (BlockPistonBase.doMove)");
            return true;
        }
        Asm.skipped("P114", "pushed blocks carry their water", "no setBlockState in doMove");
        return false;
    }

    /** P115 the path finders' reads: water kept in a block without a collision box is water. */
    private static boolean pathViews(String className, ClassNode node) {
        int p = 0;
        for (MethodNode m : node.methods) {
            p += views(m, "pathView");
        }
        if (p > 0) {
            Asm.applied("P115", "mobs path through water kept in open blocks (" + className + ", " + p + " reads)");
            return true;
        }
        Asm.skipped("P115", "mobs path through kept water", "no getBlockState in " + className);
        return false;
    }

    /** P117c Phosphor's and Alfheim's {@code LightingEngine}, which replaces {@code World}'s light reads. */
    private static boolean engineOpacity(String className, ClassNode node) {
        // Phosphor's and Alfheim's light engines replace World's: their one opacity read, getPosOpacity.
        int sw = swapOpacity(node);
        if (sw > 0) {
            Asm.applied("P117c", "kept water dims light (" + className + ", " + sw + " reads)");
            return true;
        }
        Asm.skipped("P117c", "kept water dims light", "no getLightOpacity(world, pos) in " + className);
        return false;
    }

    /** P117b {@code Chunk.getBlockLightOpacity}: sky light down a column. */
    private static boolean columnOpacity(ClassNode node) {
        MethodNode op = Asm.method(node, "getBlockLightOpacity", "func_150808_b", "(III)I");
        if (op == null) {
            Asm.skipped("P117b", "kept water dims sky light down a column", "Chunk.getBlockLightOpacity(III) not found");
            return false;
        }
        for (AbstractInsnNode insn : op.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new VarInsnNode(Opcodes.ILOAD, 1));
                call.add(new VarInsnNode(Opcodes.ILOAD, 2));
                call.add(new VarInsnNode(Opcodes.ILOAD, 3));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "chunkOpacity", "(ILnet/minecraft/world/chunk/Chunk;III)I", false));
                op.instructions.insertBefore(insn, call);
            }
        }
        int sw = swapOpacity(node);
        Asm.applied("P117b", "kept water dims sky light down a column (Chunk.getBlockLightOpacity, " + sw + " reads)");
        return true;
    }

    /** P107 {@code World.setBlockState}, and P117, the light reads of {@code World}. */
    private static boolean keptWithBlocks(ClassNode node) {
        MethodNode set = Asm.method(node, "setBlockState", "func_180501_a", SET_STATE);
        if (set == null) {
            Asm.skipped("P107", "water kept with blocks (World.setBlockState)", "not found");
            return false;
        }
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new VarInsnNode(Opcodes.ILOAD, 3));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "beforeSet", "(" + WORLD + POS + STATE + "I)" + STATE, false));
        head.add(new VarInsnNode(Opcodes.ASTORE, 2));
        // After Caves & Cliffs Backport's ore remap (OreHeights.setBlockPos and placedState, inserted at the same
        // head), when it ran first: the water is kept or dropped where the block really goes. Read before the remap,
        // an ore moved down (or dropped) took the water of the seagrass at its first position, and the seagrass stayed dry.
        AbstractInsnNode remap = null;
        for (AbstractInsnNode insn : set.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/ores/OreHeights")
                    && ((MethodInsnNode) insn).name.equals("placedState")) {
                remap = insn.getNext();
                break;
            }
        }
        if (remap != null && remap.getOpcode() == Opcodes.ASTORE) {
            set.instructions.insert(remap, head);
        } else {
            set.instructions.insert(head);
        }
        for (AbstractInsnNode insn : set.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                InsnList after = new InsnList();
                after.add(new VarInsnNode(Opcodes.ALOAD, 0));
                after.add(new VarInsnNode(Opcodes.ALOAD, 1));
                after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "afterSet", "(" + WORLD + POS + ")V", false));
                set.instructions.insertBefore(insn, after);
            }
        }
        Asm.applied("P107", "water kept with blocks (World.setBlockState)");
        int sw = swapOpacity(node);
        if (sw > 0) {
            Asm.applied("P117", "kept water dims light (World's light reads, " + sw + ")");
        } else {
            Asm.skipped("P117", "kept water dims light", "no getLightOpacity(world, pos) in World");
        }
        return true;
    }

    /** P107c {@code ForgeHooks.onBlockBreakEvent}: its first packet shows the water a broken block leaves. */
    private static boolean brokenBlocks(ClassNode node) {
        String player = "Lnet/minecraft/entity/player/EntityPlayerMP;";
        MethodNode broken = Asm.method(node, "onBlockBreakEvent", "onBlockBreakEvent",
                "(" + WORLD + "Lnet/minecraft/world/GameType;" + player + POS + ")I");
        AbstractInsnNode put = null;
        AbstractInsnNode sent = null;
        for (AbstractInsnNode insn : broken == null ? new AbstractInsnNode[0] : broken.instructions.toArray()) {
            if (put == null && insn.getOpcode() == Opcodes.PUTFIELD
                    && ((FieldInsnNode) insn).owner.equals("net/minecraft/network/play/server/SPacketBlockChange")) {
                put = insn;
            } else if (put != null && insn instanceof MethodInsnNode
                    && Asm.named(((MethodInsnNode) insn).name, "sendPacket", "func_147359_a")) {
                sent = insn;
                break;
            }
        }
        if (sent == null) {
            Asm.skipped("P107c", "a broken block leaves its water at once", "onBlockBreakEvent's first packet not found");
            return false;
        }
        InsnList state = new InsnList();
        state.add(new VarInsnNode(Opcodes.ALOAD, 0));
        state.add(new VarInsnNode(Opcodes.ALOAD, 3));
        state.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "brokenState", "(" + STATE + WORLD + POS + ")" + STATE, false));
        broken.instructions.insertBefore(put, state);
        InsnList told = new InsnList();
        told.add(new VarInsnNode(Opcodes.ALOAD, 0));
        told.add(new VarInsnNode(Opcodes.ALOAD, 2));
        told.add(new VarInsnNode(Opcodes.ALOAD, 3));
        told.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "toldBroken", "(" + WORLD + player + POS + ")V", false));
        broken.instructions.insert(sent, told);
        Asm.applied("P107c", "a broken block leaves its water at once");
        return true;
    }

    /** P107b {@code WorldClient.invalidateRegionAndSetBlock}: tells the server's blocks from the player's own. */
    private static boolean clientBlocks(ClassNode node) {
        MethodNode set = Asm.method(node, "invalidateRegionAndSetBlock", "func_180503_b", "(" + POS + STATE + ")Z");
        if (set == null) {
            Asm.skipped("P107b", "the client's own blocks keep their water at once", "invalidateRegionAndSetBlock not found");
            return false;
        }
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "serverSets", "(" + WORLD + POS + ")V", false));
        set.instructions.insert(head);
        Asm.applied("P107b", "the client's own blocks keep their water at once");
        return true;
    }

    /** P108 {@code Block}'s questions about water: who is inside, how high it stands, where it pushes. */
    private static void waterQuestions(ClassNode node) {
        int h = 0;
        String entity = "Lnet/minecraft/entity/Entity;";
        String material = "Lnet/minecraft/block/material/Material;";
        String box = "Lnet/minecraft/util/math/AxisAlignedBB;";
        String vec = "Lnet/minecraft/util/math/Vec3d;";
        MethodNode m = Asm.method(node, "isEntityInsideMaterial", "isEntityInsideMaterial",
                "(" + ACCESS + POS + STATE + entity + "D" + material + "Z)Ljava/lang/Boolean;");
        if (m != null) {
            InsnList args = new InsnList();
            args.add(new VarInsnNode(Opcodes.ALOAD, 0));
            args.add(new VarInsnNode(Opcodes.ALOAD, 1));
            args.add(new VarInsnNode(Opcodes.ALOAD, 2));
            args.add(new VarInsnNode(Opcodes.ALOAD, 7));
            args.add(new VarInsnNode(Opcodes.DLOAD, 5));
            args.add(new VarInsnNode(Opcodes.ILOAD, 8));
            headObject(m, args, "entityInside", "(Lnet/minecraft/block/Block;" + ACCESS + POS + material + "DZ)Ljava/lang/Boolean;",
                    "java/lang/Boolean", Opcodes.ARETURN);
            h++;
        }
        m = Asm.method(node, "isAABBInsideMaterial", "isAABBInsideMaterial", "(" + WORLD + POS + box + material + ")Ljava/lang/Boolean;");
        if (m != null) {
            headObject(m, loads(0, 1, 2, 3, 4), "boxInside", "(Lnet/minecraft/block/Block;" + WORLD + POS + box + material
                    + ")Ljava/lang/Boolean;", "java/lang/Boolean", Opcodes.ARETURN);
            h++;
        }
        m = Asm.method(node, "isAABBInsideLiquid", "isAABBInsideLiquid", "(" + WORLD + POS + box + ")Ljava/lang/Boolean;");
        if (m != null) {
            headObject(m, loads(0, 1, 2, 3), "boxInsideLiquid", "(Lnet/minecraft/block/Block;" + WORLD + POS + box
                    + ")Ljava/lang/Boolean;", "java/lang/Boolean", Opcodes.ARETURN);
            h++;
        }
        m = Asm.method(node, "getBlockLiquidHeight", "getBlockLiquidHeight", "(" + WORLD + POS + STATE + material + ")F");
        if (m != null) {
            headObject(m, loads(0, 1, 2, 4), "liquidHeight", "(Lnet/minecraft/block/Block;" + WORLD + POS + material
                    + ")Ljava/lang/Float;", "java/lang/Float", Opcodes.FRETURN);
            h++;
        }
        m = Asm.method(node, "modifyAcceleration", "func_176197_a", "(" + WORLD + POS + entity + vec + ")" + vec);
        if (m != null) {
            headObject(m, loads(0, 1, 2, 3, 4), "acceleration", "(Lnet/minecraft/block/Block;" + WORLD + POS + entity + vec
                    + ")" + vec, "net/minecraft/util/math/Vec3d", Opcodes.ARETURN);
            h++;
        }
        m = Asm.method(node, "getStateAtViewpoint", "getStateAtViewpoint", "(" + STATE + ACCESS + POS + vec + ")" + STATE);
        if (m != null) {
            headObject(m, loads(0, 1, 2, 3, 4), "viewpoint", "(Lnet/minecraft/block/Block;" + STATE + ACCESS + POS + vec
                    + ")" + STATE, "net/minecraft/block/state/IBlockState", Opcodes.ARETURN);
            h++;
        }
        if (h == 6) {
            Asm.applied("P108", "entities in kept water (Block's water questions)");
        } else {
            Asm.skipped("P108", "entities in kept water", "found " + h + " of 6 methods");
        }
    }

    /** P110 {@code BlockRendererDispatcher.renderBlock}: draws the kept water. */
    private static boolean drawnWater(ClassNode node) {
        MethodNode m = Asm.method(node, "renderBlock", "func_175018_a",
                "(" + STATE + POS + ACCESS + "Lnet/minecraft/client/renderer/BufferBuilder;)Z");
        if (m == null) {
            Asm.skipped("P110", "kept water drawn (BlockRendererDispatcher.renderBlock)", "not found");
            return false;
        }
        headInt(m, CLIENT, "renderBlock", "(Lnet/minecraft/client/renderer/BlockRendererDispatcher;" + STATE + POS + ACCESS
                + "Lnet/minecraft/client/renderer/BufferBuilder;)I", 0, 1, 2, 3, 4);
        Asm.applied("P110", "kept water drawn (BlockRendererDispatcher.renderBlock)");
        return true;
    }

    /** P112 {@code RenderChunk.rebuildChunk}: kept water is drawn for a block without a model too. */
    private static boolean blocksWithoutModel(ClassNode node) {
        int c = 0;
        for (MethodNode m : node.methods) {
            if (!named(m.name, "rebuildChunk", "func_178581_b")) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && insn.getOpcode() == Opcodes.INVOKEINTERFACE) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (named(call.name, "getRenderType", "func_185901_i")
                            && call.desc.equals("()Lnet/minecraft/util/EnumBlockRenderType;")) {
                        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT, "renderType",
                                "(" + STATE + ")Lnet/minecraft/util/EnumBlockRenderType;", false));
                        c++;
                    }
                }
            }
        }
        if (c > 0) {
            Asm.applied("P112", "water in blocks without a model (RenderChunk.rebuildChunk)");
            return true;
        }
        Asm.skipped("P112", "water in blocks without a model", "no getRenderType in rebuildChunk");
        return false;
    }

    private static boolean named(String actual, String mcp, String srg) {
        return actual.equals(mcp) || actual.equals(srg) || actual.equals(srg + "_");
    }

    private static int viewsIn(ClassNode node, String mcp, String srg) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (named(m.name, mcp, srg)) {
                n += views(m, false);
            }
        }
        return n;
    }

    /** Every getBlockState(pos) in the method becomes WaterHooks.view(access, pos[, this]). */
    private static int views(MethodNode m, boolean withThis) {
        return views(m, withThis, "view");
    }

    /** Every getBlockState(pos) in the method becomes WaterHooks.&lt;hook&gt;(access, pos). */
    private static int views(MethodNode m, String hook) {
        return views(m, false, hook);
    }

    private static int views(MethodNode m, boolean withThis, String hook) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            boolean iface = call.getOpcode() == Opcodes.INVOKEINTERFACE && call.owner.equals("net/minecraft/world/IBlockAccess");
            boolean virt = call.getOpcode() == Opcodes.INVOKEVIRTUAL && (call.owner.equals("net/minecraft/world/World")
                    || call.owner.equals("net/minecraft/world/WorldServer") || call.owner.equals("net/minecraft/world/ChunkCache"));
            if (!(iface || virt) || !named(call.name, "getBlockState", "func_180495_p") || !call.desc.equals(GET_STATE)) {
                continue;
            }
            if (withThis) {
                m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "view",
                        "(" + ACCESS + POS + "Lnet/minecraft/block/Block;)" + STATE, false));
            } else {
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "(" + ACCESS + POS + ")" + STATE, false));
            }
            n++;
        }
        return n;
    }

    /**
     * {@code BlockFluidRenderer}: every getBlockState(pos) becomes WaterHooks.view(access, pos, fluid), the fluid being
     * the method's first IBlockState parameter (the fluid drawn, {@code renderFluid}) or Material parameter (the fluid
     * whose height is asked, {@code getFluidHeight}), so lava's corners never see kept water. A method with neither
     * keeps the plain view.
     */
    private static int fluidViews(MethodNode m) {
        Type[] args = Type.getArgumentTypes(m.desc);
        int slot = (m.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        int fluidSlot = -1;
        String fluidType = null;
        for (Type t : args) {
            String d = t.getDescriptor();
            if (d.equals(STATE) || d.equals("Lnet/minecraft/block/material/Material;")) {
                fluidSlot = slot;
                fluidType = d;
                break;
            }
            slot += t.getSize();
        }
        if (fluidSlot < 0) {
            return views(m, false);
        }
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            boolean iface = call.getOpcode() == Opcodes.INVOKEINTERFACE && call.owner.equals("net/minecraft/world/IBlockAccess");
            boolean virt = call.getOpcode() == Opcodes.INVOKEVIRTUAL && (call.owner.equals("net/minecraft/world/World")
                    || call.owner.equals("net/minecraft/world/WorldServer") || call.owner.equals("net/minecraft/world/ChunkCache"));
            if (!(iface || virt) || !named(call.name, "getBlockState", "func_180495_p") || !call.desc.equals(GET_STATE)) {
                continue;
            }
            m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, fluidSlot));
            m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "view",
                    "(" + ACCESS + POS + fluidType + ")" + STATE, false));
            n++;
        }
        return n;
    }

    /** Every world.setBlockState(pos, state, flags) becomes WaterHooks.hook(world, pos, state, flags). */
    private static int swapSet(MethodNode m, String hook) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && insn.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals("net/minecraft/world/World") && named(call.name, "setBlockState", "func_180501_a")
                        && call.desc.equals(SET_STATE)) {
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "(" + WORLD + POS + STATE + "I)Z", false));
                    n++;
                }
            }
        }
        return n;
    }

    /** Every state.getLightOpacity(world, pos) in the class becomes WaterHooks.lightOpacity(state, world, pos). */
    private static int swapOpacity(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEINTERFACE) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.owner.equals("net/minecraft/block/state/IBlockState") && call.name.equals("getLightOpacity")
                            && call.desc.equals("(" + ACCESS + POS + ")I")) {
                        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "lightOpacity",
                                "(" + STATE + ACCESS + POS + ")I", false));
                        n++;
                    }
                }
            }
        }
        return n;
    }

    static InsnList loads(int... locals) {
        InsnList list = new InsnList();
        for (int l : locals) {
            list.add(new VarInsnNode(Opcodes.ALOAD, l));
        }
        return list;
    }

    /** Head: {@code r = hook(args); if (r != null) return r (unboxed for a float);} */
    private static void headObject(MethodNode m, InsnList args, String hook, String desc, String type, int returnOp) {
        InsnList head = new InsnList();
        head.add(args);
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, desc, false));
        head.add(new InsnNode(Opcodes.DUP));
        LabelNode go = new LabelNode();
        head.add(new JumpInsnNode(Opcodes.IFNULL, go));
        if (returnOp == Opcodes.FRETURN) {
            head.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Float", "floatValue", "()F", false));
        }
        head.add(new InsnNode(returnOp));
        head.add(go);
        head.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {type}));
        head.add(new InsnNode(Opcodes.POP));
        insertHead(m, head);
    }

    /** Head: {@code int r = hook(locals); if (r >= 0) return r != 0;} */
    static void headInt(MethodNode m, String owner, String hook, String desc, int... locals) {
        InsnList head = new InsnList();
        head.add(loads(locals));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, hook, desc, false));
        head.add(new InsnNode(Opcodes.DUP));
        LabelNode go = new LabelNode();
        head.add(new JumpInsnNode(Opcodes.IFLT, go));
        head.add(new InsnNode(Opcodes.IRETURN));
        head.add(go);
        head.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER}));
        head.add(new InsnNode(Opcodes.POP));
        insertHead(m, head);
    }

    /**
     * Puts the head after the method's first label, adding one when there is none. CTM's transformer, run after this
     * one on {@code Block.canRenderInLayer}, casts the first instruction to a label and fails the class otherwise.
     */
    static void insertHead(MethodNode m, InsnList head) {
        AbstractInsnNode first = m.instructions.getFirst();
        if (!(first instanceof LabelNode)) {
            first = new LabelNode();
            m.instructions.insert(first);
        }
        m.instructions.insert(first, head);
    }

    private static boolean layerHead(ClassNode node, String className) {
        boolean any = false;
        for (MethodNode m : node.methods) {
            if ("canRenderInLayer".equals(m.name) && LAYER_DESC.equals(m.desc) && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) {
                headInt(m, HOOKS, "extraLayer", "(Ljava/lang/Object;" + STATE + "Lnet/minecraft/util/BlockRenderLayer;)I", 0, 1, 2);
                any = true;
            }
        }
        if (any) {
            Asm.STATE.put("P109", "applied");
            Asm.LOG.debug("P109 kept water's layer: {}", className);
        }
        return any;
    }

    private static byte[] layers(String className, byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || !layerHead(node, className)) {
            return bytes;
        }
        return Asm.write(node);
    }

    static boolean contains(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0, end = hay.length - needle.length; i <= end; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (hay[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
