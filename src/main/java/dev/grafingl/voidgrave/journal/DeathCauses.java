package dev.grafingl.voidgrave.journal;

import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

/** Words for what killed a player, short enough for one line of the death log. */
public final class DeathCauses {
    /** Causes the mod has its own short wording for; these are the game's own names for them. */
    private static final Set<String> KNOWN = Set.of(
            "inFire", "lightningBolt", "onFire", "lava", "hotFloor", "inWall", "cramming", "drown", "starve", "cactus",
            "fall", "flyIntoWall", "outOfWorld", "generic", "magic", "wither", "dragonBreath", "dryout", "sweetBerryBush",
            "freeze", "stalagmite", "fallingBlock", "anvil", "fallingStalactite", "sting", "mob", "player", "arrow",
            "trident", "fireworks", "fireball", "witherSkull", "thrown", "indirectMagic", "thorns", "explosion",
            "explosion.player", "sonic_boom", "badRespawnPoint", "outsideBorder", "genericKill");

    private DeathCauses() {}

    /**
     * The cause of a death. For a cause from another mod, which has no short wording here, the
     * game's own death message is used instead.
     */
    public static Component describe(ServerPlayer player, DamageSource source) {
        String id = source.getMsgId();
        if (!KNOWN.contains(id)) {
            return source.getLocalizedDeathMessage(player);
        }
        Component cause = Component.translatable("voidgrave.cause." + id);
        Entity killer = source.getEntity();
        if (killer != null && killer != player) {
            return Component.translatable("voidgrave.cause.with_killer", cause, killer.getName().copy());
        }
        return cause;
    }
}
