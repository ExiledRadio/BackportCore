package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P170 (docs/PATCHES.md): six of 1.12.2's criterion triggers also fire Core's {@code backportcore:modern}
 * trigger with the same arguments, for pack criteria only Core can test (today's nbt view, a player predicate, a
 * list of blocks): {@code NativeTriggers.<hook>(player, ...)} at the head of each {@code trigger}. Each call only
 * reads its arguments; nothing on the stack or in the locals changes. The six: {@code VillagerTradeTrigger},
 * {@code CuredZombieVillagerTrigger}, {@code SummonedEntityTrigger}, {@code BrewedPotionTrigger},
 * {@code EnterBlockTrigger} and {@code ItemDurabilityTrigger}.
 */
public final class NativeTriggersTransformer implements IClassTransformer {

    static final String PATCH = "P170";
    private static final String HOOK = "com/exiledradio/backportcore/advancement/NativeTriggers";
    private static final String PKG = "net.minecraft.advancements.critereon.";
    private static final String PLAYER = "Lnet/minecraft/entity/player/EntityPlayerMP;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !transformedName.startsWith(PKG)) {
            return basicClass;
        }
        switch (transformedName.substring(PKG.length())) {
            case "VillagerTradeTrigger":
                return head(basicClass, transformedName, "func_192234_a",
                        "(" + PLAYER + "Lnet/minecraft/entity/passive/EntityVillager;Lnet/minecraft/item/ItemStack;)V", "villagerTrade");
            case "CuredZombieVillagerTrigger":
                return head(basicClass, transformedName, "func_192183_a",
                        "(" + PLAYER + "Lnet/minecraft/entity/monster/EntityZombie;Lnet/minecraft/entity/passive/EntityVillager;)V", "curedZombieVillager");
            case "SummonedEntityTrigger":
                return head(basicClass, transformedName, "func_192229_a", "(" + PLAYER + "Lnet/minecraft/entity/Entity;)V", "summonedEntity");
            case "BrewedPotionTrigger":
                return head(basicClass, transformedName, "func_192173_a", "(" + PLAYER + "Lnet/minecraft/potion/PotionType;)V", "brewedPotion");
            case "EnterBlockTrigger":
                return head(basicClass, transformedName, "func_192193_a", "(" + PLAYER + "Lnet/minecraft/block/state/IBlockState;)V", "enterBlock");
            case "ItemDurabilityTrigger":
                return head(basicClass, transformedName, "func_193158_a", "(" + PLAYER + "Lnet/minecraft/item/ItemStack;I)V", "itemDurabilityChanged");
            default:
                return basicClass;
        }
    }

    private static byte[] head(byte[] bytes, String owner, String srg, String desc, String hook) {
        String what = "pack criteria Core tests (" + owner.substring(PKG.length()) + ".trigger)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "trigger", srg, desc);
        if (m == null) {
            Asm.skipped(PATCH, what, "trigger not found");
            return bytes;
        }
        InsnList call = new InsnList();
        Type[] args = Type.getArgumentTypes(desc);
        for (int i = 0; i < args.length; i++) {
            call.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), i + 1));
        }
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, desc, false));
        m.instructions.insert(call);
        m.maxStack = Math.max(m.maxStack, args.length + 1);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
