package dev.grafingl.voidgrave.client;

import dev.grafingl.voidgrave.ModContent;
import dev.grafingl.voidgrave.VoidGrave;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only set-up: how the grave is drawn and what its window looks like. */
@Mod(value = VoidGrave.MOD_ID, dist = Dist.CLIENT)
public final class VoidGraveClient {
    public VoidGraveClient(IEventBus modBus) {
        modBus.addListener(VoidGraveClient::registerLayers);
        modBus.addListener(VoidGraveClient::registerRenderers);
        modBus.addListener(VoidGraveClient::registerScreens);
    }

    private static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GraveModel.LAYER, GraveModel::createLayer);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModContent.GRAVE.get(), GraveRenderer::new);
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModContent.GRAVE_MENU.get(), GraveScreen::new);
    }
}
