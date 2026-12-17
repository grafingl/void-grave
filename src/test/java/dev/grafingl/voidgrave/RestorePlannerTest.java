package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.grafingl.voidgrave.grave.GraveSlots;
import dev.grafingl.voidgrave.restore.RestorePlan;
import dev.grafingl.voidgrave.restore.RestorePlanner;
import dev.grafingl.voidgrave.restore.SlotRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.Test;

public class RestorePlannerTest {
    private static final int SLOTS = GraveSlots.PLAYER_SLOTS;
    private static final int HEAD = GraveSlots.ARMOR_START + 3;
    private static final int OFFHAND = GraveSlots.OFFHAND;

    private static List<FakeStack> empty() {
        return new ArrayList<>(Collections.nCopies(SLOTS, FakeStack.EMPTY));
    }

    private static RestorePlan<FakeStack> plan(List<FakeStack> player, List<FakeStack> grave, List<FakeStack> extras, SlotRules<FakeStack> rules) {
        return new RestorePlanner<>(FakeStack.OPS, rules, GraveSlots.RESTORE_ORDER, GraveSlots.STORAGE_ORDER).plan(player, grave, extras);
    }

    private static RestorePlan<FakeStack> plan(List<FakeStack> player, List<FakeStack> grave) {
        return plan(player, grave, List.of(), FakeStack.FREE);
    }

    private static Map<String, Integer> tally(List<List<FakeStack>> lists) {
        Map<String, Integer> counts = new HashMap<>();
        for (List<FakeStack> list : lists) {
            for (FakeStack stack : list) {
                if (stack.count() > 0) {
                    counts.merge(stack.kind(), stack.count(), Integer::sum);
                }
            }
        }
        return counts;
    }

    @Test
    public void emptyInventoryGetsEverySlotBack() {
        List<FakeStack> grave = empty();
        for (int i = 0; i < SLOTS; i++) {
            grave.set(i, FakeStack.of("item" + i));
        }
        RestorePlan<FakeStack> plan = plan(empty(), grave);
        assertEquals(grave, plan.player());
        assertTrue(plan.complete());
        assertEquals(SLOTS, plan.movedItems());
    }

    @Test
    public void hotbarOrderIsRestoredExactly() {
        String[] hotbar = {"sword", "pickaxe", "axe", "shovel", "food", "torch", "blocks", "water_bucket", "bow"};
        List<FakeStack> grave = empty();
        for (int i = 0; i < hotbar.length; i++) {
            grave.set(i, FakeStack.of(hotbar[i]));
        }
        RestorePlan<FakeStack> plan = plan(empty(), grave);
        for (int i = 0; i < hotbar.length; i++) {
            assertEquals(hotbar[i], plan.player().get(i).kind());
        }
    }

    @Test
    public void newItemInOriginalSlotIsMovedAside() {
        List<FakeStack> grave = empty();
        grave.set(0, FakeStack.of("sword"));
        List<FakeStack> player = empty();
        player.set(0, FakeStack.of("wooden_pickaxe"));
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals("sword", plan.player().get(0).kind());
        assertEquals("wooden_pickaxe", plan.player().get(GraveSlots.STORAGE_ORDER[0]).kind());
        assertTrue(plan.complete());
    }

    @Test
    public void liftedItemNeverTakesAnotherOriginalSlot() {
        List<FakeStack> grave = empty();
        grave.set(0, FakeStack.of("sword"));
        for (int slot : GraveSlots.STORAGE_ORDER) {
            if (slot != 0 && slot != 20) {
                grave.set(slot, FakeStack.of("old" + slot));
            }
        }
        List<FakeStack> player = empty();
        player.set(0, FakeStack.of("wooden_pickaxe"));
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals("sword", plan.player().get(0).kind());
        assertEquals("wooden_pickaxe", plan.player().get(20).kind());
        for (int slot : GraveSlots.STORAGE_ORDER) {
            if (slot != 0 && slot != 20) {
                assertEquals("old" + slot, plan.player().get(slot).kind());
            }
        }
        assertTrue(plan.complete());
    }

