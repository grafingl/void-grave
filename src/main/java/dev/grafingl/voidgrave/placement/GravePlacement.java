package dev.grafingl.voidgrave.placement;

import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.grave.GraveEntity;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Chooses where a chest is put. */
public final class GravePlacement {
    private static final int SEARCH_UP = 24;
    private static final int RANDOM_TRIES = 8;
    /** How far around the place of death land is looked for when there is none straight above. */
    private static final int NEARBY_REACH = 24;
    private static final int NEARBY_STEP = 8;
    private static final int NOTHING = Integer.MAX_VALUE;

    private GravePlacement() {}

    /**
     * Resting place for a chest after a death in the void: straight above the lowest spot, below
     * the land, never moved up to it. It is chosen once; the chest keeps it as its home for good.
     */
    public static Vec3 restingPlace(ServerLevel level, Vec3 lowest) {
        return GraveConfig.randomHeight() ? randomAbove(level, lowest, GraveConfig.openSkyRange(), level.getRandom()) : lowest;
    }

    /**
     * The lowest spot a chest can hang at after a death in the void: in the column of the death,
     * on the bottom layer of the world, or just above a floor if the world has one. Down here
     * the void does no harm yet.
     */
    public static Optional<Vec3> lowestPlace(ServerLevel level, Vec3 death) {
        Vec3 place = column(level, death);
        for (int up = 0; up <= SEARCH_UP; up++) {
            Vec3 candidate = place.add(0.0, up, 0.0);
            if (candidate.y + GraveEntity.CLEARANCE > level.getMaxBuildHeight()) {
                break;
            }
            AABB room = GraveEntity.boundsAt(candidate);
            if (level.noCollision(room)) {
                return Optional.of(candidate);
            }
            // Climb out of a floor, not through an overhead shelf to its surface. If just the upper
            // body is blocked, try hanging lower within the same safe, bounded range instead.
            AABB feet = new AABB(room.minX, room.minY, room.minZ, room.maxX, candidate.y + 0.01, room.maxZ);
            if (level.noCollision(feet)) {
                for (int down = 1; down <= SEARCH_UP; down++) {
                    Vec3 lower = place.add(0, -down, 0);
                    if (lower.y < level.getMinBuildHeight() + 1.0) break;
                    if (level.noCollision(GraveEntity.boundsAt(lower))) return Optional.of(lower);
                }
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    public static Vec3 column(ServerLevel level, Vec3 death) {
        WorldBorder border = level.getWorldBorder();
        double x = Mth.clamp(death.x, border.getMinX() + 1.0, border.getMaxX() - 1.0);
        double z = Mth.clamp(death.z, border.getMinZ() + 1.0, border.getMaxZ() - 1.0);
        double y = VoidRise.settleY(death.y, GraveConfig.voidRiseBlocks(), level.getMinBuildHeight(), level.getMaxBuildHeight(), GraveEntity.CLEARANCE);
        return new Vec3(x, y, z);
    }

    /**
     * A random spot straight above the lowest one, still under the land: below whatever is above
     * this column, or, under an open sky, below the lowest land nearby.
     *
     * @param openSkyRange how high the chest may go when there is no land above or nearby at all
     */
    public static Vec3 randomAbove(ServerLevel level, Vec3 lowest, int openSkyRange, RandomSource random) {
        double ceiling = Math.min(ceilingAbove(level, lowest, openSkyRange), level.getMaxBuildHeight());
        for (int attempt = 0; attempt < RANDOM_TRIES; attempt++) {
            Vec3 candidate = new Vec3(lowest.x, VoidRise.randomY(lowest.y, ceiling, GraveEntity.CLEARANCE, random.nextDouble()), lowest.z);
            if (level.noCollision(GraveEntity.boundsAt(candidate))) {
                return candidate;
            }
        }
        return lowest;
    }

    private static double ceilingAbove(ServerLevel level, Vec3 lowest, int openSkyRange) {
        int from = Mth.floor(lowest.y) + 1;
        double half = GraveEntity.PLACEMENT_WIDTH / 2.0;
        int above = NOTHING;
        for (int x = Mth.floor(lowest.x - half); x <= Mth.floor(lowest.x + half); x++) {
            for (int z = Mth.floor(lowest.z - half); z <= Mth.floor(lowest.z + half); z++) {
                above = Math.min(above, firstObstacleAbove(level, x, from, z));
            }
        }
        if (above != NOTHING) {
            return above;
        }
        int nearby = NOTHING;
        int centreX = Mth.floor(lowest.x);
        int centreZ = Mth.floor(lowest.z);
        for (int dx = -NEARBY_REACH; dx <= NEARBY_REACH; dx += NEARBY_STEP) {
            for (int dz = -NEARBY_REACH; dz <= NEARBY_REACH; dz += NEARBY_STEP) {
                nearby = Math.min(nearby, firstObstacleAbove(level, centreX + dx, from, centreZ + dz));
            }
        }
        if (nearby != NOTHING) {
            return nearby;
        }
        return lowest.y + openSkyRange + GraveEntity.CLEARANCE + 1.0;
    }

    /** Y of the first block in this column, from the given height up, that something can bump into. */
    private static int firstObstacleAbove(ServerLevel level, int x, int fromY, int z) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) {
            return NOTHING;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Math.max(fromY, level.getMinBuildHeight()); y < level.getMaxBuildHeight(); y++) {
            if (chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir()) {
                y |= 15;
                continue;
            }
            pos.set(x, y, z);
            if (!chunk.getBlockState(pos).getCollisionShape(chunk, pos).isEmpty()) {
                return y;
            }
        }
        return NOTHING;
    }
}
