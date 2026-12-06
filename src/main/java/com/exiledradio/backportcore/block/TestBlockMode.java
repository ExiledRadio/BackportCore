package com.exiledradio.backportcore.block;

import net.minecraft.util.IStringSerializable;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

/**
 * 1.21.5's {@code TestBlockMode}: start, log, fail and accept, in that order (the order is the block's metadata and
 * the item's damage). Since Core 1.8.0.
 */
public enum TestBlockMode implements IStringSerializable {
    START("start"),
    LOG("log"),
    FAIL("fail"),
    ACCEPT("accept");

    private final String name;

    TestBlockMode(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return this.name;
    }

    /** {@code test_block.mode.<name>}: Start, Log, Fail, Accept. */
    public ITextComponent displayName() {
        return new TextComponentTranslation("test_block.mode." + this.name);
    }

    /** {@code test_block.mode_info.<name>}: the line the screen shows under the mode. */
    public String detailedKey() {
        return "test_block.mode_info." + this.name;
    }

    /** @return the mode of this id, or {@code fallback} */
    public static TestBlockMode byName(String name, TestBlockMode fallback) {
        for (TestBlockMode m : values()) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        return fallback;
    }

    /** {@code ByIdMap.continuous(..., ZERO)}: an id out of range is start. */
    public static TestBlockMode byId(int id) {
        TestBlockMode[] all = values();
        return id >= 0 && id < all.length ? all[id] : START;
    }
}
