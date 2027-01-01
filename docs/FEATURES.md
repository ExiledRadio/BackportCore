# Single features (Core 1.5.0)

Small newer features, one at a time, without a whole version's look. Each has a setting in Core's config
(`features.<key>`, in `config/backportcore.cfg`), also on the settings screen's Look & Feel page under
**Single Features**:

- `DEFAULT`: follows the look version, as before 1.5.0.
- `ON`: on at any look version, 1.12.2's included.
- `OFF`: off at any look version.

All are client only; a server ignores them. A modpack sets them in its shipped config. A mod can ask from pre-init
or init with `Features.request(Feature.LOCATOR_BAR, true)`; a player's `ON` or `OFF` still wins.

Code asks `Features.on(Feature)` (look at the feature's version or later), `Features.on(Feature, LookArea)` or
`Features.on(Feature, BooleanSupplier)` with its own look gate. An option tied to a feature
(`PresentationOption.feature(Feature)`) shows at any look while the feature is `ON`, on that screen's 1.12.2
fallback (Accessibility options go to Chat Settings, Mouse options to Controls).

| Setting | Version | What it does |
|---|---|---|
| `sneakSprintToggles` | 1.15 | Sneak and Sprint: Hold or Toggle (Accessibility). |
| `gameModeSwitcher` | 1.16 | F3 + F4 game mode switcher. |
| `autosaveIndicator` | 1.18 | "Saving world" at the bottom right during a save (Video Settings). |
| `defaultSkins` | 1.19.3 | The nine default skins, slim and wide, for players with no skin; picked from the UUID as modern vanilla does. Follows Textures. |
| `notificationTime` | 1.19.4 | How long toasts, subtitles and the held item's name stay (Accessibility). |
| `frameCharts` | 1.20.2 | F3 + 1 and F3 + 2 charts in place of the lagometer. |
| `reduceFpsWhenInactive` | 1.21.2 | Lower frame rate while away or minimized (Video Settings). |
| `highContrastOutline` | 1.21.2 | High Contrast Block Outlines (Accessibility). |
| `airBubblePop` | 1.21.2 | Air bubbles pop, with a sound, as air runs out. |
| `itemRarityTooltips` | 1.21.2 | Item names colored by rarity in tooltips. |
| `locatorBar` | 1.21.6 | Locator bar: other players as dots on the experience bar. See below. |
| `modernFog` | 1.21.6 | A pale haze over far land, and far clouds that thin out into the sky. |
| `invertMouseX` | 1.21.9 | Invert Mouse X (Mouse Settings). |
| `sprintWindow` | 1.21.9 | Double-tap forward to sprint, window in ticks (Controls). |
| `chatDrafts` | 1.21.9 | Save Unsent Chats: a message closed with Escape stays as a draft (Chat Settings). |
| `repeatRecipe` | 26.4 | R places the recipe book's last recipe again. |
| `otherPlayers` | 26.4 | Other Players screen on P, to mute players' chat. `DEFAULT` keeps it on at any look, as before. |
| `improvedFog` | 26.4 | The edge of the land fades into the sky behind it (Video Settings). Needs `modernFog`. |

## Locator bar

1.21.6's, as 1.21.11 draws it (`locator.LocatorBar`, `locator.client.LocatorBarClient`). `DEFAULT` is on with a
1.21.6 or later backport installed: it is that version's content, not part of the look.

- Other players in your world are dots on the experience bar's place, 60 degrees either side of where you look.
- Dots shrink with distance (4 sprites, 128 to 332 blocks), colored by team, else by player id.
- An arrow above or below a dot when the player is above or below the screen.
- Gaining experience shows the experience bar for 5 seconds; charging a horse jump shows the jump bar.
- Hidden: sneaking, invisible, wearing a carved pumpkin or a mob head, spectators (but to other spectators).
- The `locatorBar` game rule (Tricky Trials Backport's; on when no backport adds it) turns it off for a world.
- The server sends positions only to players whose bar is on (channel `backportcore_locator`): the exact block
  within view distance, the chunk beyond it, the direction past 332 blocks, as vanilla.

Not here: `/waypoint`, waypoint styles (bowtie), mobs as waypoints, the transmit and receive range attributes.

## Later

Small newer HUD and quality-of-life pieces worth making single features. Exists: in Core, follows its part of the
look, not yet a setting here.

| Feature | Version | State |
|---|---|---|
| Command suggestions | 1.13 | Exists (chat) |
| Recipe toast's item icon | 1.13 | Exists (toasts) |
| Recipe book search box | 1.16 | Exists (inventory) |
| Chat Delay, Chat Line Spacing, Text Background Opacity | 1.16-1.17 | Exist (options) |
| Hide Lightning Flashes | 1.18 | Exists (option) |
| Damage Tilt, Glint Speed and Strength | 1.19 | Exist (options) |
| Menu Background Blurriness | 1.20.5 | Exists (option) |
| Music toast | 1.21.6 | Exists (toasts) |
| Debug Options screen | 1.21.9 | Exists (F3) |
| Toggle Attack and Toggle Use | 1.21.9 | Exist (options) |
| Chunk Fade | 26.3 | Exists (option) |
| Chat preview | 1.19.1 | To add (gone again in 1.19.3) |
| `/waypoint` and waypoint styles | 1.21.6 | To add (with the locator bar) |

Checked by `FeatureTests` (`./gradlew runServer -Pselftest=all -PselftestOnly=features`) and, in a dev client with fake players,
`ClientLocatorTests` (`BACKPORTCORE_LOCATORTEST=1 ./gradlew runClient -Pselftest=all`).
