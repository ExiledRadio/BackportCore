# Recipes and tags

New recipes for the crafting table, furnace, smoker, blast furnace, campfire, stonecutter and smithing table. It also
changes a vanilla recipe, removes two, and makes a tag.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/recipes-and-tags.zip)

## You need

Backport Core 1.9.2.
The smoker, blast furnace and stonecutter come from Village & Pillage Backport, the campfire from Village & Pillage or Nether
Update Backport. The smithing recipe needs Trails & Tales Backport, for its netherite upgrade template. Without these mods the recipes wait
unused.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

- Two sugar, two apples, or one of each make 3 cookies.
- One wool of any color makes 4 string.
- Ladders give 16. Golden hoes and leads can't be crafted.
- A bone works as a stick, because the pack adds it to the tag for sticks.

## Make it your own

Everything is in `config/backportcore/datapacks/MyRecipes/data/`.

| File | What it is |
|---|---|
| `myrecipes/recipe/*.json` | One recipe per file. Copy one and change the items. |
| `minecraft/recipe/ladder.json` | Same name as a vanilla recipe, so it replaces that one. |
| `myrecipes/backportcore/removed_recipes.json` | Recipes to remove, by id. |
| `myrecipes/tags/item/sweet.json` | A group of items. Recipes use it as `#myrecipes:sweet`. |
| `c/tags/item/rods/wooden.json` | Adds to a group other mods use too. Here: the Ore Dictionary's `stickWood`. |

Rename `myrecipes` to your own name, in the folder name and in every `myrecipes:` inside the files. Lower case only.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- `removed_recipes.json` is Backport Core's own. Newer Minecraft has no file for removing a recipe.
- Only the recipe you name goes. If another mod has its own recipe for the same item, remove that one too. (Nether Update Backport,
  for example, has a second one for the stone hoe: `netherupdatebackport:blackstone_stone_hoe`.)
- `c:` tags also fill 1.12.2's Ore Dictionary.
- For a smithing table without templates, use the older `"type": "minecraft:smithing"` and leave `template` out.
- Use today's item names (`minecraft:oak_planks`, not `minecraft:planks`).

---
Tested on Backport Core 1.9.5 with Village & Pillage Backport 2.11.2. [All examples](../README.md)
