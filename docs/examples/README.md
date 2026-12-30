# Examples

Small, complete examples of what you can add to Minecraft 1.12.2 with Backport Core. Each one works as it is. Download it, see it work,
then change it into your own.

**New here?** Pick a row, press **zip**, unzip it into your game folder (the one with `mods` in it), and start the game. Each example's
page says what to look for and which files to change.

Almost none of this needs code. Backport Core reads data packs and resource packs in the format of today's Minecraft, so guides and
generators for new versions work here too, such as the ones on [misode.github.io](https://misode.github.io/).

## For packs: no code

| I want to... | Example | Also needs | |
|---|---|---|---|
| add, change or remove recipes, and make tags | [recipes-and-tags](recipes-and-tags/) | | [zip](zips/recipes-and-tags.zip) |
| make an item with its own name, picture and powers | [custom-items](custom-items/) | | [zip](zips/custom-items.zip) |
| add an enchantment | [enchantment](enchantment/) | | [zip](zips/enchantment.zip) |
| add a structure that generates in the world | [structure](structure/) | | [zip](zips/structure.zip) |
| add a big structure made of several pieces | [jigsaw-structure](jigsaw-structure/) | | [zip](zips/jigsaw-structure.zip) |
| add a dimension, a biome or a world type | [dimension-and-biome](dimension-and-biome/) | | [zip](zips/dimension-and-biome.zip) |
| change what mobs, blocks and chests drop | [loot-tables](loot-tables/) | | [zip](zips/loot-tables.zip) |
| add to loot and keep the rest | [loot-modifiers](loot-modifiers/) | | [zip](zips/loot-modifiers.zip) |
| add advancements with rewards | [advancements](advancements/) | | [zip](zips/advancements.zip) |
| run commands from files | [functions](functions/) | | [zip](zips/functions.zip) |
| make a menu with buttons and text boxes | [dialog](dialog/) | | [zip](zips/dialog.zip) |
| add a music disc | [music-disc](music-disc/) | | [zip](zips/music-disc.zip) |
| add an armor trim | [armor-trim](armor-trim/) | Trails & Tales Backport | [zip](zips/armor-trim.zip) |
| add a painting | [painting](painting/) | Tricky Trials Backport | [zip](zips/painting.zip) |
| add a banner pattern | [banner-pattern](banner-pattern/) | Village & Pillage Backport | [zip](zips/banner-pattern.zip) |
| give cows, wolves and others a new look | [mob-variants](mob-variants/) | Tricky Trials and Trails & Tales Backport | [zip](zips/mob-variants.zip) |
| change what villagers sell | [villager-trades](villager-trades/) | Village & Pillage Backport | [zip](zips/villager-trades.zip) |
| put my own mobs in trial spawners | [trial-spawner](trial-spawner/) | Tricky Trials Backport | [zip](zips/trial-spawner.zip) |
| choose which blocks hold water | [waterlogging-tags](waterlogging-tags/) | | [zip](zips/waterlogging-tags.zip) |
| put lava and other liquids in blocks | [liquids-in-blocks](liquids-in-blocks/) | | [zip](zips/liquids-in-blocks.zip) |
| change pictures and models | [resource-pack](resource-pack/) | | [zip](zips/resource-pack.zip) |
| put an effect over the whole screen | [screen-effect](screen-effect/) | | [zip](zips/screen-effect.zip) |

## For modpacks

| I want to... | Example | Also needs | |
|---|---|---|---|
| change the backports' recipes, trades and more with scripts | [crafttweaker](crafttweaker/) | CraftTweaker | [zip](zips/crafttweaker.zip) |
| choose the menu's look, turn off structures and commands, set how common biomes are | [modpack-settings](modpack-settings/) | | [zip](zips/modpack-settings.zip) |
| have my own picture behind the main menu | [title-panorama](title-panorama/) | | [zip](zips/title-panorama.zip) |

## For mods: Java

| I want to... | Example | Also needs | |
|---|---|---|---|
| use Backport Core from my mod | [example-mod](example-mod/) | Java 8 | [zip](zips/example-mod.zip) |

It is one small mod with a class for each: walls, waterlogging, block shapes, copper-like aging, game events, attributes, smithing,
trades, loot, player data, tags, creative tab order.

## Good to know

- **Where packs go.** `config/backportcore/datapacks/` holds data packs for every world, as folders or zips. For one world only, use
  `saves/<world>/datapacks/`. A mod can carry the same files in its jar, under `data/`.
- **After a change**, restart the game. Pictures, sounds and names only need F3 + T.
- **It doesn't work?** Run `/datapack report`. It writes `backportcore/datapack-report.txt`, which lists every file and
  whether the game reads it. `logs/debug.log` names what was skipped.
- **Names** of folders and files inside `data/` and `assets/` are lower case, with no spaces. Rename our `my...` names, so two packs don't use the same one.
- **Item and block names** in packs are today's (`minecraft:oak_planks`). Commands in chat and CraftTweaker use 1.12.2's.
- Use several examples at once if you like. They don't get in each other's way.
- **Tested.** Every example was tried in the game on Backport Core 1.9.5 with the backports of December 2026, on Forge. A page says so where a part wasn't tried.

What a pack can't do: add a whole new block, item or mob. That needs a mod.

## More

[Data packs](../DATA_PACKS.md) · [Resource packs](../RESOURCE_PACKS.md) · [CraftTweaker](../CRAFTTWEAKER.md) ·
[Porting structures](../PORTING_STRUCTURES.md) · [Java API](../API.md) · [Something is wrong](../TROUBLESHOOTING.md)

The examples have the same [MIT license](../../LICENSE) as Backport Core: use and change them in your own packs and mods.
