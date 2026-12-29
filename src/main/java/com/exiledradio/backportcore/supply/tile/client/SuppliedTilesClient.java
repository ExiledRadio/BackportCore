package com.exiledradio.backportcore.supply.tile.client;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.shared.campfire.BlockCampfire;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.tile.SuppliedArchaeology;
import com.exiledradio.backportcore.supply.tile.SuppliedBell;
import com.exiledradio.backportcore.supply.tile.SuppliedContainers;
import com.exiledradio.backportcore.supply.tile.SuppliedLectern;
import com.exiledradio.backportcore.supply.tile.SuppliedLights;
import com.exiledradio.backportcore.supply.tile.SuppliedShelf;
import com.exiledradio.backportcore.supply.tile.SuppliedSigns;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleFlame;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.IStateMapper;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.client.renderer.block.statemap.StateMapperBase;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The supplied tile blocks' client side (Core 1.6.0): renderers, the state mappers of blocks whose state has more than
 * today's blockstate file keys on (a lectern's book and power, a campfire's signal fire, the chests' and pot's facing,
 * which their renderers draw), the items drawn by renderers, and the soul and copper torches' flames.
 *
 * @since 1.6.0
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class SuppliedTilesClient {

    private static TextureAtlasSprite soulFlame;
    private static TextureAtlasSprite copperFlame;

    private SuppliedTilesClient() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        ClientRegistry.bindTileEntitySpecialRenderer(SuppliedSigns.Tile.class, new SignTextRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(SuppliedContainers.CopperChestTile.class, new SuppliedTileRenderers.CopperChest());
        ClientRegistry.bindTileEntitySpecialRenderer(SuppliedArchaeology.PotTile.class, new SuppliedTileRenderers.Pot());
        ClientRegistry.bindTileEntitySpecialRenderer(SuppliedBell.Tile.class, new SuppliedTileRenderers.Bell());
        ClientRegistry.bindTileEntitySpecialRenderer(SuppliedLectern.Tile.class, new SuppliedTileRenderers.LecternBook());
        ClientRegistry.bindTileEntitySpecialRenderer(SuppliedShelf.Tile.class, new SuppliedTileRenderers.Shelf());
        for (Block block : SuppliedBlocks.blocks().values()) {
            IStateMapper mapper = mapper(block);
            if (mapper != null) {
                ModelLoader.setCustomStateMapper(block, mapper);
            }
            itemRenderer(block);
        }
    }

    private static final SuppliedTileRenderers.Items ITEMS = new SuppliedTileRenderers.Items();

    /** @return how this block's states name their models, or null for the states' own names */
    @Nullable
    public static IStateMapper mapper(Block block) {
        if (block instanceof SuppliedLectern) {
            return new StateMap.Builder().ignore(SuppliedLectern.HAS_BOOK, SuppliedLectern.POWERED).build();
        }
        if (block instanceof SuppliedLights.SoulCampfire) {
            return new StateMap.Builder().ignore(BlockCampfire.SIGNAL_FIRE).build();
        }
        if (block instanceof SuppliedContainers.CopperChest || block instanceof SuppliedArchaeology.Pot) {
            return new OneModel(block);
        }
        return null;
    }

    /** A copper chest's and a pot's item are drawn as their tile is. */
    public static void itemRenderer(Block block) {
        if (block instanceof SuppliedContainers.CopperChest || block instanceof SuppliedArchaeology.Pot) {
            Item item = SuppliedBlocks.itemOf(block);
            if (item != null && item != Items.AIR) {
                item.setTileEntityItemStackRenderer(ITEMS);
            }
        }
    }

    /** One model ({@code #normal}) for every state. */
    public static final class OneModel extends StateMapperBase {
        private final ModelResourceLocation one;

        public OneModel(Block block) {
            this.one = new ModelResourceLocation(block.getRegistryName(), "normal");
        }

        @Override
        protected ModelResourceLocation getModelResourceLocation(IBlockState state) {
            return this.one;
        }
    }

    @SubscribeEvent
    public static void stitch(TextureStitchEvent.Pre event) {
        if (event.getMap() == Minecraft.getMinecraft().getTextureMapBlocks()) {
            soulFlame = event.getMap().registerSprite(new ResourceLocation(BackportCore.MOD_ID, "particle/modern/soul_fire_flame"));
            copperFlame = event.getMap().registerSprite(new ResourceLocation(BackportCore.MOD_ID, "particle/modern/copper_fire_flame"));
        }
    }

    /** A soul or copper torch's flame: 1.12.2's torch flame with today's texture. */
    public static void flame(World world, double x, double y, double z, boolean soul) {
        TextureAtlasSprite sprite = soul ? soulFlame : copperFlame;
        if (sprite == null) {
            return;
        }
        Minecraft.getMinecraft().effectRenderer.addEffect(new Flame(world, x, y, z, sprite));
    }

    private static final class Flame extends ParticleFlame {
        /** Null while 1.12.2's constructor sets its own flame from the particle sheet (layer 0), the atlas's after. */
        private TextureAtlasSprite sprite;

        Flame(World world, double x, double y, double z, TextureAtlasSprite sprite) {
            super(world, x, y, z, 0.0D, 0.0D, 0.0D);
            this.sprite = sprite;
            setParticleTexture(sprite);
        }

        @Override
        public int getFXLayer() {
            return this.sprite == null ? 0 : 1;
        }
    }
}
