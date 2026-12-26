# Look Versions: pick the version your pack looks like

**Ready-made config:** [modpack-settings](examples/modpack-settings/).

Backport Core 1.5.0 can make a 1.12.2 pack look like a newer Minecraft version, even with no backport of that version
installed. The title screen and its panorama, menus, options screens, loading and saving screens, splashes, F3 and
wording change. Blocks, items and mobs do not: content still comes only from the backports you install.

## Set it

**In a pack (recommended).** Ship `config/backportcore.cfg` with:

```
general {
    presentation {
        S:lookVersion=1.20.5
    }
}
```

In game the same setting is Mods › Backport Core › Config › Title and Pause Menu › **Look Version**. It takes effect
the next time the game starts. Empty means no look is requested.

**In mod code.** Call this from pre-init or init:

```java
com.exiledradio.backportcore.presentation.Presentation.requestLook("1.20.5");
```

Any release from 1.13 on (`"1.16"`, `"1.20.5"`, `"26.4"`); an older one throws `IllegalArgumentException`.

**Rules.**

- The newest of every `requestLook` call and the setting wins.
- A newer installed backport still sets the look. Look Version only raises it.
- Players can still turn it down: Look & Feel's **Newest Look** stops the look at a version, and **Use the Newer Look
  and Feel** or each part's own switch puts that part back to 1.12.2.
- Client only. A dedicated server ignores it.

**What it doesn't bring.** Menu and game music still come from the backport of that version.

**Your own panorama.** Stand where the camera goes and run `/panorama`; ship `config/backportcore/panorama/` with the
pack ([CUSTOM_PANORAMA.md](CUSTOM_PANORAMA.md)).

**Just one feature.** The locator bar, Toggle Sneak, F3 + F4 and other single features turn on at any look, without
a newer look ([FEATURES.md](FEATURES.md)).

## Which look should my pack use?

| Pick | For a pack that feels like | What changes |
|---|---|---|
| *(empty)* | 1.12.2 | Nothing. The installed backports set the look. |
| **1.13** | Update Aquatic era | The ocean panorama, sharp and turning. Preparing spawn area %, command suggestions, Biome Blend, 1.13 F3 keys and wording. Otherwise 1.12.2's menus. |
| **1.16** | Nether Update era, the classic "modern" look | The nether panorama, 1.14's chunk-grid loading screen, Accessibility, Give Feedback and Report Bugs buttons, 1.15's white button highlight, Mojang Studios startup logo, Sneak/Sprint toggles, Entity Distance, F3 + F4. |
| **1.19.4** | Wild Update era | The swamp panorama and 1.16's look plus 1.19.3's creative tabs, Panorama Scroll Speed, Glint options, Auto-Jump off. |
| **1.20.5** | Trails & Tales era, today's menus | The cherry grove panorama, redrawn logo, blurred panorama behind every menu and the loading screen (no dirt), Menu Background Blur, F3 + 1/2 charts. The biggest single visual change. |
| **1.21.11** | Tricky Trials era | The 1.21.11 panorama, 1.20.5's menus plus 1.21.9's loading bar, the reworked F3, Video Settings in three sections, Reduce FPS when, item rarity colors. |
| **26.4** | Today's Minecraft | The Deep Freeze panorama, 26.2's icon rows on the title and pause screens, 26.3's section headers, Exclusive Fullscreen, F3 at its own smaller scale, Improved Fog. |

Not sure? **1.20.5** if you want menus that read as current Minecraft, **1.16** if you want newer but still familiar.

## Gallery

Each look with Backport Core alone and nothing else installed, at 1600x900 with GUI Scale Auto. Click a thumbnail to
open it, then click the picture or the arrows to cycle through that look's screens, or pick another version in the
Look list to see the same screen there.

