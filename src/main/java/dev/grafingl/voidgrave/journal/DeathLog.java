package dev.grafingl.voidgrave.journal;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.grave.GraveAnimation;
import dev.grafingl.voidgrave.grave.GraveEntity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Keeps every player's death log up to date and hands it out: a record for each death, the sheet
 * of paper and a chat message after respawning, and the pages the log window asks for.
 */
public final class DeathLog {
    private DeathLog() {}

    /** Writes a death down. Called for every death of a player, whatever the cause. */
    public static void recordDeath(ServerPlayer player, DamageSource source) {
        DeathLogData data = DeathLogData.of(player.server);
        data.add(player.getUUID(), new DeathRecord(
                data.nextNumber(player.getUUID()),
                System.currentTimeMillis(),
                DeathCauses.describe(player, source),
                player.level().dimension().location(),
                player.blockPosition()));
    }

    /** Notes that the player's death, just written down, left this chest behind. */
    public static void chestCreated(ServerPlayer player, GraveEntity chest) {
        DeathLogData.of(player.server).attachChest(player.getUUID(), new DeathRecord.Chest(
                chest.getUUID(),
                chest.level().dimension().location(),
                BlockPos.containing(chest.home()),
                chest.createdGameTime(),
                chest.ageingTicks()));
    }

    /** Called by a chest when items were taken from it, when it was emptied or when it was removed. */
    public static void chestChanged(MinecraftServer server, UUID owner, UUID chest, ChestStatus status) {
        DeathLogData.of(server).setChestStatus(owner, chest, status);
    }

    /** The sheet never lands in a chest or on the ground: a dead player's copy is simply gone. */
    public static void removeFromDrops(Collection<ItemEntity> drops) {
        drops.removeIf(drop -> drop.getItem().is(ModContent.DEATH_LOG.get()));
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        // Leaving the End through the exit portal also "respawns" the player; nobody died then.
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player) {
            afterRespawn(player);
        }
    }

    /** What a player who just came back from a death gets: the sheet and a message about the death. */
    public static void afterRespawn(ServerPlayer player) {
        DeathRecord latest = DeathLogData.of(player.server).latestOf(player.getUUID());
        if (latest == null) {
            return;
        }
        giveSheet(player);
        for (Component line : afterDeathMessage(latest)) {
            player.sendSystemMessage(line);
        }
    }

    /** Gives the sheet unless the player already carries one. Nothing in the inventory is touched. */
    private static void giveSheet(ServerPlayer player) {
        if (player.getInventory().hasAnyMatching(stack -> stack.is(ModContent.DEATH_LOG.get()))) {
            return;
        }
        ItemStack sheet = new ItemStack(ModContent.DEATH_LOG.get());
        if (!player.getInventory().add(sheet)) {
            ItemEntity dropped = player.drop(sheet, false);
            if (dropped != null) {
                dropped.setNoPickUpDelay();
                dropped.setTarget(player.getUUID());
            }
            player.sendSystemMessage(Component.translatable("message.voidgrave.journal_dropped"));
        }
    }

    /** The chat lines about a death. Only the player who died is sent them. */
    public static List<Component> afterDeathMessage(DeathRecord death) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.voidgrave.death.cause", death.cause()));
        lines.add(Component.translatable("message.voidgrave.death.place", coordinates(death.dimension(), death.place())));
        DeathRecord.Chest chest = death.chest();
        if (chest != null) {
            lines.add(Component.translatable("message.voidgrave.death.chest", coordinates(chest.dimension(), chest.restingPlace())));
        }
        if (death.status() == ChestStatus.PENDING) {
            lines.add(Component.translatable("voidgrave.journal.status.pending"));
        }
        lines.add(Component.translatable("message.voidgrave.death.dimension", dimensionName(death.dimension())));
        lines.add(Component.translatable("message.voidgrave.death.hint").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /**
     * Coordinates that can be clicked in chat. A click only puts a teleport command into the chat
     * box; sending it, and being allowed to, stays with the player and the game.
     */
    public static MutableComponent coordinates(ResourceLocation dimension, BlockPos place) {
        String command = TeleportCommand.anywhere(dimension.toString(), place.getX(), place.getY(), place.getZ());
        return Component.literal("[" + place.getX() + ", " + place.getY() + ", " + place.getZ() + "]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("voidgrave.journal.click_hint"))));
    }

    /** A dimension's name: translated where a translation exists, its identifier otherwise. */
    public static MutableComponent dimensionName(ResourceLocation dimension) {
        return Component.translatableWithFallback("voidgrave.dimension." + dimension.getNamespace() + "." + dimension.getPath(), dimension.toString());
    }

    /** Sends the player one page of their own log. */
    public static void sendPage(ServerPlayer player, int wantedPage, boolean open) {
        MinecraftServer server = player.server;
        List<DeathRecord> deaths = DeathLogData.of(server).deathsOf(player.getUUID());
        int page = Paging.clampPage(wantedPage, deaths.size());
        int first = Paging.firstIndex(page, deaths.size());
        int count = Paging.countOn(page, deaths.size());
        List<JournalEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(view(server, deaths.get(first - i)));
        }
        PacketDistributor.sendToPlayer(player, new JournalPagePayload(page, deaths.size(), entries, open));
    }

    /** A record together with what is known about its chest right now, without loading any chunk. */
    public static JournalEntry view(MinecraftServer server, DeathRecord death) {
        DeathRecord.Chest chest = death.chest();
        ChestStatus status = death.status();
        Optional<JournalEntry.ChestView> view = Optional.empty();
        if (chest != null) {
            if (status.holdsItems() && server.getLevel(ResourceKey.create(Registries.DIMENSION, chest.dimension())) == null) {
                status = ChestStatus.MISSING;
            }
            long now = server.overworld().getGameTime();
            long age = status.holdsItems() ? Math.max(0L, now - chest.createdGameTime()) : -1L;
            // The same sum the chest itself uses to decide how dark it looks.
            float darkness = chest.ageingTicks() > 0 ? GraveAnimation.ageing(chest.createdGameTime(), now, chest.ageingTicks()) : -1.0F;
            view = Optional.of(new JournalEntry.ChestView(chest.dimension(), chest.restingPlace(), age, darkness));
        }
        return new JournalEntry(death.number(), death.time(), death.cause(), death.dimension(), death.place(), status, view);
    }
}
