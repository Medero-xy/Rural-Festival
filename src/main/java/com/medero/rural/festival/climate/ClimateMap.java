package com.medero.rural.festival.climate;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.season.TimeUtil;
import com.medero.rural.festival.world.SeasonClimateManager;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Clima por região. Funciona igual no servidor e no cliente, porque os dois
 * calculam o mesmo mapa a partir da mesma semente (ver ClimateNoise).
 */
public final class ClimateMap {

    private static final double DAY_LENGTH = 24000.0;

    // Limites do mapa: { chuva, tempestade }. Quanto menor, mais comum.
    private static final double[] SPRING = {0.6950, 0.7821};
    private static final double[] SUMMER = {0.7129, 0.7571};
    private static final double[] AUTUMN = {0.7571, 0.8097};
    private static final double[] WINTER = {0.6950, 0.8097};
    // Últimos 3 dias do outono: 20% de chance por dia, sem tempestade
    private static final double[] LATE_AUTUMN = {0.7129, Double.MAX_VALUE};
    private static final double CLOUDY_MARGIN = 0.10;

    // Parte do primeiro dia do inverno que sempre tem neve
    private static final double FIRST_SNOW_DURATION = 0.45;

    // Um dia conta como chuvoso se chover em pelo menos 3 de 24 partes dele
    private static final int DAY_PARTS = 24, WET_PARTS = 3;

    private static final int FORECAST_VERSIONS = 30;

