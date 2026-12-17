package dev.grafingl.voidgrave.grave;

/**
 * Where the parts of a balloon chest are at one moment, worked out from where the chest hangs and
 * where its balloon is. All places are offsets from the entity's position in blocks, in world axes.
 *
 * <p>The rope's two ends come out of this, which is why the rope always meets the ring on the lid
 * and the knot under the balloon exactly, however the chest leans or the lid stands.
 *
 * <p>The rotations are meant to be applied in this order: around X, then around Z, then (for the
 * chest) the turn around Y.
 */
public final class ChestPose {
    public static final float RING_HEIGHT = (float) TetherPhysics.RING_HEIGHT;
    /** From the middle of the balloon down to the tip of its knot. */
    public static final float KNOT_DROP = (float) (TetherPhysics.TETHER_LENGTH - RopeSimulation.TAUT_SPAN);

    private static final float PIXEL = 1.0F / 16.0F;
    /** The lid's hinge and the ring on top of the lid, in model pixels measured from the closed ring. */
    private static final float HINGE_Y = 5.0F;
    private static final float HINGE_Z = 5.0F;
    private static final float RING_FROM_HINGE_Y = -5.0F;
    private static final float RING_FROM_HINGE_Z = -5.0F;
    /** The chest is heavy: it leans only part of the way towards where the rope pulls. */
    private static final float CHEST_LEAN = 0.6F;

    /** The point the chest swings around: the ring on the closed lid. */
    public float pivotY;
    public float chestRotX;
    public float chestRotZ;
    public float chestYaw;
    public float lidAngle;
    public float ringX;
    public float ringY;
    public float ringZ;
    public float balloonX;
    public float balloonY;
    public float balloonZ;
    public float balloonRotX;
    public float balloonRotZ;
    public float balloonScale;
    public float knotX;
    public float knotY;
    public float knotZ;

    /**
     * @param lift how far above its resting place the chest is drawn (hover, rise)
     * @param yawDegrees the chest's turn around the vertical
     * @param lidAngle how far the lid is open, in radians
     * @param inflation 0 for a limp balloon, 1 for a full one
     * @param balloonX the middle of the balloon, measured from the chest's underside
     */
    public void set(float lift, float yawDegrees, float lidAngle, float inflation, float balloonX, float balloonY, float balloonZ) {
        this.pivotY = lift + RING_HEIGHT;
        this.chestYaw = yawDegrees * ((float) Math.PI / 180.0F);
        this.lidAngle = lidAngle;
        this.balloonX = balloonX;
        this.balloonY = lift + balloonY;
        this.balloonZ = balloonZ;
        this.balloonScale = 0.25F + 0.75F * inflation;

        // The chest hangs along the line to the balloon.
        float dx = this.balloonX;
        float dy = this.balloonY - this.pivotY;
        float dz = this.balloonZ;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float leanX = 0.0F;
        float leanZ = 0.0F;
        if (length > 1.0E-4F) {
            leanX = dx / length * CHEST_LEAN;
            leanZ = dz / length * CHEST_LEAN;
        }
        float leanLength = (float) Math.sqrt(leanX * leanX + 1.0F + leanZ * leanZ);
        this.chestRotZ = (float) -Math.asin(leanX / leanLength);
        this.chestRotX = (float) Math.atan2(leanZ / leanLength, 1.0F / leanLength);

        // Follow the ring from the lid through the model's rotations into the world.
        float lidRot = -lidAngle;
        float modelY = HINGE_Y + RING_FROM_HINGE_Y * cos(lidRot) - RING_FROM_HINGE_Z * sin(lidRot);
        float modelZ = HINGE_Z + RING_FROM_HINGE_Y * sin(lidRot) + RING_FROM_HINGE_Z * cos(lidRot);
        float y = -modelY * PIXEL;
        float z = modelZ * PIXEL;
        float x = z * sin(this.chestYaw);
        z = z * cos(this.chestYaw);
        float tiltedX = x * cos(this.chestRotZ) - y * sin(this.chestRotZ);
        float tiltedY = x * sin(this.chestRotZ) + y * cos(this.chestRotZ);
        this.ringX = tiltedX;
        this.ringY = this.pivotY + tiltedY * cos(this.chestRotX) - z * sin(this.chestRotX);
        this.ringZ = tiltedY * sin(this.chestRotX) + z * cos(this.chestRotX);

        // The balloon points away from the ring, with its knot towards it.
        float ux = this.balloonX - this.ringX;
        float uy = this.balloonY - this.ringY;
        float uz = this.balloonZ - this.ringZ;
        float reach = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (reach > 1.0E-4F) {
            ux /= reach;
            uy /= reach;
            uz /= reach;
        } else {
            ux = 0.0F;
            uy = 1.0F;
            uz = 0.0F;
        }
        this.balloonRotZ = (float) -Math.asin(Math.max(-1.0F, Math.min(1.0F, ux)));
        this.balloonRotX = (float) Math.atan2(uz, uy);
        float drop = KNOT_DROP * this.balloonScale;
        this.knotX = this.balloonX - ux * drop;
        this.knotY = this.balloonY - uy * drop;
        this.knotZ = this.balloonZ - uz * drop;
    }

    private static float sin(float angle) {
        return (float) Math.sin(angle);
    }

    private static float cos(float angle) {
        return (float) Math.cos(angle);
    }
}
