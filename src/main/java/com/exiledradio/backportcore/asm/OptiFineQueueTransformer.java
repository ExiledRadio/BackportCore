package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P139: with OptiFine, the chunk build queue is put nearest the camera first. OptiFine's
 * {@code RenderGlobal.setupTerrain} refills {@code chunksToUpdate} each frame in the visibility search's order, then
 * appends what was still queued from the frame before ({@code chunksToUpdate.addAll(chunksToUpdatePrev's swap)});
 * {@code updateChunks} then hands them to the builders from the front, as many as its Chunk Updates setting allows.
 *
 * <p>The one change: right after that last {@code addAll}, {@code render.client.OptiFineQueueHooks.sort(chunksToUpdate)},
 * which reorders the set by distance from the camera when {@code rendering.fillNearbyFirst} (with P138) is on and OptiFine is
 * HD U G5 (otherwise it returns at once). Only OptiFine's shape is patched (it has {@code chunksToUpdatePrev}); without
 * OptiFine nothing changes. The call takes nothing from the stack and leaves nothing, so the class keeps its frames.
 */
public final class OptiFineQueueTransformer implements IClassTransformer {

    static final String PATCH = "P139";
    private static final String TARGET = "net.minecraft.client.renderer.RenderGlobal";
    private static final String OWNER = "net/minecraft/client/renderer/RenderGlobal";
    private static final String HOOKS = "com/exiledradio/backportcore/render/client/OptiFineQueueHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        String what = "OptiFine's chunk build queue nearest first (RenderGlobal.setupTerrain)";
        ClassNode node = Asm.read(basicClass);
        boolean optifine = false;
        String queue = null;
        for (FieldNode f : node.fields) {
            if ("chunksToUpdatePrev".equals(f.name)) {
                optifine = true;
            }
            if ("Ljava/util/Set;".equals(f.desc) && Asm.named(f.name, "chunksToUpdate", "field_175009_l")) {
                queue = f.name;
            }
        }
        if (!optifine) {
            return basicClass;
        }
        MethodNode m = Asm.method(node, "setupTerrain", "func_174970_a",
                "(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V");
        if (m == null || queue == null) {
            Asm.skipped(PATCH, what, m == null ? "setupTerrain not found" : "chunksToUpdate not found");
            return basicClass;
        }
        List<MethodInsnNode> adds = new ArrayList<MethodInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && "java/util/Set".equals(((MethodInsnNode) insn).owner)
                    && "addAll".equals(((MethodInsnNode) insn).name)) {
                AbstractInsnNode field = insn.getPrevious() == null ? null : insn.getPrevious().getPrevious();
                if (field instanceof FieldInsnNode && queue.equals(((FieldInsnNode) field).name)
                        && insn.getNext() != null && insn.getNext().getOpcode() == Opcodes.POP) {
                    adds.add((MethodInsnNode) insn);
                }
            }
        }
        if (adds.size() != 1) {
            Asm.skipped(PATCH, what, adds.size() + " chunksToUpdate.addAll calls");
            return basicClass;
        }
        InsnList sort = new InsnList();
        sort.add(new VarInsnNode(Opcodes.ALOAD, 0));
        sort.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, queue, "Ljava/util/Set;"));
        sort.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "sort", "(Ljava/util/Set;)V", false));
        m.instructions.insert(adds.get(0).getNext(), sort);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
