# Custom panorama

**Ready-made example:** [title-panorama](examples/title-panorama/).

A mod or modpack can give the title screen its own panorama. Core draws it the way the look version draws its own:
1.12.2's blur and motion, 1.13's turn and nod, 1.20.5's spin and menu blur. Since Core 1.5.0.

## The six faces

Six square PNGs of the same size, named `panorama_0.png` to `panorama_5.png`:

| File | Face | `/tp` rotation |
| --- | --- | --- |
| `panorama_0.png` | front | `0 0` |
| `panorama_1.png` | right | `90 0` |
| `panorama_2.png` | back | `180 0` |
| `panorama_3.png` | left | `-90 0` |
| `panorama_4.png` | top | `0 -90` |
| `panorama_5.png` | bottom | `0 90` |

1024 by 1024 matches current Minecraft. 1.12.2's own are 256 by 256.

Optional: `panorama_overlay.png`, the gradient drawn over it from the 1.13 look on (16 by 128, stretched over the
screen). Without one, the look version's overlay is used. 1.12.2's look keeps its two gradients.

## Capturing them

1. In a creative world, build the scene:
   * `/tick freeze` stops mobs, water, lava, fire, crops, weather and time. Players still move. `/tick unfreeze` when
     done. It needs `tick` on under `commands` in `config/backportcore.cfg` (on by default).
   * `/summon minecraft:villager ~ ~ ~ {NoAI:1b,Rotation:[90f,0f]}` for posed mobs that stay put.
   * `/time set 6000` (noon) or `/time set 12500` (dusk), `/weather clear`.
2. Stand where the camera goes, facing what should be the front.
3. Run `/panorama` (or `/panorama 2048`; 16 to 4096, default 1024).

It saves the six faces into `config/backportcore/panorama/`, replacing any there, and the title screen shows them
next time it opens. `/panorama` is client-side and works on any server.

By hand, if `/panorama` cannot run: a square window, FOV 90, F1, then for each face `/tp @s ~ ~ ~ <rotation>` from the
table and F2. Rename the six screenshots in that order.

## Where they go

Pick one. The first found wins, in this order:

1. **Config folder** (modpacks, no code): `config/backportcore/panorama/panorama_0.png` ... `panorama_5.png`, and
   `panorama_overlay.png` if you have one.
2. **A mod jar**: put them in `assets/<modid>/textures/gui/title/background/` and call, in pre-init or init:

   ```java
   Presentation.customPanorama("mymod:textures/gui/title/background/panorama_");
   // optional
   Presentation.customPanoramaOverlay(new ResourceLocation("mymod", "textures/gui/title/background/panorama_overlay.png"));
   ```

   This does not declare a version installed. Backports use `Presentation.version(v).panorama(prefix)` instead.
3. **A resource pack**: `assets/backportcore/textures/gui/title/background/custom/panorama_0.png` ... `_5.png`
   (and `panorama_overlay.png`).

## Turning it on

Nothing to do: `LATEST`, the default, shows the custom panorama when there is one. To pin it, in
`config/backportcore.cfg`:

```
general {
    presentation {
        S:panorama=CUSTOM
    }
}
```

A player can still pick a version's (`1.16`, `1.12.2`) or `ROTATE`, which includes the custom
one.
