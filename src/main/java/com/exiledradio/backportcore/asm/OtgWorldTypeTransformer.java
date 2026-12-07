package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P132: the world type can be picked on Open Terrain Generator's own create-world screen. OTG greys out the
 * overworld's "Preset" button there (a pack such as RLCraft Dregora offers one preset only), and always creates the
 * world as OTG. With this, that button cycles from the preset to every other world type that can be created
 * (Default, Caves &amp; Cliffs, ...), and Create makes the world with the type shown; on the preset it is OTG's as
 * before. Hooks in {@code compat.client.OtgWorldTypeChoice}. Three places:
 * <ul>
 *   <li>{@code KeyEntry.drawEntry}: the overworld's Preset button is enabled (its label shows the choice).</li>
 *   <li>{@code KeyEntry.mousePressed}: opening the preset list for the overworld cycles the choice instead.</li>
 *   <li>{@code OTGGuiDimensionList.confirmClicked}: the world type (and its generator options) is the choice.</li>
 * </ul>
 * Only straight-line code is added; each class is left as OTG wrote it if its shape is not found.
 */
public final class OtgWorldTypeTransformer implements IClassTransformer {

    static final String PATCH = "P132";
    private static final String WHAT = "world type on OTG's create-world screen";
    private static final String ENTRY = "com.pg85.otg.forge.gui.dimensions.base.KeyEntry";
    private static final String LIST = "com.pg85.otg.forge.gui.dimensions.OTGGuiDimensionList";
    private static final String HOOK = "com/exiledradio/backportcore/compat/client/OtgWorldTypeChoice";
    private static final String WORLD_TYPE = "net/minecraft/world/WorldType";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if (ENTRY.equals(transformedName)) {
            return entry(basicClass);
        }
        if (LIST.equals(transformedName)) {
            return list(basicClass);
        }
        return basicClass;
    }

    private static byte[] entry(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        MethodNode draw = Asm.method(node, "drawEntry", "drawEntry", "(IIIIIIIZF)V");
        MethodNode press = Asm.method(node, "mousePressed", "mousePressed", "(IIIIII)Z");
        if (draw == null || press == null) {
            Asm.skipped(PATCH, WHAT, "KeyEntry.drawEntry or mousePressed not found");
            return basicClass;
        }
        // showButtons: the first boolean stored after the "Preset" check.
        VarInsnNode store = null;
        boolean preset = false;
        for (AbstractInsnNode n = draw.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof LdcInsnNode && "Preset".equals(((LdcInsnNode) n).cst)) {
                preset = true;
            } else if (preset && n.getOpcode() == Opcodes.ISTORE) {
                store = (VarInsnNode) n;
                break;
            }
        }
        List<MethodInsnNode> shows = Asm.calls(press, Opcodes.INVOKEVIRTUAL, "net/minecraft/client/Minecraft",
                "displayGuiScreen", "func_147108_a", "(Lnet/minecraft/client/gui/GuiScreen;)V");
        if (store == null || shows.isEmpty()) {
            Asm.skipped(PATCH, WHAT, "KeyEntry's Preset button code not found");
            return basicClass;
        }
        InsnList enable = new InsnList();
        enable.add(new VarInsnNode(Opcodes.ILOAD, store.var));
        enable.add(new VarInsnNode(Opcodes.ALOAD, 0));
        enable.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "showButtons", "(ZLjava/lang/Object;)Z", false));
        enable.add(new VarInsnNode(Opcodes.ISTORE, store.var));
        draw.instructions.insert(store, enable);
        for (MethodInsnNode call : shows) {
            press.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "display",
                    "(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/GuiScreen;)V", false));
        }
        Asm.applied(PATCH + "a", WHAT + " (KeyEntry)");
        return Asm.write(node);
    }

    private static byte[] list(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        MethodNode confirm = Asm.method(node, "confirmClicked", "func_73878_a", "(ZI)V");
        if (confirm == null) {
            Asm.skipped(PATCH, WHAT, "OTGGuiDimensionList.confirmClicked not found");
            return basicClass;
        }
        List<MethodInsnNode> types = Asm.calls(confirm, Opcodes.INVOKESTATIC, WORLD_TYPE, "byName", "func_77130_a",
                "(Ljava/lang/String;)L" + WORLD_TYPE + ";");
        List<MethodInsnNode> options = Asm.calls(confirm, Opcodes.INVOKEVIRTUAL, "net/minecraft/world/WorldSettings",
                "setGeneratorOptions", "func_82750_a", "(Ljava/lang/String;)Lnet/minecraft/world/WorldSettings;");
        if (types.size() != 2 || options.size() != 1) {
            Asm.skipped(PATCH, WHAT, "OTGGuiDimensionList.confirmClicked has " + types.size() + " world type and "
                    + options.size() + " generator option calls (expected 2 and 1)");
            return basicClass;
        }
        for (MethodInsnNode call : types) {
            confirm.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "worldType",
                    "(L" + WORLD_TYPE + ";)L" + WORLD_TYPE + ";", false));
        }
        MethodInsnNode set = options.get(0);
        confirm.instructions.insertBefore(set, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "generatorOptions",
                "(Ljava/lang/String;)Ljava/lang/String;", false));
        Asm.applied(PATCH + "b", WHAT + " (OTGGuiDimensionList)");
        return Asm.write(node);
    }
}
