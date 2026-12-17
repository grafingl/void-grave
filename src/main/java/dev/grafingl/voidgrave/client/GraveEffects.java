package dev.grafingl.voidgrave.client;

import dev.grafingl.voidgrave.grave.GraveAnimation;
import dev.grafingl.voidgrave.grave.GraveEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * Particles around a grave. Runs on the client only, once per tick for graves near the camera,
 * and thins out with distance and with the player's particle setting.
 */
public final class GraveEffects {
    private static final double MAX_DISTANCE_SQR = 64.0 * 64.0;
    private static final double FAR_DISTANCE_SQR = 24.0 * 24.0;
    private static final float ORBIT_RADIUS = 0.85F;
    private static final int PULSE_PERIOD = 120;

    private GraveEffects() {}

    public static void tick(GraveEntity grave) {
        Minecraft minecraft = Minecraft.getInstance();
        float sinceRise = grave.ticksSinceRise(0.0F);
        if (sinceRise < 0.0F) {
            return;
        }
        boolean arrived = sinceRise >= GraveAnimation.RISE_TICKS;
        boolean arrivedJustNow = arrived && grave.markArrivalShown() && sinceRise < GraveAnimation.RISE_TICKS + 20;

        double distanceSqr = minecraft.gameRenderer.getMainCamera().getPosition().distanceToSqr(grave.position());
        if (distanceSqr > MAX_DISTANCE_SQR) {
            return;
        }
        int thinning = switch (minecraft.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 2;
            case MINIMAL -> 4;
        };
        if (distanceSqr > FAR_DISTANCE_SQR) {
            thinning *= 2;
        }

        Level level = grave.level();
        RandomSource random = grave.getRandom();
        int age = grave.tickCount;
        double x = grave.getX();
        double z = grave.getZ();
        double y = grave.getY() + GraveAnimation.HOVER_BASE + GraveAnimation.hover(age, sinceRise)
                + GraveAnimation.riseOffset(sinceRise, grave.riseDistance());

        float sinceDissolve = grave.ticksSinceDissolve(0.0F);
        if (sinceDissolve >= 0.0F) {
            dissolve(level, random, x, y, z, thinning);
        } else if (!arrived) {
            rise(level, random, x, y, z, age, sinceRise, thinning);
        } else {
            if (arrivedJustNow) {
                ring(level, x, y + 0.6, z, 18 / thinning, 0.14);
            }
            idle(level, random, x, y, z, age, thinning);
        }
    }

    private static void rise(Level level, RandomSource random, double x, double y, double z, int age, float sinceRise, int thinning) {
        if (sinceRise < GraveAnimation.MATERIALIZE_TICKS) {
            for (int i = 0; i < Math.max(1, 3 / thinning); i++) {
                double dx = random.nextGaussian();
                double dy = random.nextGaussian();
                double dz = random.nextGaussian();
                double length = Math.max(0.001, Math.sqrt(dx * dx + dy * dy + dz * dz));
                double radius = 1.6;
                dx = dx / length * radius;
                dy = dy / length * radius;
                dz = dz / length * radius;
                level.addParticle(ParticleTypes.REVERSE_PORTAL, x + dx, y + 0.6 + dy, z + dz, -dx * 0.08, -dy * 0.08, -dz * 0.08);
            }
        }
        if (age % thinning == 0) {
            float angle = age * 0.55F;
            for (int arm = 0; arm < 2; arm++) {
                float a = angle + arm * Mth.PI;
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x + Mth.cos(a) * ORBIT_RADIUS, y + 0.2, z + Mth.sin(a) * ORBIT_RADIUS, 0.0, -0.03, 0.0);
            }
        }
        if (age % (3 * thinning) == 0) {
            level.addParticle(ParticleTypes.SCULK_SOUL, x + (random.nextDouble() - 0.5) * 0.6, y - 0.4, z + (random.nextDouble() - 0.5) * 0.6, 0.0, -0.05, 0.0);
        }
    }

    private static void idle(Level level, RandomSource random, double x, double y, double z, int age, int thinning) {
        if (age % (4 * thinning) == 0) {
            float angle = age * 0.09F;
            double height = y + 0.6 + Mth.sin(age * 0.05F) * 0.35;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x + Mth.cos(angle) * ORBIT_RADIUS, height, z + Mth.sin(angle) * ORBIT_RADIUS, 0.0, 0.004, 0.0);
        }
        if (age % (7 * thinning) == 0) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double radius = 0.4 + random.nextDouble() * 0.6;
            level.addParticle(ParticleTypes.GLOW, x + Math.cos(angle) * radius, y + random.nextDouble() * 1.4, z + Math.sin(angle) * radius, 0.0, 0.02, 0.0);
        }
        if (age % (16 * thinning) == 0) {
            level.addParticle(ParticleTypes.SCULK_SOUL, x + (random.nextDouble() - 0.5) * 0.5, y - 0.1, z + (random.nextDouble() - 0.5) * 0.5, 0.0, 0.035, 0.0);
        }
        if (age % PULSE_PERIOD == 0) {
            ring(level, x, y + 0.2, z, 12 / thinning, 0.07);
        }
    }

    private static void dissolve(Level level, RandomSource random, double x, double y, double z, int thinning) {
        for (int i = 0; i < Math.max(1, 3 / thinning); i++) {
            double dx = (random.nextDouble() - 0.5) * 0.9;
            double dz = (random.nextDouble() - 0.5) * 0.9;
            level.addParticle(random.nextBoolean() ? ParticleTypes.SCULK_SOUL : ParticleTypes.GLOW,
                    x + dx, y + random.nextDouble() * 1.3, z + dz, dx * 0.05, 0.06 + random.nextDouble() * 0.05, dz * 0.05);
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
