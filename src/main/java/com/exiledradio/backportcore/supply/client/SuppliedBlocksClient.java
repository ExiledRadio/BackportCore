package com.exiledradio.backportcore.supply.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.block.ModernWall;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.SuppliedPlants;
import com.exiledradio.backportcore.supply.SuppliedRedstone;
import com.exiledradio.backportcore.supply.SuppliedShapes;
import com.exiledradio.backportcore.supply.tile.client.SuppliedTilesClient;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockModelShapes;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelBakery;
import net.minecraft.client.renderer.block.model.ModelManager;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.BlockStateMapper;
import net.minecraft.client.renderer.block.statemap.IStateMapper;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.client.renderer.color.BlockColors;
import net.minecraft.client.renderer.color.ItemColors;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.IRegistry;
import net.minecraft.world.ColorizerGrass;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeColorHelper;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The supplied blocks' models and colors. Walls, fences and bars use one multipart model for all their states; fence
 * gates and doors leave {@code powered} out of their model names, as today's files do, and so do leaves, saplings, the
 * target and deepslate redstone ore with the state only commands and structures see. Mangrove leaves and bushes
 * are tinted as today's game tints them. Since 1.5.0.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class SuppliedBlocksClient {

    /** Today's {@code FoliageColor.FOLIAGE_MANGROVE}. */
    private static final int MANGROVE = 0x92C648;

    private SuppliedBlocksClient() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Block block : SuppliedBlocks.blocks().values()) {
            IStateMapper mapper = mapper(block);
            if (mapper != null) {
                ModelLoader.setCustomStateMapper(block, mapper);
            }
            Item item = ownItem(block);
            if (item != null) {
                ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(block.getRegistryName(), "inventory"));
            }
        }
    }

    @Nullable
    private static IStateMapper mapper(Block block) {
        if (block instanceof ModernWall || block instanceof SuppliedShapes.Fence
                || block instanceof SuppliedShapes.Pane) {
            return new SuppliedTilesClient.OneModel(block);
        }
        if (block instanceof BlockFenceGate) {
            return new StateMap.Builder().ignore(BlockFenceGate.POWERED).build();
        }
        if (block instanceof SuppliedPlants.Leaves) {
            return new StateMap.Builder().ignore(BlockLeaves.DECAYABLE).build();
        }
        if (block instanceof SuppliedPlants.Sapling) {
            return new StateMap.Builder().ignore(BlockSapling.STAGE).build();
        }
        if (block instanceof SuppliedRedstone.Target) {
            return new StateMap.Builder().ignore(SuppliedRedstone.Target.POWER).build();
        }
        if (block instanceof SuppliedRedstone.RedstoneOre) {
            return new StateMap.Builder().ignore(SuppliedRedstone.RedstoneOre.LIT).build();
        }
        return block instanceof BlockDoor ? new StateMap.Builder().ignore(BlockDoor.POWERED).build() : null;
    }

    /** @return the item of the block's own name, or null: a wall sign's item is its floor sign's (supply/tile) */
    @Nullable
    private static Item ownItem(Block block) {
        Item item = SuppliedBlocks.itemOf(block);
        return item != Items.AIR && block.getRegistryName() != null && block.getRegistryName().equals(item.getRegistryName()) ? item
                : null;
    }

    // ---- one world's (since 1.9.0)

    /** For the self-test: blocks given their models after startup, and those that got none. */
    private static volatile int baked;

    /**
     * Every supplied block's textures are in the block atlas from the start, so a world whose data packs need one that
     * was not registered then has its models made without loading the resources again (some 400 textures of 16x16).
     */
    @SubscribeEvent
    public static void stitch(TextureStitchEvent.Pre event) {
        if (event.getMap() != Minecraft.getMinecraft().getTextureMapBlocks() || !PackRepository.active()) {
            return;
        }
        try (InputStream in = SuppliedBlocksClient.class.getResourceAsStream("/assets/backportcore/supplied/generated.txt")) {
            if (in == null) {
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                if ((line.startsWith("textures/blocks/") || line.startsWith("textures/items/")) && line.endsWith(".png")) {
                    event.getMap().registerSprite(new ResourceLocation(BackportCore.MOD_ID,
                            line.substring("textures/".length(), line.length() - ".png".length())));
                }
            }
        } catch (IOException e) {
            BackportCore.LOGGER.error("Supplied blocks' textures could not be listed.", e);
        }
    }

    /** The open world's (or server's) blocks get their models, on the client thread before it draws the world. */
    public static void bakeLater() {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            List<Block> blocks = new ArrayList<Block>();
            for (String path : SuppliedBlocks.forWorld()) {
                Block block = SuppliedBlocks.block(path);
                if (block != null) {
                    blocks.add(block);
                }
            }
            bake(blocks);
        });
    }

    /** Gives these registered blocks and their items what startup gives every block: models and colors. */
    public static void bake(List<Block> blocks) {
        Minecraft mc = Minecraft.getMinecraft();
        long start = System.nanoTime();
        BlockModelShapes shapes = mc.getBlockRendererDispatcher().getBlockModelShapes();
        ModelManager manager = shapes.getModelManager();
        for (Block block : blocks) {
            IStateMapper mapper = mapper(block);
            mapper = mapper == null ? SuppliedTilesClient.mapper(block) : mapper;
            if (mapper != null) {
                shapes.registerBlockWithStateMapper(block, mapper);
            }
            SuppliedTilesClient.itemRenderer(block);
            color(block, mc.getBlockColors(), mc.getItemColors());
        }
        baked = 0;
        try {
            IRegistry<ModelResourceLocation, IBakedModel> registry = ObfuscationReflectionHelper.getPrivateValue(ModelManager.class, manager,
                    "field_174958_a");
            Map<IBlockState, IBakedModel> store = ObfuscationReflectionHelper.getPrivateValue(BlockModelShapes.class, shapes, "field_178129_a");
            ModelLoader loader = new ModelLoader(mc.getResourceManager(), mc.getTextureMapBlocks(), shapes);
            Method load = ModelBakery.class.getDeclaredMethod("loadBlock", BlockStateMapper.class, Block.class, ResourceLocation.class);
            load.setAccessible(true);
            Field models = ModelLoader.class.getDeclaredField("stateModels");
            models.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<ModelResourceLocation, IModel> made = (Map<ModelResourceLocation, IModel>) models.get(loader);
            for (Block block : blocks) {
                for (ResourceLocation file : shapes.getBlockStateMapper().getBlockstateLocations(block)) {
                    load.invoke(loader, shapes.getBlockStateMapper(), block, file);
                }
                Item item = ownItem(block);
                if (item != null) {
                    ModelResourceLocation id = new ModelResourceLocation(block.getRegistryName(), "inventory");
                    made.put(id, itemModel(id));
                }
            }
            for (Map.Entry<ModelResourceLocation, IModel> e : new ArrayList<Map.Entry<ModelResourceLocation, IModel>>(made.entrySet())) {
                registry.putObject(e.getKey(), e.getValue().bake(e.getValue().getDefaultState(), DefaultVertexFormats.ITEM,
                        sprite -> mc.getTextureMapBlocks().getAtlasSprite(sprite.toString())));
            }
            for (Block block : blocks) {
                boolean whole = true;
                for (Map.Entry<IBlockState, ModelResourceLocation> e : shapes.getBlockStateMapper().getVariants(block).entrySet()) {
                    IBakedModel model = manager.getModel(e.getValue());
                    store.put(e.getKey(), model);
                    whole &= model != manager.getMissingModel();
                }
                Item item = ownItem(block);
                if (item != null) {
                    mc.getRenderItem().getItemModelMesher().register(item, 0, new ModelResourceLocation(block.getRegistryName(), "inventory"));
                }
                if (whole) {
                    baked++;
                } else {
                    BackportCore.LOGGER.warn("Supplied blocks: {} has no model for some of its states.", block.getRegistryName());
                }
            }
            BackportCore.LOGGER.info("Supplied blocks: {} blocks of this world's data packs have their models ({} ms).", baked,
                    (System.nanoTime() - start) / 1000000);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Another mod's model loader: load the resources again, as F3+T does, with the blocks registered.
            BackportCore.LOGGER.warn("Supplied blocks: their models could not be made on their own; loading the resources again.", e);
            mc.refreshResources();
        }
    }

    private static IModel itemModel(ModelResourceLocation id) {
        try {
            return ModelLoaderRegistry.getModel(id);
        } catch (Exception blockstate) {
            // The block state has no "inventory" model: most items have a file of their own.
            return ModelLoaderRegistry.getModelOrLogError(new ResourceLocation(id.getNamespace(), "item/" + id.getPath()),
                    "Supplied blocks: no item model for " + id);
        }
    }

    private static void color(Block block, BlockColors blocks, ItemColors items) {
        String t = SuppliedBlocks.row(block) == null ? null : SuppliedBlocks.row(block).tint;
        if (t == null) {
            return;
        }
        blocks.registerBlockColorHandler((state, world, pos, index) -> tint(t, world, pos), block);
        Item item = SuppliedBlocks.itemOf(block);
        if (item instanceof ItemBlock) {
            items.registerItemColorHandler((stack, index) -> tint(t, null, null), item);
        }
    }

    private static int tint(String tint, IBlockAccess world, BlockPos pos) {
        if ("mangrove".equals(tint)) {
            return MANGROVE;
        }
        return world != null && pos != null ? BiomeColorHelper.getGrassColorAtPos(world, pos) : ColorizerGrass.getGrassColor(0.5D, 1.0D);
    }

    @SubscribeEvent
    public static void blockColors(ColorHandlerEvent.Block event) {
        for (Block block : SuppliedBlocks.blocks().values()) {
            String t = SuppliedBlocks.row(block) == null ? null : SuppliedBlocks.row(block).tint;
            if (t != null) {
                event.getBlockColors().registerBlockColorHandler((state, world, pos, index) -> tint(t, world, pos), block);
            }
        }
    }

    @SubscribeEvent
    public static void itemColors(ColorHandlerEvent.Item event) {
        for (Block block : SuppliedBlocks.blocks().values()) {
            String t = SuppliedBlocks.row(block) == null ? null : SuppliedBlocks.row(block).tint;
            Item item = SuppliedBlocks.itemOf(block);
            if (t != null && item instanceof ItemBlock) {
                event.getItemColors().registerItemColorHandler((stack, index) -> tint(t, null, null), item);
            }
        }
    }
}
