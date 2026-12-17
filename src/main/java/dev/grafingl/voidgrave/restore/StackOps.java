package dev.grafingl.voidgrave.restore;

/**
 * Minimal view of an item stack that the restore planner needs.
 * Keeping the planner behind this interface lets it be tested without the game.
 */
public interface StackOps<S> {
    S empty();

    boolean isEmpty(S stack);

    int count(S stack);

    int maxStackSize(S stack);

    /** True when both stacks hold the same item with the same data, so they may share a slot. */
    boolean canMerge(S a, S b);

    /** A new independent stack with the same item and data and the given count. */
    S withCount(S stack, int count);

    /** Key that is equal for stacks that {@link #canMerge}; used to verify that nothing is lost or duplicated. */
    Object kindKey(S stack);
}
