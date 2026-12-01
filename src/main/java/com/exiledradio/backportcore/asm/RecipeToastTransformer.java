package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P66 (docs/PATCHES.md): 1.13's recipe icon on the "New Recipes Unlocked!" toast. {@code RecipeToast.draw}
 * calls {@code PresentationHooks.recipeToastIcon(GuiToast)} right before it draws the recipe's output, so the crafting
 * table is drawn small in the corner behind it, as 1.13 draws a crafting recipe's toast. The call takes the toast GUI
 * from local 1 and leaves the stack as it was. A class whose shape differs is left as it is, with one line in the log.
 *
 * <p>Patch P94: 1.13's one toast for every recipe. {@code RecipeToast.addOrUpdate(GuiToast, IRecipe)}, which the
 * recipe book packet calls for each crafting recipe unlocked, becomes {@code PresentationHooks.recipeUnlocked(toasts,
 * recipe)}: the recipe joins Core's {@code RecipeUnlockToast} with the crafting table as its block, the toast the
 * smelting books' recipes join, so a crafting and a cooking recipe unlocked together show one toast, not two stacked.
 * Only 1.12.2's body (one {@code getToast}, one {@code new RecipeToast}, one {@code addRecipeOutput}) is replaced;
 * anything else is left as it is, with one line in the log, and vanilla's toast keeps P66's icon.
 */
public final class RecipeToastTransformer implements IClassTransformer {

    static final String PATCH = "P66";
    static final String PATCH_ONE = "P94";
    private static final String TOAST = "net/minecraft/client/gui/toasts/RecipeToast";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraft.client.gui.toasts.RecipeToast".equals(transformedName)) {
            return basicClass;
        }
        return patch(basicClass);
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        boolean icon = icon(node);
        boolean one = oneToast(node);
        return icon || one ? Asm.write(node) : basicClass;
    }

    private static boolean icon(ClassNode node) {
        String what = "recipe toast icon (RecipeToast.draw)";
        MethodNode m = Asm.method(node, "draw", "func_193653_a",
                "(Lnet/minecraft/client/gui/toasts/GuiToast;J)Lnet/minecraft/client/gui/toasts/IToast$Visibility;");
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return false;
        }
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/client/renderer/RenderItem",
                "renderItemAndEffectIntoGUI", "func_184391_a", "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;II)V");
        if (calls.size() != 1) {
            Asm.skipped(PATCH, what, calls.size() + " item draws");
            return false;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/presentation/client/PresentationHooks",
                "recipeToastIcon", "(Lnet/minecraft/client/gui/toasts/GuiToast;)V", false));
        m.instructions.insertBefore(calls.get(0), hook);
        Asm.applied(PATCH, what);
        return true;
    }

    private static boolean oneToast(ClassNode node) {
        String what = "one recipe toast (RecipeToast.addOrUpdate)";
        String desc = "(Lnet/minecraft/client/gui/toasts/GuiToast;Lnet/minecraft/item/crafting/IRecipe;)V";
        MethodNode m = Asm.method(node, "addOrUpdate", "func_193665_a", desc);
        if (m == null || (m.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH_ONE, what, m == null ? "method not found" : "not static");
            return false;
        }
        int gets = Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/client/gui/toasts/GuiToast", "getToast", "func_192990_a",
                "(Ljava/lang/Class;Ljava/lang/Object;)Lnet/minecraft/client/gui/toasts/IToast;").size();
        int adds = Asm.calls(m, Opcodes.INVOKEVIRTUAL, TOAST, "addRecipeOutput", "func_193664_a", "(Lnet/minecraft/item/ItemStack;)V").size();
        int news = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.NEW && TOAST.equals(((TypeInsnNode) insn).desc)) {
                news++;
            }
        }
        if (gets != 1 || news != 1 || adds != 1) {
            Asm.skipped(PATCH_ONE, what, "unexpected shape (" + gets + " getToast, " + news + " new RecipeToast, " + adds + " addRecipeOutput)");
            return false;
        }
        InsnList body = new InsnList();
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new VarInsnNode(Opcodes.ALOAD, 1));
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/presentation/client/PresentationHooks",
                "recipeUnlocked", desc, false));
        body.add(new InsnNode(Opcodes.RETURN));
        m.instructions.clear();
        m.instructions.add(body);
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) {
            m.localVariables.clear();
        }
        Asm.applied(PATCH_ONE, what);
        return true;
    }
}
