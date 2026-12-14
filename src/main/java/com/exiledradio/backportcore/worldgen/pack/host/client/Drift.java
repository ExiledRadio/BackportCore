package com.exiledradio.backportcore.worldgen.pack.host.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The specks in some biomes' air that 1.12.2 has no particle for: ash, spores, and others the same way. */
@SideOnly(Side.CLIENT)
final class Drift extends Particle {
    private Drift(World world, double x, double y, double z, int color, float size, float gravity, double drift) {
        super(world, x, y, z);
        this.motionX = (world.rand.nextDouble() - 0.5D) * drift;
        this.motionY = (world.rand.nextDouble() - 0.5D) * drift * 0.5D;
        this.motionZ = (world.rand.nextDouble() - 0.5D) * drift;
        this.particleGravity = gravity;
        this.particleScale = size * (0.7F + world.rand.nextFloat() * 0.6F);
        this.particleMaxAge = 80 + world.rand.nextInt(120);
        float shade = 0.85F + world.rand.nextFloat() * 0.15F;
        this.setRBGColorF((color >> 16 & 255) / 255.0F * shade, (color >> 8 & 255) / 255.0F * shade, (color & 255) / 255.0F * shade);
        this.setParticleTextureIndex(0);
    }

    static void spawn(World world, String kind, double x, double y, double z) {
        int color;
        float gravity;
        double drift = 0.06D;
        float size = 0.5F;
        switch (kind) {
            case "ash":
                color = 0x4C4C4C;
                gravity = 0.01F;
                break;
            case "white_ash":
                color = 0xBAB1C2;
                gravity = 0.0125F;
                break;
            case "crimson_spore":
                color = 0xE6141F;
                gravity = 0.0F;
                break;
            case "warped_spore":
                color = 0x1A1AB0;
                gravity = -0.01F;
                break;
            case "spore_blossom_air":
            case "falling_spore_blossom":
                color = 0x52803C;
                gravity = 0.004F;
                break;
            case "cherry_leaves":
                color = 0xF2B7D2;
                gravity = 0.03F;
                size = 1.0F;
                break;
            case "pale_oak_leaves":
                color = 0x8C9A8A;
                gravity = 0.03F;
                size = 1.0F;
                break;
            case "firefly":
                color = 0xE8F27A;
                gravity = 0.0F;
                break;
            case "glow":
                color = 0x7FE8C8;
                gravity = 0.0F;
                break;
            default:
                return;
        }
        Minecraft.getMinecraft().effectRenderer.addEffect(new Drift(world, x, y, z, color, size, gravity, drift));
    }
}
