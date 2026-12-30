# A screen effect

An old photo look over the whole screen, turned on by a command.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/screen-effect.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `resourcepacks` folder into your game folder (the one with `mods` in it). Then start the game, open
Options > Resource Packs and turn on **MyEffects**.

## See that it works

```
/posteffect add @p myeffects:old_photo
/posteffect clear @p
```

## Make it your own

- `assets/myeffects/shaders/post/old_photo.fsh` decides each pixel's color.
- `assets/myeffects/post_effect/old_photo.json` runs it. `Strength` and `Tint` there can be changed without touching the shader.
- An effect named `minecraft:end_of_frame` is always on, with no command.

After you change a file, press F3 + T.

## Different from newer Minecraft

- `/posteffect` is new in Minecraft 26.3. Here it works from 1.21.2's file format on.
- Needs a graphics driver with OpenGL 3.2 (GLSL 1.50) for shaders written like this. Core translates them for older ones.

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
