package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.gen.ChunkGeneratorFlat;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;

/** A dimension of a data pack, as its {@code dimension_type} says it is. */
public final class PackProvider extends WorldProvider {
    /**
     * The pack dimensions' types, made before any world: the game has them as an enum, which mods switch over. More
     * dimensions than these share the last.
     */
    static final DimensionType[] TYPES = new DimensionType[32];

    /** The types of the nether, the overworld and the end where a pack gives them another: {@link #getDimensionType} still says the game's own. */
    static final DimensionType[] CHANGED = new DimensionType[3];

    private PackDimension dimension;

    @Override
    public void setDimension(int number) {
        super.setDimension(number);
        this.dimension = PackWorlds.dimension(number);
        if (this.dimension == null) {
            JsonObject plain = new JsonObject();
            this.dimension = new PackDimension("backportcore:unknown_" + number, number, plain, null);
        }
    }

    public PackDimension dimension() {
        return this.dimension;
    }

    @Override
    protected void init() {
        this.hasSkyLight = this.dimension.skylight();
        this.doesWaterVaporize = this.dimension.hot();
        this.nether = this.dimension.ceiling();
        // The pack's own comes with its chunk generator; a client has none.
        this.biomeProvider = new BiomeProviderSingle(net.minecraft.init.Biomes.PLAINS);
    }

    /** Its packs are gone: nothing is there. */
    @Override
    public IChunkGenerator createChunkGenerator() {
        return new ChunkGeneratorFlat(this.world, this.world.getSeed(), false, "3;minecraft:air;127;");
    }

    @Override
    protected void generateLightBrightnessTable() {
        float ambient = this.dimension.ambientLight();
        for (int i = 0; i <= 15; i++) {
            float dark = 1.0F - (float) i / 15.0F;
            this.lightBrightnessTable[i] = (1.0F - dark) / (dark * 3.0F + 1.0F) * (1.0F - ambient) + ambient;
        }
    }

    @Override
    public DimensionType getDimensionType() {
        return this.dimension.slot();
    }

    /** Today's folder of a dimension: {@code dimensions/<namespace>/<path>}. */
    @Override
    public String getSaveFolder() {
        return this.dimension.vanilla() ? super.getSaveFolder() : folder(this.dimension.id);
    }

    /** The border is as many times closer as a step here is longer. */
    @Override
    public WorldBorder createWorldBorder() {
        final double scale = this.dimension.vanilla() ? this.dimension.scale() : 1.0D;
        return scale == 1.0D ? super.createWorldBorder() : new WorldBorder() {
            @Override
            public double getCenterX() {
                return super.getCenterX() / scale;
            }

            @Override
            public double getCenterZ() {
                return super.getCenterZ() / scale;
            }
        };
    }

    static String folder(String id) {
        int colon = id.indexOf(':');
        return "dimensions/" + id.substring(0, colon) + "/" + id.substring(colon + 1);
    }

    @Override
    public float calculateCelestialAngle(long time, float partialTicks) {
        long fixed = this.dimension.fixedTime();
        return fixed >= 0L ? super.calculateCelestialAngle(fixed, 0.0F) : super.calculateCelestialAngle(time, partialTicks);
    }

    @Override
    public boolean isSurfaceWorld() {
        return this.dimension.sky().equals("overworld");
    }

    @Override
    public double getMovementFactor() {
        return this.dimension.scale();
    }

