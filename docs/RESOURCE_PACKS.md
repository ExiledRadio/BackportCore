# Modern resource packs

**Ready-made packs to start from:** [resource-pack](examples/resource-pack/), [custom-items](examples/custom-items/), [screen-effect](examples/screen-effect/).

Since Core 1.8.0, resource packs made for 1.13 through 26.x work on 1.12.2. Setting `textures.modernResourcePacks`
(on by default; takes effect at the next start). Code: `client.modernpacks`.

## What is read

- **Textures.** 1.12.2 asks for `textures/blocks/stone.png`; a modern pack has `textures/block/stone.png`. Every 1.12.2
  texture is answered from the names later versions gave it (`block/`, `item/`, renamed files such as
  `block/short_grass`, 1.21.2's `entity/equipment/...` armor). The pack's own files under 1.12.2's names win. `.mcmeta`
  files follow their image.
- **The backports' blocks and items.** A backport's `block/` or `item/` texture (Caves & Cliffs' deepslate, Core's
  supplied blocks under `blocks/modern/`) takes the pack's vanilla texture of the same name, when the pack has one. A
  backport is Core or any mod that requires it.
- **1.12.2 packs made for other mods' copies of the same blocks** (since 1.9.1). Packs made for 1.12.2 (Oldernity and
  others) retexture Future MC's barrel as `futuremc:block/barrel_side`, not Village & Pillage's
  `villagerbackport:blocks/barrel_side`. A backport texture such a pack lacks under the backport's own name is looked
  up, by the same vanilla name, in the pack's Future MC (`block/`, `item/`), Oe, Greenery, Deepslate, Blackstone and
  Leatherworks folders (`LegacyModFolders`). One bridge sits right above its pack in each backport's namespace, so pack
  order works as usual. These packs are not otherwise read as modern ones.
- Programmer Art Fix and other packs that repaint today's textures only slightly look almost the same on the backports'
  workstations: Village & Pillage already draws them the way they look in vanilla. Core's debug log names every file a
  modern pack serves (`Modern resource packs: <pack> <location> <- <file>`), or at info with
  `-Dbackportcore.modernpacks.log=true`.
- **pack.mcmeta.** Modern packs list without the red "made for a newer version" mark and need no confirmation.
  `supported_formats`, and 1.21.9's `min_format` / `max_format` without `pack_format`, are read. Overlays (1.20.2+)
  apply: every entry whose formats cover the newest format the pack supports, later entries over earlier ones, all over
  the pack's root.
- **Languages.** `lang/<code>.json` is read as `lang/<code>.lang`. Keys stay as they are, so only keys 1.12.2 shares
  take effect.
- **Re-laid-out textures.** 1.15 drew chests without 1.12.2's half turn and split double chests in two; chests,
  double chests (from `_left` and `_right`), trapped, Christmas and ender chests are rebuilt in 1.12.2's layout from the
  pack's files, at the pack's size. 1.15's banner and shield pattern masks (white, opacity in alpha) are read as
  1.12.2's gray ones; masks and the banner and shield bases are read as 8 bit RGBA (1.12.2 skips palette masks and
  paints dyes into a palette base in its nearest colors). The dragon's wing membranes, blank underneath since 1.15, take a copy of their top.
- **Mobs re-laid-out for new models.** 1.21.5's pig, saddle, cow and mooshroom and 1.21.4's magma cube are rebuilt in
  1.12.2's layout at the pack's size. Pig, saddle and magma cube match vanilla exactly; the cow's head lost its nose
  in 1.21.5 (the muzzle became its own part), so 1.12.2's head shows none. Whether a mob file still fits is checked
  against the faces 1.12.2's model draws, not the whole sheet, so mobs and armor whose sheet only lost filler load.
- **GUI sprites (1.20.2+).** `gui/sprites/` are stitched back into 1.12.2's sheets (icons, widgets, bars, toasts, book,
  recipe book, advancements, server and world lists, creative tabs, container screens ...). A sheet is drawn over what
  the packs below serve, so anything the pack has no sprite for keeps their look.
- **Generated ore textures.** Ores Core repaints on netherrack and Caves & Cliffs' modded deepslate ores use the
  pack's stone at the pack's resolution; the ore is enlarged without blur on top. Redone on every reload.
