package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.advancement.ModernTrigger;
import com.exiledradio.backportcore.advancement.NativeTriggers;
import com.exiledradio.backportcore.advancement.PackAdvancements;
import com.exiledradio.backportcore.datapack.PackFormat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.PotionTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * The advancement bugs the Core 1.9.0 play-test instances found, each with a cut-down copy of the pack lines that
 * showed it: Blaze and Cave's criteria (one loot condition object, {@code entity_type}, {@code blocks},
 * {@code {"potions": ...}}, villagers' today's nbt, a player's vehicle) and Advancements+'s parents that the family
 * registers under its own namespace. Group {@code playtestadvancements}.
 */
public final class AdvancementCriteriaTests {

    private AdvancementCriteriaTests() {
    }

    private static JsonObject criterion(String trigger, String conditions, List<String> notes) {
        JsonObject adv = new JsonParser().parse("{\"criteria\":{\"c\":{\"trigger\":\"minecraft:" + trigger + "\",\"conditions\":" + conditions + "}}}").getAsJsonObject();
        return PackAdvancements.convert(adv, PackFormat.of(48), notes).getAsJsonObject("criteria").getAsJsonObject("c");
    }

    private static String trigger(String trigger, String conditions) {
        List<String> notes = new ArrayList<String>();
        return criterion(trigger, conditions, notes).get("trigger").getAsString() + " " + notes;
    }

    /** @return Core's instance for a criterion that went to it, or null */
    private static ModernTrigger.Instance modern(String trigger, String conditions) {
        JsonObject c = criterion(trigger, conditions, new ArrayList<String>());
        if (!ModernTrigger.ID.toString().equals(c.get("trigger").getAsString())) {
            return null;
        }
        return ModernTrigger.INSTANCE.deserializeInstance(c.getAsJsonObject("conditions"), null);
    }

    private static final String FARMER = "{\"villager\":{\"type\":\"minecraft:entity_properties\",\"entity\":\"this\","
            + "\"predicate\":{\"nbt\":\"{VillagerData:{profession:\\\"minecraft:farmer\\\"}}\"}}}";

