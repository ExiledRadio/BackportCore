package com.exiledradio.backportcore.client.anim;

/** Modern Minecraft's {@code AnimationState}: the tick an animation started, or stopped. */
public final class AnimationState {

    private static final int STOPPED = Integer.MIN_VALUE;
    private int startTick = STOPPED;

    public void start(int tickCount) {
        this.startTick = tickCount;
    }

    public void startIfStopped(int tickCount) {
        if (!isStarted()) {
            start(tickCount);
        }
    }

    public void stop() {
        this.startTick = STOPPED;
    }

    public boolean isStarted() {
        return this.startTick != STOPPED;
    }

    public long getTimeInMillis(float ageInTicks) {
        return (long) ((ageInTicks - this.startTick) * 50.0F);
    }
}
