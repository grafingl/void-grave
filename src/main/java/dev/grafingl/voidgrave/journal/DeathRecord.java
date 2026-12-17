package dev.grafingl.voidgrave.journal;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One death of one player, as the server remembers it. Where the player died and where the chest
 * hangs are kept apart: after a fall into the void they are not the same place.
 */
public final class DeathRecord {
    /** The chest a death left behind: where it rests and what its age is counted from. */
    public record Chest(UUID id, ResourceLocation dimension, BlockPos restingPlace, long createdGameTime, int ageingTicks) {}

    private final int number;
    private final long time;
    private final Component cause;
    private final ResourceLocation dimension;
    private final BlockPos place;
    @Nullable
    private Chest chest;
    private ChestStatus status = ChestStatus.NONE;

    /**
     * @param number which death of this player it is, counted from 1
     * @param time when it happened, in milliseconds as the server's clock had it
     */
    public DeathRecord(int number, long time, Component cause, ResourceLocation dimension, BlockPos place) {
        this.number = number;
        this.time = time;
        this.cause = cause;
        this.dimension = dimension;
        this.place = place;
    }

    public int number() {
        return this.number;
    }

    public long time() {
        return this.time;
    }

    public Component cause() {
        return this.cause;
    }

    public ResourceLocation dimension() {
        return this.dimension;
    }

    public BlockPos place() {
        return this.place;
    }

    @Nullable
    public Chest chest() {
        return this.chest;
    }

    public ChestStatus status() {
        return this.status;
    }

    void attach(Chest chest) {
        this.chest = chest;
        this.status = ChestStatus.WAITING;
    }

    void setStatus(ChestStatus status) {
        this.status = status;
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Number", this.number);
        tag.putLong("Time", this.time);
        tag.putString("Cause", Component.Serializer.toJson(this.cause, registries));
        tag.putString("Dimension", this.dimension.toString());
        tag.put("Place", NbtUtils.writeBlockPos(this.place));
        tag.putString("Status", this.status.name());
        if (this.chest != null) {
            CompoundTag chest = new CompoundTag();
            chest.putUUID("Id", this.chest.id());
            chest.putString("Dimension", this.chest.dimension().toString());
            chest.put("RestingPlace", NbtUtils.writeBlockPos(this.chest.restingPlace()));
            chest.putLong("CreatedGameTime", this.chest.createdGameTime());
            chest.putInt("AgeingTicks", this.chest.ageingTicks());
            tag.put("Chest", chest);
        }
        return tag;
    }

    /** Reads a record back, or returns null if what was saved cannot be understood. */
    @Nullable
    static DeathRecord load(CompoundTag tag, HolderLookup.Provider registries) {
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
        BlockPos place = NbtUtils.readBlockPos(tag, "Place").orElse(null);
        if (dimension == null || place == null) {
            return null;
        }
        Component cause;
        try {
            cause = Component.Serializer.fromJson(tag.getString("Cause"), registries);
        } catch (RuntimeException unreadable) {
            cause = null;
        }
        if (cause == null) {
            cause = Component.translatable("voidgrave.cause.unknown");
        }
        DeathRecord record = new DeathRecord(tag.getInt("Number"), tag.getLong("Time"), cause, dimension, place);
        if (tag.contains("Chest", Tag.TAG_COMPOUND)) {
            CompoundTag chest = tag.getCompound("Chest");
            ResourceLocation chestDimension = ResourceLocation.tryParse(chest.getString("Dimension"));
            BlockPos restingPlace = NbtUtils.readBlockPos(chest, "RestingPlace").orElse(null);
            if (chestDimension != null && restingPlace != null && chest.hasUUID("Id")) {
                record.chest = new Chest(chest.getUUID("Id"), chestDimension, restingPlace, chest.getLong("CreatedGameTime"), chest.getInt("AgeingTicks"));
            }
        }
        record.status = ChestStatus.byName(tag.getString("Status"), record.chest == null ? ChestStatus.NONE : ChestStatus.MISSING);
        return record;
    }
}
