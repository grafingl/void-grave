package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.grafingl.voidgrave.grave.TetherPhysics;
import org.junit.Test;

public class TetherPhysicsTest {
    private static double ropeGap(TetherPhysics physics) {
        double dy = physics.balloonOffsetY() - TetherPhysics.RING_HEIGHT;
        return Math.sqrt(physics.balloonOffsetX() * physics.balloonOffsetX() + dy * dy + physics.balloonOffsetZ() * physics.balloonOffsetZ());
    }

    private static double distanceFromHome(TetherPhysics physics) {
        return Math.sqrt(physics.chestX() * physics.chestX() + physics.chestY() * physics.chestY() + physics.chestZ() * physics.chestZ());
    }

    @Test
    public void anUndisturbedChestStaysExactlyAtHome() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushChest(0.0, 0.0, 0.0);
        for (int tick = 0; tick < 200; tick++) {
            physics.stepFreely();
            assertEquals(0.0, distanceFromHome(physics), 1e-6);
            assertEquals(TetherPhysics.REST_HEIGHT, physics.balloonOffsetY(), 1e-6);
        }
        assertTrue(physics.isResting());
    }

    @Test
    public void aHitSendsTheChestAwayAndItComesBack() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushChest(0.8, 0.1, 0.0);
        double furthest = 0.0;
        int ticks = 0;
        while (!physics.isResting() && ticks < 2000) {
            physics.stepFreely();
            furthest = Math.max(furthest, distanceFromHome(physics));
            ticks++;
        }
        assertTrue("a hit should move the chest visibly, moved " + furthest, furthest > 1.5);
        assertTrue("an ordinary hit should not throw it far, moved " + furthest, furthest < 8.0);
        assertTrue("the chest must settle, still moving after " + ticks, physics.isResting());
        assertTrue("settling should take seconds, not minutes: " + ticks, ticks < 600);
        assertEquals(0.0, distanceFromHome(physics), 0.0);
    }

    @Test
    public void theSwingDiesDown() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushChest(1.0, 0.0, 0.5);
        double earlyPeak = 0.0;
        double latePeak = 0.0;
        for (int tick = 0; tick < 300; tick++) {
            physics.stepFreely();
            if (tick < 60) {
                earlyPeak = Math.max(earlyPeak, distanceFromHome(physics));
            } else if (tick >= 120) {
                latePeak = Math.max(latePeak, distanceFromHome(physics));
            }
        }
        assertTrue(latePeak < earlyPeak * 0.2);
    }

    @Test
    public void theRopeNeverStretchesAndTheBalloonNeverSinksIntoTheChest() {
        TetherPhysics physics = new TetherPhysics();
        double[][] knocks = {{1.5, 0.3, -0.7}, {0.0, 2.0, 0.0}, {-2.0, -1.0, 0.4}, {0.3, -2.5, 0.1}};
        for (int tick = 0; tick < 1200; tick++) {
            if (tick % 150 == 0) {
                double[] knock = knocks[(tick / 150) % knocks.length];
                if ((tick / 150) % 2 == 0) {
                    physics.pushChest(knock[0], knock[1], knock[2]);
                } else {
                    physics.pushBalloon(knock[0] * 2.0, knock[1] * 2.0, knock[2] * 2.0);
                }
            }
            physics.stepFreely();
            double gap = ropeGap(physics);
            assertTrue("rope stretched to " + gap, gap <= TetherPhysics.TETHER_LENGTH + 1e-6);
            assertTrue("balloon inside the chest, gap " + gap, gap >= TetherPhysics.MIN_GAP - 1e-6);
            assertFalse(Double.isNaN(gap));
            assertTrue(distanceFromHome(physics) < 40.0);
        }
    }

    @Test
    public void aKnockUpwardsLetsTheRopeGoSlack() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushChest(0.0, 1.2, 0.0);
        double smallestGap = TetherPhysics.TETHER_LENGTH;
        for (int tick = 0; tick < 40; tick++) {
            physics.stepFreely();
            smallestGap = Math.min(smallestGap, ropeGap(physics));
        }
        assertTrue("the chest should catch up with the balloon, gap " + smallestGap, smallestGap < TetherPhysics.TETHER_LENGTH - 0.2);
    }

    @Test
    public void hittingTheBalloonMovesItFirstAndTheChestLater() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushBalloon(1.5, 0.0, 0.0);
        physics.stepFreely();
        physics.stepFreely();
        assertTrue(physics.balloonOffsetX() > 0.5);
        assertTrue("the heavy chest should hardly have moved yet", Math.abs(physics.chestX()) < 0.25);
        double chestPeak = 0.0;
        for (int tick = 0; tick < 100; tick++) {
            physics.stepFreely();
            chestPeak = Math.max(chestPeak, Math.abs(physics.chestX()));
        }
        assertTrue("the rope should drag the chest along a little, moved " + chestPeak, chestPeak > 0.05);
        assertTrue("but far less than the balloon was thrown, moved " + chestPeak, chestPeak < 2.0);
    }

    @Test
    public void evenAHugeBlastIsLimited() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushChest(500.0, 300.0, -400.0);
        double furthest = 0.0;
        int ticks = 0;
        while (!physics.isResting() && ticks < 5000) {
            physics.stepFreely();
            furthest = Math.max(furthest, distanceFromHome(physics));
            ticks++;
        }
        assertTrue("thrown " + furthest, furthest < 60.0);
        assertTrue(physics.isResting());
    }

    @Test
    public void aWallStopsTheChestAndItStillComesHome() {
        TetherPhysics physics = new TetherPhysics();
        physics.pushChest(1.0, 0.0, 0.0);
        int ticks = 0;
        while (!physics.isResting() && ticks < 2000) {
            physics.accelerate();
            double wanted = physics.chestVx();
            double allowed = Math.min(wanted, 1.0 - physics.chestX());
            boolean hitWall = allowed < wanted - 1e-9;
            physics.chestMoved(allowed, physics.chestVy(), physics.chestVz(), hitWall, false, false);
            physics.balloonMoved(false);
            physics.settle();
            assertTrue(physics.chestX() <= 1.0 + 1e-9);
            ticks++;
        }
        assertTrue(physics.isResting());
    }

    @Test
    public void aChestLoadedAwayFromHomeReturns() {
        TetherPhysics physics = new TetherPhysics();
        physics.placeChest(3.0, -2.0, 1.0);
        assertFalse(physics.isResting());
        assertEquals(TetherPhysics.REST_HEIGHT, physics.balloonOffsetY(), 1e-9);
        for (int tick = 0; tick < 1500 && !physics.isResting(); tick++) {
            physics.stepFreely();
        }
        assertTrue(physics.isResting());
    }
}
