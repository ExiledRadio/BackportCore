package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The chat as each version draws it (docs/PATCHES.md). Each patch changes who answers a call (an instance call becomes a
 * static call of {@code PresentationHooks} with the same arguments) or passes a constant through one.
 * <ul>
 *   <li>P13 {@code GuiIngame.renderGameOverlay} and Forge's {@code GuiIngameForge.renderChat}: the chat's
 *       {@code drawChat(updateCounter)} call becomes {@code PresentationHooks.drawChat(chat, updateCounter)}.</li>
 *   <li>P14 {@code GuiChat}: both {@code getChatComponent(x, y)} calls ({@code drawScreen}'s hover and
 *       {@code mouseClicked}'s click) go through {@code chatComponent}, and the input box's color
 *       ({@code Integer.MIN_VALUE} in {@code drawScreen}) through {@code chatBoxColor}.</li>
 * </ul>
 * A class whose shape is not the expected one is left unchanged (logged), never half-patched.
 */
public final class ChatTransformer implements IClassTransformer {

    private static final String GUI_NEW_CHAT = "net/minecraft/client/gui/GuiNewChat";
    private static final String COMPONENT = "Lnet/minecraft/util/text/ITextComponent;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.gui.GuiIngame":
                return chatRender(basicClass, "renderGameOverlay", "func_175180_a", "(F)V", "GuiIngame.renderGameOverlay");
            case "net.minecraftforge.client.GuiIngameForge":
                return chatRender(basicClass, "renderChat", "renderChat", "(II)V", "GuiIngameForge.renderChat");
            case "net.minecraft.client.gui.GuiChat":
                return chatScreen(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] chatRender(byte[] bytes, String mcp, String srg, String desc, String what) {
        what = "chat drawing (" + what + ")";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped("P13", what, "method not found");
            return bytes;
        }
        int n = Asm.calls(m, Opcodes.INVOKEVIRTUAL, GUI_NEW_CHAT, "drawChat", "func_146230_a", "(I)V").size();
        if (n != 1) {
            Asm.skipped("P13", what, "unexpected shape (" + n + " drawChat calls)");
            return bytes;
        }
        Asm.swapCalls(m, Opcodes.INVOKEVIRTUAL, GUI_NEW_CHAT, "drawChat", "func_146230_a", "(I)V", "drawChat", "(L" + GUI_NEW_CHAT + ";I)V");
        Asm.applied("P13", what);
        return Asm.write(node);
    }

    private static byte[] chatScreen(byte[] bytes) {
        String what = "chat screen (GuiChat)";
        ClassNode node = Asm.read(bytes);
        MethodNode draw = Asm.method(node, "drawScreen", "func_73863_a", "(IIF)V");
        MethodNode click = Asm.method(node, "mouseClicked", "func_73864_a", "(III)V");
        if (draw == null || click == null) {
            Asm.skipped("P14", what, "drawScreen or mouseClicked not found");
            return bytes;
        }
        String compDesc = "(II)" + COMPONENT;
        int inDraw = Asm.calls(draw, Opcodes.INVOKEVIRTUAL, GUI_NEW_CHAT, "getChatComponent", "func_146236_a", compDesc).size();
        int inClick = Asm.calls(click, Opcodes.INVOKEVIRTUAL, GUI_NEW_CHAT, "getChatComponent", "func_146236_a", compDesc).size();
        int box = Asm.constants(draw, Integer.MIN_VALUE).size();
        if (inDraw != 1 || inClick != 1 || box != 1) {
            Asm.skipped("P14", what, "unexpected shape (" + inDraw + "/" + inClick + " getChatComponent calls, " + box + " box colors)");
            return bytes;
        }
        String hook = "(L" + GUI_NEW_CHAT + ";II)" + COMPONENT;
        Asm.swapCalls(draw, Opcodes.INVOKEVIRTUAL, GUI_NEW_CHAT, "getChatComponent", "func_146236_a", compDesc, "chatComponent", hook);
        Asm.swapCalls(click, Opcodes.INVOKEVIRTUAL, GUI_NEW_CHAT, "getChatComponent", "func_146236_a", compDesc, "chatComponent", hook);
        Asm.wrapConstants(draw, Integer.MIN_VALUE, "chatBoxColor", "(I)I");
        Asm.applied("P14", what);
        return Asm.write(node);
    }
}
