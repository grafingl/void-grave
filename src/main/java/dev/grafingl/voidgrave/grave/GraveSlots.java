package dev.grafingl.voidgrave.grave;

/**
 * Slot numbering shared by the grave, its menu and the restore planner.
 * Indexes 0..40 are the player inventory's own numbering, so a stack's index is the slot it came from.
 */
public final class GraveSlots {
    public static final int HOTBAR_SLOTS = 9;
    public static final int STORAGE_SLOTS = 36;
    public static final int ARMOR_START = 36;
    public static final int ARMOR_SLOTS = 4;
    public static final int OFFHAND = 40;
    public static final int PLAYER_SLOTS = 41;

    /** Stacks that did not come from a known slot (items other mods dropped on death) are shown here. */
    public static final int EXTRA_START = PLAYER_SLOTS;
    public static final int EXTRA_VISIBLE = 9;
    public static final int CONTAINER_SIZE = EXTRA_START + EXTRA_VISIBLE;

    /** Armor first, then the off hand, the hotbar and the rest: what matters most wins when space is short. */
    public static final int[] RESTORE_ORDER = buildRestoreOrder();

    /** Stacks that have to move aside go to the main inventory before they clutter the hotbar. */
    public static final int[] STORAGE_ORDER = buildStorageOrder();

    private GraveSlots() {}

    public static String typeName(int slot) {
        if (slot < HOTBAR_SLOTS) {
            return "hotbar";
        } else if (slot < STORAGE_SLOTS) {
            return "main";
        } else if (slot < OFFHAND) {
            return "armor";
        } else if (slot == OFFHAND) {
            return "offhand";
        }
        return "extra";
    }

    private static int[] buildRestoreOrder() {
        int[] order = new int[PLAYER_SLOTS];
        int next = 0;
        for (int slot = OFFHAND - 1; slot >= ARMOR_START; slot--) {
            order[next++] = slot;
        }
        order[next++] = OFFHAND;
        for (int slot = 0; slot < STORAGE_SLOTS; slot++) {
            order[next++] = slot;
        }
        return order;
    }

    private static int[] buildStorageOrder() {
        int[] order = new int[STORAGE_SLOTS];
        int next = 0;
        for (int slot = HOTBAR_SLOTS; slot < STORAGE_SLOTS; slot++) {
            order[next++] = slot;
        }
        for (int slot = 0; slot < HOTBAR_SLOTS; slot++) {
            order[next++] = slot;
        }
        return order;
    }
}
