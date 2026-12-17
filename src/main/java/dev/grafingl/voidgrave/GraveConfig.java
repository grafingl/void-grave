package dev.grafingl.voidgrave;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings stored in config/voidgrave-common.toml. */
public final class GraveConfig {
    private static final int TICKS_PER_MINUTE = 1200;

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.IntValue VOID_RISE_BLOCKS = BUILDER
            .comment("How many blocks above the place of death the chest settles after a death in the void.",
                    "A player who falls out of the world dies below it, so the chest usually ends up",
                    "on the lowest layer where blocks can be placed.")
            .translation("voidgrave.configuration.voidRiseBlocks")
            .defineInRange("voidRiseBlocks", 20, 0, 128);

    private static final ModConfigSpec.IntValue AGEING_MINUTES = BUILDER
            .comment("Minutes of game time until a chest that nobody emptied has turned as dark as it gets.",
                    "Only the look changes; the items are never harmed. 0 turns ageing off.")
            .translation("voidgrave.configuration.ageingMinutes")
            .defineInRange("ageingMinutes", 60, 0, 10080);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private GraveConfig() {}

    public static int voidRiseBlocks() {
        return VOID_RISE_BLOCKS.get();
    }

    public static int ageingTicks() {
        return AGEING_MINUTES.get() * TICKS_PER_MINUTE;
    }
}
