package dev.grafingl.voidgrave.grave;

import net.minecraft.util.Mth;

/**
 * Timing of everything about the balloon chest that follows a fixed course: the rise out of the
 * void, the hover, fading in and out, the lid, the ageing. All of it is a function of game time,
 * so it looks the same at any frame rate and the server and every client agree on it without
 * sending anything. Knocks and swings are not here; those are physics.
 */
public final class GraveAnimation {
    /** How long the balloon takes to pull the chest up the shortest way out of the void. */
    public static final int SHORTEST_RISE_TICKS = 90;
    /** However far the chest has to come, the rise never takes longer than this. */
    public static final int LONGEST_RISE_TICKS = 240;
    /** The length of the shortest rise, in blocks. */
    private static final float SHORTEST_RISE = 20.0F;
    /** How long the chest takes to fade in while the balloon inflates. */
    public static final int MATERIALIZE_TICKS = 24;
    /** How long an emptied chest takes to fade away. */
    public static final int DISSOLVE_TICKS = 30;
    /** The hover moves this far up and down from its middle: one block in total. */
    public static final float HOVER_AMPLITUDE = 0.5F;
    /** How far the lid swings open. */
    public static final float LID_OPEN_ANGLE = 55.0F * Mth.DEG_TO_RAD;

    private static final double HOVER_SPEED = 0.07;

    private GraveAnimation() {}

    /**
     * How long the rise takes for a chest that comes up this many blocks. A longer way takes
     * longer, but less than in proportion, and never more than twelve seconds.
     */
    public static int riseTicks(float riseDistance) {
        float ticks = SHORTEST_RISE_TICKS * Mth.sqrt(Math.max(riseDistance, SHORTEST_RISE) / SHORTEST_RISE);
        return Mth.clamp(Math.round(ticks), SHORTEST_RISE_TICKS, LONGEST_RISE_TICKS);
    }

    /** 0 at the start of the rise, 1 once the chest has arrived. */
    public static float riseProgress(float ticksSinceRise, float riseDistance) {
        return Mth.clamp(ticksSinceRise / riseTicks(riseDistance), 0.0F, 1.0F);
    }

    /**
     * How far above its resting place the chest is right now: far below while it waits or rises,
     * then gently up and down with the hover.
     *
     * @param ticksSinceRise negative while the chest still waits below
     * @param gameTime the world's game time, with the partial tick added when drawing
     */
    public static float lift(float ticksSinceRise, double gameTime, float riseDistance) {
        if (ticksSinceRise < 0.0F) {
            return -riseDistance;
        }
        float progress = riseProgress(ticksSinceRise, riseDistance);
        float left = 1.0F - progress;
        return (float) Math.sin(gameTime * HOVER_SPEED) * HOVER_AMPLITUDE * progress - riseDistance * left * left * left;
    }

    /** 0 when the chest starts to appear, 1 when it is fully there. */
    public static float materialize(float ticksSinceRise) {
        return smooth(Mth.clamp(ticksSinceRise / MATERIALIZE_TICKS, 0.0F, 1.0F));
    }

    /** 0 when an emptied chest starts to fade, 1 when it is gone. */
    public static float dissolve(float ticksSinceDissolve) {
        return Mth.clamp(ticksSinceDissolve / DISSOLVE_TICKS, 0.0F, 1.0F);
    }

    /** An emptied chest drifts upward as it fades: the balloon carries it away. In blocks. */
    public static float floatAway(float dissolve) {
        return 2.2F * dissolve * dissolve;
    }

    /** The chest turns slowly from side to side as it hangs, in degrees. */
    public static float yawDegrees(float age) {
        return 20.0F * Mth.sin(age * 0.021F) + 9.0F * Mth.sin(age * 0.0133F + 2.0F);
    }

    /** A light breeze nudging the balloon sideways even when nothing else moves, in blocks. */
    public static float breezeX(float age) {
        return 0.06F * Mth.sin(age * 0.043F) + 0.03F * Mth.sin(age * 0.117F + 1.3F);
    }

    public static float breezeZ(float age) {
        return 0.05F * Mth.cos(age * 0.037F + 0.7F) + 0.025F * Mth.sin(age * 0.101F);
    }

    /** Lid angle in radians for an opening that is {@code open} (0..1) of the way done. */
    public static float lidAngle(float open) {
        return LID_OPEN_ANGLE * smooth(Mth.clamp(open, 0.0F, 1.0F));
    }

    /** How aged the chest looks, 0 for new to 1 for as dark as it gets. */
    public static float ageing(long createdGameTime, long gameTime, int ticksUntilDark) {
        if (ticksUntilDark <= 0) {
            return 0.0F;
        }
        return Mth.clamp((float) (gameTime - createdGameTime) / ticksUntilDark, 0.0F, 1.0F);
    }

    private static float smooth(float t) {
        return t * t * (3.0F - 2.0F * t);
    }
}
