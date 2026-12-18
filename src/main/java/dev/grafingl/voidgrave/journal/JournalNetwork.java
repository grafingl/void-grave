package dev.grafingl.voidgrave.journal;

import dev.grafingl.voidgrave.client.journal.ClientJournal;
import dev.grafingl.voidgrave.building.BuildOnChestPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The two messages the death log window and the server exchange. */
public final class JournalNetwork {
    private static final String VERSION = "2";

    private JournalNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);
        registrar.playToServer(JournalRequestPayload.TYPE, JournalRequestPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                DeathLog.sendPage(player, payload.page(), false);
            }
        });
        registrar.playToServer(BuildOnChestPayload.TYPE, BuildOnChestPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) payload.place(player);
        });
        // Only a client ever runs this; a dedicated server never touches the client-side class.
        registrar.playToClient(JournalPagePayload.TYPE, JournalPagePayload.STREAM_CODEC, (payload, context) -> ClientJournal.receive(payload));
    }
}
