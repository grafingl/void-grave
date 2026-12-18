package dev.grafingl.voidgrave.journal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every player's deaths, kept with the world on the server and found by the player's UUID. The
 * paper item only opens this; losing the item loses nothing.
 */
public final class DeathLogData extends SavedData {
    private static final String FILE = "voidgrave_death_log";
    private static final SavedData.Factory<DeathLogData> FACTORY = new SavedData.Factory<>(DeathLogData::new, DeathLogData::load);

    private final Map<UUID, List<DeathRecord>> byPlayer = new HashMap<>();

    public static DeathLogData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    /** A player's deaths, oldest first. Not to be changed by the caller. */
    public List<DeathRecord> deathsOf(UUID player) {
        List<DeathRecord> records = this.byPlayer.get(player);
        return records == null ? List.of() : Collections.unmodifiableList(records);
    }

    @Nullable
    public DeathRecord latestOf(UUID player) {
        List<DeathRecord> records = this.byPlayer.get(player);
        return records == null || records.isEmpty() ? null : records.get(records.size() - 1);
    }

    /** The number the player's next death will get. */
    public int nextNumber(UUID player) {
        DeathRecord latest = this.latestOf(player);
        return latest == null ? 1 : latest.number() + 1;
    }

    public void add(UUID player, DeathRecord record) {
        this.byPlayer.computeIfAbsent(player, id -> new ArrayList<>()).add(record);
        this.setDirty();
    }

    /** Notes that the player's latest death left this chest behind. */
    public void attachChest(UUID player, DeathRecord.Chest chest) {
        DeathRecord latest = this.latestOf(player);
        if (latest != null && latest.chest() == null) {
            latest.attach(chest);
            this.setDirty();
        }
    }

    /** Retries must attach to the original death, not a newer death of the same player. */
    public void pending(UUID owner, int number) {
        DeathRecord death = find(owner, number);
        if (death != null && death.chest() == null) {
            death.setStatus(ChestStatus.PENDING);
            this.setDirty();
        }
    }

    public void attachChest(UUID owner, int number, DeathRecord.Chest chest) {
        DeathRecord death = find(owner, number);
        if (death != null && death.chest() == null) {
            death.attach(chest);
            this.setDirty();
        }
    }

    public DeathRecord find(UUID owner, int number) {
        List<DeathRecord> records = this.byPlayer.get(owner);
        if (records == null) return null;
        for (int i = records.size() - 1; i >= 0; i--) {
            DeathRecord record = records.get(i);
            if (record.number() == number) return record;
        }
        return null;
    }

    /** Updates the status of the death that left this chest behind, if there is such a death. */
    public void setChestStatus(UUID player, UUID chest, ChestStatus status) {
        List<DeathRecord> records = this.byPlayer.get(player);
        if (records == null) {
            return;
        }
        for (int i = records.size() - 1; i >= 0; i--) {
            DeathRecord record = records.get(i);
            if (record.chest() != null && record.chest().id().equals(chest)) {
                if (record.status() != status) {
                    record.setStatus(status);
                    this.setDirty();
                }
                return;
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag players = new ListTag();
        for (Map.Entry<UUID, List<DeathRecord>> entry : this.byPlayer.entrySet()) {
            CompoundTag player = new CompoundTag();
            player.putUUID("Player", entry.getKey());
            ListTag deaths = new ListTag();
            for (DeathRecord record : entry.getValue()) {
                deaths.add(record.save(registries));
            }
            player.put("Deaths", deaths);
            players.add(player);
        }
        tag.put("Players", players);
        return tag;
    }

    public static DeathLogData load(CompoundTag tag, HolderLookup.Provider registries) {
        DeathLogData data = new DeathLogData();
        ListTag players = tag.getList("Players", Tag.TAG_COMPOUND);
        for (int i = 0; i < players.size(); i++) {
            CompoundTag player = players.getCompound(i);
            if (!player.hasUUID("Player")) {
                continue;
            }
            List<DeathRecord> records = new ArrayList<>();
            ListTag deaths = player.getList("Deaths", Tag.TAG_COMPOUND);
            for (int j = 0; j < deaths.size(); j++) {
                DeathRecord record = DeathRecord.load(deaths.getCompound(j), registries);
                if (record != null) {
                    records.add(record);
                }
            }
            data.byPlayer.put(player.getUUID("Player"), records);
        }
        return data;
    }
}
