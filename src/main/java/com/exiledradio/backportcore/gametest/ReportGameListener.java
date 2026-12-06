package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.block.TileEntityTestInstance;
import com.exiledradio.backportcore.gametest.GameTestInfo.GameTestListener;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/**
 * 1.21.5's {@code ReportGameListener}: tells every player in the world how each test went (green passed, red a
 * required failure, yellow an optional one), marks the test instance block, and reruns a test that asked for retries
 * or is flaky. Since Core 1.8.0.
 */
final class ReportGameListener implements GameTestListener {

    private int attempts;
    private int successes;

    @Override
    public void testStructureLoaded(GameTestInfo info) {
        this.attempts++;
    }

    private void handleRetry(GameTestInfo info, GameTestRunner runner, boolean passed) {
        GameTestInfo.RetryOptions retry = info.retryOptions();
        String counts = String.format("[Run: %4d, Ok: %4d, Fail: %4d", this.attempts, this.successes, this.attempts - this.successes);
        if (!retry.unlimitedTries()) {
            counts = counts + String.format(", Left: %4d", retry.numberOfTries - this.attempts);
        }
        counts = counts + "]";
        String result = info.id() + " " + (passed ? "passed" : "failed") + "! " + info.getRunTime() + "ms";
        String line = String.format("%-53s%s", counts, result);
        if (passed) {
            reportPassed(info, line);
        } else {
            say(info.getLevel(), TextFormatting.RED, line);
        }
        if (retry.hasTriesLeft(this.attempts, this.successes)) {
            runner.rerunTest(info);
        }
    }

    @Override
    public void testPassed(GameTestInfo info, GameTestRunner runner) {
        this.successes++;
        if (info.retryOptions().hasRetries()) {
            handleRetry(info, runner, true);
        } else if (!info.isFlaky()) {
            reportPassed(info, info.id() + " passed! (" + info.getRunTime() + "ms)");
        } else if (this.successes >= info.requiredSuccesses()) {
            reportPassed(info, info + " passed " + this.successes + " times of " + this.attempts + " attempts.");
        } else {
            say(info.getLevel(), TextFormatting.GREEN, "Flaky test " + info + " succeeded, attempt: " + this.attempts + " successes: " + this.successes);
            runner.rerunTest(info);
        }
    }

    @Override
    public void testFailed(GameTestInfo info, GameTestRunner runner) {
        if (!info.isFlaky()) {
            reportFailure(info, info.getError());
            if (info.retryOptions().hasRetries()) {
                handleRetry(info, runner, false);
            }
            return;
        }
        GameTestInstance test = info.getTest();
        String line = "Flaky test " + info + " failed, attempt: " + this.attempts + "/" + test.maxAttempts();
        if (test.requiredSuccesses() > 1) {
            line = line + ", successes: " + this.successes + " (" + test.requiredSuccesses() + " required)";
        }
        say(info.getLevel(), TextFormatting.YELLOW, line);
        if (info.maxAttempts() - this.attempts + this.successes >= info.requiredSuccesses()) {
            runner.rerunTest(info);
        } else {
            reportFailure(info, new GameTestException.Exhausted(this.attempts, this.successes, info));
        }
    }

    @Override
    public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
        copy.addListener(this);
    }

    static void reportPassed(GameTestInfo info, String line) {
        TileEntityTestInstance te = block(info);
        if (te != null) {
            te.setSuccess();
        }
        say(info.getLevel(), TextFormatting.GREEN, line);
    }

    static void reportFailure(GameTestInfo info, @Nullable GameTestException error) {
        ITextComponent description = error != null ? error.getDescription() : new TextComponentString("null");
        TileEntityTestInstance te = block(info);
        if (te != null) {
            te.setErrorMessage(description);
        }
        String message = (error == null ? "null" : error.getMessage())
                + (error == null || error.getCause() == null ? "" : " cause: " + error.getCause());
        String line = (info.isRequired() ? "" : "(optional) ") + info.id() + " failed! " + message;
        say(info.getLevel(), info.isRequired() ? TextFormatting.RED : TextFormatting.YELLOW, line);
    }

    @Nullable
    private static TileEntityTestInstance block(GameTestInfo info) {
        if (info.getTestBlockPos() == null) {
            return null;
        }
        TileEntity te = info.getLevel().getTileEntity(info.getTestBlockPos());
        return te instanceof TileEntityTestInstance ? (TileEntityTestInstance) te : null;
    }

    static void say(WorldServer world, TextFormatting color, String text) {
        for (EntityPlayer p : world.playerEntities) {
            ITextComponent c = new TextComponentString(text);
            c.getStyle().setColor(color);
            p.sendMessage(c);
        }
    }
}
