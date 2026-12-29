/**
 * The coremod: one transformer for each subject, which changes a class of the game while it loads, and the helpers they
 * share. {@code docs/PATCHES.md} lists every patch. Logic does not belong here: a transformer adds a call, and the hook
 * it calls lives in the package of its feature. Classes here run before the game's own classes exist, so they name them
 * only as strings.
 */
package com.exiledradio.backportcore.asm;
