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
 * Patch P260 (docs/PATCHES.md): biome numbers past 255.
 * <ul>
 *   <li>{@code Chunk} holds them in a field of its own, and {@code Chunk.getBiome} answers with them.</li>
 *   <li>{@code AnvilChunkLoader.readChunkFromNBT}: chunks a game with Roughly Enough IDs or Just Enough IDs saved are
 *       read as this game's.</li>
 *   <li>JourneyMap 5's {@code ChunkMD.getBiome}, which reads the chunk's bytes itself, answers with them too.</li>
 *   <li>{@code FMLContainer.getDataForWriting} and {@code readData} keep them out of {@code level.dat}
 *       ({@code worldgen.BiomeNumbers}).</li>
 * </ul>
 */
public final class WideBiomesTransformer implements IClassTransformer {
    static final String PATCH = "P260";
    private static final String WHAT = "biome numbers past 255 (Chunk.getBiome)";
    private static final String SAVED = "chunks saved with more block and biome numbers (AnvilChunkLoader.readChunkFromNBT)";
    private static final String MAP = "journeymap.client.model.ChunkMD";
    private static final String MAPPED = "biome numbers past 255 on JourneyMap's map (ChunkMD.getBiome)";
    private static final String LIST = "net.minecraftforge.fml.common.FMLContainer";
    private static final String LISTED = "biome numbers past 255 beside level.dat (FMLContainer)";
    private static final String TAG = "Lnet/minecraft/nbt/NBTTagCompound;";
    private static final String CHUNK = "net/minecraft/world/chunk/Chunk";
    private static final String HOOK = "com/exiledradio/backportcore/worldgen/WideBiomes";
    private static final String NAME = "backportcore$wide";
    private static final String BIOME = "Lnet/minecraft/world/biome/Biome;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (LIST.equals(transformedName) && basicClass != null) {
            return listed(basicClass);
        }
        boolean loader = "net.minecraft.world.chunk.storage.AnvilChunkLoader".equals(transformedName);
        boolean map = MAP.equals(transformedName);
        if (!loader && !map && !"net.minecraft.world.chunk.Chunk".equals(transformedName) || basicClass == null) {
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
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/worldgen/ReidSections", "read", "(" + TAG + ")V", false));
            from.instructions.insert(call);
            Asm.applied(PATCH, SAVED);
            return Asm.write(node);
        }
        MethodNode get = map ? Asm.method(node, "getBiome", "getBiome", "(Lnet/minecraft/util/math/BlockPos;)" + BIOME)
                : Asm.method(node, "getBiome", "func_177411_a", "(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/biome/BiomeProvider;)" + BIOME);
        boolean read = !map || Asm.method(node, "getChunk", "getChunk", "()L" + CHUNK + ";") != null;
        if (get == null || !read) {
            Asm.skipped(PATCH, map ? MAPPED : WHAT, "method not found");
            return basicClass;
        }
        for (AbstractInsnNode insn : get.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                if (map) {
                    call.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "getChunk", "()L" + CHUNK + ";", false));
                }
                call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "at",
                        "(" + BIOME + "L" + CHUNK + ";Lnet/minecraft/util/math/BlockPos;)" + BIOME, false));
                get.instructions.insertBefore(insn, call);
            }
        }
        if (map) {
            Asm.applied(PATCH, MAPPED);
            return Asm.write(node);
        }
        String owner = node.name;
        node.interfaces.add(HOOK + "$Holder");
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_VOLATILE, NAME, "[I", null, null));
        MethodNode value = new MethodNode(Opcodes.ACC_PUBLIC, NAME, "()[I", null, null);
        value.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        value.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, owner, NAME, "[I"));
        value.instructions.add(new InsnNode(Opcodes.ARETURN));
        MethodNode write = new MethodNode(Opcodes.ACC_PUBLIC, NAME, "([I)V", null, null);
        write.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        write.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        write.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, owner, NAME, "[I"));
        write.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(value);
        node.methods.add(write);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** With Roughly Enough IDs too: a world it saved may come to a game without it. */
    private static byte[] listed(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        String save = "Lnet/minecraft/world/storage/SaveHandler;Lnet/minecraft/world/storage/WorldInfo;";
        MethodNode out = Asm.method(node, "getDataForWriting", "getDataForWriting", "(" + save + ")" + TAG);
        MethodNode in = Asm.method(node, "readData", "readData", "(" + save + "Ljava/util/Map;" + TAG + ")V");
        if (out == null || in == null) {
            Asm.skipped(PATCH, LISTED, "method not found");
            return bytes;
        }
        String own = "com/exiledradio/backportcore/worldgen/BiomeNumbers";
        String desc = "(" + TAG + "Lnet/minecraft/world/storage/SaveHandler;)V";
        for (AbstractInsnNode insn : out.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                InsnList call = new InsnList();
                call.add(new InsnNode(Opcodes.DUP));
                call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, own, "write", desc, false));
                out.instructions.insertBefore(insn, call);
            }
        }
        InsnList call = new InsnList();
        call.add(new VarInsnNode(Opcodes.ALOAD, 4));
        call.add(new VarInsnNode(Opcodes.ALOAD, 1));
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, own, "read", desc, false));
        in.instructions.insert(call);
        Asm.applied(PATCH, LISTED);
        return Asm.write(node);
    }
}
