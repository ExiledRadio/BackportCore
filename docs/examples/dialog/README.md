# A menu made from a pack

A server menu with buttons, a page of rules, and a form with a text box and a slider.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/dialog.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

`/dialog show @p mydialogs:menu`

## Make it your own

The files are in `config/.../MyDialogs/data/mydialogs/dialog/`.

- `menu.json`: `actions` is the list of buttons. A button can open another dialog, run a command, or open a web page.
- `rules.json`: text with a yes and a no button.
- `feedback.json`: `inputs` are the boxes. `$(words)` in the command is what the player typed.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- **In single player, Backport Core 1.9.2 shows a dialog as chat with links to click.** On a server, players with Backport Core get
  the real menu.
- Players without Backport Core get chat too.
- Commands in buttons use 1.12.2's syntax and run as the player.

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
