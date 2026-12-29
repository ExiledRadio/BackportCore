# Presentation: each version's look and feel

The look of the game follows the newest installed backport, as vanilla's did at that version. Backport Core
owns every single-slot piece (the panorama, the world-loading screen, the options screens, the splash list,
the menu music, the F3 keys, the fog) and builds each from its own pieces of each version and what the installed
backports contribute, so they never fight. Package `com.exiledradio.backportcore.presentation`; the client-only parts
are in its `client` subpackage. Since Core 1.1.0.

With no backport installed, the newest version is 1.12.2 and the game looks exactly as 1.12.2 does: every
hook calls vanilla's own code.

## Core's own pieces of each version (Core 1.4.7)

Each version's look and feel that is not tied to one backport's content is Core's: options, F3 keys and text, command
suggestions, fog steps, loading and dimension screens, splashes, wording, title and startup logos, widgets and other
small GUI sprites. `presentation.versions.CoreLooks` registers `Look113` to `Look121` (client parts in
`versions.client`) with `Presentation.core(version)`, which returns a `Contribution` like `version` but does not
declare the version installed: its pieces apply once the newest installed backport is that version or later (Caves &
Cliffs alone has 1.13's command suggestions and 1.16's F3 + F4). `installed()` lists Core's contribution of a version
before the backports' of the same version (`Contribution.isCore()`, `Presentation.coreContribution(version)`). An
option added to Core's contribution is marked `ownedByCore()`. Option ids stay the backports'
(`updateaquaticbackport:auto_suggestions`), so saved values carry over. Backports keep music, panoramas and pieces tied
to their content. What moved: `docs/CORE_FEEL.md`.

An older backport jar that still registers its copy: its option with the id of one Core owns follows Core's
(`PresentationOption.mirror`, `canonical()`: one button, one value); its F3 text, fog or music step of the same version
and name is left out (`OrderedSteps`); single-slot pieces resolve to the same thing; Core leaves its own event handler
or patch off while the older jar's class is on the class path (`LegacyCopies.present`, `coreRuns`).

## The Look & Feel switches (Core 1.4.0)

Each part of the look resolves at its own version, `Presentation.newest(LookArea)`: the newest installed version,
stopped at Core's **Newest Look** (`lookAndFeel.newestLook`: Latest or a version), or 1.12.2 while **Use the Newer Look
and Feel** (`lookAndFeel.newerLook`) or that part's own switch is off. `Presentation.newest()` and `isAtLeast(version)`
are the whole look's (the master switch and Newest Look); `installedNewest()` is the newest installed version whatever
the switches, for content. A dedicated server ignores the switches: each player chooses their own look.

**An author's look (Core 1.5.0).** A mod or modpack can make the game look like a version with no backport of it
installed: `Presentation.requestLook("1.20")` from pre-init or init, or Core's **Look Version** setting
(`presentation.lookVersion`, for modpacks). The look then reaches that version from Core's own pieces of each version
(`core(version)`: panorama, menus, options screens, splashes, chat, F3 and the rest), as if a backport of it were
installed; content still comes only from installed backports (`installedNewest()` is unchanged). The newest request or
setting wins, a newer installed backport still sets the look, and Newest Look and the switches still apply on top
(`lookTop()` is the version the look can reach, `requestedLook()` what authors asked for). A dedicated server ignores it. For modpack
authors, with screenshots of each version: [LOOK_VERSIONS.md](LOOK_VERSIONS.md).

**Single features (Core 1.5.0).** One small feature on or off whatever the look: Core's `features` settings and
`Features.request`, listed in [FEATURES.md](FEATURES.md).

```java
@Mod.EventHandler
public void preInit(FMLPreInitializationEvent event) {
    com.exiledradio.backportcore.presentation.Presentation.requestLook("1.16"); // the game looks like 1.16
}
```

| `LookArea` | Switch | What resolves by it |
|---|---|---|
| `LOADING` | `loadingScreens` | `loadingRevision()`: the world-loading screen, the backports' drawers too |
| `STARTUP` | `startupScreen` | the startup screen, its logos, Monochrome Logo |
| `TITLE` | `titleScreen` | panorama, overlay, motion, logo (P29), fade-in, Accessibility button, Panorama Scroll Speed |
| `SPLASHES` | `splashes` | the splash list, Hide Splash Texts |
| `MENUS` | `menus` | menu backgrounds, button text, `widgets.png` and other GUI textures, pause and death screens, world backups, multiplayer warning, 60 fps menus |
| `OPTIONS` | `optionsScreens` | Accessibility, Mouse, Controls and Key Binds screens, the options on them |
| `VIDEO` | `videoSettings` | Video Settings' layout, removed entries, its options |
| `CHAT` | `chat` | command suggestions, the chat options |
| `DEBUG` | `debug` | F3 keys, `DebugText`, Debug Options, debug key binds |
| `TOASTS` | `toasts` | the recipe toast's icon (P66), toast textures, Music Toast |
| `INVENTORY` | `inventory` | 1.19.3's creative tabs (P47), creative order, slot highlights (P23), container and recipe book textures, Operator Items Tab |
| `MUSIC` | `music` | menu music, `GameMusic`, the Music and Sounds options, 1.14's sound channels |
| `SKY` | `sky` | `FogPipeline`, 1.21.2's clouds, 26.1's lightmap (P65) |
| `WORDING` | `wording` | `vanillaText` |
| `TEXTURES` | `textures.modernTextures` | the texture layers, and other replaced assets |

A replaced asset belongs to a part by its path (`LookArea.ofAsset`). An option belongs to its screen's part (Video
Settings, Chat, Music and Sounds, else the options screens) unless it names one with `option.area(LookArea.X)`. Code
that only shows while an option `isShown()` follows its part.

A backport's own drawing asks `Presentation.isAtLeast(LookArea.LOADING, "1.20.5")` (its part) or `isAtLeast("1.20.5")`
(only the master switch and Newest Look). A backport's `@Config` boolean that only changes the look joins the Look & Feel
page with `@Setting.Look("music")` (sections: loading, title, menus, video, chat, debug, toasts, inventory, music, world,
backports); the family's existing ones are listed by name in `settings.LookFeelPage.KNOWN`.

## What each backport calls

Once, from pre-init or init, on both sides (everything on a `Contribution` is plain data):

```java
Contribution v = Presentation.version("1.14");   // the release your backport brings
```

Then add your version's pieces to `v`. Every method is chainable; leave out what your version did not change, and
what Core already has of it (`docs/CORE_FEEL.md`): Core makes the same calls on its own contributions.

