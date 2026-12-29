// Trim materials and patterns of Trails & Tales Backport.
#modloaded trailsandtalesbackport

// addMaterial(id, item, color palette, text color). This one borrows the amethyst palette.
mods.backport.ArmorTrims.addMaterial("mypack:obsidian", <minecraft:obsidian>, "trailsandtalesbackport:amethyst", 0x2E1F47);
mods.backport.ArmorTrims.removeMaterial("trailsandtalesbackport:quartz");
