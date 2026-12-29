package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Buttons, text boxes and sliders as each version draws them (docs/PATCHES.md). Each patch passes a constant through a
 * static call of {@code PresentationHooks}, or has a call answered by one; without a backport the hook answers as 1.12.2.
 * <ul>
 *   <li>P12 {@code GuiButton.drawButton} and Forge's {@code GuiButtonExt.drawButton}: the label colors
 *       {@code 14737632} (normal) and {@code 16777120} (hovered) pass through {@code buttonTextColor} (1.15: white).</li>
 *   <li>P58 {@code GuiRecipeBook.render}: its one {@code searchBar.drawTextBox()} becomes {@code recipeSearchBox}.</li>
 *   <li>P61 {@code GuiTextField.drawTextBox}: the frame's color ({@code -6250336}) passes through
 *       {@code textFieldFrame(field, color)} (1.16: white while focused).</li>
 *   <li>P62 the sliders' {@code mouseDragged} ({@code GuiOptionSlider}, {@code GuiSlider}, the sound screen's
 *       {@code GuiScreenOptionsSounds$Button}, Forge's {@code GuiSlider}): the handle's texture row ({@code 66}) passes
 *       through {@code sliderHandleRow(button, row)} (1.14: the hovered button's row, 86, under the mouse).</li>
 * </ul>
 * P61 and P62 load {@code this} before the constant for their hook; that adds a stack slot, never a local.
 * A class whose shape is not the expected one is left unchanged (logged), never half-patched.
 */
public final class WidgetLooksTransformer implements IClassTransformer {

    private static final String GUI_BUTTON = "net/minecraft/client/gui/GuiButton";
    private static final String GUI_TEXT_FIELD = "net/minecraft/client/gui/GuiTextField";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.gui.GuiButton":
            case "net.minecraftforge.fml.client.config.GuiButtonExt":
                return buttons(transformedName, basicClass);
            case "net.minecraft.client.gui.recipebook.GuiRecipeBook":
                return recipeBook(basicClass);
            case "net.minecraft.client.gui.GuiTextField":
                return textField(basicClass);
            case "net.minecraft.client.gui.GuiOptionSlider":
            case "net.minecraft.client.gui.GuiSlider":
            case "net.minecraft.client.gui.GuiScreenOptionsSounds$Button":
                return slider(transformedName, basicClass, 2);
            case "net.minecraftforge.fml.client.config.GuiSlider":
                return slider(transformedName, basicClass, 1);
            default:
                return basicClass;
        }
    }

    private static byte[] buttons(String cls, byte[] bytes) {
        String what = "button label colors (" + cls.substring(cls.lastIndexOf('.') + 1) + ".drawButton)";
        ClassNode node = Asm.read(bytes);
        MethodNode draw = Asm.method(node, "drawButton", "func_191745_a", "(Lnet/minecraft/client/Minecraft;IIF)V");
        if (draw == null) {
            Asm.skipped("P12", what, "drawButton not found");
            return bytes;
        }
        int normal = Asm.constants(draw, 14737632).size();
        int hovered = Asm.constants(draw, 16777120).size();
        if (normal != 1 || hovered != 1) {
            Asm.skipped("P12", what, "unexpected shape (" + normal + " normal, " + hovered + " hovered color constants)");
            return bytes;
        }
        Asm.wrapConstants(draw, 14737632, "buttonTextColor", "(I)I");
        Asm.wrapConstants(draw, 16777120, "buttonTextColor", "(I)I");
        Asm.applied("P12", what);
        return Asm.write(node);
    }

    private static byte[] recipeBook(byte[] bytes) {
        String what = "recipe book search box (GuiRecipeBook.render)";
        ClassNode node = Asm.read(bytes);
        MethodNode render = Asm.method(node, "render", "func_191861_a", "(IIF)V");
        if (render == null) {
            Asm.skipped("P58", what, "render not found");
            return bytes;
        }
        String field = "net/minecraft/client/gui/GuiTextField";
        int n = Asm.calls(render, Opcodes.INVOKEVIRTUAL, field, "drawTextBox", "func_146194_f", "()V").size();
        if (n != 1) {
            Asm.skipped("P58", what, "unexpected shape (" + n + " drawTextBox calls)");
            return bytes;
        }
        Asm.swapCalls(render, Opcodes.INVOKEVIRTUAL, field, "drawTextBox", "func_146194_f", "()V", "recipeSearchBox", "(L" + field + ";)V");
        Asm.applied("P58", what);
        return Asm.write(node);
    }

    private static byte[] textField(byte[] bytes) {
        String what = "text field frame (GuiTextField.drawTextBox)";
        ClassNode node = Asm.read(bytes);
        MethodNode draw = Asm.method(node, "drawTextBox", "func_146194_f", "()V");
        if (draw == null) {
            Asm.skipped("P61", what, "drawTextBox not found");
            return bytes;
        }
        List<LdcInsnNode> frame = Asm.constants(draw, -6250336);
        if (frame.size() != 1) {
            Asm.skipped("P61", what, "unexpected shape (" + frame.size() + " frame colors)");
            return bytes;
        }
        withThis(draw, frame.get(0), "textFieldFrame", "(L" + GUI_TEXT_FIELD + ";I)I");
        Asm.applied("P61", what);
        return Asm.write(node);
    }

    private static byte[] slider(String cls, byte[] bytes, int expected) {
        String what = "slider handle (" + cls.substring(cls.lastIndexOf('.') + 1) + ".mouseDragged)";
        ClassNode node = Asm.read(bytes);
        MethodNode drag = Asm.method(node, "mouseDragged", "func_146119_b", "(Lnet/minecraft/client/Minecraft;II)V");
        if (drag == null) {
            Asm.skipped("P62", what, "mouseDragged not found");
            return bytes;
        }
        List<AbstractInsnNode> rows = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn = drag.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) insn).operand == 66) {
                rows.add(insn);
            }
        }
        if (rows.size() != expected) {
            Asm.skipped("P62", what, "unexpected shape (" + rows.size() + " handle rows)");
            return bytes;
        }
        for (AbstractInsnNode row : rows) {
            withThis(drag, row, "sliderHandleRow", "(L" + GUI_BUTTON + ";I)I");
        }
        Asm.applied("P62", what);
        return Asm.write(node);
    }

    /** {@code this} before the int constant, the hook after it: the constant becomes {@code hook(this, constant)}. */
    private static void withThis(MethodNode m, AbstractInsnNode constant, String hook, String desc) {
        m.instructions.insertBefore(constant, new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.insert(constant, new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.PRESENTATION_HOOKS, hook, desc, false));
    }
}
