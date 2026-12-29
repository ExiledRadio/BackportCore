package com.exiledradio.backportcore.selftest.client;

import java.io.File;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

/**
 * Dev only, environment variable {@code BACKPORTCORE_MODERNPACKSHOTS=1} with {@code runClient -Pselftest=all} and the
 * test packs of {@code testrigs/modernpack} picked in {@code eclipse/options.txt}: Core 1.8.0's
 * {@code client.modernpacks}. Shoots the title screen ({@code modernpacks-title}: the pack's en_us.json), the pack list
 * ({@code modernpacks-list}: no red), and a row of blocks ({@code modernpacks-world}), then quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientModernPackShots {

    private static final String WORLD = "bc-modernpack-shots";
    private static final int Y = 4;

    /** The shots' file name prefix: the variable's value, or {@code modernpacks}. */
    private static String prefix() {
        String v = System.getenv("BACKPORTCORE_MODERNPACKSHOTS");
        return v == null || v.isEmpty() || v.equals("1") ? "modernpacks" : v;
    }

    public static boolean active() {
        return System.getenv("BACKPORTCORE_MODERNPACKSHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientModernPackShots());
    }

    private int stage = -1;
    private int ticks;
    private String shot;
    private int frames;

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Pre event) {
        if (this.stage >= 3 && this.stage < 5) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            step(mc);
        } catch (Exception e) {
            BackportCore.LOGGER.error("MODERN PACK SHOTS stage " + this.stage, e);
            mc.shutdown();
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.stage) {
            case -1:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().equals(
                        "com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding$Screen")) {
                    com.exiledradio.backportcore.presentation.option.OptionStore.put(
                            com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.STORE_KEY, "false");
                    mc.displayGuiScreen(new GuiMainMenu());
                    break;
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks == 20 && mc.displayWidth < 1600) {
                    org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(1600, 900));
                    java.lang.reflect.Method resize = ReflectionHelper.findMethod(Minecraft.class, "resize", "func_71370_a", int.class, int.class);
                    resize.invoke(mc, 1600, 900);
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 80) {
                    this.shot = prefix() + "-title";
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                mc.displayGuiScreen(new GuiScreenResourcePacks(new GuiMainMenu()));
                this.stage = 1;
                this.ticks = 0;
                break;
            case 1:
                if (this.ticks > 20) {
                    this.shot = prefix() + "-list";
                    this.stage = 2;
                    this.ticks = 0;
                }
                break;
            case 2:
                aboveDevForge(mc);
                mc.refreshResources();
                mc.displayGuiScreen(new GuiMainMenu());
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261205L, GameType.CREATIVE, false, false, WorldType.FLAT));
                this.stage = 3;
                this.ticks = 0;
                break;
            case 3:
                if (mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu) {
                    mc.displayGuiScreen(null); // lost focus while the world loaded
                }
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 40) {
                    build(mc);
                    mc.gameSettings.fovSetting = 70.0F;
                    mc.gameSettings.hideGUI = true;
                    this.stage = 4;
                    this.ticks = 0;
                }
                break;
            case 4:
                if (this.ticks > 80) {
                    this.shot = prefix() + "-world";
                    this.stage = 5;
                    this.ticks = 0;
                }
                break;
            case 5:
                // The horse family side on, close (Core's 1.14 model with the modern layer's or the pack's textures).
                if (this.ticks == 1) {
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                        p.connection.setPlayerLocation(5.5, Y + 0.4, 19.0, 180F, 8F);
                    });
                }
                if (this.ticks > 60) {
                    this.shot = prefix() + "-horses";
                    this.stage = 51;
                    this.ticks = 0;
                }
                break;
            case 51:
                // Chests (single, double, trapped, ender), a patterned banner and shield: 1.15 re-laid them out.
                if (this.ticks == 1) {
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                        p.connection.setPlayerLocation(33.5, Y + 1.9, 7.5, 180F, 12F);
                    });
                }
                if (this.ticks > 60) {
                    this.shot = prefix() + "-chests";
                    this.stage = 52;
                    this.ticks = 0;
                }
                break;
            case 52:
                // More mobs whose textures 1.12.2 reads differently: re-laid-out (pig, saddle, magma cube, cow) or
                // checked by model (spider, witch, iron golem, mooshroom).
                if (this.ticks == 1) {
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                        p.connection.setPlayerLocation(58.5, Y + 2.4, 10.5, 180F, 14F);
                    });
                }
                if (this.ticks > 60) {
                    this.shot = prefix() + "-mobs";
                    this.stage = 53;
                    this.ticks = 0;
                }
                break;
            case 53:
                // The HUD in survival: hearts, food, armor, the experience bar and the hotbar (gui/icons, gui/widgets).
                if (this.ticks == 1) {
                    mc.gameSettings.hideGUI = false;
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                        p.setGameType(GameType.SURVIVAL);
                        p.setHealth(15F);
                        p.getFoodStats().setFoodLevel(13);
                        p.addExperienceLevel(7);
                        p.connection.setPlayerLocation(58.5, Y + 2.4, 10.5, 180F, 14F);
                    });
                }
                if (this.ticks == 20) {
                    // Characters 1.13 moved out of ascii.png: client.modernpacks.ModernFonts rebuilds them from the pack.
                    mc.ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.text.TextComponentString(
                            "Font: AaBb 123 ÀÈéçßñü Ωα őř Жя"));
                }
                if (this.ticks > 40) {
                    this.shot = prefix() + "-hud";
                    this.stage = 54;
                    this.ticks = 0;
                }
                break;
            case 54:
                if (this.ticks == 1) {
                    net.minecraft.tileentity.TileEntityFurnace furnace = new net.minecraft.tileentity.TileEntityFurnace();
                    furnace.setInventorySlotContents(0, new ItemStack(Blocks.IRON_ORE));
                    furnace.setInventorySlotContents(1, new ItemStack(Items.COAL));
                    furnace.setField(0, 120); // burning: the flame
                    furnace.setField(1, 1600);
                    furnace.setField(2, 110); // the arrow two thirds along
                    furnace.setField(3, 200);
                    mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiFurnace(mc.player.inventory, furnace));
                }
                if (this.ticks > 20) {
                    this.shot = prefix() + "-furnace";
                    this.stage = 50;
                    this.ticks = 0;
                }
                break;
            case 50:
                mc.gameSettings.hideGUI = false;
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.player));
                this.stage = 6;
                this.ticks = 0;
                break;
            case 6:
                if (this.ticks > 20) {
                    this.shot = prefix() + "-inventory";
                    this.stage = 7;
                }
                break;
            case 7:
                BackportCore.LOGGER.info("MODERN PACK SHOTS DONE");
                mc.shutdown();
                this.stage = 8;
                break;
            default:
                break;
        }
    }

    /**
     * From the left: stone (block/stone, red), cobblestone (overlay ov_new, green), gravel (the pack's own 1.12.2 path,
     * white), dirt (overlay ov_old does not apply: vanilla), oak planks (the min_format pack, orange), Core's deepslate
     * (backportcore:blocks/modern/deepslate from vanilla's block/deepslate, blue), a chest (1.15 layout: vanilla), and
     * tall grass (block/short_grass) in front; a diamond (item/diamond, purple) in a frame above.
     */
    private static void chests(WorldServer w) {
        net.minecraft.util.EnumFacing south = net.minecraft.util.EnumFacing.SOUTH;
        w.setBlockState(new BlockPos(30, Y, 0), Blocks.CHEST.getDefaultState().withProperty(net.minecraft.block.BlockChest.FACING, south), 3);
        w.setBlockState(new BlockPos(32, Y, 0), Blocks.CHEST.getDefaultState().withProperty(net.minecraft.block.BlockChest.FACING, south), 3);
        w.setBlockState(new BlockPos(33, Y, 0), Blocks.CHEST.getDefaultState().withProperty(net.minecraft.block.BlockChest.FACING, south), 3);
        w.setBlockState(new BlockPos(35, Y, 0), Blocks.TRAPPED_CHEST.getDefaultState().withProperty(net.minecraft.block.BlockChest.FACING, south), 3);
        w.setBlockState(new BlockPos(37, Y, 0), Blocks.ENDER_CHEST.getDefaultState().withProperty(net.minecraft.block.BlockEnderChest.FACING, south), 3);
        net.minecraft.nbt.NBTTagList patterns = new net.minecraft.nbt.NBTTagList();
        String[][] ps = {{"bo", "11"}, {"cre", "0"}, {"bs", "14"}, {"mc", "4"}};
        for (String[] p : ps) {
            net.minecraft.nbt.NBTTagCompound t = new net.minecraft.nbt.NBTTagCompound();
            t.setString("Pattern", p[0]);
            t.setInteger("Color", Integer.parseInt(p[1]));
            patterns.appendTag(t);
        }
        ItemStack banner = net.minecraft.item.ItemBanner.makeBanner(net.minecraft.item.EnumDyeColor.WHITE, patterns);
        // A sign: 26.2 made signs block models on a 32x32 sheet.
        w.setBlockState(new BlockPos(31, Y, 0), Blocks.STANDING_SIGN.getDefaultState(), 3);
        net.minecraft.tileentity.TileEntity signTe = w.getTileEntity(new BlockPos(31, Y, 0));
        if (signTe instanceof net.minecraft.tileentity.TileEntitySign) {
            ((net.minecraft.tileentity.TileEntitySign) signTe).signText[1] = new net.minecraft.util.text.TextComponentString("Modern");
            ((net.minecraft.tileentity.TileEntitySign) signTe).signText[2] = new net.minecraft.util.text.TextComponentString("packs");
            // Characters 1.13 moved out of ascii.png (accented.png, nonlatin_european.png): client.modernpacks.ModernFonts.
            ((net.minecraft.tileentity.TileEntitySign) signTe).signText[3] = new net.minecraft.util.text.TextComponentString(
                    "Èéçß ΩőЖ");
        }
        BlockPos bp = new BlockPos(39, Y, 0);
        w.setBlockState(bp, Blocks.STANDING_BANNER.getDefaultState(), 3);
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(bp);
        if (te instanceof net.minecraft.tileentity.TileEntityBanner) {
            ((net.minecraft.tileentity.TileEntityBanner) te).setItemValues(banner, false);
            te.markDirty();
            w.notifyBlockUpdate(bp, w.getBlockState(bp), w.getBlockState(bp), 3);
        }
        ItemStack shield = new ItemStack(Items.SHIELD);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        net.minecraft.nbt.NBTTagCompound bet = new net.minecraft.nbt.NBTTagCompound();
        bet.setInteger("Base", 4); // shields store the base dye as 15 - color... any is fine
        bet.setTag("Patterns", patterns.copy());
        tag.setTag("BlockEntityTag", bet);
        shield.setTagCompound(tag);
        net.minecraft.entity.monster.EntityZombie z = new net.minecraft.entity.monster.EntityZombie(w);
        z.setNoAI(true);
        z.setLocationAndAngles(28.5, Y, 1.5, 0F, 0F);
        z.rotationYawHead = 0F;
        z.renderYawOffset = 0F;
        z.prevRenderYawOffset = 0F;
        z.setHeldItem(net.minecraft.util.EnumHand.OFF_HAND, shield);
        z.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, shield.copy());
        z.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); // no burning
        w.spawnEntity(z);
    }

    private void build(Minecraft mc) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            w.setWorldTime(6000L);
            Block deepslate = ForgeRegistries.BLOCKS.getValue(new net.minecraft.util.ResourceLocation(BackportCore.MOD_ID, "deepslate"));
            IBlockState[] row = {Blocks.STONE.getDefaultState(), Blocks.COBBLESTONE.getDefaultState(), Blocks.GRAVEL.getDefaultState(),
                    Blocks.DIRT.getDefaultState(), Blocks.PLANKS.getDefaultState(),
                    deepslate != null && deepslate != Blocks.AIR ? deepslate.getDefaultState() : Blocks.BEDROCK.getDefaultState(),
                    Blocks.CHEST.getDefaultState()};
            for (int i = 0; i < row.length; i++) {
                w.setBlockState(new BlockPos(i * 2, Y, 0), row[i], 2);
                w.setBlockState(new BlockPos(i * 2, Y + 1, -1), Blocks.QUARTZ_BLOCK.getDefaultState(), 2);
                w.setBlockState(new BlockPos(i * 2 + 1, Y + 1, -1), Blocks.QUARTZ_BLOCK.getDefaultState(), 2);
            }
            w.setBlockState(new BlockPos(3, Y, 2), Blocks.TALLGRASS.getStateFromMeta(1), 2);
            w.setBlockState(new BlockPos(9, Y, 2), Blocks.TALLGRASS.getStateFromMeta(1), 2);
            // Water and a filled cauldron: a modern pack's gray water, tinted (client.modernpacks.ModernWater).
            w.setBlockState(new BlockPos(5, Y - 1, 2), Blocks.WATER.getDefaultState(), 2);
            w.setBlockState(new BlockPos(6, Y - 1, 2), Blocks.WATER.getDefaultState(), 2);
            w.setBlockState(new BlockPos(11, Y, 2), Blocks.CAULDRON.getStateFromMeta(3), 2);
            IBlockState[] more = {Blocks.GRASS.getDefaultState(), Blocks.LOG.getDefaultState(), Blocks.LEAVES.getDefaultState(),
                    Blocks.BOOKSHELF.getDefaultState(), Blocks.CRAFTING_TABLE.getDefaultState(), Blocks.FURNACE.getDefaultState(),
                    Blocks.GLASS.getDefaultState(), Blocks.STONEBRICK.getDefaultState(), Blocks.IRON_ORE.getDefaultState(),
                    Blocks.DIAMOND_ORE.getDefaultState(), Blocks.SANDSTONE.getDefaultState(), Blocks.BRICK_BLOCK.getDefaultState(),
                    Blocks.WOOL.getStateFromMeta(14), Blocks.HARDENED_CLAY.getDefaultState()};
            for (int i = 0; i < more.length; i++) {
                w.setBlockState(new BlockPos(i - 1, Y + 2, -1), more[i], 2);
            }
            chests(w);
            String[] horses = {"horse", "horse", "donkey", "mule", "skeleton_horse", "zombie_horse"};
            int[] variants = {0 | 1 << 8, 3 | 4 << 8, 0, 0, 0, 0};
            for (int i = 0; i < horses.length; i++) {
                net.minecraft.entity.Entity e = net.minecraft.entity.EntityList.createEntityByIDFromName(
                        new net.minecraft.util.ResourceLocation(horses[i]), w);
                if (e instanceof net.minecraft.entity.EntityLiving) {
                    ((net.minecraft.entity.EntityLiving) e).setNoAI(true);
                    if (e instanceof net.minecraft.entity.passive.EntityHorse) {
                        ((net.minecraft.entity.passive.EntityHorse) e).setHorseVariant(variants[i]);
                    }
                    e.setLocationAndAngles(i * 3.0 - 2.0, Y, 11.5, 90F, 0F);
                    ((net.minecraft.entity.EntityLiving) e).rotationYawHead = 90F;
                    ((net.minecraft.entity.EntityLiving) e).renderYawOffset = 90F;
                    ((net.minecraft.entity.EntityLiving) e).prevRenderYawOffset = 90F;
                    w.spawnEntity(e);
                }
            }
            String[] mobs2 = {"cow", "mooshroom", "rabbit", "bat", "zombie_pigman", "vex", "pig", "polar_bear"};
            for (int i = 0; i < mobs2.length; i++) {
                net.minecraft.entity.Entity e = net.minecraft.entity.EntityList.createEntityByIDFromName(
                        new net.minecraft.util.ResourceLocation(mobs2[i]), w);
                if (e instanceof net.minecraft.entity.EntityLiving) {
                    ((net.minecraft.entity.EntityLiving) e).setNoAI(true);
                    if (e instanceof net.minecraft.entity.passive.EntityPig) {
                        ((net.minecraft.entity.passive.EntityPig) e).setSaddled(true);
                    }
                    if (e instanceof net.minecraft.entity.monster.EntitySlime) {
                        net.minecraft.nbt.NBTTagCompound t = new net.minecraft.nbt.NBTTagCompound();
                        e.writeToNBT(t);
                        t.setInteger("Size", 1);
                        e.readFromNBT(t);
                    }
                    boolean flies = e instanceof net.minecraft.entity.passive.EntityBat || e instanceof net.minecraft.entity.monster.EntityVex;
                    e.setNoGravity(flies);
                    e.setLocationAndAngles(50.0 + i * 2.4, Y + (flies ? 1.0 : 0.0), 1.5, 20F, 0F);
                    w.getChunk(((int) e.posX) >> 4, 0); // out of the spawn chunks: load it, or spawnEntity drops it
                    ((net.minecraft.entity.EntityLiving) e).rotationYawHead = 20F;
                    ((net.minecraft.entity.EntityLiving) e).renderYawOffset = 20F;
                    ((net.minecraft.entity.EntityLiving) e).prevRenderYawOffset = 20F;
                    w.spawnEntity(e);
                }
            }
            String[] mobs = {"cow", "pig", "zombie", "creeper", "skeleton", "sheep"};
            for (int i = 0; i < mobs.length; i++) {
                net.minecraft.entity.Entity e = net.minecraft.entity.EntityList.createEntityByIDFromName(
                        new net.minecraft.util.ResourceLocation(mobs[i]), w);
                if (e instanceof net.minecraft.entity.EntityLiving) {
                    ((net.minecraft.entity.EntityLiving) e).setNoAI(true);
                    e.setLocationAndAngles(i * 2.2 + 0.5, Y, 3.5, 180F, 0F);
                    ((net.minecraft.entity.EntityLiving) e).rotationYawHead = 180F;
                    ((net.minecraft.entity.EntityLiving) e).renderYawOffset = 180F;
                    w.spawnEntity(e);
                }
            }
            for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
                net.minecraft.item.Item[] hot = {Items.DIAMOND_SWORD, Items.IRON_PICKAXE, Items.BOW, Items.APPLE, Items.BREAD,
                        Items.ENDER_PEARL, Items.REDSTONE, Items.GOLDEN_APPLE, Items.COMPASS};
                for (int i = 0; i < hot.length; i++) {
                    p.inventory.setInventorySlotContents(i, new ItemStack(hot[i]));
                }
                p.inventory.armorInventory.set(3, new ItemStack(Items.IRON_HELMET));
                p.inventory.armorInventory.set(2, new ItemStack(Items.DIAMOND_CHESTPLATE));
            }
            EntityItemFrame frame = new EntityItemFrame(w, new BlockPos(6, Y + 1, 0), EnumFacing.SOUTH);
            frame.setDisplayedItem(new ItemStack(Items.DIAMOND));
            w.spawnEntity(frame);
            BackportCore.LOGGER.info("MODERN PACK SHOTS: Core deepslate block {}", deepslate == null ? "missing" : deepslate.getRegistryName());
        });
        double eyeX = 6.5, eyeY = Y + 3.2, eyeZ = 9.5;
        double dx = 6.5 - eyeX, dy = (Y + 0.8) - eyeY, dz = 0.5 - eyeZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        server.addScheduledTask(() -> {
            EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
            p.capabilities.isFlying = true;
            p.sendPlayerAbilities();
            p.connection.setPlayerLocation(eyeX, eyeY - p.getEyeHeight(), eyeZ, yaw, pitch);
        });
    }

    /** Dev only: Forge's merged jar holds every vanilla asset above Core's packs (as ClientNetherrackShots). */
    @SuppressWarnings("unchecked")
    private static void aboveDevForge(Minecraft mc) throws Exception {
        java.util.List<net.minecraft.client.resources.IResourcePack> packs = (java.util.List<net.minecraft.client.resources.IResourcePack>)
                ReflectionHelper.findField(Minecraft.class, "defaultResourcePacks", "field_110449_ao").get(mc);
        net.minecraft.client.resources.IResourcePack modern = null;
        net.minecraft.client.resources.IResourcePack forge = null;
        for (net.minecraft.client.resources.IResourcePack p : packs) {
            if ((BackportCore.MOD_ID + ":modern").equals(p.getPackName())) {
                modern = p;
            } else if (p.getPackName().endsWith(":Minecraft Forge")) {
                forge = p;
            }
        }
        if (modern != null && forge != null) {
            packs.remove(modern);
            packs.add(packs.indexOf(forge) + 1, modern);
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.frames < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("MODERN PACK SHOT {} saved", this.shot);
        this.shot = null;
        this.frames = 0;
    }
}
