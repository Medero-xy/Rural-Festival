package com.medero.rural.festival.season;

import net.minecraft.world.level.Level;

public class SeasonManager {

    public static final int DAYS_PER_SEASON = 30;
    public static final int LATE_AUTUMN_DAYS = 3;

    public static Season clientSeason = null; // Memória do cliente

    public static Season getCurrentSeason(Level world) {
        long timeOfDay = TimeUtil.getDayTime(world);
        long currentMinecraftDay = timeOfDay / 24000L;

        int yearLength = DAYS_PER_SEASON * 4;
        long dayOfYear = currentMinecraftDay % yearLength;


        int seasonIndex = (int) (dayOfYear / DAYS_PER_SEASON);
        return Season.values()[seasonIndex];
    }

    public static int getDayOfSeason(Level world) {
        long timeOfDay = TimeUtil.getDayTime(world);
        long currentMinecraftDay = timeOfDay / 24000L;

        int yearLength = DAYS_PER_SEASON * 4;
        return (int) ((currentMinecraftDay % yearLength) % DAYS_PER_SEASON) + 1;
    }

    // Verdadeiro nos últimos 3 dias do outono (28, 29 e 30)
    public static boolean isLateAutumn(Level world) {
        return getCurrentSeason(world) == Season.AUTUMN
                && getDayOfSeason(world) > DAYS_PER_SEASON - LATE_AUTUMN_DAYS;
    }
}
