package dev.grafingl.voidgrave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.grafingl.voidgrave.grave.RopeSimulation;
import org.junit.Test;

public class RopeSimulationTest {
    private static float length(RopeSimulation rope) {
        float total = 0.0F;
        for (int i = 0; i < RopeSimulation.SEGMENTS; i++) {
            float dx = rope.x(i + 1, 1.0F) - rope.x(i, 1.0F);
            float dy = rope.y(i + 1, 1.0F) - rope.y(i, 1.0F);
            float dz = rope.z(i + 1, 1.0F) - rope.z(i, 1.0F);
            total += (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return total;
    }

    @Test
    public void aTautRopeIsAStraightLineBetweenItsEnds() {
        RopeSimulation rope = new RopeSimulation();
        for (int tick = 0; tick < 100; tick++) {
            rope.step(0.0F, 0.0F, 0.0F, 0.0F, RopeSimulation.TAUT_SPAN, 0.0F);
        }
        for (int i = 0; i < RopeSimulation.POINTS; i++) {
            assertEquals(0.0F, rope.x(i, 1.0F), 0.01F);
            assertEquals(RopeSimulation.TAUT_SPAN * i / RopeSimulation.SEGMENTS, rope.y(i, 1.0F), 0.01F);
        }
    }

    @Test
    public void theEndsStayWhereTheyArePut() {
        RopeSimulation rope = new RopeSimulation();
        for (int tick = 0; tick < 60; tick++) {
            float sway = (float) Math.sin(tick * 0.3) * 0.4F;
            rope.step(sway, 0.1F, -sway, 0.2F, 0.5F + sway * 0.2F, 0.1F);
            assertEquals(sway, rope.x(0, 1.0F), 1e-5F);
            assertEquals(-sway, rope.z(0, 1.0F), 1e-5F);
            assertEquals(0.2F, rope.x(RopeSimulation.SEGMENTS, 1.0F), 1e-5F);
        }
    }

    @Test
    public void aSlackRopeSagsAndKeepsItsLength() {
        RopeSimulation rope = new RopeSimulation();
        for (int tick = 0; tick < 200; tick++) {
            rope.step(0.0F, 0.0F, 0.0F, 0.3F, 0.1F, 0.0F);
        }
        assertEquals(RopeSimulation.LENGTH, length(rope), RopeSimulation.LENGTH * 0.05F);
        float lowest = Float.MAX_VALUE;
        for (int i = 0; i < RopeSimulation.POINTS; i++) {
            lowest = Math.min(lowest, rope.y(i, 1.0F));
        }
        assertTrue("a slack rope should hang below both ends, lowest point " + lowest, lowest < -0.1F);
    }

    @Test
    public void wildMovementNeverBreaksIt() {
        RopeSimulation rope = new RopeSimulation();
        for (int tick = 0; tick < 500; tick++) {
            float jump = tick % 50 == 0 ? 30.0F : 0.0F;
            rope.step(jump, (float) Math.sin(tick) * 3.0F, 0.0F, jump + 0.2F, 0.6F, (float) Math.cos(tick * 0.7) * 0.3F);
            for (int i = 0; i < RopeSimulation.POINTS; i++) {
                assertFalse(Float.isNaN(rope.x(i, 0.5F)) || Float.isNaN(rope.y(i, 0.5F)) || Float.isNaN(rope.z(i, 0.5F)));
            }
        }
        for (int tick = 0; tick < 100; tick++) {
            rope.step(0.0F, 0.0F, 0.0F, 0.0F, RopeSimulation.TAUT_SPAN, 0.0F);
        }
        assertEquals(RopeSimulation.TAUT_SPAN, length(rope), 0.015F);
    }
}
