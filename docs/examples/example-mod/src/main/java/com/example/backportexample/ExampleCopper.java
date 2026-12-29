package com.example.backportexample;

import com.exiledradio.backportcore.copper.Oxidation;

/**
 * Tells Core how the bronze blocks age. Axes that scrape and honeycomb that waxes then work on them as on copper, when
 * Caves & Cliffs Backport is installed. Aging works without it.
 */
public final class ExampleCopper {

    private ExampleCopper() {
    }

    public static void register() {
        Oxidation.chain(ExampleBlocks.bronze, ExampleBlocks.exposedBronze, ExampleBlocks.weatheredBronze, ExampleBlocks.oxidizedBronze);
        Oxidation.waxed(ExampleBlocks.bronze, ExampleBlocks.waxedBronze); // one line for each stage that has a waxed block
    }
}
