package dev.grafingl.voidgrave.placement;

import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.grave.GraveEntity;
import java.util.OptionalDouble;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

/** Chooses where a grave is put. */
public final class GravePlacement {
    private static final int SEARCH_UP = 16;
    private static final int SEARCH_AROUND = 4;

    private GravePlacement() {}

    /**
     * Position for a grave after a death in the void: above the place of death, inside the world
     * and not inside blocks. X and Z of the death are kept whenever possible.
     */
    public static Vec3 forVoidDeath(ServerLevel level, Vec3 death, OptionalDouble lastGroundY) {
        WorldBorder border = level.getWorldBorder();
        double x = Mth.clamp(death.x, border.getMinX() + 1.0, border.getMaxX() - 1.0);
        double z = Mth.clamp(death.z, border.getMinZ() + 1.0, border.getMaxZ() - 1.0);
        double y = VoidRise.settleY(death.y, GraveConfig.voidRiseBlocks(), level.getMinBuildHeight(), level.getMaxBuildHeight(),
                lastGroundY, GraveConfig.liftToLastGround(), GraveEntity.HEIGHT);
        return findFree(level, new Vec3(x, y, z));
    }

    private static Vec3 findFree(ServerLevel level, Vec3 start) {
        if (isFree(level, start)) {
            return start;
        }
        for (int up = 1; up <= SEARCH_UP; up++) {
            Vec3 candidate = start.add(0.0, up, 0.0);
            if (isFree(level, candidate)) {
                return candidate;
            }
        }
        Vec3 best = start;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -SEARCH_AROUND; dx <= SEARCH_AROUND; dx++) {
            for (int dz = -SEARCH_AROUND; dz <= SEARCH_AROUND; dz++) {
                for (int dy = -2; dy <= SEARCH_UP; dy++) {
                    double distance = dx * dx + dy * dy + dz * dz;
                    if (distance >= bestDistance) {
                        continue;
                    }
                    Vec3 candidate = start.add(dx, dy, dz);
                    if (isFree(level, candidate)) {
                        best = candidate;
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
    }

    private static boolean isFree(ServerLevel level, Vec3 position) {
        if (position.y < level.getMinBuildHeight() + 1.0 || position.y + GraveEntity.HEIGHT > level.getMaxBuildHeight()) {
            return false;
        }
        return level.getWorldBorder().isWithinBounds(position.x, position.z) && level.noCollision(GraveEntity.boundsAt(position));
    }
}
