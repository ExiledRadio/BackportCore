package com.exiledradio.backportcore.presentation.client.start;

import java.util.ArrayList;
import java.util.List;

/**
 * What the start is doing, from the bars of 1.12.2 Forge's {@code ProgressManager}: the log's last lines, the bar being
 * worked on, and how far the whole start is. Plain data, fed by {@link ForgeStartScreen} once a frame.
 */
final class StartProgress {

    /** One of Forge's bars as it is now. */
    static final class Bar {
        final String title;
        final String message;
        final int step;
        final int steps;

        Bar(String title, String message, int step, int steps) {
            this.title = title == null ? "" : title;
            this.message = message == null ? "" : message;
            this.step = step;
            this.steps = steps;
        }

        float part() {
            return this.steps <= 0 ? 0F : Math.min(1F, (float) this.step / this.steps);
        }
    }

    static final class Line {
        final String text;
        final long time;

        Line(String text, long time) {
            this.text = text;
            this.time = time;
        }
    }

    /** Forge's outermost bar: 7 steps, of which the third begins once the mods' pre-init is over. */
    private static final String LOADING = "Loading";
    private static final int GAME_STEP = 3;
    private static final int KEPT = 5;

    /** Newest first. */
    private final List<Line> lines = new ArrayList<Line>();
    private String lastOuter = "";
    private String lastInner = "";
    private float whole;
    private float wholeAtGame = -1F;
    private boolean game;
    private Bar current;

    synchronized void say(String text, long now) {
        this.lines.add(0, new Line(ascii(text, 64), now));
        while (this.lines.size() > KEPT) {
            this.lines.remove(this.lines.size() - 1);
        }
    }

    /** @param bars Forge's bars, outermost first */
    synchronized void update(List<Bar> bars, long now) {
        Bar outer = bars.isEmpty() ? null : bars.get(0);
        this.current = bars.isEmpty() ? null : bars.get(bars.size() - 1);
        if (outer == null) {
            return;
        }
        if (!outer.message.isEmpty() && !outer.message.equals(this.lastOuter)) {
            this.lastOuter = outer.message;
            say(outer.message, now);
        }
        if (bars.size() > 1 && !this.current.message.isEmpty()) {
            // A reload listener written as a lambda is named "Mod$$Lambda$171/60083020".
            int lambda = this.current.message.indexOf("$$Lambda");
            String inner = this.current.title + ": " + (lambda < 0 ? this.current.message : this.current.message.substring(0, lambda));
            if (!inner.equals(this.lastInner)) {
                this.lastInner = inner;
                say(inner, now);
            }
        }
        if (LOADING.equals(outer.title)) {
            // Each bar is a part of the step that the one around it is at.
            float part = 0F;
            for (int i = bars.size() - 1; i > 0; i--) {
                Bar b = bars.get(i);
                part = b.steps <= 0 ? part : Math.min(1F, (Math.max(0, b.step - 1) + part) / b.steps);
            }
            float all = outer.steps <= 0 ? 0F : (Math.max(0, outer.step - 1) + part) / outer.steps;
            this.whole = Math.max(this.whole, Math.min(1F, all));
            if (!this.game && outer.step >= GAME_STEP) {
                this.game = true;
                this.wholeAtGame = this.whole;
            }
        }
    }

    /** The start is over: every bar is full. */
    synchronized void done() {
        this.whole = 1F;
        this.game = true;
        this.current = null;
    }

    /** @return true once the game itself loads (textures, models, sounds), after the mods' pre-init */
    synchronized boolean game() {
        return this.game;
    }

    /** @return how far the whole start is, 0 to 1; it never goes back */
    synchronized float whole() {
        return this.whole;
    }

    /** @return how far the game's part of the start is ({@link #game()}), 0 to 1 */
    synchronized float gamePart() {
        if (!this.game) {
            return 0F;
        }
        return this.wholeAtGame < 0F || this.wholeAtGame >= 1F ? this.whole : (this.whole - this.wholeAtGame) / (1F - this.wholeAtGame);
    }

    /** @return the innermost bar, or null when there is none */
    synchronized Bar current() {
        return this.current;
    }

    synchronized List<Line> lines() {
        return new ArrayList<Line>(this.lines);
    }

    /** @return printable ASCII of at most {@code max} characters, cut with a "~" as Forge cuts a mod's message */
    static String ascii(String text, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                i++; // a formatting code
            } else if (c >= 32 && c < 127) {
                b.append(c);
            }
        }
        return b.length() <= max ? b.toString() : b.substring(0, max - 1) + "~";
    }
}
