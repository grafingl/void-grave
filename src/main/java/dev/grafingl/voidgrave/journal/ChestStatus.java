package dev.grafingl.voidgrave.journal;

/** What has become of the chest that a death left behind, as the death log shows it. */
public enum ChestStatus {
    /** Nothing has been taken out yet. */
    WAITING("waiting", 0xFFD83A),
    /** Some items were taken, some are still inside. */
    PARTIAL("partial", 0xF28C28),
    /** Everything was taken; the chest is gone. */
    RETURNED("returned", 0x4CB944),
    /** This death left no chest behind. */
    NONE("none", 0x8C8C8C),
    /** There was a chest, but it no longer exists or cannot be reached. */
    MISSING("missing", 0x8C8C8C),
    /** Loot is saved, but there is not yet a safe location to create the chest. */
    PENDING("pending", 0xE2B04A);

    private static final ChestStatus[] VALUES = values();

    private final String key;
    private final int color;

    ChestStatus(String key, int color) {
        this.key = key;
        this.color = color;
    }

    public String translationKey() {
        return "voidgrave.journal.status." + this.key;
    }

    /** Colour of the small marker shown next to the status. */
    public int color() {
        return this.color;
    }

    /** Whether items are still waiting in the chest. */
    public boolean holdsItems() {
        return this == WAITING || this == PARTIAL;
    }

    public static ChestStatus byName(String name, ChestStatus fallback) {
        for (ChestStatus status : VALUES) {
            if (status.name().equals(name)) {
                return status;
            }
        }
        return fallback;
    }

    public static ChestStatus byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : MISSING;
    }
}
