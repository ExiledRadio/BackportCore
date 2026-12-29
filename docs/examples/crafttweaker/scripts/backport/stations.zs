// Stonecutter, smoker, blast furnace, campfire, fletching table, composter.
// add(output, input)   remove(output)   remove(output, input)   removeAll()
#modloaded villagerbackport

mods.backport.Stonecutter.add(<minecraft:sand> * 2, <minecraft:gravel>);
mods.backport.Stonecutter.remove(<minecraft:stone_brick_stairs>);

mods.backport.Smoker.add(<minecraft:sugar> * 2, <minecraft:reeds>);
mods.backport.Smoker.remove(<minecraft:cooked_chicken>);

mods.backport.BlastFurnace.add(<minecraft:glass>, <minecraft:sand>);
mods.backport.BlastFurnace.remove(<minecraft:gold_ingot>);

mods.backport.Campfire.add(<minecraft:sugar> * 2, <minecraft:reeds>);
mods.backport.Campfire.remove(<minecraft:baked_potato>, <minecraft:potato>);

// The fletching table's Saw tab
mods.backport.Fletching.add(<minecraft:ladder> * 2, <minecraft:planks>);

// The fletching table's Arrows tab: output, tip, shaft, feather (the feather can be left out)
mods.backport.FletchingArrows.add(<minecraft:arrow> * 12, <minecraft:flint>, <ore:stickWood>, <minecraft:feather>);
mods.backport.FletchingArrows.remove(<minecraft:spectral_arrow>);

// input, chance from 0 to 1 that one item raises the level
mods.backport.Composter.add(<minecraft:rotten_flesh>, 0.5);
mods.backport.Composter.remove(<minecraft:wheat_seeds>);
