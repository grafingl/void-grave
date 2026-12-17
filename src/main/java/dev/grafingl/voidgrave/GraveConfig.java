package dev.grafingl.voidgrave;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings stored in config/voidgrave-common.toml. */
public final class GraveConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.IntValue VOID_RISE_BLOCKS = BUILDER
            .comment("How many blocks above the place of death the grave settles after a death in the void.")
            .translation("voidgrave.configuration.voidRiseBlocks")
            .defineInRange("voidRiseBlocks", 20, 0, 128);

    private static final ModConfigSpec.BooleanValue LIFT_TO_LAST_GROUND = BUILDER
            .comment("If the grave would still end up below the ground the player last stood on,",
                    "lift it to that height so it can be reached without digging down to the bottom of the world.")
            .translation("voidgrave.configuration.liftToLastGround")
            .define("liftToLastGround", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private GraveConfig() {}

    public static int voidRiseBlocks() {
        return VOID_RISE_BLOCKS.get();
    }

    public static boolean liftToLastGround() {
        return LIFT_TO_LAST_GROUND.get();
    }
}
