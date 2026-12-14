package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P192 (docs/PATCHES.md): {@code WorldServer.createChunkProvider} asks {@code PackWorlds.generator(provider, this)}
 * for the dimension's chunk generator in place of {@code provider.createChunkGenerator()}. Where no data pack makes the
 * dimension that is the same call.
 */
public final class PackWorldsTransformer implements IClassTransformer {

    static final String PATCH = "P192";
    private static final String WHAT = "data packs' dimensions (WorldServer.createChunkProvider)";
    private static final String TARGET = "net.minecraft.world.WorldServer";
    private static final String PROVIDER = "net/minecraft/world/WorldProvider";
    private static final String GENERATOR = "()Lnet/minecraft/world/gen/IChunkGenerator;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "createChunkProvider", "func_72970_h", "()Lnet/minecraft/world/chunk/IChunkProvider;");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "createChunkProvider not found");
            return basicClass;
        }
        java.util.List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKEVIRTUAL, PROVIDER, "createChunkGenerator", "func_186060_c", GENERATOR);
        if (calls.size() != 1) {
            Asm.skipped(PATCH, WHAT, calls.size() + " calls of createChunkGenerator");
            return basicClass;
        }
        InsnList swap = new InsnList();
        swap.add(new VarInsnNode(Opcodes.ALOAD, 0));
        swap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/worldgen/pack/host/PackWorlds", "generator",
                "(L" + PROVIDER + ";Lnet/minecraft/world/WorldServer;)Lnet/minecraft/world/gen/IChunkGenerator;", false));
        m.instructions.insertBefore(calls.get(0), swap);
        m.instructions.remove(calls.get(0));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
