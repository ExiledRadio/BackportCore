package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.Collections;
import java.util.List;

/**
 * Patch P123 (docs/PATCHES.md): Core's light engine ({@code light/LightEngine}), server worlds, {@code
 * lighting.engine}. Each hook does nothing while the engine is off.
 * <ul>
 *   <li>{@code World.checkLightFor} starts with {@code if (LightEngine.check(this, type, pos)) return true;} (one
 *       branch, an {@code F_SAME} frame at the head);</li>
 *   <li>{@code Chunk.getLightFor} and {@code Chunk.getLightSubtracted} start with {@code LightEngine.read(this)};</li>
 *   <li>{@code SPacketChunkData(Chunk, int)} starts with {@code LightEngine.send(chunk)}, before its super call (a
 *       static call on an argument only);</li>
 *   <li>{@code AnvilChunkLoader.saveChunk} starts with {@code LightEngine.save(world)};</li>
 *   <li>{@code PlayerChunkMapEntry.sendToPlayers} starts with {@code if (LightEngine.holdSend(this)) return false;}
 *       (one branch at the head, like the first): a chunk whose light is still pending waits a tick or more for the
 *       light thread instead of the server thread working it.</li>
 * </ul>
 * Straight-line code but the first; no frame changes.
 */
public final class LightEngineTransformer implements IClassTransformer {

