package dev.grafingl.voidgrave.placement;

import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.grave.GraveEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

/** Chooses where a chest is put. */
public final class GravePlacement {
    private static final int SEARCH_UP = 24;

    private GravePlacement() {}

    /**
     * Resting place for a chest after a death in the void: straight above the place of death, deep
     * down, never moved to land. X and Z of the death are kept; the only corrections are the ones
     * without which the chest could not exist or be reached at all.
     */
    public static Vec3 forVoidDeath(ServerLevel level, Vec3 death) {
        WorldBorder border = level.getWorldBorder();
        double x = Mth.clamp(death.x, border.getMinX() + 1.0, border.getMaxX() - 1.0);
        double z = Mth.clamp(death.z, border.getMinZ() + 1.0, border.getMaxZ() - 1.0);
        double y = VoidRise.settleY(death.y, GraveConfig.voidRiseBlocks(), level.getMinBuildHeight(), level.getMaxBuildHeight(), GraveEntity.CLEARANCE);
        Vec3 place = new Vec3(x, y, z);
        // Where the world has a floor instead of a void, go straight up until there is room.
        for (int up = 0; up <= SEARCH_UP; up++) {
            Vec3 candidate = place.add(0.0, up, 0.0);
            if (candidate.y + GraveEntity.CLEARANCE > level.getMaxBuildHeight()) {
                break;
            }
            if (level.noCollision(GraveEntity.boundsAt(candidate))) {
                return candidate;
            }
        }
        return place;
    }
}
