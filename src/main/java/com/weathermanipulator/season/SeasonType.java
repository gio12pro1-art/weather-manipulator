package com.weathermanipulator.season;

import org.joml.Vector3f;

import java.util.Locale;

public enum SeasonType {
    // Порядок совпадает с порядком сезонов в Serene Seasons: по три под-сезона на каждый.
    SPRING(0x6BE36B, 0xFF9AD5),
    SUMMER(0xFFD23F, 0xFF8C1A),
    AUTUMN(0xE8641B, 0x8B4A1F),
    WINTER(0x7FD4FF, 0xFFFFFF);

    public final int primary;
    public final int secondary;

    SeasonType(int primary, int secondary) {
        this.primary = primary;
        this.secondary = secondary;
    }

    public String key() {
        return "season.weathermanipulator." + name().toLowerCase(Locale.ROOT);
    }

    /** Индекс под-сезона Serene Seasons (0..11). */
    public int subSeasonIndex(int stage) {
        return ordinal() * 3 + stage;
    }

    public static Vector3f rgb(int color) {
        return new Vector3f((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f);
    }

    public static SeasonType byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : null;
    }
}
