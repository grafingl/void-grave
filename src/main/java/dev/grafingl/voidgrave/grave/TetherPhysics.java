package dev.grafingl.voidgrave.grave;

/**
 * The physics of a heavy chest hanging from a light balloon by a rope of fixed length.
 *
 * <p>Positions are offsets from the chest's home, in blocks; one step is one game tick. The chest is
 * held near home by a damped spring, so after any knock it swings back and settles. The balloon
 * only knows that it wants to go up and that the rope will not let it get further from the chest's
 * ring than the rope is long. Because the two only meet through the rope, a knock on one reaches
 * the other a moment later, and when the chest jumps up the rope goes slack until it falls back.
 *
 * <p>The class knows nothing about the game world. Whoever drives it moves the chest and the
 * balloon through the world and reports back what happened, which is how walls are handled.
 */
public final class TetherPhysics {
    /** From the chest's underside to the ring on its lid. */
    public static final double RING_HEIGHT = 0.75;
    /** From the ring to the middle of the balloon when the rope is taut. */
    public static final double TETHER_LENGTH = 1.4375;
    /** The balloon's middle never gets closer to the ring than this: it rests on the lid. */
    public static final double MIN_GAP = 0.8;
    /** Height of the balloon's middle above the chest's underside at rest. */
    public static final double REST_HEIGHT = RING_HEIGHT + TETHER_LENGTH;
    public static final double MAX_SPEED = 2.5;

    private static final double SPRING = 0.02;
    private static final double FAR_SPRING = 0.06;
    private static final double FAR_DISTANCE = 24.0;
    private static final double CHEST_DRAG = 0.91;
    private static final double BALLOON_DRAG = 0.86;
    private static final double BALLOON_LIFT = 0.03;
    /** Share of a tug on the rope that the chest feels: the balloon is four times lighter. */
    private static final double CHEST_SHARE = 0.2;
    /** Downward pull on the chest that exactly balances the balloon's lift when the rope is taut. */
    private static final double CHEST_WEIGHT = CHEST_SHARE * BALLOON_LIFT * BALLOON_DRAG / (CHEST_DRAG * (1.0 - CHEST_SHARE));
    private static final double BOUNCE = 0.35;
    private static final double REST_SPEED = 0.002;
    private static final double REST_DISTANCE = 0.004;

    private double chestX;
    private double chestY;
    private double chestZ;
    private double chestVx;
    private double chestVy;
    private double chestVz;
    private double balloonX;
    private double balloonY = REST_HEIGHT;
    private double balloonZ;
    private double balloonVx;
    private double balloonVy;
    private double balloonVz;
    private boolean resting = true;

    /** True while nothing moves; no stepping is needed then. */
    public boolean isResting() {
        return this.resting;
    }

    /** A knock on the chest, as a change of its speed in blocks per tick. */
    public void pushChest(double x, double y, double z) {
        this.chestVx += x;
        this.chestVy += y;
        this.chestVz += z;
        this.resting = false;
    }

    /** A knock on the balloon. */
    public void pushBalloon(double x, double y, double z) {
        this.balloonVx += x;
        this.balloonVy += y;
        this.balloonVz += z;
        this.resting = false;
    }

    /** Puts the chest at an offset from home, for example after loading a chest that was mid-swing. */
    public void placeChest(double x, double y, double z) {
        this.balloonX += x - this.chestX;
        this.balloonY += y - this.chestY;
        this.balloonZ += z - this.chestZ;
        this.chestX = x;
        this.chestY = y;
        this.chestZ = z;
        this.resting = x == 0.0 && y == 0.0 && z == 0.0 && this.resting;
    }

    /**
     * First half of a tick: applies the forces and the pull of the rope to both speeds.
     * Afterwards {@link #chestVx()} and friends say how far each body wants to move this tick.
     */
    public void accelerate() {
        double distance = Math.sqrt(this.chestX * this.chestX + this.chestY * this.chestY + this.chestZ * this.chestZ);
        double spring = distance > FAR_DISTANCE ? FAR_SPRING : SPRING;
        this.chestVx = (this.chestVx - spring * this.chestX) * CHEST_DRAG;
        this.chestVy = (this.chestVy - spring * this.chestY - CHEST_WEIGHT) * CHEST_DRAG;
        this.chestVz = (this.chestVz - spring * this.chestZ) * CHEST_DRAG;
        this.balloonVx *= BALLOON_DRAG;
        this.balloonVy = (this.balloonVy + BALLOON_LIFT) * BALLOON_DRAG;
        this.balloonVz *= BALLOON_DRAG;

        double dx = this.balloonX - this.chestX;
        double dy = this.balloonY - this.chestY - RING_HEIGHT;
        double dz = this.balloonZ - this.chestZ;
        double gap = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (gap > 1.0E-6) {
            double nx = dx / gap;
            double ny = dy / gap;
            double nz = dz / gap;
            double apart = (this.balloonVx - this.chestVx) * nx + (this.balloonVy - this.chestVy) * ny + (this.balloonVz - this.chestVz) * nz;
            boolean ropeTaut = gap >= TETHER_LENGTH - 1.0E-4 && apart > 0.0;
            boolean touching = gap <= MIN_GAP + 1.0E-4 && apart < 0.0;
            if (ropeTaut || touching) {
                // The rope (or the lid) cancels the speed at which the two move apart (or together).
                this.balloonVx -= nx * apart * (1.0 - CHEST_SHARE);
                this.balloonVy -= ny * apart * (1.0 - CHEST_SHARE);
                this.balloonVz -= nz * apart * (1.0 - CHEST_SHARE);
                this.chestVx += nx * apart * CHEST_SHARE;
                this.chestVy += ny * apart * CHEST_SHARE;
                this.chestVz += nz * apart * CHEST_SHARE;
            }
        }
        double chestSpeed = Math.sqrt(this.chestVx * this.chestVx + this.chestVy * this.chestVy + this.chestVz * this.chestVz);
        if (chestSpeed > MAX_SPEED) {
            double scale = MAX_SPEED / chestSpeed;
            this.chestVx *= scale;
            this.chestVy *= scale;
            this.chestVz *= scale;
        }
        double balloonSpeed = Math.sqrt(this.balloonVx * this.balloonVx + this.balloonVy * this.balloonVy + this.balloonVz * this.balloonVz);
        if (balloonSpeed > MAX_SPEED) {
            double scale = MAX_SPEED / balloonSpeed;
            this.balloonVx *= scale;
            this.balloonVy *= scale;
            this.balloonVz *= scale;
        }
    }