| Piece | Call | Notes |
|---|---|---|
| Panorama | `v.panorama("modid:textures/gui/title/background/panorama_")` | Six faces, `panorama_0.png` to `_5.png` (front, right, back, left, top, bottom, as vanilla's), shipped in your jar. Since 1.5.0 Core has each version's own as well (`CoreLooks.PANORAMAS`), so Look Version shows it with no backport. |
| Custom panorama | `Presentation.customPanorama("modid:textures/gui/title/background/panorama_")` | For a mod or modpack that is not a backport: shown above every version's, without declaring a version. Optional `Presentation.customPanoramaOverlay(location)`. [CUSTOM_PANORAMA.md](CUSTOM_PANORAMA.md). |
| Panorama overlay | `v.panoramaOverlay(new ResourceLocation("modid", "textures/gui/title/background/panorama_overlay.png"))` | 1.13+'s gradient over the panorama, drawn as a 16 by 128 texture stretched to the screen. Without one, 1.12.2's two gradients stay. |
| Splashes | `v.addSplashes("...", ...)`, `v.removeSplashes("...")`, or `addSplashes(ResourceLocation)` / `removeSplashes(ResourceLocation)` (one splash per line) | A changed splash is a removal plus an addition. `{PLAYER}` is the player's name in capitals (1.14's "IS YOU"). Splashes naming a Java or OpenGL version are ignored, both ways. |
| Options | `v.option(new ToggleOption("modid:name", "options.key", OptionScreen.VIDEO, true))` | Also `SliderOption(id, label, screen, min, max, step, default)` and `CycleOption(id, label, screen, names, valueKeys, default)`. `since` defaults to your version; `.until("1.17")` hides it from that version; `.after("RENDER_CLOUDS")` places it after a vanilla entry (its `GameSettings.Options` name) or another option's id. Read the value with `get()`; `onChange(...)` hears changes. |
| Changed defaults | `v.gameOptionDefault("autoJump", "false")`, `v.optionDefault(option, "0.5")`, `v.defaultAction("key", runnable)` | Applied once per instance, then the player's (below). |
| Loading screen | `v.loadingScreen(LoadingRevision.X)` | Only for a revision Core's table does not put at your version; Core already knows vanilla's. |
| Menu music | `v.addMenuMusic("modid:music/menu/track", 1)`, `v.addMenuMusic(name, 1, 0.4F)`, `v.removeMenuMusic("minecraft:music/menu/menu1")`, `v.removeMenuMusic("music/game/wending")` | Sound names as sounds.json writes them; the `.ogg` sits under `assets/<modid>/sounds/`. Streamed, weighted, at the volume given (1.2.0; full by default). A removal without a namespace removes that path whichever mod plays it (1.2.0). |
| F3 keys | `v.debugKey(Keyboard.KEY_C, "debug.copy_location.help", () -> {...; return true;})`, `v.removeDebugKey(Keyboard.KEY_F)` | LWJGL 2 key codes. Register the action from client code (it runs on the client thread, no screen open). `PresentationHooks.debugFeedback("key", args)` prints vanilla's yellow "[Debug]:" line. |
| Vanilla assets | `v.replaceAsset("textures/gui/widgets.png", new ResourceLocation("modid", "textures/gui/widgets.png"))`, and the shorthands `v.titleLogo(rl)` (`minecraft.png`) and `v.startupLogo("textures/gui/title/mojangstudios.png", rl)` | Core's own resource pack serves `minecraft:<path>` from the newest version that replaces it, above vanilla's default pack (a player's resource packs still win). Read from the jar that registers it. |
| Vanilla text | `v.vanillaText(new ResourceLocation("modid", "vanilla_text"))` | `assets/modid/vanilla_text/<code>.lang`, vanilla's keys only. Composed into `minecraft:lang/<code>.lang`, oldest version first, so the newest wording wins whatever the mod load order. Keep vanilla keys out of the mod's own `lang/`. |
| Title Accessibility icon (1.14) | `v.titleAccessibilityIcon(rl)` | Vanilla's 32 by 64 `accessibility.png`. The button shows from 1.14 with the newest icon. |
| Multiplayer warning (1.15.2) | `v.multiplayerWarning("multiplayerWarning.header", "multiplayerWarning.message", "multiplayerWarning.check")` | Shown before the server list from the title screen until dismissed for good (`backportcore:skip_multiplayer_warning`). The wording is whatever the newest version's text says. |
| Creative order | `v.creativeOrder(new ResourceLocation("modid", "creative_order.txt"))` | One `modid:name` or `modid:name@meta` per line; every tab is sorted by the newest file, unnamed items after. No backport uses it: their items' places come from `creative.CreativePlacement` (`docs/CREATIVE_TABS.md`), and 26.3's order is Core's own (below); a file here would sort over both. |
| Command suggestions (1.13) | `v.commandSuggestions(autoSuggest)`, `v.commandSuggestionLook(look)` | Turns on 1.13's suggestion list in the chat box (`presentation.client.ChatSuggestions`). `autoSuggest` is the version's "Command Suggestions" `ToggleOption`, registered with `option` too; off, the list shows on Tab. `SuggestionLook` is the list's colors and rows, plain data, so a later version can draw it its own way (1.13.2's by default). |
| Option polish | `option.tooltip("options.x.tooltip")`, `option.alsoOn(OptionScreen.VIDEO)`, `slider.zeroKey("options.off")`, `slider.wholeLabel("options.chat.delay", "options.chat.delay_none")` | 1.16's tooltips (wrapped at 200 pixels), one option on two screens (one value), "OFF" at zero, and labels that are one sentence. |
| Option polish (Core 1.4.4) | `toggle.valueTooltips("x.on.tooltip", "x.off.tooltip")`, `toggle.defaultFollows(() -> ...)`, `option.availableWhen(() -> ...)` | A tooltip for each value of a toggle; a default that follows the installed versions until the player sets it (nothing saved till then); an option shown only while the game can honor it. |

Client-only registrations, from the backport's client proxy:

| Piece | Call | Notes |
|---|---|---|
| Fog | `FogPipeline.add("1.13", "underwater visibility", step)` | `FogPipeline.Step` has `colors`, `density` and `distance`, each optional. Steps run oldest version first, each seeing what the ones before did. |
| Loading screen drawer | `LoadingScreens.register(LoadingRevision.BORDERLESS_1_21, drawer)` | Registers or replaces a revision's drawer. Core draws 1.13's, 1.14's, 1.16's, 1.20.5's and 1.21.9's (the last two since 1.4.7); 1.21's has none and shows 1.20.5's. |
| Debug text (F3) | `DebugText.add("1.15", "no chunk updates", lines -> ...)` | Each step edits `lines.left` and `lines.right` in place, oldest version first, before other mods add their lines (Forge's `RenderGameOverlayEvent.Text`). |
| In-game music | `GameMusic.add("1.13", "under water", s -> { if (...) s.choose(new GameMusic.Track(event, 12000, 24000, false)); })` | The choice starts as 1.12.2's (`getAmbientMusicType`); each version's step may change it. Core's ticker (1.16.5's `MusicManager`, each track saying whether it cuts off another) replaces vanilla's once a step exists. |
| Sky and clouds | `FogPipeline.add(version, name, step)` with `sky(Sky)` / `clouds(Clouds)` | Patches P15 and P16: the sky dome, the fog's blend with the sky, both cloud passes and the camera-above-clouds test. |

Core resolves everything lazily, so the order backports load in does not matter. The game's one resource load at
startup runs before the backports' pre-init, so Core reads the languages again (and any replaced texture already
loaded) once every mod has loaded. The version that ships 1.13's underwater music hands Core its event
(`GameMusic.setUnderWater`), so later versions' music rules can ask for it.

Since Core 1.2.0:

| Piece | Call | Notes |
|---|---|---|
| Per-value tooltips | `cycle.valueTooltips("key.a.tooltip", "key.b.tooltip")` | One per value; null falls back to `tooltip`. |
| Greyed out | `option.activeWhen(supplier, "key.inactive.tooltip")` | Shown but not pressable while the supplier answers false, with that tooltip (or its own). Since 1.4.5. |
| High Contrast pack | `v.highContrast(new ResourceLocation(modid, "vanilla/high_contrast"))` | A folder laid out as the pack's `assets/minecraft/`; the newest installed version's is served while High Contrast is on. Since 1.4.5. |
| Minecart Improvements | `Presentation.setMinecartImprovements(() -> ...)` | True in a world with the experiment: Rotate With Minecarts is pressable and turns the camera. Since 1.4.5. |
| Blurred panorama | `PanoramaRenderer.renderBlurred(screen, PanoramaRenderer.MENU_BLUR)` (client) | 1.20.5's menu panorama, by 1.12.2's `shaders/post/blur.json`; sharp where shaders cannot run. |
| Menu tile | `MenuBackground.menuTile(x, y, width, height)` (client) | 1.20.5's `menu_background.png` tile (or its color) over a rectangle, for a screen drawn outside the GUI loop. Since 1.4.7. |
| Sunrise | `FogPipeline.add(version, name, step)` with `sunrise(Sunrise)` | Patch P24: the glow's RGBA (a copy), or null for none. |
| Cloud timing | a step returning true from `cloudsFollowWorldTime()` | Patch P25: clouds drift by world time. |
| Slot highlight sprites | `v.replaceAsset("textures/gui/sprites/container/slot_highlight_back.png", rl)` and `_front` | Patch P23 draws them from 1.21.2 once both are supplied. Core's own 1.21.2 piece supplies them since 1.4.7. |
| Music toast sprites | `v.replaceAsset("textures/gui/sprites/toast/now_playing.png", rl)`, `icon/music_notes.png` | The toast shows once they are supplied (Core's own 1.21.6 piece since 1.4.7); names from `music.<path>` lang keys (1.12.2's tracks by their 1.20.5 names, in Core's lang). |

Core's own options from 1.21.x (shown from the version that added them): Music Frequency, Music Toast and UI
(Music and Sounds, 1.21.6), Attack/Destroy and Use Item/Place Block Hold or Toggle (Controls, 1.21.9), Cloud Distance
(Video Settings, 1.21.6), and 1.21.11's Preset, See-Through Leaves, Weather Effect Radius, Texture Filtering,
Anisotropic Filtering, Show Vignette and Chunk Fade Time (below). Menus without a world run at 60 frames a second
from 1.21.2 (P22).

| Piece | Call | Notes |
|---|---|---|
| A vanilla asset's version | `contribution.replacedAssets()` | The assets that version replaces, by path. |
| A slider's value text | `slider.valueText(v -> ...)` | 1.21.11's "Anisotropic Filtering: 4x" shows 2 to the saved value. |
| An option's name | `option.path()` | The id without its namespace. Options named after vanilla's (`toggle_crouch`) follow vanilla's moves between screens, and the presets set them. |

A copy of one of vanilla's options is named after vanilla's own (Core's `trickytrialsbackport:inactivity_fps_limit`,
`buzzybeesbackport:toggle_crouch`, `netherupdatebackport:entity_distance_scaling`, or a backport's `<modid>:<name>`):
Core places it by that name on 1.21.11's Video Settings, moves it as vanilla moved it, and the graphics presets set it.

## How each piece resolves

* **Newest version**: `Presentation.newest()`, the highest registered version (`GameVersion`, compared
  number by number: 1.14 = 1.14.0 < 1.14.1 < 1.15). `Presentation.isAtLeast("1.16")` asks about it.
* **Panorama**: Core's `presentation.panorama` setting (`config/backportcore.cfg`): `LATEST` (default, the
  custom panorama when there is one, otherwise the newest installed version with faces), `CUSTOM`, a version
  (`1.14`, or `1.12.2` for 1.12.2's own faces), or `ROTATE` (a different one each launch, never last launch's,
  the custom one included). The custom panorama is the first found of `config/backportcore/panorama/`, a mod's
  `Presentation.customPanorama(prefix)` and a resource pack's `backportcore:textures/gui/title/background/custom/`
  ([CUSTOM_PANORAMA.md](CUSTOM_PANORAMA.md)); it shows in 1.12.2's look too. Once any backport is installed the title screen draws
  it as 1.13 does (patch P6): sharp, an 85 degree view, a full slow turn, restarting with each new title
  screen. 1.19.3's Panorama Scroll Speed (Core's own option, shown from 1.19.3) scales the turn.
