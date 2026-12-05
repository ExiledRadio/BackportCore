package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P124 (docs/PATCHES.md): 1.13's room check for mobs placed at chunk generation.
 *
 * <p>{@code WorldEntitySpawner.performWorldGenSpawning} asks only that the two blocks at the spot are empty, then places
 * the mob in the middle of that block. A horse is 1.4 blocks wide, so it overlapped the blocks beside the spot: a hill
 * step or a tree trunk at head height and it suffocated. Current Java's {@code spawnMobsForChunkGeneration} also asks
 * {@code noCollision} for the mob's box, and a spot that fails moves on like one that fails the block check. So the one
 * {@code canCreatureTypeSpawnAtLocation} call becomes {@code GroundSpawnHooks.worldGenSpot}, with the spawn list entry
 * loaded as a fourth argument (the local {@code SpawnListEntry.newInstance} is called on).
 */
public final class WorldGenSpawnRoomTransformer implements IClassTransformer {

    static final String PATCH = "P124";
    private static final String WHAT = "room for the mob's box at chunk generation (WorldEntitySpawner.performWorldGenSpawning)";
    private static final String TARGET = "net.minecraft.world.WorldEntitySpawner";
    private static final String OWNER = "net/minecraft/world/WorldEntitySpawner";
    private static final String ENTRY = "net/minecraft/world/biome/Biome$SpawnListEntry";
    private static final String HOOK = "com/exiledradio/backportcore/worldgen/GroundSpawnHooks";
    private static final String DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/world/biome/Biome;IIIILjava/util/Random;)V";
    private static final String CHECK_DESC = "(Lnet/minecraft/entity/EntityLiving$SpawnPlacementType;Lnet/minecraft/world/World;"
            + "Lnet/minecraft/util/math/BlockPos;)Z";
    private static final String HOOK_DESC = "(Lnet/minecraft/entity/EntityLiving$SpawnPlacementType;Lnet/minecraft/world/World;"
            + "Lnet/minecraft/util/math/BlockPos;L" + ENTRY + ";)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode method = Asm.method(node, "performWorldGenSpawning", "func_77191_a", DESC);
        if (method == null) {
            Asm.skipped(PATCH, WHAT, "performWorldGenSpawning not found");
            return basicClass;
        }
        List<MethodInsnNode> checks = Asm.calls(method, Opcodes.INVOKESTATIC, OWNER, "canCreatureTypeSpawnAtLocation", "func_180267_a", CHECK_DESC);
        List<MethodInsnNode> news = Asm.calls(method, Opcodes.INVOKEVIRTUAL, ENTRY, "newInstance", "newInstance",
                "(Lnet/minecraft/world/World;)Lnet/minecraft/entity/EntityLiving;");
        if (checks.size() != 1 || news.size() != 1) {
            Asm.skipped(PATCH, WHAT, checks.size() + " canCreatureTypeSpawnAtLocation and " + news.size() + " newInstance calls, not 1 each");
            return basicClass;
        }
        // newInstance(world): ALOAD entry, ALOAD world, INVOKEVIRTUAL (labels and line numbers between them skipped).
        AbstractInsnNode world = real(news.get(0).getPrevious());
        AbstractInsnNode entry = world == null ? null : real(world.getPrevious());
        if (!(entry instanceof VarInsnNode) || entry.getOpcode() != Opcodes.ALOAD) {
            Asm.skipped(PATCH, WHAT, "the spawn list entry's local not found");
            return basicClass;
        }
        MethodInsnNode check = checks.get(0);
        method.instructions.insertBefore(check, new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) entry).var));
        method.instructions.set(check, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "worldGenSpot", HOOK_DESC, false));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** @return this instruction or the nearest real one before it (not a label, line number or frame) */
    private static AbstractInsnNode real(AbstractInsnNode insn) {
        while (insn != null && insn.getOpcode() < 0) {
            insn = insn.getPrevious();
        }
        return insn;
    }
}
