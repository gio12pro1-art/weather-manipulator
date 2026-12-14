package com.weathermanipulator.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Общая задержка на измерение. Не даёт запустить две машины одновременно и обойти
 * cooldown, построив вторую. Сохраняется вместе с миром.
 */
public class CooldownData extends SavedData {
    private long readyAt;
    private long owner;

    public static CooldownData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(CooldownData::load, CooldownData::new, "weathermanipulator_cooldown");
    }

    private static CooldownData load(CompoundTag tag) {
        CooldownData data = new CooldownData();
        data.readyAt = tag.getLong("ReadyAt");
        data.owner = tag.getLong("Owner");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLong("ReadyAt", readyAt);
        tag.putLong("Owner", owner);
        return tag;
    }

    public long remaining(long gameTime) {
        return Math.max(0, readyAt - gameTime);
    }

    public void lock(BlockPos pos, long until) {
        owner = pos.asLong();
        readyAt = until;
        setDirty();
    }

    /** Снимает блокировку, только если её поставила эта машина (отмена активации). */
    public void release(BlockPos pos) {
        if (owner == pos.asLong()) {
            readyAt = 0;
            setDirty();
        }
    }
}
