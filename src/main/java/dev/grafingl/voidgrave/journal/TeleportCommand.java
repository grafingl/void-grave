package dev.grafingl.voidgrave.journal;

/**
 * The command the death log offers for a place. It is only ever put into the chat box for the
 * player to send; whether it works is up to the game's own permission rules.
 */
public final class TeleportCommand {
    private TeleportCommand() {}

    /** A command that works from any dimension: it names the dimension of the place. */
    public static String anywhere(String dimensionId, int x, int y, int z) {
        return "/execute in " + dimensionId + " run tp @s " + x + " " + y + " " + z;
    }

    /** The short form, right only for a player who already is in the dimension of the place. */
    public static String here(int x, int y, int z) {
        return "/tp @s " + x + " " + y + " " + z;
    }

    /** The short form if the player is in the dimension of the place, the full one otherwise. */
    public static String from(String playerDimensionId, String dimensionId, int x, int y, int z) {
        return playerDimensionId.equals(dimensionId) ? here(x, y, z) : anywhere(dimensionId, x, y, z);
    }
}
