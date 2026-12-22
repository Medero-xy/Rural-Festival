package com.medero.rural.festival.climate;

/**
 * A forma das nuvens em um instante, tirada do mapa de clima. Só matemática, então pode ser
 * calculada fora da thread do jogo. As coordenadas andam junto com o vento (ver ClimateMap.Sky).
 */
public record CloudShape(int seed, double time, double rainLimit, double stormGap, double fixedDensity, double fixedAmount) {

    /** Peso da nuvem: abaixo de 0 é céu limpo, a partir de RAINING chove, perto de 1 é tempestade. */
    public static final double RAINING = 0.46;
    private static final double STORMY = 0.82;
    private static final double CLOUDY_MARGIN = 0.11;

    // Nuvens de tempo bom
    private static final double FAIR_CLOUDS = 0.63; // quanto maior, menos nuvens no sol
    private static final double FAIR_HEIGHT = 44;   // altura do meio das nuvens maiores

    // Nuvens de chuva
    private static final double RAGGED = 0.55;      // quanto a borda é recortada
    private static final double TOWER_HEIGHT = 210; // altura extra das tempestades
    private static final double SAG = 18;           // quanto a base desce em alguns pontos

    private static final double HALO = 0.4;         // largura da borda quase transparente
    private static final int BASE = 192;

    /** Um bloco de nuvem: do y de baixo ao de cima, com o peso (0 = branca, 1 = quase preta) e a opacidade. */
    public record Cell(int bottom, int top, float weight, float opacity) {
    }

    /** Peso da nuvem neste ponto do mapa. */
    public double weight(double x, double z) {
        return weight(ClimateNoise.pattern(seed, x, z, time));
    }

    private double weight(double value) {
        double density = value - rainLimit;
        density += (fixedDensity + (value - 0.5) * 0.08 - density) * fixedAmount;
        if (density < 0) {
            return RAINING * (1 + density / CLOUDY_MARGIN);
        }
        return Math.min(1, RAINING + (STORMY - RAINING) * density / stormGap);
    }

    /** A nuvem que ocupa esta célula do céu, ou null se não tem nuvem ali. */
    public Cell cell(double x, double z, int size) {
        double value = ClimateNoise.pattern(seed, x, z, time);
        double weight = weight(value);
        double puff = 0.7 * noise(x, z, 130, 0.6, 9) + 0.3 * noise(x, z, 45, 0.9, 10);

        // Quanto este ponto está dentro da nuvem: 0 é a borda, 1 já é o miolo
        double rainCloud = (weight + (puff - 0.5) * RAGGED) / 0.25;
        double fairCloud = value > 0.33 ? (puff - FAIR_CLOUDS) / 0.11 : -1;
        double inside = Math.max(rainCloud, fairCloud);
        if (inside < -HALO) {
            return null;
        }

        weight = Math.max(0, weight);
        double core = clamp(inside);
        double lumps = clamp((noise(x, z, 62, 1.2, 11) - 0.2) / 0.6);
        double jitter = ClimateNoise.hash((int) Math.floor(x / size), (int) Math.floor(z / size), 4, seed);

        double height = 3 + jitter * 5
                + FAIR_HEIGHT * Math.pow(core, 1.4) * (0.15 + 0.85 * lumps)
                + TOWER_HEIGHT * weight * weight * (0.2 + 0.8 * lumps * lumps);
        double base = BASE + 8 - weight * 20                    // nuvem carregada fica mais baixa
                + (1 - core) * 7                                // borda mais alta, para arredondar
                - SAG * weight * clamp((noise(x, z, 38, 1.5, 12) - 0.35) / 0.4);

        // Alturas de 4 em 4 blocos, como as nuvens do Minecraft
        int bottom = (int) Math.round(base / 4) * 4;
        int top = bottom + Math.max(4, (int) Math.round(height / 4) * 4);
        return new Cell(bottom, top, (float) weight, (float) opacity(inside, weight, jitter, noise(x, z, 75, 1.0, 13)));
    }

    // Bordas e alguns pedaços finos deixam o céu aparecer; nuvem de chuva é fechada
    private static double opacity(double inside, double weight, double jitter, double thinness) {
        double solid = smooth((inside + HALO) / (1 + HALO));
        double opacity = 0.16 + 0.80 * solid + (jitter - 0.5) * 0.14;
        opacity -= 0.45 * smooth((thinness - 0.52) / 0.25);
        opacity += (0.97 - opacity) * smooth(weight / RAINING);
        return Math.clamp(opacity, 0.12, 0.97);
    }

    private double noise(double x, double z, double scale, double speed, int layer) {
        return ClimateNoise.noise(x / scale, z / scale, time * speed, seed + layer);
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0.0, 1.0);
    }

    private static double smooth(double value) {
        double t = clamp(value);
        return t * t * (3 - 2 * t);
    }
}