    @Test
    public void fullInventoryKeepsBothSidesUntouched() {
        List<FakeStack> grave = empty();
        List<FakeStack> player = empty();
        for (int i = 0; i < SLOTS; i++) {
            grave.set(i, FakeStack.of("old" + i));
            player.set(i, FakeStack.of("new" + i));
        }
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals(player, plan.player());
        assertEquals(grave, plan.grave());
        assertFalse(plan.movedAnything());
        assertEquals(SLOTS, plan.remainingItems());
    }

    @Test
    public void oneFreeSlotAllowsExactlyOneExchange() {
        List<FakeStack> grave = empty();
        List<FakeStack> player = empty();
        for (int i = 0; i < GraveSlots.STORAGE_SLOTS; i++) {
            grave.set(i, FakeStack.of("old" + i));
            player.set(i, FakeStack.of("new" + i));
        }
        player.set(30, FakeStack.EMPTY);
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals("old30", plan.player().get(30).kind());
        assertEquals(1, plan.movedItems());
        assertEquals(GraveSlots.STORAGE_SLOTS - 1, plan.remainingItems());
        assertEquals("old0", plan.grave().get(0).kind());
        assertEquals("new0", plan.player().get(0).kind());
    }

    @Test
    public void leftoversKeepTheirOriginalSlotForTheNextTry() {
        List<FakeStack> grave = empty();
        List<FakeStack> player = empty();
        for (int i = 0; i < GraveSlots.STORAGE_SLOTS; i++) {
            grave.set(i, FakeStack.of("old" + i));
            player.set(i, FakeStack.of("new" + i));
        }
        RestorePlan<FakeStack> first = plan(player, grave);
        assertFalse(first.movedAnything());
        RestorePlan<FakeStack> second = plan(empty(), first.grave());
        assertTrue(second.complete());
        for (int i = 0; i < GraveSlots.STORAGE_SLOTS; i++) {
            assertEquals("old" + i, second.player().get(i).kind());
        }
    }

    @Test
    public void armorAndOffhandReturnToTheirSlots() {
        List<FakeStack> grave = empty();
        grave.set(HEAD, FakeStack.of("diamond_helmet"));
        grave.set(GraveSlots.ARMOR_START + 2, FakeStack.of("elytra"));
        grave.set(OFFHAND, FakeStack.of("shield"));
        List<FakeStack> player = empty();
        player.set(HEAD, FakeStack.of("leather_cap"));
        player.set(OFFHAND, FakeStack.of("torch", 12));
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals("diamond_helmet", plan.player().get(HEAD).kind());
        assertEquals("elytra", plan.player().get(GraveSlots.ARMOR_START + 2).kind());
        assertEquals("shield", plan.player().get(OFFHAND).kind());
        assertEquals(tally(List.of(player, grave)), tally(List.of(plan.player(), plan.grave())));
        assertTrue(plan.complete());
    }

    @Test
    public void cursedArmorIsNotTakenOff() {
        List<FakeStack> grave = empty();
        grave.set(HEAD, FakeStack.of("diamond_helmet"));
        List<FakeStack> player = empty();
        player.set(HEAD, FakeStack.of("cursed_pumpkin"));
        RestorePlan<FakeStack> plan = plan(player, grave, List.of(), FakeStack.CURSED);
        assertEquals("cursed_pumpkin", plan.player().get(HEAD).kind());
        assertEquals("diamond_helmet", plan.player().get(GraveSlots.STORAGE_ORDER[0]).kind());
        assertTrue(plan.complete());
    }

    @Test
    public void wornArmorStaysWhenThereIsNoRoomForIt() {
        List<FakeStack> grave = empty();
        grave.set(HEAD, FakeStack.of("diamond_helmet"));
        List<FakeStack> player = empty();
        player.set(HEAD, FakeStack.of("leather_cap"));
        for (int slot : GraveSlots.STORAGE_ORDER) {
            player.set(slot, FakeStack.of("junk" + slot));
        }
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals("leather_cap", plan.player().get(HEAD).kind());
        assertEquals("diamond_helmet", plan.grave().get(HEAD).kind());
        assertFalse(plan.movedAnything());
    }

