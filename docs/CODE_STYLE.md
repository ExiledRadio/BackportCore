# Code style

The test for every change: a mod developer who has never seen this code opens the file. Do they understand what it does, and why it
is done this way, without asking anyone? If not, change the code first. If the code has to stay odd, say why, right there.

`python tools/codecheck/codecheck.py` checks the rules marked with a name in `code letters`. It lets old cases stay and refuses new ones.

## The five that matter most

1. **Say why.** The code shows what happens. A comment is for the reason: the vanilla behavior, the mod that broke, the version that changed.
2. **One idea, one place.** Look for a helper before writing one. A second copy is a bug waiting to be fixed only once.
3. **Fix the cause, not the mod.** If one mod shows a problem, ask which others would have it, and fix that.
4. **No secrets.** Everything a comment points to has to be in this repository.
5. **Leave it better.** If a file you change breaks a rule near your change, fix that too, in a commit of its own.

## Names

- A name says what the thing does or holds: `patchLightmapColors`, not `placing2`. No private words. If a new word is really needed,
  add it to the glossary in `CONTRIBUTING.md`.
- A method that answers yes or no reads like a question: `isWaterloggable`, `hasOwnLight`.
- Two classes with almost the same name need a difference you can hear. If you can't say it in one line, they are one class.
- No single letters, except loop counters, `x y z`, and a short lambda.
- `$` in a name is only for names a tool or the game needs. The class doc says which.
- Tests are named after the feature they cover, not after the day or the list they came from.

## Imports

- Import classes; don't write `net.minecraft.util.math.BlockPos` in the code (`full-name`). Only two classes with the same short name in one
  file are a reason. `python tools/codecheck/imports.py src/main/java` does it for you.
- An import does not load a class, so "it's client-only" is no reason for a full name. What matters on a server is which class *uses* it:
  put client code in a `client` package.

## Classes and methods

- A class does one job, and its doc says which in a sentence (`no-class-doc`). If the sentence needs "and", it may be two classes.
- A file stays under 1,000 lines (`long-file`) and a method under 100 (`long-method`). Long lists of data belong in a resource file or a table.
- Order in a class: constants, fields, constructor, public methods, private ones. No fields between methods.
- Start-up is a list of named steps. If the order matters, the line says why.
- Use an enum for a kind of thing, not letters or numbers.
- A number with a meaning gets a name: `NOT_RIDING = -100`. 0, 1, 16 and 0.5 mostly explain themselves.

## State

- `static final` where possible. A changing static field is shared by every world and both sides, so it needs a reason, and something that
  clears it when the world closes.
- No new public field that others can change (`open-field`). Use a method; the backports and other mods will depend on it.

## Errors

- Never drop an error in silence (`quiet-catch`). Log it once with what was being done and for which mod, or write why it can be ignored.
- Catch the narrowest type. `Throwable` is only for calls into other mods' code.
- The message says what the player or author can do about it, where there is something.

## Game patches (`asm`)

- One transformer, one subject. Its name says what it changes, and its doc names the class and method of the game.
- Each patch has a number and a row in `docs/PATCHES.md`: what it patches, why, and which class does the work (`patch-row`).
- Check that the method looks as expected. If it doesn't, log it, leave it alone, and let the game start.
- Order between transformers is part of the behavior. If yours needs a place, the list says before or after what.
- Keep the patch small: call a hook, and write the logic in normal Java.

## Other mods

- Code for one mod goes in `compat`, in a class named after it. General code doesn't know mods' names.
- The class doc says what the mod does that needs this, and what happens without it.

## Public and internal

- Classes in `docs/API.md` are public. Don't remove or rename them, or change what they return: add the new form beside the old one, and mark
  the old one `@Deprecated` with the name of the new one.
- Everything else may change. Keep it package-private where you can.

## Comments and documents

- Plain, whole sentences. If you wouldn't say it out loud to a new colleague, rewrite it.
- The doc sits directly above the thing it describes (`stacked-doc`).
- Every package has a `package-info.java` saying what belongs in it and what doesn't (`no-package-info`).
- No paths from anyone's own computer (`private-path`), and no links to files that aren't here (`dead-link`).
- A file written by a tool says so in its first lines, with the tool's name.
- Lines are at most 160 characters (`long-line`), and spelling is American.

## Tests

- A fix comes with a test that fails without it.
- A test checks what a player would see happen, through the game's real methods.
- A clean-up changes nothing in the game. Prove it: `sameclasses.py <classes before> <classes after>` for changes that only touch how
  the code reads, and the feature's tests for the rest.

## Before you commit

1. Would a stranger understand the change from the code and the commit message?
2. Is there already something that does this?
3. Does it work with each game version and mod it touches, not just the one that was reported?
4. `python tools/codecheck/codecheck.py` passes, and so do the feature's tests.
5. The changelog says it in words a player understands.
