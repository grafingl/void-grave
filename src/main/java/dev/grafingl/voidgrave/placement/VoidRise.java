package dev.grafingl.voidgrave.placement;

import java.util.OptionalDouble;

/** Height at which a grave settles after a death in the void. */
public final class VoidRise {
    private VoidRise() {}

    /**
     * The grave rises {@code riseBlocks} above the place of death. If that is still out of reach it is
     * lifted further: never below the lowest layer where blocks can be placed and, when enabled and known,
     * not below the ground the player last stood on. It always stays inside the build height.
     *
     * @param minBuildHeight lowest Y where blocks can exist in the dimension
     * @param maxBuildHeight first Y above the build limit
     * @param lastGroundY Y of the last solid ground the player stood on in this dimension, if known
     * @param graveHeight height of the grave's hit box
     */
    public static double settleY(double deathY, int riseBlocks, int minBuildHeight, int maxBuildHeight,
            OptionalDouble lastGroundY, boolean liftToLastGround, double graveHeight) {
        double y = deathY + riseBlocks;
        double lowestReachable = minBuildHeight + 1.0;
        if (liftToLastGround && lastGroundY.isPresent()) {
            lowestReachable = Math.max(lowestReachable, lastGroundY.getAsDouble());
        }
        y = Math.max(y, lowestReachable);
        double highest = Math.max(minBuildHeight + 1.0, maxBuildHeight - graveHeight - 1.0);
        return Math.min(y, highest);
    }
}
