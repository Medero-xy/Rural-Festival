package com.medero.rural.festival.climate;

/**
 * O "desenho" do mapa de clima. Só matemática: a mesma semente, no mesmo lugar e no mesmo
 * instante, dá sempre o mesmo valor. Por isso dá para saber o clima de ontem, de amanhã ou
 * de um lugar que nem está carregado.
 */
final class ClimateNoise {

    private static final double WIND_SPEED = 1300.0; // blocos por dia
    private static final double TURN = 0.55, FAST = 0.9, SLOW = 0.37;
    private static final double TICKS_TO_SECONDS = 1200.0; // um dia tem 1200 segundos

    private ClimateNoise() {
    }

    /** Valor do mapa: baixo é sol, alto é chuva. t é o tempo em dias; errorX/Z desviam o vento (previsão). */
    static double value(int seed, double x, double z, double t, double errorX, double errorZ) {
        return pattern(seed, x - windPath(seed, t, true) + errorX, z - windPath(seed, t, false) + errorZ, t);
    }

    /** O mesmo mapa, em coordenadas que andam junto com o vento (as coordenadas das nuvens). */
    static double pattern(int seed, double px, double pz, double t) {
        return 0.62 * noise(px / 900, pz / 900, t * 0.5, seed)
                + 0.28 * noise(px / 380 + 31, pz / 380 + 17, t * 0.8, seed + 1)
                + 0.10 * noise(px / 150 + 5, pz / 150 + 91, t, seed + 2);
    }

    static Wind wind(int seed, double t) {
        return new Wind(windSpeed(seed, t, true) / TICKS_TO_SECONDS, windSpeed(seed, t, false) / TICKS_TO_SECONDS);
    }

    /** Número "sorteado" com distribuição normal, sempre igual para os mesmos valores. */
    static double gaussian(int seed, int a, int b) {
        return Math.sqrt(-2 * Math.log(hash(a, b, 11, seed) + 1e-12)) * Math.cos(2 * Math.PI * hash(a, b, 12, seed));
    }

    // Quanto as nuvens já andaram até o instante t
    static double windPath(int seed, double t, boolean xAxis) {
        double angle = hash(1, 2, 3, seed) * 2 * Math.PI;
        return WIND_SPEED * (t * (xAxis ? Math.cos(angle) : Math.sin(angle))
                + TURN / FAST * Math.sin(FAST * t + phase(seed, xAxis ? 1 : 3))
                + TURN / SLOW * Math.sin(SLOW * t + phase(seed, xAxis ? 2 : 4)));
    }

    // Velocidade no instante t (a derivada do caminho acima)
    private static double windSpeed(int seed, double t, boolean xAxis) {
        double angle = hash(1, 2, 3, seed) * 2 * Math.PI;
        return WIND_SPEED * ((xAxis ? Math.cos(angle) : Math.sin(angle))
                + TURN * Math.cos(FAST * t + phase(seed, xAxis ? 1 : 3))
                + TURN * Math.cos(SLOW * t + phase(seed, xAxis ? 2 : 4)));
    }

    private static double phase(int seed, int index) {
        return hash(index, 7, 9, seed) * 2 * Math.PI;
    }

    static double noise(double x, double y, double z, int seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double u = fade(x - x0), v = fade(y - y0), w = fade(z - z0);
        double result = 0;
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                for (int k = 0; k < 2; k++) {
                    result += hash(x0 + i, y0 + j, z0 + k, seed)
                            * (i == 1 ? u : 1 - u) * (j == 1 ? v : 1 - v) * (k == 1 ? w : 1 - w);
                }
            }
        }
        return result;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    // Embaralha as coordenadas e devolve um número entre 0 e 1
    static double hash(int x, int y, int z, int seed) {
        int h = x * 374761393 ^ y * 668265263 ^ z * 2147482647 ^ seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h = (h ^ (h >>> 16)) * (int) 2246822519L;
        return ((h ^ (h >>> 13)) & 0xFFFFFFFFL) / 4294967296.0;
    }
}
