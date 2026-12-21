package com.medero.rural.festival.season;

import net.minecraft.world.level.Level;

public class SeasonManager {

    public static final int DAYS_PER_SEASON = 30;
    public static final int LATE_AUTUMN_DAYS = 3;

    public static Season clientSeason = null; // Memória do cliente

    // ------------------ HOJE ------------------

    public static Season getCurrentSeason(Level world) {
        return getSeasonOfDay(getCurrentDay(world));
    }

    public static int getDayOfSeason(Level world) {
        return getDayOfSeason(getCurrentDay(world));
    }

    public static boolean isLateAutumn(Level world) {
        return isLateAutumn(getCurrentDay(world));
    }

    /** Dias completos desde o início do mundo. */
    public static long getCurrentDay(Level world) {
        return TimeUtil.getDayTime(world) / 24000L;
    }

    // ------------------ QUALQUER DIA ------------------

    public static Season getSeasonOfDay(long day) {
        long dayOfYear = Math.floorMod(day, DAYS_PER_SEASON * 4L);
        return Season.values()[(int) (dayOfYear / DAYS_PER_SEASON)];
    }

    /** Dia da estação, de 1 a 30. */
    public static int getDayOfSeason(long day) {
        return (int) Math.floorMod(day, (long) DAYS_PER_SEASON) + 1;
    }

    // Verdadeiro nos últimos 3 dias do outono (28, 29 e 30)
    public static boolean isLateAutumn(long day) {
        return getSeasonOfDay(day) == Season.AUTUMN
                && getDayOfSeason(day) > DAYS_PER_SEASON - LATE_AUTUMN_DAYS;
    }
}
