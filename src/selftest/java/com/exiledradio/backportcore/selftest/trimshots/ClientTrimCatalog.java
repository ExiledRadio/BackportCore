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
            mc.gameSettings.guiScale = 1;
            return true;
        });
        // Icons: pages of plain and trimmed, at 4 times.
        int perPage = Icons.PER_PAGE;
        for (int p = 0; p * perPage < this.pieces.size(); p++) {
            final int page = p;
            add(null, () -> {
                ArmorTrims.moddedArmorSetting(() -> ArmorTrims.ModdedArmor.CHECKED);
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
        add(null, () -> {
            mc.gameSettings.fovSetting = 30.0F;
            return true;
        });
        // Every pattern (and plain) on every set, PER_SHOT side by side: front, back, and sneaking from the side
        // (where an animation mod, Mo' Bends, bends the knees and elbows). Then every material on every set.
        List<ArmorTrims.Pattern> pats = new ArrayList<ArmorTrims.Pattern>(ArmorTrims.patterns());
        List<ArmorTrims.Material> mats = new ArrayList<ArmorTrims.Material>(ArmorTrims.materials());
        List<String> setKeys = new ArrayList<String>(this.sets.keySet());
        final float[] yaws = {180.0F, 0.0F, 60.0F};
        final String[] views = {"front", "back", "sneak"};
        for (int s = 0; s < this.sets.size(); s++) {
            final int n = s;
            String key = setKeys.get(s);
            ArmorTrims.Material one = material(mats, key.contains("gold") ? "diamond" : "gold");
            List<Object[]> looks = new ArrayList<Object[]>();
            looks.add(new Object[] {null, null});
            for (ArmorTrims.Pattern p : pats) {
                looks.add(new Object[] {p, one});
            }
            List<Object[]> colors = new ArrayList<Object[]>();
            ArmorTrims.Pattern wide = pattern(pats, "silence");
            for (ArmorTrims.Material m : mats) {
                colors.add(new Object[] {wide, m});
            }
            boolean unchecked = false;
            for (ItemStack piece : this.sets.get(key)) {
                if (piece != null && !com.exiledradio.backportcore.smithing.client.TrimIcons.checked(piece.getItem().getRegistryName())) {
                    unchecked = true;
                }
            }
            ArmorTrims.ModdedArmor[] modes = unchecked
                    ? new ArmorTrims.ModdedArmor[] {ArmorTrims.ModdedArmor.CHECKED, ArmorTrims.ModdedArmor.ALL}
                    : new ArmorTrims.ModdedArmor[] {ArmorTrims.ModdedArmor.CHECKED};
            for (ArmorTrims.ModdedArmor mode : modes) {
                for (int v = 0; v < views.length; v++) {
                    for (int g = 0; g * PER_SHOT < looks.size(); g++) {
                        final List<Object[]> group = looks.subList(g * PER_SHOT, Math.min(looks.size(), (g + 1) * PER_SHOT));
                        final float yaw = yaws[v];
                        final String name = key + "~" + mode.name().toLowerCase() + "~" + views[v] + "~" + g;
                        add(null, () -> this.dress(mc, n, group, mode, yaw, name));
                        add("*", () -> true);
                    }
                }
                for (int g = 0; g * PER_SHOT < colors.size(); g++) {
                    final List<Object[]> group = colors.subList(g * PER_SHOT, Math.min(colors.size(), (g + 1) * PER_SHOT));
                    final String name = key + "~" + mode.name().toLowerCase() + "~materials~" + g;
                    add(null, () -> this.dress(mc, n, group, mode, 180.0F, name));
                    add("*", () -> true);
                }
            }
        }
        add(null, () -> {
            try {
                FileUtils.write(new File(this.out, "shots.tsv"), this.shotLog.toString(), "UTF-8");
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("TRIM CATALOG shots", e);
            }
            return true;
        });
        add(null, () -> {
            com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.OFF);
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    private String shotName;
    /** Models side by side in one shot. */
    private static final int PER_SHOT = 4;
    /** Each shot: its file, the mode, then each model's look, left to right. */
    private final StringBuilder shotLog = new StringBuilder();

    private static ArmorTrims.Material material(List<ArmorTrims.Material> mats, String path) {
        for (ArmorTrims.Material m : mats) {
            if (m.id.getPath().equals(path)) {
                return m;
            }
        }
        return mats.get(0);
    }

    private static ArmorTrims.Pattern pattern(List<ArmorTrims.Pattern> pats, String path) {
        for (ArmorTrims.Pattern p : pats) {
            if (p.id.getPath().equals(path)) {
                return p;
            }
        }
        return pats.get(0);
    }
    /** The client entity id of the player the armor is shot on. */
    private static final int MODEL_ID = -48211;

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    /** Whether a line names this item, or the start of its id ({@code iceandfire:armor_red}). */
    private boolean kept(ResourceLocation id) {
        for (String k : this.keep) {
            if (k.indexOf(':') > 0 && id.toString().startsWith(k)) {
                return true;
            }
        }
        return false;
    }

    /** Every armor piece of the kept namespaces, grouped into sets by name. */
    private void collect() {
        for (Item item : ForgeRegistries.ITEMS) {
            if (!(item instanceof ItemArmor) || item.getRegistryName() == null) {
                continue;
            }
            ResourceLocation id = item.getRegistryName();
            boolean all = this.keep.contains("all");
            if (!all && ("minecraft".equals(id.getNamespace()) ? !this.keep.contains("minecraft")
                    : !this.keep.isEmpty() && !this.keep.contains(id.getNamespace())) && !kept(id)) {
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
        player.connection.setPlayerLocation(this.px, this.py, this.pz, 0.0F,
                (float) Math.toDegrees(Math.atan((1.62D - 0.95D) / DISTANCE)));
    }

    /**
     * Set n on a row of players, one look ({pattern, material}, or nulls for plain) each, left to right as seen, all
     * turned to {@code yaw} (60: sneaking, seen from the side), with Trims on Modded Armor in {@code mode}.
     */
    private boolean dress(Minecraft mc, int n, List<Object[]> looks, ArmorTrims.ModdedArmor mode, float yaw, String name) {
        if (mc.currentScreen != null) {
            mc.displayGuiScreen(null);
        }
        mc.gameSettings.hideGUI = true;
        ItemStack[] set = new ArrayList<ItemStack[]>(this.sets.values()).get(n);
        ArmorTrims.moddedArmorSetting(() -> mode);
        this.shotName = name;
        StringBuilder log = new StringBuilder(name.replace(':', '.')).append('\t').append(mode.name());
        net.minecraft.client.multiplayer.WorldClient world = mc.world;
        for (int j = 0; j < 8; j++) {
            if (world.getEntityByID(MODEL_ID - j) != null) {
                world.removeEntityFromWorld(MODEL_ID - j);
            }
        }
        double spacing = 1.15D;
        for (int j = 0; j < looks.size(); j++) {
            ArmorTrims.Pattern fp = (ArmorTrims.Pattern) looks.get(j)[0];
            ArmorTrims.Material fm = (ArmorTrims.Material) looks.get(j)[1];
            log.append('\t').append(fp == null ? "plain" : fp.id.getPath() + " / " + fm.id.getPath());
            // Seen looking south: screen left is +x.
            double x = this.px + (j - (PER_SHOT - 1) / 2.0D) * -spacing;
            double z = this.pz + DISTANCE;
            net.minecraft.client.entity.EntityOtherPlayerMP model = new net.minecraft.client.entity.EntityOtherPlayerMP(world,
                    new com.mojang.authlib.GameProfile(java.util.UUID.fromString("00000000-0000-0000-0000-000000000000"), "Steve"));
            model.setLocationAndAngles(x, this.py, z, yaw, 0.0F);
            model.setPositionAndRotationDirect(x, this.py, z, yaw, 0.0F, 0, false);
            model.prevRotationYaw = yaw;
            model.rotationYawHead = yaw;
            model.prevRotationYawHead = yaw;
            model.renderYawOffset = yaw;
            model.prevRenderYawOffset = yaw;
            model.setSneaking(yaw == 60.0F);
            for (int i = 0; i < 4; i++) {
                ItemStack s = set[i] == null ? ItemStack.EMPTY : set[i].copy();
                if (!s.isEmpty() && fp != null && fm != null) {
                    s = ArmorTrims.apply(s, fp, fm);
                }
                model.setItemStackToSlot(SLOTS[i], s);
            }
            world.addEntityToWorld(MODEL_ID - j, model);
        }
        this.shotLog.append(log).append('\n');
        return true;
    }

    /** How far in front of the camera the row of players stands. */
    private static final double DISTANCE = 5.0D;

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

    /** A page of icons: each plain, then in every material, at 3 times, with its id. */
    private static final class Icons extends GuiScreen {

        static final int PER_PAGE = 2 * 16;

        private final List<ItemStack> items;

        Icons(List<ItemStack> items) {
            this.items = new ArrayList<ItemStack>(items);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, this.width, this.height, 0xFF8B8B8B);
            ArmorTrims.Pattern pattern = ArmorTrims.patterns().iterator().next();
            List<ArmorTrims.Material> mats = new ArrayList<ArmorTrims.Material>(ArmorTrims.materials());
            int cw = this.width / 2;
            int ch = this.height / 16;
            float icon = 2.5F;
            for (int i = 0; i < this.items.size(); i++) {
                int x = (i / 16) * cw;
                int y = (i % 16) * ch;
                ItemStack plain = this.items.get(i);
                for (int j = 0; j <= mats.size(); j++) {
                    ItemStack s = j == 0 ? plain : ArmorTrims.apply(plain, pattern, mats.get(j - 1));
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(x + 2 + j * (16 * icon + 1), y + 1, 0);
                    GlStateManager.scale(icon, icon, 1);
                    RenderHelper.enableGUIStandardItemLighting();
                    this.itemRender.renderItemAndEffectIntoGUI(s, 0, 0);
                    RenderHelper.disableStandardItemLighting();
                    GlStateManager.popMatrix();
                }
                String id = plain.getItem().getRegistryName().toString();
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + 4 + (mats.size() + 1) * (16 * icon + 1), y + ch / 2 - 3, 0);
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
