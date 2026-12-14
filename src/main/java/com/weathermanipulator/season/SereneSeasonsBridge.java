package com.weathermanipulator.season;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Смена сезона тем же путём, что и команда /season set из Serene Seasons (ветка 1.20.1,
 * sereneseasons/command/CommandSetSeason.java):
 *   SeasonSavedData data = SeasonHandler.getSeasonSavedData(level);
 *   data.seasonCycleTicks = subSeasonDuration * subSeason.ordinal();
 *   data.setDirty();
 *   SeasonHandler.sendSeasonUpdate(level);   // событие SeasonChangedEvent + синхронизация клиентов
 *
 * Публичного метода записи в API Serene Seasons нет, поэтому внутренние классы вызываются
 * через reflection. Это собственные имена мода, они не обфусцируются.
 */
public final class SereneSeasonsBridge {
    private static final Logger LOG = LogUtils.getLogger();

    private static Method getSavedData;
    private static Method sendUpdate;
    private static Field cycleTicks;
    private static Method getSeasonState;
    private static Method getSubSeasonDuration;
    private static Method getSubSeason;
    private static Method isWhitelisted;
    private static Object seasonsConfig;
    private static boolean ready;

    private SereneSeasonsBridge() {}

    public static void verify() {
        try {
            Class<?> handler = Class.forName("sereneseasons.season.SeasonHandler");
            Class<?> data = Class.forName("sereneseasons.season.SeasonSavedData");
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
            Class<?> state = Class.forName("sereneseasons.api.season.ISeasonState");

            getSavedData = handler.getMethod("getSeasonSavedData", Level.class);
            sendUpdate = handler.getMethod("sendSeasonUpdate", Level.class);
            cycleTicks = data.getField("seasonCycleTicks");
            getSeasonState = helper.getMethod("getSeasonState", Level.class);
            getSubSeasonDuration = state.getMethod("getSubSeasonDuration");
            getSubSeason = state.getMethod("getSubSeason");
            ready = true;
            LOG.info("Weather Manipulator: API Serene Seasons найден");
        } catch (ReflectiveOperationException e) {
            LOG.error("Weather Manipulator: эта версия Serene Seasons не поддерживается", e);
        }
    }

    /** Действуют ли сезоны в этом измерении (настройка whitelisted_dimensions самого Serene Seasons). */
    public static boolean isSupportedDimension(ServerLevel level) {
        try {
            if (isWhitelisted == null) {
                seasonsConfig = Class.forName("sereneseasons.init.ModConfig").getField("seasons").get(null);
                isWhitelisted = seasonsConfig.getClass().getMethod("isDimensionWhitelisted", net.minecraft.resources.ResourceKey.class);
            }
            return (Boolean) isWhitelisted.invoke(seasonsConfig, level.dimension());
        } catch (ReflectiveOperationException e) {
            LOG.warn("Weather Manipulator: не удалось прочитать список измерений", e);
            return level.dimension() == Level.OVERWORLD;
        }
    }

    public static boolean isCurrentSeason(ServerLevel level, SeasonType season) {
        if (!ready) return false;
        try {
            Enum<?> sub = (Enum<?>) getSubSeason.invoke(getSeasonState.invoke(null, level));
            return sub.ordinal() / 3 == season.ordinal();
        } catch (ReflectiveOperationException e) {
            LOG.error("Weather Manipulator: не удалось прочитать сезон", e);
            return false;
        }
    }

    public static boolean setSeason(ServerLevel level, SeasonType season, int stage) {
        if (!ready) return false;
        try {
            int duration = (Integer) getSubSeasonDuration.invoke(getSeasonState.invoke(null, level));
            Object data = getSavedData.invoke(null, level);
            cycleTicks.setInt(data, duration * season.subSeasonIndex(stage));
            ((SavedData) data).setDirty();
            sendUpdate.invoke(null, level);
            return true;
        } catch (ReflectiveOperationException e) {
            LOG.error("Weather Manipulator: не удалось сменить сезон", e);
            return false;
        }
    }
}
