package com.exiledradio.backportcore.selftest.trimshots;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.client.ArmorTrimsClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The catalog: every armor piece in the game, for a piece-by-piece look at Trims on Modded Armor. With
 * {@code catalog} on the first line of {@code config/backportcore/trimshots.txt} (later lines, if any, are namespaces
 * to keep; none keeps every mod but vanilla). Saves into {@code screenshots/trimcat/}:
 * <ul>
 * <li>{@code icons-N.png}: every icon at 4 times, plain then trimmed (gold), with its id;</li>
 * <li>{@code <set>-<view>.png} for each set (pieces grouped by name): on an armor stand, plain from the front, then in
 * two trims (silence in diamond: the most coverage; sentry in gold: a typical one) from the front, back and side;</li>
 * <li>{@code catalog.tsv}: id, slot, whether it draws its own model, its icon's fit.</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
final class ClientTrimCatalog {

    private static final EntityEquipmentSlot[] SLOTS = {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST,
            EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET};
    private static final String[][] TRIMS = {{"silence", "diamond"}, {"sentry", "gold"}};

    static boolean active() {
        try {
            File f = new File("config/backportcore/trimshots.txt");
            return f.isFile() && FileUtils.readLines(f, "UTF-8").get(0).trim().equals("catalog");
        } catch (Exception e) {
            return false;
        }
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientTrimCatalog());
    }

    private final File out;
    private final List<String> keep = new ArrayList<String>();
    /** Set name to its pieces, head to feet (null where the set has none). */
    private final Map<String, ItemStack[]> sets = new LinkedHashMap<String, ItemStack[]>();
    private final List<ItemStack> pieces = new ArrayList<ItemStack>();
    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;
    private double px;
    private double py;
    private double pz;
    private int standId = -1;

    private ClientTrimCatalog() {
        Minecraft mc = Minecraft.getMinecraft();
        this.out = new File(mc.gameDir, "screenshots/trimcat");
        try {
            List<String> lines = FileUtils.readLines(new File("config/backportcore/trimshots.txt"), "UTF-8");
            for (int i = 1; i < lines.size(); i++) {
                if (!lines.get(i).trim().isEmpty()) {
                    this.keep.add(lines.get(i).trim());
                }
            }
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("TRIM CATALOG list", e);
        }
    }

    /** The steps, at the main menu: every item is registered by then. */
    private void build(Minecraft mc) {
        this.collect();
        add(null, () -> {
            try {
                FileUtils.deleteDirectory(this.out);
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + ClientTrimShots.WORLD));
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("TRIM CATALOG clean", e);
            }
            this.out.mkdirs();
            mc.gameSettings.pauseOnLostFocus = false;
            size(mc, 1600, 900);
            return true;
        });
        // Icons: pages of plain and trimmed, at 4 times.
        int perPage = 5 * 7;
        for (int p = 0; p * perPage < this.pieces.size(); p++) {
            final int page = p;
            add(null, () -> {
                com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.ALL);
                mc.displayGuiScreen(new Icons(this.pieces.subList(page * perPage, Math.min(this.pieces.size(), (page + 1) * perPage))));
                this.shotName = "icons-" + page;
                return true;
            });
            add("*", () -> true);
        }
        add(null, () -> {
            mc.displayGuiScreen(null);
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            WorldSettings settings = new WorldSettings(20261129L, GameType.CREATIVE, false, false, WorldType.FLAT);
            settings.enableCommands();
            mc.launchIntegratedServer(ClientTrimShots.WORLD, ClientTrimShots.WORLD, settings);
            this.waited = 0;
            return true;
        });
        add(null, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 10);
        add(null, () -> {
            this.px = Math.floor(mc.player.posX) + 0.5D;
            this.py = mc.player.posY;
            this.pz = Math.floor(mc.player.posZ) + 0.5D;
            mc.gameSettings.hideGUI = true;
            mc.getIntegratedServer().addScheduledTask(this::world);
            this.writeTsv(mc);
            return true;
        });
        add(null, () -> ++this.waited > 30);
        for (int s = 0; s < this.sets.size(); s++) {
            final int n = s;
            add(null, () -> this.dress(mc, n, null, 180.0F));
            add("*", () -> true);
            for (int t = 0; t < TRIMS.length; t++) {
                final String[] trim = TRIMS[t];
                // "sneak": sneaking, from the side, where an animation mod (Mo' Bends) bends the knees and elbows.
                final float[] yaws = {180.0F, 0.0F, 90.0F, 60.0F};
                final String[] views = {"front", "back", "side", "sneak"};
                for (int v = 0; v < views.length; v++) {
                    final int view = v;
                    add(null, () -> this.dress(mc, n, trim, yaws[view]));
                    add("*" + trim[0] + "-" + views[view], () -> true);
                }
            }
        }
        add(null, () -> {
            com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.OFF);
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    private String shotName;
    /** The client entity id of the player the armor is shot on. */
    private static final int MODEL_ID = -48211;

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    /** Every armor piece of the kept namespaces, grouped into sets by name. */
    private void collect() {
        for (Item item : ForgeRegistries.ITEMS) {
            if (!(item instanceof ItemArmor) || item.getRegistryName() == null) {
                continue;
            }
            ResourceLocation id = item.getRegistryName();
            if ("minecraft".equals(id.getNamespace()) ? !this.keep.contains("minecraft")
                    : !this.keep.isEmpty() && !this.keep.contains(id.getNamespace())) {
                continue;
            }
            EntityEquipmentSlot slot = ((ItemArmor) item).armorType;
            if (slot.getSlotType() != EntityEquipmentSlot.Type.ARMOR) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            this.pieces.add(stack);
            String key = id.getNamespace() + "." + id.getPath().replaceAll("_?(helmet|chestplate|leggings|boots|helm|chest|legs|feet|hat|cap|crown|hood|mask|boot|shoes|pants|tunic|plate|body|head)$", "")
                    .replaceAll("^(helmet|chestplate|leggings|boots)_", "");
            ItemStack[] set = this.sets.get(key);
            if (set == null || set[slotIndex(slot)] != null) {
                if (set != null) {
                    key = key + "." + id.getPath();
                }
                set = new ItemStack[4];
                this.sets.put(key, set);
            }
            set[slotIndex(slot)] = stack;
        }
        BackportCore.LOGGER.info("TRIM CATALOG {} pieces in {} sets", this.pieces.size(), this.sets.size());
    }

    private static int slotIndex(EntityEquipmentSlot slot) {
        switch (slot) {
            case HEAD:
                return 0;
            case CHEST:
                return 1;
            case LEGS:
                return 2;
            default:
                return 3;
        }
    }

    private void writeTsv(Minecraft mc) {
        StringBuilder sb = new StringBuilder("id\tslot\town_model\tcover\toverlap\ticon_trim\tarmor\ttrimmable\tchecked\n");
        ModelBiped plain = new ModelBiped(1.0F);
        for (ItemStack s : this.pieces) {
            Item item = s.getItem();
            EntityEquipmentSlot slot = ((ItemArmor) item).armorType;
            boolean own;
            try {
                own = ForgeHooksClient.getArmorModel(mc.player, s, slot, plain) != plain;
            } catch (RuntimeException e) {
                own = false;
            }
            double[] fit = ArmorTrimsClient.iconFit(item);
            sb.append(item.getRegistryName()).append('\t').append(slot.getName()).append('\t').append(own).append('\t')
                    .append(fit == null ? "" : String.format("%.2f", fit[0])).append('\t')
                    .append(fit == null ? "" : String.format("%.2f", fit[1])).append('\t')
                    .append(ArmorTrimsClient.iconTakesTrim(item)).append('\t').append(((ItemArmor) item).damageReduceAmount)
                    .append('\t').append(ArmorTrims.isTrimmable(s))
                    .append('\t').append(com.exiledradio.backportcore.smithing.client.TrimIcons.checked(item.getRegistryName())).append('\n');
        }
        StringBuilder models = new StringBuilder();
        java.util.Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        for (ItemStack s : this.pieces) {
            EntityEquipmentSlot slot = ((ItemArmor) s.getItem()).armorType;
            ModelBiped m;
            try {
                m = ForgeHooksClient.getArmorModel(mc.player, s, slot, plain);
            } catch (RuntimeException e) {
                continue;
            }
            if (m == null || m == plain) {
                continue;
            }
            models.append(s.getItem().getRegistryName()).append(" -> ").append(m.getClass().getName())
                    .append('@').append(Integer.toHexString(System.identityHashCode(m)))
                    .append(" tex ").append(s.getItem().getArmorTexture(s, mc.player, slot, null)).append('\n');
            if (!seen.add(m)) {
                continue;
            }
            Map<net.minecraft.client.model.ModelRenderer, String> names = fieldNames(m);
            String[] tops = {"bipedHead", "bipedHeadwear", "bipedBody", "bipedRightArm", "bipedLeftArm", "bipedRightLeg", "bipedLeftLeg"};
            net.minecraft.client.model.ModelRenderer[] parts = {m.bipedHead, m.bipedHeadwear, m.bipedBody, m.bipedRightArm,
                    m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg};
            for (int i = 0; i < parts.length; i++) {
                tree(models, parts[i], tops[i], names, "  ");
            }
        }
        try {
            FileUtils.write(new File(this.out, "models.txt"), models.toString(), "UTF-8");
            FileUtils.write(new File(this.out, "catalog.tsv"), sb.toString(), "UTF-8");
            StringBuilder fb = new StringBuilder();
            for (ItemStack st : this.pieces) {
                boolean[] clip = ArmorTrimsClient.fallbackClip(st.getItem());
                if (clip == null) {
                    continue;
                }
                fb.append(st.getItem().getRegistryName()).append('\t');
                for (boolean k : clip) {
                    fb.append(k ? '1' : '0');
                }
                fb.append('\n');
            }
            FileUtils.write(new File(this.out, "fallback.tsv"), fb.toString(), "UTF-8");
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("TRIM CATALOG tsv", e);
        }
    }

    /** Every ModelRenderer field of the model's classes, by the renderer it holds. */
    private static Map<net.minecraft.client.model.ModelRenderer, String> fieldNames(Object m) {
        Map<net.minecraft.client.model.ModelRenderer, String> out = new java.util.IdentityHashMap<net.minecraft.client.model.ModelRenderer, String>();
        for (Class<?> c = m.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (net.minecraft.client.model.ModelRenderer.class.isAssignableFrom(f.getType())
                        && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(m);
                        if (v != null && !out.containsKey(v)) {
                            out.put((net.minecraft.client.model.ModelRenderer) v, c.getSimpleName() + "." + f.getName());
                        }
                    } catch (Exception e) {
                        // left unnamed
                    }
                }
            }
        }
        return out;
    }

    /** One renderer: its name, rotation point and angles, its boxes (corners, size), then its children. */
    private static void tree(StringBuilder sb, net.minecraft.client.model.ModelRenderer r, String path,
                             Map<net.minecraft.client.model.ModelRenderer, String> names, String indent) {
        if (r == null) {
            return;
        }
        sb.append(indent).append(path).append(names.containsKey(r) ? " = " + names.get(r) : "")
                .append(String.format(" rp(%.2f %.2f %.2f) rot(%.2f %.2f %.2f) show=%s", r.rotationPointX, r.rotationPointY,
                        r.rotationPointZ, r.rotateAngleX, r.rotateAngleY, r.rotateAngleZ, r.showModel)).append('\n');
        if (r.cubeList != null) {
            for (net.minecraft.client.model.ModelBox b : r.cubeList) {
                sb.append(indent).append("  box ").append(String.format("(%.2f %.2f %.2f)-(%.2f %.2f %.2f) %s", b.posX1, b.posY1,
                        b.posZ1, b.posX2, b.posY2, b.posZ2, b.boxName == null ? "" : b.boxName)).append('\n');
            }
        }
        if (r.childModels != null) {
            for (int i = 0; i < r.childModels.size(); i++) {
                tree(sb, r.childModels.get(i), path + "/" + i, names, indent + "  ");
            }
        }
    }

    /** On the server: noon and still, one stand in front of the player. */
    private void world() {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        WorldServer world = server.getWorld(0);
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules().setOrCreateGameRule("doWeatherCycle", "false");
        EntityPlayerMP player = server.getPlayerList().getPlayers().get(0);
        player.connection.setPlayerLocation(this.px, this.py, this.pz, 0.0F, 12.0F);
    }

    /** Puts set n on the stand, trimmed or plain, turned to {@code yaw}. */
    private boolean dress(Minecraft mc, int n, String[] trim, float yaw) {
        if (mc.currentScreen != null) {
            mc.displayGuiScreen(null);
        }
        mc.gameSettings.hideGUI = true;
        ItemStack[] set = new ArrayList<ItemStack[]>(this.sets.values()).get(n);
        com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting((trim != null) ? () -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.ALL : () -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.OFF);
        ArmorTrims.Pattern pattern = null;
        ArmorTrims.Material material = null;
        if (trim != null) {
            for (ArmorTrims.Pattern p : ArmorTrims.patterns()) {
                if (p.id.getPath().equals(trim[0])) {
                    pattern = p;
                }
            }
            for (ArmorTrims.Material m : ArmorTrims.materials()) {
                if (m.id.getPath().equals(trim[1])) {
                    material = m;
                }
            }
        }
        final ArmorTrims.Pattern fp = pattern;
        final ArmorTrims.Material fm = material;
        this.shotName = new ArrayList<String>(this.sets.keySet()).get(n) + (trim == null ? "-plain" : "-");
        // A player of the client's own (Steve's skin, arms down), as armor is seen in play; a new one for every shot,
        // so it faces the right way at once.
        net.minecraft.client.multiplayer.WorldClient world = mc.world;
        if (world.getEntityByID(MODEL_ID) != null) {
            world.removeEntityFromWorld(MODEL_ID);
        }
        net.minecraft.client.entity.EntityOtherPlayerMP model = new net.minecraft.client.entity.EntityOtherPlayerMP(world,
                new com.mojang.authlib.GameProfile(java.util.UUID.fromString("00000000-0000-0000-0000-000000000000"), "Steve"));
        model.setLocationAndAngles(this.px, this.py, this.pz + 2.4D, yaw, 0.0F);
        model.setPositionAndRotationDirect(this.px, this.py, this.pz + 2.4D, yaw, 0.0F, 0, false);
        model.prevRotationYaw = yaw;
        model.rotationYawHead = yaw;
        model.prevRotationYawHead = yaw;
        model.renderYawOffset = yaw;
        model.prevRenderYawOffset = yaw;
        // The "sneak" view (the only one at 60 degrees).
        model.setSneaking(yaw == 60.0F);
        for (int i = 0; i < 4; i++) {
            ItemStack s = set[i] == null ? ItemStack.EMPTY : set[i].copy();
            if (!s.isEmpty() && fp != null && fm != null) {
                s = ArmorTrims.apply(s, fp, fm);
            }
            model.setItemStackToSlot(SLOTS[i], s);
        }
        world.addEntityToWorld(MODEL_ID, model);
        return true;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.step < 0) {
            if (mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                this.build(mc);
                this.step = 0;
                this.ticks = 0;
                this.run();
            }
            return;
        }
        if (this.shot != null || ++this.ticks < 12) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("TRIM CATALOG DONE");
            mc.shutdown();
            return;
        }
        this.run();
    }

    private void run() {
        boolean done;
        try {
            done = this.steps.get(this.step).get();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("TRIM CATALOG step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        String name = this.names.get(this.step);
        if (name != null && this.shotName != null) {
            this.shot = name.equals("*") ? this.shotName : this.shotName + name.substring(1);
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.ticks < 8) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, "trimcat/" + this.shot.replace(':', '.') + ".png", mc.displayWidth,
                mc.displayHeight, mc.getFramebuffer());
        this.shot = null;
        this.ticks = 0;
    }

    private static void size(Minecraft mc, int w, int h) {
        try {
            org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(w, h));
            java.lang.reflect.Method resize = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                    Minecraft.class, "func_71370_a", void.class, int.class, int.class);
            resize.invoke(mc, w, h);
        } catch (Exception e) {
            BackportCore.LOGGER.error("TRIM CATALOG resize", e);
        }
    }

    /** A page of icons: each plain, then trimmed in gold, at 4 times, with its id. */
    private static final class Icons extends GuiScreen {

        private final List<ItemStack> items;

        Icons(List<ItemStack> items) {
            this.items = new ArrayList<ItemStack>(items);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, this.width, this.height, 0xFF8B8B8B);
            ArmorTrims.Pattern pattern = ArmorTrims.patterns().iterator().next();
            ArmorTrims.Material gold = null;
            for (ArmorTrims.Material m : ArmorTrims.materials()) {
                if (m.id.getPath().equals("gold")) {
                    gold = m;
                }
            }
            // A cell: two icons side by side and the id below. 5 columns by 7 rows on a 1600 x 900 window.
            int cols = 5;
            int cw = this.width / cols;
            int ch = this.height / 7;
            float icon = Math.min(ch - 10, cw / 2 - 4) / 16.0F;
            for (int i = 0; i < this.items.size(); i++) {
                int x = (i % cols) * cw;
                int y = (i / cols) * ch;
                ItemStack plain = this.items.get(i);
                ItemStack trimmed = gold == null ? plain : ArmorTrims.apply(plain, pattern, gold);
                for (int j = 0; j < 2; j++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(x + 2 + j * (16 * icon + 2), y + 1, 0);
                    GlStateManager.scale(icon, icon, 1);
                    RenderHelper.enableGUIStandardItemLighting();
                    this.itemRender.renderItemAndEffectIntoGUI(j == 0 ? plain : trimmed, 0, 0);
                    RenderHelper.disableStandardItemLighting();
                    GlStateManager.popMatrix();
                }
                String id = plain.getItem().getRegistryName().toString();
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + 2, y + 2 + 16 * icon, 0);
                GlStateManager.scale(0.5F, 0.5F, 1);
                this.fontRenderer.drawString(id, 0, 0, 0xFFFFFF);
                GlStateManager.popMatrix();
            }
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
