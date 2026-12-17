package dev.grafingl.voidgrave.client;

import dev.grafingl.voidgrave.grave.GraveAnimation;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.TetherPhysics;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * Particles around a balloon chest, always at the place the chest really is. Runs on the client
 * only, once per tick for chests near the camera, and thins out with distance and with the
 * player's particle setting.
 */
public final class GraveEffects {
    private static final double MAX_DISTANCE_SQR = 64.0 * 64.0;
    private static final double FAR_DISTANCE_SQR = 24.0 * 24.0;
    private static final float ORBIT_RADIUS = 0.8F;
    private static final float CHEST_MIDDLE = 0.4F;
    private static final int PULSE_PERIOD = 120;

    private GraveEffects() {}

    public static void tick(GraveEntity grave) {
        float sinceRise = grave.ticksSinceRise(0.0F);
        if (sinceRise < 0.0F) {
            return;
        }
        boolean arrived = sinceRise >= GraveAnimation.RISE_TICKS;
        boolean arrivedJustNow = arrived && grave.markArrivalShown() && sinceRise < GraveAnimation.RISE_TICKS + 20;

        int thinning = thinning(grave);
        if (thinning == 0) {
            return;
        }
        Level level = grave.level();
        RandomSource random = grave.getRandom();
        int age = grave.tickCount;
        double x = grave.getX();
        double z = grave.getZ();
        double y = chestY(grave);

        float sinceDissolve = grave.ticksSinceDissolve(0.0F);
        if (sinceDissolve >= 0.0F) {
            dissolve(level, random, x, y + GraveAnimation.floatAway(GraveAnimation.dissolve(sinceDissolve)), z, thinning);
        } else if (!arrived) {
            rise(level, random, x, y, z, age, sinceRise, thinning);
        } else {
            if (arrivedJustNow) {
                ring(level, x, y, z, 18 / thinning, 0.13);
            }
            idle(level, random, x, y, z, age, thinning, grave.ageing());
        }
    }

    /** A cheerful burst out of the open chest when items were taken. */
    public static void itemsTaken(GraveEntity grave) {
        int thinning = thinning(grave);
        if (thinning == 0) {
            return;
        }
        Level level = grave.level();
        RandomSource random = grave.getRandom();
        double x = grave.getX();
        double z = grave.getZ();
        double y = chestY(grave) + 0.3;
        for (int i = 0; i < 24 / thinning; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double speed = 0.05 + random.nextDouble() * 0.12;
            double up = 0.12 + random.nextDouble() * 0.18;
            if (i % 3 == 0) {
                level.addParticle(ParticleTypes.GLOW, x, y, z, Math.cos(angle) * speed, up, Math.sin(angle) * speed);
            } else {
                // Wax sparkles take their speed in hundredths of a block per tick, halved sideways.
                level.addParticle(ParticleTypes.WAX_OFF, x, y, z, Math.cos(angle) * speed * 200.0, up * 100.0, Math.sin(angle) * speed * 200.0);
            }
        }
    }

    /** A few chips flying off when something hits the chest hard. */
    public static void knocked(GraveEntity grave) {
        int thinning = thinning(grave);
        if (thinning == 0) {
            return;
        }
        Level level = grave.level();
        RandomSource random = grave.getRandom();
        double y = chestY(grave);
        for (int i = 0; i < 8 / thinning; i++) {
            level.addParticle(ParticleTypes.CRIT, grave.getX(), y, grave.getZ(),
                    (random.nextDouble() - 0.5) * 0.6, random.nextDouble() * 0.4, (random.nextDouble() - 0.5) * 0.6);
        }
    }

    /** Height of the middle of the chest right now. */
    private static double chestY(GraveEntity grave) {
        return grave.getY() + grave.currentLift() + CHEST_MIDDLE;
    }

