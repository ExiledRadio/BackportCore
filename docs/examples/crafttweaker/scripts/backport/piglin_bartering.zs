// Needs LootTweaker too. Nether Update Backport's bartering is a loot table.
#modloaded netherupdatebackport loottweaker
import loottweaker.LootTweaker;

val barter = LootTweaker.getTable("netherupdatebackport:gameplay/piglin_bartering").getPool("barter");
barter.addItemEntry(<minecraft:diamond>, 20);
