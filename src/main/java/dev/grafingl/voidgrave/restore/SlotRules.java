package dev.grafingl.voidgrave.restore;

/** Game rules for individual player slots that the planner must respect. */
public interface SlotRules<S> {
    /** True when the stack currently in the slot may not be taken out (for example a cursed armor piece). */
    boolean isLocked(int slot, S current);

    /** True when the slot may receive the stack that originally came from it. */
    boolean accepts(int slot, S stack);
}
