package dev.grafingl.voidgrave.death;

import dev.grafingl.voidgrave.GraveConfig;
import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.grave.GraveInventory;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.journal.DeathLogData;
import dev.grafingl.voidgrave.journal.DeathRecord;
import dev.grafingl.voidgrave.placement.GravePlacement;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Per-dimension storage, independent of chunks and of the owner's current login or dimension. */
public final class PendingGraves extends SavedData {
    private static final SavedData.Factory<PendingGraves> FACTORY = new SavedData.Factory<>(PendingGraves::new, PendingGraves::load);
    private final ArrayDeque<CompoundTag> waiting = new ArrayDeque<>();

    public static PendingGraves of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "voidgrave_pending_graves");
    }

    public static void capture(ServerLevel level, ServerPlayer player, int number, Vec3 death, int slot, GraveInventory inventory) {
        CompoundTag entry = new CompoundTag();
        entry.putUUID("Id", UUID.randomUUID());
        entry.putUUID("Owner", player.getUUID());
        entry.putString("Name", player.getScoreboardName());
        entry.putInt("Death", number);
        entry.putInt("Slot", slot);
        entry.putDouble("X", death.x);
        entry.putDouble("Y", death.y);
        entry.putDouble("Z", death.z);
        entry.put("Items", inventory.save(level.registryAccess()));
        if (!place(level, entry, false)) {
            PendingGraves queue = of(level);
            queue.waiting.addLast(entry);
            queue.setDirty();
            DeathLogData.of(level.getServer()).pending(player.getUUID(), number);
        }
    }

    /** At most four queued columns every five seconds; never keep distant chunks loaded to retry. */
    public void retry(ServerLevel level) {
        int work = Math.min(4, this.waiting.size());
        for (int i = 0; i < work; i++) {
            CompoundTag entry = this.waiting.getFirst();
            boolean placed = place(level, entry, true);
            this.waiting.removeFirst();
            if (placed) this.setDirty();
            else this.waiting.addLast(entry);
        }
    }

    private static boolean place(ServerLevel level, CompoundTag entry, boolean retry) {
        Vec3 death = new Vec3(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z"));
        if (retry && !level.isPositionEntityTicking(BlockPos.containing(GravePlacement.column(level, death)))) return false;
        UUID id = entry.getUUID("Id");
        UUID owner = entry.getUUID("Owner");
        DeathRecord linked = DeathLogData.of(level.getServer()).find(owner, entry.getInt("Death"));
        // Even after the entity has been fully emptied/removed, an older queue snapshot must not recreate it.
        if (linked != null && linked.chest() != null && linked.chest().id().equals(id)
                && !linked.status().holdsItems()) return true;
        GraveEntity grave;
        // A previous save may already contain the entity. Reconcile its link, never create a second chest.
        if (level.getEntity(id) instanceof GraveEntity existing) {
            grave = existing;
        } else {
            Vec3 lowest = GravePlacement.lowestPlace(level, death).orElse(null);
            if (lowest == null) return false;
            Vec3 home = GravePlacement.restingPlace(level, lowest);
            grave = new GraveEntity(ModContent.GRAVE.get(), level);
            grave.setUUID(id);
            grave.setPos(home);
            grave.setUp(owner, entry.getString("Name"), death, entry.getInt("Slot"), (float) (home.y - lowest.y) + GraveConfig.voidRiseBlocks());
            grave.contents().load(entry.getList("Items", Tag.TAG_COMPOUND), level.registryAccess());
            if (!level.addFreshEntity(grave)) return false;
        }
        BlockPos at = BlockPos.containing(grave.home());
        DeathLogData.of(level.getServer()).attachChest(owner, entry.getInt("Death"), new DeathRecord.Chest(
                id, level.dimension().location(), at, grave.createdGameTime(), grave.ageingTicks()));
        ServerPlayer online = level.getServer().getPlayerList().getPlayer(owner);
        if (retry && online != null) {
            online.sendSystemMessage(Component.translatable("message.voidgrave.death.chest", DeathLog.coordinates(level.dimension().location(), at)));
        }
        return true;
    }

    public static PendingGraves load(CompoundTag tag, HolderLookup.Provider registries) {
        PendingGraves data = new PendingGraves();
        ListTag list = tag.getList("Waiting", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) data.waiting.addLast(list.getCompound(i));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (CompoundTag entry : this.waiting) list.add(entry.copy());
        tag.put("Waiting", list);
        return tag;
    }
}