    static final String PATCH = "P123";
    private static final String HOOKS = "com/exiledradio/backportcore/light/LightEngine";
    private static final String WORLD = "net/minecraft/world/World";
    private static final String CHUNK = "net/minecraft/world/chunk/Chunk";
    private static final String STORAGE = "net/minecraft/world/chunk/storage/ExtendedBlockStorage";
    private static final String TYPE = "net/minecraft/world/EnumSkyBlock";
    private static final String POS = "net/minecraft/util/math/BlockPos";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.world.World":
                return this.world(basicClass);
            case "net.minecraft.world.chunk.Chunk":
                return this.chunk(basicClass);
            case "net.minecraft.network.play.server.SPacketChunkData":
                return this.packet(basicClass);
            case "net.minecraft.world.chunk.storage.AnvilChunkLoader":
                return this.save(basicClass);
            case "net.minecraft.server.management.PlayerChunkMapEntry":
                return this.entry(basicClass);
            default:
                return basicClass;
        }
    }

    private byte[] world(byte[] basicClass) {
        String what = "light engine checks (World.checkLightFor)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "checkLightFor", "func_180500_c", "(L" + TYPE + ";L" + POS + ";)Z");
        if (m == null) {
            Asm.skipped(PATCH, what, "checkLightFor not found");
            return basicClass;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new VarInsnNode(Opcodes.ALOAD, 2));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "check", "(L" + WORLD + ";L" + TYPE + ";L" + POS + ";)Z", false));
        InsnList body = new InsnList();
        body.add(new InsnNode(Opcodes.ICONST_1));
        body.add(new InsnNode(Opcodes.IRETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped(PATCH, what, "checkLightFor starts on a frame");
            return basicClass;
        }
        Asm.applied(PATCH, what);
        if (LightTakeover.alfheim()) {
            // P127: Alfheim's mixins are off, but mods still set the field its World mixin adds, by name (Universal
            // Tweaks' Compact Machines proxy world sets it to null): the field is there, holding nothing.
            node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "alfheim$lightingEngine",
                    "Ljava/lang/Object;", null, null));
            Asm.applied("P127", "Alfheim's World field for mods that set it (alfheim$lightingEngine)");
        }
        return Asm.write(node);
    }

    private byte[] chunk(byte[] basicClass) {
        String what = "light engine reads (Chunk.getLightFor, getLightSubtracted)";
        ClassNode node = Asm.read(basicClass);
        MethodNode get = Asm.method(node, "getLightFor", "func_177413_a", "(L" + TYPE + ";L" + POS + ";)I");
        MethodNode sub = Asm.method(node, "getLightSubtracted", "func_177443_a", "(L" + POS + ";I)I");
        if (get == null || sub == null) {
            Asm.skipped(PATCH, what, (get == null ? "getLightFor" : "getLightSubtracted") + " not found");
            return basicClass;
        }
        for (MethodNode m : new MethodNode[] {get, sub}) {
            m.instructions.insert(call(0, "read", "(L" + CHUNK + ";)V"));
        }
        Asm.applied(PATCH, what);
        threadWaits(node);
        population(node);
        skyColumns(node);
        wholeMaps(node);
        newSections(node);
        return Asm.write(node);
    }

    /**
     * Mode B (Multi-Core's light thread): a mod's own light write waits for the thread's batch, and population
     * (which reads light) waits until the light is final.
     */
    private static void threadWaits(ClassNode node) {
        MethodNode direct = Asm.method(node, "setLightFor", "func_177431_a", "(L" + TYPE + ";L" + POS + ";I)V");
        MethodNode populate = Asm.method(node, "populate", "func_186034_a", "(Lnet/minecraft/world/gen/IChunkGenerator;)V");
        if (direct == null || populate == null) {
            Asm.skipped(PATCH, "light thread waits (Chunk.setLightFor, populate)",
                    (direct == null ? "setLightFor" : "populate") + " not found");
        } else {
            direct.instructions.insert(call(0, "direct", "(L" + CHUNK + ";)V"));
            populate.instructions.insert(call(0, "populate", "(L" + CHUNK + ";)V"));
            Asm.applied(PATCH, "light thread waits (Chunk.setLightFor, populate)");
        }
    }

    /**
     * A chunk's light population (vanilla walks every column's open blocks and emitters, checking each, and
     * walks again every tick until its neighbors are loaded): the engine queues the chunk's sky gaps and light
     * sources once instead.
     */
    private static void population(ClassNode node) {
        String popWhat = "light engine chunk light population (Chunk.checkLight)";
        MethodNode pop = Asm.method(node, "checkLight", "func_150809_p", "()V");
        if (pop == null) {
            Asm.skipped(PATCH, popWhat, "checkLight not found");
        } else {
            InsnList test = new InsnList();
            test.add(new VarInsnNode(Opcodes.ALOAD, 0));
            test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "chunkLight", "(L" + CHUNK + ";)Z", false));
            InsnList body = new InsnList();
            body.add(new InsnNode(Opcodes.RETURN));
            if (AsmUtil.ifAtHead(node, pop, test, body)) {
                Asm.applied(PATCH, popWhat);
            } else {
                Asm.skipped(PATCH, popWhat, "checkLight starts on a frame");
            }
        }
    }

    /**
     * relightBlock writes a column's sky light straight down, by itself, when the height map moves: the engine
     * checks those blocks instead, so light removed there spreads out as removed light.
     */
    private static void skyColumns(ClassNode node) {
        String relightWhat = "light engine sky columns (Chunk.relightBlock)";
        MethodNode relight = Asm.method(node, "relightBlock", "func_76615_h", "(III)V");
        List<MethodInsnNode> sets = relight == null ? Collections.<MethodInsnNode>emptyList()
                : Asm.calls(relight, Opcodes.INVOKEVIRTUAL, STORAGE, "setSkyLight", "func_76657_c", "(IIII)V");
        if (sets.isEmpty()) {
            Asm.skipped(PATCH, relightWhat, relight == null ? "relightBlock not found" : "no setSkyLight calls");
        } else {
            for (MethodInsnNode set : sets) {
                relight.instructions.set(set, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "relightSky",
                        "(L" + STORAGE + ";IIII)V", false));
            }
            InsnList start = new InsnList();
            for (int i = 0; i < 4; i++) {
                start.add(new VarInsnNode(i == 0 ? Opcodes.ALOAD : Opcodes.ILOAD, i));
            }
            start.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "relightStart", "(L" + CHUNK + ";III)V", false));
            relight.instructions.insert(start);
            Asm.applied(PATCH, relightWhat + " x" + sets.size());
        }
    }

    /**
     * A block placed in a new section at or above the height map, and a light write into a missing section, make
     * 1.12.2 recompute the whole chunk's sky light straight down: the engine keeps the light as it was there and
     * checks what the new heights change. Both calls are on this (ALOAD 0 before the call).
     */
    private static void wholeMaps(ClassNode node) {
        String mapWhat = "light engine whole-chunk sky maps (Chunk.setBlockState, setLightFor)";
        int swapped = 0;
        MethodNode setState = Asm.method(node, "setBlockState", "func_177436_a",
                "(L" + POS + ";Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/block/state/IBlockState;");
        MethodNode setLight = Asm.method(node, "setLightFor", "func_177431_a", "(L" + TYPE + ";L" + POS + ";I)V");
        for (MethodNode m : new MethodNode[] {setState, setLight}) {
            if (m == null) {
                continue;
            }
            for (MethodInsnNode c : Asm.calls(m, Opcodes.INVOKEVIRTUAL, CHUNK, "generateSkylightMap", "func_76603_b", "()V")) {
                // The call stays (other mods redirect it); the engine's hooks go either side of it.
                m.instructions.insertBefore(c, call(0, "skyMapBefore", "(L" + CHUNK + ";)V"));
                m.instructions.insert(c, call(0, "skyMapAfter", "(L" + CHUNK + ";)V"));
                swapped++;
            }
        }
        if (swapped == 0) {
            Asm.skipped(PATCH, mapWhat, "no generateSkylightMap calls");
        } else {
            Asm.applied(PATCH, mapWhat + " x" + swapped);
        }
    }

    /**
     * A block placed in a new section below its column's height (under a tree, a tower) makes no sky map: 1.12.2
     * leaves the whole section's sky light at 0. The new section gets the light the absent one read.
     */
    private static void newSections(ClassNode node) {
        String sectionWhat = "light engine new sections' sky light (Chunk.setBlockState)";
        int sections = 0;
        MethodNode setState = Asm.method(node, "setBlockState", "func_177436_a",
                "(L" + POS + ";Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/block/state/IBlockState;");
        if (setState != null) {
            for (AbstractInsnNode n = setState.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() != Opcodes.INVOKESPECIAL || !STORAGE.equals(((MethodInsnNode) n).owner)
                        || !"<init>".equals(((MethodInsnNode) n).name)) {
                    continue;
                }
                AbstractInsnNode next = n.getNext();
                while (next != null && next.getOpcode() < 0) {
                    next = next.getNext();
                }
                if (next == null || next.getOpcode() != Opcodes.ASTORE) {
                    continue;
                }
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) next).var));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "newSection",
                        "(L" + CHUNK + ";L" + STORAGE + ";)V", false));
                setState.instructions.insert(next, hook);
                sections++;
                n = next;
            }
        }
        if (sections == 0) {
            Asm.skipped(PATCH, sectionWhat, "no new section stored to a local");
        } else {
            Asm.applied(PATCH, sectionWhat + " x" + sections);
        }
    }

    private byte[] packet(byte[] basicClass) {
        String what = "light engine before chunk sends (SPacketChunkData)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "<init>", "<init>", "(L" + CHUNK + ";I)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "constructor not found");
            return basicClass;
        }
        m.instructions.insert(call(1, "send", "(L" + CHUNK + ";)V"));
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private byte[] entry(byte[] basicClass) {
        String what = "light engine holds chunk sends for the light thread (PlayerChunkMapEntry.sendToPlayers)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "sendToPlayers", "func_187272_b", "()Z");
        if (m == null) {
            Asm.skipped(PATCH, what, "sendToPlayers not found");
            return basicClass;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "holdSend",
                "(Lnet/minecraft/server/management/PlayerChunkMapEntry;)Z", false));
        InsnList body = new InsnList();
        body.add(new InsnNode(Opcodes.ICONST_0));
        body.add(new InsnNode(Opcodes.IRETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped(PATCH, what, "sendToPlayers starts on a frame");
            return basicClass;
        }
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private byte[] save(byte[] basicClass) {
        String what = "light engine before chunk saves (AnvilChunkLoader.saveChunk)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "saveChunk", "func_75816_a", "(L" + WORLD + ";L" + CHUNK + ";)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "saveChunk not found");
            return basicClass;
        }
        m.instructions.insert(call(1, "save", "(L" + WORLD + ";)V"));
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static InsnList call(int local, String hook, String desc) {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, local));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, desc, false));
        return list;
    }
}
