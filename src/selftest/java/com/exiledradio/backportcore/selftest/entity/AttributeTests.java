package com.exiledradio.backportcore.selftest.entity;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.attribute.AttributeHooks;
import com.exiledradio.backportcore.attribute.CoreAttributes;

import io.netty.buffer.Unpooled;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketUseEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Today's attributes ({@code attribute.CoreAttributes}, patches PA1-PA8): each one registered with today's id,
 * default and range, saved and loaded, reachable by {@code /attribute}, and doing what today's game does with it.
 * PA9 and PA10 are client-only ({@code ClientAttributeShots}).
 */
public final class AttributeTests {

    private static BlockPos base;

    private AttributeTests() {
    }

    private static void fill(World world, BlockPos from, BlockPos to, net.minecraft.block.state.IBlockState state) {
        for (BlockPos p : BlockPos.getAllInBox(from, to)) {
            world.setBlockState(p, state, 2);
        }
    }

    private static IAttributeInstance at(EntityLivingBase e, IAttribute a) {
        return CoreAttributes.instance(e, a);
    }

    private static void tick(EntityLivingBase e) {
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingUpdateEvent(e));
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1.0E-5D;
    }

    private static Object call(Object target, String mcp, String srg, Class<?>[] types, Object... args) throws Exception {
        Method m;
        try {
            m = EntityLivingBase.class.getDeclaredMethod(mcp, types);
        } catch (NoSuchMethodException e) {
            m = EntityLivingBase.class.getDeclaredMethod(srg, types);
        }
        m.setAccessible(true);
        return m.invoke(target, args);
    }

    private static EntityPig pig(WorldServer world, double dx, double dy) {
        EntityPig pig = new EntityPig(world);
        pig.setLocationAndAngles(base.getX() + 0.5D + dx, base.getY() + dy, base.getZ() + 0.5D, 0.0F, 0.0F);
        return pig;
    }

    public static void schedule() {
        then(1, "attributes setup", world -> {
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() + 40, 200, spawn.getZ() - 96);
            fill(world, base.add(-4, -1, -4), base.add(16, 6, 4), Blocks.AIR.getDefaultState());
            fill(world, base.add(-4, -1, -4), base.add(16, -1, 4), Blocks.STONE.getDefaultState());
            for (String patch : new String[] {"PA1", "PA2", "PA3", "PA4", "PA5", "PA6", "PA7"}) {
                check("attributes: patch " + patch + " applied", "applied".equals(Asm.state(patch)), Asm.state(patch));
            }
        });

        then(1, "attributes registered", world -> {
            EntityPig pig = pig(world, 0, 0);
            EntityPlayerMP player = PoseTests.player(world, "attrs");
            boolean living = true;
            for (IAttribute a : CoreAttributes.LIVING) {
                living &= at(pig, a) != null && at(pig, a).getAttributeValue() == a.getDefaultValue()
                        && at(player, a) != null && a.getName().startsWith("minecraft:");
            }
            check("every living entity has today's generic attributes at their defaults", living);
            boolean players = true;
            for (IAttribute a : CoreAttributes.PLAYER) {
                players &= at(player, a) != null && at(pig, a) == null;
            }
            check("players (only) have the player attributes", players);
            check("defaults and ranges: scale 1 in 0.0625..16", near(CoreAttributes.SCALE.clampValue(100), 16)
                    && near(CoreAttributes.SCALE.clampValue(0), 0.0625) && CoreAttributes.SCALE.getDefaultValue() == 1.0D);
            check("defaults: gravity 0.08, jump 0.42, step 0.6, safe fall 3, reach 4.5 / 3, sneaking 0.3, submerged 0.2",
                    CoreAttributes.GRAVITY.getDefaultValue() == 0.08D && CoreAttributes.JUMP_STRENGTH.getDefaultValue() == 0.42D
                            && CoreAttributes.STEP_HEIGHT.getDefaultValue() == 0.6D
                            && CoreAttributes.SAFE_FALL_DISTANCE.getDefaultValue() == 3.0D
                            && CoreAttributes.BLOCK_INTERACTION_RANGE.getDefaultValue() == 4.5D
                            && CoreAttributes.ENTITY_INTERACTION_RANGE.getDefaultValue() == 3.0D
                            && CoreAttributes.SNEAKING_SPEED.getDefaultValue() == 0.3D
                            && CoreAttributes.SUBMERGED_MINING_SPEED.getDefaultValue() == 0.2D);
            check("by name: minecraft:scale, scale, generic.scale, minecraft:max_health",
                    CoreAttributes.byName(pig, "minecraft:scale") == at(pig, CoreAttributes.SCALE)
                            && CoreAttributes.byName(pig, "scale") == at(pig, CoreAttributes.SCALE)
                            && CoreAttributes.byName(pig, "generic.scale") == at(pig, CoreAttributes.SCALE)
                            && CoreAttributes.byName(pig, "minecraft:max_health") == pig.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH));
            EntityHorse horse = new EntityHorse(world);
            check("horse: jump_strength is its own horse.jumpStrength",
                    CoreAttributes.instance(horse, CoreAttributes.JUMP_STRENGTH) != null
                            && "horse.jumpStrength".equals(CoreAttributes.instance(horse, CoreAttributes.JUMP_STRENGTH).getAttribute().getName())
                            && CoreAttributes.byName(horse, "minecraft:jump_strength") == CoreAttributes.instance(horse, CoreAttributes.JUMP_STRENGTH));
            check("horse: safe fall 6, fall damage x0.5, step 1 (1.12.2's horses already)",
                    at(horse, CoreAttributes.SAFE_FALL_DISTANCE).getBaseValue() == 6.0D
                            && at(horse, CoreAttributes.FALL_DAMAGE_MULTIPLIER).getBaseValue() == 0.5D
                            && at(horse, CoreAttributes.STEP_HEIGHT).getBaseValue() == 1.0D);
        });

        then(1, "attributes saved and loaded", world -> {
            EntityPig pig = pig(world, 0, 0);
            at(pig, CoreAttributes.SCALE).setBaseValue(2.0D);
            at(pig, CoreAttributes.GRAVITY).applyModifier(new AttributeModifier(UUID.randomUUID(), "test", -0.5D, 2));
            NBTTagCompound tag = pig.writeToNBT(new NBTTagCompound());
            EntityPig loaded = new EntityPig(world);
            loaded.readFromNBT(tag);
            check("NBT: scale base 2 and a gravity modifier come back", at(loaded, CoreAttributes.SCALE).getBaseValue() == 2.0D
                    && near(at(loaded, CoreAttributes.GRAVITY).getAttributeValue(), 0.04D), tag.getTagList("Attributes", 10).tagCount());
            CoreAttributes.refreshSize(loaded);
            check("NBT: a loaded scaled pig is its size", near(loaded.width, 1.8D) && near(loaded.height, 1.8D), loaded.width + " x " + loaded.height);
        });

        then(1, "scale", world -> {
            EntityPig pig = pig(world, 0, 0);
            double x = pig.posX;
            float eyes = pig.getEyeHeight();
            check("scale 1: pig 0.9 x 0.9, eyes 0.765", pig.width == 0.9F && pig.height == 0.9F && near(eyes, 0.765D), pig.width + " " + eyes);
            at(pig, CoreAttributes.SCALE).setBaseValue(2.0D);
            tick(pig);
            check("scale 2: pig 1.8 x 1.8", near(pig.width, 1.8D) && near(pig.height, 1.8D), pig.width + " x " + pig.height);
            check("scale 2: the box is centered where it stood (no growing shift)", pig.posX == x
                    && near(pig.getEntityBoundingBox().minX, x - 0.9D) && near(pig.getEntityBoundingBox().maxY - pig.getEntityBoundingBox().minY, 1.8D),
                    pig.getEntityBoundingBox());
            check("scale 2: eyes 1.53", near(pig.getEyeHeight(), 1.53D), pig.getEyeHeight());
            check("scale 2: height back to scaled after the eye call", near(pig.height, 1.8D), pig.height);
            check("CoreAttributes.scale", CoreAttributes.scale(pig) == 2.0F);
            at(pig, CoreAttributes.SCALE).setBaseValue(1.0D);
            tick(pig);
            check("scale back to 1: 0.9 x 0.9, eyes 0.765", pig.width == 0.9F && pig.height == 0.9F && near(pig.getEyeHeight(), 0.765D),
                    pig.width + " " + pig.getEyeHeight());

            EntityPlayerMP p = PoseTests.player(world, "scaled");
            p.setLocationAndAngles(base.getX() + 4.5D, base.getY(), base.getZ() + 0.5D, 0.0F, 0.0F);
            at(p, CoreAttributes.SCALE).setBaseValue(0.5D);
            p.onUpdateEntity();
            check("player scale 0.5: 0.3 x 0.9, eyes 0.81", near(p.width, 0.3D) && near(p.height, 0.9D) && near(p.getEyeHeight(), 0.81D),
                    p.width + " x " + p.height + ", eyes " + p.getEyeHeight());
            p.setSneaking(true);
            p.onUpdateEntity();
            check("player scale 0.5 sneaking: 0.825 tall, eyes 0.77", near(p.height, 0.825D) && near(p.getEyeHeight(), 0.77D),
                    p.height + ", eyes " + p.getEyeHeight());
            p.setSneaking(false);
            at(p, CoreAttributes.SCALE).setBaseValue(3.0D);
            p.onUpdateEntity();
            check("player scale 3: 1.8 x 5.4, eyes 4.86", near(p.width, 1.8D) && near(p.height, 5.4D) && near(p.getEyeHeight(), 4.86D),
                    p.width + " x " + p.height + ", eyes " + p.getEyeHeight());
        });

        then(1, "step height", world -> {
            EntityPig pig = pig(world, 0, 0);
            check("step 0.6 by default", pig.stepHeight == 0.6F, pig.stepHeight);
            at(pig, CoreAttributes.STEP_HEIGHT).setBaseValue(1.5D);
            tick(pig);
            check("step_height 1.5: stepHeight 1.5", near(pig.stepHeight, 1.5D), pig.stepHeight);
            tick(pig);
            check("step_height 1.5: stays 1.5 a tick later", near(pig.stepHeight, 1.5D), pig.stepHeight);
            pig.stepHeight = 1.0F; // another mod's own step height
            tick(pig);
            check("another mod's 1.0 plus the attribute's +0.9", near(pig.stepHeight, 1.9D), pig.stepHeight);
            at(pig, CoreAttributes.STEP_HEIGHT).setBaseValue(0.6D);
            tick(pig);
            check("back to the default: the mod's own 1.0", near(pig.stepHeight, 1.0D), pig.stepHeight);
        });

        then(1, "gravity", world -> {
            EntityPig pig = pig(world, 0, 3);
            pig.onGround = false;
            pig.travel(0.0F, 0.0F, 0.0F);
            check("gravity 0.08: falls 0.0784 a tick", near(pig.motionY, -0.0784D), pig.motionY);
            EntityPig light = pig(world, 2, 3);
            light.onGround = false;
            at(light, CoreAttributes.GRAVITY).setBaseValue(0.02D);
            light.travel(0.0F, 0.0F, 0.0F);
            check("gravity 0.02: falls 0.0196 a tick", near(light.motionY, -0.0196D), light.motionY);
            EntityPig up = pig(world, 4, 3);
            up.onGround = false;
            at(up, CoreAttributes.GRAVITY).setBaseValue(-0.08D);
            up.travel(0.0F, 0.0F, 0.0F);
            check("gravity -0.08: rises 0.0784 a tick", near(up.motionY, 0.0784D), up.motionY);
            check("gravity: lava's and water's 0.02 scale with it", near(AttributeHooks.gravity(0.02D, light), 0.005D));
        });

        then(1, "jump strength", world -> {
            EntityPig pig = pig(world, 0, 0);
            call(pig, "jump", "func_70664_aZ", new Class<?>[0]);
            check("jump 0.42 by default", near(pig.motionY, 0.42D), pig.motionY);
            EntityPig high = pig(world, 2, 0);
            at(high, CoreAttributes.JUMP_STRENGTH).setBaseValue(1.0D);
            call(high, "jump", "func_70664_aZ", new Class<?>[0]);
            check("jump_strength 1: jumps at 1.0", near(high.motionY, 1.0D), high.motionY);
            EntityPig none = pig(world, 4, 0);
            at(none, CoreAttributes.JUMP_STRENGTH).setBaseValue(0.0D);
            call(none, "jump", "func_70664_aZ", new Class<?>[0]);
            check("jump_strength 0: no jump", none.motionY == 0.0D, none.motionY);
        });

        then(1, "falls", world -> {
            EntityPlayerMP p = PoseTests.player(world, "faller");
            p.setHealth(20.0F);
            p.fall(10.0F, 1.0F);
            check("10 blocks: 7 damage", near(p.getHealth(), 13.0D), p.getHealth());
            p.setHealth(20.0F);
            p.hurtResistantTime = 0;
            at(p, CoreAttributes.SAFE_FALL_DISTANCE).setBaseValue(10.0D);
            p.fall(9.0F, 1.0F);
            check("safe_fall_distance 10: 9 blocks hurt nothing", p.getHealth() == 20.0F, p.getHealth());
            p.fall(12.0F, 1.0F);
            check("safe_fall_distance 10: 12 blocks, 2 damage", near(p.getHealth(), 18.0D), p.getHealth());
            p.setHealth(20.0F);
            p.hurtResistantTime = 0;
            at(p, CoreAttributes.SAFE_FALL_DISTANCE).setBaseValue(3.0D);
            at(p, CoreAttributes.FALL_DAMAGE_MULTIPLIER).setBaseValue(2.0D);
            p.fall(5.0F, 1.0F);
            check("fall_damage_multiplier 2: 5 blocks, 4 damage", near(p.getHealth(), 16.0D), p.getHealth());
            p.setHealth(20.0F);
            p.hurtResistantTime = 0;
            at(p, CoreAttributes.FALL_DAMAGE_MULTIPLIER).setBaseValue(0.0D);
            p.fall(30.0F, 1.0F);
            check("fall_damage_multiplier 0: 30 blocks hurt nothing", p.getHealth() == 20.0F, p.getHealth());
        });

        then(1, "burning time", world -> {
            EntityPig pig = pig(world, 0, 0);
            pig.setFire(1);
            int plain = ObfuscationReflectionHelper.getPrivateValue(Entity.class, pig, "field_190534_ay");
            EntityPig longer = pig(world, 2, 0);
            at(longer, CoreAttributes.BURNING_TIME).setBaseValue(2.5D);
            longer.setFire(2);
            int burning = ObfuscationReflectionHelper.getPrivateValue(Entity.class, longer, "field_190534_ay");
            EntityPig never = pig(world, 4, 0);
            at(never, CoreAttributes.BURNING_TIME).setBaseValue(0.0D);
            never.setFire(8);
            check("burning_time: 1 s burns 20 ticks, 2 s at x2.5 burns 100, x0 never lights",
                    plain == 20 && burning == 100 && !never.isBurning(), plain + " " + burning + " " + never.isBurning());
        });

        then(1, "movement efficiency on soul sand", world -> {
            BlockPos sand = base.add(8, 0, 0);
            world.setBlockState(sand, Blocks.SOUL_SAND.getDefaultState(), 2);
            double[] seen = new double[3];
            double[] efficiency = {0.0D, 0.5D, 1.0D};
            for (int i = 0; i < 3; i++) {
                EntityPig pig = pig(world, 8, 0);
                at(pig, CoreAttributes.MOVEMENT_EFFICIENCY).setBaseValue(efficiency[i]);
                pig.motionX = 1.0D;
                Blocks.SOUL_SAND.onEntityCollision(world, sand, Blocks.SOUL_SAND.getDefaultState(), pig);
                seen[i] = pig.motionX;
            }
            check("soul sand keeps 0.4, 0.7, 1.0 of the speed at efficiency 0, 0.5, 1",
                    near(seen[0], 0.4D) && near(seen[1], 0.7D) && near(seen[2], 1.0D), seen[0] + " " + seen[1] + " " + seen[2]);
            world.setBlockState(sand, Blocks.AIR.getDefaultState(), 2);
        });

        then(1, "water movement efficiency", world -> {
            EntityPig pig = pig(world, 0, 0);
            check("water_movement_efficiency 0: Depth Strider's level as is", AttributeHooks.waterEfficiency(2.0F, pig) == 2.0F);
            at(pig, CoreAttributes.WATER_MOVEMENT_EFFICIENCY).setBaseValue(1.0D);
            check("water_movement_efficiency 1: Depth Strider III's 3", AttributeHooks.waterEfficiency(0.0F, pig) == 3.0F);
            // In water, with nothing pushing: the drag left on a sideways speed (Depth Strider III's 0.546 vs 0.8).
            BlockPos pool = base.add(12, 0, 0);
            fill(world, pool, pool.add(2, 2, 2), Blocks.WATER.getDefaultState());
            double[] left = new double[2];
            for (int i = 0; i < 2; i++) {
                EntityPig swimmer = new EntityPig(world);
                swimmer.setLocationAndAngles(pool.getX() + 1.5D, pool.getY() + 0.5D, pool.getZ() + 1.5D, 0.0F, 0.0F);
                at(swimmer, CoreAttributes.WATER_MOVEMENT_EFFICIENCY).setBaseValue(i);
                swimmer.onGround = true;
                swimmer.motionX = 0.1D;
                ObfuscationReflectionHelper.setPrivateValue(Entity.class, swimmer, true, "field_70171_ac"); // inWater
                swimmer.travel(0.0F, 0.0F, 0.0F);
                left[i] = swimmer.motionX;
            }
            check("in water: 0.08 of 0.1 kept at 0, 0.0546 at 1 (today's Depth Strider III)",
                    near(left[0], 0.08D) && near(left[1], 0.0546D), left[0] + " " + left[1]);
        });

        then(1, "oxygen bonus", world -> {
            EntityPig pig = pig(world, 0, 0);
            int used = 0;
            for (int i = 0; i < 200; i++) {
                used += 300 - (Integer) call(pig, "decreaseAirSupply", "func_70682_h", new Class<?>[] {int.class}, 300);
            }
            EntityPig deep = pig(world, 2, 0);
            at(deep, CoreAttributes.OXYGEN_BONUS).setBaseValue(1.0D);
            int half = 0;
            for (int i = 0; i < 2000; i++) {
                half += 300 - (Integer) call(deep, "decreaseAirSupply", "func_70682_h", new Class<?>[] {int.class}, 300);
            }
            at(deep, CoreAttributes.OXYGEN_BONUS).setBaseValue(1023.0D);
            int rare = 0;
            for (int i = 0; i < 2000; i++) {
                rare += 300 - (Integer) call(deep, "decreaseAirSupply", "func_70682_h", new Class<?>[] {int.class}, 300);
            }
            check("oxygen_bonus 0: air every tick; 1: about half (1/2); 1023: about 1 in 1024",
                    used == 200 && half > 850 && half < 1150 && rare < 12, used + " " + half + " " + rare);
        });

        then(1, "interaction ranges", world -> {
            EntityPlayerMP p = PoseTests.player(world, "reach");
            p.setLocationAndAngles(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D, -90.0F, 0.0F);
            tick(p);
            IAttributeInstance forge = p.getEntityAttribute(EntityPlayer.REACH_DISTANCE);
            check("survival: block range 4.5, Forge's reach 5 as before", near(CoreAttributes.value(p, CoreAttributes.BLOCK_INTERACTION_RANGE), 4.5D)
                    && near(forge.getAttributeValue(), 5.0D), forge.getAttributeValue());
            at(p, CoreAttributes.BLOCK_INTERACTION_RANGE).setBaseValue(10.0D);
            tick(p);
            check("block_interaction_range 10: Forge's reach 10.5 (the server checks it, the client takes 0.5 off)",
                    near(forge.getAttributeValue(), 10.5D), forge.getAttributeValue());
            check("block range 10: the server's dig check reaches 11 blocks", near(p.interactionManager.getBlockReachDistance(), 10.5D));
            p.interactionManager.setGameType(GameType.CREATIVE);
            tick(p);
            check("creative: +0.5 block range (10.5), +2 entity range (5); Forge's reach still 10.5",
                    near(CoreAttributes.value(p, CoreAttributes.BLOCK_INTERACTION_RANGE), 10.5D)
                            && near(CoreAttributes.value(p, CoreAttributes.ENTITY_INTERACTION_RANGE), 5.0D)
                            && near(forge.getAttributeValue(), 10.5D), forge.getAttributeValue());
            p.interactionManager.setGameType(GameType.SURVIVAL);
            at(p, CoreAttributes.BLOCK_INTERACTION_RANGE).setBaseValue(4.5D);
            tick(p);
            check("survival again, range 4.5: no bonus, Forge's reach 5", near(CoreAttributes.value(p, CoreAttributes.ENTITY_INTERACTION_RANGE), 3.0D)
                    && near(forge.getAttributeValue(), 5.0D) && forge.getModifiers().isEmpty(), forge.getAttributeValue());
            check("server entity reach: 6 blocks (36) by default", AttributeHooks.entityReachSq(36.0D, p.connection) == 36.0D);

            // A pig 8 blocks off: the attack is ignored at range 3, goes through at range 6 (9 blocks with the allowance).
            EntityPig pig = pig(world, 8, 0);
            world.spawnEntity(pig);
            p.setPositionAndUpdate(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D);
            float full = pig.getHealth();
            attack(p, pig);
            boolean ignored = pig.getHealth() == full;
            at(p, CoreAttributes.ENTITY_INTERACTION_RANGE).setBaseValue(6.0D);
            pig.hurtResistantTime = 0;
            attack(p, pig);
            boolean hit = pig.getHealth() < full;
            check("attacking 8 blocks away: ignored at entity_interaction_range 3, a hit at 6", ignored && hit, full + " -> " + pig.getHealth());
            check("attributes: patch PA8 applied", "applied".equals(Asm.state("PA8")), Asm.state("PA8"));
            pig.setDead();
        });

        then(1, "mining", world -> {
            EntityPlayerMP p = PoseTests.player(world, "miner");
            p.setLocationAndAngles(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D, 0.0F, 0.0F);
            p.onGround = true;
            p.inventory.setInventorySlotContents(p.inventory.currentItem, new ItemStack(Items.DIAMOND_PICKAXE));
            float plain = p.getDigSpeed(Blocks.STONE.getDefaultState(), base);
            at(p, CoreAttributes.MINING_EFFICIENCY).setBaseValue(5.0D);
            float efficient = p.getDigSpeed(Blocks.STONE.getDefaultState(), base);
            at(p, CoreAttributes.BLOCK_BREAK_SPEED).setBaseValue(2.0D);
            float doubled = p.getDigSpeed(Blocks.STONE.getDefaultState(), base);
            check("diamond pickaxe on stone: 8, +5 mining_efficiency 13, x2 block_break_speed 26",
                    near(plain, 8.0D) && near(efficient, 13.0D) && near(doubled, 26.0D), plain + " " + efficient + " " + doubled);
            at(p, CoreAttributes.MINING_EFFICIENCY).setBaseValue(0.0D);
            at(p, CoreAttributes.BLOCK_BREAK_SPEED).setBaseValue(1.0D);
            fill(world, base.add(0, 0, 0), base.add(0, 2, 0), Blocks.WATER.getDefaultState());
            float wet = p.getDigSpeed(Blocks.STONE.getDefaultState(), base);
            at(p, CoreAttributes.SUBMERGED_MINING_SPEED).setBaseValue(1.0D);
            float dry = p.getDigSpeed(Blocks.STONE.getDefaultState(), base);
            check("eyes under water: 8 x 0.2 = 1.6; submerged_mining_speed 1: 8", near(wet, 1.6D) && near(dry, 8.0D), wet + " " + dry);
            fill(world, base.add(0, 0, 0), base.add(0, 2, 0), Blocks.AIR.getDefaultState());
            check("sneaking_speed on players, 0.3", near(CoreAttributes.sneakingSpeed(p), 0.3D));
        });

        then(1, "/attribute", world -> {
            EntityPig pig = pig(world, 2, 0);
            world.spawnEntity(pig);
            String id = pig.getCachedUniqueIdString();
            net.minecraft.server.MinecraftServer server = world.getMinecraftServer();
            int set = server.getCommandManager().executeCommand(server, "attribute " + id + " minecraft:scale base set 1.5");
            check("/attribute ... minecraft:scale base set 1.5", set == 1 && at(pig, CoreAttributes.SCALE).getBaseValue() == 1.5D
                    && near(pig.width, 1.35D), set + " " + pig.width);
            int add = server.getCommandManager().executeCommand(server,
                    "attribute " + id + " minecraft:gravity modifier add example:floaty -0.5 add_multiplied_total");
            check("/attribute ... modifier add example:floaty -0.5 add_multiplied_total: gravity 0.04", add == 1
                    && near(CoreAttributes.value(pig, CoreAttributes.GRAVITY), 0.04D), CoreAttributes.value(pig, CoreAttributes.GRAVITY));
            int again = server.getCommandManager().executeCommand(server,
                    "attribute " + id + " minecraft:gravity modifier add example:floaty -0.5 add_multiplied_total");
            int remove = server.getCommandManager().executeCommand(server, "attribute " + id + " minecraft:gravity modifier remove example:floaty");
            check("/attribute: the same modifier twice fails; remove takes it off", again == 0 && remove == 1
                    && near(CoreAttributes.value(pig, CoreAttributes.GRAVITY), 0.08D));
            int vanilla = server.getCommandManager().executeCommand(server, "attribute " + id + " minecraft:max_health base set 30");
            int old = server.getCommandManager().executeCommand(server, "attribute " + id + " generic.maxHealth get");
            int reset = server.getCommandManager().executeCommand(server, "attribute " + id + " minecraft:scale base reset");
            int missing = server.getCommandManager().executeCommand(server, "attribute " + id + " minecraft:block_interaction_range get");
            check("/attribute: today's name for 1.12.2's max health, the old name, base reset, a pig has no reach",
                    vanilla == 1 && old == 1 && reset == 1 && missing == 0
                            && pig.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).getBaseValue() == 30.0D
                            && at(pig, CoreAttributes.SCALE).getBaseValue() == 1.0D,
                    vanilla + " " + old + " " + reset + " " + missing);
            pig.setDead();

            // A player has no (World) constructor: the reset used to print a stack trace and give the attribute's own
            // default, 2 attack damage for a player's 1.
            EntityPlayerMP p = PoseTests.player(world, "resetter");
            p.setPosition(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D);
            world.spawnEntity(p);
            String player = p.getCachedUniqueIdString();
            java.io.PrintStream err = System.err;
            java.io.ByteArrayOutputStream printed = new java.io.ByteArrayOutputStream();
            int done = 0;
            try {
                System.setErr(new java.io.PrintStream(printed, true));
                for (String attribute : new String[] {"attack_damage", "gravity"}) {
                    done += server.getCommandManager().executeCommand(server, "attribute " + player + " minecraft:" + attribute + " base set 0.5");
                    done += server.getCommandManager().executeCommand(server, "attribute " + player + " minecraft:" + attribute + " base reset");
                }
            } finally {
                System.setErr(err);
            }
            double damage = p.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).getBaseValue();
            double gravity = at(p, CoreAttributes.GRAVITY).getBaseValue();
            check("/attribute ... base reset on a player: a player's own 1 attack damage and 0.08 gravity, nothing printed",
                    done == 4 && damage == 1.0D && near(gravity, 0.08D) && printed.size() == 0,
                    done + " " + damage + " " + gravity + " " + printed.size());
            world.removeEntityDangerously(p);
        });
    }

    private static void attack(EntityPlayerMP player, Entity target) throws Exception {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(target.getEntityId());
        buf.writeEnumValue(CPacketUseEntity.Action.ATTACK);
        CPacketUseEntity packet = new CPacketUseEntity();
        packet.readPacketData(buf);
        player.connection.processUseEntity(packet);
    }
}
