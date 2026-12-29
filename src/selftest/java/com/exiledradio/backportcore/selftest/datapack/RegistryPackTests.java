package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.registry.BannerPatterns;
import com.exiledradio.backportcore.datapack.registry.DamageTypes;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.datapack.registry.MobVariants;
import com.exiledradio.backportcore.datapack.registry.PackTrades;
import com.exiledradio.backportcore.datapack.registry.PaintingVariants;
import com.exiledradio.backportcore.mechanics.JukeboxSignal;
import com.exiledradio.backportcore.predicate.ModernPredicates;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionTests;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.trade.TradeRegistry;
import com.exiledradio.backportcore.tweak.TradeTweaks;

import com.google.gson.JsonParser;

import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.MerchantRecipe;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs, Phase 6a: a 1.21 global pack's damage types and damage type tags, trim pattern and material, painting
 * variants, wolf and cat variants, banner pattern, jukebox song and villager trades, read by
 * {@link DataRegistries}. Group {@code registries} (also in {@code datapacks}' run of everything).
 */
public final class RegistryPackTests {

    private static final String NS = "bcst";

    private RegistryPackTests() {
    }

    private static File pack() {
        return new File(PackRepository.globalFolder(), "bcst_dp_registries");
    }

    private static void write(String path, String text) throws IOException {
        File f = new File(pack(), path);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    /** A trade that is in no backport's own table: a stick for an emerald. */
    private static final TradeRegistry.VillagerTrade OWN = new TradeRegistry.VillagerTrade() {
        @Nullable
        @Override
        public MerchantRecipe offer(@Nullable EntityVillager villager, Random random) {
            return new MerchantRecipe(new ItemStack(Items.EMERALD), ItemStack.EMPTY, new ItemStack(Items.STICK), 0, 1);
        }
    };

    /** 1.12.2's banner layers in one order, whatever order the tag keeps its keys in. */
    private static String tags(@Nullable net.minecraft.nbt.NBTTagCompound tile) {
        StringBuilder out = new StringBuilder("[");
        net.minecraft.nbt.NBTTagList l = tile == null ? new net.minecraft.nbt.NBTTagList() : tile.getTagList("Patterns", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            out.append(i > 0 ? "," : "").append("{Pattern:\"").append(l.getCompoundTagAt(i).getString("Pattern")).append("\",Color:")
                    .append(l.getCompoundTagAt(i).getInteger("Color")).append('}');
        }
        return out.append(']').toString();
    }

    private static String sorted(net.minecraft.nbt.NBTTagCompound view) {
        StringBuilder out = new StringBuilder("[");
        net.minecraft.nbt.NBTTagList l = view.getTagList("patterns", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            out.append(i > 0 ? "," : "").append("{pattern:\"").append(l.getCompoundTagAt(i).getString("pattern")).append("\",color:\"")
                    .append(l.getCompoundTagAt(i).getString("color")).append("\"}");
        }
        return out.append(']').toString();
    }

    public static void schedule() {
        then(1, "registries: setup", world -> {
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":48,\"description\":\"registries\"}}");
            write("data/" + NS + "/damage_type/zap.json",
                    "{\"message_id\":\"zap\",\"exhaustion\":0.3,\"scaling\":\"never\",\"effects\":\"freezing\"}");
            write("data/minecraft/damage_type/fall.json",
                    "{\"message_id\":\"fall\",\"exhaustion\":0.5,\"scaling\":\"when_caused_by_living_non_player\",\"death_message_type\":\"fall_variants\"}");
            write("data/minecraft/tags/damage_type/bypasses_armor.json", "{\"values\":[\"minecraft:cactus\"]}");
            write("data/minecraft/tags/damage_type/burns_armor_stands.json", "{\"values\":[\"" + NS + ":zap\"]}");
            write("data/" + NS + "/trim_pattern/spiral.json",
                    "{\"asset_id\":\"" + NS + ":spiral\",\"description\":{\"translate\":\"x\"},\"template_item\":\"minecraft:stick\",\"decal\":true}");
            write("data/" + NS + "/trim_material/flinty.json", "{\"asset_name\":\"flinty\",\"description\":{\"translate\":\"y\","
                    + "\"color\":\"#B87333\"},\"ingredient\":\"minecraft:flint\",\"item_model_index\":0.9,"
                    + "\"override_armor_materials\":{\"iron\":\"flinty_darker\"}}");
            write("data/" + NS + "/trim_material/airy.json", "{\"asset_name\":\"airy\",\"description\":{\"translate\":\"z\"}}");
            write("data/" + NS + "/painting_variant/wide.json", "{\"asset_id\":\"" + NS + ":wide\",\"width\":4,\"height\":1,"
                    + "\"title\":{\"text\":\"Wide\"}}");
            write("data/" + NS + "/painting_variant/huge.json", "{\"asset_id\":\"" + NS + ":huge\",\"width\":17,\"height\":1}");
            write("data/minecraft/painting_variant/kebab.json", "{\"asset_id\":\"minecraft:kebab\",\"width\":3,\"height\":3}");
            write("data/minecraft/tags/painting_variant/placeable.json", "{\"values\":[\"" + NS + ":wide\"]}");
            write("data/" + NS + "/wolf_variant/glow.json", "{\"assets\":{\"wild\":\"" + NS + ":entity/wolf/glow\",\"tame\":\""
                    + NS + ":entity/wolf/glow_tame\",\"angry\":\"" + NS + ":entity/wolf/glow_angry\"},"
                    + "\"spawn_conditions\":[{\"priority\":5,\"condition\":{\"type\":\"minecraft:moon_brightness\",\"range\":{\"min\":0.0,\"max\":1.0}}}]}");
            write("data/" + NS + "/wolf_variant/never.json", "{\"assets\":{\"wild\":\"" + NS + ":entity/wolf/never\"},"
                    + "\"spawn_conditions\":[{\"priority\":9,\"condition\":{\"type\":\"minecraft:biome\",\"biomes\":\"minecraft:the_void\"}}]}");
            write("data/" + NS + "/cat_variant/tux.json", "{\"asset_id\":\"" + NS + ":entity/cat/tux\",\"spawn_conditions\":[{\"priority\":0}]}");
            write("data/" + NS + "/banner_pattern/sun.json", "{\"asset_id\":\"minecraft:sun\",\"translation_key\":\"block." + NS + ".banner.sun\"}");
            write("data/" + NS + "/banner_pattern/moon.json", "{\"asset_id\":\"" + NS + ":moon\",\"translation_key\":\"block." + NS + ".banner.moon\"}");
            write("data/minecraft/jukebox_song/13.json", "{\"sound_event\":\"minecraft:music_disc.13\",\"description\":{\"text\":\"13\"},"
                    + "\"length_in_seconds\":10.0,\"comparator_output\":15}");
            // Trades: one added to the farmer's first level; the armorer draws three; the butcher's first level is the data's.
            write("data/" + NS + "/villager_trade/apple.json", "{\"wants\":{\"id\":\"minecraft:emerald\",\"count\":2},"
                    + "\"gives\":{\"id\":\"minecraft:apple\",\"count\":3},\"max_uses\":7}");
            write("data/minecraft/tags/villager_trade/farmer/level_1.json", "{\"values\":[\"" + NS + ":apple\"]}");
            write("data/minecraft/trade_set/armorer/level_1.json", "{\"amount\":3,\"trades\":\"#minecraft:armorer/level_1\"}");
            write("data/minecraft/villager_trade/butcher/1/chicken_emerald.json", "{\"wants\":{\"id\":\"minecraft:chicken\",\"count\":1},"
                    + "\"gives\":{\"id\":\"minecraft:emerald\"},\"max_uses\":99}");
            PackRepository.reload();
            DataPacks.scanDropIns();
            Tags.filesChanged();
            DataRegistries.load();
        });
        then(1, "registries: damage types", world -> {
            check("registries: a pack's new damage type", DamageTypes.REGISTRY.get(NS + ":zap") != null, DamageTypes.REGISTRY.notes());
            DamageTypes.DamageType fall = DamageTypes.REGISTRY.get("minecraft:fall");
            check("registries: a pack's damage type over 26.3's", fall != null && fall.exhaustion == 0.5F
                    && DamageTypes.REGISTRY.fromPack("minecraft:fall"), fall == null ? null : fall.exhaustion);
            DamageTypes.DamageType arrow = DamageTypes.REGISTRY.get("minecraft:arrow");
            check("registries: Core's 26.3 damage types", arrow != null && "arrow".equals(arrow.messageId)
                    && DamageTypes.REGISTRY.ids().size() >= 50, DamageTypes.REGISTRY.ids().size());
            check("registries: 1.12.2 sources map to today's ids", "minecraft:fall".equals(DamageTypes.of(DamageSource.FALL))
                    && "minecraft:in_fire".equals(DamageTypes.of(DamageSource.IN_FIRE))
                    && "minecraft:falling_anvil".equals(DamageTypes.of(DamageSource.ANVIL)), DamageTypes.of(DamageSource.ANVIL));
            check("registries: 26.3's damage type tags", DamageTypes.is(DamageSource.ON_FIRE, "minecraft:burns_armor_stands")
                    && !DamageTypes.is(DamageSource.FALL, "minecraft:burns_armor_stands"), null);
            check("registries: a pack adds to a damage type tag", DamageTypes.is(DamageSource.CACTUS, "minecraft:bypasses_armor"), null);
            DamageSource cactus = new DamageSource("cactus");
            boolean before = cactus.isUnblockable();
            new DamageTypes.Events().attack(new net.minecraftforge.event.entity.living.LivingAttackEvent(
                    new net.minecraft.entity.passive.EntityPig(world), cactus, 1.0F));
            check("registries: a pack's #bypasses_armor makes the source bypass armor", !before && cactus.isUnblockable(), before);
            DamageSource zap = DamageTypes.source(NS + ":zap", null);
            check("registries: a source of a pack's type", zap != null && "zap".equals(zap.getDamageType())
                    && zap.getHungerDamage() == 0.3F && NS.equals(DamageTypes.of(zap).split(":")[0]), zap == null ? null : DamageTypes.of(zap));
            check("registries: predicates read pack damage type tags", ModernPredicates.damageSource(new JsonParser().parse(
                    "{\"tags\":[{\"id\":\"minecraft:burns_armor_stands\",\"expected\":true}]}").getAsJsonObject(), zap, null, null), null);
        });
        then(1, "registries: trims", world -> {
            ArmorTrims.Pattern spiral = ArmorTrims.pattern(new ResourceLocation(NS, "spiral"));
            check("registries: a pack's trim pattern", spiral != null && spiral.template() == Items.STICK && spiral.decal
                    && spiral.assetId.equals(new ResourceLocation(NS, "spiral")), spiral);
            ArmorTrims.Material flinty = ArmorTrims.material(new ResourceLocation(NS, "flinty"));
            check("registries: a pack's trim material", flinty != null && flinty.matches(new ItemStack(Items.FLINT))
                    && flinty.color == 0xB87333 && flinty.palette.equals(new ResourceLocation("minecraft", "flinty"))
                    && flinty.paletteFor(new ItemStack(Items.IRON_CHESTPLATE)).equals(new ResourceLocation("minecraft", "flinty_darker")),
                    flinty == null ? null : flinty.palette);
            // 1.21.5+: items give it through provides_trim_material (TrimMaterialTests), so it loads with no ingredient.
            check("registries: a new material with no ingredient loads, matching no plain item",
                    ArmorTrims.material(new ResourceLocation(NS, "airy")) != null
                            && !ArmorTrims.material(new ResourceLocation(NS, "airy")).matches(new ItemStack(Items.FLINT)),
                    PackTradesNotes.of(com.exiledradio.backportcore.datapack.registry.PackTrims.MATERIALS.notes()));
        });
        then(1, "registries: paintings", world -> {
            PaintingVariants.Variant wide = PaintingVariants.REGISTRY.get(NS + ":wide");
            check("registries: a pack's painting", wide != null && wide.width == 4 && wide.height == 1
                    && wide.texture().equals(new ResourceLocation(NS, "textures/painting/wide.png")), wide);
            check("registries: a painting too big is left out", PaintingVariants.REGISTRY.get(NS + ":huge") == null, null);
            check("registries: 1.12.2's own painting stays", PaintingVariants.REGISTRY.get("minecraft:kebab") == null
                    && PaintingVariants.legacy("kebab"), PaintingVariants.REGISTRY.notes());
            check("registries: #placeable from the pack", PaintingVariants.placeable(NS + ":wide")
                    && PaintingVariants.placeable("minecraft:kebab") && PaintingVariants.placeable("minecraft:baroque"), null);
        });
        then(1, "registries: mob variants", world -> {
            MobVariants.Variant glow = MobVariants.get(MobVariants.Kind.WOLF, NS + ":glow");
            check("registries: a pack's wolf variant", glow != null && new ResourceLocation(NS, "textures/entity/wolf/glow_tame.png")
                    .equals(glow.texture("tame")) && MobVariants.packChanged(MobVariants.Kind.WOLF), glow == null ? null : glow.textures);
            BlockPos at = world.getSpawnPoint();
            String picked = MobVariants.pick(MobVariants.Kind.WOLF, world, at, new Random(1));
            check("registries: today's variant pick (condition, then priority)", (NS + ":glow").equals(picked), picked);
            check("registries: no pack, no change", !MobVariants.packChanged(MobVariants.Kind.FROG), null);
            int tux = MobVariants.intId(MobVariants.Kind.CAT, NS + ":tux");
            check("registries: a pack's cat gets a lasting int", tux >= 1000 && (NS + ":tux").equals(MobVariants.byInt(MobVariants.Kind.CAT, tux))
                    && tux == MobVariants.intId(MobVariants.Kind.CAT, NS + ":tux"), tux);
        });
        then(1, "registries: banner patterns", world -> {
            BannerPattern sun = BannerPatterns.legacy(NS + ":sun");
            check("registries: a pack's banner pattern", sun != null && (NS + ":sun").equals(sun.getHashname())
                    && "sun".equals(BannerPatterns.fileName(sun)) && (NS + ":sun").equals(sun.getHashname()), sun);
            BannerPattern moon = BannerPatterns.legacy(NS + ":moon");
            check("registries: a pattern's picture in the pack's namespace", moon != null && (NS + "/moon").equals(BannerPatterns.fileName(moon)), moon);
            check("registries: 1.12.2's patterns by today's id", BannerPatterns.legacy("minecraft:creeper") == BannerPattern.CREEPER
                    && BannerPatterns.legacy("rhombus") == BannerPattern.RHOMBUS_MIDDLE
                    && "minecraft:small_stripes".equals(BannerPatterns.id(BannerPattern.STRIPE_SMALL)), null);
            check("registries: 1.12.2's name of a pattern", "bs".equals(BannerPatterns.hash("minecraft:stripe_bottom")) && "bs".equals(BannerPatterns.hash("bs"))
                    && (NS + ":sun").equals(BannerPatterns.hash(NS + ":sun")) && BannerPatterns.hash(NS + ":creeper") == null, BannerPatterns.hash(NS + ":creeper"));
            BlockPos at = new BlockPos(world.getSpawnPoint().getX(), 200, world.getSpawnPoint().getZ());
            String where = at.getX() + " " + at.getY() + " " + at.getZ();
            String layers = "[{pattern:\"" + NS + ":sun\",color:\"blue\"},{pattern:\"minecraft:creeper\",color:\"red\"}]";
            String want = "[{Pattern:\"" + NS + ":sun\",Color:4},{Pattern:\"cre\",Color:1}]";
            // The item, as /give and a pack's recipe make it.
            ItemStack banner = com.exiledradio.backportcore.loot.ModernLoot.modify(new JsonParser().parse("[{\"function\":\"minecraft:set_components\","
                    + "\"components\":{\"minecraft:banner_patterns\":[{\"pattern\":\"" + NS + ":sun\",\"color\":\"blue\"},"
                    + "{\"pattern\":\"minecraft:creeper\",\"color\":\"red\"}]}}]"), new ItemStack(Items.BANNER, 1, 15), world, null, null, null);
            check("registries: a pack's pattern in an item's banner_patterns", want.equals(tags(banner.getSubCompound("BlockEntityTag"))), banner.getTagCompound());
            for (String block : new String[] {"minecraft:white_banner", "minecraft:white_banner[rotation=4]"}) {
                world.setBlockToAir(at);
                int done = FunctionTests.run("setblock " + where + " " + block + "{patterns:" + layers + "}");
                net.minecraft.tileentity.TileEntity te = world.getTileEntity(at);
                net.minecraft.nbt.NBTTagCompound saved = te == null ? null : te.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
                check("registries: /setblock " + block + " with patterns", done == 1 && want.equals(tags(saved)) && saved.getInteger("Base") == 15, done + " " + saved);
                net.minecraft.nbt.NBTTagCompound sent = te == null ? null : te.getUpdateTag();
                check("registries: and players are sent them", want.equals(tags(sent)), sent);
                check("registries: and /data shows them by today's ids", te != null && ("[{pattern:\"" + NS + ":sun\",color:\"blue\"},{pattern:\"minecraft:creeper\",color:\"red\"}]")
                        .equals(sorted(com.exiledradio.backportcore.structure.BlockNbt.view(te))), te == null ? null : com.exiledradio.backportcore.structure.BlockNbt.view(te));
            }
            world.setBlockToAir(at);
        });
        then(1, "registries: jukebox songs", world -> {
            ItemStack thirteen = new ItemStack(Items.RECORD_13);
            ItemStack cat = new ItemStack(Items.RECORD_CAT);
            check("registries: a pack's song length", JukeboxSongs.lengthTicks(thirteen) == 200, JukeboxSongs.lengthTicks(thirteen));
            check("registries: 26.3's song length", JukeboxSongs.lengthTicks(cat) == 185 * 20, JukeboxSongs.lengthTicks(cat));
            check("registries: a pack's comparator signal", JukeboxSignal.signal(thirteen) == 15 && JukeboxSignal.signal(cat) == -1,
                    JukeboxSignal.signal(thirteen) + " " + JukeboxSignal.signal(cat));
        });
        then(1, "registries: villager trades", world -> {
            Random r = new Random(3);
            List<TradeRegistry.VillagerTrade> own = Collections.singletonList(OWN);
            List<TradeRegistry.VillagerTrade> farmer = TradeTweaks.villagerPool("minecraft:farmer/farmer", 1, own);
            MerchantRecipe apple = farmer.size() == 2 ? farmer.get(1).offer(null, r) : null;
            check("registries: a pack adds a trade to a level", farmer.size() == 2 && farmer.get(0) == OWN && apple != null
                    && apple.getItemToSell().getItem() == Items.APPLE && apple.getItemToSell().getCount() == 3
                    && apple.getItemToBuy().getCount() == 2 && apple.getMaxTradeUses() == 7, farmer);
            List<TradeRegistry.VillagerTrade> armorer = TradeTweaks.villagerPool("minecraft:smith/armor", 1, own);
            check("registries: an amount-only trade set leaves the pool", armorer.size() == 1 && armorer.get(0) == OWN
                    && PackTrades.villagerAmount("minecraft:smith/armor", 1, r, 2) == 3
                    && PackTrades.villagerAmount("minecraft:farmer/farmer", 1, r, 2) == 2, armorer);
            List<TradeRegistry.VillagerTrade> butcher = TradeTweaks.villagerPool("minecraft:butcher/butcher", 1, own);
            List<String> items = new ArrayList<String>();
            MerchantRecipe chicken = null;
            for (TradeRegistry.VillagerTrade t : butcher) {
                MerchantRecipe m = t.offer(null, r);
                items.add(m == null ? "null" : m.getItemToBuy().getItem().getRegistryName() + ">" + m.getItemToSell().getItem().getRegistryName());
                if (m != null && m.getItemToBuy().getItem() == Items.CHICKEN) {
                    chicken = m;
                }
            }
            check("registries: a changed vanilla trade makes the level the data's", !butcher.contains(OWN) && butcher.size() == 4
                    && chicken != null && chicken.getMaxTradeUses() == 99 && chicken.getItemToBuy().getCount() == 1, items);
            check("registries: an untouched level is the backport's", TradeTweaks.villagerPool("minecraft:priest/cleric", 1, own) == own
                    || TradeTweaks.villagerPool("minecraft:priest/cleric", 1, own).equals(own), null);
            MerchantRecipe book = PackTrades.example("minecraft:librarian/1/emerald_and_book_enchanted_book", new Random(5));
            check("registries: 26.3's enchanted book trade prices by its enchantment", book != null
                    && book.getItemToSell().getItem() == Items.ENCHANTED_BOOK && book.getItemToBuy().getItem() == Items.EMERALD
                    && book.getItemToBuy().getCount() >= 5 && book.getSecondItemToBuy().getItem() == Items.BOOK,
                    book == null ? null : book.getItemToBuy() + " " + book.getItemToSell().getTagCompound());
            MerchantRecipe helmet = PackTrades.example("minecraft:armorer/5/emerald_enchanted_diamond_helmet", new Random(5));
            check("registries: 26.3's enchanted armor trade", helmet != null && helmet.getItemToSell().isItemEnchanted()
                    && helmet.getItemToSell().getItem() == Items.DIAMOND_HELMET && helmet.getItemToBuy().getCount() > 8,
                    helmet == null ? "no offer" : helmet.getItemToBuy() + " " + helmet.getItemToSell().getTagCompound());
        });
        then(1, "registries: report", world -> {
            com.exiledradio.backportcore.datapack.PackReport report = com.exiledradio.backportcore.datapack.PackReport.of(PackRepository.all());
            int read = 0;
            int notYet = 0;
            for (com.exiledradio.backportcore.datapack.PackReport.Entry e : report.entries) {
                if (!e.pack.id.contains("bcst_dp_registries")) {
                    continue;
                }
                for (com.exiledradio.backportcore.datapack.PackReport.Line l : e.lines) {
                    if (l.status == com.exiledradio.backportcore.datapack.PackReport.Status.READ) {
                        read++;
                    } else if (l.status == com.exiledradio.backportcore.datapack.PackReport.Status.NOT_YET) {
                        notYet++;
                    }
                }
            }
            check("registries: /datapack report reads every registry file", read >= 20 && notYet == 0, read + " read, " + notYet + " not yet");
        });
        then(1, "registries: cleanup", world -> {
            deleteTree(pack());
            PackRepository.reload();
            DataPacks.scanDropIns();
            Tags.filesChanged();
            DataRegistries.load();
            check("registries: without the pack, nothing from packs", DamageTypes.REGISTRY.packIds().isEmpty()
                    && !MobVariants.packChanged(MobVariants.Kind.WOLF) && JukeboxSongs.lengthTicks(new ItemStack(Items.RECORD_13)) == 178 * 20
                    && TradeTweaks.villagerPool("minecraft:butcher/butcher", 1, Collections.singletonList(OWN)).contains(OWN), null);
        });
    }

    /** Notes as one line, for a check's detail. */
    private static final class PackTradesNotes {
        static String of(List<String> notes) {
            return notes.toString();
        }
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
