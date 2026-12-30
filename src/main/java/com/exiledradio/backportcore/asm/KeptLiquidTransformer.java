package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/**
 * Patches P474 to P484 (docs/PATCHES.md): liquids other than a water source in blocks, and what else a kept liquid does.
 * Like {@link BuiltinWaterTransformer}, only without Fluidlogged API, and every hook answers as unpatched where no block
 * keeps a liquid. Runs after it, since both change {@code BlockLiquid} and {@code BlockDynamicLiquid}.
 * <ul>
 *   <li>P474 {@code BlockDynamicLiquid}, Forge's {@code BlockFluidBase}, {@code BlockFluidClassic} and {@code
 *       BlockFluidFinite} and every class below them: what a liquid sets changes the liquid a block keeps, and
 *       Forge's fluids see their own kind in blocks.</li>
 *   <li>P475 {@code BlockLiquid.checkForMixing}: lava may look at the water beside it through open sides only.</li>
 *   <li>P476 {@code World}'s, Phosphor's and Alfheim's reads of a block's light: kept lava glows.</li>
 *   <li>P477 {@code Entity.doBlockCollisions}: a kept fluid touches who stands in it.</li>
 *   <li>P478 {@code BlockFire}: a block that keeps water does not burn.</li>
 *   <li>P479 {@code FluidUtil}: other mods' containers and pumps take and give kept liquids.</li>
 *   <li>P480 {@code World.getRedstonePower}: a kept fluid that gives power gives it.</li>
 *   <li>P481 {@code Template}: structure blocks save and place kept liquids.</li>
 *   <li>P482 {@code CommandClone.execute}: so does {@code /clone}.</li>
 *   <li>P483 {@code BlockFluidBase.shouldSideBeRendered}: the faces of a kept fluid.</li>
 *   <li>P484 {@code updateTick} of Forge's fluids: marks the fluid that ticks, as P118 does for water and lava.</li>
 * </ul>
 */
public final class KeptLiquidTransformer implements IClassTransformer {

    private static final String WATER_HOOKS = "com/exiledradio/backportcore/waterlog/builtin/WaterHooks";
    private static final String HOOKS = "com/exiledradio/backportcore/waterlog/builtin/LiquidHooks";
    private static final String CONTAINERS = "com/exiledradio/backportcore/waterlog/builtin/LiquidContainers";
    private static final String CLIENT = "com/exiledradio/backportcore/waterlog/builtin/client/WaterRender";
    private static final String FLUIDS = "net/minecraftforge/fluids/BlockFluid";
    /** Where a class file has the size of its constant pool. */
    private static final int POOL_COUNT_AT = 8;
    /** updateTick, as mods and as the development environment name it, and Forge's own names. */
    private static final byte[][] FLUID_METHODS = {
            "func_180650_b".getBytes(StandardCharsets.UTF_8), "updateTick".getBytes(StandardCharsets.UTF_8),
            "displaceIfPossible".getBytes(StandardCharsets.UTF_8), "flowIntoBlock".getBytes(StandardCharsets.UTF_8)};
    /** Classes looked up as a superclass, by internal name. */
    private static final Map<String, Boolean> IS_FLUID = new ConcurrentHashMap<String, Boolean>();

