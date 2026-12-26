# CraftTweaker

**Ready-made scripts:** [crafttweaker](examples/crafttweaker/).

CraftTweaker 4.1 (1.12.2) can change the backports' own recipe lists through `mods.backport.*`. Crafting, furnace,
ore dictionary and brewing recipes already work through CraftTweaker's own handlers.

Each handler has `add`, `remove` and `removeAll`. A remove takes out matching recipes and anything added before it.
Anything added after a remove stays, so `removeAll()` then `add(...)` leaves only your recipes. Item counts in a
remove don't matter.

Changes apply in CraftTweaker's post-init, with its other late changes, and show in `crafttweaker.log`. Armor
trims, the loom, copper waxing and raw ore machines apply as the script runs instead. Put the same scripts on the
server and every client, as with any CraftTweaker script.

To see what a system does now, run `/backporttweaks` (operators). With no arguments it lists the systems and the
mods that apply them.

```
/backporttweaks stonecutter minecraft:stone
/backporttweaks smoker minecraft:beef
/backporttweaks villagertrades minecraft:farmer/farmer 1
/backporttweaks wanderingtrader special
```

## Stonecutter, fletching table, smoker, blast furnace, campfire

`mods.backport.Stonecutter`, `Fletching`, `Smoker`, `BlastFurnace` and `Campfire` all work the same way.

```zenscript
// add(output, input)
mods.backport.Stonecutter.add(<minecraft:stone_slab:5> * 2, <minecraft:cobblestone>);
mods.backport.Smoker.add(<minecraft:leather>, <minecraft:rotten_flesh>);
mods.backport.Campfire.add(<minecraft:cooked_porkchop>, <minecraft:rotten_flesh>);

// remove(output) or remove(output, input)
mods.backport.Stonecutter.remove(<minecraft:stone_brick_stairs>);
mods.backport.BlastFurnace.remove(<minecraft:gold_ingot>);
mods.backport.Campfire.remove(<minecraft:baked_potato>, <minecraft:potato>);

mods.backport.Fletching.removeAll();
```

- Stonecutter and fletching table: one input can have many outputs. An added cut joins the list.
- Smoker and blast furnace: an added recipe doesn't need a furnace recipe. A removed one still works in a furnace.
  Experience is what the furnace gives for that output.
- Campfire covers every campfire and the soul campfire.

`Fletching` is the fletching table's Saw tab. Its Arrows tab is `FletchingArrows`, below.

## Fletching table arrows

Village & Pillage Backport's fletching table, Arrows tab. A recipe is a tip, a shaft and an optional feather. An
ingredient's amount is how many it takes.

```zenscript
// add(output, tip, shaft) or add(output, tip, shaft, feather)
mods.backport.FletchingArrows.add(<minecraft:arrow> * 12, <minecraft:flint>, <ore:stickWood>, <minecraft:feather>);
mods.backport.FletchingArrows.add(<minecraft:spectral_arrow> * 4, <minecraft:glowstone_dust>, <minecraft:arrow> * 4);

// remove(output) or remove(output, tip)
mods.backport.FletchingArrows.remove(<minecraft:spectral_arrow>);
mods.backport.FletchingArrows.remove(<minecraft:tipped_arrow>);

mods.backport.FletchingArrows.removeAll();
```

- An added recipe wins over the table's own for the same inputs.
- Tipped arrows are one rule for every potion. Removing `<minecraft:tipped_arrow>` turns it off.

## Composter

```zenscript
// add(input, chance): the chance from 0 to 1 that one item raises the level
mods.backport.Composter.add(<minecraft:rotten_flesh>, 0.5);
mods.backport.Composter.add(<ore:treeLeaves>, 0.3);

mods.backport.Composter.remove(<minecraft:wheat_seeds>);
mods.backport.Composter.removeAll();
```

An added item replaces its old chance.

## Smithing

The smithing table's upgrades, from Village & Pillage, Nether Update or Trails & Tales Backport.

```zenscript
// add(output, base, addition); no addition means any netherite ingot
mods.backport.Smithing.add(<minecraft:golden_sword>, <minecraft:iron_sword>, <minecraft:gold_block>);
mods.backport.Smithing.add(<mymod:netherite_hammer>, <mymod:diamond_hammer>);

// remove(output) or remove(output, base)
mods.backport.Smithing.remove(<futuremc:netherite_sword>);
mods.backport.Smithing.removeAll();
```

