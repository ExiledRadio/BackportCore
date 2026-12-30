# A resource pack in the new layout

Teal bricks, a green apple, and a clock that is a flat sundial in the inventory and a 3D one in the hand. The files are laid out
as in Minecraft 1.21.5.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/resource-pack.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `resourcepacks` folder into your game folder (the one with `mods` in it). Then start the game, open
Options > Resource Packs and turn on **MyLook**.

## See that it works

Hold a clock, an apple and a brick block.

## Make it your own

| File in `resourcepacks/MyLook/assets/` | What it is |
|---|---|
| `minecraft/textures/block/*.png`, `minecraft/textures/item/*.png` | Pictures, under today's names. |
| `minecraft/items/clock.json` | Picks a model by where the item is shown. |
| `mylook/models/item/*.json` | The two models. `sundial_3d.json` is made of boxes, as Blockbench saves them. |

After you change a file, press F3 + T.

## Different from newer Minecraft

- Core reads the old layout, the new one, and everything between. You can use many of today's packs as they are.
- Pictures for blocks 1.12.2 doesn't have are used when a backport adds the block. `deepslate_bricks.png` here is for Caves & Cliffs
  Backport.

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
