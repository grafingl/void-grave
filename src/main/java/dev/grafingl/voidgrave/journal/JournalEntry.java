package dev.grafingl.voidgrave.journal;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * One death as it is sent to the player's own death log window: the stored record plus what the
 * server knows about the chest right now.
 *
 * @param time when the death happened, in milliseconds of the server's clock
 */
public record JournalEntry(int number, long time, Component cause, ResourceLocation dimension, BlockPos place,
        ChestStatus status, Optional<ChestView> chest) {

    /**
     * @param ageTicks game time since the chest was made, or -1 once nothing waits in it any more
     * @param darkness how far the chest has darkened, 0..1, or -1 if it does not age
     */
    public record ChestView(ResourceLocation dimension, BlockPos restingPlace, long ageTicks, float darkness) {}

    public static final StreamCodec<RegistryFriendlyByteBuf, JournalEntry> STREAM_CODEC = StreamCodec.of(JournalEntry::write, JournalEntry::read);

    private static void write(RegistryFriendlyByteBuf buffer, JournalEntry entry) {
        buffer.writeVarInt(entry.number);
        buffer.writeLong(entry.time);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buffer, entry.cause);
        buffer.writeResourceLocation(entry.dimension);
        buffer.writeBlockPos(entry.place);
        buffer.writeVarInt(entry.status.ordinal());
        buffer.writeBoolean(entry.chest.isPresent());
        if (entry.chest.isPresent()) {
            ChestView chest = entry.chest.get();
            buffer.writeResourceLocation(chest.dimension);
            buffer.writeBlockPos(chest.restingPlace);
            buffer.writeLong(chest.ageTicks);
            buffer.writeFloat(chest.darkness);
        }
    }

    private static JournalEntry read(RegistryFriendlyByteBuf buffer) {
        int number = buffer.readVarInt();
        long time = buffer.readLong();
        Component cause = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buffer);
        ResourceLocation dimension = buffer.readResourceLocation();
        BlockPos place = buffer.readBlockPos();
        ChestStatus status = ChestStatus.byIndex(buffer.readVarInt());
        Optional<ChestView> chest = Optional.empty();
        if (buffer.readBoolean()) {
            chest = Optional.of(new ChestView(buffer.readResourceLocation(), buffer.readBlockPos(), buffer.readLong(), buffer.readFloat()));
        }
        return new JournalEntry(number, time, cause, dimension, place, status, chest);
    }
}
