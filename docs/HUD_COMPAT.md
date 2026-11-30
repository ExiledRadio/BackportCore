# HUD compat update (plan, 2026-11-30)

A tester reported two rows of air bubbles after leaving water and blamed Classic Bars and Better UX. A survey of 16
HUD mods (bytecode, 1.12.2 jars) shows that the second row comes from us. The HUD mods only add a third bar.

## 1. The double-bubble bug (ours)

Forge's `renderAir` fires `Post(AIR)` only when nothing cancelled `Pre(AIR)`.

- **Core** `look121/client/AirBubbles` handles the 1.21.2 look, which is on whenever Tricky Trials or newer is
  installed. It cancels `Pre(AIR)` and draws whenever `underWater || air < 300`. Then it adds 10 to
  `right_height` and **fires its own `Post(AIR)`**.
- **UA** `WaterClient.airBar` draws on `Post(AIR)` when the head is out of water and air is below 300.

So UA draws a second row 10px above Core's, with no HUD mod involved.

- **With Classic Bars:** Core still runs first (both use normal priority, and Core registers earlier), so the screen
  shows Classic Bars' bar plus two rows.
- **With Better UX:** it receives cancelled events, so it draws its bar as well.

## 2. Which mod changes what

| Mod | Downloads | Replaces | Fires Post? | Air refill out of water |
|---|---|---|---|---|
| Classic Bars | 5.3M | health, armor, food, mount health, air | no | yes (own bar) |
| Better UX | 50k | health, food, armor, XP, air, mount health, jump bar (draws none) | no | yes (own bar) |
| RPG-Hud | 9.8M | all bars, hotbar, XP, jump bar | no | no (under water only) |
| Better HUD | 1.5M | all bars, through its own layout | **yes**, its own Pre and Post | no (under water only) |
| Mantle | 229M | health (LOW priority, steps aside if cancelled) | no | - |
| Scaling Health | 38M | health (when custom hearts are on) | no | - |
| First Aid | 31M | health (except NORMAL mode) | sometimes | - |
| Overloaded Armor Bar | 67M | armor | no | - |
| AppleSkin, Armor Toughness Bar | 427M, 21M | adds only | yes | - |
| Tough As Nails, SimpleDifficulty | 28M, 14M | adds thirst (on top of air) and a temperature gauge above the XP bar | yes | - |
| Inventory HUD+ | 90M | potion icons; forces `renderExperiance = true` every frame | yes | - |
| Xaero's Minimap, Neat, InGame Info XML | - | do not touch our bars; check overlap only | - | - |

There is no 1.12.2 version of Tabula Rasa, Health Bars, Colorful Hearts, Raised or Survive.

## 3. Our HUD pieces and what happens to each today

| Piece | Mod | Hook | With a bar replacer |
|---|---|---|---|
| 1.21 air bubbles | Core | cancels Pre(AIR), fires Post | draws on top of Classic Bars / Better UX / RPG-Hud |
| 1.13 air refill | UA | Post(AIR) | doubles Core's row (bug 1) |
| Frozen hearts | Core | Pre/Post(HEALTH), LOWEST | silently missing (no Post) - safe, but lost |
| Camel dash cooldown | T&T | Post(JUMPBAR) | missing under Better UX / RPG-Hud |
| Locator bar | Core, plus TT's older copy | cancels Pre(EXPERIENCE/JUMPBAR) | drawn while Better UX / RPG-Hud also draw XP: two bars |
| Spyglass, pumpkin, powder snow, conduit, look overlays | C&C, UA, Core | HELMET / ALL | no conflict found; check visually |

## 4. Changes

### A. One owner for the air bar (Core 1.5.1, UA 1.3.1)
- **Core `AirBubbles`:**
  - It becomes the only drawer. It draws the 1.21.2 bubbles, and otherwise vanilla's bubbles including UA's
    out-of-water refill.
  - It returns without firing Post when the event arrived already cancelled.
  - It marks the Post it fires (a `CoreHud.drawnAir` flag for that frame).
- **UA `airBar`:** draws only when Core's air bar is not installed, i.e. an older Core. Otherwise it leaves the bar to Core.

### B. Step aside for HUD replacers (Core `hud/HudCompat`)
- **Detection:** `Loader.isModLoaded` for `classicbar`, `betterux`, `rpghud`, `betterhud`, `mantle`, `scalinghealth`,
  `firstaid` and `overpoweredarmorbar`. It records which bars each one owns: air, health, XP/jump bar and so on.