    private static final AttachmentType<ClimateState> STATE = AttachmentRegistry.create(
            RuralFestival.id("climate"),
            builder -> builder.syncWith(ClimateState.STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    private ClimateMap() {
    }

    public static void register() {
        ServerLevelEvents.LOAD.register((server, level) -> {
            if (level.dimension() == Level.OVERWORLD) {
                // Embaralha a semente do mundo para não revelar a original aos jogadores
                int seed = Long.hashCode(level.getSeed() * 0x9E3779B97F4A7C15L + 0x5DEECE66DL);
                level.setAttached(STATE, new ClimateState(seed, ClimateState.AUTO));
            }
        });
    }

    /** O clima regional só existe no Overworld (e, no cliente, depois que a semente chega). */
    public static boolean isActive(Level level) {
        return level.dimension() == Level.OVERWORLD && level.hasAttached(STATE);
    }

    /** Força um clima no mundo todo, para testes. null volta ao automático. */
    public static void force(ServerLevel level, Weather weather) {
        ClimateState state = level.getAttached(STATE);
        level.setAttached(STATE, new ClimateState(state.seed(), weather == null ? ClimateState.AUTO : weather.ordinal()));
    }

    // ------------------ CLIMA AGORA ------------------

    public static Weather at(Level level, double x, double z) {
        ClimateState state = level.getAttached(STATE);
        if (state.forced() != ClimateState.AUTO) {
            return Weather.values()[state.forced()];
        }
        return calculate(state.seed(), x, z, now(level), 0, 0);
    }

    /** Está chovendo água (não neve) neste bloco, a céu aberto? */
    public static boolean isRainingOn(Level level, BlockPos pos) {
        return at(level, pos.getX(), pos.getZ()).isWet()
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY()
                && level.getBiome(pos).value().hasPrecipitation()
                && !SeasonClimateManager.isColdEnoughToSnow(level, pos);
    }

    public static Wind wind(Level level) {
        return ClimateNoise.wind(level.getAttached(STATE).seed(), now(level));
    }

    // ------------------ NUVENS ------------------

    /**
     * O que as nuvens precisam saber agora: a partir de que valor do mapa chove, a partir de que
     * valor é tempestade, e o clima que vale para o mundo todo (null se cada região tem o seu).
     */
    public record Sky(int seed, double rainLimit, double stormLimit, Weather everywhere) {

        /** Quanto as nuvens já andaram até o instante t (em dias). */
        public double driftX(double t) {
            return ClimateNoise.windPath(seed, t, true);
        }

        public double driftZ(double t) {
            return ClimateNoise.windPath(seed, t, false);
        }
    }

    public static Sky sky(Level level) {
        ClimateState state = level.getAttached(STATE);
        double t = now(level);
        long day = (long) Math.floor(t);
        double[] limits = limitsOf(day);

        Weather everywhere = null;
        if (state.forced() != ClimateState.AUTO) {
            everywhere = Weather.values()[state.forced()];
        } else if (isFirstSnow(t)) {
            everywhere = Weather.RAIN;
        }
        return new Sky(state.seed(), limits[0], isFirstWinterDay(day) ? Double.MAX_VALUE : limits[1], everywhere);
    }

    // ------------------ OUTROS DIAS ------------------

    /** Choveu (ou vai chover) neste lugar neste dia? Funciona mesmo com o lugar descarregado. */
    public static boolean isWetDay(Level level, double x, double z, long day) {
        return isWetDay(level.getAttached(STATE).seed(), x, z, day, 0, 0);
    }

    /**
     * Chance de chuva, de 0 a 100, para daqui a alguns dias. Funciona como uma previsão real:
     * calcula 30 versões do futuro com pequenos erros no vento e conta em quantas chove.
     */
    public static int forecast(Level level, double x, double z, int daysAhead) {
        return forecast(level.getAttached(STATE).seed(), x, z, (long) now(level) + daysAhead, daysAhead);
    }

    /** Instante (em ticks) em que começa a próxima chuva neste lugar, ou -1 se não achar em um ano. */
    public static long nextRain(Level level, double x, double z) {
        int seed = level.getAttached(STATE).seed();
        double start = now(level);
        boolean dryBefore = false;
        for (int i = 1; i < SeasonManager.DAYS_PER_SEASON * 4 * DAY_PARTS; i++) {
            double t = start + i / (double) DAY_PARTS;
            boolean wet = calculate(seed, x, z, t, 0, 0).isWet();
            if (wet && dryBefore) {
                return (long) (t * DAY_LENGTH);
            }
            dryBefore |= !wet;
        }
        return -1;
    }

    // ------------------ CONTAS ------------------

    static int forecast(int seed, double x, double z, long day, int daysAhead) {
        double error = 50 + 300.0 * daysAhead; // quanto mais longe o dia, menos certeza
        double centerX = ClimateNoise.gaussian(seed + 77, (int) day, 0) * error;
        double centerZ = ClimateNoise.gaussian(seed + 77, (int) day, 1) * error;

        int wetVersions = 0;
        for (int i = 0; i < FORECAST_VERSIONS; i++) {
            int id = (int) day * 97 + i;
            double errorX = centerX + ClimateNoise.gaussian(seed + 78, id, 2) * error;
            double errorZ = centerZ + ClimateNoise.gaussian(seed + 78, id, 3) * error;
            if (isWetDay(seed, x, z, day, errorX, errorZ)) {
                wetVersions++;
            }
        }
        return Math.round(wetVersions * 10f / FORECAST_VERSIONS) * 10;
    }

    static boolean isWetDay(int seed, double x, double z, long day, double errorX, double errorZ) {
        int wetParts = 0;
        for (int i = 0; i < DAY_PARTS; i++) {
            if (calculate(seed, x, z, day + (i + 0.5) / DAY_PARTS, errorX, errorZ).isWet() && ++wetParts >= WET_PARTS) {
                return true;
            }
        }
        return false;
    }

    static Weather calculate(int seed, double x, double z, double t, double errorX, double errorZ) {
        if (isFirstSnow(t)) {
            return Weather.RAIN;
        }

        long day = (long) Math.floor(t);
        double value = ClimateNoise.value(seed, x, z, t, errorX, errorZ);
        double[] limits = limitsOf(day);
        if (value >= limits[1] && !isFirstWinterDay(day)) return Weather.STORM;
        if (value >= limits[0]) return Weather.RAIN;
        if (value >= limits[0] - CLOUDY_MARGIN) return Weather.CLOUDY;
        return Weather.CLEAR;
    }

    private static boolean isFirstWinterDay(long day) {
        return SeasonManager.getSeasonOfDay(day) == Season.WINTER && SeasonManager.getDayOfSeason(day) == 1;
    }

    // A neve que sempre cai na manhã do primeiro dia de inverno, no mundo todo
    private static boolean isFirstSnow(double t) {
        long day = (long) Math.floor(t);
        return t - day < FIRST_SNOW_DURATION && isFirstWinterDay(day);
    }

    private static double[] limitsOf(long day) {
        if (SeasonManager.isLateAutumn(day)) return LATE_AUTUMN;
        return switch (SeasonManager.getSeasonOfDay(day)) {
            case SPRING -> SPRING;
            case SUMMER -> SUMMER;
            case AUTUMN -> AUTUMN;
            case WINTER -> WINTER;
        };
    }

    private static double now(Level level) {
        return TimeUtil.getDayTime(level) / DAY_LENGTH;
    }
}
