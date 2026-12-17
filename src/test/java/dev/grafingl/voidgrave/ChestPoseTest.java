package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import dev.grafingl.voidgrave.grave.ChestPose;
import dev.grafingl.voidgrave.grave.RopeSimulation;
import dev.grafingl.voidgrave.grave.TetherPhysics;
import org.junit.Test;

public class ChestPoseTest {
    private static final float REST = (float) TetherPhysics.REST_HEIGHT;

    private static float ropeSpan(ChestPose pose) {
        float dx = pose.knotX - pose.ringX;
        float dy = pose.knotY - pose.ringY;
        float dz = pose.knotZ - pose.ringZ;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Test
    public void atRestTheRopeIsExactlyTautAndVertical() {
        ChestPose pose = new ChestPose();
        pose.set(0.3F, 37.0F, 0.0F, 1.0F, 0.0F, REST, 0.0F);
        assertEquals(0.0F, pose.ringX, 1e-5F);
        assertEquals(0.3F + ChestPose.RING_HEIGHT, pose.ringY, 1e-5F);
        assertEquals(0.0F, pose.ringZ, 1e-5F);
        assertEquals(RopeSimulation.TAUT_SPAN, ropeSpan(pose), 1e-4F);
        assertEquals(0.0F, pose.chestRotX, 1e-5F);
        assertEquals(0.0F, pose.chestRotZ, 1e-5F);
        assertEquals(0.0F, pose.balloonRotX, 1e-5F);
        assertEquals(0.0F, pose.balloonRotZ, 1e-5F);
    }

    @Test
    public void theKnotIsAlwaysOneDropBelowTheBalloonTowardsTheRing() {
        ChestPose pose = new ChestPose();
        float[][] balloons = {{0.6F, 1.9F, -0.4F}, {-1.2F, 1.2F, 0.3F}, {0.2F, 0.4F, 1.0F}, {0.9F, -0.2F, 0.0F}};
        for (float[] balloon : balloons) {
            pose.set(-0.2F, 120.0F, 0.5F, 1.0F, balloon[0], balloon[1], balloon[2]);
            float dx = pose.balloonX - pose.knotX;
            float dy = pose.balloonY - pose.knotY;
            float dz = pose.balloonZ - pose.knotZ;
            assertEquals(ChestPose.KNOT_DROP, (float) Math.sqrt(dx * dx + dy * dy + dz * dz), 1e-4F);
            float toRing = (pose.ringX - pose.knotX) * dx + (pose.ringY - pose.knotY) * dy + (pose.ringZ - pose.knotZ) * dz;
            assertTrue("the knot should sit between the balloon and the ring", toRing <= 1e-4F);
        }
    }

    @Test
    public void theChestLeansTowardsTheBalloonButLessThanTheRope() {
        ChestPose pose = new ChestPose();
        pose.set(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, ChestPose.RING_HEIGHT + 1.0F, 0.0F);
        assertTrue("leaning towards +X means turning the other way around Z", pose.chestRotZ < -0.1F);
        assertTrue(Math.abs(pose.chestRotZ) < Math.abs(pose.balloonRotZ));
        assertEquals(0.0F, pose.chestRotX, 1e-5F);
    }

    @Test
    public void openingTheLidCarriesTheRingUpAndBack() {
        ChestPose closed = new ChestPose();
        closed.set(0.0F, 0.0F, 0.0F, 1.0F, 0.0F, REST, 0.0F);
        ChestPose open = new ChestPose();
        open.set(0.0F, 0.0F, 0.9F, 1.0F, 0.0F, REST, 0.0F);
        assertTrue("an open lid lifts its ring", open.ringY > closed.ringY + 0.05F);
        assertTrue("and moves it towards the hinge at the back", open.ringZ > closed.ringZ + 0.05F);
    }

    @Test
    public void aLimpBalloonKeepsItsKnotCloser() {
        ChestPose pose = new ChestPose();
        pose.set(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, REST, 0.0F);
        assertEquals(ChestPose.KNOT_DROP * 0.25F, pose.balloonY - pose.knotY, 1e-4F);
    }
}
