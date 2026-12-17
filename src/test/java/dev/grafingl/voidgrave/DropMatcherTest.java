package dev.grafingl.voidgrave;

import static org.junit.Assert.assertArrayEquals;

import dev.grafingl.voidgrave.death.DropMatcher;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class DropMatcherTest {
    private static boolean same(FakeStack a, FakeStack b) {
        return a.equals(b);
    }

    @Test
    public void sameObjectsAreMatchedToTheirSlots() {
        FakeStack sword = FakeStack.of("sword");
        FakeStack twin = FakeStack.of("sword");
        List<FakeStack> live = Arrays.asList(sword, null, twin);
        List<FakeStack> copies = Arrays.asList(FakeStack.of("sword"), null, FakeStack.of("sword"));
        int[] slots = DropMatcher.match(live, copies, List.of(twin, sword), DropMatcherTest::same);
        assertArrayEquals(new int[] {2, 0}, slots);
    }

    @Test
    public void replacedStacksFallBackToEqualContent() {
        List<FakeStack> live = Arrays.asList(FakeStack.of("dirt", 5), FakeStack.of("dirt", 7), null);
        List<FakeStack> copies = Arrays.asList(FakeStack.of("dirt", 5), FakeStack.of("dirt", 7), null);
        List<FakeStack> drops = List.of(FakeStack.of("dirt", 7), FakeStack.of("dirt", 5), FakeStack.of("ring"));
        int[] slots = DropMatcher.match(live, copies, drops, DropMatcherTest::same);
        assertArrayEquals(new int[] {1, 0, DropMatcher.NO_SLOT}, slots);
    }

    @Test
    public void aSlotIsNeverClaimedTwice() {
        List<FakeStack> live = Arrays.asList(FakeStack.of("dirt", 5), null);
        List<FakeStack> copies = Arrays.asList(FakeStack.of("dirt", 5), null);
        List<FakeStack> drops = List.of(FakeStack.of("dirt", 5), FakeStack.of("dirt", 5));
        int[] slots = DropMatcher.match(live, copies, drops, DropMatcherTest::same);
        assertArrayEquals(new int[] {0, DropMatcher.NO_SLOT}, slots);
    }
}
