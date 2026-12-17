package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;

import dev.grafingl.voidgrave.placement.VoidRise;
import org.junit.Test;

public class VoidRiseTest {
    private static final double HEIGHT = 3.5;

    @Test
    public void risesExactlyTwentyBlocksWhenThatIsInsideTheWorld() {
        assertEquals(30.0, VoidRise.settleY(10.0, 20, 0, 256, HEIGHT), 1e-9);
    }

    @Test
    public void deathBelowTheWorldEndsOnTheLowestBuildableLayer() {
        assertEquals(-63.0, VoidRise.settleY(-200.0, 20, -64, 320, HEIGHT), 1e-9);
        assertEquals(-63.0, VoidRise.settleY(-130.0, 20, -64, 320, HEIGHT), 1e-9);
    }

    @Test
    public void neverGoesUpToWhereThePlayerFellFrom() {
        double y = VoidRise.settleY(-140.0, 20, -64, 320, HEIGHT);
        assertEquals(-63.0, y, 1e-9);
    }

    @Test
    public void staysBelowTheBuildLimit() {
        assertEquals(256 - HEIGHT - 1.0, VoidRise.settleY(250.0, 20, 0, 256, HEIGHT), 1e-9);
    }

    @Test
    public void worksInDimensionsWithUnusualHeight() {
        assertEquals(-2031.0, VoidRise.settleY(-2100.0, 20, -2032, 2032, HEIGHT), 1e-9);
        assertEquals(1.0, VoidRise.settleY(-70.0, 20, 0, 128, HEIGHT), 1e-9);
    }
}