    public static void schedule() {
        then(1, "playtest advancements: criteria", world -> {
            check("playtest advancements: P170 applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P170")),
                    com.exiledradio.backportcore.asm.Asm.state("P170"));
            // Blaze and Cave: technical/respawn_wither
            String wither = trigger("summoned_entity", "{\"entity\":{\"type\":\"minecraft:entity_properties\",\"entity\":\"this\","
                    + "\"predicate\":{\"entity_type\":\"minecraft:wither\"}}}");
            check("playtest advancements: one entity_properties object with entity_type reads", wither.startsWith("minecraft:summoned_entity"), wither);
            // biomes/just_keep_swimming
            String water = trigger("enter_block", "{\"blocks\":\"minecraft:water\"}");
            check("playtest advancements: enter_block's blocks reads", water.startsWith("minecraft:enter_block"), water);
            // potion/failed_concoctions
            String thick = trigger("brewed_potion", "{\"potion\":{\"potions\":\"minecraft:thick\"}}");
            check("playtest advancements: brewed_potion's {\"potions\": ...} reads", thick.startsWith("minecraft:brewed_potion"), thick);
            // potion/mad_scientist, adventure/the_tribal_villagers: today's VillagerData, tested by Core
            String farmer = trigger("villager_trade", FARMER);
            check("playtest advancements: a villager nbt test goes to Core", farmer.startsWith(ModernTrigger.ID.toString()), farmer);
            String cured = trigger("cured_zombie_villager", FARMER);
            check("playtest advancements: cured_zombie_villager's goes to Core too", cured.startsWith(ModernTrigger.ID.toString()), cured);
            // nether/ride_strider: a player's vehicle
            String strider = trigger("item_durability_changed", "{\"player\":{\"type\":\"minecraft:entity_properties\",\"predicate\":{\"vehicle\":"
                    + "{\"entity_type\":\"minecraft:pig\"}},\"entity\":\"this\"},\"item\":{\"items\":[\"minecraft:carrot_on_a_stick\"]}}");
            check("playtest advancements: a player test on item_durability_changed goes to Core", strider.startsWith(ModernTrigger.ID.toString()), strider);
            check("playtest advancements: the six triggers are Core's to test", ModernTrigger.HANDLED.containsAll(Arrays.asList("minecraft:villager_trade",
                    "minecraft:cured_zombie_villager", "minecraft:summoned_entity", "minecraft:brewed_potion", "minecraft:enter_block",
                    "minecraft:item_durability_changed")), ModernTrigger.HANDLED);

            // Core's tests on real entities
            WorldServer ws = (WorldServer) world;
            FakePlayer fake = FakePlayerFactory.getMinecraft(ws);
            ModernTrigger.Instance trade = modern("villager_trade", FARMER);
            EntityVillager farmerV = new EntityVillager(ws, 0);
            EntityVillager librarian = new EntityVillager(ws, 1);
            farmerV.setPosition(0, 80, 0);
            librarian.setPosition(0, 80, 0);
            check("playtest advancements: a 1.12.2 farmer is today's minecraft:farmer", trade != null && trade.entity("villager", farmerV, fake)
                    && !trade.entity("villager", librarian, fake), trade == null ? null : com.exiledradio.backportcore.mcfunction.nbt.EntityNbt.read(librarian));
            ModernTrigger.Instance brewed = modern("brewed_potion", "{\"potion\":{\"potions\":[\"minecraft:thick\"]},\"player\":{\"type\":\"minecraft:entity_properties\","
                    + "\"entity\":\"this\",\"predicate\":{\"flags\":{\"is_sneaking\":false}}}}");
            check("playtest advancements: {\"potions\": [id]} matches that potion only", brewed != null
                    && NativeTriggers.potionIs(brewed.conditions.get("potion"), PotionTypes.THICK)
                    && !NativeTriggers.potionIs(brewed.conditions.get("potion"), PotionTypes.AWKWARD), brewed == null ? null : brewed.conditions);
            ModernTrigger.Instance riding = modern("item_durability_changed", "{\"player\":{\"type\":\"minecraft:entity_properties\",\"predicate\":{\"vehicle\":"
                    + "{\"entity_type\":\"minecraft:pig\"}},\"entity\":\"this\"}}");
            check("playtest advancements: a player's vehicle test is false on foot", riding != null && !riding.player(fake), riding == null ? null : riding.conditions);
        });
        then(1, "playtest advancements: renamed parents", world -> {
            // Advancements+: parents and ids the family has under its own namespace
            List<ResourceLocation> known = Arrays.asList(new ResourceLocation("minecraft", "story/root"),
                    new ResourceLocation("netherupdatebackport", "nether/obtain_ancient_debris"),
                    new ResourceLocation("netherupdatebackport", "nether/netherite_armor"),
                    new ResourceLocation("buzzybeesbackport", "husbandry/safely_harvest_honey"),
                    new ResourceLocation("a", "twice/here"), new ResourceLocation("b", "twice/here"));
            JsonParser p = new JsonParser();
            Map<ResourceLocation, JsonElement> packs = new HashMap<ResourceLocation, JsonElement>();
            packs.put(new ResourceLocation("advancements_plus", "nether_extras/scrappy"), p.parse("{\"parent\":\"minecraft:nether/obtain_ancient_debris\"}"));
            packs.put(new ResourceLocation("minecraft", "nether/netherite_armor"), p.parse("{\"parent\":\"advancements_plus:nether_extras/scrappy\"}"));
            packs.put(new ResourceLocation("advancements_plus", "friends/comb"), p.parse("{\"parent\":\"husbandry/safely_harvest_honey\"}"));
            packs.put(new ResourceLocation("advancements_plus", "x"), p.parse("{\"parent\":\"minecraft:twice/here\"}"));
            packs.put(new ResourceLocation("advancements_plus", "y"), p.parse("{\"parent\":\"minecraft:story/root\"}"));
            Map<String, ResourceLocation> renamed = PackAdvancements.renamed(known, packs);
            check("playtest advancements: a parent the family has under its namespace is that one",
                    new ResourceLocation("netherupdatebackport", "nether/obtain_ancient_debris").equals(renamed.get("minecraft:nether/obtain_ancient_debris"))
                    && new ResourceLocation("buzzybeesbackport", "husbandry/safely_harvest_honey").equals(renamed.get("minecraft:husbandry/safely_harvest_honey")),
                    renamed);
            check("playtest advancements: a pack's advancement of that id replaces the family's",
                    new ResourceLocation("netherupdatebackport", "nether/netherite_armor").equals(renamed.get("minecraft:nether/netherite_armor")), renamed);
            check("playtest advancements: vanilla's own, or one two namespaces have, stays", !renamed.containsKey("minecraft:story/root")
                    && !renamed.containsKey("minecraft:twice/here"), renamed);
        });
        then(1, "playtest: entries Core names for another mod", world -> {
            // Goat sounds are made while a backport is the active mod; forceName keeps Core's id with no prefix warning.
            ResourceLocation id = new ResourceLocation("backportcore", "entity.goat.ambient");
            net.minecraft.util.SoundEvent e = new net.minecraft.util.SoundEvent(id);
            com.exiledradio.backportcore.recipe.PackRecipes.forceName(e, id);
            check("playtest: forceName keeps the given namespace", id.equals(e.getRegistryName()), e.getRegistryName());
            net.minecraft.util.SoundEvent goat = net.minecraft.util.SoundEvent.REGISTRY.getObject(id);
            check("playtest: the goat's sound is registered as Core's, if the goat is in", goat == null || id.equals(goat.getRegistryName()),
                    goat == null ? "no goat" : goat.getRegistryName());
        });
        then(1, "playtest: campfire's old mods' tile ids", world -> {
            if (!com.exiledradio.backportcore.shared.campfire.CampfireContent.active()) {
                return;
            }
            // Registered straight in the tile registry, so FML's prefix check no longer warns for them.
            for (String mod : com.exiledradio.backportcore.shared.campfire.CampfireContent.OLD_MODS) {
                net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                tag.setString("id", mod + ":campfire");
                net.minecraft.tileentity.TileEntity t = net.minecraft.tileentity.TileEntity.create(world, tag);
                check("playtest: an old " + mod + ":campfire tile still loads", t != null, tag);
            }
        });
        then(1, "playtest advancements: missing parents drop as today's game does", world -> {
            // Advancements+: shoot_when_ready and squeaky_clean are not in the pack; their children and grandchildren drop
            ResourceLocation root = new ResourceLocation("minecraft", "story/root");
            ResourceLocation bad = new ResourceLocation("advancements_plus", "adventure_extras/bad_to_the_bone");
            ResourceLocation growth = new ResourceLocation("advancements_plus", "adventure_extras/manual_growth");
            ResourceLocation boney = new ResourceLocation("advancements_plus", "adventure_extras/boney_m");
            ResourceLocation squeak = new ResourceLocation("advancements_plus", "copper/squeakier_and_smaller");
            ResourceLocation ok = new ResourceLocation("advancements_plus", "fine");
            Map<ResourceLocation, ResourceLocation> parents = new HashMap<ResourceLocation, ResourceLocation>();
            parents.put(bad, new ResourceLocation("advancements_plus", "adventure_extras/shoot_when_ready"));
            parents.put(growth, bad);
            parents.put(boney, growth);
            parents.put(squeak, new ResourceLocation("advancements_plus", "copper/squeaky_clean"));
            parents.put(ok, root);
            List<ResourceLocation> known = Arrays.asList(root, bad, growth, boney, squeak, ok);
            List<ResourceLocation> orphans = PackAdvancements.orphans(known, parents);
            check("playtest advancements: a missing parent drops it and its descendants, sorted, once",
                    orphans.equals(Arrays.asList(bad, boney, growth, squeak)), orphans);
            check("playtest advancements: \"Couldn't load advancements: [...]\" lists ids as today's game does",
                    ("Couldn't load advancements: " + orphans).equals("Couldn't load advancements: [advancements_plus:adventure_extras/bad_to_the_bone, "
                    + "advancements_plus:adventure_extras/boney_m, advancements_plus:adventure_extras/manual_growth, advancements_plus:copper/squeakier_and_smaller]"),
                    orphans);
        });
    }
}
