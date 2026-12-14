package com.weathermanipulator;

import net.minecraftforge.common.ForgeConfigSpec;

/** Серверный конфиг: <мир>/serverconfig/weathermanipulator-server.toml */
public final class Config {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue CHARGE_SECONDS;
    public static final ForgeConfigSpec.IntValue COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.IntValue WAIT_SECONDS;
    public static final ForgeConfigSpec.IntValue SEASON_STAGE;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_OPEN_SKY;
    public static final ForgeConfigSpec.BooleanValue VISUAL_LIGHTNING;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        CHARGE_SECONDS = b.comment("Накопление энергии, секунды").defineInRange("chargeSeconds", 6, 1, 120);
        COOLDOWN_SECONDS = b.comment("Задержка между активациями в одном измерении, секунды").defineInRange("cooldownSeconds", 300, 0, 86400);
        WAIT_SECONDS = b.comment("Сколько ядро ждёт эссенцию сезона, прежде чем вернуть Weather Essence").defineInRange("waitSeconds", 60, 5, 3600);
        SEASON_STAGE = b.comment("Какую часть сезона включать: 0 - начало, 1 - середина, 2 - конец").defineInRange("seasonStage", 1, 0, 2);
        REQUIRE_OPEN_SKY = b.comment("Нужно ли открытое небо над ядром").define("requireOpenSky", true);
        VISUAL_LIGHTNING = b.comment("Безопасная декоративная молния в момент смены сезона").define("visualLightning", true);
        SPEC = b.build();
    }

    private Config() {}
}
