package com.exiledradio.backportcore.worldgen.pack.host.client;

import com.exiledradio.backportcore.mcfunction.cmd.WorldCommands;
import com.exiledradio.backportcore.worldgen.UndergroundBiomes;
import com.exiledradio.backportcore.worldgen.pack.host.Looks;
import com.exiledradio.backportcore.worldgen.pack.host.PackBiomes;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;
import com.exiledradio.backportcore.worldgen.pack.host.WorldBiome;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.BiomeEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * How data packs' biomes and dimensions look: fog and its distances, water's fog, the sky, grass and leaves, and the
 * particles in the air. Colors are the mean of the biomes around the camera, so one runs into the next.
 */
@SideOnly(Side.CLIENT)
public final class PackLooks {
    /** What 1.12.2 starts from in the overworld and under water; a pack's color changes the result as it changes this. */
    private static final int FOG = 0xC0D8FF;
    private static final int WATER_FOG = 0x050533;
    private static final int AROUND = 2;

    private static final class Air {
        final float chance;
        final WorldCommands.Particle particle;

        Air(float chance, WorldCommands.Particle particle) {
            this.chance = chance;
            this.particle = particle;
        }
    }

    private static final Field FOG_NOW = ReflectionHelper.findField(EntityRenderer.class, "fogColor1", "field_78539_ae");
    private static final Field FOG_BEFORE = ReflectionHelper.findField(EntityRenderer.class, "fogColor2", "field_78535_ad");
    private static final Map<Looks, List<Air>> AIR = new IdentityHashMap<Looks, List<Air>>();
    private static final Random RANDOM = new Random();

    private PackLooks() {
    }

    public static void preInit() {
        MinecraftForge.EVENT_BUS.register(new Events());
        MinecraftForge.EVENT_BUS.register(new PackSounds());
        com.exiledradio.backportcore.presentation.client.FogPipeline.add("1.16", "the sky of the game's biomes a data pack changed",
                new com.exiledradio.backportcore.presentation.client.FogPipeline.Step() {
            @Override
            public void sky(com.exiledradio.backportcore.presentation.client.FogPipeline.Sky sky) {
                changedSky(sky);
            }
        });
    }

    /** A pack's own biomes say their sky themselves; the game's say 1.12.2's, so it is carried over to the file's. */
    private static void changedSky(com.exiledradio.backportcore.presentation.client.FogPipeline.Sky sky) {
        if (!PackBiomes.looked()) {
            return;
        }
        BlockPos at = new BlockPos(sky.entity.posX, sky.entity.posY, sky.entity.posZ);
        Biome biome = sky.world.getBiome(at);
        Looks l = Events.changed(biome);
        int color = l == null ? Looks.NONE : l.color("visual/sky_color", "sky_color");
        PackDimension d = PackWorlds.dimension(sky.world.provider.getDimension());
        if (color == Looks.NONE || d != null && d.timeline.has("visual/sky_color")) {
            return;
        }
        int old = biome.getSkyColorByTemp(biome.getTemperature(at));
        sky.red *= (color >> 16 & 255) / Math.max(1.0D, old >> 16 & 255);
        sky.green *= (color >> 8 & 255) / Math.max(1.0D, old >> 8 & 255);
        sky.blue *= (color & 255) / Math.max(1.0D, old & 255);
    }

    /** How the place looks by its biome's file, or null where no pack has one. */
    @Nullable
    static Looks at(World world, BlockPos pos) {
        return PackBiomes.looks(UndergroundBiomes.biomeAt(world, pos));
    }

