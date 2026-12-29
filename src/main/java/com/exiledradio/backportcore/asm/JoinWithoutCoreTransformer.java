package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patches P200 to P203 (docs/PATCHES.md): players without Core on a server whose packs add entries ({@code join/}).
 * <ul>
 * <li>P200 {@code PacketBuffer.writeItemStack}: {@code stack = JoinHooks.stack(stack)} first.</li>
 * <li>P201 {@code PacketBuffer.writeTextComponent}: {@code text = JoinHooks.text(text)} first.</li>
 * <li>P202 the two refusals name the mods to install: the constant in {@code FMLCommonHandler.handleServerHandshake}
 * through {@code Refusals.vanilla}, and what {@code FMLNetworkHandler.checkModList(Map, Side)} returns through
 * {@code Refusals.modded}.</li>
 * <li>P203 {@code FMLHandshakeServerState}'s waiting state: the registries it sends through
 * {@code ClientViews.handshake(registries, ctx)}.</li>
 * </ul>
 */
public final class JoinWithoutCoreTransformer implements IClassTransformer {

    private static final String HOOKS = "com/exiledradio/backportcore/join/JoinHooks";
    private static final String VIEWS = "com/exiledradio/backportcore/join/ClientViews";
    private static final String REFUSALS = "com/exiledradio/backportcore/join/Refusals";
    private static final String BUFFER = "net/minecraft/network/PacketBuffer";
    private static final String STACK = "net/minecraft/item/ItemStack";
    private static final String TEXT = "net/minecraft/util/text/ITextComponent";
    private static final String STATE = "net.minecraftforge.fml.common.network.handshake.FMLHandshakeServerState";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if ("net.minecraft.network.PacketBuffer".equals(transformedName)) {
            return buffer(basicClass);
        }
        if ("net.minecraftforge.fml.common.FMLCommonHandler".equals(transformedName)) {
            return vanillaRefusal(basicClass);
        }
        if ("net.minecraftforge.fml.common.network.internal.FMLNetworkHandler".equals(transformedName)) {
            return moddedRefusal(basicClass);
        }
        if (transformedName.startsWith(STATE)) {
            return handshake(transformedName, basicClass);
        }
        return basicClass;
    }

    private static byte[] buffer(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        first(node, "P200", "stacks for players without Core (PacketBuffer.writeItemStack)", "writeItemStack", "func_150788_a", STACK, "stack");
        first(node, "P201", "texts for players without Core (PacketBuffer.writeTextComponent)", "writeTextComponent", "func_179256_a", TEXT, "text");
        return Asm.write(node);
    }

    private static void first(ClassNode node, String patch, String what, String mcp, String srg, String type, String hook) {
        MethodNode m = Asm.method(node, mcp, srg, "(L" + type + ";)L" + BUFFER + ";");
        if (m == null) {
            Asm.skipped(patch, what, "method not found");
            return;
        }
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 1));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "(L" + type + ";)L" + type + ";", false));
        list.add(new VarInsnNode(Opcodes.ASTORE, 1));
        m.instructions.insert(list);
        Asm.applied(patch, what);
    }

    private static byte[] vanillaRefusal(byte[] bytes) {
        String what = "the mods a refused vanilla player needs (FMLCommonHandler.handleServerHandshake)";
        ClassNode node = Asm.read(bytes);
        int done = 0;
        for (MethodNode m : node.methods) {
            if ("handleServerHandshake".equals(m.name)) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (i instanceof LdcInsnNode && isRefusal(((LdcInsnNode) i).cst)) {
                        m.instructions.insert(i, new MethodInsnNode(Opcodes.INVOKESTATIC, REFUSALS, "vanilla",
                                "(Ljava/lang/String;)Ljava/lang/String;", false));
                        done++;
                    }
                }
            }
        }
        if (done == 0) {
            Asm.skipped("P202-vanilla", what, "message not found");
            return bytes;
        }
        Asm.applied("P202-vanilla", what);
        return Asm.write(node);
    }

    /** Forge's refusal without a list of mods; the one with {@code {}} is for the log. */
    private static boolean isRefusal(Object constant) {
        return constant instanceof String && ((String) constant).startsWith("This server has mods that require")
                && !((String) constant).contains("{}");
    }

    private static byte[] moddedRefusal(byte[] bytes) {
        String what = "the mods a refused Forge player needs (FMLNetworkHandler.checkModList)";
        String side = "Lnet/minecraftforge/fml/relauncher/Side;";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "checkModList", "checkModList", "(Ljava/util/Map;" + side + ")Ljava/lang/String;");
        if (m == null) {
            Asm.skipped("P202-modded", what, "method not found");
            return bytes;
        }
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i instanceof InsnNode && i.getOpcode() == Opcodes.ARETURN) {
                InsnList list = new InsnList();
                list.add(new VarInsnNode(Opcodes.ALOAD, 0));
                list.add(new VarInsnNode(Opcodes.ALOAD, 1));
                list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, REFUSALS, "modded",
                        "(Ljava/lang/String;Ljava/util/Map;" + side + ")Ljava/lang/String;", false));
                m.instructions.insertBefore(i, list);
            }
        }
        Asm.applied("P202-modded", what);
        return Asm.write(node);
    }

    private static byte[] handshake(String name, byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        int done = 0;
        for (MethodNode m : node.methods) {
            if (!"accept".equals(m.name) || (m.access & Opcodes.ACC_SYNTHETIC) != 0) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof MethodInsnNode && "takeSnapshot".equals(((MethodInsnNode) i).name) && ((MethodInsnNode) i).desc.endsWith(")Ljava/util/Map;")) {
                    InsnList list = new InsnList();
                    list.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, VIEWS, "handshake",
                            "(Ljava/util/Map;Lio/netty/channel/ChannelHandlerContext;)Ljava/util/Map;", false));
                    m.instructions.insert(i, list);
                    done++;
                }
            }
        }
        if (done == 0) {
            return bytes;
        }
        Asm.applied("P203", "registries a joining player lacks are kept from it (" + name.substring(name.lastIndexOf('.') + 1) + ")");
        return Asm.write(node);
    }
}
