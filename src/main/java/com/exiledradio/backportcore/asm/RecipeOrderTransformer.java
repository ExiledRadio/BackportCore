package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P144 (docs/PATCHES.md): {@code CraftingManager.findMatchingRecipe}, {@code findMatchingResult} and
 * {@code getRemainingItems} each loop over {@code REGISTRY}; the loop's {@code REGISTRY.iterator()} becomes
 * {@code RecipeOrder.iterator(REGISTRY)}, which gives the registry's own iterator unless
 * {@code recipes.modernRecipeOrder} is on. Same stack in and out, so no frame changes.
 */
public final class RecipeOrderTransformer implements IClassTransformer {

    static final String PATCH = "P144";
    private static final String WHAT = "today's recipe order (CraftingManager)";
    private static final String TARGET = "net.minecraft.item.crafting.CraftingManager";
    private static final String REGISTRY = "net/minecraft/util/registry/RegistryNamespaced";
    private static final String HOOK = "com/exiledradio/backportcore/recipe/RecipeOrder";
    private static final String GRID = "(Lnet/minecraft/inventory/InventoryCrafting;Lnet/minecraft/world/World;)";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        String[][] methods = {
                {"findMatchingRecipe", "func_192413_b", GRID + "Lnet/minecraft/item/crafting/IRecipe;"},
                {"findMatchingResult", "func_82787_a", GRID + "Lnet/minecraft/item/ItemStack;"},
                {"getRemainingItems", "func_180303_b", GRID + "Lnet/minecraft/util/NonNullList;"}};
        for (String[] spec : methods) {
            MethodNode m = Asm.method(node, spec[0], spec[1], spec[2]);
            List<MethodInsnNode> calls = m == null ? null : Asm.calls(m, Opcodes.INVOKEVIRTUAL, REGISTRY, "iterator", "iterator", "()Ljava/util/Iterator;");
            if (calls == null || calls.size() != 1) {
                Asm.skipped(PATCH, WHAT, spec[0] + (m == null ? " not found" : ": " + calls.size() + " registry loops"));
                return basicClass;
            }
            m.instructions.set(calls.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "iterator",
                    "(L" + REGISTRY + ";)Ljava/util/Iterator;", false));
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
