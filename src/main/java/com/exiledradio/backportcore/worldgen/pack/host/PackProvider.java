package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.worldgen.pack.host.client.EndSky;
import com.exiledradio.backportcore.worldgen.pack.host.client.PackLooks;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkGeneratorFlat;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Arrays;
import java.util.List;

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
        this.biomeProvider = new BiomeProviderSingle(Biomes.PLAINS);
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
        float angle = fixed >= 0L ? super.calculateCelestialAngle(fixed, 0.0F) : super.calculateCelestialAngle(time, partialTicks);
        if (this.dimension.timeline.has("visual/sun_angle")) {
            float base = this.dimension.day() ? angle * 360.0F : this.dimension.looks.number("visual/sun_angle", 0.0F);
            angle = this.dimension.timeline.at("visual/sun_angle", base, (double) time + partialTicks) / 360.0F;
            angle -= (float) Math.floor(angle);
        }
        return angle;
    }

    private static final List<String> MOONS = Arrays.asList("full_moon", "waning_gibbous", "third_quarter", "waning_crescent",
            "new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous");

    @Override
    public int getMoonPhase(long time) {
        JsonElement phase = this.dimension.timeline.at("visual/moon_phase", (double) time);
        if (phase == null && !this.dimension.moon()) {
            phase = this.dimension.looks.attribute("visual/moon_phase");
            if (phase == null) {
                return 0;
            }
        }
        return phase == null ? super.getMoonPhase(time) : Math.max(0, MOONS.indexOf(phase.getAsString()));
    }

    private double now(float partialTicks) {
        return (double) this.world.getWorldTime() + partialTicks;
    }

    /** {@code gameplay/sky_light_level}: what the sky gives by day and night, which mobs and crops go by. */
    @Override
    public float getSunBrightnessFactor(float partialTicks) {
        PackDimension d = this.dimension;
        float all = d.looks.number("gameplay/sky_light_level", 15.0F);
        if (d.day() && all == 15.0F && !d.timeline.has("gameplay/sky_light_level") || this.world == null) {
            return super.getSunBrightnessFactor(partialTicks);
        }
        float level = all;
        if (d.day()) {
            level *= (15 - (int) ((1.0F - super.getSunBrightnessFactor(partialTicks)) * 11.0F)) / 15.0F;
        }
        level = d.timeline.at("gameplay/sky_light_level", level, this.now(partialTicks));
        if (!d.day() && this.weather()) {
            float thunder = this.world.getThunderStrength(partialTicks);
            level += Math.max(0.0F, this.world.getRainStrength(partialTicks) - thunder) * 0.3125F * (4.0F - level);
            level += thunder * 0.52734375F * (4.0F - level);
        }
        // The game takes (int) ((1 - this) * 11) from the light.
        int less = (int) (15.0F - Math.max(0.0F, Math.min(15.0F, level)));
        return 1.0F - (less + 0.01F) / 11.0F;
    }

    /** Where time stands still it is never day: nothing burns, and no bed has to wait. */
    @Override
    public boolean isDaytime() {
        return !this.dimension.still() && super.isDaytime();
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
        JsonElement e = this.world == null ? null : this.dimension.timeline.at("gameplay/bed_rule", this.now(0.0F));
        e = e == null ? this.dimension.looks.attribute("gameplay/bed_rule") : e;
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    /**
     * Always no: with a yes, the game brings a player who died here back here, bed or not, and never asks
     * {@link #getRespawnDimension}. Whether a bed works here is {@link #canSleepAt}'s answer.
     */
    @Override
    public boolean canRespawnHere() {
        return false;
    }

    private boolean bedSetsSpawn() {
        JsonObject rule = this.bedRule();
        if (rule != null) {
            return !rule.has("can_set_spawn") || !rule.get("can_set_spawn").getAsString().equals("never");
        }
        return this.dimension.looks.yes(null, "bed_works", true);
    }

    @Override
    public int getRespawnDimension(EntityPlayerMP player) {
        // Where a bed holds a spawn, the player comes back to it; the game asks with the dimension they died in.
        return this.respawn(player, this.world, this.getDimension());
    }

    int respawn(EntityPlayerMP player, World world, int here) {
        BlockPos bed = this.bedSetsSpawn() ? player.getBedLocation(here) : null;
        return bed != null && EntityPlayer.getBedSpawnLocation(world, bed, player.isSpawnForced(here)) != null ? here : 0;
    }

    @Override
    public WorldSleepResult canSleepAt(EntityPlayer player, BlockPos pos) {
        JsonObject rule = this.bedRule();
        if (rule == null) {
            return this.bedSetsSpawn() ? WorldSleepResult.ALLOW : WorldSleepResult.BED_EXPLODES;
        }
        if (PackDimension.explodes(rule)) {
            return WorldSleepResult.BED_EXPLODES;
        }
        return rule.has("can_sleep") && rule.get("can_sleep").getAsString().equals("never") ? WorldSleepResult.DENY : WorldSleepResult.ALLOW;
    }

    /** Whether a bed lets the player sleep by the time there: 1 yes, 0 no, -1 as the game says. */
    int sleeps() {
        JsonObject rule = this.bedRule();
        String when = rule == null || !rule.has("can_sleep") ? "" : rule.get("can_sleep").getAsString();
        return when.equals("always") ? 1 : when.equals("never") || when.equals("when_dark") && this.dimension.still() ? 0 : -1;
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
    public boolean canDoLightning(Chunk chunk) {
        return this.weather();
    }

    @Override
    public boolean canDoRainSnowIce(Chunk chunk) {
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
        PackDimension d = this.dimension;
        // This game's lightmap has a fifth of it at night already.
        float plain = super.getSunBrightness(partialTicks);
        float factor = d.looks.number("visual/sky_light_factor", 1.0F);
        factor = d.fixedTime() >= 0L && d.looks.attribute("visual/sky_light_factor") != null ? factor : factor * plain;
        return d.timeline.at("visual/sky_light_factor", factor, this.now(partialTicks));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public float getCloudHeight() {
        float height = this.dimension.looks.number("visual/cloud_height", 192.33F);
        return this.dimension.clouds() ? this.dimension.timeline.at("visual/cloud_height", height, this.now(0.0F)) : -10000.0F;
    }

    /** White, at four fifths, is the game's own. */
    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getCloudColor(float partialTicks) {
        Vec3d c = super.getCloudColor(partialTicks);
        JsonElement own = this.dimension.looks.attribute("visual/cloud_color");
        float[] by = own == null ? null : Attributes.argument(own, "override");
        if (by != null && by.length == 4) {
            c = new Vec3d(c.x * by[0], c.y * by[1], c.z * by[2]);
        }
        return this.timed("visual/cloud_color", c, partialTicks);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public float getStarBrightness(float partialTicks) {
        float own = this.dimension.day() ? super.getStarBrightness(partialTicks) : this.dimension.looks.number("visual/star_brightness",
                this.dimension.fixedTime() >= 0L ? super.getStarBrightness(partialTicks) : 0.0F);
        return this.dimension.timeline.at("visual/star_brightness", own, this.now(partialTicks));
    }

    private Vec3d timed(String attribute, Vec3d color, float partialTicks) {
        if (!this.dimension.timeline.has(attribute)) {
            return color;
        }
        float[] c = this.dimension.timeline.at(attribute, new float[] {(float) color.x, (float) color.y, (float) color.z, 1.0F}, this.now(partialTicks));
        return new Vec3d(Math.max(0.0F, Math.min(1.0F, c[0])), Math.max(0.0F, Math.min(1.0F, c[1])), Math.max(0.0F, Math.min(1.0F, c[2])));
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
        PackDimension d = this.dimension;
        if (!this.isSurfaceWorld()) {
            return null;
        }
        float[] own = d.day() || d.fixedTime() >= 0L ? super.calcSunriseSunsetColors(angle, partialTicks) : null;
        JsonElement given = d.day() ? null : d.looks.attribute("visual/sunrise_sunset_color");
        float[] color = given == null ? null : Attributes.argument(given, "override");
        if (color == null && !d.timeline.has("visual/sunrise_sunset_color")) {
            return own;
        }
        color = color != null ? color : own != null ? own : new float[4];
        color = d.timeline.at("visual/sunrise_sunset_color", color, this.now(partialTicks));
        return color.length < 4 || color[3] <= 0.0F ? null : color;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getFogColor(float angle, float partialTicks) {
        return this.timed("visual/fog_color", this.fog(angle, partialTicks), partialTicks);
    }

    /** Where a timeline changes the fog, the biomes' color is under it; elsewhere it joins later. */
    @SideOnly(Side.CLIENT)
    private Vec3d fog(float angle, float partialTicks) {
        int color = this.dimension.looks.color("visual/fog_color", "fog_color");
        if (this.dimension.timeline.has("visual/fog_color")) {
            color = PackLooks.fog(this.world, color);
        }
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
        if (!this.dimension.day() && this.dimension.fixedTime() < 0L) {
            return c;
        }
        float day = Math.max(0.0F, Math.min(1.0F, MathHelper.cos(angle * ((float) Math.PI * 2F)) * 2.0F + 0.5F));
        return new Vec3d(c.x * (day * 0.94F + 0.06F), c.y * (day * 0.94F + 0.06F), c.z * (day * 0.91F + 0.09F));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Vec3d getSkyColor(Entity camera, float partialTicks) {
        return this.timed("visual/sky_color", super.getSkyColor(camera, partialTicks), partialTicks);
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    @Override
    public IRenderHandler getSkyRenderer() {
        IRenderHandler own = super.getSkyRenderer();
        return own != null || !this.dimension.sky().equals("end") ? own : EndSky.INSTANCE;
    }
}
