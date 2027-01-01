package com.exiledradio.backportcore.presentation.versions.look121.client;

import com.exiledradio.backportcore.presentation.client.FogPipeline;
import com.exiledradio.backportcore.presentation.versions.look121.Rules;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;

/**
 * 1.21.x's fog steps on Backport Core's fog pipeline. Both apply only to the open-air fog (not under water, in
 * lava or blind), as 1.21.11's {@code AtmosphericFogEnvironment} does.
 */
@SideOnly(Side.CLIENT)
public final class Fog {

    private Fog() {
    }

    /** True when the camera's fog is the open-air one. */
    public static boolean atmospheric(FogPipeline.Context c) {
        if (c.state != null && (c.state.getMaterial() == Material.WATER || c.state.getMaterial() == Material.LAVA)) {
            return false;
        }
        return !(c.entity instanceof EntityLivingBase) || !((EntityLivingBase) c.entity).isPotionActive(MobEffects.BLINDNESS);
    }

    /** @return true in 1.12.2's thick fog, the nether's or a boss's: later versions keep it as it is */
    public static boolean thick(@Nullable Entity entity) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.world == null || entity == null || mc.world.provider.doesXZShowFog((int) entity.posX, (int) entity.posZ)
                || mc.ingameGUI.getBossOverlay().shouldCreateFog();
    }

    /** How strong the rain's haze is now, and when it was last eased. One camera, so one of each. */
    private static float rainHaze;
    private static long rainHazeAt = -1L;

    /**
     * 1.21.6 ({@code AtmosphericFogEnvironment.setupFog}): in rain a light haze, by the rain level times the sky light
     * above 8 (halved in a biome without rain), eased in and out at a fifth per tick.
     *
     * @return the haze's strength at the camera now, 0 to 1
     */
    public static float rainHaze(FogPipeline.Distance d) {
        World world = d.entity.world;
        long now = Minecraft.getSystemTime();
        float ticks = rainHazeAt < 0 ? 0.0F : Math.min(20.0F, (now - rainHazeAt) / 50.0F);
        rainHazeAt = now;
        BlockPos pos = new BlockPos(d.entity.posX, d.entity.posY + d.entity.getEyeHeight(), d.entity.posZ);
        Biome biome = world.getBiome(pos);
        float target = atmospheric(d) ? Rules.rainFogTarget(world.getRainStrength((float) d.partialTicks),
                world.getLightFor(EnumSkyBlock.SKY, pos), biome.canRain() || biome.getEnableSnow()) : 0.0F;
        rainHaze += (target - rainHaze) * Math.min(1.0F, ticks * 0.2F);
        return rainHaze;
    }

    /**
     * 1.21.6's rain, for all that 1.12.2's one linear fog is over. Vanilla pulls in its environmental fog (0 to 1024
     * blocks), not the render-distance fog; {@link Rules#rainFogStart} carries that haze into the one fog. The terrain
     * has the two fogs apart, see {@code TerrainFog}. Until 1.5.1 the pull went into the render-distance fog itself: 40%
     * fog at the camera at a render distance of 8, and 80% at 2.
     */
    public static final FogPipeline.Step RAIN = new FogPipeline.Step() {
        @Override
        public void distance(FogPipeline.Distance d) {
            if (d.fogMode != 0 || d.entity == null || d.entity.world == null || !d.entity.world.provider.isSurfaceWorld()) {
                return;
            }
            float haze = rainHaze(d);
            if (haze < 0.001F || !atmospheric(d) || thick(d.entity)) {
                return;
            }
            // 1.12.2's own open-air fog is 75% to 100% of the render distance; an earlier version's step may have set
            // other distances.
            if (Float.isNaN(d.start())) {
                d.set(d.far * 0.75F, d.far);
            }
            d.haze(Rules.rainFogStart(d.start(), d.end(), haze));
        }
    };

    /**
     * 1.21.11 ({@code WeatherAttributes}): rain multiplies the sunrise glow's red and green by 0.5 and blue by 0.6, and
     * thunder by 0.25, 0.25 and 0.3, each eased in by its level (rain by what is not thunder); and the clouds drift by
     * world time, the same for every player (Backport Core's P24 and P25).
     */
    public static final FogPipeline.Step SKY = new FogPipeline.Step() {
        @Override
        public void sunrise(FogPipeline.Sunrise s) {
            World world = Minecraft.getMinecraft().world;
            if (s.rgba == null || world == null || world.provider != s.provider) {
                return;
            }
            float thunder = world.getThunderStrength(s.partialTicks);
            float rain = world.getRainStrength(s.partialTicks) - thunder;
            Rules.weatherSunrise(s.rgba, rain, thunder);
        }

        @Override
        public boolean cloudsFollowWorldTime() {
            return true;
        }
    };

    /**
     * 1.21.11 ({@code the_nether}'s {@code fog_start_distance} 10 and {@code fog_end_distance} 96): the nether's fog no
     * longer follows the render distance (1.12.2's 5% to 50% of it, capped at 192); it reaches no farther than the
     * render distance itself.
     */
    public static final FogPipeline.Step NETHER = new FogPipeline.Step() {
        @Override
        public void distance(FogPipeline.Distance d) {
            Entity entity = d.entity;
            if (entity == null || entity.world == null || entity.world.provider.getDimensionType() != DimensionType.NETHER
                    || !atmospheric(d)) {
                return;
            }
            d.set(Math.min(Rules.NETHER_FOG_START, d.far), Math.min(Rules.NETHER_FOG_END, d.far));
        }
    };
}
