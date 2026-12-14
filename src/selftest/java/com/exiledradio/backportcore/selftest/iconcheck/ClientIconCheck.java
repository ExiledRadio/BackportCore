package com.exiledradio.backportcore.selftest.iconcheck;

import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** {@link IconCheckMod}'s checks. */
@SideOnly(Side.CLIENT)
public final class ClientIconCheck {

    private static final Logger LOG = LogManager.getLogger("Icon check");
    private static final File ASK = new File("config/backportcore/iconcheck.txt");
    private static final String WORLD = "backportcore_iconcheck";
    private static final int SIZE = 64;

    private String label = "run";
    private boolean world;
    /** Open the last run's world instead of a new one: the settings changed in between. */
    private boolean reopen;
    private boolean inWorld;
    private int state;
    private int ticks;
    private int pass;
    private int fail;
    private final List<String> failures = new ArrayList<String>();
    private final List<String> lines = new ArrayList<String>();
    /** Our icons, 64x64 each, in the order of the ITEM lines: iconcheck/<label>.png, 32 a row. */
    private final List<int[]> sheet = new ArrayList<int[]>();
    private int[] pixels;
    private volatile List<IBlockState> placed;
    private volatile List<BlockPos> spots;
    private volatile boolean served;
    private final List<String> serverFailures = Collections.synchronizedList(new ArrayList<String>());
    private final List<String> serverLines = Collections.synchronizedList(new ArrayList<String>());

