package dev.grafingl.voidgrave;

import dev.grafingl.voidgrave.grave.TetherPhysics;
import dev.grafingl.voidgrave.journal.JournalRefresh;
import org.junit.Test;
import static org.junit.Assert.*;

public class RepairRegressionTest {
    @Test public void tetherProjectionCannotBypassAnImmovableWall() {
        TetherPhysics p = new TetherPhysics();
        p.pushChest(2, 0, 0);
        p.accelerate();
        p.chestMoved(p.chestVx(), p.chestVy(), p.chestVz(), false, false, false);
        double[] proposed = {0};
        p.advanceBalloon((x,y,z) -> { proposed[0] = x; return false; });
        assertTrue("rope produced an actual sideways correction", proposed[0] > 0.1);
        assertEquals(0, p.chestX() + p.balloonOffsetX(), 1e-12);
        assertEquals(TetherPhysics.REST_HEIGHT, p.chestY() + p.balloonOffsetY(), 1e-12);
    }

    @Test public void openPageRefreshesRepeatedlyEvenWithoutTurning() {
        JournalRefresh refresh = new JournalRefresh();
        for (int tick = 1; tick <= 125; tick++) assertEquals(tick % 40 == 0, refresh.due());
        refresh.reset();
        for (int i = 1; i < 40; i++) assertFalse(refresh.due());
        assertTrue(refresh.due());
    }
}
