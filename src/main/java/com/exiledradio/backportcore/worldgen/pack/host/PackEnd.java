package com.exiledradio.backportcore.worldgen.pack.host;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldProviderEnd;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;

/** The end with a type of a pack's: still the game's own class, whose dragon fight goes by it. */
public final class PackEnd extends WorldProviderEnd {
    private final PackProvider as = new PackProvider();

    @Override
    public void setDimension(int number) {
        super.setDimension(number);
        this.as.setDimension(number);
    }

    @Override
    public void init() {
        super.init();
        this.as.setWorld(this.world);
        PackDimension d = this.as.dimension();
        // Today's end has sky light nobody sees; this game's has none.
        this.hasSkyLight = d.skylight() && !d.sky().equals("end");
        this.doesWaterVaporize = d.hot();
        this.nether = d.ceiling();
    }

    @Override
    protected void generateLightBrightnessTable() {
        System.arraycopy(this.as.getLightBrightnessTable(), 0, this.lightBrightnessTable, 0, 16);
    }

    @Override
    public float calculateCelestialAngle(long time, float partialTicks) {
        return this.as.dimension().sky().equals("end") ? super.calculateCelestialAngle(time, partialTicks)
                : this.as.calculateCelestialAngle(time, partialTicks);
    }

    @Override
    public int getMoonPhase(long time) {
        return this.as.getMoonPhase(time);
    }

    @Override
    public float getSunBrightnessFactor(float partialTicks) {
        return this.as.dimension().timeline.has("gameplay/sky_light_level") ? this.as.getSunBrightnessFactor(partialTicks)
                : super.getSunBrightnessFactor(partialTicks);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public float getStarBrightness(float partialTicks) {
        return this.as.getStarBrightness(partialTicks);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getCloudColor(float partialTicks) {
        return this.as.getCloudColor(partialTicks);
    }

    @Override
    public boolean isSurfaceWorld() {
        return this.as.isSurfaceWorld();
    }

    @Override
    public double getMovementFactor() {
        return this.as.getMovementFactor();
    }

    @Override
    public boolean canRespawnHere() {
        return this.as.canRespawnHere();
    }

    @Override
    public int getRespawnDimension(EntityPlayerMP player) {
        return this.as.respawn(player, this.world, this.getDimension());
    }

    @Override
    public WorldSleepResult canSleepAt(EntityPlayer player, BlockPos pos) {
        return this.as.canSleepAt(player, pos);
    }

    @Override
    public int getActualHeight() {
        return this.as.getActualHeight();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public float getCloudHeight() {
        return this.as.getCloudHeight();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean isSkyColored() {
        return this.as.isSkyColored();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean doesXZShowFog(int x, int z) {
        return this.as.doesXZShowFog(x, z);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public float getSunBrightness(float partialTicks) {
        return this.as.getSunBrightness(partialTicks);
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    @Override
    public float[] calcSunriseSunsetColors(float angle, float partialTicks) {
        return this.as.calcSunriseSunsetColors(angle, partialTicks);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getFogColor(float angle, float partialTicks) {
        return this.as.getFogColor(angle, partialTicks);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getSkyColor(Entity camera, float partialTicks) {
        return this.as.getSkyColor(camera, partialTicks);
    }
}
