package dev.grafingl.voidgrave.grave;

import net.minecraft.util.Mth;

/**
 * Timing and motion of the balloon chest. Everything is a function of elapsed game ticks, so the
 * motion looks the same at any frame rate and the server never has to move the entity for it.
 * The renderer and the particles both read from here, so they always agree on where things are.
 */
public final class GraveAnimation {
    /** How long the balloon takes to pull the chest up out of the void. */
    public static final int RISE_TICKS = 90;
    /** How long the chest takes to fade in while the balloon inflates. */
    public static final int MATERIALIZE_TICKS = 24;
    /** How long an emptied chest takes to fade away. */
    public static final int DISSOLVE_TICKS = 30;
    /** Height of the chest's underside above the entity's feet when the hover is at its middle. */
    public static final float HOVER_BASE = 0.6F;
    /** The hover moves this far up and down from its middle: one block in total. */
    public static final float HOVER_AMPLITUDE = 0.5F;
    /** From the chest's underside to the middle of the balloon, in blocks. */
    public static final float BALLOON_HEIGHT = 2.25F;
    /** How far the lid swings open. */
    public static final float LID_OPEN_ANGLE = 55.0F * Mth.DEG_TO_RAD;

    private GraveAnimation() {}

    /** 0 at the start of the rise, 1 once the chest has arrived. */
    public static float riseProgress(float ticksSinceRise) {
        return Mth.clamp(ticksSinceRise / RISE_TICKS, 0.0F, 1.0F);
    }

    /** Vertical offset during the rise: starts {@code distance} below and eases to zero. */
    public static float riseOffset(float ticksSinceRise, float distance) {
        float left = 1.0F - riseProgress(ticksSinceRise);
        return -distance * left * left * left;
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

    /** The hover. It fades in with the rise so the chest settles into it without a jump. */
    public static float hover(float age, float ticksSinceRise) {
        return Mth.sin(age * 0.07F) * HOVER_AMPLITUDE * riseProgress(ticksSinceRise);
    }

    /** How far the balloon leans away from straight up, sideways, in radians. The chest hangs along the same line. */
    public static float swingX(float age) {
        return 0.085F * Mth.sin(age * 0.043F) + 0.04F * Mth.sin(age * 0.117F + 1.3F);
    }

    /** The same lean, front to back. */
    public static float swingZ(float age) {
        return 0.075F * Mth.cos(age * 0.037F + 0.7F) + 0.035F * Mth.sin(age * 0.101F);
    }

    /** The swing is wider while the chest is being pulled up and calms down once it has arrived. */
    public static float swingScale(float ticksSinceRise) {
        return 1.0F + 1.6F * (1.0F - riseProgress(ticksSinceRise));
    }

    /** A slow sideways drift of the whole thing, in blocks, as if carried by a light breeze. */
    public static float driftX(float age) {
        return 0.07F * Mth.sin(age * 0.043F + 0.9F);
    }

    public static float driftZ(float age) {
        return 0.06F * Mth.cos(age * 0.037F + 1.6F);
    }

    /** A slow turn with a gentle back-and-forth on top, in degrees. */
    public static float yawDegrees(float age) {
        return age * 0.35F + 14.0F * Mth.sin(age * 0.021F);
    }

    /** Lid angle in radians for an opening that is {@code open} (0..1) of the way done. */
    public static float lidAngle(float open) {
        return LID_OPEN_ANGLE * smooth(Mth.clamp(open, 0.0F, 1.0F));
    }

    private static float smooth(float t) {
        return t * t * (3.0F - 2.0F * t);
    }
}