* **Overlay**: the newest installed version's that has one.
* **Lists** start from 1.12.2's and apply every installed version's removals and additions, oldest first:
  splashes, menu music, F3 keys, defaults. A version's removal takes effect only when that version is
  installed, and a later version can bring a removed item back.
* **Loading screen**: vanilla's revision at the newest version (`LoadingRevision.forVersion`): 1.13's
  "Preparing spawn area: N%", 1.14's chunk-status grid (43 by 43, 1.14.4's colors, `LoadingStatus`), 1.16's
  "Reading world data..." then the grid; 1.20.5's over the blurred, darkened panorama (`LoadingScreen1205`) and
  1.21.9's "Loading terrain..." with a progress bar and a 35 by 35 grid (`LoadingScreen1219`), both Core's since
  1.4.7. 1.21's has no drawer and shows 1.20.5's. 1.20.5's dimension change screens (`DimensionScreen1205`) fill the
  screen with the nether or end portal. 1.12.2 generates a chunk in fewer steps than 1.14, so the grid shows generated, populated,
  ready-to-light and full (`SpawnProgress`); the percentage is 1.12.2's own count of the area prepared: 25 by 25, or
  5 by 5 with Trails & Tales Backport's spawn chunks. The grid shows from the moment the server makes the overworld,
  redraws every 16 ms from 1.14 on (patch P100), and keeps the final picture until the screen closes.
  With no spawn chunks (Tricky Trials Backport's default, 1.21.9's rule) the screen works as 1.21.9's: it stays up
  through the join (`JoinLoadingScreen`), the grid centered on the joining player's chunk and filling as a square from
  the 11 by 11 chunks the player's 7 by 7 needs, the bar 10 of 59 for the server's start plus one per full chunk of the
  7 by 7. It closes once all 49 are full and the player's section is built on the client (30 seconds at most), then
  500 ms later.