- **Later mob models.** Where vanilla's renderer still draws the mob, Core draws the later model with the pack's later
  file as it is: 1.21.5's cow and mooshroom (muzzle), 26.1's rabbits, 1.20.3's bat, 1.19.3's vex, the zombified piglin,
  and 1.14's horses, donkeys, mules, skeleton and zombie horses with 1.14's (1.21.2's) horse armor
  (`client.modernpacks.ModernModels`, `horse.client.HorseLook`). A mod's own renderer keeps 1.12.2's model and file.
- **Signs.** 26.2's sign and hanging sign textures (block models since) are rebuilt in the entity layouts.
- **Block states and block models.** A pack that draws a vanilla block its own way (its block state, or a model that
  block state reaches: 3D leaves, random rotations, custom models) has that block state translated to 1.12.2's through
  the Flattening table, split blocks merged back (variants, or multipart cases on 1.12.2's properties), and its models
  translated: parents and textures renamed, rotations snapped to 1.12.2's 22.5° steps. Models and block states the
  pack lacks come from vanilla's newest (`modernpacks/vanilla/`, `tools/textures/pack_models.py`).
  (`client.modernpacks.ModernBlockModels`)
- **Item models.** Since Core 1.9.0 an item is drawn as today's game draws it, from what the stack carries: its `item_model`
  component, else its id, picks a definition in `assets/<ns>/items/` (1.21.4 to 26.4), or a model and its `overrides` (1.14 to
  1.21.3). All node types are read (`model`, `composite`, `condition`, `select`, `range_dispatch`, `special`, the bundle's
  parts, `empty`), every property and every tint, `custom_model_data` as a number (1.14 to 1.21.3) or as floats, flags, strings
  and colors. In hands, menus, frames, on the ground, on heads and on displays; for vanilla's items, the backports' and Core's.
  `hand_animation_on_swap`, `swap_animation_scale` and `oversized_in_gui` too. (`client.modernpacks.PackItems`, P195)
  What no pack defines stays 1.12.2's or the backport's, and a definition that leans on a vanilla model the pack lacks gets it
  from 26.4's (`modernpacks/vanilla/`, `more_items.json`, or the look of the item it belongs to).
  `client.modernpacks.ModernItemModels` still turns what it can into 1.12.2's own item models, for other mods that ask for them.
- **Worn equipment.** The `equippable` component's look (`assets/<ns>/equipment/`, 1.21.2's `models/equipment/`): `humanoid`,
  `humanoid_leggings` and `wings` layers with dyes, trims and glint, `camera_overlay`, and the item itself on the head when there is no
  asset. `humanoid_baby` on baby mobs, `horse_body`, `llama_body`, `wolf_body` (with its cracks) and the saddles of pigs and all horses
  on the animals (`worn.client.GearLayer`), and an asset's `trim_overrides`. A pack's equipment file for a vanilla material changes ordinary armor as well. (`worn.client.WornEquipment`, P196)
- **Water.** The pack's gray water is served and tinted by today's biome water colors (water and cauldrons), unless
  another mod colors water itself (Update Aquatic Backport). (`client.modernpacks.ModernWater`)
- **Fonts.** The pack's bitmap providers (its `font/default.json`, else vanilla's newest) rebuild 1.12.2's
  `font/ascii.png` (1.13 moved its accented letters, Greek and symbols to `accented.png` and `nonlatin_european.png`),
  the unicode pages holding the pack's glyphs, and `font/glyph_sizes.bin` for them, over the packs below. Glyphs taller
  than 1.12.2's 8 pixel cell (accented capitals) are pressed into it. Unifont (`unihex`) and TrueType providers are not
  read; 1.12.2's unicode pages are GNU Unifont already. (`client.modernpacks.ModernFonts`)
- **OptiFine folders.** `optifine/` and `mcpatcher/` are served; in `.properties` files today's names become
  1.12.2's: blocks by the Flattening table (`oak_planks` is `planks:variant=oak`), items by the item table (`red_dye`
  is `dye` with `damage=1`), tile and texture names by 1.12.2's texture names, `components.custom_name` as
  `nbt.display.Name`. A connected texture keyed by its file name gets 1.12.2's name as `matchTiles`. The view is a file
  pack to OptiFine, which lists the pack's own files. (`client.modernpacks.OptiFineProperties`)
- **Sounds.** `sounds.json` events later versions renamed (`block.note_block.harp`, `block.ender_chest.open` ...) are
  read under 1.12.2's names, also inside `"type": "event"` references.
  The backports' own sound files take the pack's vanilla file of the same sound: Caves & Cliffs' `music/game/an_ordinary_day`,
  Otherside, Pigstep and the other newer discs and songs, and their block and mob sounds (azalea, candle, copper ...). Their
  paths are vanilla's, except Core's copies under `modern/` and `shared/`, Village & Pillage's note block instruments
  (`block/note_block/`, vanilla's `note/`) and the glow squid, pufferfish and squid squirt files 1.21.6 moved from `entity/`
  to `mob/` (either is read). A pack's own file in the backport's namespace still wins, and pack order works as for
  textures. 1.12.2 packs reach only the tracks and sounds 1.12.2 had, as before. (`client.modernpacks.BackportSounds`)

- **Shaders.** `post_effect/` and `shaders/` run as described in `DATA_PACKS.md`, Screen effects and shaders.

## What is left out

- Particles, atlases and anything else outside `textures/`, `sounds/`, `lang/`, `texts/`,
  `sounds.json`, `font/glyph_sizes.bin` and the block states and models above.
- The stream indicator; 1.12.2 has no use for `entity/arrow.png` (arrows draw `entity/projectiles/arrow`).
- Villagers and zombie villagers.
- Of worn equipment: the layers of camels, striders, nautiluses and happy ghasts, which a backport draws itself.

## Tables

Generated, never hand-written: `python -I tools/textures/pack_names.py` writes
`assets/backportcore/structure/texture_names.txt` (from the texture layer tool's names, `tools/textures/layers.py`,
and its fit check), `texture_layouts.txt` (the rebuilds, `tools/textures/pack_layouts.py`; generating fails unless
they rebuild 1.14.4's textures from 1.15.2's; mobs, `pack_mobs.py`, must rebuild the last old vanilla texture from the
first new one wherever 1.12.2's model draws, read from `models112.py`; GUI sheets, `pack_gui.py`, are placed by exact
match of 1.20.2's sprites in 1.20.1's sheets) and `sound_names.txt` (sound events paired by their sound files across each version's
`sounds.json`).

Every location a modern pack answers from another file is logged at debug level (`logs/debug.log`); with
`-Dbackportcore.modernpacks.log=true` at info.
