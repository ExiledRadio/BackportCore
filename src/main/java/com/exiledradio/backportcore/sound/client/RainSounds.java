package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.sound.ModernSounds;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Random;

/**
 * 1.16's {@code LevelRenderer.tickRain}, in place of {@code EntityRenderer.addRainParticles} (patch P232), for
 * {@link ModernSounds.Rule#EVEN_RAIN}: 100 drops spread evenly up to 10 blocks away (1.12.2's gather around the player),
 * the last one where the rain is heard, lava and magma among them; and with Minimal particles one drop, unseen, so rain
 * is heard. {@link ModernSounds.Rule#RAIN_RADIUS} is 1.21.11's: the Weather Effect Radius sets how far, with 0.225 drops
 * a block, and Fast graphics no longer halve the rain. Volumes and pitches never changed.
 */
@SideOnly(Side.CLIENT)
public final class RainSounds {

    private static final int RADIUS = 10;
    private static int ticks;
    private static int soundTime;

    private RainSounds() {
    }

    private static int radius() {
        if (!ModernSounds.uses(ModernSounds.Rule.RAIN_RADIUS) || !Presentation.WEATHER_RADIUS.isShown()) {
            return RADIUS;
        }
        return MathHelper.clamp((int) Math.round(Presentation.WEATHER_RADIUS.get()), 3, RADIUS);
    }

    /** P232, at the head of {@code addRainParticles}. @return true when the rain is done here */
    public static boolean tick() {
        boolean even = ModernSounds.uses(ModernSounds.Rule.EVEN_RAIN);
        int radius = radius();
        if (!even && radius == RADIUS) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient world = mc.world;
        Entity view = mc.getRenderViewEntity();
        if (world == null || view == null) {
            return false;
        }
        boolean byRadius = ModernSounds.uses(ModernSounds.Rule.RAIN_RADIUS);
        float strength = world.getRainStrength(1.0F) / (byRadius || mc.gameSettings.fancyGraphics ? 1.0F : 2.0F);
        if (strength <= 0.0F) {
            return true;
        }
        int size = 2 * radius + 1;
        int drops = byRadius ? (int) (0.225F * (size * size) * strength * strength) : (int) (100.0F * strength * strength);
        if (mc.gameSettings.particleSetting == 1) {
            drops /= 2;
        }
        Random random = new Random(++ticks * 312987231L);
        // 1.16 measures from the camera, 1.12.2 from the feet.
        BlockPos at = new BlockPos(view.posX, view.posY + view.getEyeHeight(), view.posZ);
        BlockPos heard = null;
        for (int i = 0; i < drops; i++) {
            BlockPos above = world.getPrecipitationHeight(at.add(random.nextInt(size) - radius, 0, random.nextInt(size) - radius));
            BlockPos ground = above.down();
            if (ground.getY() <= 0 || ground.getY() > at.getY() + 10 || ground.getY() < at.getY() - 10) {
                continue;
            }
            Biome biome = world.getBiome(above);
            if (!biome.canRain() || biome.getTemperature(above) < 0.15F) {
                continue;
            }
            heard = ground;
            if (mc.gameSettings.particleSetting == 2) {
                break;
            }
            double x = random.nextDouble();
            double z = random.nextDouble();
            IBlockState state = world.getBlockState(ground);
            AxisAlignedBB box = state.getBoundingBox(world, ground);
            boolean hot = state.getMaterial() == Material.LAVA || state.getBlock() == Blocks.MAGMA;
            world.spawnParticle(hot ? EnumParticleTypes.SMOKE_NORMAL : EnumParticleTypes.WATER_DROP, ground.getX() + x,
                    ground.getY() + 0.1F + box.maxY, ground.getZ() + z, 0.0D, 0.0D, 0.0D);
        }
        if (heard != null && random.nextInt(3) < soundTime++) {
            soundTime = 0;
            if (heard.getY() > at.getY() + 1 && world.getPrecipitationHeight(at).getY() > at.getY()) {
                world.playSound(heard, SoundEvents.WEATHER_RAIN_ABOVE, SoundCategory.WEATHER, 0.1F, 0.5F, false);
            } else {
                world.playSound(heard, SoundEvents.WEATHER_RAIN, SoundCategory.WEATHER, 0.2F, 1.0F, false);
            }
        }
        return true;
    }
}
