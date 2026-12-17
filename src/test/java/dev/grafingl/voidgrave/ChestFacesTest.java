package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import dev.grafingl.voidgrave.building.ChestFaces;
import org.junit.Test;

public class ChestFacesTest {
    private static final double HALF = 0.4;
    private static final double HEIGHT = 0.85;

    @Test
    public void aSpotOnASideWallBelongsToThatSide() {
        assertEquals(ChestFaces.EAST, ChestFaces.side(0.4, 0.3, 0.1, HALF, HEIGHT));
        assertEquals(ChestFaces.WEST, ChestFaces.side(-0.4, 0.8, -0.39, HALF, HEIGHT));
        assertEquals(ChestFaces.SOUTH, ChestFaces.side(0.2, 0.01, 0.4, HALF, HEIGHT));
        assertEquals(ChestFaces.NORTH, ChestFaces.side(-0.1, 0.5, -0.4, HALF, HEIGHT));
    }

    @Test
    public void aSpotAwayFromTheWallsIsOnTheLidOrTheBottom() {
        assertEquals(ChestFaces.UP, ChestFaces.side(0.1, 0.85, -0.2, HALF, HEIGHT));
        assertEquals(ChestFaces.DOWN, ChestFaces.side(0.0, 0.0, 0.0, HALF, HEIGHT));
        // The player's picture of the hover can be a little off; the nearer of the two still wins.
        assertEquals(ChestFaces.UP, ChestFaces.side(0.3, 0.92, 0.3, HALF, HEIGHT));
        assertEquals(ChestFaces.DOWN, ChestFaces.side(0.3, -0.06, 0.3, HALF, HEIGHT));
    }

    @Test
    public void theBlockNextToASideNeverReachesIntoTheChest() {
        for (double max = -3.0; max < 3.0; max += 0.0371) {
            int cell = ChestFaces.cellBeyond(max);
            assertTrue("cell " + cell + " starts before " + max, cell >= max - 1.0E-6);
            assertTrue("cell " + cell + " is further than needed from " + max, cell < max + 1.0);
        }
        for (double min = -3.0; min < 3.0; min += 0.0371) {
            int cell = ChestFaces.cellBefore(min);
            assertTrue("cell " + cell + " ends after " + min, cell + 1 <= min + 1.0E-6);
            assertTrue("cell " + cell + " is further than needed from " + min, cell + 1 > min - 1.0);
        }
    }

    @Test
    public void aChestThatEndsOnAGridLineGetsTheBlockRightNextToIt() {
        assertEquals(11, ChestFaces.cellBeyond(11.0));
        assertEquals(10, ChestFaces.cellBefore(11.0));
        assertEquals(-63, ChestFaces.cellBeyond(-63.0));
        assertEquals(-64, ChestFaces.cellBefore(-63.0));
    }

    @Test
    public void gridCellsWorkBelowZero() {
        assertEquals(-1, ChestFaces.cellAt(-0.2));
        assertEquals(-64, ChestFaces.cellAt(-63.5));
        assertEquals(0, ChestFaces.cellAt(0.0));
        assertEquals(-62, ChestFaces.cellBeyond(-62.15));
        assertEquals(-64, ChestFaces.cellBefore(-62.6));
    }
}
