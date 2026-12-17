package dev.grafingl.voidgrave.building;

/**
 * Turns a spot on the floating chest into a place in the block grid. The chest is not a block: it
 * hangs anywhere between grid lines and moves, so "the block next to this side" has to be worked out.
 */
public final class ChestFaces {
    public static final int DOWN = 0;
    public static final int UP = 1;
    public static final int NORTH = 2;
    public static final int SOUTH = 3;
    public static final int WEST = 4;
    public static final int EAST = 5;

    private static final double ON_SIDE = 1.0E-3;
    private static final double TOUCHING = 1.0E-6;

    private ChestFaces() {}

    /**
     * Which side of the chest a spot on its surface belongs to.
     *
     * @param x sideways distance from the middle of the chest
     * @param y height above the bottom of the chest
     * @param z sideways distance from the middle of the chest
     * @return one of the constants of this class; they match the game's own numbering of directions
     */
    public static int side(double x, double y, double z, double halfWidth, double height) {
        if (Math.abs(Math.abs(x) - halfWidth) < ON_SIDE && Math.abs(z) <= halfWidth) {
            return x > 0.0 ? EAST : WEST;
        }
        if (Math.abs(Math.abs(z) - halfWidth) < ON_SIDE && Math.abs(x) <= halfWidth) {
            return z > 0.0 ? SOUTH : NORTH;
        }
        return y > height / 2.0 ? UP : DOWN;
    }

    /** The first grid cell past {@code max} that does not reach into the chest at all. */
    public static int cellBeyond(double max) {
        return (int) Math.floor(max - TOUCHING) + 1;
    }

    /** The first grid cell before {@code min} that does not reach into the chest at all. */
    public static int cellBefore(double min) {
        return (int) Math.floor(min + TOUCHING) - 1;
    }

    /** The grid cell a coordinate lies in. */
    public static int cellAt(double coordinate) {
        return (int) Math.floor(coordinate);
    }
}
