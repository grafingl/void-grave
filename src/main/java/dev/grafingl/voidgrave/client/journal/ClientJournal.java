package dev.grafingl.voidgrave.client.journal;

import dev.grafingl.voidgrave.journal.JournalPagePayload;
import net.minecraft.client.Minecraft;

/** Client side of the death log: shows the pages the server sends. */
public final class ClientJournal {
    private ClientJournal() {}

    public static void receive(JournalPagePayload page) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof DeathLogScreen screen) {
            screen.accept(page);
        } else if (page.open()) {
            minecraft.setScreen(new DeathLogScreen(page));
        }
    }
}
