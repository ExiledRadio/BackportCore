# Modern resource packs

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
- **Sounds.** `sounds.json` events later versions renamed (`block.note_block.harp`, `block.ender_chest.open` ...) are
  read under 1.12.2's names, also inside `"type": "event"` references.

## What is left out

- Block states, models, shaders, fonts' JSON, particles, atlases, OptiFine/CTM folders and anything else outside
  `textures/`, `sounds/`, `lang/`, `texts/`, `sounds.json` and `font/glyph_sizes.bin`. 1.13+ models and block states
  don't load on 1.12.2.
- Other textures a later version laid out for a new model: mobs whose model changed, GUI sheets that were split into
  sprites. Each is checked per release line; the older look shows.
- Villagers, zombie villagers, horses (Core picks the horse model from which pack serves them) and water (grayscale
  since 1.13).

## Tables

Generated, never hand-written: `python -I tools/textures/pack_names.py` writes
`assets/backportcore/structure/texture_names.txt` (from the texture layer tool's names, `tools/textures/layers.py`,
and its fit check), `texture_layouts.txt` (the rebuilds, `tools/textures/pack_layouts.py`; generating fails unless
they rebuild 1.14.4's textures from 1.15.2's) and `sound_names.txt` (sound events paired by their sound files across each version's
`sounds.json`).

Every location a modern pack answers from another file is logged at debug level (`logs/debug.log`); with
`-Dbackportcore.modernpacks.log=true` at info.
