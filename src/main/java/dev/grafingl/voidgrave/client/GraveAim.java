package dev.grafingl.voidgrave.client;

import dev.grafingl.voidgrave.grave.GraveEntity;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Tells whether the player is looking straight at a chest or its balloon. */
public final class GraveAim {
    private static final double RANGE = 24.0;

    private GraveAim() {}

    /**
     * True when the line of sight meets the chest or the balloon where they are right now, within
     * range, with no block in between. The empty space between the two does not count.
     */
    public static boolean isAimedAt(GraveEntity grave) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity camera = minecraft.getCameraEntity();
        if (camera == null || minecraft.options.hideGui || !grave.isPickable() || grave.getBoundingBox().minmax(grave.balloonPart().getBoundingBox()).distanceToSqr(camera.getEyePosition()) > (RANGE + 4.0) * (RANGE + 4.0)) {
            return false;
        }
        Vec3 eye = camera.getEyePosition(1.0F);
        Vec3 end = eye.add(camera.getViewVector(1.0F).scale(RANGE));
        Vec3 onChest = hit(grave.getBoundingBox(), eye, end);
        Vec3 onBalloon = hit(grave.balloonPart().getBoundingBox(), eye, end);
        Vec3 nearest = onChest == null ? onBalloon
                : onBalloon == null || eye.distanceToSqr(onChest) <= eye.distanceToSqr(onBalloon) ? onChest : onBalloon;
        if (nearest == null) {
            return false;
        }
        HitResult wall = camera.level().clip(new ClipContext(eye, nearest, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, camera));
        return wall.getType() == HitResult.Type.MISS;
    }

    private static Vec3 hit(AABB box, Vec3 eye, Vec3 end) {
        if (box.contains(eye)) {
            return eye;
        }
        Optional<Vec3> point = box.clip(eye, end);
        return point.orElse(null);
    }
}
