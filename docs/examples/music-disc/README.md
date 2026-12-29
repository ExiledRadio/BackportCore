# A music disc

A disc with its own song, picture and crafting recipe. The song was made for this example, so you may use it.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/music-disc.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyDiscs**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

Craft it from a diamond with 8 coal around it, and put it in a jukebox. "Now Playing: Example Artist - Night Walk" shows.

## Make it your own

1. Save your song as **OGG Vorbis, mono** over `resourcepacks/MyDiscs/assets/mydiscs/sounds/records/night_walk.ogg`. The free
   program Audacity can export it. Stereo sound plays at the same volume everywhere, mono gets quieter with distance.
2. In `config/.../data/mydiscs/jukebox_song/night_walk.json` set the name and `length_in_seconds`.
3. The disc's picture is `resourcepacks/MyDiscs/assets/mydiscs/textures/item/night_walk_disc.png`.

For a second disc, copy each file under a new name and add the sound to `sounds.json`.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- The disc is paper with other components, as a pack can't add a whole new item.

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
