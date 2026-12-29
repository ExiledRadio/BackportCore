# A painting

A painting of a sunset, two blocks wide and two high.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/painting.zip)

## You need

Backport Core 1.9.2. Tricky Trials Backport.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyPaintings**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

Place paintings on a wall at least 2 x 2 blocks big until it comes up. Or face a wall and run
`/modern give @s painting[painting/variant="mypaintings:sunset"]`. Before Backport Core 1.9.5 that gives a random painting.

## Make it your own

- The picture is `resourcepacks/MyPaintings/assets/mypaintings/textures/painting/sunset.png`, 16 pixels per block. Bigger pictures
  work too, in the same shape.
- The size in blocks is `width` and `height` in `config/.../painting_variant/sunset.json`, 1 to 16.
- `tags/painting_variant/placeable.json` lists the paintings that come up at random. Left out: commands only.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- 1.12.2's 26 paintings can't be changed by a data pack. Change their picture with a resource pack.

---
Tested on Backport Core 1.9.5 with Tricky Trials Backport 1.4.3. [All examples](../README.md)
