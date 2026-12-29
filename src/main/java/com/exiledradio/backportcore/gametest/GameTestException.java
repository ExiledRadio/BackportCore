package com.exiledradio.backportcore.gametest;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

/**
 * 1.21.5's {@code GameTestException} and its kinds: an assertion ({@code test.error.tick}: the message and the tick), a
 * timeout (the message alone) and an unknown error ({@code test.error.unknown}). Since Core 1.8.0.
 */
public abstract class GameTestException extends RuntimeException {

    GameTestException(String message) {
        super(message);
    }

    public abstract ITextComponent getDescription();

    @Override
    public String getMessage() {
        return getDescription().getUnformattedText();
    }

    /** 1.21.5's {@code GameTestAssertException}. */
    public static final class Assert extends GameTestException {
        private final ITextComponent message;
        private final int tick;

        public Assert(ITextComponent message, int tick) {
            super(message.getUnformattedText());
            this.message = message;
            this.tick = tick;
        }

        @Override
        public ITextComponent getDescription() {
            return new TextComponentTranslation("test.error.tick", this.message, this.tick);
        }
    }

    /** 1.21.5's {@code GameTestTimeoutException}. */
    public static final class Timeout extends GameTestException {
        private final ITextComponent message;

        public Timeout(ITextComponent message) {
            super(message.getUnformattedText());
            this.message = message;
        }

        @Override
        public ITextComponent getDescription() {
            return this.message;
        }
    }

    /** 1.21.5's {@code UnknownGameTestException}. */
    public static final class Unknown extends GameTestException {
        private final Throwable reason;

        public Unknown(Throwable reason) {
            super(String.valueOf(reason.getMessage()));
            this.reason = reason;
            initCause(reason);
        }

        @Override
        public ITextComponent getDescription() {
            return new TextComponentTranslation("test.error.unknown", String.valueOf(this.reason.getMessage()));
        }
    }

    /** 1.21.5's {@code ExhaustedAttemptsException}. */
    public static final class Exhausted extends GameTestException {
        public Exhausted(int attempts, int successes, GameTestInfo info) {
            super("Not enough successes: " + successes + " out of " + attempts + " attempts. Required successes: "
                    + info.requiredSuccesses() + ". max attempts: " + info.maxAttempts() + ".");
        }

        @Override
        public ITextComponent getDescription() {
            return new TextComponentString(super.getMessageRaw());
        }
    }

    String getMessageRaw() {
        return super.getMessage();
    }
}
