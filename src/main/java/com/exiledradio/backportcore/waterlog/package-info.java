/**
 * Waterlogging, as the backports use it: whether a block holds water, and setting and taking it. It works through
 * Core's own version ({@code waterlog.builtin}) or Fluidlogged API ({@code waterlog.fluidlogged}). Other features
 * should call this package and not those two.
 */
package com.exiledradio.backportcore.waterlog;
