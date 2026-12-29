package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.enchantment.DataEnchantment;
import com.exiledradio.backportcore.enchantment.EnchantmentDef;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingEvent;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data pack enchantments (Phase 6b): Core's built-in pack and enchantment tags, two enchantments the self-test
 * resources add ({@code bcst_ench:zap}, {@code bcst_ench:unlisted}) and their effects, then a 1.21 global pack and a
 * world pack that change 1.12.2's enchantments, and the game back as it was once they are gone. With a copy of
 * VeinMiner Enchantment in {@code config/backportcore/datapacks/}, its enchantment too. Groups {@code datapacks} and
 * {@code enchantments}.
 */
public final class EnchantmentPackTests {

    private EnchantmentPackTests() {
    }

    private static File global() {
        return new File(PackRepository.globalFolder(), "bcst_dp_ench");
    }

    private static File world() {
        return new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcst_ench_world");
    }

    private static void write(File f, String text) throws IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    /** Today's vanilla file from Core's built-in pack, with some fields changed. */
    private static String builtin(String name, String... keyValues) throws IOException {
        try (InputStream in = EnchantmentPackTests.class.getResourceAsStream("/backportcore_data/enchantment/" + name + ".json")) {
            JsonObject o = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (int i = 0; i < keyValues.length; i += 2) {
                o.add(keyValues[i], new JsonParser().parse(keyValues[i + 1]));
            }
            return o.toString();
        }
    }

    private static void reload() {
        DataPacks.scanDropIns();
        Tags.filesChanged();
        ModernEnchantments.load(true);
    }

    private static ItemStack enchanted(ItemStack stack, Enchantment e, int level) {
        stack.addEnchantment(e, level);
        return stack;
    }

