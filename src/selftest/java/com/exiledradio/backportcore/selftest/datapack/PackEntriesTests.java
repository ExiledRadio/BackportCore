package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackReport;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.datapack.registry.MobVariants;
import com.exiledradio.backportcore.emulated.dialog.Dialogs;
import com.exiledradio.backportcore.recipe.PackRecipes;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.monster.EntityVindicator;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.FMLLog;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * What packs add and how the game names it: structure spawn overrides find renamed and backported mobs, global packs'
 * dialogs show and report as read, a world pack's recipes report as read, pack recipes are named without FML's prefix
 * warning, and vanilla's wolf and cat variants stay beside a pack's. Group {@code playtestregistries} (also in
 * {@code datapacks}).
 */
public final class PackEntriesTests {

    private static final String NS = "bcstr";
    private static final String WORLD_PACK = "bcst_pt_registries";

    private PackEntriesTests() {
    }

    private static File pack() {
        return new File(PackRepository.globalFolder(), "bcst_dp_playtest_registries");
    }

    private static File worldPack() {
        return new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/" + WORLD_PACK);
    }

    private static void write(File root, String path, String text) throws IOException {
        File f = new File(root, path);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static void reload() {
        PackRepository.reload();
        DataPacks.scanDropIns();
        Tags.filesChanged();
        DataRegistries.load();
    }

    public static void schedule() {
        then(1, "playtest registries: setup", world -> {
            File p = pack();
            write(p, "pack.mcmeta", "{\"pack\":{\"pack_format\":48,\"description\":\"playtest registries\"}}");
            write(p, "data/" + NS + "/worldgen/structure/ruin.json", "{\"type\":\"minecraft:jigsaw\",\"spawn_overrides\":{"
                    + "\"monster\":{\"bounding_box\":\"full\",\"spawns\":[{\"type\":\"minecraft:vindicator\",\"weight\":1,\"minCount\":1,\"maxCount\":2},"
                    + "{\"type\":\"minecraft:zombified_piglin\",\"weight\":2,\"minCount\":1,\"maxCount\":1},"
                    + "{\"type\":\"minecraft:no_such_mob\",\"weight\":1,\"minCount\":1,\"maxCount\":1}]}}}");
            write(p, "data/" + NS + "/dialog/hello.json", "{\"type\":\"minecraft:notice\",\"title\":\"Hello\"}");
            write(p, "data/" + NS + "/wolf_variant/dusk.json", "{\"assets\":{\"wild\":\"" + NS + ":entity/wolf/dusk\"},"
                    + "\"spawn_conditions\":[{\"priority\":0}]}");
            write(p, "data/" + NS + "/cat_variant/tortie.json", "{\"asset_id\":\"" + NS + ":entity/cat/tortie\",\"spawn_conditions\":[{\"priority\":0}]}");
            for (File root : new File[] {p, worldPack()}) {
                write(root, "data/" + NS + "/backportcore/removed_recipes.json", "{\"recipes\":[]}");
                write(root, "data/" + NS + "/trial_spawner/knight/normal.json", "{}");
            }
            File w = worldPack();
            write(w, "pack.mcmeta", "{\"pack\":{\"pack_format\":48,\"description\":\"playtest world\"}}");
            write(w, "data/" + NS + "/recipe/stick_pair.json", "{\"type\":\"minecraft:crafting_shapeless\","
                    + "\"ingredients\":[\"minecraft:dirt\",\"minecraft:dirt\",\"minecraft:dirt\"],\"result\":{\"id\":\"minecraft:stick\"}}");
            write(w, "data/" + NS + "/tags/item/rocks.json", "{\"values\":[\"minecraft:cobblestone\"]}");
            reload();
        });

        then(1, "playtest registries: spawn overrides", world -> {
            JsonElement json = DataPacks.json("data/" + NS + "/worldgen/structure/ruin.json");
            Map<EnumCreatureType, List<Biome.SpawnListEntry>> spawns = DataStructures.spawnOverrides(new ResourceLocation(NS, "ruin"),
                    json.getAsJsonObject().getAsJsonObject("spawn_overrides"));
            List<Biome.SpawnListEntry> monsters = spawns.get(EnumCreatureType.MONSTER);
            check("playtest registries: spawn_overrides keep the renamed mobs, leave the unknown out",
                    monsters != null && monsters.size() == 2 && monsters.get(0).entityClass == EntityVindicator.class
                            && EntityLiving.class.isAssignableFrom(monsters.get(1).entityClass), monsters);
            check("playtest registries: zombified_piglin is 1.12.2's zombie pigman or Nether Update's", monsters != null && monsters.size() == 2
                    && (monsters.get(1).entityClass == net.minecraft.entity.monster.EntityPigZombie.class
                    || !"minecraft".equals(net.minecraftforge.fml.common.registry.EntityRegistry.getEntry(monsters.get(1).entityClass)
                    .getRegistryName().getNamespace())), monsters);
        });

        then(1, "playtest registries: global pack dialog", world -> {
            check("playtest registries: a global pack's dialog is found", Dialogs.parse(NS + ":hello") != null, Dialogs.ids());
            WorldServer ws = (WorldServer) world;
            FakePlayer fake = FakePlayerFactory.get(ws, new GameProfile(UUID.fromString("0b5c0f51-7e3a-4c3c-9a4b-1f2e3d4c5b6a"), "[BcstDialog]"));
            int before = Dialogs.sentChatForTests() + Dialogs.sentScreenForTests();
            String error = null;
            try {
                // a fake player is in no player list, so no selector finds it: what /dialog show does once it has
                Dialogs.show(fake, Dialogs.parse(NS + ":hello"));
            } catch (Exception e) {
                error = e.toString();
            }
            check("playtest registries: a global pack's dialog is shown", error == null && Dialogs.sentChatForTests() + Dialogs.sentScreenForTests() == before + 1, error);
        });

        then(1, "playtest registries: report", world -> {
            PackReport report = PackReport.of(PackRepository.all());
            String dialog = null;
            String recipe = null;
            String tag = null;
            for (PackReport.Entry e : report.entries) {
                for (PackReport.Line l : e.lines) {
                    if (e.pack.id.contains("bcst_dp_playtest_registries") && l.path.endsWith("dialog/hello.json")) {
                        dialog = l.status + " " + l.note;
                    } else if (e.pack.id.contains(WORLD_PACK) && l.path.endsWith("recipe/stick_pair.json")) {
                        recipe = l.status + " " + l.note;
                    } else if (e.pack.id.contains(WORLD_PACK) && l.path.endsWith("tags/item/rocks.json")) {
                        tag = l.status + " " + l.note;
                    }
                }
            }
            int removed = 0;
            java.util.Set<String> trials = new java.util.TreeSet<String>();
            for (PackReport.Entry e : report.entries) {
                for (PackReport.Line l : e.lines) {
                    if (l.path.contains("data/" + NS + "/backportcore/removed_recipes.json") && l.status == PackReport.Status.READ) {
                        removed++;
                    } else if (l.path.contains("data/" + NS + "/trial_spawner/")) {
                        trials.add(l.status + " " + l.note);
                    }
                }
            }
            check("playtest registries: report reads removed_recipes.json, of global and world packs", removed == 2, removed);
            check("playtest registries: report says who reads trial spawners", trials.size() == 1 && trials.iterator().next().equals(
                    net.minecraftforge.fml.common.Loader.isModLoaded("trickytrialsbackport") ? "READ trial spawners (Tricky Trials Backport)"
                            : "NOT_YET trial spawners (need Tricky Trials Backport)"), trials);
            check("playtest registries: report reads a global pack's dialog", dialog != null && dialog.startsWith(PackReport.Status.READ.name()), dialog);
            check("playtest registries: report reads a world pack's recipe", recipe != null && recipe.startsWith(PackReport.Status.READ.name()), recipe);
            check("playtest registries: report reads a world pack's item tag", tag != null && tag.startsWith(PackReport.Status.READ.name()), tag);
        });

        then(1, "playtest registries: recipe names", world -> {
            final AtomicInteger warned = new AtomicInteger();
            AbstractAppender counter = new AbstractAppender("bcst_prefix_counter", null, null) {
                @Override
                public void append(LogEvent event) {
                    if (event.getMessage().getFormattedMessage().contains("Potentially Dangerous alternative prefix")) {
                        warned.incrementAndGet();
                    }
                }
            };
            counter.start();
            org.apache.logging.log4j.core.Logger log = (org.apache.logging.log4j.core.Logger) FMLLog.log;
            log.addAppender(counter);
            int control;
            ShapedRecipes named = recipe();
            try {
                recipe().setRegistryName(new ResourceLocation(NS, "control"));
                control = warned.get();
                PackRecipes.name(named, new ResourceLocation(NS, "named"));
            } finally {
                log.removeAppender(counter);
                counter.stop();
            }
            check("playtest registries: a pack recipe takes the pack's id", new ResourceLocation(NS, "named").equals(named.getRegistryName()),
                    named.getRegistryName());
            check("playtest registries: no FML prefix warning for a pack recipe", control == 1 && warned.get() == 1,
                    control + " for setRegistryName, " + (warned.get() - control) + " for PackRecipes.name");
        });

        then(1, "playtest registries: mob variants", world -> {
            check("playtest registries: vanilla's pale wolf stays", MobVariants.get(MobVariants.Kind.WOLF, "minecraft:pale") != null
                    && MobVariants.get(MobVariants.Kind.WOLF, "minecraft:striped") != null, MobVariants.registry(MobVariants.Kind.WOLF).ids());
            check("playtest registries: vanilla's tabby cat stays", MobVariants.get(MobVariants.Kind.CAT, "minecraft:tabby") != null
                    && MobVariants.get(MobVariants.Kind.CAT, "minecraft:all_black") != null, MobVariants.registry(MobVariants.Kind.CAT).ids());
            check("playtest registries: a pack's wolf and cat beside vanilla's", MobVariants.get(MobVariants.Kind.WOLF, NS + ":dusk") != null
                    && MobVariants.get(MobVariants.Kind.CAT, NS + ":tortie") != null
                    && MobVariants.registry(MobVariants.Kind.WOLF).ids().size() >= 10
                    && MobVariants.registry(MobVariants.Kind.CAT).ids().size() >= 12,
                    MobVariants.registry(MobVariants.Kind.WOLF).ids().size() + " wolves, " + MobVariants.registry(MobVariants.Kind.CAT).ids().size() + " cats");
            check("playtest registries: vanilla's cats keep CatType's ints", MobVariants.intId(MobVariants.Kind.CAT, "minecraft:tabby") == 0
                    && MobVariants.intId(MobVariants.Kind.CAT, "minecraft:all_black") == 10, MobVariants.intId(MobVariants.Kind.CAT, "minecraft:tabby"));
        });

        then(1, "playtest registries: cleanup", world -> {
            deleteTree(pack());
            deleteTree(worldPack());
            reload();
            check("playtest registries: without the pack, vanilla's variants only",
                    MobVariants.get(MobVariants.Kind.WOLF, NS + ":dusk") == null && MobVariants.get(MobVariants.Kind.WOLF, "minecraft:pale") != null
                            && !MobVariants.packChanged(MobVariants.Kind.CAT), null);
        });
    }

    private static ShapedRecipes recipe() {
        return new ShapedRecipes("", 1, 1, NonNullList.withSize(1, Ingredient.fromItem(Items.STICK)), new ItemStack(Items.FLINT));
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteTree(c);
            }
        }
        f.delete();
    }
}
