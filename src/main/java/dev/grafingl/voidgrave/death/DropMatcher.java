package dev.grafingl.voidgrave.death;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Works out which inventory slot each dropped stack came from.
 *
 * <p>The game drops the very stack objects that were in the inventory, so identity is checked first.
 * If another mod replaced a stack on the way, an equal stack from a slot that is still unclaimed is used.
 */
public final class DropMatcher {
    public static final int NO_SLOT = -1;

    private DropMatcher() {}

    /**
     * @param liveSlots the stack objects that were in the inventory just before death
     * @param savedCopies copies of those stacks taken at the same moment, for comparing by content
     * @param drops the stacks the game is about to drop
     * @param sameStack true when two stacks are equal in item, data and count
     * @return for every drop the slot it came from, or {@link #NO_SLOT}
     */
    public static <S> int[] match(List<S> liveSlots, List<S> savedCopies, List<S> drops, BiPredicate<S, S> sameStack) {
        int[] result = new int[drops.size()];
        Arrays.fill(result, NO_SLOT);
        boolean[] claimed = new boolean[liveSlots.size()];

        for (int d = 0; d < drops.size(); d++) {
            for (int slot = 0; slot < liveSlots.size(); slot++) {
                if (!claimed[slot] && liveSlots.get(slot) == drops.get(d)) {
                    claimed[slot] = true;
                    result[d] = slot;
                    break;
                }
            }
        }
        for (int d = 0; d < drops.size(); d++) {
            if (result[d] != NO_SLOT) {
                continue;
            }
            for (int slot = 0; slot < savedCopies.size(); slot++) {
                S saved = savedCopies.get(slot);
                if (!claimed[slot] && saved != null && sameStack.test(saved, drops.get(d))) {
                    claimed[slot] = true;
                    result[d] = slot;
                    break;
                }
            }
        }
        return result;
    }
}
