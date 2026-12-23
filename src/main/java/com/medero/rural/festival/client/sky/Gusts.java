package com.medero.rural.festival.client.sky;

/**
 * Rajadas de vento, só no visual. Em cima do vento do mapa de clima, a força sobe e desce e a
 * direção vira um pouco a cada poucos segundos; de vez em quando vem uma rajada forte. Na chuva
 * e mais ainda na tempestade tudo varia mais e mais rápido.
 * Muda a chuva (perto e distante), a neve e as folhas. As nuvens seguem só o vento do clima.
 */
final class Gusts {

    // Em ticks: o vai e vem lento, o rápido, as rajadas fortes e a virada de direção
    private static final double SLOW = 400, FAST = 70, BURST = 160, TURN = 300;

    private Gusts() {
    }

    /** O vento do clima (blocos por segundo) com a rajada deste instante. */
    static float[] apply(double windX, double windZ, double ticks, float rain, float thunder) {
        float rough = 0.35f + 0.25f * rain + 0.4f * thunder;
        double slow = noise(ticks / SLOW, 11);
        double fast = noise(ticks / (FAST * (1 - 0.4 * thunder)), 23);
        double strength = 1 + rough * ((slow - 0.5) * 1.2 + (fast - 0.5) * 1.0);
        double burst = Math.max(0, noise(ticks / BURST, 37) - 0.7) / 0.3;
        strength = Math.max(0.15, strength + burst * burst * rough * 1.2);

        double turn = (noise(ticks / TURN, 53) - 0.5) * 2 * (0.35 + 0.25 * thunder) + (fast - 0.5) * 0.25 * rough;
        double cos = Math.cos(turn), sin = Math.sin(turn);
        return new float[]{
                (float) ((windX * cos - windZ * sin) * strength),
                (float) ((windX * sin + windZ * cos) * strength)
        };
    }

    // Ruído suave de 0 a 1 no tempo
    private static double noise(double t, int seed) {
        long i = (long) Math.floor(t);
        double f = t - i;
        f = f * f * (3 - 2 * f);
        double a = hash(i, seed), b = hash(i + 1, seed);
        return a + (b - a) * f;
    }

    private static double hash(long i, int seed) {
        long h = i * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
