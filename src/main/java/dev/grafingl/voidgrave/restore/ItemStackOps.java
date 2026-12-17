package dev.grafingl.voidgrave.restore;

import net.minecraft.world.item.ItemStack;

/** Lets the restore planner work with real item stacks. Stacks are compared with all their data. */
public enum ItemStackOps implements StackOps<ItemStack> {
    INSTANCE;

    @Override
    public ItemStack empty() {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isEmpty(ItemStack stack) {
        return stack.isEmpty();
    }

    @Override
    public int count(ItemStack stack) {
        return stack.getCount();
    }

    @Override
    public int maxStackSize(ItemStack stack) {
        return stack.getMaxStackSize();
    }

    @Override
    public boolean canMerge(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    @Override
    public ItemStack withCount(ItemStack stack, int count) {
        return stack.copyWithCount(count);
    }

    @Override
    public Object kindKey(ItemStack stack) {
        return new Kind(stack);
    }

    private static final class Kind {
        private final ItemStack stack;

        private Kind(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Kind kind && ItemStack.isSameItemSameComponents(this.stack, kind.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(this.stack);
        }
    }
}