    private static final String BLOCK = "Lnet/minecraft/block/Block;";
    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
    private static final String POS = "Lnet/minecraft/util/math/BlockPos;";
    private static final String ACCESS = "Lnet/minecraft/world/IBlockAccess;";
    private static final String WORLD = "Lnet/minecraft/world/World;";
    private static final String FACING = "Lnet/minecraft/util/EnumFacing;";
    private static final String ENTITY = "Lnet/minecraft/entity/Entity;";
    private static final String PLAYER = "Lnet/minecraft/entity/player/EntityPlayer;";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String HANDLER = "Lnet/minecraftforge/fluids/capability/IFluidHandler;";
    private static final String FLUID_STACK = "Lnet/minecraftforge/fluids/FluidStack;";
    private static final String RESULT = "Lnet/minecraftforge/fluids/FluidActionResult;";
    private static final String TEMPLATE = "Lnet/minecraft/world/gen/structure/template/Template;";
    private static final String PLACEMENT = "Lnet/minecraft/world/gen/structure/template/PlacementSettings;";
    private static final String NBT = "Lnet/minecraft/nbt/NBTTagCompound;";
    private static final String SENDER = "Lnet/minecraft/command/ICommandSender;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        switch (transformedName) {
            case "net.minecraft.block.BlockLiquid":
            case "net.minecraft.block.BlockDynamicLiquid":
            case "net.minecraft.block.BlockFire":
            case "net.minecraft.entity.Entity":
            case "net.minecraft.world.World":
            case "net.minecraft.world.gen.structure.template.Template":
            case "net.minecraft.command.CommandClone":
            case "net.minecraftforge.fluids.FluidUtil":
            case "net.minecraftforge.fluids.BlockFluidBase":
            case "me.jellysquid.mods.phosphor.mod.world.lighting.LightingEngine":
            case "dev.redstudio.alfheim.lighting.LightingEngine":
                return BuiltinWaterTransformer.off() ? basicClass : patch(transformedName, basicClass);
            default:
                return isFluid(basicClass) && !BuiltinWaterTransformer.off() ? patch(transformedName, basicClass) : basicClass;
        }
    }

    /**
     * @return whether the class is another mod's fluid block, however far below Forge's. Every class of every mod comes
     *     by here: its superclass rules most out, and of the rest only one that has a fluid's own methods is looked into.
     */
    private static boolean isFluid(byte[] bytes) {
        String parent = superName(bytes);
        if (parent == null || parent.startsWith("java/") || parent.startsWith("net/minecraft/")) {
            return false;
        }
        boolean likely = parent.startsWith(FLUIDS);
        for (int i = 0; i < FLUID_METHODS.length && !likely; i++) {
            likely = BuiltinWaterTransformer.contains(bytes, FLUID_METHODS[i]);
        }
        return likely && isFluid(parent);
    }

    /** The superclass's internal name, read from the constant pool alone: ASM's reader goes through the methods too. */
    @Nullable
    private static String superName(byte[] b) {
        int[] entries = new int[unsignedShort(b, POOL_COUNT_AT)];
        int at = POOL_COUNT_AT + 2;
        for (int k = 1; k < entries.length; k++) {
            entries[k] = at;
            switch (b[at]) {
                case 1: // text
                    at += 3 + unsignedShort(b, at + 1);
                    break;
                case 5: // long and double take two entries
                case 6:
                    at += 9;
                    k++;
                    break;
                case 7: // a class, text, method type, module or package
                case 8:
                case 16:
                case 19:
                case 20:
                    at += 3;
                    break;
                case 15: // a method handle
                    at += 4;
                    break;
                default:
                    at += 5;
            }
        }
        int parent = unsignedShort(b, at + 4);
        if (parent == 0) {
            return null;
        }
        int text = entries[unsignedShort(b, entries[parent] + 1)];
        return new String(b, text + 3, unsignedShort(b, text + 1), StandardCharsets.UTF_8);
    }

    private static int unsignedShort(byte[] b, int at) {
        return (b[at] & 0xFF) << 8 | b[at + 1] & 0xFF;
    }

    private static boolean isFluid(@Nullable String name) {
        if (name == null || name.startsWith("java/") || name.startsWith("net/minecraft/")) {
            return false;
        }
        if (name.startsWith(FLUIDS)) {
            return true;
        }
        Boolean known = IS_FLUID.get(name);
        if (known == null) {
            try {
                byte[] bytes = Launch.classLoader.getClassBytes(name.replace('/', '.'));
                known = bytes != null && isFluid(new ClassReader(bytes).getSuperName());
            } catch (IOException | RuntimeException e) {
                known = false;
            }
            IS_FLUID.put(name, known);
        }
        return known;
    }

    /** @return the patched class, or the same bytes when nothing in it changed */
    private static byte[] patch(String className, byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        boolean changed;
        switch (className) {
            case "net.minecraft.block.BlockLiquid":
                changed = mixing(node);
                break;
            case "net.minecraft.block.BlockFire":
                changed = fire(node);
                break;
            case "net.minecraft.entity.Entity":
                changed = touched(node);
                break;
            case "net.minecraft.world.World":
                changed = light(node, className) | power(node);
                break;
            case "net.minecraft.world.gen.structure.template.Template":
                changed = structures(node);
                break;
            case "net.minecraft.command.CommandClone":
                changed = clone(node);
                break;
            case "net.minecraftforge.fluids.FluidUtil":
                changed = containers(node);
                break;
            case "me.jellysquid.mods.phosphor.mod.world.lighting.LightingEngine":
            case "dev.redstudio.alfheim.lighting.LightingEngine":
                changed = light(node, className);
                break;
            default:
                changed = liquid(node, className);
        }
        return changed ? Asm.write(node) : bytes;
    }

    // ---- the liquids' own code ----

    private static boolean liquid(ClassNode node, String className) {
        boolean forge = !className.equals("net.minecraft.block.BlockDynamicLiquid");
        int swapped = 0;
        for (MethodNode m : node.methods) {
            boolean isStatic = (m.access & Opcodes.ACC_STATIC) != 0;
            // BlockDynamicLiquid's reads are P106's.
            swapped += forge ? reads(m, isStatic) : 0;
            swapped += isStatic ? 0 : writes(m);
        }
        if (className.equals("net.minecraftforge.fluids.BlockFluidBase")) {
            fluidSides(node);
        }
        if (className.equals("net.minecraftforge.fluids.BlockFluidClassic") || className.equals("net.minecraftforge.fluids.BlockFluidFinite")) {
            MethodNode tick = Asm.method(node, "updateTick", "func_180650_b", "(" + WORLD + POS + STATE + "Ljava/util/Random;)V");
            if (tick == null) {
                Asm.skipped("P484", "fluids run through open sides", "updateTick not found in " + className);
            } else {
                BuiltinWaterTransformer.markTicking(tick);
                Asm.applied("P484", "fluids run through open sides (" + className + ".updateTick)");
            }
        }
        if (swapped > 0) {
            Asm.applied("P474", "liquids run into and out of blocks (" + className + ", " + swapped + " reads and changes)");
        }
        return true;
    }

    /** P474: a fluid's block reads see the fluid other blocks keep. */
    private static int reads(MethodNode m, boolean isStatic) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            MethodInsnNode call = worldCall(insn);
            if (call == null) {
                continue;
            }
            if (Asm.named(call.name, "getBlockState", "func_180495_p") && call.desc.equals("(" + POS + ")" + STATE)) {
                if (isStatic) {
                    swap(m, call, HOOKS, "anyFluid", "(" + ACCESS + POS + ")" + STATE);
                } else {
                    m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
                    swap(m, call, WATER_HOOKS, "view", "(" + ACCESS + POS + BLOCK + ")" + STATE);
                }
                n++;
            } else if (!isStatic && Asm.named(call.name, "isAirBlock", "func_175623_d") && call.desc.equals("(" + POS + ")Z")) {
                m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
                swap(m, call, HOOKS, "isAir", "(" + ACCESS + POS + BLOCK + ")Z");
                n++;
            }
        }
        return n;
    }

    /** P474: what a liquid sets changes the liquid a block keeps, and leaves the block. */
    private static int writes(MethodNode m) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            MethodInsnNode call = worldCall(insn);
            if (call == null || call.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                continue;
            }
            String hook = null;
            String args = null;
            if (Asm.named(call.name, "setBlockState", "func_180501_a") && call.desc.equals("(" + POS + STATE + "I)Z")) {
                hook = "set";
                args = POS + STATE + "I";
            } else if (Asm.named(call.name, "setBlockState", "func_175656_a") && call.desc.equals("(" + POS + STATE + ")Z")) {
                hook = "set";
                args = POS + STATE;
            } else if (Asm.named(call.name, "setBlockToAir", "func_175698_g") && call.desc.equals("(" + POS + ")Z")) {
                hook = "clear";
                args = POS;
            }
            if (hook != null) {
                m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
                swap(m, call, HOOKS, hook, "(" + WORLD + args + BLOCK + ")Z");
                n++;
            }
        }
        return n;
    }

    /** @return the instruction as a call on a world or block access, or null */
    private static MethodInsnNode worldCall(AbstractInsnNode insn) {
        if (!(insn instanceof MethodInsnNode)) {
            return null;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        boolean access = call.getOpcode() == Opcodes.INVOKEINTERFACE && call.owner.equals("net/minecraft/world/IBlockAccess");
        boolean world = call.getOpcode() == Opcodes.INVOKEVIRTUAL
                && (call.owner.equals("net/minecraft/world/World") || call.owner.equals("net/minecraft/world/WorldServer"));
        return access || world ? call : null;
    }

    private static void fluidSides(ClassNode node) {
        MethodNode side = Asm.method(node, "shouldSideBeRendered", "func_176225_a", "(" + STATE + ACCESS + POS + FACING + ")Z");
        if (side != null) {
            BuiltinWaterTransformer.headInt(side, CLIENT, "keptSide", "(" + STATE + ACCESS + POS + FACING + ")I", 1, 2, 3, 4);
            Asm.applied("P483", "a kept fluid's faces (BlockFluidBase.shouldSideBeRendered)");
        } else if (FMLLaunchHandler.side().isServer()) {
            Asm.STATE.put("P483", "no shouldSideBeRendered (a dedicated server)");
        } else {
            Asm.skipped("P483", "a kept fluid's faces", "shouldSideBeRendered not found");
        }
    }

    private static boolean mixing(ClassNode node) {
        int n = 0;
        MethodNode mix = Asm.method(node, "checkForMixing", "func_176365_e", "(" + WORLD + POS + STATE + ")Z");
        for (AbstractInsnNode insn : mix == null ? new AbstractInsnNode[0] : mix.instructions.toArray()) {
            // P106 has already turned the read into its view.
            if (insn.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) insn).owner.equals(WATER_HOOKS)
                    && ((MethodInsnNode) insn).name.equals("view")) {
                mix.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 2));
                swap(mix, (MethodInsnNode) insn, WATER_HOOKS, "mixView", "(" + ACCESS + POS + POS + ")" + STATE);
                n++;
            }
        }
        return done(n, 1, "P475", "lava and kept water meet through open sides (BlockLiquid.checkForMixing)");
    }

    // ---- light, entities, fire, redstone ----

    private static boolean light(ClassNode node, String className) {
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode) || !((MethodInsnNode) insn).name.equals("getLightValue")) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.getOpcode() == Opcodes.INVOKEINTERFACE && call.desc.equals("(" + ACCESS + POS + ")I")) {
                    swap(m, call, HOOKS, "lightValue", "(" + STATE + ACCESS + POS + ")I");
                    n++;
                } else if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.desc.equals("(" + STATE + ACCESS + POS + ")I")) {
                    swap(m, call, HOOKS, "lightValue", "(" + BLOCK + STATE + ACCESS + POS + ")I");
                    n++;
                }
            }
        }
        return done(n, 1, "P476", "kept lava glows (" + className + ")");
    }

    private static boolean power(ClassNode node) {
        MethodNode m = Asm.method(node, "getRedstonePower", "func_175651_c", "(" + POS + FACING + ")I");
        int n = m == null ? 0 : atReturns(m, Opcodes.IRETURN, HOOKS, "power", "(I" + WORLD + POS + FACING + ")I", 0, 1, 2);
        return done(n, 1, "P480", "a kept fluid's redstone power (World.getRedstonePower)");
    }

    private static boolean touched(ClassNode node) {
        int n = 0;
        MethodNode m = Asm.method(node, "doBlockCollisions", "func_145775_I", "()V");
        for (AbstractInsnNode insn : m == null ? new AbstractInsnNode[0] : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && Asm.named(((MethodInsnNode) insn).name, "onEntityCollision", "func_180634_a")) {
                swap(m, (MethodInsnNode) insn, HOOKS, "collide", "(" + BLOCK + WORLD + POS + STATE + ENTITY + ")V");
                n++;
            }
        }
        return done(n, 1, "P477", "kept fluids touch entities (Entity.doBlockCollisions)");
    }

    private static boolean fire(ClassNode node) {
        int n = 0;
        String args = "(" + ACCESS + POS + FACING + ")";
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL || !((MethodInsnNode) insn).desc.startsWith(args)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                String hook = call.name.equals("getFlammability") ? "flammability" : call.name.equals("getFireSpreadSpeed") ? "fireSpreadSpeed"
                        : call.name.equals("isFlammable") ? "flammable" : null;
                if (hook != null) {
                    swap(m, call, HOOKS, hook, "(" + BLOCK + ACCESS + POS + FACING + ")" + (hook.equals("flammable") ? "Z" : "I"));
                    n++;
                }
            }
        }
        return done(n, 3, "P478", "blocks that keep water do not burn (BlockFire)");
    }

    // ---- containers, structures, /clone ----

    private static boolean containers(ClassNode node) {
        int n = 0;
        MethodNode m = Asm.method(node, "getFluidHandler", "getFluidHandler", "(" + WORLD + POS + FACING + ")" + HANDLER);
        if (m != null) {
            n += Math.min(1, atReturns(m, Opcodes.ARETURN, CONTAINERS, "handler", "(" + HANDLER + WORLD + POS + ")" + HANDLER, 0, 1));
        }
        m = Asm.method(node, "tryPickUpFluid", "tryPickUpFluid", "(" + STACK + PLAYER + WORLD + POS + FACING + ")" + RESULT);
        if (m != null) {
            headAnswer(m, "pickUp", "(" + STACK + PLAYER + WORLD + POS + ")" + RESULT, false, 0, 1, 2, 3);
            n++;
        }
        m = Asm.method(node, "tryPlaceFluid", "tryPlaceFluid", "(" + PLAYER + WORLD + POS + HANDLER + FLUID_STACK + ")Z");
        if (m != null) {
            headAnswer(m, "place", "(" + PLAYER + WORLD + POS + HANDLER + FLUID_STACK + ")Ljava/lang/Boolean;", true, 0, 1, 2, 3, 4);
            n++;
        }
        return done(n, 3, "P479", "containers and pumps at blocks that keep liquids (FluidUtil)");
    }

    private static boolean structures(ClassNode node) {
        int n = 0;
        MethodNode m = Asm.method(node, "takeBlocksFromWorld", "func_186254_a", "(" + WORLD + POS + POS + "Z" + BLOCK + ")V");
        if (m != null) {
            n += Math.min(1, atReturns(m, Opcodes.RETURN, HOOKS, "saved", "(" + TEMPLATE + WORLD + POS + POS + ")V", 0, 1, 2, 3));
        }
        m = Asm.method(node, "writeToNBT", "func_189552_a", "(" + NBT + ")" + NBT);
        if (m != null) {
            n += Math.min(1, atReturns(m, Opcodes.ARETURN, HOOKS, "written", "(" + NBT + TEMPLATE + ")" + NBT, 0));
        }
        m = Asm.method(node, "read", "func_186256_b", "(" + NBT + ")V");
        if (m != null) {
            n += Math.min(1, atReturns(m, Opcodes.RETURN, HOOKS, "read", "(" + TEMPLATE + NBT + ")V", 0, 1));
        }
        m = Asm.method(node, "addBlocksToWorld", "func_189960_a",
                "(" + WORLD + POS + "Lnet/minecraft/world/gen/structure/template/ITemplateProcessor;" + PLACEMENT + "I)V");
        for (AbstractInsnNode insn : m == null ? new AbstractInsnNode[0] : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                InsnList call = BuiltinWaterTransformer.loads(0, 1, 2, 4);
                call.add(new VarInsnNode(Opcodes.ILOAD, 5));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "placed", "(" + TEMPLATE + WORLD + POS + PLACEMENT + "I)V", false));
                m.instructions.insertBefore(insn, call);
            }
        }
        return done(m == null ? n : n + 1, 4, "P481", "structure blocks keep liquids (Template)");
    }

    private static boolean clone(ClassNode node) {
        MethodNode m = Asm.method(node, "execute", "func_184881_a", "(Lnet/minecraft/server/MinecraftServer;" + SENDER + "[Ljava/lang/String;)V");
        int n = 0;
        if (m != null) {
            n = atReturns(m, Opcodes.RETURN, HOOKS, "cloned", "(" + SENDER + ")V", 2);
            InsnList head = BuiltinWaterTransformer.loads(2, 3);
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "beforeClone", "(" + SENDER + "[Ljava/lang/String;)V", false));
            BuiltinWaterTransformer.insertHead(m, head);
        }
        return done(n, 1, "P482", "/clone keeps liquids (CommandClone.execute)");
    }

    // ---- small tools ----

    /** Turns a call into the static hook; whatever else the hook takes is already on the stack. */
    private static void swap(MethodNode m, MethodInsnNode call, String owner, String hook, String desc) {
        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, owner, hook, desc, false));
    }

    /** Before every return: calls the hook with the value on the stack, if any, and these object locals. */
    private static int atReturns(MethodNode m, int returnOp, String owner, String hook, String desc, int... locals) {
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == returnOp) {
                InsnList call = BuiltinWaterTransformer.loads(locals);
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, hook, desc, false));
                m.instructions.insertBefore(insn, call);
                n++;
            }
        }
        return n;
    }

    /** Head: {@code r = LiquidContainers.hook(locals); if (r != null) return r;}, unboxed for a boolean method. */
    private static void headAnswer(MethodNode m, String hook, String desc, boolean unbox, int... locals) {
        InsnList head = BuiltinWaterTransformer.loads(locals);
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONTAINERS, hook, desc, false));
        head.add(new InsnNode(Opcodes.DUP));
        LabelNode go = new LabelNode();
        head.add(new JumpInsnNode(Opcodes.IFNULL, go));
        if (unbox) {
            head.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Boolean", "booleanValue", "()Z", false));
        }
        head.add(new InsnNode(unbox ? Opcodes.IRETURN : Opcodes.ARETURN));
        head.add(go);
        String type = unbox ? "java/lang/Boolean" : "net/minecraftforge/fluids/FluidActionResult";
        head.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {type}));
        head.add(new InsnNode(Opcodes.POP));
        BuiltinWaterTransformer.insertHead(m, head);
    }

    private static boolean done(int found, int wanted, String patch, String what) {
        if (found >= wanted) {
            Asm.applied(patch, what);
        } else {
            Asm.skipped(patch, what, "found " + found + " of " + wanted + " places");
        }
        return found > 0;
    }
}
