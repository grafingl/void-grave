package dev.grafingl.voidgrave.restore;

import java.util.List;

/**
 * Result of planning a "take all": the complete new state of the player inventory and of the grave.
 * Nothing is applied until the caller decides to; all stacks are independent copies.
 */
public record RestorePlan<S>(List<S> player, List<S> grave, List<S> extras, int movedItems, int remainingItems) {
    public boolean movedAnything() {
        return movedItems > 0;
    }

    public boolean complete() {
        return remainingItems == 0;
    }
}