    private JsonObject bedRule() {
        JsonElement e = this.dimension.looks.attribute("gameplay/bed_rule");
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    @Override
    public boolean canRespawnHere() {
        JsonObject rule = this.bedRule();
        if (rule != null) {
            return !rule.has("can_set_spawn") || !rule.get("can_set_spawn").getAsString().equals("never");
        }
        return this.dimension.looks.yes(null, "bed_works", true);
    }

    @Override
    public int getRespawnDimension(EntityPlayerMP player) {
        // Where a bed holds a spawn, the player comes back to it; the game asks with the dimension they died in.
        return this.canRespawnHere() && player.getBedLocation(this.getDimension()) != null ? this.getDimension() : 0;
    }

    @Override
    public WorldSleepResult canSleepAt(EntityPlayer player, BlockPos pos) {
        JsonObject rule = this.bedRule();
        if (rule == null) {
            return this.canRespawnHere() ? WorldSleepResult.ALLOW : WorldSleepResult.BED_EXPLODES;
        }
        if (PackDimension.explodes(rule)) {
            return WorldSleepResult.BED_EXPLODES;
        }
        return rule.has("can_sleep") && rule.get("can_sleep").getAsString().equals("never") ? WorldSleepResult.DENY : WorldSleepResult.ALLOW;
    }

    @Override
    public boolean canCoordinateBeSpawn(int x, int z) {
        return this.dimension.number == 0 && super.canCoordinateBeSpawn(x, z);
    }

    @Nullable
    @Override
    public BlockPos getSpawnCoordinate() {
        return null;
    }

    @Override
    public int getAverageGroundLevel() {
        return this.world.getSeaLevel() + 1;
    }

    /** How high portals and chorus fruit go. */
    @Override
    public int getActualHeight() {
        return Math.min(256, Math.max(16, this.dimension.minY + this.dimension.logicalHeight()));
    }

    @Override
    public boolean canDoLightning(net.minecraft.world.chunk.Chunk chunk) {
        return this.weather();
    }

    @Override
    public boolean canDoRainSnowIce(net.minecraft.world.chunk.Chunk chunk) {
        return this.weather();
    }

    private boolean weather() {
        return this.dimension.skylight() && !this.dimension.ceiling();
    }

    @Override
    public void updateWeather() {
        if (this.weather()) {
            super.updateWeather();
        } else {
            this.world.rainingStrength = this.world.prevRainingStrength = 0.0F;
            this.world.thunderingStrength = this.world.prevThunderingStrength = 0.0F;
        }
    }

    // ---- its looks

    /** How much of the sky's light is seen. */
    @SideOnly(Side.CLIENT)
    @Override
    public float getSunBrightness(float partialTicks) {
        float factor = this.dimension.looks.number("visual/sky_light_factor", Float.NaN);
        if (Float.isNaN(factor)) {
            return super.getSunBrightness(partialTicks);
        }
        return this.dimension.fixedTime() >= 0L ? factor : factor * super.getSunBrightness(partialTicks);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public float getCloudHeight() {
        return this.dimension.looks.number("visual/cloud_height", this.dimension.sky().equals("overworld") ? 192.33F : -10000.0F);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean isSkyColored() {
        return this.isSurfaceWorld();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean doesXZShowFog(int x, int z) {
        return this.dimension.sky().equals("none") && this.dimension.looks.number("visual/fog_end_distance", 96.0F) <= 192.0F;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public double getVoidFogYFactor() {
        return 1.0D;
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    @Override
    public float[] calcSunriseSunsetColors(float angle, float partialTicks) {
        return this.isSurfaceWorld() ? super.calcSunriseSunsetColors(angle, partialTicks) : null;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getFogColor(float angle, float partialTicks) {
        int color = this.dimension.looks.color("visual/fog_color", "fog_color");
        if (color == Looks.NONE) {
            if (this.isSurfaceWorld()) {
                return super.getFogColor(angle, partialTicks);
            }
            color = this.dimension.sky().equals("end") ? 0x181318 : 0x330808;
        }
        Vec3d c = new Vec3d((color >> 16 & 255) / 255.0D, (color >> 8 & 255) / 255.0D, (color & 255) / 255.0D);
        if (!this.isSurfaceWorld()) {
            return c;
        }
        float day = Math.max(0.0F, Math.min(1.0F, net.minecraft.util.math.MathHelper.cos(angle * ((float) Math.PI * 2F)) * 2.0F + 0.5F));
        return new Vec3d(c.x * (day * 0.94F + 0.06F), c.y * (day * 0.94F + 0.06F), c.z * (day * 0.91F + 0.09F));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getSkyColor(Entity camera, float partialTicks) {
        return super.getSkyColor(camera, partialTicks);
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    @Override
    public net.minecraftforge.client.IRenderHandler getSkyRenderer() {
        net.minecraftforge.client.IRenderHandler own = super.getSkyRenderer();
        return own != null || !this.dimension.sky().equals("end") ? own : com.exiledradio.backportcore.worldgen.pack.host.client.EndSky.INSTANCE;
    }
}
