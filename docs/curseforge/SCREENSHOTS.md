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
