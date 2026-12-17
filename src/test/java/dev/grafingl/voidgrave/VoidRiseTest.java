package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;

import dev.grafingl.voidgrave.placement.VoidRise;
import java.util.OptionalDouble;
import org.junit.Test;

public class VoidRiseTest {
    private static final double HEIGHT = 2.3;

    @Test
    public void risesExactlyTwentyBlocksWhenThatIsReachable() {
        assertEquals(30.0, VoidRise.settleY(10.0, 20, 0, 256, OptionalDouble.empty(), true, HEIGHT), 1e-9);
    }

    @Test
    public void deepDeathIsLiftedToTheLowestBuildableLayer() {
        assertEquals(-63.0, VoidRise.settleY(-200.0, 20, -64, 320, OptionalDouble.empty(), true, HEIGHT), 1e-9);
    }

    @Test
    public void floatingIslandDeathIsLiftedToWhereThePlayerStood() {
        assertEquals(187.0, VoidRise.settleY(-140.0, 20, -64, 320, OptionalDouble.of(187.0), true, HEIGHT), 1e-9);
    }

    @Test
    public void lastGroundIsIgnoredWhenTheOptionIsOff() {
        assertEquals(-63.0, VoidRise.settleY(-140.0, 20, -64, 320, OptionalDouble.of(187.0), false, HEIGHT), 1e-9);
    }

    @Test
    public void neverLeavesTheBuildHeight() {
        assertEquals(256 - HEIGHT - 1.0, VoidRise.settleY(250.0, 20, 0, 256, OptionalDouble.empty(), true, HEIGHT), 1e-9);
    }

    @Test
    public void worksInDimensionsWithUnusualHeight() {
        assertEquals(-2031.0, VoidRise.settleY(-2100.0, 20, -2032, 2032, OptionalDouble.empty(), true, HEIGHT), 1e-9);
    }
}