- **Logging:** one log line at load complete: "Classic Bars draws the air bar: Backport air bubbles step aside".
- **Air:**
  - With Classic Bars, Better UX or RPG-Hud, Core does not touch AIR. Classic Bars and Better UX already show
    the refill; RPG-Hud shows air only under water, as its own design.
  - With Better HUD (cooperative, fires Pre/Post), we keep drawing. We check the position against its layout,
    because it doesn't use `right_height`.
- **Locator bar:** with Better UX or RPG-Hud, it steps aside, because they own the XP bar.
  - Locator bar option "draw above their bar": maybe later; not in this update.
- **Camel dash cooldown:** with Better UX, draw it anyway (`receiveCanceled`, since Better UX cancels JUMPBAR and
  draws nothing). With RPG-Hud, step aside.
- **Frozen hearts:** keep stepping aside under heart replacers.
  - Mantle uses vanilla's positions for a single row, so its row could take the frozen overlay. Try that and keep
    it only if it lines up.
- **TT `LocatorBarHud`:** check whether it still runs next to Core's `LocatorBarClient`, and remove it if Core
  1.5.x always owns the bar.

### C. Classic Bars integration (optional, stretch)
- Register an `IBarOverlay` that tints Classic Bars' health bar when frozen.
- It is added through `EventHandler.register` before its postInit `setup()`. It needs the name in their
  config's order list, so it is likely not worth it; decide after A and B.

### D. The switch testers asked for (Core settings screen, HUD section)
- **Air bubbles:** `auto` (default: 1.21 look if on, step aside for HUD mods) / `vanilla` / `off`.
  `off` hides only our drawing; the HUD mod or vanilla still draws.
- **Locator bar** and **frozen hearts** get the same `auto`/`on`/`off`.
- These are client options, so they live in the Look & Feel page; ops are not involved.
- Lang keys go through `tools/lang/build_langs.py` (18 languages).

### E. Tests
- **Client test instance** "HUD Compat Test" (Prism, Cleanroom, our released jars only):
  - Swap in one HUD mod at a time: Classic Bars, Better UX, RPG-Hud, Better HUD, Mantle, AppleSkin + TAN,
    Inventory HUD+ and Xaero's.
  - Screenshot each scene: under water, just surfaced (refill), frozen in powder snow, riding a camel after a dash,
    locator bar with a teammate.
- **Core client self-test `hud`:** per detected mod, assert which of our handlers drew this frame
  (`AirBubbles.frames` and the like) and that no frame draws two air rows.
- Run `tools/sideonly_scan.py` before release.

### F. Release
These ship in one family update together with the waiting C&C 1.2.1 (block ids) and DTB 1.1.1 (pale roots):

| Mod | Version |
|---|---|
| Core | 1.5.1 |
| UA | 1.3.1 |
| T&T | 1.0.7 |
| TT | 1.1.1 (only if `LocatorBarHud` changes) |

Update `Family.java` and `updates/*.json` first. Each description gets a short "Works with Classic Bars,
Better UX, RPG-Hud, ..." line.

## 5. What shipped (Core 1.5.1, UA 1.3.1, TT 1.1.1)

- `hud/HudCompat`: `owner(Bar)`, `stepsAside(Bar)`, `coreDrawsAir()`, and one log line per bar at load complete.
  Mods: classicbar (air, health), betterux and rpghud (air, health, experience, jump bar), mantle (health).
  Scaling Health and First Aid are left out: they replace hearts only in some modes, and their cancelled `Pre`
  already keeps the frozen hearts away.
- Core `AirBubbles`: low priority, steps aside when a HUD mod owns air; honors `lookAndFeel.airAfterSurfacing`.
- UA `WaterClient.airBar`: draws nothing while `HudCompat.coreDrawsAir()` (the double row) or with
  `airAfterSurfacing` off.
- Locator bar, Core and TT: steps aside when a HUD mod owns the experience bar.
- New Look & Feel switches (Single Features section): Air Bubbles After Surfacing, Leave Bars to HUD Mods.
- Not changed, by design:
  - T&T camel cooldown: under Better UX and RPG-Hud, Forge fires no `Post(JUMPBAR)`, so it is not drawn. Better UX
    hides the horse jump bar too, and RPG-Hud draws its own.
  - Frozen hearts under Mantle: Mantle cancels `HEALTH` at LOW, so Core's LOWEST handler never runs. No overlay was
    attempted.
  - Classic Bars `IBarOverlay`: not done.
- Test harness: `selftest/hudshots` (`gradlew hudShotsJar reobfHudShotsJar -Pselftest=all`). Instance:
  `G:/VBPTest/hudcompat/client` (Prism `hudcompat-client`); `run.ps1 -Label <x> -Jar <hud jar>`.