    /** One of an attribute's colors around the camera against {@code plain}, as what to multiply the game's color by. */
    @Nullable
    private static float[] times(World world, BlockPos at, String attribute, String effect, int plain, int own) {
        float[] sum = new float[3];
        boolean any = own != Looks.NONE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -AROUND; dx <= AROUND; dx++) {
            for (int dz = -AROUND; dz <= AROUND; dz++) {
                Looks l = at(world, pos.setPos(at.getX() + dx * 6, at.getY(), at.getZ() + dz * 6));
                int color = l == null ? Looks.NONE : l.color(attribute, effect, own != Looks.NONE ? own : plain);
                any |= color != Looks.NONE;
                color = color != Looks.NONE ? color : own != Looks.NONE ? own : plain;
                sum[0] += (color >> 16 & 255) / Math.max(1.0F, plain >> 16 & 255);
                sum[1] += (color >> 8 & 255) / Math.max(1.0F, plain >> 8 & 255);
                sum[2] += (color & 255) / Math.max(1.0F, plain & 255);
            }
        }
        if (!any) {
            return null;
        }
        int n = (AROUND * 2 + 1) * (AROUND * 2 + 1);
        return new float[] {sum[0] / n, sum[1] / n, sum[2] / n};
    }

    /** An attribute's mean around the camera: the biomes' value, else the dimension's, else {@code plain}. */
    private static float number(World world, BlockPos at, @Nullable PackDimension d, String attribute, float plain) {
        float own = d == null ? plain : d.looks.number(attribute, plain);
        float sum = 0.0F;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Looks l = at(world, pos.setPos(at.getX() + dx * 12, at.getY(), at.getZ() + dz * 12));
                sum += l == null ? own : l.number(attribute, own);
            }
        }
        return sum / 9.0F;
    }

    /** The fog's color around the camera by its biomes, over the dimension's; {@link Looks#NONE} where neither says. */
    public static int fog(World world, int own) {
        Entity eye = Minecraft.getMinecraft().getRenderViewEntity();
        if (eye == null) {
            return own;
        }
        int under = own == Looks.NONE ? FOG : own;
        float[] t = times(world, new BlockPos(eye.posX, eye.posY + eye.getEyeHeight(), eye.posZ), "visual/fog_color", "fog_color", under, Looks.NONE);
        return t == null ? own : channel((under >> 16 & 255) * t[0]) << 16 | channel((under >> 8 & 255) * t[1]) << 8 | channel((under & 255) * t[2]);
    }

    private static int channel(float c) {
        return Math.max(0, Math.min(255, Math.round(c)));
    }

    /** What the lightmap is made from, in a dimension a pack describes. */
    public static void light(World world, com.exiledradio.backportcore.presentation.LightmapColors.Inputs in, float partialTicks) {
        PackDimension d = PackWorlds.dimension(world.provider.getDimension());
        Entity eye = Minecraft.getMinecraft().getRenderViewEntity();
        if (d == null || eye == null) {
            return;
        }
        Looks l = at(world, new BlockPos(eye.posX, eye.posY + eye.getEyeHeight(), eye.posZ));
        double time = world.getWorldTime() + (double) partialTicks;
        boolean day = d.day();
        if (!d.vanilla() && !d.looks.modern()) {
            com.exiledradio.backportcore.presentation.LightmapColors.ambient(in, d.ambientLight());
        }
        light(d, l, "visual/ambient_light_color", in.ambientColor, time, !d.vanilla() && d.looks.modern() ? 0x000000 : Looks.NONE);
        light(d, l, "visual/block_light_tint", in.blockLightTint, time, Looks.NONE);
        light(d, l, "visual/night_vision_color", in.nightVisionColor, time, Looks.NONE);
        float[] sky = in.skyLightColor;
        if (!day && d.looks.modern()) {
            sky[0] = sky[1] = sky[2] = 1.0F;
        }
        light(d, l, "visual/sky_light_color", sky, time, Looks.NONE);
        float factor = day ? in.skyFactor : d.skylight() ? 1.0F : 0.0F;
        if (d.looks.attribute("visual/sky_light_factor") != null || l != null && l.attribute("visual/sky_light_factor") != null) {
            float own = d.looks.number("visual/sky_light_factor", 1.0F);
            own = l == null ? own : l.number("visual/sky_light_factor", own);
            factor = day ? factor * own : own;
        }
        if (day || d.looks.modern()) {
            in.skyFactor = d.timeline.at("visual/sky_light_factor", factor, time);
        }
    }

    private static void light(PackDimension d, @Nullable Looks biome, String attribute, float[] out, double time, int none) {
        int own = d.looks.color(attribute, "");
        own = own == Looks.NONE ? none : own;
        if (biome != null) {
            int b = biome.color(attribute, "", own);
            own = b == Looks.NONE ? own : b;
        }
        if (own != Looks.NONE) {
            boolean day = d.day() && attribute.equals("visual/sky_light_color");
            for (int i = 0; i < 3; i++) {
                float c = (own >> 16 - i * 8 & 255) / 255.0F;
                out[i] = day ? out[i] * c : c;
            }
        }
        if (d.timeline.has(attribute)) {
            float[] c = d.timeline.at(attribute, new float[] {out[0], out[1], out[2], 1.0F}, time);
            System.arraycopy(c, 0, out, 0, 3);
        }
    }

    /** Whether anything a pack says can be seen. */
    private static boolean on(@Nullable World world) {
        return world != null && (PackBiomes.looked() || PackWorlds.dimension(world.provider.getDimension()) != null);
    }

    private static Field skyKept;

    /**
     * Forge mixes the sky from the biomes around and keeps it until the player is in another column: after a change of
     * dimension, or while chunks still arrive, that is the sky of somewhere else. Twice a second it looks again.
     */
    static void freshSky() {
        try {
            if (skyKept == null) {
                skyKept = ReflectionHelper.findField(net.minecraftforge.client.ForgeHooksClient.class, "skyInit");
            }
            skyKept.setBoolean(null, false);
        } catch (IllegalAccessException | RuntimeException e) {
            com.exiledradio.backportcore.BackportCore.LOGGER.debug("The sky's color is kept as Forge keeps it: {}", e.toString());
        }
    }

    public static final class Events {
        private int ticks;

        @SubscribeEvent
        public void onSky(net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent event) {
            if (event.phase == net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END && ++this.ticks % 10 == 0
                    && on(Minecraft.getMinecraft().world)) {
                freshSky();
            }
        }

        /** After {@link com.exiledradio.backportcore.presentation.client.FogPipeline}'s versions. */
        @SubscribeEvent
        public void onColors(EntityViewRenderEvent.FogColors event) {
            Entity eye = event.getEntity();
            World world = eye.world;
            if (!on(world) || event.getState().getMaterial() == Material.LAVA) {
                return;
            }
            PackDimension d = PackWorlds.dimension(world.provider.getDimension());
            BlockPos at = new BlockPos(eye.posX, eye.posY + eye.getEyeHeight(), eye.posZ);
            float[] times;
            if (event.getState().getMaterial() == Material.WATER) {
                times = times(world, at, "visual/water_fog_color", "water_fog_color", WATER_FOG,
                        d == null ? Looks.NONE : d.looks.color("visual/water_fog_color", "water_fog_color"));
                if (d != null && d.timeline.has("visual/water_fog_color")) {
                    float[] c = {5 / 255.0F, 5 / 255.0F, 0x33 / 255.0F, 1.0F};
                    for (int i = 0; i < 3 && times != null; i++) {
                        c[i] *= times[i];
                    }
                    c = d.timeline.at("visual/water_fog_color", c, world.getWorldTime() + event.getRenderPartialTicks());
                    times = new float[] {c[0] * 51.0F, c[1] * 51.0F, c[2] * 5.0F};
                }
            } else if (d != null && d.timeline.has("visual/fog_color")
                    || com.exiledradio.backportcore.presentation.versions.client.Look264Client.improved(eye, event.getState())) {
                return;
            } else {
                // The dimension's own is in its provider's color already.
                int under = plain(world, d);
                times = times(world, at, "visual/fog_color", "fog_color", under, Looks.NONE);
                if ((times != null || d != null) && !world.provider.isSurfaceWorld()) {
                    float lit = lit(eye, (float) event.getRenderPartialTicks());
                    times = times == null ? new float[] {lit, lit, lit} : new float[] {times[0] * lit, times[1] * lit, times[2] * lit};
                }
            }
            if (times != null) {
                event.setRed(Math.min(1.0F, event.getRed() * times[0]));
                event.setGreen(Math.min(1.0F, event.getGreen() * times[1]));
                event.setBlue(Math.min(1.0F, event.getBlue() * times[2]));
            }
        }

        /**
         * 1.12.2 darkens the fog by the light where the player stands, which no version with colors in its biomes' files
         * does: what undoes that. In the overworld Improved Fog's color has none of it; Night Vision is past it too.
         */
        private static float lit(Entity eye, float partialTicks) {
            if (eye instanceof EntityLivingBase && ((EntityLivingBase) eye).isPotionActive(MobEffects.NIGHT_VISION)) {
                return 1.0F;
            }
            try {
                EntityRenderer renderer = Minecraft.getMinecraft().entityRenderer;
                float before = FOG_BEFORE.getFloat(renderer);
                return 1.0F / Math.max(0.05F, before + (FOG_NOW.getFloat(renderer) - before) * partialTicks);
            } catch (IllegalAccessException e) {
                return 1.0F;
            }
        }

        private static int plain(World world, @Nullable PackDimension d) {
            if (d != null && !d.vanilla()) {
                int own = d.looks.color("visual/fog_color", "fog_color");
                return own != Looks.NONE ? own : d.sky().equals("overworld") ? FOG : d.sky().equals("end") ? 0x181318 : 0x330808;
            }
            switch (world.provider.getDimension()) {
                case -1:
                    return 0x330808;
                case 1:
                    return 0x181318;
                default:
                    return FOG;
            }
        }

        @SubscribeEvent
        public void onDistance(EntityViewRenderEvent.RenderFogEvent event) {
            Entity eye = event.getEntity();
            if (!on(eye.world) || event.getState().getMaterial().isLiquid() || event.getFogMode() < 0) {
                return;
            }
            PackDimension d = PackWorlds.dimension(eye.world.provider.getDimension());
            BlockPos at = new BlockPos(eye.posX, eye.posY + eye.getEyeHeight(), eye.posZ);
            double time = eye.world.getWorldTime() + event.getRenderPartialTicks();
            float end = number(eye.world, at, d, "visual/fog_end_distance", d != null && d.timeline.has("visual/fog_end_distance") ? 1024.0F : Float.NaN);
            end = d == null ? end : d.timeline.at("visual/fog_end_distance", end, time);
            if (Float.isNaN(end) || end >= 1024.0F) {
                return;
            }
            float start = number(eye.world, at, d, "visual/fog_start_distance", 0.0F);
            start = d == null ? start : d.timeline.at("visual/fog_start_distance", start, time);
            float far = event.getFarPlaneDistance();
            if (end < far) {
                GlStateManager.setFogStart(start);
                GlStateManager.setFogEnd(Math.max(start + 1.0F, end));
            }
        }

        // ---- the game's own biomes a pack changed; a pack's own say it themselves

        @SubscribeEvent
        public void onGrass(BiomeEvent.GetGrassColor event) {
            Looks l = changed(event.getBiome());
            int color = l == null ? Looks.NONE : l.color(null, "grass_color");
            if (color != Looks.NONE) {
                event.setNewColor(color);
            }
        }

        @SubscribeEvent
        public void onLeaves(BiomeEvent.GetFoliageColor event) {
            Looks l = changed(event.getBiome());
            int color = l == null ? Looks.NONE : l.color(null, "foliage_color");
            if (color != Looks.NONE) {
                event.setNewColor(color);
            }
        }

        @Nullable
        private static Looks changed(Biome biome) {
            return biome instanceof WorldBiome ? null : PackBiomes.looks(biome);
        }

        // ---- the air

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            if (mc.world == null) {
                AIR.clear();
                return;
            }
            if (mc.isGamePaused() || mc.player == null || !PackBiomes.looked()) {
                return;
            }
            BlockPos at = new BlockPos(mc.player);
            // Most biomes have none: look before drawing lots.
            boolean any = false;
            for (int i = 0; i < 9 && !any; i++) {
                Looks l = at(mc.world, at.add((i % 3 - 1) * 24, 0, (i / 3 - 1) * 24));
                any = l != null && !air(l).isEmpty();
            }
            if (any) {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int i = 0; i < 667; i++) {
                    around(mc.world, at, 16, pos);
                    around(mc.world, at, 32, pos);
                }
            }
        }
    }

    private static void around(World world, BlockPos at, int range, BlockPos.MutableBlockPos pos) {
        pos.setPos(at.getX() + RANDOM.nextInt(range) - RANDOM.nextInt(range), at.getY() + RANDOM.nextInt(range) - RANDOM.nextInt(range),
                at.getZ() + RANDOM.nextInt(range) - RANDOM.nextInt(range));
        Looks l = at(world, pos);
        if (l == null) {
            return;
        }
        for (Air a : air(l)) {
            if (RANDOM.nextFloat() <= a.chance) {
                IBlockState state = world.getBlockState(pos);
                if (!state.isFullCube()) {
                    spawn(world, a.particle, pos.getX() + RANDOM.nextDouble(), pos.getY() + RANDOM.nextDouble(), pos.getZ() + RANDOM.nextDouble());
                }
            }
        }
    }

    private static List<Air> air(Looks l) {
        List<Air> known = AIR.get(l);
        if (known != null) {
            return known;
        }
        JsonElement e = l.attribute("visual/ambient_particles");
        JsonArray all = new JsonArray();
        if (e != null && e.isJsonArray()) {
            all = e.getAsJsonArray();
        } else if (e == null && l.effect("particle") != null) {
            all.add(l.effect("particle"));
        }
        List<Air> out = new ArrayList<Air>();
        for (JsonElement one : all) {
            JsonObject o = one.getAsJsonObject();
            JsonElement p = o.has("particle") ? o.get("particle") : o.get("options");
            JsonObject type = new JsonObject();
            if (p != null && p.isJsonObject()) {
                type = p.getAsJsonObject();
            } else if (p != null) {
                type.add("type", p);
            }
            WorldCommands.Particle particle = type.has("type") ? WorldCommands.particle(type) : null;
            if (particle != null && o.has("probability")) {
                out.add(new Air(o.get("probability").getAsFloat(), particle));
            }
        }
        out = out.isEmpty() ? Collections.<Air>emptyList() : out;
        AIR.put(l, out);
        return out;
    }

    private static void spawn(World world, WorldCommands.Particle p, double x, double y, double z) {
        if (p.type == null) {
            Drift.spawn(world, p.name.substring(p.name.indexOf(':') + 1), x, y, z);
        } else if (p.color != null) {
            world.spawnParticle(p.type, x, y, z, Math.max(p.color[0], 0.001F), p.color[1], p.color[2], p.args);
        } else {
            world.spawnParticle(p.type, x, y, z, 0.0D, 0.0D, 0.0D, p.args);
        }
    }
}
