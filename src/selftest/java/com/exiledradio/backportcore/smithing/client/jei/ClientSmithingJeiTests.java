package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.smithing.ArmorTrims;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.recipe.IRecipeWrapper;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dev only, environment variable {@code BACKPORTCORE_SMITHINGJEI=1} with {@code runClient -Pselftest=all} and
 * {@code -PwithMods=} Trails &amp; Tales Backport's dev jar, JEI's (or HEI's) and, for modded armor, Fish's Undead
 * Rising's and Defiled Lands' MCP-named jars. Checks the Smithing category ({@link SmithingJei}): it is registered,
 * has one trim page per pattern, lists other mods' armor but not what {@code armor_trim_icons.json} marks
 * untrimmable, and its look-ups (template, armor, material, trimmed result) find the right pages and steps. Then
 * opens the pages and Trails &amp; Tales' table and saves {@code screenshots/smithing-*.png}. Logs
 * {@code SMITHING JEI PASS|FAIL} lines and {@code SMITHING JEI DONE <passed>/<total>}, then quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientSmithingJeiTests {

    private static final String WORLD = "bc-smithing-jei";

    static IJeiRuntime runtime;

    /** Hands the test JEI's runtime. Found by JEI's annotation scan in a self-test build. */
    @JEIPlugin
    public static final class Probe implements IModPlugin {
        @Override
        public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
            runtime = jeiRuntime;
        }
    }

    public static boolean active() {
        return System.getenv("BACKPORTCORE_SMITHINGJEI") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientSmithingJeiTests());
    }

    private int stage = -1;
    private int ticks;
    private int passed;
    private int total;
    private String shot;
    private int frames;
    private final List<Runnable> pages = new ArrayList<Runnable>();
    private final List<String> pageNames = new ArrayList<String>();
    private int page;

    private void check(String name, boolean ok, Object detail) {
        this.total++;
        if (ok) {
            this.passed++;
        }
        BackportCore.LOGGER.info("SMITHING JEI {} {}: {}", ok ? "PASS" : "FAIL", name, detail);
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
        } catch (Throwable e) {
            BackportCore.LOGGER.error("SMITHING JEI stage " + this.stage, e);
            check("no exception", false, e);
            done(mc);
        }
    }

    private void done(Minecraft mc) {
        BackportCore.LOGGER.info("SMITHING JEI DONE {}/{}", this.passed, this.total);
        this.stage = 99;
        mc.shutdown();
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
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60 && (mc.displayWidth != 1280 || mc.displayHeight != 720)) {
                    size(mc, 1280, 720);
                    this.ticks = 0;
                } else if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    WorldSettings settings = new WorldSettings(20261201L, GameType.CREATIVE, false, false, WorldType.FLAT);
                    mc.launchIntegratedServer(WORLD, WORLD, settings);
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 60) {
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        WorldServer w = server.getWorld(0);
                        w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                        w.setWorldTime(6000L);
                    });
                    mc.gameSettings.guiScale = 3;
                    checks();
                    pages();
                    this.stage = 1;
                    this.page = 0;
                    this.ticks = 0;
                }
                break;
            case 1:
                if (this.page >= this.pages.size()) {
                    mc.displayGuiScreen(null);
                    smithingScreen(mc);
                    this.stage = 3;
                    this.ticks = 0;
                    break;
                }
                this.pages.get(this.page).run();
                this.stage = 2;
                this.ticks = 0;
                break;
            case 2:
                if (this.ticks == 30) {
                    this.shot = "smithing-jei-" + this.pageNames.get(this.page) + "-a";
                    this.frames = 0;
                } else if (this.ticks == 75) {
                    // Two seconds later: the page has stepped on, the stand turned.
                    this.shot = "smithing-jei-" + this.pageNames.get(this.page) + "-b";
                    this.frames = 0;
                    pageRendered(this.pageNames.get(this.page));
                    this.page++;
                    this.stage = 1;
                }
                break;
            case 3:
                if (this.ticks == 40) {
                    String screen = mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName();
                    check("Trails & Tales' smithing screen opens with the shared preview", screen.endsWith("GuiSmithing"), screen);
                    this.shot = "smithing-table-preview";
                    this.frames = 0;
                } else if (this.ticks > 60) {
                    done(mc);
                }
                break;
            default:
                break;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Checks
    // ---------------------------------------------------------------------------------------------

    private static ItemStack item(String id) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static ArmorTrims.Pattern pattern(String path) {
        for (ArmorTrims.Pattern p : ArmorTrims.patterns()) {
            if (p.id.getPath().equals(path)) {
                return p;
            }
        }
        return null;
    }

    private static ArmorTrims.Material material(String path) {
        for (ArmorTrims.Material m : ArmorTrims.materials()) {
            if (m.id.getPath().equals(path)) {
                return m;
            }
        }
        return null;
    }

    private static boolean contains(List<ItemStack> list, String id) {
        for (ItemStack s : list) {
            if (s.getItem().getRegistryName() != null && s.getItem().getRegistryName().toString().equals(id)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void checks() {
        check("JEI runtime", runtime != null, runtime);
        if (runtime == null) {
            return;
        }
        IRecipeRegistry registry = runtime.getRecipeRegistry();
        IRecipeCategory category = registry.getRecipeCategory(SmithingJei.UID);
        check("category registered", category != null, category == null ? null : category.getTitle());
        if (category == null) {
            return;
        }
        check("title translated", "Smithing".equals(category.getTitle()), category.getTitle());
        List<IRecipeWrapper> all = registry.getRecipeWrappers(category);
        int trims = 0;
        int upgrades = 0;
        for (IRecipeWrapper w : all) {
            trims += w instanceof TrimRecipe ? 1 : 0;
            upgrades += w instanceof UpgradeRecipe ? 1 : 0;
        }
        int patterns = 0;
        for (ArmorTrims.Pattern p : ArmorTrims.patterns()) {
            patterns += p.template() != null ? 1 : 0;
        }
        check("one trim page per pattern", trims == patterns && patterns >= 16, trims + " pages, " + patterns + " patterns");
        int upgradable = com.exiledradio.backportcore.smithing.SmithingUpgrades.isActive() ? 1 : 0;
        check("netherite upgrade pages (when a netherite mod is in the game)", upgradable == 0 || upgrades > 0, upgrades);
        check("catalyst: the smithing table", !registry.getRecipeCatalysts(category).isEmpty(), registry.getRecipeCatalysts(category));

        List<ItemStack> armor = SmithingJei.trimmableArmor();
        check("vanilla armor listed", contains(armor, "minecraft:iron_chestplate") && contains(armor, "minecraft:leather_boots")
                && contains(armor, "minecraft:turtle_helmet") == (item("minecraft:turtle_helmet").getItem() != Items.AIR), armor.size());
        if (Loader.isModLoaded("mod_lavacow")) {
            check("modded armor listed (Undead Rising)", contains(armor, "mod_lavacow:felarmor_helmet")
                    && contains(armor, "mod_lavacow:swinearmor_chestplate"), "fel helmet, swine chestplate");
            check("Undead Rising swine mask left out (armor_trim_icons.json)", !item("mod_lavacow:swinemask").isEmpty()
                    && !contains(armor, "mod_lavacow:swinemask"), "swinemask");
            check("Undead Rising Skeleton King crown left out (armor_trim_icons.json)", !item("mod_lavacow:skeletonking_crown").isEmpty()
                    && !contains(armor, "mod_lavacow:skeletonking_crown"), "skeletonking_crown");
        }
        if (Loader.isModLoaded("defiledlands")) {
            int defiled = 0;
            for (ItemStack s : armor) {
                defiled += "defiledlands".equals(s.getItem().getRegistryName().getNamespace()) ? 1 : 0;
            }
            check("modded armor listed (Defiled Lands)", defiled >= 8, defiled);
        }

        ArmorTrims.Pattern sentry = pattern("sentry");
        ArmorTrims.Material gold = material("gold");
        check("sentry and gold registered", sentry != null && gold != null, sentry + " " + gold);
        if (sentry == null || gold == null) {
            return;
        }
        ItemStack template = new ItemStack(sentry.template());
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        ItemStack ingot = new ItemStack(Items.GOLD_INGOT);
        ItemStack trimmed = ArmorTrims.apply(chest, sentry, gold);

        lookup(registry, category, "template look-up: its page", registry.createFocus(IFocus.Mode.INPUT, template), 1);
        lookup(registry, category, "armor look-up: every pattern", registry.createFocus(IFocus.Mode.INPUT, chest), patterns);
        lookup(registry, category, "material look-up: every pattern", registry.createFocus(IFocus.Mode.INPUT, ingot), patterns);
        lookup(registry, category, "trimmed result look-up: every pattern on that piece",
                registry.createFocus(IFocus.Mode.OUTPUT, trimmed), patterns);
        if (Loader.isModLoaded("mod_lavacow")) {
            lookup(registry, category, "modded armor look-up", registry.createFocus(IFocus.Mode.INPUT, item("mod_lavacow:felarmor_helmet")), patterns);
            List<String> cats = new ArrayList<String>();
            for (Object c : registry.getRecipeCategories(registry.createFocus(IFocus.Mode.INPUT, item("mod_lavacow:swinemask")))) {
                cats.add(((IRecipeCategory) c).getUid());
            }
            check("untrimmable swine mask has no smithing page", !cats.contains(SmithingJei.UID), cats);
        }

        // The steps behind one page: every piece in every material; narrowed by each look-up.
        TrimRecipe page = null;
        for (IRecipeWrapper w : all) {
            if (w instanceof TrimRecipe && ((TrimRecipe) w).pattern == sentry) {
                page = (TrimRecipe) w;
            }
        }
        int materials = 0;
        for (ArmorTrims.Material m : ArmorTrims.materials()) {
            materials += m.examples().isEmpty() ? 0 : 1;
        }
        CyclingPage.Combos c = page.combos(null);
        check("page steps: every piece in every material", c.size() == armor.size() * materials, c.size() + " = " + armor.size() + " x " + materials);
        boolean everyPair = true;
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (int i = 0; i < c.size(); i++) {
            CyclingPage.Combo k = c.get(i);
            ArmorTrims.Trim t = ArmorTrims.get(k.result);
            everyPair &= t != null && t.pattern == sentry && t.material == ArmorTrims.material(k.addition)
                    && k.result.getItem() == k.base.getItem();
            seen.add(k.base.getItem().getRegistryName() + "/" + (t == null ? "?" : t.material.id));
        }
        check("each step's result is its base in its addition's trim, no pairing twice", everyPair && seen.size() == c.size(), seen.size());
        CyclingPage.Combos byGold = page.combos(registry.createFocus(IFocus.Mode.INPUT, ingot));
        check("gold look-up steps through every piece in gold", byGold.size() == armor.size()
                && ArmorTrims.get(byGold.get(3).result).material == gold, byGold.size());
        CyclingPage.Combos byChest = page.combos(registry.createFocus(IFocus.Mode.INPUT, chest));
        check("chestplate look-up steps through every material", byChest.size() == materials
                && byChest.get(materials - 1).base.getItem() == Items.IRON_CHESTPLATE, byChest.size());
        CyclingPage.Combos byResult = page.combos(registry.createFocus(IFocus.Mode.OUTPUT, trimmed));
        check("trimmed result look-up shows its own trim", byResult.size() == 1
                && ItemStack.areItemStacksEqual(byResult.get(0).result, trimmed), byResult.size());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void lookup(IRecipeRegistry registry, IRecipeCategory category, String name, IFocus focus, int expected) {
        List<String> cats = new ArrayList<String>();
        for (Object c : registry.getRecipeCategories(focus)) {
            cats.add(((IRecipeCategory) c).getUid());
        }
        int n = 0;
        for (Object w : registry.getRecipeWrappers(category, focus)) {
            n += w instanceof TrimRecipe ? 1 : 0;
        }
        check(name, cats.contains(SmithingJei.UID) && n == expected, n + " trim pages (want " + expected + "), categories " + cats);
    }

    private void pageRendered(String name) {
        if (runtime == null) {
            return;
        }
        IRecipeCategory<?> category = runtime.getRecipeRegistry().getRecipeCategory(SmithingJei.UID);
        int laidOut = 0;
        if (category != null) {
            for (Object w : runtime.getRecipeRegistry().getRecipeWrappers(category)) {
                if (w instanceof CyclingPage && ((CyclingPage) w).shown() != null) {
                    laidOut++;
                }
            }
        }
        String screen = Minecraft.getMinecraft().currentScreen == null ? "none" : Minecraft.getMinecraft().currentScreen.getClass().getSimpleName();
        check("page " + name + " rendered", laidOut > 0 && screen.contains("Recipe"), laidOut + " pages laid out, screen " + screen);
    }

    // ---------------------------------------------------------------------------------------------
    // Pages and screenshots
    // ---------------------------------------------------------------------------------------------

    private void pages() {
        if (runtime == null) {
            return;
        }
        final IRecipeRegistry registry = runtime.getRecipeRegistry();
        add("category", () -> runtime.getRecipesGui().showCategories(Collections.singletonList(SmithingJei.UID)));
        ArmorTrims.Pattern sentry = pattern("sentry");
        if (sentry != null) {
            final ItemStack template = new ItemStack(sentry.template());
            add("template", () -> smithingTab(registry.createFocus(IFocus.Mode.INPUT, template)));
        }
        add("material", () -> smithingTab(registry.createFocus(IFocus.Mode.INPUT, new ItemStack(Items.DIAMOND))));
        add("armor", () -> smithingTab(registry.createFocus(IFocus.Mode.INPUT, new ItemStack(Items.IRON_CHESTPLATE))));
        add("result", () -> smithingTab(registry.createFocus(IFocus.Mode.OUTPUT,
                ArmorTrims.apply(new ItemStack(Items.DIAMOND_CHESTPLATE), pattern("wild"), material("emerald")))));
        if (Loader.isModLoaded("mod_lavacow")) {
            add("modded", () -> smithingTab(registry.createFocus(IFocus.Mode.INPUT, item("mod_lavacow:felarmor_chestplate"))));
            add("modded2", () -> smithingTab(registry.createFocus(IFocus.Mode.INPUT, item("mod_lavacow:swinearmor_chestplate"))));
        }
        if (Loader.isModLoaded("defiledlands")) {
            ItemStack defiled = ItemStack.EMPTY;
            for (ItemStack s : SmithingJei.trimmableArmor()) {
                if ("defiledlands".equals(s.getItem().getRegistryName().getNamespace())
                        && s.getItem().getRegistryName().getPath().contains("chestplate")) {
                    defiled = s;
                }
            }
            if (!defiled.isEmpty()) {
                final ItemStack d = defiled;
                add("defiled", () -> smithingTab(registry.createFocus(IFocus.Mode.INPUT, d)));
            }
        }
    }

    /** Opens a look-up on the Smithing tab: the API opens it on the first category that has it (dev test only). */
    private static void smithingTab(IFocus<?> focus) {
        runtime.getRecipesGui().show(focus);
        try {
            Object gui = Minecraft.getMinecraft().currentScreen;
            java.lang.reflect.Field f = gui.getClass().getDeclaredField("logic");
            f.setAccessible(true);
            Object logic = f.get(gui);
            logic.getClass().getMethod("setRecipeCategory", IRecipeCategory.class)
                    .invoke(logic, runtime.getRecipeRegistry().getRecipeCategory(SmithingJei.UID));
        } catch (Exception e) {
            BackportCore.LOGGER.warn("SMITHING JEI cannot switch to the Smithing tab", e);
        }
    }

    private void add(String name, Runnable open) {
        this.pageNames.add(name);
        this.pages.add(open);
    }

    /** Trails &amp; Tales' table, opened on a placed table, with sentry + iron chestplate + gold ingot in its slots. */
    private void smithingScreen(Minecraft mc) {
        Block table = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trailsandtalesbackport", "smithing_table"));
        ArmorTrims.Pattern sentry = pattern("sentry");
        ModContainer tt = Loader.instance().getIndexedModList().get("trailsandtalesbackport");
        if (table == null || sentry == null || tt == null) {
            check("Trails & Tales' table in the game", false, table);
            return;
        }
        MinecraftServer server = mc.getIntegratedServer();
        final Item template = sentry.template();
        server.addScheduledTask(() -> {
            EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
            WorldServer w = server.getWorld(0);
            BlockPos pos = new BlockPos(p.posX, p.posY, p.posZ).north(2);
            w.setBlockState(pos, table.getDefaultState());
            p.openGui(tt.getMod(), 0, w, pos.getX(), pos.getY(), pos.getZ());
            Container c = p.openContainer;
            c.getSlot(0).putStack(new ItemStack(template));
            c.getSlot(1).putStack(new ItemStack(Items.IRON_CHESTPLATE));
            c.getSlot(2).putStack(new ItemStack(Items.GOLD_INGOT));
            c.detectAndSendChanges();
        });
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.frames < 5) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("SMITHING JEI SHOT {}", this.shot);
        this.shot = null;
    }

    private static void size(Minecraft mc, int w, int h) {
        try {
            org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(w, h));
            java.lang.reflect.Method resize = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                    Minecraft.class, "func_71370_a", void.class, int.class, int.class);
            resize.invoke(mc, w, h);
        } catch (Exception e) {
            BackportCore.LOGGER.error("SMITHING JEI resize", e);
        }
    }
}
