# Backport Core: screenshots

Core had no screenshots apart from the settings screen. This set (REVAMP_PLAN R4 and R5, 2026-12-01) covers what
Core itself shows a player: the title screen and its panorama, the world-loading screen, the settings screen, the
debug stick, the locator bar and the cursor shapes. The drafts were approved on 2026-12-01 and the finals are shot.

* **Where:** the Tricky Trials build server, `G:\VBPTest\showcase-ttcore` (Forge 2860, ports 25730/25731, the 1.5.1 jar
  set), from a client joined to it. The locator shots need a second player: a second offline client ("Wanderer")
  joins the same server.
* **Shaders:** the in-world shots (debug stick, locator bar) use the Backport Showcase setup (OptiFine HD U G5,
  Complementary Reimagined r5.7.1 at its defaults), 1920x1080, FOV 70. The title, loading, settings and cursor
  captures are GUI and exempt.
* **Tools:** stills `tools\finals.py` (`debugstick`, `locator`), GIFs `tools\gifs.py debugstick` / `locator` then
  `tools\gifmake.py`. The menu captures came from the draft client's ShotProbe (`title`, `gui ... SettingsScreen
  <modid>`, `sp <name>` for the loading screen). Files: `E:\MincraftModding\Releases\screenshot-scenes\ttcore-review\finals`.
* **Brightness** is `lumcheck.py`'s mean (the gate is 60). The menus are dark by design and not gated.

## Stills

| File | Section in `DESCRIPTION.md` | How | In frame | Brightness |
| --- | --- | --- | --- | --- |
| `core-title-screen` | What it does (first image) | Title screen at GUI scale 3 | The 26.x-style title screen over Core's panorama | 61 |
| `core-loading-screen` | What it does | Singleplayer world creation, front buffer read every 150 ms while it loads | The world-loading screen with its chunk-progress map | 38 |
| `core-settings` | Config (replaces `core-settings-new`) | Options, Mod Options, Backport Core | The settings screen on Core's page | 37 |
| `core-settings-tricky-trials` | Config | The same screen on Tricky Trials' page | One backport's options | 37 |
| `core-debug-stick` | What it does (debug stick) | `/tp @p -403.5 64 -237.9 180 42`, creative, debug stick in hand, GUI scale 4 | The stick on a carpet in the Tricky Trials cabin, the HUD line `"color" to lime` | 86 |
| `core-locator-bar` | What it does (locator bar) | `/tp @p -427.5 66 -282.5 140 -2`, survival, a second player 22 blocks off at 25° right | Wanderer by the happy ghast platform, his dot on the locator bar in place of the XP bar | 147 |
| `core-cursors` | What it does (cursor shapes) | Two crops side by side: the hand over a hovered button, the I-beam over a text field | The hand and the I-beam, drawn from the standard Windows cursors over in-game hovers (the OS draws the cursor, so no game capture contains it) | 75 |

## GIFs

Full first frame, then opaque changed-region frames, one palette, no transparency, under 4 MB.

| File | Section | Recipe | What happens |
| --- | --- | --- | --- |
| `core-title-panorama.gif` | What it does (title screen) | title screen, 23 frames at 264 ms, 960 px, 3.8 MB | The panorama turning behind the title |
| `core-debug-stick.gif` | What it does (debug stick) | `gifs.py debugstick`, 960 px, 3.7 MB | Five right clicks cycle a carpet's color, the HUD names each value |
| `core-locator-bar.gif` | What it does (locator bar) | `gifs.py locator`, 768 px, 3.5 MB | Wanderer walks an arc 22 blocks out; his dot slides along the bar |

## 1.9.0 page refresh (data packs), 2026-12-14

`DESCRIPTION.md` was rewritten for 1.9.0 and has five new slots, written as `NEW:<slot>` in place of a URL. Each needs
its picture uploaded through the Media tab and the `NEW:` link swapped for the hosted URL. Nothing is uploaded yet.

Crops (16:9, 1920 wide) and a contact sheet are in `E:\MincraftModding\Releases\Core-1.9.0\page-pictures\`.
The world shots are the best that exist but have **no shaders**: under the family rule they are drafts until reshot
with the Complementary preset. The two GUI shots are exempt.

| Slot | Page file | Source (full path) | Caption (alt text) | Where |
| --- | --- | --- | --- | --- |
| `dp-overworld-biomes` | `1-dp-overworld-biomes.jpg` | `C:\Users\Radio\AppData\Roaming\PrismLauncher\instances\DP Test 5 - Biomes and Dimensions\minecraft\screenshots\2026-12-14_11.37.25.png` | Terrain and biomes from a data pack in a new 1.12.2 world | Data packs, after the list |
| (alternate) | `1b-dp-overworld-biomes-alt.jpg` | `...\DP Test 5 - Biomes and Dimensions\minecraft\screenshots\2026-12-14_11.34.33.png` | Desert peaks from a terrain pack | Same slot |
| `dp-dimension` | `2-dp-dimension.jpg` | `...\DP Test 5 - Biomes and Dimensions\minecraft\screenshots\2026-12-14_18.14.58.png` | A dimension added by a data pack | Data packs, after the list |
| `dp-structure-village` | `3-dp-structure-village.jpg` | `...\DP Test 5 - Biomes and Dimensions\minecraft\screenshots\2026-12-14_11.36.10.png` | A village from a structure pack | Data packs, after the list |
| (alternate) | `3b-dp-structure-alt.jpg` | `C:\Users\Radio\AppData\Roaming\PrismLauncher\instances\DP Test 4 - Forge\minecraft\screenshots\2026-12-13_20.40.02.png` | A pack structure at night | Same slot (dark) |
| (alternate) | `3c-dp-stronghold-alt.jpg` | `...\DP Test 4 - Forge\minecraft\screenshots\2026-12-13_20.32.30.png` | A stronghold room from a pack | Same slot |
| `dp-data-packs-screen` | `4-dp-data-packs-screen.jpg` | `C:\Users\Radio\AppData\Local\Claude-Data\claude_pzs8sxrjxfjjc\side-session-notes\local_cd4dd7b1-81da-4e04-9042-76a3b48057ca\pack-world-client\forge\packworld-2-data-packs.png` (1280x720) | The Data Packs screen with Terralith, Nullscape and Incendium selected | Using them |
| `dp-customize-world` | `5-dp-customize-world.jpg` | the user's screenshot from 2026-12-14 (pasted in chat; copy kept only as this file) | Caves & Cliffs' Customize World screen with data pack biomes turned on | Using them |

Kept from the old page: the title panorama GIF, the Biome Weights shot (moved to "The backports"), the nether
textures compare, the loading screen GIF, the debug stick GIF and both settings shots.

### Gaps: no usable picture yet

Each would be a new shot in Backport Showcase with shaders and the user's skin.

| Feature | Scene |
| --- | --- |
| Resource-pack chat message | A data pack world just opened, chat showing the "needs a resource pack" line with its click link, HUD otherwise clean. GUI-like, can skip shaders. |
| Screen effects / core shaders | The same spot twice, without and with a pack's screen effect (VHS or Game Boy), as a before/after pair. The only captures are the test-room `dp-songs-fx-effects.png`. |
| Superflat structures | A superflat world from above at a pillager outpost or ruined portal on the flat layers, 26.4 placement. |
| Stasis chamber | A bubble-column stasis chamber with a trapdoor and a pearl in the water, the player beside it. |
| Item frames | An invisible frame holding an item on a wall, and two frames sharing a corner, one on the floor. |
| Joining without Core | An unmodded 1.12.2 client on a Core server with a pack structure in view, F3 showing the vanilla client. |
| Pack items, songs, paintings | A jukebox playing a pack song (now-playing line), a pack painting, a custom-model item in hand. |
| Data pack worlds with shaders | Reshoot slots 1 to 3 in the Showcase with Complementary, 16:9, so the drafts above can go. |

### Shots 1-5 taken, 2026-12-14 evening

Backport Showcase with the 1.9.0 jar set, Complementary Reimagined r5.7.1, FOV 70, 1920x1080, scripted with the
CoreShotProbe client mod (`G:\VBPTest\coreshots`). Full-size PNGs are in `G:\VBPTest\coreshots\io\screenshots\`.
The page files are in `E:\MincraftModding\Releases\Core-1.9.0\page-pictures\`, and `shots-1-5-sheet.jpg` shows them
all. The unshaded drafts these replace were moved to `unshaded-drafts\`.

| Slot | Page file | Source PNG | World, place | Caption (alt text) |
| --- | --- | --- | --- | --- |
| `dp-overworld-biomes` | `1-dp-overworld-biomes.jpg` | `s1_terrain.png` | DP Terrain (seed -7075147050262956030; Terralith, Incendium, Nullscape), dim 0, 640 170 1024, yaw 90, pitch 20, time 2500 | Terrain and biomes from a data pack in a new 1.12.2 world |
| (alternate) | `1b-dp-overworld-biomes-alt.jpg` | `s1_terrain_alt.png` | Same world, Terralith alpine highlands, 300 145 -410, yaw 70, pitch 10 | Same |
| `dp-dimension` | `2-dp-dimension.jpg` (draft, kept) | DP Test 5 `2026-12-14_18.14.58.png` | The Bracken Pack's Faewild | A dimension added by a data pack |
| (alternate) | `2b-dp-dimension-new.jpg` | `fw3.png` | DP Dimensions copy, dim 2608 (Faewild), 20 185 20, yaw 260, pitch 10 | Same |
| `dp-structure-outpost` (was `dp-structure-village`) | `3-dp-structure-outpost.jpg` | `s2_outpost.png` | DP Terrain + Dungeons and Taverns outpost pack, outpost at 368 -304; camera 358 140 -289, yaw -138, pitch 3, time 12000. Two of its pillagers frozen with NoAI | A pillager outpost from Dungeons and Taverns, in place of vanilla's |
| `dp-resource-pack-message` (new) | `6-dp-resource-pack-message.jpg` (1200x520 crop) | `c1.png` | DP Dimensions copy joined with the Bracken and Pocket Dimension resource packs off; overworld -85 125 14 | A data pack asks for its resource packs: one click gets them |
| `screen-effect-split` (new) | `7-screen-effect-split.jpg` | `fx_plain.png` + `fx_gameboy.png`, split down the middle | Outpost view; `/posteffect add @p rppe:gameboy` from Retro PS1 Shader 1.0 (Modrinth `retro-ps1-shader`) | The same view without and with a pack's screen effect |
| (alternate) | `7b-screen-effect-split-alt.jpg` | `fx2_plain.png` + `fx2_ps1crt.png` | Alpine view, `rppe:ps1_crt` | Same |

Notes:

* The shader pack draws nothing in pack dimensions (OptiFine has no program for dimension 2608), so the new dimension
  frame is no better than the draft. The draft stays the pick.
* The outpost pillagers were posed (NoAI) where the pack had put them; no other entities or blocks were added.
* Still open from the gaps table: superflat structures, stasis chamber, item frames, joining without Core, pack items.

### Open licenses only (user's decision, 2026-12-14 late evening)

The page's data pack pictures may show only openly licensed packs (MIT, Apache, BSD, CC0, CC-BY, CC-BY-SA, GPL,
LGPL), and every caption credits the pack as "Pack by Author (license)". **Every data pack picture in the two tables
above is dropped:** they show Terralith (Stardust custom license), The Bracken Pack, Dungeons and Taverns (All Rights
Reserved), packs of unknown origin, or non-open pack names in the GUI. Their files are moved to `page-pictures\dropped-not-open` as
reference only and must not be uploaded.

The slots in `DESCRIPTION.md` now carry the new credited captions. Their pictures are still to be shot, per the
revised `E:\MincraftModding\Releases\Core-1.9.0\page-pictures\SHOT_PLAN.md` (awaiting the user's OK):

| Slot | Pack shown | Caption (alt text) |
| --- | --- | --- |
| `dp-overworld-biomes` | Tectonic by Apollo (MIT) | Tectonic by Apollo (MIT) reshapes terrain in a new 1.12.2 world |
| `dp-dimension` | Heaven Dimension by AnDragon (GPL-3.0) | The sky dimension from Heaven Dimension by AnDragon (GPL-3.0) |
| `dp-structure` (was `dp-structure-outpost`) | Deeper Dark by EMD123 (Apache-2.0) | An ancient village from Deeper Dark by EMD123 (Apache-2.0), with night vision |
| `dp-data-packs-screen` | Tectonic, Deeper Dark, Heaven Dimension, LIMBO | The Data Packs screen with Tectonic, Deeper Dark, Heaven Dimension and LIMBO selected |
| `dp-customize-world` | Deeper Dark, Heaven Dimension, LIMBO | Caves & Cliffs' Customize World screen with biomes from Deeper Dark, Heaven Dimension and LIMBO turned on |
| `dp-resource-pack-message` | Bubblellaneous by bbfh (CC-BY-SA-4.0) | Bubblellaneous by bbfh (CC-BY-SA-4.0) asks for its resource pack: one click gets it |
| `screen-effect-split` | Retro PS1 Shader by MairanGH (CC-BY-SA-4.0) over Tectonic terrain | The same view without and with a screen effect from Retro PS1 Shader by MairanGH (CC-BY-SA-4.0) |

A credits line at the bottom of `DESCRIPTION.md` links each pack's Modrinth page. Licenses as listed on Modrinth on
2026-12-14. Note the slugs: Heaven Dimension is `heaven-dimension-fabric` (GPL-3.0), not `heaven-dimension` (ARR), and
Deeper Dark is `deeper_dark` by EMD123 (Apache-2.0), not `deeper-dark` (ARR).

## Open-license shots 1-7 taken (2026-12-14)

Backport Showcase with the 1.9.0 jars, Complementary Reimagined, the user's skin. Files in `Releases\Core-1.9.0\page-pictures\`; sheet `shots-1-7-sheet.jpg`.

| File | Source | Camera |
|---|---|---|
| dp-overworld-biomes.png | World "Open Terrain", seed 20261214, Caves & Cliffs type, Tectonic | tp 1395 170 1445, yaw -72 pitch 1, time 9000 |
| dp-structure.png | World "Open Dimensions", dim 2600 (Deeper Dark), ancient village at 128 ~ 32 | tp 157 -26 37, yaw 111 pitch 18, night vision |
| dp-dimension.png | Same world, dim 2601 (Heaven) | tp -20 255 85, yaw 90 pitch 15 |
| dp-resource-pack-message.png | World "Open Chat", Bubblellaneous DP 3.0.8 without its resource pack; 1200x450 crop of the chat | about 5 s after join |
| screen-effect-split.png (alt: -alt) | Open Terrain, plain left, rppe:gameboy right (alt: ps1_crt) | same as dp-overworld-biomes |
| dp-data-packs-screen.png | Create World, More, Data Packs, with the four open packs in config/backportcore/datapacks | menu |
| dp-customize-world.png | Create World, World, Customize (Caves & Cliffs type) | menu |

Notes: the shader pack draws nothing in data pack dimensions (2600+), so shots 2 and 3 look unshaded. The chat picture was retaken with the final Core 1.9.0 jar (md5 3036ef6e), which says "missing textures". The Deeper Dark caption says "with night vision" because the dimension is nearly black without it. Bubblellaneous' pack.mcmeta names bbfh and Antoha256M.
