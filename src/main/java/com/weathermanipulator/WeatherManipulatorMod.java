package com.weathermanipulator;

import com.weathermanipulator.registry.ModRegistry;
import com.weathermanipulator.season.SereneSeasonsBridge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(WeatherManipulatorMod.MODID)
public class WeatherManipulatorMod {
    public static final String MODID = "weathermanipulator";

    public WeatherManipulatorMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModRegistry.register(bus);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        // Проверяем API Serene Seasons на старте, чтобы несовместимость была видна сразу в логе.
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(SereneSeasonsBridge::verify));
    }
}
