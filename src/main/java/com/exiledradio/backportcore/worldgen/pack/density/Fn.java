package com.exiledradio.backportcore.worldgen.pack.density;

/**
 * A density function as a pack wrote it: what it is made of, the range it can answer and the axes it varies along.
 * Built only through {@link Fns}, which gives two equal functions the same object, so identity is equality.
 */
public abstract class Fn {
    public static final int X = 1;
    public static final int Y = 2;
    public static final int Z = 4;
    public static final int ALL = 7;

    /** Something that swaps one function for another. */
    interface Rule {
        Fn rewrite(Fn f);
    }

    private Range range;
    private int axes = -1;

    public final Range range() {
        if (this.range == null) {
            this.range = this.findRange();
        }
        return this.range;
    }

    public final int axes() {
        if (this.axes < 0) {
            this.axes = this.findAxes();
        }
        return this.axes;
    }

    abstract Range findRange();

    abstract int findAxes();

    /** This function with the rule applied to everything it is made of; itself when nothing changed. */
    Fn rewriteInside(Rule rule) {
        return this;
    }

    abstract Sampler compile(Compiler c);

    /** The value when it is a plain number, else NaN. */
    float constant() {
        return Float.NaN;
    }

    final boolean isConstant() {
        return this instanceof Ops.Const;
    }

    final boolean isZero() {
        return this.isConstant() && Float.floatToIntBits(this.constant()) == 0;
    }
}