<!-- gallery: tools/looks/make_viewer.py writes this table -->
| Look | Title | Options | Video Settings | Loading | Pause | F3 | Saving |
|---|---|---|---|---|---|---|---|
| **1.12.2** | <a href="looks/view/1.12.2-title.md"><img src="looks/thumbs/1.12.2-title.png" width="120" alt="1.12.2 Title"></a> | <a href="looks/view/1.12.2-options.md"><img src="looks/thumbs/1.12.2-options.png" width="120" alt="1.12.2 Options"></a> | <a href="looks/view/1.12.2-video.md"><img src="looks/thumbs/1.12.2-video.png" width="120" alt="1.12.2 Video Settings"></a> | <a href="looks/view/1.12.2-loading.md"><img src="looks/thumbs/1.12.2-loading.png" width="120" alt="1.12.2 Loading"></a> | <a href="looks/view/1.12.2-pause.md"><img src="looks/thumbs/1.12.2-pause.png" width="120" alt="1.12.2 Pause"></a> | <a href="looks/view/1.12.2-f3.md"><img src="looks/thumbs/1.12.2-f3.png" width="120" alt="1.12.2 F3"></a> | none |
| **1.13** | <a href="looks/view/1.13-title.md"><img src="looks/thumbs/1.13-title.png" width="120" alt="1.13 Title"></a> | <a href="looks/view/1.13-options.md"><img src="looks/thumbs/1.13-options.png" width="120" alt="1.13 Options"></a> | <a href="looks/view/1.13-video.md"><img src="looks/thumbs/1.13-video.png" width="120" alt="1.13 Video Settings"></a> | <a href="looks/view/1.13-loading.md"><img src="looks/thumbs/1.13-loading.png" width="120" alt="1.13 Loading"></a> | <a href="looks/view/1.13-pause.md"><img src="looks/thumbs/1.13-pause.png" width="120" alt="1.13 Pause"></a> | <a href="looks/view/1.13-f3.md"><img src="looks/thumbs/1.13-f3.png" width="120" alt="1.13 F3"></a> | <a href="looks/view/1.13-saving.md"><img src="looks/thumbs/1.13-saving.png" width="120" alt="1.13 Saving"></a> |
| **1.14** | <a href="looks/view/1.14-title.md"><img src="looks/thumbs/1.14-title.png" width="120" alt="1.14 Title"></a> | <a href="looks/view/1.14-options.md"><img src="looks/thumbs/1.14-options.png" width="120" alt="1.14 Options"></a> | <a href="looks/view/1.14-video.md"><img src="looks/thumbs/1.14-video.png" width="120" alt="1.14 Video Settings"></a> | <a href="looks/view/1.14-loading.md"><img src="looks/thumbs/1.14-loading.png" width="120" alt="1.14 Loading"></a> | <a href="looks/view/1.14-pause.md"><img src="looks/thumbs/1.14-pause.png" width="120" alt="1.14 Pause"></a> | <a href="looks/view/1.14-f3.md"><img src="looks/thumbs/1.14-f3.png" width="120" alt="1.14 F3"></a> | <a href="looks/view/1.14-saving.md"><img src="looks/thumbs/1.14-saving.png" width="120" alt="1.14 Saving"></a> |
| **1.15** | <a href="looks/view/1.15-title.md"><img src="looks/thumbs/1.15-title.png" width="120" alt="1.15 Title"></a> | <a href="looks/view/1.15-options.md"><img src="looks/thumbs/1.15-options.png" width="120" alt="1.15 Options"></a> | <a href="looks/view/1.15-video.md"><img src="looks/thumbs/1.15-video.png" width="120" alt="1.15 Video Settings"></a> | <a href="looks/view/1.15-loading.md"><img src="looks/thumbs/1.15-loading.png" width="120" alt="1.15 Loading"></a> | <a href="looks/view/1.15-pause.md"><img src="looks/thumbs/1.15-pause.png" width="120" alt="1.15 Pause"></a> | <a href="looks/view/1.15-f3.md"><img src="looks/thumbs/1.15-f3.png" width="120" alt="1.15 F3"></a> | <a href="looks/view/1.15-saving.md"><img src="looks/thumbs/1.15-saving.png" width="120" alt="1.15 Saving"></a> |
| **1.16** | <a href="looks/view/1.16-title.md"><img src="looks/thumbs/1.16-title.png" width="120" alt="1.16 Title"></a> | <a href="looks/view/1.16-options.md"><img src="looks/thumbs/1.16-options.png" width="120" alt="1.16 Options"></a> | <a href="looks/view/1.16-video.md"><img src="looks/thumbs/1.16-video.png" width="120" alt="1.16 Video Settings"></a> | <a href="looks/view/1.16-loading.md"><img src="looks/thumbs/1.16-loading.png" width="120" alt="1.16 Loading"></a> | <a href="looks/view/1.16-pause.md"><img src="looks/thumbs/1.16-pause.png" width="120" alt="1.16 Pause"></a> | <a href="looks/view/1.16-f3.md"><img src="looks/thumbs/1.16-f3.png" width="120" alt="1.16 F3"></a> | <a href="looks/view/1.16-saving.md"><img src="looks/thumbs/1.16-saving.png" width="120" alt="1.16 Saving"></a> |
| **1.18** | <a href="looks/view/1.18-title.md"><img src="looks/thumbs/1.18-title.png" width="120" alt="1.18 Title"></a> | <a href="looks/view/1.18-options.md"><img src="looks/thumbs/1.18-options.png" width="120" alt="1.18 Options"></a> | <a href="looks/view/1.18-video.md"><img src="looks/thumbs/1.18-video.png" width="120" alt="1.18 Video Settings"></a> | <a href="looks/view/1.18-loading.md"><img src="looks/thumbs/1.18-loading.png" width="120" alt="1.18 Loading"></a> | <a href="looks/view/1.18-pause.md"><img src="looks/thumbs/1.18-pause.png" width="120" alt="1.18 Pause"></a> | <a href="looks/view/1.18-f3.md"><img src="looks/thumbs/1.18-f3.png" width="120" alt="1.18 F3"></a> | <a href="looks/view/1.18-saving.md"><img src="looks/thumbs/1.18-saving.png" width="120" alt="1.18 Saving"></a> |
| **1.19** | <a href="looks/view/1.19-title.md"><img src="looks/thumbs/1.19-title.png" width="120" alt="1.19 Title"></a> | <a href="looks/view/1.19-options.md"><img src="looks/thumbs/1.19-options.png" width="120" alt="1.19 Options"></a> | <a href="looks/view/1.19-video.md"><img src="looks/thumbs/1.19-video.png" width="120" alt="1.19 Video Settings"></a> | <a href="looks/view/1.19-loading.md"><img src="looks/thumbs/1.19-loading.png" width="120" alt="1.19 Loading"></a> | <a href="looks/view/1.19-pause.md"><img src="looks/thumbs/1.19-pause.png" width="120" alt="1.19 Pause"></a> | <a href="looks/view/1.19-f3.md"><img src="looks/thumbs/1.19-f3.png" width="120" alt="1.19 F3"></a> | <a href="looks/view/1.19-saving.md"><img src="looks/thumbs/1.19-saving.png" width="120" alt="1.19 Saving"></a> |
| **1.19.4** | <a href="looks/view/1.19.4-title.md"><img src="looks/thumbs/1.19.4-title.png" width="120" alt="1.19.4 Title"></a> | <a href="looks/view/1.19.4-options.md"><img src="looks/thumbs/1.19.4-options.png" width="120" alt="1.19.4 Options"></a> | <a href="looks/view/1.19.4-video.md"><img src="looks/thumbs/1.19.4-video.png" width="120" alt="1.19.4 Video Settings"></a> | <a href="looks/view/1.19.4-loading.md"><img src="looks/thumbs/1.19.4-loading.png" width="120" alt="1.19.4 Loading"></a> | <a href="looks/view/1.19.4-pause.md"><img src="looks/thumbs/1.19.4-pause.png" width="120" alt="1.19.4 Pause"></a> | <a href="looks/view/1.19.4-f3.md"><img src="looks/thumbs/1.19.4-f3.png" width="120" alt="1.19.4 F3"></a> | <a href="looks/view/1.19.4-saving.md"><img src="looks/thumbs/1.19.4-saving.png" width="120" alt="1.19.4 Saving"></a> |
| **1.20** | <a href="looks/view/1.20-title.md"><img src="looks/thumbs/1.20-title.png" width="120" alt="1.20 Title"></a> | <a href="looks/view/1.20-options.md"><img src="looks/thumbs/1.20-options.png" width="120" alt="1.20 Options"></a> | <a href="looks/view/1.20-video.md"><img src="looks/thumbs/1.20-video.png" width="120" alt="1.20 Video Settings"></a> | <a href="looks/view/1.20-loading.md"><img src="looks/thumbs/1.20-loading.png" width="120" alt="1.20 Loading"></a> | <a href="looks/view/1.20-pause.md"><img src="looks/thumbs/1.20-pause.png" width="120" alt="1.20 Pause"></a> | <a href="looks/view/1.20-f3.md"><img src="looks/thumbs/1.20-f3.png" width="120" alt="1.20 F3"></a> | <a href="looks/view/1.20-saving.md"><img src="looks/thumbs/1.20-saving.png" width="120" alt="1.20 Saving"></a> |
| **1.20.5** | <a href="looks/view/1.20.5-title.md"><img src="looks/thumbs/1.20.5-title.png" width="120" alt="1.20.5 Title"></a> | <a href="looks/view/1.20.5-options.md"><img src="looks/thumbs/1.20.5-options.png" width="120" alt="1.20.5 Options"></a> | <a href="looks/view/1.20.5-video.md"><img src="looks/thumbs/1.20.5-video.png" width="120" alt="1.20.5 Video Settings"></a> | <a href="looks/view/1.20.5-loading.md"><img src="looks/thumbs/1.20.5-loading.png" width="120" alt="1.20.5 Loading"></a> | <a href="looks/view/1.20.5-pause.md"><img src="looks/thumbs/1.20.5-pause.png" width="120" alt="1.20.5 Pause"></a> | <a href="looks/view/1.20.5-f3.md"><img src="looks/thumbs/1.20.5-f3.png" width="120" alt="1.20.5 F3"></a> | <a href="looks/view/1.20.5-saving.md"><img src="looks/thumbs/1.20.5-saving.png" width="120" alt="1.20.5 Saving"></a> |
| **1.21.2** | <a href="looks/view/1.21.2-title.md"><img src="looks/thumbs/1.21.2-title.png" width="120" alt="1.21.2 Title"></a> | <a href="looks/view/1.21.2-options.md"><img src="looks/thumbs/1.21.2-options.png" width="120" alt="1.21.2 Options"></a> | <a href="looks/view/1.21.2-video.md"><img src="looks/thumbs/1.21.2-video.png" width="120" alt="1.21.2 Video Settings"></a> | <a href="looks/view/1.21.2-loading.md"><img src="looks/thumbs/1.21.2-loading.png" width="120" alt="1.21.2 Loading"></a> | <a href="looks/view/1.21.2-pause.md"><img src="looks/thumbs/1.21.2-pause.png" width="120" alt="1.21.2 Pause"></a> | <a href="looks/view/1.21.2-f3.md"><img src="looks/thumbs/1.21.2-f3.png" width="120" alt="1.21.2 F3"></a> | <a href="looks/view/1.21.2-saving.md"><img src="looks/thumbs/1.21.2-saving.png" width="120" alt="1.21.2 Saving"></a> |
| **1.21.11** | <a href="looks/view/1.21.11-title.md"><img src="looks/thumbs/1.21.11-title.png" width="120" alt="1.21.11 Title"></a> | <a href="looks/view/1.21.11-options.md"><img src="looks/thumbs/1.21.11-options.png" width="120" alt="1.21.11 Options"></a> | <a href="looks/view/1.21.11-video.md"><img src="looks/thumbs/1.21.11-video.png" width="120" alt="1.21.11 Video Settings"></a> | <a href="looks/view/1.21.11-loading.md"><img src="looks/thumbs/1.21.11-loading.png" width="120" alt="1.21.11 Loading"></a> | <a href="looks/view/1.21.11-pause.md"><img src="looks/thumbs/1.21.11-pause.png" width="120" alt="1.21.11 Pause"></a> | <a href="looks/view/1.21.11-f3.md"><img src="looks/thumbs/1.21.11-f3.png" width="120" alt="1.21.11 F3"></a> | <a href="looks/view/1.21.11-saving.md"><img src="looks/thumbs/1.21.11-saving.png" width="120" alt="1.21.11 Saving"></a> |
| **26.4** | <a href="looks/view/26.4-title.md"><img src="looks/thumbs/26.4-title.png" width="120" alt="26.4 Title"></a> | <a href="looks/view/26.4-options.md"><img src="looks/thumbs/26.4-options.png" width="120" alt="26.4 Options"></a> | <a href="looks/view/26.4-video.md"><img src="looks/thumbs/26.4-video.png" width="120" alt="26.4 Video Settings"></a> | <a href="looks/view/26.4-loading.md"><img src="looks/thumbs/26.4-loading.png" width="120" alt="26.4 Loading"></a> | <a href="looks/view/26.4-pause.md"><img src="looks/thumbs/26.4-pause.png" width="120" alt="26.4 Pause"></a> | <a href="looks/view/26.4-f3.md"><img src="looks/thumbs/26.4-f3.png" width="120" alt="26.4 F3"></a> | <a href="looks/view/26.4-saving.md"><img src="looks/thumbs/26.4-saving.png" width="120" alt="26.4 Saving"></a> |
<!-- /gallery -->

