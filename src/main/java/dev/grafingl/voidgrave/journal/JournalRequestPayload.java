package dev.grafingl.voidgrave.journal;

import dev.grafingl.voidgrave.VoidGrave;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: "show me this page of my death log". It names no player on purpose: the
 * server answers with the log of whoever sent it, so nobody can ask for someone else's.
 */
public record JournalRequestPayload(int page) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<JournalRequestPayload> TYPE = new CustomPacketPayload.Type<>(VoidGrave.id("journal_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, JournalRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeVarInt(payload.page),
            buffer -> new JournalRequestPayload(buffer.readVarInt()));

    @Override
    public CustomPacketPayload.Type<JournalRequestPayload> type() {
        return TYPE;
    }
}
