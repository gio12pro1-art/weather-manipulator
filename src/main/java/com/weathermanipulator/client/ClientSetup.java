package com.weathermanipulator.client;

import com.weathermanipulator.WeatherManipulatorMod;
import com.weathermanipulator.registry.ModRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Загружается только на клиенте, выделенный сервер эти классы не трогает. */
@Mod.EventBusSubscriber(modid = WeatherManipulatorMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModRegistry.CORE_ENTITY.get(), WeatherCoreRenderer::new);
    }

    private ClientSetup() {}
}
