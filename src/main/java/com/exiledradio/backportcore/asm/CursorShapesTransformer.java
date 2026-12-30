package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Patch P92 (docs/PATCHES.md): 1.21.9's cursor shapes ({@code presentation.client.CursorShapes}). Each hook is a
 * static call put at the very start of a draw method, so the method itself runs as before:
 * <ul>
 * <li>{@code GuiButton.drawButton(Minecraft, int, int, float)} and every override of it, in any class (mods' buttons
 * often draw themselves without calling {@code super}): {@code CursorShapes.button(this, mouseX, mouseY)}, which looks
 * only at a {@code GuiButton}. A method whose first instruction is a jump target is left alone (code before it would
 * need a stack map frame the method does not have).</li>
 * <li>{@code GuiTextField.drawTextBox()}: {@code CursorShapes.textField(this, this.isEnabled)}.</li>
 * <li>{@code GuiSlot.drawScreen(int, int, float)}: {@code CursorShapes.list(this, visible, mouseX, mouseY,
 * getScrollBarX(), initialClickY, scrollMultiplier)}.</li>
 * </ul>
 */
public final class CursorShapesTransformer implements IClassTransformer {

    static final String PATCH = "P92";
    private static final String HOOKS = "com/exiledradio/backportcore/presentation/client/CursorShapes";
    private static final String BUTTON_DESC = "(Lnet/minecraft/client/Minecraft;IIF)V";
    private static final byte[] DRAW_BUTTON = "drawButton".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] DRAW_BUTTON_SRG = "func_191745_a".getBytes(StandardCharsets.US_ASCII);

    /** For the self-test: how many classes' {@code drawButton} took the hook. */
    private static volatile int buttonClasses;

    /** @return how many button classes the patch reached so far */
    public static int buttonClasses() {
        return buttonClasses;
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        if ("net.minecraft.client.gui.GuiTextField".equals(transformedName)) {
            return textField(basicClass);
        }
        if ("net.minecraft.client.gui.GuiSlot".equals(transformedName)) {
            return list(basicClass);
        }
        if (transformedName.startsWith("java.") || transformedName.startsWith("sun.") || transformedName.startsWith("org.objectweb.")
                || transformedName.startsWith("org.lwjgl.") || transformedName.startsWith("com.google.") || transformedName.startsWith("org.apache.")
                || (!contains(basicClass, DRAW_BUTTON_SRG) && !contains(basicClass, DRAW_BUTTON))) {
            return basicClass;
        }
        return buttons(transformedName, basicClass);
    }

    private static byte[] buttons(String transformedName, byte[] basicClass) {
        boolean vanilla = "net.minecraft.client.gui.GuiButton".equals(transformedName);
        String what = "button cursors (GuiButton.drawButton)";
        ClassNode node;
        try {
            node = Asm.read(basicClass);
        } catch (RuntimeException e) {
            return basicClass;
        }
        int hooked = 0;
        for (MethodNode m : node.methods) {
            if (!Asm.named(m.name, "drawButton", "func_191745_a") || !BUTTON_DESC.equals(m.desc)
                    || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_BRIDGE)) != 0
                    || m.instructions.size() == 0 || startsAtJumpTarget(m)) {
                continue;
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ILOAD, 2));
            call.add(new VarInsnNode(Opcodes.ILOAD, 3));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "button", "(Ljava/lang/Object;II)V", false));
            m.instructions.insert(call);
            hooked++;
        }
        if (hooked == 0) {
            if (vanilla) {
                Asm.skipped(PATCH, what, "drawButton not found");
            }
            return basicClass;
        }
        buttonClasses++;
        if (vanilla) {
            Asm.applied(PATCH, what);
        }
        return Asm.write(node);
    }

    private static byte[] textField(byte[] basicClass) {
        String id = PATCH + "-text";
        String what = "text field cursor (GuiTextField.drawTextBox)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "drawTextBox", "func_146194_f", "()V");
        String enabled = null;
        for (FieldNode f : node.fields) {
            if (Asm.named(f.name, "isEnabled", "field_146226_p") && "Z".equals(f.desc)) {
                enabled = f.name;
            }
        }
        if (m == null || enabled == null || startsAtJumpTarget(m)) {
            Asm.skipped(id, what, m == null ? "drawTextBox not found" : enabled == null ? "isEnabled not found" : "starts at a jump target");
            return basicClass;
        }
        InsnList call = new InsnList();
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, enabled, "Z"));
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "textField", "(Lnet/minecraft/client/gui/GuiTextField;Z)V", false));
        m.instructions.insert(call);
        Asm.applied(id, what);
        return Asm.write(node);
    }

    private static byte[] list(byte[] basicClass) {
        String id = PATCH + "-list";
        String what = "list scroll bar cursor (GuiSlot.drawScreen)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "drawScreen", "func_148128_a", "(IIF)V");
        MethodNode bar = Asm.method(node, "getScrollBarX", "func_148137_d", "()I");
        String click = null;
        String multiplier = null;
        String visible = null;
        for (FieldNode f : node.fields) {
            if (Asm.named(f.name, "initialClickY", "field_148157_o") && "I".equals(f.desc)) {
                click = f.name;
            } else if (Asm.named(f.name, "scrollMultiplier", "field_148170_p") && "F".equals(f.desc)) {
                multiplier = f.name;
            } else if (Asm.named(f.name, "visible", "field_178041_q") && "Z".equals(f.desc)) {
                visible = f.name;
            }
        }
        if (m == null || bar == null || click == null || multiplier == null || visible == null || startsAtJumpTarget(m)) {
            Asm.skipped(id, what, "drawScreen, getScrollBarX or the drag fields not found");
            return basicClass;
        }
        InsnList call = new InsnList();
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, visible, "Z"));
        call.add(new VarInsnNode(Opcodes.ILOAD, 1));
        call.add(new VarInsnNode(Opcodes.ILOAD, 2));
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, bar.name, "()I", false));
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, click, "I"));
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        call.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, multiplier, "F"));
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "list", "(Lnet/minecraft/client/gui/GuiSlot;ZIIIIF)V", false));
        m.instructions.insert(call);
        Asm.applied(id, what);
        return Asm.write(node);
    }

    /** True when a jump or switch targets a label before the method's first instruction (a loop at its start). */
    static boolean startsAtJumpTarget(MethodNode m) {
        Set<LabelNode> leading = new HashSet<LabelNode>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null && i.getOpcode() < 0; i = i.getNext()) {
            if (i instanceof LabelNode) {
                leading.add((LabelNode) i);
            }
        }
        if (leading.isEmpty()) {
            return false;
        }
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof JumpInsnNode && leading.contains(((JumpInsnNode) i).label)) {
                return true;
            }
            if (i instanceof TableSwitchInsnNode) {
                TableSwitchInsnNode t = (TableSwitchInsnNode) i;
                if (leading.contains(t.dflt) || !Collections.disjoint(leading, t.labels)) {
                    return true;
                }
            }
            if (i instanceof LookupSwitchInsnNode) {
                LookupSwitchInsnNode t = (LookupSwitchInsnNode) i;
                if (leading.contains(t.dflt) || !Collections.disjoint(leading, t.labels)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0, n = haystack.length - needle.length; i <= n; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