    /**
     * Reports how far the chest really moved this tick and on which axes something stopped it.
     * A blocked axis bounces back with part of its speed.
     */
    public void chestMoved(double x, double y, double z, boolean blockedX, boolean blockedY, boolean blockedZ) {
        this.chestX += x;
        this.chestY += y;
        this.chestZ += z;
        if (blockedX) {
            this.chestVx = -this.chestVx * BOUNCE;
        }
        if (blockedY) {
            this.chestVy = -this.chestVy * BOUNCE;
        }
        if (blockedZ) {
            this.chestVz = -this.chestVz * BOUNCE;
        }
    }

    @FunctionalInterface
    public interface Sweep {
        /** Can the balloon travel this entire displacement from its current position? */
        boolean clear(double x, double y, double z);
    }

    /** Solve the rope first, then collision-test the actual displacement including its correction. */
    public void advanceBalloon(Sweep sweep) {
        double oldX = this.balloonX, oldY = this.balloonY, oldZ = this.balloonZ;
        this.balloonX += this.balloonVx;
        this.balloonY += this.balloonVy;
        this.balloonZ += this.balloonVz;
        double dx = this.balloonX - this.chestX;
        double dy = this.balloonY - this.chestY - RING_HEIGHT;
        double dz = this.balloonZ - this.chestZ;
        double gap = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (gap < 1.0E-6) {
            this.balloonY = this.chestY + RING_HEIGHT + MIN_GAP;
        } else if (gap > TETHER_LENGTH || gap < MIN_GAP) {
            double wanted = gap > TETHER_LENGTH ? TETHER_LENGTH : MIN_GAP;
            double scale = wanted / gap;
            this.balloonX = this.chestX + dx * scale;
            this.balloonY = this.chestY + RING_HEIGHT + dy * scale;
            this.balloonZ = this.chestZ + dz * scale;
        }

        if (!sweep.clear(this.balloonX - oldX, this.balloonY - oldY, this.balloonZ - oldZ)) {
            this.balloonX = oldX;
            this.balloonY = oldY;
            this.balloonZ = oldZ;
            this.balloonVx *= -BOUNCE;
            this.balloonVy *= -BOUNCE;
            this.balloonVz *= -BOUNCE;
            return; // A solid wall wins over a taut rope this tick.
        }

        boolean still = Math.abs(this.chestVx) < REST_SPEED && Math.abs(this.chestVy) < REST_SPEED && Math.abs(this.chestVz) < REST_SPEED
                && Math.abs(this.balloonVx) < REST_SPEED && Math.abs(this.balloonVy) < REST_SPEED && Math.abs(this.balloonVz) < REST_SPEED;
        boolean home = Math.abs(this.chestX) < REST_DISTANCE && Math.abs(this.chestY) < REST_DISTANCE && Math.abs(this.chestZ) < REST_DISTANCE
                && Math.abs(this.balloonX) < REST_DISTANCE && Math.abs(this.balloonY - REST_HEIGHT) < REST_DISTANCE && Math.abs(this.balloonZ) < REST_DISTANCE;
        if (still && home && sweep.clear(-oldX, REST_HEIGHT - oldY, -oldZ)) {
            this.comeToRest();
        }
    }

    /** One whole tick with nothing in the way. */
    public void stepFreely() {
        this.accelerate();
        this.chestMoved(this.chestVx, this.chestVy, this.chestVz, false, false, false);
        this.advanceBalloon((x, y, z) -> true);
    }

    /** Stops everything exactly at home. */
    public void comeToRest() {
        this.chestX = 0.0;
        this.chestY = 0.0;
        this.chestZ = 0.0;
        this.chestVx = 0.0;
        this.chestVy = 0.0;
        this.chestVz = 0.0;
        this.balloonX = 0.0;
        this.balloonY = REST_HEIGHT;
        this.balloonZ = 0.0;
        this.balloonVx = 0.0;
        this.balloonVy = 0.0;
        this.balloonVz = 0.0;
        this.resting = true;
    }

    public double chestX() {
        return this.chestX;
    }

    public double chestY() {
        return this.chestY;
    }

    public double chestZ() {
        return this.chestZ;
    }

    public double chestVx() {
        return this.chestVx;
    }

    public double chestVy() {
        return this.chestVy;
    }

    public double chestVz() {
        return this.chestVz;
    }

    public double balloonVx() {
        return this.balloonVx;
    }

    public double balloonVy() {
        return this.balloonVy;
    }

    public double balloonVz() {
        return this.balloonVz;
    }

    /** The balloon's middle, measured from the chest's underside. */
    public double balloonOffsetX() {
        return this.balloonX - this.chestX;
    }

    public double balloonOffsetY() {
        return this.balloonY - this.chestY;
    }

    public double balloonOffsetZ() {
        return this.balloonZ - this.chestZ;
    }
}