The result keeps the base item's NBT. With the 1.20 table, the upgrade also takes a netherite upgrade template.
Future MC's own `mods.futuremc.SmithingTable` recipes are still picked up.

## Villager trades

`mods.backport.VillagerTrades`, for careers with a 1.14 trade table (vanilla's, and any a backport adds). A
career is `"profession/career"`. Levels are 1 (novice) to 5 (master). Each level draws two trades from its pool.

```zenscript
// add(career, level, output, input [, input2] [, maxUses = 12])
mods.backport.VillagerTrades.add("minecraft:farmer/farmer", 1, <minecraft:diamond>, <minecraft:emerald> * 5);
mods.backport.VillagerTrades.add("minecraft:smith/armor", 3, <minecraft:chainmail_chestplate>,
                                 <minecraft:emerald> * 9, <minecraft:iron_ingot> * 4, 4);

// remove(career, level, output [, input]); "*" for every career, 0 for every level
mods.backport.VillagerTrades.remove("minecraft:farmer/farmer", 1, <minecraft:bread>);
mods.backport.VillagerTrades.remove("*", 0, <minecraft:emerald>, <minecraft:wheat>);

// removeAll(career [, level])
mods.backport.VillagerTrades.removeAll("minecraft:librarian/librarian", 5);
```

A removed trade stays in the pool but is never offered, so the villager draws another. To buy something from the
player, make the output emeralds. Prices, stock and villager experience follow the mod's pricing, as for its own
trades. Run `/backporttweaks villagertrades` for the career names.

## Wandering trader

`mods.backport.WanderingTrader` has three pools: `"buying"` (two picked, 1.21 and later), `"special"` and
`"ordinary"`.

```zenscript
// add(pool, output, input [, input2] [, maxUses = 12])
mods.backport.WanderingTrader.add("ordinary", <minecraft:nether_star>, <minecraft:emerald> * 64, <minecraft:diamond>, 1);

// remove(output [, input]) from every pool
mods.backport.WanderingTrader.remove(<minecraft:dirt:2>);

// removeAll([pool])
mods.backport.WanderingTrader.removeAll("special");
```

## Water colors

`mods.backport.WaterColors`, from Update Aquatic Backport 1.3.2: a biome's water color and underwater fog color.
A biome is its id, or `"modid:*"` for every biome of a mod. Colors are `0xRRGGBB`.

```zenscript
// set(biome, water) or set(biome, water, fog)
mods.backport.WaterColors.set("biomesoplenty:bayou", 0x4C6559, 0x232317);
mods.backport.WaterColors.set("biomesoplenty:*", 0x3F76E4);

// setFog(biome, fog)
mods.backport.WaterColors.setFog("minecraft:river", 0x0A0A40);
```

- Order: scripts, then the `water.colorOverrides` config list (same `biome=water,fog` form), then the mod's 1.14
  colors and Biomes O' Plenty's (modern BoP's, with BoP loaded), then a color made from the biome's own 1.12.2
  tint. A biome's own entry wins over its mod's `*`.
- A color left out keeps what the biome would have had.
- Needs the Biome Water Colors setting on. Colors apply as the script runs; put the script on the server and every
  client.

![Four biomes with loud water colors, blending at their borders, and the yellow underwater fog](images/water-color-overrides.png)

The same colors as a script:

```zenscript
mods.backport.WaterColors.set("minecraft:plains", 0xF2D21B, 0x3D3005);
mods.backport.WaterColors.set("minecraft:river", 0xD3262B, 0x3A0709);
mods.backport.WaterColors.set("minecraft:ocean", 0x8A2BE2, 0x1F0A3D);
mods.backport.WaterColors.set("minecraft:swampland", 0x5BE33A, 0x0E3A08);
```

## Loot tables

These are loot tables, so use LootTweaker.

| What | Table |
|---|---|
| Piglin bartering | `netherupdatebackport:gameplay/piglin_bartering`, pool `barter` |
| Brushing suspicious sand and gravel | `trailsandtalesbackport:archaeology/*` |
| Sniffer digging | `trailsandtalesbackport:gameplay/sniffer_digging` |
| Brushing an armadillo, armadillo shedding | `trailsandtalesbackport:brush/armadillo`, `trailsandtalesbackport:gameplay/armadillo_shed` |
| Trial chamber chests, vaults, dispensers and pots | `trickytrialsbackport:chambers/*` |
| Backport mobs' drops | `<modid>:entities/*` |

```zenscript
import loottweaker.vanilla.loot.LootTables;

val barter = LootTables.getTable("netherupdatebackport:gameplay/piglin_bartering").getPool("barter");
barter.removeEntry("gravel_16");
barter.addItemEntry(<minecraft:gold_nugget>, 20);
```

Trial spawner mobs come from Tricky Trials Backport's pack files, not scripts.

## Armor trims

`mods.backport.ArmorTrims`: the trim patterns and materials from Trails & Tales and Tricky Trials Backport. An id
is `modid:name`. Run `/backporttweaks armortrims` for the ones there are.

```zenscript
// addMaterial(id, item, palette, color)
mods.backport.ArmorTrims.addMaterial("mypack:obsidian", <minecraft:obsidian>, "mypack:obsidian", 0x2E1F47);
mods.backport.ArmorTrims.removeMaterial("trailsandtalesbackport:quartz");

// addPattern(id, template)
mods.backport.ArmorTrims.addPattern("mypack:zigzag", <mypack:zigzag_template>);
mods.backport.ArmorTrims.removePattern("trickytrialsbackport:bolt");
```

- A material's palette is `<ns>:textures/trims/color_palettes/<path>.png`, 8x1 like 1.20's. An existing one works,
  such as `trailsandtalesbackport:amethyst`.
- A pattern's textures are `<ns>:textures/trims/models/armor/<path>.png` and `<path>_leggings.png`, grayscale like
  1.20's. The template is any item.
- New textures and the names (`trim_material.<ns>.<path>`, `trim_pattern.<ns>.<path>`) come from a resource pack.
- Changes apply as the script runs. A removed one no longer trims, and armor already trimmed with it shows no trim.
- Adding an id that exists replaces it. The first material whose item matches wins.

## Loom

`mods.backport.Loom`: the banner patterns Village & Pillage Backport's loom offers. A pattern is its 1.12.2 name
(`creeper`, `stripe_top`) or its short name (`cre`, `ts`), other mods' patterns included.

```zenscript
// add(pattern) puts it in the free list; add(pattern, item) needs that item in the pattern slot
mods.backport.Loom.add("creeper");
mods.backport.Loom.add("bricks", <minecraft:brick>);

mods.backport.Loom.remove("mojang");
mods.backport.Loom.removeAll();
```

- An added pattern replaces its old place: `add("creeper")` makes the creeper free.
- The item isn't used up, as with a banner pattern item.
- Run `/backporttweaks loom` for the list in order.

## Copper waxing

`mods.backport.CopperWax`: what waxes Caves & Cliffs Backport's copper by hand or from a dispenser, besides the
config's `copper.waxItems` and items with the ore name `honeycomb`.

```zenscript
mods.backport.CopperWax.add(<minecraft:slime_ball>);
mods.backport.CopperWax.remove(<buzzybeesbackport:honeycomb>);
mods.backport.CopperWax.removeAll();
```

Crafting recipes that take honeycomb are CraftTweaker's own `recipes` handler.

## Raw ores in other mods' machines

`mods.backport.RawOreMachines`: Caves & Cliffs Backport's raw ore recipes in other mods' ore machines
(`deepslate.rawOreMachineYield`). They are added in post-init, after most machines' own CraftTweaker changes, so
remove them here, not with the machine's handler. A machine is its mod id: `thermalexpansion`,
`thermalfoundation`, `mekanism`, `immersiveengineering`, `nuclearcraft`, `techreborn` or `enderio`.

```zenscript
// remove(rawOre) in every machine, or remove(rawOre, mod)
mods.backport.RawOreMachines.remove(<cavesandcliffsbackport:raw_tin>);
mods.backport.RawOreMachines.remove(<cavesandcliffsbackport:raw_osmium>, "mekanism");

// removeAll() or removeAll(mod)
mods.backport.RawOreMachines.removeAll("enderio");
```

- A machine with no raw ore recipe of ours still takes the raw ore through its ore names (`oreTin`), at the ore's
  yield. To stop that, add the ore name or `*` to the config's `deepslate.rawOreOreNames`.
- To add a raw ore recipe of your own, use the machine's handler.
- Run `/backporttweaks raworemachines` (after a world loads) for what each machine got and what scripts took out.
