package dev.grafingl.voidgrave;

import dev.grafingl.voidgrave.building.ChestBuilding;
import dev.grafingl.voidgrave.death.DeathHandler;
import dev.grafingl.voidgrave.journal.DeathLog;
import dev.grafingl.voidgrave.journal.JournalNetwork;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

/** Saves the items of a player who died in the void in a small chest that a balloon carries back up. */
@Mod(VoidGrave.MOD_ID)
public final class VoidGrave {
    public static final String MOD_ID = "voidgrave";

    public VoidGrave(IEventBus modBus, ModContainer container) {
        ModContent.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, GraveConfig.SPEC);
        modBus.addListener(JournalNetwork::register);
        NeoForge.EVENT_BUS.register(DeathHandler.class);
        NeoForge.EVENT_BUS.register(DeathLog.class);
        NeoForge.EVENT_BUS.register(ChestBuilding.class);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
