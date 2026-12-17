package dev.grafingl.voidgrave.death;

import com.mojang.logging.LogUtils;
import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveInventory;
import dev.grafingl.voidgrave.grave.GraveSlots;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.placement.GravePlacement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

/**
 * Turns the items a player drops when dying in the void into a grave, and has every death of a
 * player written into the death log.
 *
 * <p>The inventory layout is noted when the player dies; the stacks themselves are taken from the
 * game's own list of drops a moment later. That way the grave holds exactly what would otherwise
 * have fallen into the void: keepInventory, Curse of Vanishing and items other mods keep are respected.
 */
public final class DeathHandler {
    private static final Logger LOGGER = LogUtils.getLogger();

    private record Snapshot(List<ItemStack> liveStacks, List<ItemStack> copies, int selectedSlot, Vec3 position) {}

    private static final Map<UUID, Snapshot> PENDING = new HashMap<>();

    private DeathHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PENDING.remove(player.getUUID());
        if (player.isSpectator()) {
            return;
        }
        DeathLog.recordDeath(player, event.getSource());
        if (!isVoidDeath(player, event.getSource())) {
            return;
        }
        Inventory inventory = player.getInventory();
        List<ItemStack> liveStacks = new ArrayList<>(GraveSlots.PLAYER_SLOTS);
        List<ItemStack> copies = new ArrayList<>(GraveSlots.PLAYER_SLOTS);
        for (int slot = 0; slot < GraveSlots.PLAYER_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            liveStacks.add(stack);
            copies.add(stack.copy());
        }
        PENDING.put(player.getUUID(), new Snapshot(liveStacks, copies, inventory.selected, player.position()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        DeathLog.removeFromDrops(event.getDrops());
        Snapshot snapshot = PENDING.remove(player.getUUID());
        if (snapshot == null) {
            return;
        }
        List<ItemEntity> dropped = new ArrayList<>();
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemEntity drop : event.getDrops()) {
            if (!drop.getItem().isEmpty()) {
                dropped.add(drop);
                stacks.add(drop.getItem());
            }
        }
        if (dropped.isEmpty()) {
            return;
        }

        ServerLevel level = player.serverLevel();
        Vec3 lowest = GravePlacement.lowestPlace(level, snapshot.position());
        Vec3 where = GravePlacement.restingPlace(level, lowest);
        GraveEntity grave = new GraveEntity(ModContent.GRAVE.get(), level);
        grave.setPos(where);
        // The balloon brings the chest up out of the void, all the way to the height that was chosen.
        grave.setUp(player, snapshot.position(), snapshot.selectedSlot(), (float) (where.y - lowest.y) + GraveConfig.voidRiseBlocks());

        GraveInventory contents = grave.contents();
        int[] slots = DropMatcher.match(snapshot.liveStacks(), snapshot.copies(), stacks, ItemStack::matches);
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i).copy();
            if (slots[i] == DropMatcher.NO_SLOT) {
                contents.addExtra(stack);
            } else {
                contents.setOriginal(slots[i], stack);
            }
        }

        if (!level.addFreshEntity(grave)) {
            LOGGER.warn("Could not place a grave for {} at {}; the items are dropped as usual", player.getScoreboardName(), where);
            return;
        }
        event.getDrops().removeAll(dropped);
        DeathLog.chestCreated(player, grave);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    private static boolean isVoidDeath(ServerPlayer player, DamageSource source) {
        return source.is(DamageTypes.FELL_OUT_OF_WORLD) || player.getY() < player.level().getMinBuildHeight();
    }
}