* **Options** show while the newest version is at or after their `since` (and before `until`), on their
  screen, or on its fallback when that screen does not exist at the newest version (`OptionScreen.resolve`).
  Where they go:
  * Options: the free row above Done. From 1.14, "Accessibility Settings..." takes Snooper Settings' place.
  * Video Settings: the scrolling list, after the entry each names, or at the end.
  * Controls: the row above the key list (two slots from 1.14, when "Mouse Settings..." and Auto-Jump take
    the first row).
  * Chat, Music and Sounds, Skin Customization: the two-column grid continues; what is below it (Done, and on
    Skin Customization OptiFine's "OptiFine Cape...") moves down.
  * Accessibility (1.14, falls back to Chat) and Mouse Settings (1.14, falls back to Controls): Core's own
    screens in 1.14's layout, with vanilla's settings that moved there (narrator, subtitles, chat opacity,
    Auto-Jump; sensitivity, invert mouse, touchscreen) and the backports' options. When they do not all fit above
    Done (the whole family on a small window), they scroll as 1.16's options screens do: a list from y 32 to 32 above
    the bottom, rows 25 tall, Done or Accessibility's footer below.
  * Online Options (1.18) is built (1.4.5). Key Binds (1.18) and Font (1.20.5) take no options yet: theirs show on
    Controls and Options.

  Values are saved in `config/backportcore/options.txt` (`id:value` lines, kept for options no installed mod
  registers). Vanilla's own entries keep 1.12.2's order and names; a version's renames belong in its
  backport's lang file.
* **Defaults** apply once per instance, oldest version first (a later version wins for the same setting),
  and are recorded in `config/backportcore/applied_defaults.txt` so they never apply again. A client applies
  them when the title screen first shows (vanilla settings by their options.txt keys, then
  `GameSettings.loadOptions`); a dedicated server applies the non-vanilla ones as it starts.
* **Menu music**: when vanilla's ticker starts `music.menu`, the sound is swapped for a pick from the pool and
  the ticker is told, so vanilla's delays between tracks stay.
* **F3 keys** (patch P7): once a version changes the map, every F3 combination goes through it; F3+Q lists
  the map, letter keys alphabetically, then the others in the order added.

## What Core decides by version (no registration)

Core knows vanilla's own screens at each version (`VanillaRevisions`), as it knows the loading screen's, so a
change one version made stays made when only a later backport is installed:

* **Startup screen** (1.14: white, `mojang.png` 256 by 256, the red bar; 1.16: red `0xEF323D`, the Mojang
  Studios logo in two halves, a white bar; 1.17's Monochrome Logo: black). Drawn when each resource load
  ends (the game's last one at startup, F3+T, resource packs), covering the screen with the bar full for one
  second, then fading for one second over what is beneath. Its logo is the newest `startupLogo` (Core's own for
  each version since 1.4.7).
* **The start with Forge** (1.9.4, `client.start`, P361): while the mods and the game load, the screen that version's Forge
  shows, over Forge 1.12.2's bars (setting `lookAndFeel.forgeStartScreen`), read from Forge's own source:

  | Look | Screen | Read in Forge |
  |---|---|---|
  | 1.12.2 | Forge 1.12.2's bars, untouched | |
  | 1.13 | white with Mojang's logo, no text (Forge's bars are commented out) | 25.0.223 |
  | 1.14, 1.15 | small text on white and the memory in use; the logo and red bar join once the resources load | 28.2.30, 31.2.62 |
  | 1.16 | the same on red, Mojang Studios | 36.2.42 |
  | 1.17 to 1.19.4 | Mojang Studios only (Forge's text is commented out) | 37.1.1 to 45.4.5 |
  | 1.20 to 1.21.4 | the window with the memory bar, progress bars, log, version and anvil; the logo and "Minecraft Progress" join once the game itself loads; it fades into the title screen | 47.4.0 to 54.1.22 |
  | 1.21.5 on | that window without the logo while the mods load, then the plain Mojang Studios screen | 55.1.18 to 68.0.2 |

  Forge 46 for 1.20 itself still had 1.19.4's; 1.20 follows 1.20.1. The numbers are this start's: Java's memory, the bars of
  `ProgressManager` (the innermost bar's title and progress, the log from their messages), `1.12.2-` and the running Forge's version, the
  number of loaded mods. "The game itself loads" is Forge's third step, after pre-init. Forge's April 1 squirrel is left out.
  `ForgeStartScreen.frame()` runs on Forge's splash thread, in its context, so nothing there may use `GlStateManager`, the texture
  manager, `Presentation` or `CoreConfig`: `StartLook` reads the settings from the files, and the newest installed version is the one the
  last start saved (`backportcore:start_top` in `options.txt`). So after a backport is added or removed the old look shows for one more
  start, and on the first start Forge's bars show until Forge has listed the mods. Cleanroom's own
  drawing stays while it asks a question.

  **A pack's own start screen is never covered** (`PackScreen`): with any value of `config/splash.properties` changed from Forge's (colors,
  textures, `enabled=false`), Mojang's logo, Forge's picture or the font in the folder it names (`resources`),
  or a mod that changes Forge's screen (CustomLoadingScreen, Splash Animation, Modern Splash and others, told by their
  transformers, or by Forge's own screen never drawing), Core draws neither the start nor the startup screen above, on no load; the log says why. RLCraft and Dregora do the first. An error
  is logged once and leaves Forge's bars. Font, anvil and licenses: `licenses/start_screen.txt` in the jar; `tools/startfont` makes the font's texture. Texture packs do not count: 1.12.2 never takes its start screen from them, and packs for newer versions bring Mojang's logo.
* **The start on Android** (P470, `client.start.MainThreadStart`): the launchers turn Forge's screen off, which draws from a second graphics
  context. There the game's thread draws the same window itself. `StartTick.poll` is called for every class loaded, every ResourceLocation and
  ItemStack made and every mod class Forge reads; it draws when 20 ms are over (longer when a picture is dear). Rules: nothing drawn from
  `poll` may load a class of the game (the first pictures come from Forge's steps), and all graphics state is put back. A phone's window
  holds nothing of the last picture once it is shown, so a picture is only shown when `StartDrawer.arrived` has read a mark of it back
  from the window, and none is drawn while a display list is recorded. On a PC:
  `-Dbackportcore.startWindow=main` with `enabled=false` in `config/splash.properties`.
* **Title screen**: 1.13's fade-in on the first start (panorama at once, the rest over the next second); 1.14's
  Accessibility button (with an icon registered).
* **Video Settings**: 1.13 removes 3D Anaglyph (off) and numbers GUI Scale (Auto, 1, 2 ... up to what the window
  fits); 1.14 removes Use VBOs (on).
* **Pause menu** (1.14): 1.14.4's 204-wide grid with Give Feedback and Report Bugs; Forge's Mod Options moves below.
  26.2: one row of 20 by 20 icon buttons (`VanillaRevisions.pauseIconRow`, `MenuScreens.pause262`), 26.2's and 26.3's:
  Report Bugs, Give Feedback, Friends, Player Reporting, with sprites a backport supplies (`pause_menu/bug`,
  `pause_menu/social_interactions`, `friends/friends`, `pause_menu/player_reporting`). Friends and Player Reporting
  (Mojang's online services) show 26.3's system toast (`SystemToasts`, sprite `toast/system`): "Not available in this
  version".
* **Creative tabs** (1.19.3, `creative.client.ModernTabs`, P47): the creative menu's first page shows 1.19.3's tabs
  (Building Blocks, Colored Blocks, Natural Blocks, Functional Blocks, Redstone Blocks, Tools & Utilities, Combat,
  Food & Drinks, Ingredients, Spawn Eggs, Operator Utilities with Controls' Operator Items Tab), each listing 1.19.3's
  items in 1.19.3's order (26.3's from 26.3), other mods' tabs on the pages after (`docs/CREATIVE_TABS.md`). The tab
  sprites are 1.19.3's `textures/gui/container/creative_inventory/tabs.png` (26-pixel tabs), Core's own 1.19.3 piece
  since 1.4.7 (Wild Update's before).
* **Creative order on 1.12.2's tabs** (26.3, `creative.client.ModernOrder`): every vanilla tab in 26.3's creative order, 1.12.2's tabs
  reading 26.3's (`docs/CREATIVE_TABS.md`). Before 26.3, 1.12.2's order with the backports' items by their neighbors.
* **Spawn eggs** (1.21.5, `client.SpawnEggModels`): with the textures part at 1.21.5 or later, `minecraft:spawn_egg` draws
  each mob's own egg (`item/<mob>_spawn_egg`, 26.3's, untinted) from the modern pack's `modern-1.21.5` layer
  (`tools/textures/eggs.py`): 1.12.2's mobs by their names today (`zombie_pigman` lays `zombified_piglin_spawn_egg`), a
  backport's mobs by the vanilla egg their creative placement names (`CreativePlacement.placeSpawnEggs` /
  `placeSpawnEgg`, so a backport ships no egg textures and calls nothing new). The egg's own model is wrapped (an override
  list), not replaced: other mods' eggs, and every egg before 1.21.5, keep 1.12.2's two tinted layers.
* **Death screen** (1.15): a hardcore death screen's second button reads "Title screen".
* **Question and message screens** (Core 1.4.5, `MessageScreens`, `VanillaRevisions.ConfirmLayout`, `.MessageScreen`,
  `.DisconnectedLayout`): 1.12.2's own screen objects, their buttons moved on `InitGuiEvent.Post` and their text drawn in
  place of `drawScreen` (exact classes only; a subclass draws its own). `GuiYesNo`: 1.17 (buttons at
  `clamp(90 + message + 12, height / 6 + 96, height - 24)`), 1.19.1 (title at `clamp((height - message) / 2 - 29, 10, 80)`,
  message 20 below, buttons 20 under it), 1.21.6 (26.3's `ConfirmScreen` column: title, message to `width - 50` and 15
  rows, the 150-wide buttons 4 apart 16 further down, 8 between the three, centered; an empty message has no line).
  "Saving world" leaving a singleplayer world (`WorldLoadingScreen`, while the internal server saves): 1.13 at 70 over
  the dirt, 1.20.5 centered in a black box 12 larger with a `0xA0A0A0` frame over the menu background, 1.21.11's box
  with its top at `height / 2 - 4` (26.3's `FocusableTextWidget`). `GuiDisconnected`: 1.20 (cells padded 10, reason
  white, 150-wide button), 1.21 (the button 200 wide, padded 2). `GuiMemoryErrorScreen`: 1.20.5's 33-high header and
  footer, the message in a 300-wide framed box (`outOfMemory.title`, `.message` from a backport's vanilla text).
  `GuiScreenWorking`: 1.14 drops the second line until there is a stage and progress.
* **Widgets** (Core 1.4.5, `Widgets`): sliders' handles take the hovered row under the mouse (1.14, P62) and focused text
  fields a white frame (1.16, P61); 1.20.2's check box from a backport's `widget/checkbox` sprites (17 square, white
  framed after a click). 26.3's `slider`, `slider_handle`, `text_field`, `scroller` and `scroller_background` sprites
  are 1.12.2's drawing (with the family's `widgets.png`) pixel for pixel, so only those states differed.
* **End credits** (1.17, Core 1.4.5, `Credits`): `texts/credits.json` and `postcredits.txt`, when a backport supplies
  them, read as 26.3's `WinScreen` does into 1.12.2's screen. 26.3's vignette, logo and 256-wide column are not drawn.
* **Buttons** (1.15): white labels, hovered or not (P12). The highlight texture is 1.15's `widgets.png`, Core's own
  since 1.4.7 (Buzzy Bees' before).
* **Chat** (P13, P14): Core's own options, 1.14's Text Background Opacity and Text Background, 1.16's Line Spacing
  and Chat Delay (player chat only, "[+N pending lines]"), on Accessibility and Chat Settings in 1.16.5's order.
* **Accessibility Guide** (1.16.4): at the bottom of Accessibility Settings, beside Done.
* **World list** (1.13): Edit World's Make Backup (a zip in `.minecraft/backups`) and Open Backups Folder, and
  Optimize World (Core 1.4.4, `OptimizeWorldScreens`, `worldupgrade.WorldOptimizer`): 1.13's question (Create Backup
  and Load / I know what I'm doing! / Cancel; 1.14 adds Erase Cached Data, 1.21.2 names the first button Create Backup
  and Optimize), then 1.13's progress screen (the converted, skipped and total counts, a bar per dimension in 1.16.5's
  colors, the stage, the counter and percentage, Cancel). Like 1.13's `WorldOptimizer`, it reads every chunk of every
  dimension (`region`, `DIM-1`, `DIM1`, then any `DIM<n>`), runs it through the game's data fixer (Forge's, with each
  mod's fixes) and writes back only chunks older than the game (`DataVersion` under 1343 or a mod's `ForgeDataVersion`
  under that mod's); the rest count as skipped. Erase Cached Data writes every chunk with `LightPopulated` false (the
  game lights it again) and its height map worked out again from its blocks by `level.dat`'s block ids (1.14 drops
  `Heightmaps`; 1.12.2 needs one). 26.1's world upgrade screen (`FileFixerProgressScreen`) moves 26.1's own files when
  an older world opens; a 1.12.2 world has nothing to move, so it has no counterpart.
* **Game Rules** (1.16, Core 1.4.4, `gamerules/`): Create World's Game Rules button (1.16.5's place: at the left of
  the main page's last row, More World Options moved to its right) opens `GameRulesScreen`: 1.16's layout (title at
  y 20, the list from y 43, Done and Cancel), 1.20.5's 33-high header and footer, 26.1's 36-high header with a search
  box (a rule's id, name, category or description). Rows as 26.x's: the category (bold, yellow; underlined from 26.1),
  then each rule's name (wrapped at 170) with an ON/OFF button or a 44-wide number box (red while not a valid number;
  Done is off meanwhile), and the tooltip: the id in yellow, the description, "Default: x". `GameRuleTable` holds
  26.3's category, order, name key and bounds for 1.12.2's rules and the 33 the backports add (shown on Create World
  when the mod is installed); `disableElytraMovementCheck` and `disableRaids` show as 26.3's turned-around rules;
  others show under Miscellaneous by their ids; `gameLoopFunction` (a function name) has no row. The chosen rules wait
  for the new world's overworld to load (`NewWorldRules`, lowest priority, so after the backports add theirs). In a
  world, `GameRulesScreen.inWorld(parent)` (26.3's `InWorldGameRulesScreen`, Game Drops Backport's World Options) asks
  the server on channel `backportcore_rules`, shows "Retrieving game rules...", sends the changed rules on Done (asking
  first when leaving with changes); the server answers and applies only for permission level 2, as `/gamerule` does.
* **Data Packs** (1.16; Core 1.9.0, `datapack.client.DataPackScreen`, `NewWorldPacksClient`; only with
  `dataPacks.enabled`): 26.4's `PackSelectionScreen` for a new world. Two lists 200 wide, 15 from the middle (closer in a window under 430 wide), rows 36
  high, the topmost pack first and Default last; icon, name, description with "(world)" or "(all worlds)"; 1.12.2's own
  arrows (`resource_packs.png`, today's art); the red row, its two lines and the question for a pack made for another
  version; the search box from 1.19.4's look; Open Pack Folder and Done. Escape keeps the choice, as Done. The folder is
  watched, a change shows a second after it is still. Files dropped on the window are asked about, copied, and those that
  are no pack named (`FileDrops`): through GLFW or SDL on Cleanroom; LWJGL 2 has no file drops, so on Forge there
  are none and the gray line is "(Place pack files here)" (1.9.0 took them from Windows with a message hook). Tab, the
  arrows, Space or Enter and Shift with Up or Down work the rows as in 26.4; 1.12.2's
  buttons take no keyboard focus, so Tab goes round the search box and the lists only. Core's own: yellow lines for
  the one thing that still needs the global folder (a new banner pattern at Village & Pillage's loom) and files that are no pack.
  On 1.12.2's Create World (tabs off) the button is above More World Options, beside Game Rules when that is there.
  What the choice does: `docs/DATA_PACKS.md`.
* **Create New World** (1.19.4, 23w05a; Core 1.4.5, `VanillaRevisions.createWorldTabs`, `presentation.client.CreateWorldTabs`):
  one screen of three tabs laid out as 26.3's `CreateWorldScreen`. Game: World Name (its box 208 wide, the save folder
  as its tooltip), Game Mode, Difficulty, Allow Commands, a column 210 wide. World: World Type and Customize (150 each,
  10 apart), the seed (308, "Leave blank for a random seed" while empty), Generate Structures and Bonus Chest (44-wide
  ON/OFF at the right). More: Game Rules (Core's Game Rules screen), Data Packs (1.9.0, below), then any button another mod added. Each tab's
  content sits a sixth of the way down the free height; the tab bar is up to 400 wide less 28, three even tabs; Create
  New World and Cancel in the footer. Experiments is left out (no 1.12.2 counterpart).
  * 1.12.2's `GuiCreateWorld` stays the screen and its fields stay authoritative: its own buttons are moved onto the
    tabs each frame (their words rewritten as 26.3's, "Game Mode: Survival"), its own `actionPerformed` changes the
    settings and makes the world, so the settings are 1.12.2's for the same choices (Creative still turns commands on
    until Allow Commands is clicked; Hardcore locks Allow Commands and Bonus Chest off). The Game tab is 1.12.2's main
    page (name box), World and More its More World Options page (seed box). Only `drawScreen` is replaced. A subclass
    of `GuiCreateWorld` keeps its own screen.
  * Difficulty (on the Game tab from 23w05a) starts at the Difficulty option, which is what 1.12.2 gives a new world;
    another choice waits for the new world's first tick (`gamerules.NewWorldDifficulty`, as the in-game Difficulty
    button sets it); joining then copies it into the option, as 1.12.2 does for any world. Hard and inactive in Hardcore.
  * Before 1.20.5: 1.19.4's light dirt (`light_dirt_background.png` from a pack, else 1.12.2's dirt at 0.3), a black
    tab bar with a full-width separator, 1.19.4's dirt tabs (`tab_button.png` from a pack, else drawn), a 36-high
    footer, buttons 10 apart. From 1.20.5: the blurred panorama with `menu_background` below the tab bar only
    (`tab_header_background.png` is clear), separators beside the tabs, the `widget/tab*` sprites (from a pack, else
    the same pixels drawn), the selected tab's inside in the menu background, a 33-high footer, buttons 8 apart. 1.20.5
    (24w04a): "Allow Commands" (`selectWorld.allowCommands.new`). 1.21.11 (25w42a): the selected tab's label over its
    background. 26.2's `MenuTabBar` is the same look.
  * Keys: Escape goes back (1.12.2's screen ignored it), Ctrl + Tab / Ctrl + Shift + Tab and Ctrl + 1 to 3 change tabs,
    Enter makes the world. Shift + click on Difficulty goes back. Tabs make no click sound.
  * Text: the tab titles, "Save folder: %s", "Allow Commands" and the game mode and difficulty tooltips are in Core's
    lang (26.3's words in 18 languages); 1.12.2's labels lose their colons ("World Type:").
* **Header and footer** (1.20.5, `client.HeaderFooterLayout`, Core 1.4.5): 26.3's `HeaderAndFooterLayout` for 1.12.2's
  screens: the title centered in a 33-high header (y 12), the footer's buttons centered at `height - 27` (Done 200
  wide, or a row 8 apart), the contents between. `attachRows` turns a screen's own button grid into 26.3's
  `OptionsList` (rows of 25, two 150-wide columns, the list background and separators), the buttons still reaching the
  screen's `actionPerformed` and Forge's action events; `fitList` puts a 1.12.2 `GuiSlot` between the separators;
  `contentsTop` places a grid 30 under the header. Applied to Options, Skin Customization, Music & Sounds, Chat
  Settings, Accessibility, Controls, Mouse Settings, Online Options, Key Binds and Credits & Attribution (the class
  comment says how to use it on another screen; Language, Resource Packs and Select World are not done yet). Edit
  World has no header and footer in 26.3: it is one centered column from 1.20.5 (`client.EditWorldScreen`).
* **Options** (26.3's `OptionsScreen`): 1.18's Online... in Realms Notifications' place (Online Options: the Realms
  section with Realms Notifications; Allow Server Listing needs 1.18's client information packet field and is left
  out); 1.19.3's Telemetry Data, greyed out, with 1.20.5's tooltip "Telemetry is disabled."; 1.19.4's Credits &
  Attribution (Credits rolls 1.12.2's end credits; Attribution and Licenses open Mojang's pages after the link
  confirmation). From 1.20.5 the screen is 26.3's: a 61-high header with the title and FOV / Online..., the grid
  30 under it, Done in the footer. In a world Difficulty keeps its place in singleplayer until a backport removes it
  (26.1 moved it to World Options), and Online... takes it otherwise.
* **Title screen copyright** (1.19.4): the copyright text opens Credits & Attribution. The Realms button reads
  "Minecraft Realms" in full from 1.13 (Forge 1.12.2 strips "Minecraft").
* **Multiplayer warning** (`VanillaRevisions.WarningLayout`): 1.15.2's layout to 1.20.4; 1.20.5's centered column;
  1.21.9's (26.3's) framed message box, single-spaced, scrolling only when taller than `height - 100`.
* **Back for Cancel** (1.20.2): Select World's and Play Multiplayer's way back to the title screen. The other words
  these menus changed (Direct Connection, Open Pack Folder, Available, Selected) are vanilla's keys reworded: a
  backport's vanilla text.
* **Controls** (1.18): Options' "Controls..." opens Core's Controls screen (Mouse Settings... and Key Binds..., then
  Toggle Crouch, Toggle Sprint, Attack/Destroy, Use Item/Place Block and Auto-Jump in 1.21.11's order, then the
  backports' Controls options); "Key Binds..." is 1.12.2's key list with its top rows gone, titled Key Binds, the list
  from y 20. Toggle Crouch and Toggle Sprint (any mod's option of that name) show on Accessibility and Controls.
* **Accessibility** (1.21.9): Auto-Jump, Toggle Crouch and Toggle Sprint are on Controls only, and "Controls..." sits
  beside Narrator. 1.21.11: View Bobbing joins it from Video Settings.
* **Video Settings** (1.21.11, `VideoLayout`, `VideoSections`): three sections under their headers (Display: Fullscreen
  Resolution across the top, then Max Framerate, VSync, Reduce FPS when, GUI Scale, Fullscreen, Exclusive Fullscreen,
  Brightness; Quality & Performance: the Preset across the top, then Render Distance, Chunk Builder, Simulation
  Distance, Smooth Lighting, Clouds, Particles, Mipmap Levels, Entity Shadows, Entity Distance, Menu Background
  Blurriness, Cloud Distance, See-Through Leaves, Improved Transparency, Texture Filtering, Anisotropic Filtering,
  Weather Effect Radius; Preferences: Autosave Indicator, Show Vignette, Attack Indicator, Chunk Fade Time; any other entry after
  them). Backport options with those names land in their places; 1.12.2's list draws every row 25 pixels tall, so
  the headers sit on rows of their own. Graphics is gone: **See-Through Leaves** is 1.12.2's Fancy graphics (what draws
  leaves see-through; taken from Graphics the first time), and the rest of what Fancy did has its own option.
  * **Preset** (`GraphicsPreset`): a 310-wide slider over Fast, Fancy, Fabulous! and Custom; letting go on one of
    the first three sets 1.21.11's values for the section (render distance 8/16/32, cloud distance 32/64/128, mipmaps
    2/4/4, weather radius 5/10/10, ...), the backports' options of those names included. Changing any of them makes it
    Custom.
  * **Cloud Distance** (from 1.21.6, P26): the clouds reach 2 to 128 chunks and fade out by that distance.
  * **1.21.2's clouds** (the sky's look, P26's return, `ModernClouds`): 26.3's cloud mesh, a box per texel with only
    its visible faces, so no grid of inner walls shows through the clouds' undersides.
* **26.1's lightmap** (the sky's look, P65, `ModernLightmap` with the formula in `LightmapColors`): 26.3's
  `lightmap.fsh` on the CPU into 1.12.2's 16 by 16 lightmap. Torch light is warm yellow at middle levels and white at
  the brightest, moonlight is blue, and each dimension has 26.3's ambient light under both (the Nether's warm, the
  End's green-gray). Night Vision, Brightness, the boss fog's darkening, lightning, and Wild Update's Darkness follow
  26.3. Forge's `WorldProvider.getLightmapColors` still runs for each cell. Steps aside for an OptiFine shader pack and
  for OptiFine's custom lightmaps.
  * **Weather Effect Radius** (P27): rain and snow within 3 to 10 blocks.
  * **Texture Filtering**: None or Anisotropic, and **Anisotropic Filtering** 2x, 4x or 8x (on with Anisotropic only),
    set on the block atlas with OpenGL's anisotropic filtering. 1.21.11's RGSS is a shader 1.12.2 cannot run.
  * **Show Vignette**: off removes it; on draws it with See-Through Leaves off too.
  * **Chunk Fade Time** (P28): chunks drawn for the first time fade in from the fog color, 0 to 2 seconds.
