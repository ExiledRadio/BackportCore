package com.example.backportexample;

import com.exiledradio.backportcore.loot.LootModifiers;
import com.exiledradio.backportcore.loot.ModernConditions;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;

/**
 * Changes what other loot gives, without replacing its table.
 * The same can be done with files: see data/backportexample/loot_modifiers/ in this mod's resources.
 */
public final class ExampleLoot {

    private ExampleLoot() {
    }

    public static void register() {
        // Every zombie drops 1 to 2 marble.
        LootModifiers.register(new ResourceLocation(ExampleMod.MOD_ID, "zombie_marble"), LootTableList.ENTITIES_ZOMBIE,
                (stacks, context) -> {
                    stacks.add(new ItemStack(ExampleBlocks.marble, 1 + context.random().nextInt(2)));
                    return stacks;
                });

        // Coal ore mined with a golden pickaxe gives 2 to 3 torches too. Block tables are named <mod>:blocks/<block>.
        LootModifiers.register(new ResourceLocation(ExampleMod.MOD_ID, "coal_torches"),
                new LootCondition[] {new ModernConditions.TableId("minecraft:blocks/coal_ore")},
                (stacks, context) -> {
                    if (context.tool().getItem() == Items.GOLDEN_PICKAXE) {
                        stacks.add(new ItemStack(net.minecraft.init.Blocks.TORCH, 2 + context.random().nextInt(2)));
                    }
                    return stacks;
                });

        // The short way, for one item with a chance.
        LootModifiers.register(new ResourceLocation(ExampleMod.MOD_ID, "dungeon_boots"), LootTableList.CHESTS_SIMPLE_DUNGEON,
                LootModifiers.addItem(new ItemStack(Items.IRON_BOOTS), new RandomValueRange(1), 0.5F));
    }
}
