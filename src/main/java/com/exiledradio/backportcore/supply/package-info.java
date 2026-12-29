/**
 * Decorative copies of newer blocks, registered only when a structure or function needs one and its own backport is not
 * installed. They have the right look and shape but little or no behavior, and turn into the real block when its
 * backport is added. Blocks with behavior that Core always has are in {@code shared}.
 */
package com.exiledradio.backportcore.supply;