* **The Video Settings 1.12.2 lacked entirely** (Core 1.4.5; each saved in Core's `config/backportcore/options.txt` under
  its 26.3 name, `backportcore:<name>`; the presets set the last three as 26.3's do):
  * **Fullscreen Resolution** (1.13; 26.3 renames it **Exclusive Fullscreen Mode** and gives it its tooltip,
    `Presentation.FULLSCREEN_RESOLUTION`, `FullscreenModes`): a 310-wide slider at the top of the list (of Display, with
    sections), as 1.13 and 26.3 have it, from Current to each of the monitor's modes ("1920x1080@60 (24bit)", from
    LWJGL 2's `Display.getAvailableDisplayModes`: fullscreen-capable, 24 color bits or more, lowest first in GLFW's
    order). Saved as vanilla's `fullscreenResolution` (`backportcore:fullscreen_resolution:1920x1080@60:24`, empty for
    Current). When Fullscreen is exclusive (always below 26.1; with Exclusive Fullscreen on from 26.1), P42's hook
    enters it at that mode instead of 1.12.2's desktop mode, doing what `toggleFullscreen` does around it; leaving is
    vanilla's. A new mode while in exclusive fullscreen applies when Video Settings closes, as vanilla's
    `VideoSettingsScreen.removed`. A saved mode the monitor no longer has is Current. Not shown with OptiFine (its
    own Fullscreen Mode) or where Cleanroom's lwjglx has no `setBorderless` (as Exclusive Fullscreen).
  * **Chunk Builder** (1.18.2, `prioritize_chunk_updates`: Threaded, Semi Blocking, Fully Blocking, with 26.3's three
    tooltips): P17's setting (`ChunkRebuildHooks.mode`). It is the same setting as the config's
    `rendering.blockUpdates`: it starts at the config's value, each change is written to the config, and a change in
    the config screen moves the option. While the option is hidden (below 1.18.2, the Video Settings switch off) the
    config decides, as before. Default Semi Blocking (the Fancy preset's; the config's default). Not shown where
    OptiFine, Celeritas, Vintagium or Nothirium replace the renderer (`VanillaRevisions.vanillaRenderer`).
  * **Simulation Distance** (1.18, 5 to 32 chunks, default 12; P46, `SimulationDistance`): entities, block entities,
    block and fluid ticks, random ticks and natural spawning happen only near players; loading is unchanged
    (Render Distance and 1.12.2's rules still load what they did). 26.3's `DistanceManager` puts each player's ticket at
    level 31 minus the distance, so with the square (chessboard) distance in chunks from a player's chunk: entities,
    scheduled ticks and spawning up to the distance, block entities and random ticks one chunk further. Entities
    outside still get their despawn check, as 26.3's `ServerLevel.tick` runs `checkDespawn` before the range test.
    Spawn chunks and chunks a mod keeps loaded (Forge's chunk tickets, 1.18's forced chunks) always tick. Random ticks
    stay within 1.12.2's 128 blocks of a player when the distance reaches further (a wider area would cost more than
    1.12.2 ever did). The game's own server, and a LAN world opened from it, follows the option each tick, as 1.18's
    `IntegratedServer` does (`max(2, option)`); with the option hidden there is no limit. A dedicated server
    reads `simulation-distance` from server.properties (1.18's default 10, written there at start) once a 1.18 or later
    backport is installed. Redstone at the edge: a scheduled tick outside waits (1.12.2 schedules it again, as for an
    unloaded area) and runs once a player comes near; block updates still reach loaded blocks outside at once, as in
    1.18. Shown with OptiFine too (it is the server's setting).
  * **Improved Transparency** (1.21.11, Fabulous! before it; `ImprovedTransparency`; with 26.3's tooltip). The decision,
    from 1.12.2's `EntityRenderer.renderWorldPass`: particles are drawn first and write depth, then rain and snow
    (depth not written), then the translucent layer (water, ice, stained glass, slime) with depth writes off, then the
    clouds when the camera is above them. So particles and clouds behind water already look right, and translucent
    blocks behind each other are sorted as before; what goes wrong is rain and snow in front of water or glass, which
    the translucent layer is blended over afterwards, so they look as if behind it. Vanilla's version renders each
    layer into its own target and blends them by depth with `shaders/post/transparency.json`; on 1.12.2 that would mean
    moving every layer to other framebuffers (with a depth texture each) inside `renderWorldPass`, and it would break
    shader mods and every mod that draws in the world. Core does the part that matters with no patch: on, at the end
    of the world (Forge's `RenderWorldLastEvent`, lowest priority) while rain or snow falls, the translucent layer is
    drawn once more into the depth buffer only and the weather once more over it. Rain in front of water or glass is
    then drawn over it; rain behind it fails the depth test and stays tinted. Cost: one more draw of the translucent
    layer and of the weather each rainy frame. Not done: particles' soft edges cutting into water behind them (they
    write depth; fixing it means drawing every particle twice), clouds seen through glass from above them. Off by
    default; the Fabulous! preset turns it on. Not shown where another renderer replaces 1.12.2's.
* **Video Settings with OptiFine** (`OptiFineVideoScreen`): OptiFine rewrites `GuiVideoSettings` as a fixed grid of
  its twelve settings and six submenu buttons, with no scrolling list. Core recognizes that by its shape (no list among
  the class's fields, not by any name) and opens a subclass of OptiFine's own screen instead: after OptiFine's
  `initGui`, its buttons move into a scrolling list built as vanilla's, so the screen looks like Core's Video Settings
  without OptiFine (1.21.11's sections when that is the newest version), and OptiFine's buttons keep OptiFine's
  actions.
  * **Display**: Max Framerate (OptiFine's, with its VSync step), Reduce FPS when, GUI Scale, Brightness.
    **Quality & Performance**: the Preset, Render Distance, Smooth Lighting and OptiFine's Smooth Lighting Level,
    Entity Distance, Menu Background Blurriness, Cloud Distance, See-Through Leaves, Weather Effect Radius.
    **Preferences**: Autosave Indicator, Attack Indicator, then OptiFine's Dynamic Lights and Dynamic FOV.
    **OptiFine**: Shaders..., Quality..., Details..., Performance..., Animations... and Other..., which open OptiFine's
    submenus with this screen as their parent (Done there comes back to it). Without 1.21.11 there are no headers:
    the settings and options in two columns, then the six buttons.
  * The settings OptiFine moved off Video Settings (Fullscreen, Clouds, Particles, Mipmap Levels, Entity Shadows) stay
    in OptiFine's submenus. Graphics and View Bobbing are left out as without OptiFine (See-Through Leaves sets
    Graphics; View Bobbing is on Accessibility). Core's option tooltips show as without OptiFine, and OptiFine's
    tooltip manager is given its settings in view, as its own screen does.
  * **Left to OptiFine** (`VideoSections.OPTIFINE_HAS`): where OptiFine has its own setting, Core's is not on the
    screen and does nothing: Texture Filtering and Anisotropic Filtering (OptiFine's Anisotropic Filtering, Quality),
    Show Vignette (its Vignette, Details), Chunk Fade Time (off with OptiFine anyway; OptiFine draws the chunks) and
    1.13's Biome Blend (Core's since 1.4.7, P68; its Smooth Biomes, Quality; with Smooth Biomes off, the blend keeps
    its saved radius). OptiFine's Clouds, Cloud Height, Fast Render, Dynamic Lights and mipmap settings have no Core
    counterpart, so nothing is doubled. Cloud Distance and Weather Effect Radius are not OptiFine's (it has neither)
    and stay; their patches (P26, P27) apply with OptiFine.
  * If OptiFine's screen ever lacks Done or a submenu button, or another mod's screen has no list, Core leaves the
    screen as it is and logs one line; nothing throws.
* **F3** (1.21.9, `DebugEntries`, `DebugScreen`): each part of the debug screen is Off, In F3 (In Overlay from 1.21.11)
  or Always, on **Debug Options** (F3 + F6, `DebugOptionsScreen`) with its search box and the Default and Performance
  profiles. 1.12.2's lines are sorted into vanilla's parts (game_version, fps, chunk_render_stats,
  entity_render_stats, particle_render_stats, chunk_source_stats, player_position, player_section_position,
  light_levels, biome, local_difficulty, looking_at_block, memory, system_specs, post_effects; a line no part claims
  belongs to the one above it, or shows with F3 like other mods' lines), laid out as 1.21.9's
  `DebugScreenOverlay`: the version top left and the frame rate top right, the plain lines (chunk stats, biome,
  difficulty, day, spawn counts, tps, sounds, post effect) split half and half, then the groups (memory, heightmaps,
  light, what is looked at, position, system) split by count, each part in its id's order; other mods' lines follow
  in their own column. The parts 1.12.2 has no lines for are Core's (`DebugParts`), worded as vanilla's: tps,
  looking_at_fluid, looking_at_entity, sound_mood (1.21.9; the mood from `DebugParts.setMood`), heightmap (1.21.11),
  detailed_memory (26.1). The default profile
  shows what 1.21.9's does: version, fps, memory, system specs and position. Always parts show with F3 hidden. The
  renderers are parts too: 3d_crosshair, entity_hitboxes (F3 + B), chunk_borders (F3 + G) and 1.12.2's water,
  heightmap, collision box and solid face renderers. F3's combinations work in menus (not while typing), and the left
  column ends with "To edit: press [F3+F6]". Saved in Core's options file (`backportcore:debug_profile`,
  `backportcore:debug/<part>`).
* **Debug key binds** (1.21.11, `DebugBindings`, P30): F3 (as the modifier and as the screen's toggle), the crash's C
  and each F3 combination of the newest map are key binds in the Key Binds screen's "Debug" category.
* **Title logo** (`VanillaRevisions.TitleLogo`, P29): 1.20's layout when the newest version that replaces
  `minecraft.png` is 1.20 or later and replaces `edition.png` too (so its textures are 1.20's): `minecraft.png` as one
  256 by 44 piece, `edition.png` 128 by 14 under it, Minceraft from `minceraft.png`, the splash at width / 2 + 123, 69.
  Since 1.4.7 Core's own 1.20 piece (`versions.Look120`) replaces `textures/gui/title/minecraft.png`, `edition.png` and
  `minceraft.png` with 1.20's files, drawn smoothed (their `.mcmeta`); a backport registers none of them.
* **F3 + 3, the network charts** (1.20.2, `NetworkCharts`): Core's own key from 1.20.2. On, the debug screen comes on
  and F3 + 2's charts (1.12.2's lagometer) go, and the other way round. The bandwidth received (bottom left; every byte
  the connection receives, counted at the front of its Netty pipeline, logged each tick; not on this game's own server,
  as vanilla) and the ping (bottom right; Core's ping request each tick while shown, `PingNetwork`, answered by a server
  running Core; on a server without Core, the tab list's latency) are 1.20.6's `BandwidthDebugChart` and
  `PingDebugChart`: 240 samples, 60 high, the min, avg and max above, the scale lines, the colors (`DebugCharts`).
  1.12.2's "Debug: Pie [shift] ... FPS [alt] ..." line reads 1.20.2's "Debug charts: [F3+1] Profiler hidden; [F3+2] FPS +
  TPS hidden; [F3+3] Ping hidden".
* **F3 + 2 and F3 + 1** (1.20.2, `FrameCharts`, P60): F3 + 2 (Core's 1.20.2 key since 1.4.7, Trails & Tales' before) shows 1.20.2's FPS chart bottom left
  (1.12.2's frame timer, 60 high for 33.3 ms, green to yellow at 28 ms to red at 56, the 30 and 60 fps lines, the frame
  limit's line up to 250) and, on your own server, the TPS chart bottom right (each tick start to start, `tick()`'s
  share stacked over it, colored against `/tick rate`, the rate on top) in place of the lagometer. F3 + 1's pie is
  1.20.2's: at the GUI scale (the overlay's own from 26.3), 105 across, above the charts.
* **Inventory effects** (`InventoryEffects`, P57): from 1.18 the active effects stand in a column right of the
  survival and creative inventories, 120 wide or 32 (icon only, tooltip) as the room allows, and the inventory stays
  centered; from 1.21.11 each is as wide as its text, ambient ones on their own background. Sprites
  `container/inventory/effect_background*` when a backport supplies them, else `inventory.png`'s background.
  JEI's and HEI's item list keeps clear of the column (`compat/InventoryEffectsJei`, 1.4.9); while it is shown the column
  is compact, as modern JEI makes vanilla's (1.9.2). `lookAndFeel.inventoryEffects`: AUTO, RIGHT, COMPACT, LEFT (1.12.2's
  column, whose area JEI's bookmarks keep clear of) or HIDDEN.
* **Recipe book** (`RecipeBookLook`, P58): "Search..." in the empty search box from 1.16, the box one up and 81 wide
  from 1.20.5, the magnifier left of it focuses it from 1.21.2; the crafting book's tabs, filter, pages and ghost recipe are 1.12.2's, which 26.3's match.
* **System toasts** (`SystemToasts`): the family's one drawer, 26.3's `ToastManager` slots and `SystemToast` ids; one
  line each and the first text's width before 26.2, wrapped at 200 and refitted from 26.2.
* **Recipe toasts** (1.13, the toasts' look, `VanillaRevisions.recipeToastIcon`, P66; Core 1.4.6): the crafting table
  at 0.6 scale behind the output, its small block at (3, 3) as 1.13.2 and 1.14.4 draw it; smelting recipes draw their
  book's block the same way. 1.12.2 drew the output only. Crafting and cooking recipes share one toast
  (`RecipeUnlockToast`, P94; Core 1.5.1), as in 1.13.
* **F3 keys with no help line** (1.20.2): `v.debugKey(key, null, action)` puts a key in the map with no F3 + Q line, as
  1.20.2's F3 + 1, 2 and 3 have none.
* **Narrator Hotkey** (1.20.2, P32): Core's own option `backportcore:narrator_hotkey`, last on Accessibility Settings, on
  by default; off, Ctrl + B (Cmd + B) no longer toggles the narrator.
* **The options rows 26.3 has** (Core 1.4.5; `docs/SCREEN_AUDIT.md` items 12, 14, 15, 16 and 22). Each is Core's own
  option, from the version that added it, with vanilla's labels and tooltips (Core's lang, 18 languages):
  * **Accessibility onboarding** (1.19.4, `AccessibilityOnboarding`): the first title screen at 1.19.4's look or later
    is 26.3's `AccessibilityOnboardingScreen` instead, once (`backportcore:onboard_accessibility` in Core's options file;
    vanilla's `onboardAccessibility`, so a player who updates sees it once too): the logo, "Welcome to Minecraft! ..." in
    a black box with a grey outline, Narrator and Music & Sounds..., Accessibility Settings... and Language... (26.3's
    icon buttons: `icon/music_notes`, `icon/accessibility`, `icon/language` sprites where a backport supplies them),
    Continue in the footer, over the blurred panorama. The narrator offers itself ("Press enter to enable the narrator")
    about two seconds in, and Enter turns it on. Leaving the screen any way ends it.
  * **Accessibility Settings**: High Contrast (1.19.4, after Show Subtitles), Notification Time (1.19.4, after Chat
    Delay), Rotate With Minecarts (1.21.3, after Narrator Hotkey); from 1.21.9 the whole screen is in 26.3's order
    (`VanillaRevisions.ACCESSIBILITY_ORDER`, by option name, whichever backport registers each).
  * **Notification Time** (`backportcore:notification_display_time`, 0.5x to 10x, P50): toasts (any mod's: their time
    runs slower), subtitles and the held item's name stay that much longer, as 1.19.4's.
  * **High Contrast** (`backportcore:high_contrast`, `HighContrastPack`): vanilla's built-in pack from the newest
    installed version that has its art (`Contribution.highContrast(folder)`, Game Drops Backport's 26.3 pack). A resource
    pack right above Core's vanilla-asset pack: each file under its own path, and 1.12.2's `widgets.png` made from the
    sheet below with the pack's button, language and lock sprites in their places. Toggling reloads only those
    textures. Greyed out with "High Contrast resource pack is not available." without a pack, as vanilla.
  * **Rotate With Minecarts** (`backportcore:rotate_with_minecart`, `MinecartCamera`): greyed out, as vanilla's is outside
    a world with Minecart Improvements; no 1.12.2 world has the experiment. A backport that adds it calls
    `Presentation.setMinecartImprovements`, and the camera then turns with the cart.
  * **Mouse Settings**: Touchscreen leaves from 26.2 (`VanillaRevisions.touchscreenRemoved`; 26.2 removed the option from
    the game, 26.3 has only a stale lang key).
  * **Controls**: Quit Shortcuts (26.3, `backportcore:quit_shortcuts`, P51, `QuitShortcuts`): off, Alt + F4 (Cmd + Q on
    macOS) no longer quits; the window's close button still does. Right Click Emulation (26.3, macOS only,
    `backportcore:ctrl_click_emulates_right_click`, `RightClickEmulation`): Control + left click is a right click, in a
    world and on screens (no patch: Forge's cancellable `MouseEvent`).
  * **Music & Sounds** (1.18): 26.3's layout: Master, the volumes in two columns, Device across both columns, then Show
    Subtitles, Directional Audio (1.19), Music Frequency and Music Toast. Device (`backportcore:sound_device`,
    `SoundDevices`, P52) cycles System Default and OpenAL's devices (Shift: backwards), names without "OpenAL Soft on ",
    and restarts the sound system on the chosen one; a device that is gone falls back to System Default. Directional
    Audio (`backportcore:directional_audio`) asks OpenAL Soft for HRTF and shows only where the OpenAL has
    `ALC_SOFT_HRTF`: Cleanroom's LWJGL 3, not LWJGL 2 (below).
* **Panorama motion** (1.20.5, `VanillaRevisions.panoramaSpinOnly`): the pitch holds at 10 degrees and the view only
  turns, by one spin every screen shares and that never restarts (the title screen's, the menus', the loading screens');
  each screen advances it by the ticks since its own last frame, half a tick for its first (`advancePanoramaTime`).
* **Menu backgrounds** (1.20.5, `MenuBackground`, P31): no dirt anywhere. Outside a world a menu is the panorama and its
  overlay, blurred, under `menu_background.png`; inside one the world as drawn this frame, blurred, under
  `inworld_menu_background.png` (the pause menu among them). Container, book and sign screens keep 1.12.2's gradient,
  as 1.20.5's do. Lists (every `GuiSlot`: the world and server lists, Video Settings, languages, resource packs, key binds,
  other mods' lists) draw `menu_list_background.png` over their area with their entries clipped to it, a header
  separator above and a footer separator below, and no dirt or shadows; a list whose screen draws no background gets the
  screen's behind it. The title screen itself is not blurred, as in vanilla.
  * **Blur**: 1.20.6's `post/blur.json` is six box-blur passes, all at the full radius (its `RadiusMultiplier`s sit
    where `PostChain` never reads them); Core's `backportcore:shaders/post/menu_blur.json` is the same six on 1.12.2's
    `blur` program. The radius is Menu Background Blurriness times 10: the slider of that name (Core's own from
    1.20.5 since 1.4.7, `trailsandtalesbackport:menu_background_blurriness`, 0 to 100%; or any mod's 0 to 10), else
    1.20.5's default 5; under 1 there is no blur. Once a frame.
    The graphics presets set it in vanilla's 0 to 10 and convert for a 0 to 100% slider. Without shaders or
    framebuffers, no blur. `PanoramaRenderer.renderBlurred` uses the same six passes.
  * **Textures**: the eight files (`menu_background`, `inworld_menu_background`, `menu_list_background`,
    `inworld_menu_list_background`, `header_separator`, `footer_separator` and their `inworld_` forms, under
    `textures/gui/`) are read when a pack has them (a backport's `replaceAsset`, a player's resource pack). Each of
    1.20.6's is a single color, so without one Core draws that color: black at 64 of 255 for the screens, 112 for lists,
    and the separators a white line at 51 over a black line at 191 (the footer the other way up). A backport needs to
    supply none of them.
* **Exclusive Fullscreen** (26.1, `Presentation.EXCLUSIVE_FULLSCREEN`, `BorderlessFullscreen`, P42): Core's own option
  `backportcore:exclusive_fullscreen`, in Display after Fullscreen, with 26.1's two tooltips. On, Fullscreen is 1.12.2's
  (the monitor changes mode). Off, it is a window without a frame the size of the monitor at its top left corner: LWJGL
  2 reads `org.lwjgl.opengl.Window.undecorated` each time it makes its window, and `Display.setDisplayMode` with another
  size makes a new one (the GL context stays), so going in and out sets the property and the size together; the window
  goes back to where it was. Changing the option while fullscreen switches at once. **Default** (26.3,
  `VanillaRevisions.borderlessByDefault`): off from 26.3, on at 26.1 and 26.2, following the newest version until the
  player sets it (`ToggleOption.defaultFollows`; nothing is saved till then). Below 26.1 there is no option and
  Fullscreen is 1.12.2's. Where Cleanroom's LWJGL 3 (lwjglx) draws the window, the borderless window is lwjglx's own
  `Display.setBorderless` (GLFW's windowed mode over the monitor; since 1.4.5); an lwjglx without it hides the option
  (`borderlessPossible`) and the toggle is left alone; P42 also steps aside when `toggleFullscreen` is not 1.12.2's own (not exactly one
  `Display.setFullscreen`). A launcher's `--fullscreen` argument still starts exclusive (1.12.2 makes that window
  before any mod loads); F11 twice, or turning the option on and off, then gives the borderless one.
* **The debug overlay's GUI Scale** (26.3, `DebugScale`): Debug Options' footer has 26.3's 110-wide GUI Scale slider
  between the profiles and Done (the footer's buttons 4 apart, as 26.3's), from Unchanged and Auto to the largest scale
  the window fits; saved as `backportcore:debug_gui_scale`. Unchanged draws F3 at the game's scale, Auto (the default)
  at half the largest scale, a number at that scale (1.12.2's `ScaledResolution` arithmetic, as the game's GUI Scale).
  As 26.3, the overlay is only ever drawn smaller than the game's scale, never larger. No patch: at the end of Forge's
  `RenderGameOverlayEvent.Text` (lowest priority, after every mod's lines) Core draws the two columns as Forge's
  `renderHUDText` does, at that scale and out to the window's right edge, and cancels Forge's drawing; the lagometer
  (F3 + 2) between its Pre and Post events with the game's GUI Scale set to the overlay's for that moment (its
  `ScaledResolution` reads it), and Core's network charts (F3 + 3) at it too. With F3 hidden, Always parts are drawn at
  it as well; other mods' HUD text without F3 is left alone.
* **Creative tab order** (26.3: Building Blocks runs coal, emerald, lapis, amethyst, redstone and quartz blocks, then
  iron, gold, diamond and netherite with their bars, doors and plates; Ingredients and the ores follow the same mineral
  order; Natural Blocks goes Overworld, Nether, End): from 1.4.5 these runs are 1.19.3's tabs reading 26.3's own
  lists from 26.3 on (`ModernTabs`, above). An order file (`Contribution.creativeOrder`) is not used for them; it
  leaves 1.19.3's tabs alone.

## What is not covered yet

* RGSS texture filtering, 26.x's Graphics API (Vulkan). Improved Transparency covers rain and snow only (see above).
* The debug parts 1.12.2 cannot supply: gpu_utilization, simple_performance_impactors, chunk_generation_stats,
  sound_cache, looking_at_entity_tags (no entity type tags), the block and fluid tags of 26.1, the other visualizers.
  The TPS chart has no scheduled-task or "other" share (1.12.2's loop does not measure them) and no chart for a
  remote server.
* Allow Cursor Changes (LWJGL 2 has no system cursors), and slider arrow keys (1.12.2's screens have no keyboard
  focus).
* 1.12.2 loads resources in one blocking call, so the bar cannot move during a reload.
* The world list's search bar (1.13.1): its list, title and focus are private to `GuiWorldSelection`, so it
  would mean replacing the screen.
* Raw Input (LWJGL 2): no 1.12.2 counterpart.
* Command suggestions: 1.13's red highlighting of a wrong argument and the colored arguments (1.12.2's commands do not
  describe their arguments), the usage of the argument at the cursor (the whole command's `getUsage` shows instead),
  suggestion tooltips, and the narrator reading the list. A chat screen that does not extend `GuiChat` gets none.
* Text Background "Everywhere" reaches the chat input box and subtitles (P59), not name tags.
* Font Settings; Key Binds as a screen of Core's own (1.12.2's key list serves, with the header and footer).
* Directional Audio on LWJGL 2: its OpenAL Soft (2015) has no `ALC_SOFT_HRTF` (checked on the device when the sound
  system opens), so the row is not shown; LWJGL 2 loads the OpenAL it ships. On Cleanroom (LWJGL 3's OpenAL Soft) it
  goes through `alcResetDeviceSOFT`, and the device through `alcReopenDeviceSOFT`; neither was tried on Cleanroom yet.
  26.3's Device also follows the system's default device when it changes while the game runs;
  Core's picks it when the sound system starts.
* High Contrast sits below a player's resource packs (26.3's is above them): 1.12.2's default packs are always below.
  Only the sprites 1.12.2 has places for are used (buttons, language and lock buttons, menu backgrounds and separators,
  the title row's icons); checkboxes, sliders, tabs and tooltips are drawn as before.
* Quit Shortcuts and Right Click Emulation were not tried by hand: Alt + F4 on a real window, and macOS.
* 1.20.5's menu look on Forge's mod list (`GuiScrollingList`, its own drawing) and on screens that draw dirt themselves
  rather than through `GuiScreen.drawBackground`; 1.20.5's tab headers, and the header and footer on Language,
  Resource Packs, Select World and Play Multiplayer (`HeaderFooterLayout` is ready for them).

## Command suggestions

On Cleanroom 0.6 and later, which draw their own list in `GuiChat` with no switch, `ChatSuggestions` does nothing. Otherwise, from 1.13 (Core's own `commandSuggestions` since 1.4.7, `versions.Look113`, with Chat Settings' Command
Suggestions), any `GuiChat` (and its subclasses) gets 1.13.2's list, through Forge's screen
events (no patch). The text before the cursor goes to the server in 1.12.2's `CPacketTabComplete` with the looked-at
block, one request at a time, once typing pauses for 80 ms; the answer is read off the connection on its way to
vanilla's handler (which ignores it: its own Tab never ran). Forge's client commands are asked locally. So vanilla and
Forge servers without Core work. The answer becomes Brigadier's form: the word before the cursor is the range, command
names lose their `/`, sorted ignoring case (`CommandSuggestionModel`, plain Java, self-tested on a server).

Keys as 1.13.2: Up and Down move, Tab accepts (again: the next; Shift: the one before), Esc closes the list before the
chat, the wheel scrolls it, a click or hover picks. Plain chat lists the tab list's names on Tab. 1.12.2's Tab
completion (and its comma-separated list in the chat) is off while suggestions are on. With a command's name typed out
and no list showing, its `getUsage` shows grey above the input (the arguments after the name): asked of a server that
said hello on login (`CommandUsageNetwork`, a server running Core), or from Forge's client commands; otherwise none.

## Testing

`gradlew runServer -Pselftest` (delete `eclipse/world` first) checks the registry, the panorama choice, the
spawn-area grid of the server's own start, option values, defaults, splashes, music, F3 keys and the step
order, with a dummy "1.14" and "1.16" from the self-test mod (Core's own pieces hidden for the registry checks,
`Presentation.hideCoreForTests`). `gradlew runClient -Pselftest` checks the
client side in a dev client (logs `CLIENT SELFTEST DONE pass=N fail=M`, then closes): the patches at the title
screen, the dummy panorama drawn, the splash and music pools, the defaults, every options screen opened in
code, the F3 hook, and a world created to see the loading screen draw 1.16's revision. No clicks or keys are
sent to the window. `docs/PRESENTATION_CHECKLIST.md` lists what to look at in game.
