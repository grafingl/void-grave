package dev.grafingl.voidgrave.restore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plans how the contents of a grave go back into the player's inventory.
 *
 * <p>Slot numbering follows the player inventory: the grave list and the player list have the same
 * length and index {@code i} of the grave is the slot the stack was in when the player died.
 *
 * <p>The plan is built in three passes so that one move can never block another:
 * <ol>
 * <li>every grave stack claims its original slot; a different stack found there is lifted out;</li>
 * <li>lifted stacks are placed into storage slots that are still free after pass 1. If one does not
 * fit completely, that single exchange is undone and the grave keeps its stack;</li>
 * <li>grave stacks that could not take their slot, and extra stacks without a slot, fill what is left.
 * Whatever does not fit stays in the grave under its original index.</li>
 * </ol>
 * The planner only works on copies and checks at the end that every item is accounted for.
 */
public final class RestorePlanner<S> {
    private final StackOps<S> ops;
    private final SlotRules<S> rules;
    private final int[] restoreOrder;
    private final int[] storageOrder;

    /**
     * @param restoreOrder order in which original slots are restored; earlier slots win when space is short
     * @param storageOrder slots that may receive lifted or leftover stacks, in fill order
     */
    public RestorePlanner(StackOps<S> ops, SlotRules<S> rules, int[] restoreOrder, int[] storageOrder) {
        this.ops = ops;
        this.rules = rules;
        this.restoreOrder = restoreOrder.clone();
        this.storageOrder = storageOrder.clone();
    }

    public RestorePlan<S> plan(List<S> player, List<S> grave, List<S> extras) {
        if (player.size() != grave.size()) {
            throw new IllegalArgumentException("player and grave must use the same slot numbering");
        }
        List<S> work = copyAll(player);
        List<S> left = copyAll(grave);
        List<S> leftExtras = copyAll(extras);
        int before = total(left) + total(leftExtras);

        List<Integer> liftedSlots = new ArrayList<>();
        List<S> liftedStacks = new ArrayList<>();
        List<Integer> unplaced = new ArrayList<>();

        for (int slot : restoreOrder) {
            S fromGrave = left.get(slot);
            if (ops.isEmpty(fromGrave)) {
                continue;
            }
            S current = work.get(slot);
            if (!rules.accepts(slot, fromGrave)) {
                unplaced.add(slot);
            } else if (ops.isEmpty(current)) {
                work.set(slot, fromGrave);
                left.set(slot, ops.empty());
            } else if (ops.canMerge(current, fromGrave)) {
                int moved = Math.min(ops.maxStackSize(current) - ops.count(current), ops.count(fromGrave));
                if (moved > 0) {
                    work.set(slot, ops.withCount(current, ops.count(current) + moved));
                    int rest = ops.count(fromGrave) - moved;
                    left.set(slot, rest > 0 ? ops.withCount(fromGrave, rest) : ops.empty());
                }
                if (!ops.isEmpty(left.get(slot))) {
                    unplaced.add(slot);
                }
            } else if (rules.isLocked(slot, current)) {
                unplaced.add(slot);
            } else {
                liftedSlots.add(slot);
                liftedStacks.add(current);
                work.set(slot, fromGrave);
                left.set(slot, ops.empty());
            }
        }

        for (int i = 0; i < liftedSlots.size(); i++) {
            int slot = liftedSlots.get(i);
            S stack = liftedStacks.get(i);
            List<S> trial = new ArrayList<>(work);
            if (ops.isEmpty(insert(trial, stack))) {
                work = trial;
            } else {
                left.set(slot, work.get(slot));
                work.set(slot, stack);
                unplaced.add(slot);
            }
        }

        for (int slot : restoreOrder) {
            if (unplaced.contains(slot)) {
                left.set(slot, insert(work, left.get(slot)));
            }
        }
        for (int i = 0; i < leftExtras.size(); i++) {
            leftExtras.set(i, insert(work, leftExtras.get(i)));
        }

        int remaining = total(left) + total(leftExtras);
        RestorePlan<S> plan = new RestorePlan<>(work, left, leftExtras, before - remaining, remaining);
        if (!conserved(player, grave, extras, plan)) {
            return new RestorePlan<>(copyAll(player), copyAll(grave), copyAll(extras), 0, before);
        }
        return plan;
    }

    /** Puts as much of the stack as possible into the storage slots and returns what is left over. */
    private S insert(List<S> slots, S stack) {
        if (ops.isEmpty(stack)) {
            return ops.empty();
        }
        int rest = ops.count(stack);
        for (int slot : storageOrder) {
            if (rest == 0) {
                break;
            }
            S current = slots.get(slot);
            if (!ops.isEmpty(current) && ops.canMerge(current, stack)) {
                int moved = Math.min(ops.maxStackSize(current) - ops.count(current), rest);
                if (moved > 0) {
                    slots.set(slot, ops.withCount(current, ops.count(current) + moved));
                    rest -= moved;
                }
            }
        }
        for (int slot : storageOrder) {
            if (rest == 0) {
                break;
            }
            if (ops.isEmpty(slots.get(slot))) {
                int moved = Math.min(ops.maxStackSize(stack), rest);
                slots.set(slot, ops.withCount(stack, moved));
                rest -= moved;
            }
        }
        return rest > 0 ? ops.withCount(stack, rest) : ops.empty();
    }

    private List<S> copyAll(List<S> stacks) {
        List<S> copy = new ArrayList<>(stacks.size());
        for (S stack : stacks) {
            copy.add(ops.isEmpty(stack) ? ops.empty() : ops.withCount(stack, ops.count(stack)));
        }
        return copy;
    }

    private int total(List<S> stacks) {
        int sum = 0;
        for (S stack : stacks) {
            if (!ops.isEmpty(stack)) {
                sum += ops.count(stack);
            }
        }
        return sum;
    }

    private boolean conserved(List<S> player, List<S> grave, List<S> extras, RestorePlan<S> plan) {
        Map<Object, Integer> counts = new HashMap<>();
        tally(counts, player, 1);
        tally(counts, grave, 1);
        tally(counts, extras, 1);
        tally(counts, plan.player(), -1);
        tally(counts, plan.grave(), -1);
        tally(counts, plan.extras(), -1);
        for (int value : counts.values()) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    private void tally(Map<Object, Integer> counts, List<S> stacks, int sign) {
        for (S stack : stacks) {
            if (!ops.isEmpty(stack)) {
                counts.merge(ops.kindKey(stack), sign * ops.count(stack), Integer::sum);
            }
        }
    }
}
