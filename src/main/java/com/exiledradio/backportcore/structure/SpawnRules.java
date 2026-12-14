package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.IMob;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;

/**
 * A spawner's {@code custom_spawn_rules} (1.18): the block and sky light its mob may appear in, in place of the mob's own
 * rules. 1.12.2's spawner keeps only the mob's data, so the rules travel in that mob's Forge data until it spawns.
 *
 * @since 1.9.0
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class SpawnRules {

    private static final String KEY = "backportcore:custom_spawn_rules";
    /** The spawner named the mob and nothing else, so it gets its usual gear: 1.12.2 asks that by the data's size. */
    private static final String PLAIN = "backportcore:plain_spawn";

    private SpawnRules() {
    }

    /** Puts today's spawn data's rules into the mob's 1.12.2 data. */
    public static void toLegacy(NBTTagCompound spawnData, NBTTagCompound mob) {
        if (!spawnData.hasKey("custom_spawn_rules", Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        boolean plain = mob.getSize() == 1;
        NBTTagCompound forge = mob.getCompoundTag("ForgeData");
        forge.setTag(KEY, spawnData.getCompoundTag("custom_spawn_rules").copy());
        if (plain) {
            forge.setBoolean(PLAIN, true);
        }
        mob.setTag("ForgeData", forge);
    }

    /** @return the rules kept with a spawner's mob, in today's form, or null */
    @Nullable
    static NBTTagCompound of(NBTTagCompound mob) {
        NBTTagCompound forge = mob.getCompoundTag("ForgeData");
        return forge.hasKey(KEY, Constants.NBT.TAG_COMPOUND) ? forge.getCompoundTag(KEY).copy() : null;
    }

    @SubscribeEvent
    public static void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (!(event.getEntityLiving() instanceof EntityLiving) || !event.getEntityLiving().getEntityData().hasKey(KEY)) {
            return;
        }
        EntityLiving mob = (EntityLiving) event.getEntityLiving();
        NBTTagCompound forge = mob.getEntityData();
        NBTTagCompound rules = forge.getCompoundTag(KEY);
        boolean plain = forge.getBoolean(PLAIN);
        forge.removeTag(KEY);
        forge.removeTag(PLAIN);
        World world = event.getWorld();
        BlockPos pos = new BlockPos(event.getX(), event.getY(), event.getZ());
        if (world.getDifficulty() == EnumDifficulty.PEACEFUL && mob instanceof IMob
                || !in(rules.getTag("block_light_limit"), world.getLightFor(EnumSkyBlock.BLOCK, pos))
                || !in(rules.getTag("sky_light_limit"), world.getLightFor(EnumSkyBlock.SKY, pos)) || !mob.isNotColliding()) {
            event.setResult(Event.Result.DENY);
            return;
        }
        event.setResult(Event.Result.ALLOW);
        if (plain && !ForgeEventFactory.doSpecialSpawn(mob, world, event.getX(), event.getY(), event.getZ(), event.getSpawner())) {
            mob.onInitialSpawn(world.getDifficultyForLocation(pos), null);
        }
    }

    /** Today's light range: {@code [from, to]}, {@code {min_inclusive, max_inclusive}} or one number; none means any light. */
    static boolean in(@Nullable NBTBase range, int light) {
        int[] ends = {0, 15};
        if (range instanceof NBTTagIntArray && ((NBTTagIntArray) range).getIntArray().length == 2) {
            ends = ((NBTTagIntArray) range).getIntArray();
        } else if (range instanceof net.minecraft.nbt.NBTTagList && ((net.minecraft.nbt.NBTTagList) range).tagCount() == 2) {
            net.minecraft.nbt.NBTTagList list = (net.minecraft.nbt.NBTTagList) range;
            ends = new int[] {((NBTPrimitive) list.get(0)).getInt(), ((NBTPrimitive) list.get(1)).getInt()};
        } else if (range instanceof NBTTagCompound) {
            ends = new int[] {((NBTTagCompound) range).getInteger("min_inclusive"), ((NBTTagCompound) range).getInteger("max_inclusive")};
        } else if (range instanceof NBTPrimitive) {
            ends = new int[] {((NBTPrimitive) range).getInt(), ((NBTPrimitive) range).getInt()};
        }
        return light >= ends[0] && light <= ends[1];
    }
}
