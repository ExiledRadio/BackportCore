# A banner pattern

Mountains for banners and shields, in the loom without any pattern item.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/banner-pattern.zip)

## You need

Backport Core 1.9.2. Village & Pillage Backport, for its loom.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyBanners**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

Put a banner and a dye in a loom and scroll to the end of the patterns. Or place a finished one:
`/setblock ~ ~ ~ standing_banner 0 replace {Base:15,Patterns:[{Pattern:"mybanners:mountain",Color:4}]}`

## Make it your own

- Banner picture: `resourcepacks/MyBanners/assets/mybanners/textures/entity/banner/mountain.png`, 64 x 64. White parts take the dye's
  color. The front is the 20 x 40 area starting at pixel 1,1.
- Shield picture: the same name in `entity/shield/`.
- Names, one per color: `assets/mybanners/lang/en_us.json`.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- A pack can use an item that exists as the pattern item, through a tag `pattern_item/...`, but can't add a new item.
- Before Backport Core 1.9.5, `/modern give ... banner[banner_patterns=...]` doesn't take a pack's pattern. Use the line above, or the loom.

---
Tested on Backport Core 1.9.2 with Village & Pillage Backport 2.11.1. [All examples](../README.md)
