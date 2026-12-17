package dev.grafingl.voidgrave.journal;

import dev.grafingl.voidgrave.VoidGrave;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: one page of the receiving player's own death log.
 *
 * @param deaths how many deaths the log holds in all
 * @param open whether the window should be opened; false only refreshes a window that is open
 */
public record JournalPagePayload(int page, int deaths, List<JournalEntry> entries, boolean open) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<JournalPagePayload> TYPE = new CustomPacketPayload.Type<>(VoidGrave.id("journal_page"));

    public static final StreamCodec<RegistryFriendlyByteBuf, JournalPagePayload> STREAM_CODEC = StreamCodec.of(JournalPagePayload::write, JournalPagePayload::read);

    private static void write(RegistryFriendlyByteBuf buffer, JournalPagePayload payload) {
        buffer.writeVarInt(payload.page);
        buffer.writeVarInt(payload.deaths);
        buffer.writeBoolean(payload.open);
        buffer.writeVarInt(payload.entries.size());
        for (JournalEntry entry : payload.entries) {
            JournalEntry.STREAM_CODEC.encode(buffer, entry);
        }
    }

    private static JournalPagePayload read(RegistryFriendlyByteBuf buffer) {
        int page = buffer.readVarInt();
        int deaths = buffer.readVarInt();
        boolean open = buffer.readBoolean();
        int count = Math.min(buffer.readVarInt(), Paging.PER_PAGE);
        List<JournalEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(JournalEntry.STREAM_CODEC.decode(buffer));
        }
        return new JournalPagePayload(page, deaths, List.copyOf(entries), open);
    }

    @Override
    public CustomPacketPayload.Type<JournalPagePayload> type() {
        return TYPE;
    }
}
