package dev.grafingl.voidgrave.death;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Remembers the height of the last solid ground each player stood on.
 * A grave over the void uses it so that it settles level with the place the player fell from.
 */
public final class GroundTracker {
    private record Ground(ResourceKey<Level> dimension, double y) {}

    private static final Map<UUID, Ground> LAST_GROUND = new HashMap<>();

    private GroundTracker() {}

    public static OptionalDouble lastGroundY(ServerPlayer player) {
        Ground ground = LAST_GROUND.get(player.getUUID());
        if (ground == null || ground.dimension() != player.level().dimension()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(ground.y());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.onGround() || !player.isAlive() || player.isSpectator()) {
            return;
        }
        Level level = player.level();
        double y = player.getY();
        if (y < level.getMinBuildHeight()) {
            return;
        }
        Ground known = LAST_GROUND.get(player.getUUID());
        if (known == null || known.y() != y || known.dimension() != level.dimension()) {
            LAST_GROUND.put(player.getUUID(), new Ground(level.dimension(), y));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_GROUND.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LAST_GROUND.clear();
    }
}
