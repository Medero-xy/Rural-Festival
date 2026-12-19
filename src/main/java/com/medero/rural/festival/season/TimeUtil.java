package com.medero.rural.festival.season;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;

public final class TimeUtil {

    public static long getDayTime(Level level) {
        return level.getOverworldClockTime();
    }

    public static void setDayTime(ServerLevel level, long ticks) {
        var clock = level.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
        level.clockManager().setTotalTicks(clock, ticks);
    }
}