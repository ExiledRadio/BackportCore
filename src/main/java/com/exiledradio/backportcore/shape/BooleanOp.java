package com.exiledradio.backportcore.shape;

/** How {@link Shapes#join} combines two shapes, cell by cell (today's {@code BooleanOp}). */
public interface BooleanOp {

    boolean apply(boolean first, boolean second);

    /** Either shape: the union. */
    BooleanOp OR = (a, b) -> a || b;
    /** Both shapes: the intersection. */
    BooleanOp AND = (a, b) -> a && b;
    /** The first shape less the second. */
    BooleanOp ONLY_FIRST = (a, b) -> a && !b;
    /** The second shape less the first. */
    BooleanOp ONLY_SECOND = (a, b) -> b && !a;
    /** Where exactly one of them is. */
    BooleanOp NOT_SAME = (a, b) -> a != b;
    /** The first shape, unchanged. */
    BooleanOp FIRST = (a, b) -> a;
    /** The second shape, unchanged. */
    BooleanOp SECOND = (a, b) -> b;
}
