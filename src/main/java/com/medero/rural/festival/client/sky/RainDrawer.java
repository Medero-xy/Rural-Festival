package com.medero.rural.festival.client.sky;

/**
 * Desenha a chuva e a neve perto do jogador, coluna por coluna, como o Minecraft faz, mas só
 * onde o mapa de clima diz que chove, até a base da nuvem e inclinada pelo vento.
 * As posições são relativas à câmera.
 */
record RainDrawer(NearbyWeather columns, double camX, double camY, double camZ, int radius,
                  float ticks, float leanX, float leanZ) {

    /** Recebe um vértice já pronto. */
    interface Sink {
        void vertex(float x, float y, float z, float u, float v, int color, int light);
    }

    private static final float VERTICAL_RANGE = 18; // até onde a chuva vai acima e abaixo dos olhos
    private static final float TEXTURE_SCALE = 0.25f; // a textura se repete a cada 4 blocos
    private static final float SNOW_LEAN = 2.0f;     // a neve é leve e o vento a leva mais

    // A chuva do Medero é fraquinha: riscos finos e quase transparentes. O jogo apaga o que tiver
    // menos de 0.1 de opacidade. Na tempestade: 0.30 perto e 0.14 longe, com todas as colunas.
    // Na chuva comum: mais transparente e só parte das colunas (40% na borda, 70% no miolo).
    private static final float STORM_NEAR = 0.30f, STORM_FAR = 0.14f;
    private static final float RAIN_NEAR = 0.20f, RAIN_FAR = 0.11f;
    private static final float LIGHT_RAIN_COLUMNS = 0.4f;

    // O balanço que o shader do pacote dele fazia: um vai e vem lento (uns 15 segundos)
    // e um tremido rápido. Em blocos de lado por bloco de altura e em blocos.
    private static final float SWAY = 0.05f, SWAY_SPEED = 512f / 24000f;
    private static final float SHIMMER = 0.02f, SHIMMER_SPEED = 0.5f;

    /** Desenha só as colunas de um tipo (NearbyWeather.RAIN ou SNOW). */
    void draw(Sink sink, int onlyKind) {
        float maxDistance = radius * radius;
        float sway = SWAY * (float) Math.sin(ticks * SWAY_SPEED);
        float shimmer = SHIMMER * (float) Math.sin(ticks * SHIMMER_SPEED);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int i = NearbyWeather.index(dx, dz);
                int kind = columns.kind[i];
                if (kind != onlyKind) {
                    continue;
                }
                int x = columns.centerX + dx, z = columns.centerZ + dz;
                float rx = (float) (x + 0.5 - camX), rz = (float) (z + 0.5 - camZ);
                float distance = rx * rx + rz * rz;
                if (distance >= maxDistance) {
                    continue;
                }

                // Do chão (ou um pouco abaixo dos olhos) até a base da nuvem (ou um pouco acima dos olhos)
                float bottom = (float) Math.max(columns.ground[i], camY - VERTICAL_RANGE);
                float top = (float) Math.min(columns.cloudBase[i], camY + VERTICAL_RANGE);
                if (top <= bottom) {
                    continue;
                }

                int seed = x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761;
                float random = (seed & 0xFFFF) / 65536f;
                boolean isSnow = kind == NearbyWeather.SNOW;
                float near = 1 - distance / maxDistance;
                float alpha;
                if (isSnow) {
                    alpha = near * 0.5f + 0.5f;
                } else {
                    float heavy = columns.heavy[i];
                    if (columnsShown(heavy) <= ((seed >>> 16) & 0xFFFF) / 65536f) {
                        continue; // chuva comum: esta coluna fica sem chuva
                    }
                    float far = RAIN_FAR + (STORM_FAR - RAIN_FAR) * heavy;
                    float close = RAIN_NEAR + (STORM_NEAR - RAIN_NEAR) * heavy;
                    alpha = far + (close - far) * near;
                }

                // Quanto a textura já desceu: chuva cai rápido, neve devagar
                float offset = isSnow
                        ? ticks * (0.012f + 0.006f * random) + random * 7
                        : (ticks + (seed & 0xFF)) / 32f * (3 + random);
                float lean = isSnow ? SNOW_LEAN : 1;

                column(sink, rx, rz, distance, (float) (bottom - camY), (float) (top - camY),
                        (float) (bottom), offset, leanX * lean, leanZ * lean,
                        isSnow ? 0 : sway, isSnow ? 0 : shimmer, alpha, columns.light[i]);
            }
        }
    }

    /** Quantas colunas têm chuva: 40% na chuva fraca, todas na tempestade. */
    static float columnsShown(float heavy) {
        return LIGHT_RAIN_COLUMNS + (1 - LIGHT_RAIN_COLUMNS) * heavy;
    }

    // Um plano virado para a câmera, cortado onde a textura se repete
    private static void column(Sink sink, float rx, float rz, float distance, float bottom, float top,
                               float worldBottom, float offset, float leanX, float leanZ,
                               float sway, float shimmer, float alpha, int light) {
        float length = (float) Math.sqrt(distance);
        float halfX = length < 0.001f ? 0.5f : -rz / length * 0.5f;
        float halfZ = length < 0.001f ? 0f : rx / length * 0.5f;
        int color = argb(alpha);
        // O balanço vai de lado na tela (na largura do plano), medido a partir da altura dos olhos
        leanX += sway * halfX * 2;
        leanZ += sway * halfZ * 2;
        float baseX = shimmer * halfX * 2 + sway * halfX * 2 * bottom;
        float baseZ = shimmer * halfZ * 2 + sway * halfZ * 2 * bottom;
        rx += baseX;
        rz += baseZ;

        float y0 = bottom;
        while (y0 < top - 0.001f) {
            // v cresce para cima; somar "offset" faz o desenho descer com o tempo
            float v0 = (worldBottom + (y0 - bottom)) * TEXTURE_SCALE + offset;
            float tile = (float) Math.floor(v0);
            float y1 = Math.min(top, y0 + (tile + 1 - v0) / TEXTURE_SCALE);
            float v1 = v0 - tile + (y1 - y0) * TEXTURE_SCALE;
            v0 -= tile;

            // O vento empurra o topo da coluna
            float shift0X = leanX * (y0 - bottom), shift0Z = leanZ * (y0 - bottom);
            float shift1X = leanX * (y1 - bottom), shift1Z = leanZ * (y1 - bottom);
            sink.vertex(rx - halfX + shift1X, y1, rz - halfZ + shift1Z, 0, 1 - v1, color, light);
            sink.vertex(rx + halfX + shift1X, y1, rz + halfZ + shift1Z, 1, 1 - v1, color, light);
            sink.vertex(rx + halfX + shift0X, y0, rz + halfZ + shift0Z, 1, 1 - v0, color, light);
            sink.vertex(rx - halfX + shift0X, y0, rz - halfZ + shift0Z, 0, 1 - v0, color, light);
            y0 = y1;
        }
    }

    static int argb(float alpha) {
        return (int) (Math.clamp(alpha, 0.0f, 1.0f) * 255) << 24 | 0xFFFFFF;
    }
}
