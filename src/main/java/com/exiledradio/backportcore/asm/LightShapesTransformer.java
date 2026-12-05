package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P126 (docs/PATCHES.md): the light of slabs, stairs and other non-full blocks on the client, with the light
 * engine on ({@code light/client/LightShapes}). {@code ChunkCache.getLightForExt} and
 * {@code World.getLightFromNeighborsFor} (both client-only) start with
 * {@code int l = LightShapes.hook(this, type, pos); if (l >= 0) return l;}: the hook's int stays on the stack across
 * one branch (an {@code F_SAME1 INTEGER} frame, the method's entry locals) and is popped on the way to 1.12.2's code.
 */
public final class LightShapesTransformer implements IClassTransformer {

    static final String PATCH = "P126";
    private static final String HOOKS = "com/exiledradio/backportcore/light/client/LightShapes";
    private static final String DESC = "(Lnet/minecraft/world/EnumSkyBlock;Lnet/minecraft/util/math/BlockPos;)I";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if ("net.minecraft.world.ChunkCache".equals(transformedName)) {
            return this.patch(basicClass, "getLightForExt", "func_175629_a", "cache", "net/minecraft/world/ChunkCache",
                    "light of slabs and stairs in chunk meshes (ChunkCache.getLightForExt)");
        }
        if ("net.minecraft.world.World".equals(transformedName)) {
            return this.patch(basicClass, "getLightFromNeighborsFor", "func_175705_a", "world", "net/minecraft/world/World",
                    "light of slabs and stairs for entities (World.getLightFromNeighborsFor)");
        }
        return basicClass;
    }

    private byte[] patch(byte[] basicClass, String mcp, String srg, String hook, String owner, String what) {
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, mcp, srg, DESC);
        if (m == null) {
            // Client-only methods: a dedicated server has neither.
            return basicClass;
        }
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null && i.getOpcode() < 0; i = i.getNext()) {
            if (i instanceof FrameNode) {
                Asm.skipped(PATCH, what, "the method starts on a frame");
                return basicClass;
            }
        }
        LabelNode vanilla = new LabelNode();
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "(L" + owner + ";" + DESC.substring(1), false));
        head.add(new InsnNode(Opcodes.DUP));
        head.add(new JumpInsnNode(Opcodes.IFLT, vanilla));
        head.add(new InsnNode(Opcodes.IRETURN));
        head.add(vanilla);
        if ((node.version & 0xFFFF) >= Opcodes.V1_6) {
            head.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER}));
        }
        head.add(new InsnNode(Opcodes.POP));
        m.instructions.insert(head);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
