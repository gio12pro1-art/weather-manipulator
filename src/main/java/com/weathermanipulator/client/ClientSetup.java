package com.weathermanipulator.client;

import com.weathermanipulator.WeatherManipulatorMod;
import com.weathermanipulator.registry.ModRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Загружается только на клиенте, выделенный сервер эти классы не трогает. */
@Mod.EventBusSubscriber(modid = WeatherManipulatorMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModRegistry.CORE_ENTITY.get(), WeatherCoreRenderer::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ModRegistry.CORE_MENU.get(), WeatherCoreScreen::new));
    }

    private ClientSetup() {}
}
