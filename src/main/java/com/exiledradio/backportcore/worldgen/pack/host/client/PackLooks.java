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
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.BiomeEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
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

    private static final Map<Looks, List<Air>> AIR = new IdentityHashMap<Looks, List<Air>>();
    private static final Random RANDOM = new Random();

    private PackLooks() {
    }

    public static void preInit() {
        MinecraftForge.EVENT_BUS.register(new Events());
        MinecraftForge.EVENT_BUS.register(new PackSounds());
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
                int color = l == null ? Looks.NONE : l.color(attribute, effect);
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

    /** Whether anything a pack says can be seen. */
    private static boolean on(@Nullable World world) {
        return world != null && (PackBiomes.looked() || PackWorlds.dimension(world.provider.getDimension()) != null);
    }

    public static final class Events {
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
            } else {
                // The dimension's own is in its provider's color already.
                int under = plain(world, d);
                times = times(world, at, "visual/fog_color", "fog_color", under, Looks.NONE);
            }
            if (times != null) {
                event.setRed(Math.min(1.0F, event.getRed() * times[0]));
                event.setGreen(Math.min(1.0F, event.getGreen() * times[1]));
                event.setBlue(Math.min(1.0F, event.getBlue() * times[2]));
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
            float end = number(eye.world, at, d, "visual/fog_end_distance", Float.NaN);
            if (Float.isNaN(end) || end >= 1024.0F) {
                return;
            }
            float start = number(eye.world, at, d, "visual/fog_start_distance", 0.0F);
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
