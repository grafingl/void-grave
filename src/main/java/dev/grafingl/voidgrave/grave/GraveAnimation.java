package dev.grafingl.voidgrave.grave;

import net.minecraft.util.Mth;

/**
 * Timing of the grave's animations. Everything is a function of elapsed game ticks, so the
 * motion looks the same at any frame rate and the server never has to move the entity for it.
 */
public final class GraveAnimation {
    /** How long the grave takes to rise out of the void. */
    public static final int RISE_TICKS = 90;
    /** How long the grave takes to fade in at the start of its rise. */
    public static final int MATERIALIZE_TICKS = 24;
    /** How long an emptied grave takes to fade away. */
    public static final int DISSOLVE_TICKS = 30;
    /** Height of the model's base above the entity's feet when the hover is at its middle. */
    public static final float HOVER_BASE = 0.9F;
    /** The hover moves this far up and down from its middle: one block in total. */
    public static final float HOVER_AMPLITUDE = 0.5F;

    private GraveAnimation() {}

    /** 0 at the start of the rise, 1 once the grave has arrived. */
    public static float riseProgress(float ticksSinceRise) {
        return Mth.clamp(ticksSinceRise / RISE_TICKS, 0.0F, 1.0F);
    }

    /** Vertical offset during the rise: starts {@code distance} below and eases to zero. */
    public static float riseOffset(float ticksSinceRise, float distance) {
        float left = 1.0F - riseProgress(ticksSinceRise);
        return -distance * left * left * left;
    }

    /** 0 when the grave starts to appear, 1 when it is fully there. */
    public static float materialize(float ticksSinceRise) {
        float t = Mth.clamp(ticksSinceRise / MATERIALIZE_TICKS, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** 0 when an emptied grave starts to fade, 1 when it is gone. */
    public static float dissolve(float ticksSinceDissolve) {
        return Mth.clamp(ticksSinceDissolve / DISSOLVE_TICKS, 0.0F, 1.0F);
    }

    /** The hover. It fades in with the rise so the grave settles into it without a jump. */
    public static float hover(float age, float ticksSinceRise) {
        return Mth.sin(age * 0.07F) * HOVER_AMPLITUDE * riseProgress(ticksSinceRise);
    }
}
