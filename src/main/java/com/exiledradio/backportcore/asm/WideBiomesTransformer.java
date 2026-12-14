package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P260 (docs/PATCHES.md): {@code Chunk} holds biome numbers past 255, and {@code getBiome} answers with them. Chunks a
 * game with Roughly Enough IDs or Just Enough IDs saved are read as this game's.
 */
public final class WideBiomesTransformer implements IClassTransformer {
    static final String PATCH = "P260";
    private static final String WHAT = "biome numbers past 255 (Chunk.getBiome)";
    private static final String SAVED = "chunks saved with more block and biome numbers (AnvilChunkLoader.readChunkFromNBT)";
    private static final String TAG = "Lnet/minecraft/nbt/NBTTagCompound;";
    private static final String CHUNK = "net/minecraft/world/chunk/Chunk";
    private static final String HOOK = "com/exiledradio/backportcore/worldgen/WideBiomes";
    private static final String NAME = "backportcore$wide";
    private static final String BIOME = "Lnet/minecraft/world/biome/Biome;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        boolean loader = "net.minecraft.world.chunk.storage.AnvilChunkLoader".equals(transformedName);
        if (!loader && !"net.minecraft.world.chunk.Chunk".equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        if (Launch.classLoader != null && Launch.classLoader.findResource("org/dimdev/jeid/INewChunk.class") != null) {
            Asm.STATE.put(PATCH, "Roughly Enough IDs or Just Enough IDs does it");
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        if (loader) {
            MethodNode from = Asm.method(node, "readChunkFromNBT", "func_75823_a", "(Lnet/minecraft/world/World;" + TAG + ")L" + CHUNK + ";");
            if (from == null) {
                Asm.skipped(PATCH, SAVED, "method not found");
                return basicClass;
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 2));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/worldgen/IdsSections", "read", "(" + TAG + ")V", false));
            from.instructions.insert(call);
            Asm.applied(PATCH, SAVED);
            return Asm.write(node);
        }
        MethodNode get = Asm.method(node, "getBiome", "func_177411_a",
                "(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/biome/BiomeProvider;)" + BIOME);
        if (get == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        for (AbstractInsnNode insn : get.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "at", "(" + BIOME + "L" + CHUNK + ";Lnet/minecraft/util/math/BlockPos;)" + BIOME, false));
                get.instructions.insertBefore(insn, call);
            }
        }
        String owner = node.name;
        node.interfaces.add(HOOK + "$Holder");
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_VOLATILE, NAME, "[I", null, null));
        MethodNode read = new MethodNode(Opcodes.ACC_PUBLIC, NAME, "()[I", null, null);
        read.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        read.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, owner, NAME, "[I"));
        read.instructions.add(new InsnNode(Opcodes.ARETURN));
        MethodNode write = new MethodNode(Opcodes.ACC_PUBLIC, NAME, "([I)V", null, null);
        write.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        write.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        write.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, owner, NAME, "[I"));
        write.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(read);
        node.methods.add(write);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
