package dev.grafingl.voidgrave.placement;

/** Height at which a chest settles after a death in the void. */
public final class VoidRise {
    private VoidRise() {}

    /**
     * The chest settles {@code riseBlocks} above the place of death and no higher. A player who
     * falls out of the world dies below the lowest layer where blocks can exist; in that case the
     * chest is lifted just enough to hang on that layer, so it can be reached by building to it.
     *
     * @param minBuildHeight lowest Y where blocks can exist in the dimension
     * @param maxBuildHeight first Y above the build limit
     * @param chestHeight room the chest and its balloon need above their feet
     */
    public static double settleY(double deathY, int riseBlocks, int minBuildHeight, int maxBuildHeight, double chestHeight) {
        double y = Math.max(deathY + riseBlocks, minBuildHeight + 1.0);
        double highest = Math.max(minBuildHeight + 1.0, maxBuildHeight - chestHeight - 1.0);
        return Math.min(y, highest);
    }

    /**
     * A height between the lowest spot and the land above it.
     *
     * @param lowest the lowest spot the chest could hang at
     * @param ceiling Y of the underside of whatever is above
     * @param chestHeight room the chest and its balloon need above their feet
     * @param roll a random number from 0 (lowest) to 1 (right under the ceiling)
     */
    public static double randomY(double lowest, double ceiling, double chestHeight, double roll) {
        double highest = ceiling - chestHeight - 1.0;
        return highest <= lowest ? lowest : lowest + roll * (highest - lowest);
    }
}