    @Test
    public void sameItemsMergeAndOverflowGoesToStorage() {
        List<FakeStack> grave = empty();
        grave.set(3, FakeStack.of("cobblestone", 40));
        List<FakeStack> player = empty();
        player.set(3, FakeStack.of("cobblestone", 50));
        RestorePlan<FakeStack> plan = plan(player, grave);
        assertEquals(64, plan.player().get(3).count());
        assertEquals(26, plan.player().get(GraveSlots.STORAGE_ORDER[0]).count());
        assertTrue(plan.complete());
    }

    @Test
    public void extrasUseFreeSlotsAndTheRestStays() {
        List<FakeStack> player = empty();
        for (int slot : GraveSlots.STORAGE_ORDER) {
            player.set(slot, FakeStack.of("junk" + slot));
        }
        player.set(15, FakeStack.EMPTY);
        List<FakeStack> extras = List.of(FakeStack.of("ring"), FakeStack.of("charm"));
        RestorePlan<FakeStack> plan = plan(player, empty(), extras, FakeStack.FREE);
        assertEquals("ring", plan.player().get(15).kind());
        assertEquals(1, plan.remainingItems());
        assertEquals("charm", plan.extras().get(1).kind());
        assertEquals(0, plan.extras().get(0).count());
    }

    @Test
    public void inputsAreNeverModified() {
        List<FakeStack> grave = empty();
        grave.set(0, FakeStack.of("sword"));
        List<FakeStack> player = empty();
        player.set(0, FakeStack.of("stick", 3));
        List<FakeStack> graveBefore = new ArrayList<>(grave);
        List<FakeStack> playerBefore = new ArrayList<>(player);
        plan(player, grave);
        assertEquals(graveBefore, grave);
        assertEquals(playerBefore, player);
    }

    @Test
    public void randomInventoriesNeverLoseOrDuplicateItems() {
        Random random = new Random(20241217L);
        String[] kinds = {"dirt", "stone", "arrow", "sword", "pickaxe", "bread", "pearl", "bucket"};
        for (int round = 0; round < 5000; round++) {
            List<FakeStack> grave = empty();
            List<FakeStack> player = empty();
            List<FakeStack> extras = new ArrayList<>();
            for (int i = 0; i < SLOTS; i++) {
                if (random.nextInt(3) != 0) {
                    grave.set(i, randomStack(random, kinds));
                }
                if (random.nextInt(4) < round % 5) {
                    player.set(i, randomStack(random, kinds));
                }
            }
            for (int i = random.nextInt(6); i > 0; i--) {
                extras.add(randomStack(random, kinds));
            }
            RestorePlan<FakeStack> plan = plan(player, grave, extras, FakeStack.CURSED);
            assertEquals(tally(List.of(player, grave, extras)), tally(List.of(plan.player(), plan.grave(), plan.extras())));
            assertEquals(plan, plan(player, grave, extras, FakeStack.CURSED));
            for (int i = 0; i < SLOTS; i++) {
                FakeStack now = plan.player().get(i);
                assertTrue(now.count() <= Math.max(now.max(), player.get(i).count()));
                FakeStack before = player.get(i);
                if (before.kind().startsWith("cursed")) {
                    assertEquals(before, now);
                }
                FakeStack left = plan.grave().get(i);
                if (left.count() > 0) {
                    assertEquals(grave.get(i).kind(), left.kind());
                }
            }
            int remaining = 0;
            for (FakeStack stack : plan.grave()) {
                remaining += stack.count();
            }
            for (FakeStack stack : plan.extras()) {
                remaining += stack.count();
            }
            assertEquals(remaining, plan.remainingItems());
        }
    }

    private static FakeStack randomStack(Random random, String[] kinds) {
        String kind = kinds[random.nextInt(kinds.length)];
        boolean single = kind.equals("sword") || kind.equals("pickaxe") || kind.equals("bucket");
        if (random.nextInt(40) == 0) {
            return FakeStack.of("cursed_" + kind);
        }
        return single ? FakeStack.of(kind) : FakeStack.of(kind, 1 + random.nextInt(64));
    }
}
