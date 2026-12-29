package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P191 (docs/PATCHES.md): item frames as today's game has them ({@code entity.HangingRules}).
 *
 * <ul>
 *   <li>{@code EntityHanging.onValidSurface}: true for a fixed frame; what is in its way goes through
 *       {@code HangingRules.inTheWay}.</li>
 *   <li>{@code EntityItemFrame}: {@code Invisible} and {@code Fixed} are read and written, and a fixed frame is not
 *       broken.</li>
 *   <li>{@code RenderItemFrame.doRender}: an invisible frame draws its item only.</li>
 * </ul>
 */
public final class ItemFrameTransformer implements IClassTransformer {

    static final String PATCH = "P191";
    private static final String HOOKS = "com/exiledradio/backportcore/entity/HangingRules";
    private static final String CLIENT = "com/exiledradio/backportcore/entity/client/InvisibleFrames";
    private static final String FRAME = "Lnet/minecraft/entity/item/EntityItemFrame;";
    private static final String TAG = "Lnet/minecraft/nbt/NBTTagCompound;";
    private static final String NEAR = "(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;"
            + "Lcom/google/common/base/Predicate;)Ljava/util/List;";
    private static final String DRAW = "(Lnet/minecraft/client/renderer/block/model/IBakedModel;FFFF)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if ("net.minecraft.entity.EntityHanging".equals(transformedName)) {
            return hanging(basicClass);
        }
        if ("net.minecraft.entity.item.EntityItemFrame".equals(transformedName)) {
            return frame(basicClass);
        }
        return "net.minecraft.client.renderer.entity.RenderItemFrame".equals(transformedName) ? render(basicClass) : basicClass;
    }

    private static byte[] hanging(byte[] bytes) {
        String what = "item frames side by side on a corner (EntityHanging.onValidSurface)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "onValidSurface", "func_70518_d", "()Z");
        List<MethodInsnNode> near = m == null ? null : Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/world/World",
                "getEntitiesInAABBexcluding", "func_175674_a", NEAR);
        if (near == null || near.size() != 1) {
            Asm.skipped(PATCH, what, "onValidSurface or its look for other hanging entities not found");
            return bytes;
        }
        m.instructions.set(near.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "inTheWay",
                "(Lnet/minecraft/world/World;" + NEAR.substring(1), false));
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "isFixed", "(Lnet/minecraft/entity/EntityHanging;)Z", false));
        head(m, test, Opcodes.ICONST_1);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static byte[] frame(byte[] bytes) {
        String what = "invisible and fixed item frames (EntityItemFrame)";
        ClassNode node = Asm.read(bytes);
        MethodNode write = Asm.method(node, "writeEntityToNBT", "func_70014_b", "(" + TAG + ")V");
        MethodNode read = Asm.method(node, "readEntityFromNBT", "func_70037_a", "(" + TAG + ")V");
        MethodNode hurt = Asm.method(node, "attackEntityFrom", "func_70097_a", "(Lnet/minecraft/util/DamageSource;F)Z");
        if (write == null || read == null || hurt == null) {
            Asm.skipped(PATCH, what, "a method not found");
            return bytes;
        }
        both(write, "write");
        both(read, "read");
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "guarded", "(" + FRAME + "Lnet/minecraft/util/DamageSource;)Z", false));
        head(hurt, test, Opcodes.ICONST_0);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static void both(MethodNode m, String hook) {
        InsnList in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new VarInsnNode(Opcodes.ALOAD, 1));
        in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "(" + FRAME + TAG + ")V", false));
        m.instructions.insert(in);
        m.maxStack = Math.max(m.maxStack, 2);
    }

    /** {@code if (test) return value;} first. */
    private static void head(MethodNode m, InsnList test, int value) {
        LabelNode on = new LabelNode();
        test.add(new JumpInsnNode(Opcodes.IFEQ, on));
        test.add(new InsnNode(value));
        test.add(new InsnNode(Opcodes.IRETURN));
        test.add(on);
        test.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(test);
        m.maxStack = Math.max(m.maxStack, 2);
    }

    private static byte[] render(byte[] bytes) {
        String what = "invisible item frames show their item only (RenderItemFrame.doRender)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "doRender", "func_76986_a", "(" + FRAME + "DDDFF)V");
        List<MethodInsnNode> draw = m == null ? null : Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/client/renderer/BlockModelRenderer",
                "renderModelBrightnessColor", "func_178262_a", DRAW);
        List<LdcInsnNode> depth = m == null ? null : Asm.constants(m, 0.4375F);
        if (draw == null || draw.isEmpty() || depth.size() != 1) {
            Asm.skipped(PATCH, what, "doRender, the frame's drawing or the item's place not found");
            return bytes;
        }
        for (MethodInsnNode call : draw) {
            m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 1));
            m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT, "frame",
                    "(Lnet/minecraft/client/renderer/BlockModelRenderer;Lnet/minecraft/client/renderer/block/model/IBakedModel;FFFF"
                            + "Lnet/minecraft/entity/Entity;)V", false));
        }
        AbstractInsnNode at = depth.get(0);
        InsnList in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, 1));
        in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "depth", "(FLnet/minecraft/entity/Entity;)F", false));
        m.instructions.insert(at, in);
        m.maxStack += 1;
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
