package com.exiledradio.backportcore.client.modernpacks;

import javax.annotation.Nullable;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** What answers a location in a {@link ModernPack}: a file of the pack, and how it is turned into what 1.12.2 reads. */
@SideOnly(Side.CLIENT)
final class PackAnswer {

    /** The file's path in the pack, or a description for the log when the answer is not made from one file. */
    final String file;
    final How how;
    /** The sheet to put together, for {@link How#REBUILT} only. */
    @Nullable
    final PackNames.Layout layout;

    PackAnswer(String file, How how) {
        this(file, how, null);
    }

    PackAnswer(String file, How how, @Nullable PackNames.Layout layout) {
        this.file = file;
        this.how = how;
        this.layout = layout;
    }

    /** How the file is turned into what 1.12.2 reads. */
    enum How {
        /** The file as it is. Only a PNG Java 8 would read in wrong colors is saved anew ({@link PackImages#readable}). */
        AS_IS(""),
        /** {@code lang/<code>.json} as 1.12.2's {@code key=value} lines. */
        LANG(" (lang json)"),
        /** {@code sounds.json} with 1.12.2's names for the sound events. */
        SOUNDS(" (sounds renamed)"),
        /** A sheet a later version laid out another way or split up, in 1.12.2's layout. */
        REBUILT(" (rebuilt in 1.12.2's layout)"),
        /** A banner or shield pattern: since 1.15 its shape is in the alpha channel, 1.12.2 reads it from red. */
        PATTERN_MASK(" (pattern mask)"),
        /** A texture patterns are painted over, as 8 bit RGBA. */
        RGBA(" (as RGBA)"),
        /** A block state file of 1.12.2, put together from those of today's blocks. */
        BLOCK_STATE(" (block state from today's)"),
        /** A block model of the pack. */
        PACK_MODEL(" (model translated)"),
        /** Vanilla's newest block model, which a model or a block state of the pack leads to. */
        VANILLA_MODEL(" (vanilla's newest model, translated)"),
        /** An item model, from today's item definition. */
        ITEM_MODEL(""),
        /** An item model of several parts, merged into one. */
        COMPOSITE_MODEL(""),
        /** A texture that is not square, padded for 1.12.2's atlas. */
        PADDED_SQUARE(""),
        /** An OptiFine {@code .properties} file, with 1.12.2's block and texture names. */
        OPTIFINE_PROPERTIES(""),
        /** {@code font/ascii}, drawn from the pack's font providers. */
        FONT_ASCII(""),
        /** A {@code font/unicode_page_XX}, drawn from the pack's font providers. */
        FONT_PAGE(""),
        /** {@code font/glyph_sizes.bin}, for the pages drawn from the pack's font providers. */
        FONT_GLYPH_SIZES("");

        /** What the log adds after the file. */
        final String note;

        How(String note) {
            this.note = note;
        }
    }
}