    /** 1 for everything, bigger numbers for fewer particles, 0 for none. */
    private static int thinning(GraveEntity grave) {
        Minecraft minecraft = Minecraft.getInstance();
        double distanceSqr = minecraft.gameRenderer.getMainCamera().getPosition().distanceToSqr(grave.position());
        if (distanceSqr > MAX_DISTANCE_SQR) {
            return 0;
        }
        int thinning = switch (minecraft.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
        return distanceSqr > FAR_DISTANCE_SQR ? thinning * 2 : thinning;
    }

    /** The trail the chest leaves while the balloon pulls it up. */
    private static void rise(Level level, RandomSource random, double x, double y, double z, int age, float sinceRise, int thinning) {
        if (sinceRise < GraveAnimation.MATERIALIZE_TICKS) {
            for (int i = 0; i < Math.max(1, 3 / thinning); i++) {
                double dx = random.nextGaussian();
                double dy = random.nextGaussian();
                double dz = random.nextGaussian();
                double length = Math.max(0.001, Math.sqrt(dx * dx + dy * dy + dz * dz));
                double radius = 1.5;
                dx = dx / length * radius;
                dy = dy / length * radius;
                dz = dz / length * radius;
                level.addParticle(ParticleTypes.REVERSE_PORTAL, x + dx, y + dy, z + dz, -dx * 0.08, -dy * 0.08, -dz * 0.08);
            }
        }
        if (age % thinning == 0) {
            float angle = age * 0.5F;
            level.addParticle(ParticleTypes.WAX_OFF, x + Mth.cos(angle) * 0.45, y - 0.45, z + Mth.sin(angle) * 0.45, 0.0, -6.0, 0.0);
        }
        if (age % (2 * thinning) == 0) {
            level.addParticle(ParticleTypes.GLOW, x + (random.nextDouble() - 0.5) * 0.8, y - 0.5, z + (random.nextDouble() - 0.5) * 0.8, 0.0, -0.08, 0.0);
        }
    }

    /** Quiet sparkles while the chest waits; an old, darkened chest sparkles less and smokes a little. */
    private static void idle(Level level, RandomSource random, double x, double y, double z, int age, int thinning, float ageing) {
        int slower = ageing > 0.66F ? 3 : ageing > 0.33F ? 2 : 1;
        if (age % (6 * thinning * slower) == 0) {
            float angle = age * 0.07F;
            level.addParticle(ParticleTypes.WAX_OFF, x + Mth.cos(angle) * ORBIT_RADIUS, y + Mth.sin(age * 0.05F) * 0.3, z + Mth.sin(angle) * ORBIT_RADIUS, 0.0, 1.0, 0.0);
        }
        if (age % (9 * thinning * slower) == 0) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double radius = 0.45 + random.nextDouble() * 0.45;
            level.addParticle(ParticleTypes.GLOW, x + Math.cos(angle) * radius, y - 0.3 + random.nextDouble() * 0.5, z + Math.sin(angle) * radius, 0.0, 0.03, 0.0);
        }
        if (ageing > 0.5F && age % (25 * thinning) == 0) {
            level.addParticle(ParticleTypes.SMOKE, x + (random.nextDouble() - 0.5) * 0.5, y + 0.3, z + (random.nextDouble() - 0.5) * 0.5, 0.0, 0.02, 0.0);
        }
        if (age % PULSE_PERIOD == 0 && ageing < 0.9F) {
            ring(level, x, y - 0.1, z, 12 / thinning, 0.06);
        }
    }

    private static void dissolve(Level level, RandomSource random, double x, double y, double z, int thinning) {
        for (int i = 0; i < Math.max(1, 3 / thinning); i++) {
            double dx = (random.nextDouble() - 0.5) * 0.8;
            double dz = (random.nextDouble() - 0.5) * 0.8;
            double height = random.nextBoolean() ? random.nextDouble() * 0.6 - 0.3 : TetherPhysics.REST_HEIGHT - CHEST_MIDDLE + random.nextDouble() * 0.6 - 0.3;
            level.addParticle(ParticleTypes.GLOW, x + dx, y + height, z + dz, dx * 0.05, 0.05 + random.nextDouble() * 0.05, dz * 0.05);
        }
    }

    private static void ring(Level level, double x, double y, double z, int count, double speed) {
        for (int i = 0; i < count; i++) {
            double angle = Mth.TWO_PI * i / count;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            level.addParticle(ParticleTypes.GLOW, x + cos * 0.5, y, z + sin * 0.5, cos * speed, 0.0, sin * speed);
        }
    }
}
