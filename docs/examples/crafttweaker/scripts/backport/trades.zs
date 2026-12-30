// Villagers and the wandering trader of Village & Pillage Backport.
// A level draws two trades from its pool, so not every villager offers yours.
#modloaded villagerbackport

// add(career, level, output, input [, input2] [, most uses])
mods.backport.VillagerTrades.add("minecraft:farmer/farmer", 1, <minecraft:diamond>, <minecraft:emerald> * 5);
mods.backport.VillagerTrades.add("minecraft:smith/armor", 3, <minecraft:chainmail_chestplate>, <minecraft:emerald> * 9, <minecraft:iron_ingot> * 4, 4);

// remove(career, level, output [, input])   "*" is every career, 0 is every level
mods.backport.VillagerTrades.remove("minecraft:farmer/farmer", 1, <minecraft:bread>);

// pools: "buying", "special", "ordinary"
mods.backport.WanderingTrader.add("ordinary", <minecraft:nether_star>, <minecraft:emerald> * 64, <minecraft:diamond>, 1);
mods.backport.WanderingTrader.remove(<minecraft:dirt:2>);