## What each look adds

Each look includes everything before it.

- **1.12.2**: No look requested: the game as 1.12.2 draws it. Blurred panorama, dirt menus.
- **1.13**: The ocean panorama, sharp and turning. Preparing spawn area %. Saving world on its own screen. Minecraft Realms. Command suggestions in chat. Biome Blend. 1.13's F3 and F3 + C, F3 + I. 1.13 wording.
- **1.14**: The village panorama. The chunk-grid loading screen. Accessibility button on the title screen; Accessibility Settings in Options. Give Feedback, Report Bugs and Mods in the pause menu. Scroll Sensitivity. Splashes and wording from 1.14.4.
- **1.15**: The bee panorama. 1.15's white button highlight and check box. Sneak and Sprint: Hold or Toggle. Multiplayer warning.
- **1.16**: The nether panorama. Reading world data before the chunk grid. 1.16.5's logo, button and check box textures. Mojang Studios startup logo. Entity Distance, Distortion Effects, FOV Effects. F3 + F4 game mode switcher.
- **1.18**: The caves and cliffs panorama (1.17's, then 1.18's). Online... in Options. Simulation Distance. Autosave indicator. Hide Lightning Flashes. F3 Block and Chunk rows.
- **1.19**: The swamp panorama. Chunk Builder in Video Settings. F3 allocation rate. 1.19 splashes and wording.
- **1.19.4**: Telemetry Data and Credits & Attribution in Options. 1.19.3's creative tabs, Panorama Scroll Speed. Damage Tilt, Glint Speed and Strength. Auto-Jump off by default.
- **1.20**: The cherry grove panorama. The redrawn title logo and its larger "Java Edition". 1.20 splashes and wording.
- **1.20.5**: No more dirt: every menu, the loading screen and Saving world draw over the blurred panorama, or the
  blurred world in game. Menu Background Blur. F3 + 1 and F3 + 2 charts (1.20.2).
- **1.21.2**: Reduce FPS when (Video Settings). High Contrast Block Outlines. Item rarity colors in tooltips. Air bubbles that pop.
- **1.21.11**: 1.21.11's panorama. 1.21.9's Loading terrain with a progress bar. Video Settings in Display, Quality & Performance and Preferences sections. 1.21.9's reworked F3 and Debug Options. Invert Mouse X, Sprint Window, chat drafts.
- **26.4**: The Deep Freeze panorama. 26.2's icon rows on the title and pause screens, with 26.4's Other Players.
  26.3's bold section headers. Exclusive Fullscreen. F3 at its own GUI scale. Improved Fog.

Every option, F3 key and wording change by version: [CORE_FEEL.md](CORE_FEEL.md) and [PRESENTATION.md](PRESENTATION.md).

Regenerating the shots: `BACKPORTCORE_LOOKSHOTS=<version> ./gradlew runClient -Pselftest=all` (`selftest/ClientLookShots`) saves
`eclipse/screenshots/look-<version>-*.png`. Build again afterwards: a self-test run leaves an unobfuscated jar in `build/libs`.
