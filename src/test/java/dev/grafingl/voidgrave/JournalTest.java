package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.grafingl.voidgrave.journal.ChestStatus;
import dev.grafingl.voidgrave.journal.Paging;
import dev.grafingl.voidgrave.journal.TeleportCommand;
import org.junit.Test;

public class JournalTest {
    @Test
    public void theCommandNamesTheDimensionSoItWorksFromAnywhere() {
        assertEquals("/execute in minecraft:the_nether run tp @s 245 67 -381", TeleportCommand.anywhere("minecraft:the_nether", 245, 67, -381));
        assertEquals("/execute in somemod:pocket/world_3 run tp @s -1 -64 0", TeleportCommand.anywhere("somemod:pocket/world_3", -1, -64, 0));
    }

    @Test
    public void theShortCommandIsOnlyOfferedInsideTheSameDimension() {
        assertEquals("/tp @s 245 -72 -381", TeleportCommand.from("minecraft:overworld", "minecraft:overworld", 245, -72, -381));
        assertEquals("/execute in minecraft:the_end run tp @s 0 1 0", TeleportCommand.from("minecraft:overworld", "minecraft:the_end", 0, 1, 0));
        assertEquals("/execute in minecraft:overworld run tp @s 0 1 0", TeleportCommand.from("", "minecraft:overworld", 0, 1, 0));
    }

    @Test
    public void anEmptyLogHasOneEmptyPage() {
        assertEquals(1, Paging.pages(0));
        assertEquals(0, Paging.countOn(0, 0));
        assertEquals(0, Paging.clampPage(5, 0));
    }

    @Test
    public void pagesGoFromTheNewestDeathToTheOldest() {
        // Five deaths, indexes 0..4, oldest first.
        assertEquals(3, Paging.pages(5));
        assertEquals(4, Paging.firstIndex(0, 5));
        assertEquals(2, Paging.countOn(0, 5));
        assertEquals(2, Paging.firstIndex(1, 5));
        assertEquals(2, Paging.countOn(1, 5));
        assertEquals(0, Paging.firstIndex(2, 5));
        assertEquals(1, Paging.countOn(2, 5));
    }

    @Test
    public void everyDeathOfALongLogIsOnExactlyOnePage() {
        for (int deaths = 1; deaths <= 501; deaths += 7) {
            boolean[] seen = new boolean[deaths];
            for (int page = 0; page < Paging.pages(deaths); page++) {
                int first = Paging.firstIndex(page, deaths);
                int count = Paging.countOn(page, deaths);
                assertTrue(count >= 1 && count <= Paging.PER_PAGE);
                for (int i = 0; i < count; i++) {
                    assertFalse("death " + (first - i) + " shown twice", seen[first - i]);
                    seen[first - i] = true;
                }
            }
            for (boolean shown : seen) {
                assertTrue(shown);
            }
        }
    }

    @Test
    public void pageNumbersOutsideTheLogAreBroughtBackIn() {
        assertEquals(0, Paging.clampPage(-3, 9));
        assertEquals(4, Paging.clampPage(99, 9));
        assertEquals(2, Paging.clampPage(2, 9));
    }

    @Test
    public void statusesSurviveSavingAndUnknownOnesFallBack() {
        for (ChestStatus status : ChestStatus.values()) {
            assertEquals(status, ChestStatus.byName(status.name(), ChestStatus.MISSING));
            assertEquals(status, ChestStatus.byIndex(status.ordinal()));
        }
        assertEquals(ChestStatus.NONE, ChestStatus.byName("", ChestStatus.NONE));
        assertEquals(ChestStatus.MISSING, ChestStatus.byIndex(77));
        assertTrue(ChestStatus.WAITING.holdsItems() && ChestStatus.PARTIAL.holdsItems());
        assertFalse(ChestStatus.RETURNED.holdsItems() || ChestStatus.NONE.holdsItems() || ChestStatus.MISSING.holdsItems());
    }
}