    public static void schedule() {
        then(1, "enchantments: patches and built-in pack", world -> {
            new EnchantmentData(Enchantments.SHARPNESS, 1); // P151's class may not have loaded yet
            for (String p : new String[] {"P150", "P151", "P152", "P153"}) {
                check("enchantments: " + p + " applied", "applied".equals(Asm.state(p)), Asm.state(p));
            }
            EnchantmentDef sharp = ModernEnchantments.definition(Enchantments.SHARPNESS);
            check("enchantments: the built-in pack has today's sharpness", sharp != null && sharp.maxLevel == 5 && sharp.weight == 10, sharp);
            check("enchantments: sweeping_edge is 1.12.2's sweeping", ModernEnchantments.resolve("minecraft:sweeping_edge") == Enchantments.SWEEPING
                    && "minecraft:sweeping_edge".equals(ModernEnchantments.modernId(Enchantments.SWEEPING)), "");
            check("enchantments: no pack changes nothing", ModernEnchantments.changedCount() == 0
                    && Enchantments.SHARPNESS.getMaxLevel() == 5 && new EnchantmentData(Enchantments.SHARPNESS, 1).itemWeight == 10
                    && Enchantments.PROTECTION.calcModifierDamage(2, DamageSource.GENERIC) == 2
                    && Enchantments.MENDING.isTreasureEnchantment(), ModernEnchantments.describeChanges());
            check("enchantments: tags", Tags.enchantment("minecraft:exclusive_set/armor").contains(Enchantments.PROTECTION)
                    && Tags.enchantment("minecraft:in_enchanting_table").contains(Enchantments.SHARPNESS)
                    && !Tags.enchantment("minecraft:in_enchanting_table").contains(Enchantments.MENDING)
                    && Tags.enchantment("minecraft:exclusive_set/damage").contains(Enchantments.SMITE), "");
        });
        then(1, "enchantments: a jar's new enchantments", world -> {
            Enchantment zap = ModernEnchantments.resolve("bcst_ench:zap");
            Enchantment unlisted = ModernEnchantments.resolve("bcst_ench:unlisted");
            if (!check("enchantments: new enchantments register", zap instanceof DataEnchantment && unlisted instanceof DataEnchantment,
                    zap + " " + unlisted)) {
                return;
            }
            ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
            check("enchantments: values from the file", zap.getMaxLevel() == 3 && zap.getMinEnchantability(2) == 11
                    && zap.getMaxEnchantability(2) == 61 && zap.getRarity() == Enchantment.Rarity.UNCOMMON
                    && new EnchantmentData(zap, 1).itemWeight == 7, zap.getMaxLevel() + " " + zap.getMinEnchantability(2));
            check("enchantments: supported items", zap.canApply(pick) && !zap.canApply(new ItemStack(Items.DIAMOND_SWORD))
                    && unlisted.canApply(new ItemStack(Items.STICK)), "");
            check("enchantments: exclusive set", !zap.isCompatibleWith(Enchantments.FORTUNE) && !Enchantments.FORTUNE.isCompatibleWith(zap)
                    && zap.isCompatibleWith(Enchantments.EFFICIENCY), "");
            check("enchantments: a new one is off the table until in_enchanting_table has it", zap.isTreasureEnchantment(), "");
            check("enchantments: name from the description's fallback", "Zap II".equals(zap.getTranslatedName(2))
                    && "Unlisted".equals(unlisted.getTranslatedName(1)), zap.getTranslatedName(2) + " / " + unlisted.getTranslatedName(1));
            check("enchantments: damage effect", Math.abs(zap.calcDamageByCreature(2, EnumCreatureAttribute.UNDEFINED) - 3.0F) < 1.0E-4F,
                    zap.calcDamageByCreature(2, EnumCreatureAttribute.UNDEFINED));
            check("enchantments: protection effect with a damage tag", zap.calcModifierDamage(1, DamageSource.IN_FIRE) == 4
                    && zap.calcModifierDamage(1, DamageSource.GENERIC) == 0, "");
            ItemStack worn = enchanted(new ItemStack(Items.DIAMOND_PICKAXE), zap, 1);
            worn.setItemDamage(3);
            check("enchantments: item_damage effect (P153)", !worn.attemptDamageItem(5, new Random(1L), null) && worn.getItemDamage() == 3,
                    worn.getItemDamage());
            List<String> notes = ModernEnchantments.notes();
            check("enchantments: an effect 1.12.2 cannot do is noted", notes.toString().contains("bcst_ench:zap: effect crossbow_charge_time"), notes);
            File seen = new File(net.minecraftforge.fml.common.Loader.instance().getConfigDir(), "backportcore/data_enchantments.txt");
            String seenText = seen.isFile() ? new String(Files.readAllBytes(seen.toPath()), StandardCharsets.UTF_8) : "";
            check("enchantments: remembered for worlds", seenText.contains("bcst_ench:zap 3"), seen);
            // A placeholder keeps the numeric id of an enchantment whose pack went: seeded now, checked on the next start.
            Enchantment gone = ModernEnchantments.resolve("bcst_ench:gone");
            if (!seenText.contains("bcst_ench:gone")) {
                Files.write(seen.toPath(), (seenText + "bcst_ench:gone 2\n").getBytes(StandardCharsets.UTF_8));
            }
            check("enchantments: a removed pack's enchantment is a placeholder", !seenText.contains("bcst_ench:gone")
                    || gone instanceof DataEnchantment && ((DataEnchantment) gone).isPlaceholder() && gone.getMaxLevel() == 2
                    && !gone.canApply(new ItemStack(Items.DIAMOND_PICKAXE)) && gone.isTreasureEnchantment(), gone);
        });
        then(1, "enchantments: effects on entities", world -> {
            Enchantment zap = ModernEnchantments.resolve("bcst_ench:zap");
            if (zap == null) {
                return;
            }
            EntityZombie zombie = new EntityZombie(world);
            zombie.setPosition(world.getSpawnPoint().getX() + 0.5D, 120.0D, world.getSpawnPoint().getZ() + 0.5D);
            ItemStack pick = enchanted(new ItemStack(Items.DIAMOND_PICKAXE), zap, 2);
            zombie.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, pick);
            double before = zombie.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue();
            MinecraftForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(zombie, EntityEquipmentSlot.MAINHAND, ItemStack.EMPTY, pick));
            double with = zombie.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue();
            MinecraftForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(zombie, EntityEquipmentSlot.MAINHAND, pick, ItemStack.EMPTY));
            double after = zombie.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue();
            check("enchantments: attributes on equip, gone on unequip", Math.abs(with - before - 0.2D) < 1.0E-6D && Math.abs(after - before) < 1.0E-6D,
                    before + " " + with + " " + after);
            zombie.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, pick);
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingUpdateEvent(zombie));
            check("enchantments: tick effect runs a pack's function", zombie.getTags().contains("bcst_zapped"), zombie.getTags());
            EntityPig pig = new EntityPig(world);
            pig.setPosition(zombie.posX + 1.0D, zombie.posY, zombie.posZ);
            pig.attackEntityFrom(DamageSource.causeMobDamage(zombie), 1.0F);
            check("enchantments: post_attack effect on the victim", pig.isPotionActive(MobEffects.SLOWNESS)
                    && pig.getActivePotionEffect(MobEffects.SLOWNESS).getAmplifier() == 1, pig.getActivePotionEffects());
            zombie.setDead();
            pig.setDead();
        });
        then(1, "enchantments: packs change 1.12.2's", world -> {
            File g = global();
            write(new File(g, "pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"enchantments\"}}");
            write(new File(g, "data/minecraft/enchantment/sharpness.json"), builtin("sharpness", "max_level", "10", "weight", "3"));
            write(new File(g, "data/minecraft/enchantment/protection.json"), builtin("protection", "effects",
                    "{\"minecraft:damage_protection\":[{\"effect\":{\"type\":\"minecraft:add\",\"value\":{\"type\":\"minecraft:linear\",\"base\":3,\"per_level_above_first\":3}}}]}"));
            write(new File(g, "data/minecraft/enchantment/efficiency.json"), builtin("efficiency", "supported_items", "\"minecraft:stick\""));
            write(new File(g, "data/minecraft/enchantment/knockback.json"), builtin("knockback", "anvil_cost", "8"));
            write(new File(g, "data/minecraft/enchantment/fire_aspect.json"), builtin("fire_aspect", "slots", "[\"offhand\"]"));
            write(new File(g, "data/minecraft/tags/enchantment/in_enchanting_table.json"), "{\"values\":[\"minecraft:mending\",\"bcst_ench:zap\"]}");
            write(new File(g, "data/minecraft/tags/enchantment/exclusive_set/mining.json"), "{\"values\":[\"minecraft:efficiency\"]}");
            reload();
            Enchantment zap = ModernEnchantments.resolve("bcst_ench:zap");
            check("enchantments: max level and weight", Enchantments.SHARPNESS.getMaxLevel() == 10
                    && new EnchantmentData(Enchantments.SHARPNESS, 1).itemWeight == 3
                    && Enchantments.SHARPNESS.getMinEnchantability(2) == 12, ModernEnchantments.describeChanges());
            check("enchantments: protection effect replaced", Enchantments.PROTECTION.calcModifierDamage(2, DamageSource.GENERIC) == 6,
                    Enchantments.PROTECTION.calcModifierDamage(2, DamageSource.GENERIC));
            check("enchantments: supported items", Enchantments.EFFICIENCY.canApply(new ItemStack(Items.STICK))
                    && !Enchantments.EFFICIENCY.canApply(new ItemStack(Items.DIAMOND_PICKAXE)), "");
            check("enchantments: anvil cost as rarity, weight kept", Enchantments.KNOCKBACK.getRarity() == Enchantment.Rarity.VERY_RARE
                    && new EnchantmentData(Enchantments.KNOCKBACK, 1).itemWeight == 5, Enchantments.KNOCKBACK.getRarity());
            check("enchantments: in_enchanting_table decides treasure", !Enchantments.MENDING.isTreasureEnchantment()
                    && Enchantments.FROST_WALKER.isTreasureEnchantment() && zap != null && !zap.isTreasureEnchantment(), "");
            boolean offered = false;
            for (EnchantmentData d : EnchantmentHelper.getEnchantmentDatas(30, new ItemStack(Items.DIAMOND_PICKAXE), false)) {
                offered |= d.enchantment == zap;
            }
            check("enchantments: the enchanting table offers a pack's enchantment", offered, "");
            check("enchantments: an exclusive set tag a pack adds to", !Enchantments.FORTUNE.isCompatibleWith(Enchantments.EFFICIENCY)
                    && zap != null && !zap.isCompatibleWith(Enchantments.EFFICIENCY), "");
            EntityZombie zombie = new EntityZombie(world);
            ItemStack sword = enchanted(new ItemStack(Items.DIAMOND_SWORD), Enchantments.FIRE_ASPECT, 2);
            zombie.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, sword);
            int inMain = EnchantmentHelper.getMaxEnchantmentLevel(Enchantments.FIRE_ASPECT, zombie);
            zombie.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, ItemStack.EMPTY);
            zombie.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, sword);
            int inOff = EnchantmentHelper.getMaxEnchantmentLevel(Enchantments.FIRE_ASPECT, zombie);
            check("enchantments: slots", inMain == 0 && inOff == 2, inMain + " " + inOff);
            zombie.setDead();
            File w = world();
            write(new File(w, "pack.mcmeta"), "{\"pack\":{\"pack_format\":61}}");
            write(new File(w, "data/minecraft/enchantment/sharpness.json"), builtin("sharpness", "max_level", "7"));
            reload();
            check("enchantments: a world pack's file is above the global one", Enchantments.SHARPNESS.getMaxLevel() == 7,
                    Enchantments.SHARPNESS.getMaxLevel());
        });
        then(1, "enchantments: real pack", world -> {
            Enchantment vein = ModernEnchantments.resolve("veinminer-enchantment:veinminer");
            boolean installed = false;
            for (PackRepository.Pack p : PackRepository.globalPacks()) {
                installed |= p.file.getName().toLowerCase(java.util.Locale.ROOT).contains("veinminer");
            }
            check("enchantments: VeinMiner Enchantment (when installed)", !installed || vein instanceof DataEnchantment
                    && vein.getMaxLevel() == 1 && vein.canApply(new ItemStack(Items.IRON_PICKAXE)) && !vein.isTreasureEnchantment()
                    && Tags.enchantment("minecraft:tradeable").contains(vein)
                    && ModernEnchantments.hasComponent("tick"), installed ? String.valueOf(vein) : "not installed");
        });
        then(1, "enchantments: cleanup", world -> {
            deleteTree(global());
            deleteTree(world());
            reload();
            check("enchantments: the game is back without the packs", ModernEnchantments.changedCount() == 0
                    && Enchantments.SHARPNESS.getMaxLevel() == 5 && Enchantments.PROTECTION.calcModifierDamage(2, DamageSource.GENERIC) == 2
                    && Enchantments.EFFICIENCY.canApply(new ItemStack(Items.DIAMOND_PICKAXE)) && Enchantments.MENDING.isTreasureEnchantment()
                    && Enchantments.KNOCKBACK.getRarity() == Enchantment.Rarity.UNCOMMON, ModernEnchantments.describeChanges());
        });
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
