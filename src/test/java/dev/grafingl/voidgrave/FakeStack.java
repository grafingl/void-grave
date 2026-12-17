package dev.grafingl.voidgrave;

import dev.grafingl.voidgrave.restore.SlotRules;
import dev.grafingl.voidgrave.restore.StackOps;

/** Stand-in for an item stack so the planner can be tested without the game. */
record FakeStack(String kind, int count, int max) {
    static final FakeStack EMPTY = new FakeStack("", 0, 0);

    static FakeStack of(String kind) {
        return new FakeStack(kind, 1, 1);
    }

    static FakeStack of(String kind, int count) {
        return new FakeStack(kind, count, 64);
    }

    static final StackOps<FakeStack> OPS = new StackOps<>() {
        @Override
        public FakeStack empty() {
            return EMPTY;
        }

        @Override
        public boolean isEmpty(FakeStack stack) {
            return stack.count() == 0;
        }

        @Override
        public int count(FakeStack stack) {
            return stack.count();
        }

        @Override
        public int maxStackSize(FakeStack stack) {
            return stack.max();
        }

        @Override
        public boolean canMerge(FakeStack a, FakeStack b) {
            return a.kind().equals(b.kind());
        }

        @Override
        public FakeStack withCount(FakeStack stack, int count) {
            return new FakeStack(stack.kind(), count, stack.max());
        }

        @Override
        public Object kindKey(FakeStack stack) {
            return stack.kind();
        }
    };

    static final SlotRules<FakeStack> FREE = new SlotRules<>() {
        @Override
        public boolean isLocked(int slot, FakeStack current) {
            return false;
        }

        @Override
        public boolean accepts(int slot, FakeStack stack) {
            return true;
        }
    };

    static final SlotRules<FakeStack> CURSED = new SlotRules<>() {
        @Override
        public boolean isLocked(int slot, FakeStack current) {
            return current.kind().startsWith("cursed");
        }

        @Override
        public boolean accepts(int slot, FakeStack stack) {
            return true;
        }
    };
}
