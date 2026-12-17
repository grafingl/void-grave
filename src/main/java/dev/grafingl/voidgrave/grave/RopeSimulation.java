package dev.grafingl.voidgrave.grave;

/**
 * The rope between the chest's ring and the balloon's knot: a chain of points with a fixed distance
 * between neighbours. Both ends are held where the chest and the balloon are; the points in between
 * carry their own momentum, so the rope bends, sags when its ends come together and snaps straight
 * when they move apart. Purely for looks, so it runs only where the chest is drawn.
 */
public final class RopeSimulation {
    public static final int SEGMENTS = 10;
    public static final int POINTS = SEGMENTS + 1;
    /** Distance between the ring and the knot when the balloon pulls the rope tight. */
    public static final float TAUT_SPAN = 0.6875F;
    /** The rope itself is a touch shorter, so that at rest it is pulled straight instead of wobbling. */
    public static final float LENGTH = TAUT_SPAN * 0.95F;

    private static final float SEGMENT_LENGTH = LENGTH / SEGMENTS;
    private static final float MIN_BEND_SPAN = SEGMENT_LENGTH * 1.5F;
    private static final float GRAVITY = 0.008F;
    private static final float DRAG = 0.9F;
    private static final int PASSES = 14;

    private final float[] x = new float[POINTS];
    private final float[] y = new float[POINTS];
    private final float[] z = new float[POINTS];
    private final float[] previousX = new float[POINTS];
    private final float[] previousY = new float[POINTS];
    private final float[] previousZ = new float[POINTS];
    private boolean started;

    /** Advances the rope by one tick with its ends at the given places. */
    public void step(float startX, float startY, float startZ, float endX, float endY, float endZ) {
        if (!this.started) {
            for (int i = 0; i < POINTS; i++) {
                float t = i / (float) SEGMENTS;
                this.x[i] = this.previousX[i] = startX + (endX - startX) * t;
                this.y[i] = this.previousY[i] = startY + (endY - startY) * t;
                this.z[i] = this.previousZ[i] = startZ + (endZ - startZ) * t;
            }
            this.started = true;
            return;
        }
        for (int i = 0; i < POINTS; i++) {
            float nextX = this.x[i] + (this.x[i] - this.previousX[i]) * DRAG;
            float nextY = this.y[i] + (this.y[i] - this.previousY[i]) * DRAG - GRAVITY;
            float nextZ = this.z[i] + (this.z[i] - this.previousZ[i]) * DRAG;
            this.previousX[i] = this.x[i];
            this.previousY[i] = this.y[i];
            this.previousZ[i] = this.z[i];
            this.x[i] = nextX;
            this.y[i] = nextY;
            this.z[i] = nextZ;
        }
        for (int pass = 0; pass < PASSES; pass++) {
            this.pin(0, startX, startY, startZ);
            this.pin(SEGMENTS, endX, endY, endZ);
            for (int i = 0; i < SEGMENTS; i++) {
                float dx = this.x[i + 1] - this.x[i];
                float dy = this.y[i + 1] - this.y[i];
                float dz = this.z[i + 1] - this.z[i];
                float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (length < 1.0E-6F) {
                    continue;
                }
                float correction = (length - SEGMENT_LENGTH) / length * 0.5F;
                this.x[i] += dx * correction;
                this.y[i] += dy * correction;
                this.z[i] += dz * correction;
                this.x[i + 1] -= dx * correction;
                this.y[i + 1] -= dy * correction;
                this.z[i + 1] -= dz * correction;
            }
            // A rope does not fold back on itself: keep every second point a little apart,
            // which also rounds off sharp corners.
            for (int i = 0; i < SEGMENTS - 1; i++) {
                float dx = this.x[i + 2] - this.x[i];
                float dy = this.y[i + 2] - this.y[i];
                float dz = this.z[i + 2] - this.z[i];
                float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (length >= MIN_BEND_SPAN) {
                    continue;
                }
                if (length < 1.0E-5F) {
                    this.x[i + 2] += MIN_BEND_SPAN * 0.1F;
                    continue;
                }
                float correction = (length - MIN_BEND_SPAN) / length * 0.5F;
                this.x[i] += dx * correction;
                this.y[i] += dy * correction;
                this.z[i] += dz * correction;
                this.x[i + 2] -= dx * correction;
                this.y[i + 2] -= dy * correction;
                this.z[i + 2] -= dz * correction;
            }
        }
        this.pin(0, startX, startY, startZ);
        this.pin(SEGMENTS, endX, endY, endZ);
    }

    private void pin(int point, float px, float py, float pz) {
        this.x[point] = px;
        this.y[point] = py;
        this.z[point] = pz;
    }

    /** True once {@link #step} has run at least once. */
    public boolean isStarted() {
        return this.started;
    }

    public float x(int point, float partialTick) {
        return this.previousX[point] + (this.x[point] - this.previousX[point]) * partialTick;
    }

    public float y(int point, float partialTick) {
        return this.previousY[point] + (this.y[point] - this.previousY[point]) * partialTick;
    }

    public float z(int point, float partialTick) {
        return this.previousZ[point] + (this.z[point] - this.previousZ[point]) * partialTick;
    }
}