    static boolean active() {
        return ASK.isFile();
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientIconCheck());
    }

    private ClientIconCheck() {
        try {
            List<String> ask = FileUtils.readLines(ASK, "UTF-8");
            if (!ask.isEmpty() && !ask.get(0).trim().isEmpty()) {
                this.label = ask.get(0).trim();
            }
            this.world = ask.contains("world");
            this.reopen = ask.contains("reopen");
        } catch (IOException e) {
            LOG.error("ICONCHECK cannot read " + ASK, e);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            switch (this.state) {
                case 0:
                    if (mc.currentScreen instanceof GuiMainMenu && mc.getRenderManager() != null) {
                        this.toggles();
                        this.items(mc);
                        this.states(mc);
                        this.next(this.world ? 1 : 9);
                    }
                    break;
                case 1:
                    this.open(mc);
                    this.next(2);
                    break;
                case 2:
                    if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 60) {
                        mc.getIntegratedServer().addScheduledTask(this.reopen ? this::find : this::place);
                        this.next(3);
                    }
                    break;
                case 3:
                    if (this.placed != null && this.ticks > 100) {
                        this.look(mc);
                        // Once more: opening a world can change the registries (an owner's name becomes Core's copy).
                        this.inWorld = true;
                        this.items(mc);
                        this.inventory(mc);
                        mc.getIntegratedServer().addScheduledTask(this::use);
                        this.next(4);
                    }
                    break;
                case 4:
                    if (this.served && this.ticks > 20) {
                        for (String f : this.serverFailures) {
                            this.check(f, false, "");
                        }
                        this.lines.addAll(this.serverLines);
                        mc.displayGuiScreen(null);
                        // No quitting packet first: the server can then stop before it gets loadWorld's last task, which waits for ever.
                        mc.loadWorld(null);
                        mc.displayGuiScreen(new GuiMainMenu());
                        this.next(9);
                    }
                    break;
                case 9:
                    this.done(mc);
                    this.next(10);
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            LOG.error("ICONCHECK step " + this.state, t);
            this.check("step " + this.state, false, t.toString());
            this.done(mc);
            this.next(10);
        }
    }

    private void next(int to) {
        this.state = to;
        this.ticks = 0;
    }

    private void check(String what, boolean ok, String detail) {
        if (ok) {
            this.pass++;
        } else {
            this.fail++;
            this.failures.add("FAIL " + what + (detail.isEmpty() ? "" : " | " + detail));
            LOG.error("ICONCHECK FAIL {} | {}", what, detail);
        }
    }

    private void done(Minecraft mc) {
        List<String> out = new ArrayList<String>();
        out.add("RESULT " + this.label + " pass=" + this.pass + " fail=" + this.fail);
        out.addAll(this.failures);
        out.addAll(this.lines);
        try {
            if (!this.sheet.isEmpty()) {
                java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(32 * SIZE, (this.sheet.size() + 31) / 32 * SIZE,
                        java.awt.image.BufferedImage.TYPE_INT_ARGB);
                for (int i = 0; i < this.sheet.size(); i++) {
                    image.setRGB(i % 32 * SIZE, i / 32 * SIZE, SIZE, SIZE, this.sheet.get(i), 0, SIZE);
                }
                javax.imageio.ImageIO.write(image, "png", new File(mc.gameDir, "iconcheck/" + this.label + ".png"));
            }
            FileUtils.writeLines(new File(mc.gameDir, "iconcheck/" + this.label + ".txt"), "UTF-8", out);
        } catch (IOException e) {
            LOG.error("ICONCHECK cannot write", e);
        }
        LOG.info("ICONCHECK DONE pass={} fail={}", this.pass, this.fail);
        mc.shutdown();
    }

    // ---- at the title screen

    /** Ours: a backport's own namespace, or a class of ours under minecraft:. */
    private static boolean ours(ResourceLocation id, Object thing) {
        return id != null && (id.getNamespace().endsWith("backport") || id.getNamespace().equals("backportcore")
                || thing.getClass().getName().startsWith("com.exiledradio."));
    }

    /** Every on/off setting that takes a restart (what registers is decided by those), for the runs with each one off. */
    @SuppressWarnings("unchecked")
    private void toggles() throws ReflectiveOperationException {
        java.lang.reflect.Field field = net.minecraftforge.common.config.ConfigManager.class.getDeclaredField("CONFIGS");
        field.setAccessible(true);
        for (Map.Entry<String, net.minecraftforge.common.config.Configuration> e
                : ((Map<String, net.minecraftforge.common.config.Configuration>) field.get(null)).entrySet()) {
            String file = e.getValue().getConfigFile().getName();
            if (!file.contains("backport")) {
                continue;
            }
            for (String category : e.getValue().getCategoryNames()) {
                for (net.minecraftforge.common.config.Property p : e.getValue().getCategory(category).values()) {
                    if (p.getType() == net.minecraftforge.common.config.Property.Type.BOOLEAN) {
                        this.lines.add("TOGGLE " + file + "|" + category + "|" + p.getName() + "|" + p.getBoolean() + "|"
                                + (p.requiresMcRestart() || e.getValue().getCategory(category).requiresMcRestart()));
                    }
                }
            }
        }
    }

    private void items(Minecraft mc) {
        Map<String, Set<String>> tabs = new TreeMap<String, Set<String>>();
        Map<Item, Map<String, ItemStack>> stacks = new LinkedHashMap<Item, Map<String, ItemStack>>();
        for (Item item : Item.REGISTRY) {
            stacks.put(item, new LinkedHashMap<String, ItemStack>());
        }
        new File(Minecraft.getMinecraft().gameDir, "iconcheck").mkdirs();
        // Every subtype in any tab (this is also what JEI lists), then the plain one of items in none.
        for (CreativeTabs tab : CreativeTabs.CREATIVE_TAB_ARRAY) {
            if (tab == null || tab == CreativeTabs.INVENTORY || tab == CreativeTabs.HOTBAR || tab == CreativeTabs.SEARCH) {
                continue;
            }
            NonNullList<ItemStack> list = NonNullList.create();
            tab.displayAllRelevantItems(list);
            for (ItemStack stack : list) {
                if (!stack.isEmpty() && stacks.containsKey(stack.getItem())) {
                    String key = key(stack);
                    stacks.get(stack.getItem()).put(key, stack);
                    Set<String> in = tabs.get(key);
                    if (in == null) {
                        in = new LinkedHashSet<String>();
                        tabs.put(key, in);
                    }
                    in.add(tab.getTabLabel());
                }
            }
        }
        Framebuffer buffer = new Framebuffer(SIZE, SIZE, true);
        int vanilla = 0;
        for (Map.Entry<Item, Map<String, ItemStack>> e : stacks.entrySet()) {
            Item item = e.getKey();
            if (item == Items.AIR) {
                continue;
            }
            Map<String, ItemStack> all = new LinkedHashMap<String, ItemStack>(e.getValue());
            ItemStack plain = new ItemStack(item);
            if (!all.containsKey(key(plain)) && !item.getHasSubtypes()) {
                all.put(key(plain), plain);
            } else if (all.isEmpty()) {
                all.put(key(plain), plain);
            }
            boolean ours = ours(item.getRegistryName(), item);
            for (Map.Entry<String, ItemStack> s : all.entrySet()) {
                Set<String> in = tabs.get(s.getKey());
                String result = this.icon(mc, buffer, s.getValue());
                // Vanilla's own oddities (an icon-less technical item in no tab) are not ours.
                if (ours || in != null) {
                    this.check((this.inWorld ? "icon in the world " : "icon ") + s.getKey(), result.isEmpty(), result);
                }
                if (ours) {
                    String name = s.getValue().getDisplayName();
                    this.check("name " + s.getKey(), !name.trim().isEmpty() && !name.startsWith("item.") && !name.startsWith("tile.")
                            && !name.contains(".name"), name);
                    if (this.inWorld) {
                        continue;
                    }
                    this.sheet.add(this.pixels);
                    this.lines.add("ITEM " + (this.sheet.size() - 1) + " " + s.getKey() + " | " + name + " | " + (in == null ? "no tab" : in.toString()));
                } else {
                    vanilla++;
                }
            }
        }
        buffer.deleteFramebuffer();
        mc.getFramebuffer().bindFramebuffer(true);
        this.check("creative tabs list items", tabs.size() > 500, tabs.size() + " stacks");
        this.lines.add("OTHERS " + vanilla + " other items drawn");
    }

    private static String key(ItemStack stack) {
        return stack.getItem().getRegistryName() + "@" + stack.getItemDamage() + (stack.hasTagCompound() ? stack.getTagCompound().toString() : "");
    }

    /** @return what is wrong with the stack's icon, or "" */
    private String icon(Minecraft mc, Framebuffer buffer, ItemStack stack) {
        this.pixels = new int[SIZE * SIZE];
        TextureAtlasSprite missingSprite = mc.getTextureMapBlocks().getMissingSprite();
        IBakedModel missing = mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel();
        IBakedModel model;
        try {
            model = mc.getRenderItem().getItemModelWithOverrides(stack, null, null);
        } catch (RuntimeException e) {
            return "model: " + e;
        }
        if (model == null || model == missing) {
            return "missing model";
        }
        if (!model.isBuiltInRenderer()) {
            int quads = 0;
            List<EnumFacing> sides = new ArrayList<EnumFacing>(java.util.Arrays.asList(EnumFacing.values()));
            sides.add(null);
            for (EnumFacing side : sides) {
                for (BakedQuad quad : model.getQuads(null, side, 0L)) {
                    quads++;
                    if (quad.getSprite() == missingSprite) {
                        return "missing texture";
                    }
                }
            }
            if (quads == 0) {
                return "empty model";
            }
        }
        int drawn;
        try {
            drawn = this.draw(mc, buffer, stack);
        } catch (Throwable t) {
            return "drawing: " + t;
        }
        return drawn < 0 ? "missing texture drawn" : drawn < 8 ? "draws nothing" + (model.isBuiltInRenderer() ? " (builtin, "
                + stack.getItem().getTileEntityItemStackRenderer().getClass().getSimpleName() + ")" : "") : "";
    }

    /** Draws the icon as the hotbar does. @return the pixels covered, or -1 when they are the missing texture's */
    private int draw(Minecraft mc, Framebuffer buffer, ItemStack stack) {
        buffer.setFramebufferColor(0F, 0F, 0F, 0F);
        buffer.framebufferClear();
        buffer.bindFramebuffer(true);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0D, 16D, 16D, 0D, 1000D, 3000D);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(0F, 0F, -2000F);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableDepth();
        GlStateManager.enableRescaleNormal();
        RenderHelper.enableGUIStandardItemLighting();
        try {
            mc.getRenderItem().renderItemIntoGUI(stack, 0, 0);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableRescaleNormal();
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.popMatrix();
        }
        IntBuffer pixels = BufferUtils.createIntBuffer(SIZE * SIZE);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        int covered = 0;
        int magenta = 0;
        for (int i = 0; i < SIZE * SIZE; i++) {
            int p = pixels.get(i);
            this.pixels[(SIZE - 1 - i / SIZE) * SIZE + i % SIZE] = p | (p == 0 ? 0 : 0xFF000000);
            if ((p >>> 24) == 0 && (p & 0xFFFFFF) == 0) {
                continue;
            }
            covered++;
            int r = p >> 16 & 255;
            int g = p >> 8 & 255;
            int b = p & 255;
            // The missing texture is 248,0,248 (the atlas's) or 255,0,255, darkened evenly by the light.
            if (g == 0 && r == b && r > 60) {
                magenta++;
            }
        }
        return covered > 0 && magenta * 4 > covered ? -1 : covered;
    }

    private static List<Block> blocks() {
        List<Block> out = new ArrayList<Block>();
        for (Block block : Block.REGISTRY) {
            if (block != Blocks.AIR && ours(block.getRegistryName(), block)) {
                out.add(block);
            }
        }
        return out;
    }

    /** Every state of every block of ours has a model with real textures; one drawn by its tile needs a renderer. */
    private void states(Minecraft mc) {
        IBakedModel missing = mc.getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getMissingModel();
        TextureAtlasSprite missingSprite = mc.getTextureMapBlocks().getMissingSprite();
        for (Block block : blocks()) {
            String wrong = "";
            int states = 0;
            Set<IBakedModel> seen = new HashSet<IBakedModel>();
            for (IBlockState state : block.getBlockState().getValidStates()) {
                if (++states > 4096) {
                    break;
                }
                EnumBlockRenderType type = state.getRenderType();
                if (type != EnumBlockRenderType.MODEL) {
                    continue;
                }
                IBakedModel model = mc.getBlockRendererDispatcher().getModelForState(state);
                if (model == missing) {
                    wrong = state + " has no model";
                    break;
                }
                if (seen.add(model) && model.getParticleTexture() == missingSprite) {
                    wrong = state + " has no texture";
                    break;
                }
            }
            this.check("block " + block.getRegistryName(), wrong.isEmpty(), wrong);
        }
    }

    // ---- in a world

    private void open(Minecraft mc) throws IOException {
        if (!this.reopen) {
            FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
        }
        mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.gameSettings.pauseOnLostFocus = false;
        mc.displayGuiScreen(null);
        WorldSettings settings = new WorldSettings(20261213L, GameType.CREATIVE, false, false, WorldType.FLAT);
        settings.enableCommands();
        // Forge's "missing blocks" question, answered as a player does (it holds the client thread until then).
        System.setProperty("fml.queryResult", "confirm");
        mc.launchIntegratedServer(WORLD, WORLD, this.reopen ? null : settings);
    }

    private EntityPlayerMP server() {
        return Minecraft.getMinecraft().getIntegratedServer().getPlayerList().getPlayers().get(0);
    }

    /** What a player carries into the world that is reopened: blocks Core has copies of, the reported ones first. */
    private static final String[] CARRY = {"cherry_leaves", "cherry_sapling", "cherry_log", "cherry_fence", "decorated_pot", "oxidized_copper_chest",
            "oxidized_copper_lantern", "waxed_copper_door", "deepslate", "cobbled_deepslate_wall", "mud_bricks", "mangrove_leaves", "pale_oak_leaves",
            "soul_lantern", "blackstone", "target", "moss_carpet", "sulfur", "tuff_bricks", "cornflower", "bush", "suspicious_gravel", "cactus_flower",
            "waxed_copper_grate", "polished_basalt", "red_poplar_leaves", "copper_chest", "cherry_planks", "bamboo_mosaic", "shroomlight"};

    private void carry(EntityPlayerMP player) {
        int slot = 0;
        for (String name : CARRY) {
            for (Item item : Item.REGISTRY) {
                if (item != Items.AIR && item.getRegistryName().getPath().equals(name) && ours(item.getRegistryName(), item)) {
                    player.inventory.setInventorySlotContents(slot++, new ItemStack(item));
                    this.serverLines.add("CARRY " + item.getRegistryName());
                    break;
                }
            }
        }
    }

    /** Server, in a reopened world: what stands where {@link #place} put something. */
    private void find() {
        List<IBlockState> states = new ArrayList<IBlockState>();
        List<BlockPos> at = new ArrayList<BlockPos>();
        WorldServer level = this.server().getServerWorld();
        for (int i = 0; i < 40 * 60; i++) {
            BlockPos pos = new BlockPos((i % 40 - 20) * 3, 8, (i / 40 - 10) * 3);
            IBlockState state = level.getBlockState(pos);
            if (state.getBlock() != Blocks.AIR) {
                states.add(state);
                at.add(pos);
                this.serverLines.add("FOUND " + state.getBlock().getRegistryName());
            }
        }
        this.spots = at;
        this.placed = states;
    }

    /** The player's own stacks, as the hotbar draws them. */
    private void inventory(Minecraft mc) {
        Framebuffer buffer = new Framebuffer(SIZE, SIZE, true);
        for (ItemStack stack : mc.player.inventory.mainInventory) {
            if (!stack.isEmpty()) {
                String result = this.icon(mc, buffer, stack);
                this.check("carried " + key(stack), result.isEmpty(), result);
                this.sheet.add(this.pixels);
                this.lines.add("CARRIED " + key(stack) + " | " + stack.getDisplayName());
            }
        }
        buffer.deleteFramebuffer();
        mc.getFramebuffer().bindFramebuffer(true);
    }

    /** Server: every block of ours in its default state, three apart, none told of its neighbors. */
    private void place() {
        List<IBlockState> states = new ArrayList<IBlockState>();
        List<BlockPos> at = new ArrayList<BlockPos>();
        EntityPlayerMP player = this.server();
        WorldServer level = player.getServerWorld();
        level.getGameRules().setOrCreateGameRule("randomTickSpeed", "0");
        level.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        player.capabilities.isFlying = true;
        player.sendPlayerAbilities();
        player.connection.setPlayerLocation(0.5D, 40D, 0.5D, 0F, 90F);
        int i = 0;
        for (Block block : blocks()) {
            BlockPos pos = new BlockPos((i % 40 - 20) * 3, 8, (i / 40 - 10) * 3);
            i++;
            IBlockState state = block.getDefaultState();
            try {
                level.setBlockState(pos.down(), Blocks.STONE.getDefaultState(), 2 | 16);
                level.setBlockState(pos, state, 2 | 16);
                states.add(level.getBlockState(pos));
                at.add(pos);
                if (level.getBlockState(pos).getBlock() != block) {
                    this.serverLines.add("PLACED " + block.getRegistryName() + " became " + level.getBlockState(pos));
                }
            } catch (Throwable t) {
                LOG.error("ICONCHECK placing " + block.getRegistryName(), t);
                this.serverFailures.add("place " + block.getRegistryName() + ": " + t);
            }
        }
        this.carry(player);
        this.spots = at;
        this.placed = states;
    }

    /** Client: what was placed is there, its tile has a renderer where nothing else draws it, and picking it names it. */
    private void look(Minecraft mc) {
        for (int i = 0; i < this.spots.size(); i++) {
            BlockPos pos = this.spots.get(i);
            IBlockState want = this.placed.get(i);
            if (want.getBlock() == Blocks.AIR) {
                continue;
            }
            IBlockState have = mc.world.getBlockState(pos);
            ResourceLocation id = want.getBlock().getRegistryName();
            if (have.getBlock() != want.getBlock()) {
                this.lines.add("CLIENT " + id + " is " + have);
                continue;
            }
            TileEntity tile = mc.world.getTileEntity(pos);
            EnumBlockRenderType type = have.getRenderType();
            boolean drawn = type == EnumBlockRenderType.MODEL || type == EnumBlockRenderType.LIQUID;
            if (drawn && type == EnumBlockRenderType.MODEL) {
                int quads = 0;
                IBlockState actual = have.getActualState(mc.world, pos);
                IBakedModel model = mc.getBlockRendererDispatcher().getModelForState(actual);
                IBlockState extended = have.getBlock().getExtendedState(actual, mc.world, pos);
                for (EnumFacing side : EnumFacing.values()) {
                    quads += model.getQuads(extended, side, 0L).size();
                }
                quads += model.getQuads(extended, null, 0L).size();
                drawn = quads > 0;
            }
            boolean renderer = tile != null && TileEntityRendererDispatcher.instance.getRenderer(tile) != null;
            if (!drawn && !renderer) {
                // Pseudo-water, moving parts and markers draw nothing by design: listed, and compared with the all-on run.
                this.lines.add("UNDRAWN " + id + " " + type + " tile=" + (tile == null ? "none" : tile.getClass().getName()));
            }
            this.check("tile of " + id, !have.getBlock().hasTileEntity(have) || tile != null, "none on the client");
            try {
                ItemStack picked = have.getBlock().getPickBlock(have, new net.minecraft.util.math.RayTraceResult(
                        new net.minecraft.util.math.Vec3d(pos), EnumFacing.UP, pos), mc.world, pos, mc.player);
                String name = picked.isEmpty() ? have.getBlock().getLocalizedName() : picked.getDisplayName();
                if (!picked.isEmpty() || Item.getItemFromBlock(have.getBlock()) != Items.AIR) {
                    this.check("placed name of " + id, !name.startsWith("tile.") && !name.startsWith("item.") && !name.contains(".name"), name);
                }
            } catch (Throwable t) {
                this.check("picking " + id, false, t.toString());
            }
        }
    }

    /** Server: an empty-handed use of each; what it opens or changes is listed. */
    private void use() {
        EntityPlayerMP player = this.server();
        for (int i = 0; i < this.spots.size(); i++) {
            BlockPos pos = this.spots.get(i);
            IBlockState before = player.world.getBlockState(pos);
            if (before.getBlock() == Blocks.AIR) {
                continue;
            }
            player.setPosition(pos.getX() + 0.5D, pos.getY() + 1D, pos.getZ() + 1.5D);
            try {
                boolean did = before.getBlock().onBlockActivated(player.world, pos, before, player, EnumHand.MAIN_HAND, EnumFacing.NORTH, 0.5F, 0.5F, 0F);
                String opened = player.openContainer == player.inventoryContainer ? "" : player.openContainer.getClass().getSimpleName();
                if (did || !opened.isEmpty()) {
                    this.serverLines.add("USED " + before.getBlock().getRegistryName() + " " + opened);
                }
                if (!opened.isEmpty()) {
                    player.closeScreen();
                }
            } catch (Throwable t) {
                LOG.error("ICONCHECK using " + before.getBlock().getRegistryName(), t);
                this.serverFailures.add("use " + before.getBlock().getRegistryName() + ": " + t);
            }
        }
        for (Entity e : new ArrayList<Entity>(player.world.loadedEntityList)) {
            if (!(e instanceof EntityPlayer)) {
                e.setDead();
            }
        }
        this.served = true;
    }
}
