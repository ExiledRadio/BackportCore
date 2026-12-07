package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P137: OptiFine reads a modern resource pack through Core's view. OptiFine's {@code Config.getResourcePacks}
 * takes the picked packs from the pack list, not from the resource manager where the view stands in for the pack, so
 * it read a 1.13 to 26.x pack's connected and custom textures as written (today's block names, the files' later
 * names) and matched nothing. Each return passes the array through {@code ModernPacks.forOptiFine}, which puts each
 * pack's view in its place. Same stack (an array in, an array out), so the frames stay valid.
 */
public final class OptiFinePacksTransformer implements IClassTransformer {

    static final String PATCH = "P137";
    private static final String WHAT = "OptiFine reads modern resource packs through their view (Config.getResourcePacks)";
    private static final String DESC = "()[Lnet/minecraft/client/resources/IResourcePack;";
    private static final String HOOKS = "com/exiledradio/backportcore/client/modernpacks/ModernPacks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null) {
            return bytes;
        }
        if ("net.optifine.util.ResUtils".equals(transformedName)) {
            return listing(bytes);
        }
        if (!"Config".equals(transformedName)) {
            return bytes;
        }
        ClassNode node = Asm.read(bytes);
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (m.name.equals("getResourcePacks") && m.desc.equals(DESC)) {
                method = m;
            }
        }
        if (method == null) {
            // Another mod's Config, or an OptiFine without the method.
            return bytes;
        }
        int at = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "forOptiFine",
                        "([Lnet/minecraft/client/resources/IResourcePack;)[Lnet/minecraft/client/resources/IResourcePack;", false));
                at++;
            }
        }
        if (at == 0) {
            Asm.skipped(PATCH, WHAT, "no return");
            return bytes;
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static final String LISTING = "OptiFine lists a modern resource pack's optifine/ files as mcpatcher/ (ResUtils.collectFiles)";
    private static final String LIST_DESC = "(Lnet/minecraft/client/resources/IResourcePack;[Ljava/lang/String;[Ljava/lang/String;[Ljava/lang/String;)[Ljava/lang/String;";

    /**
     * {@code collectFiles(pack, prefixes, suffixes, defaultPaths)} lists a file pack's zip or folder itself, under the
     * prefixes OptiFine 1.12.2 knows ({@code mcpatcher/}). At its head (where only its parameters are on the frame) a
     * modern view's own list is worked out, and each return hands that list back in place of the one found.
     */
    private static byte[] listing(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (m.name.equals("collectFiles") && m.desc.equals(LIST_DESC)) {
                method = m;
            }
        }
        if (method == null) {
            Asm.skipped(PATCH, LISTING, "method not found");
            return bytes;
        }
        int returns = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "optiFineFiles",
                        "([Ljava/lang/String;)[Ljava/lang/String;", false));
                returns++;
            }
        }
        org.objectweb.asm.tree.InsnList head = new org.objectweb.asm.tree.InsnList();
        head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "optiFineList",
                "(Lnet/minecraft/client/resources/IResourcePack;[Ljava/lang/String;[Ljava/lang/String;)V", false));
        method.instructions.insert(head);
        method.maxStack = Math.max(method.maxStack, 3);
        Asm.applied(PATCH, LISTING + " (" + returns + " returns)");
        return Asm.write(node);
    }
}
