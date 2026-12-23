package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.CloudShape;
import com.medero.rural.festival.climate.Weather;
import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * As colunas de chuva e neve ao redor do jogador: o que cai em cada uma, onde fica o chão, onde
 * fica a base da nuvem e a luz. Atualizado a cada meio segundo, porque nada disso muda rápido.
 */
final class NearbyWeather {

    static final int MAX_RADIUS = 24;
    static final int NONE = 0, RAIN = 1, SNOW = 2;

    private static final int SIZE = MAX_RADIUS * 2 + 1;
    private static final int UPDATE_INTERVAL = 10;
    private static final int NO_CLOUD = 192;

    final byte[] kind = new byte[SIZE * SIZE];
    final int[] ground = new int[SIZE * SIZE];
    final int[] cloudBase = new int[SIZE * SIZE];
    final int[] light = new int[SIZE * SIZE];
    final float[] heavy = new float[SIZE * SIZE];  // 0 = chuva fraca na borda, 0.5 = miolo da chuva, 1 = tempestade
    int centerX, centerZ, radius;
    boolean ready;

    private int timer;

    static int index(int dx, int dz) {
        return (dx + MAX_RADIUS) * SIZE + dz + MAX_RADIUS;
    }

    /** Coluna na posição do mundo, ou -1 se estiver fora da área guardada. */
    int indexAt(int x, int z) {
        int dx = x - centerX, dz = z - centerZ;
        return Math.abs(dx) > radius || Math.abs(dz) > radius ? -1 : index(dx, dz);
    }

    /** Está chovendo ou nevando nessa coluna agora? (fora da área guardada: não) */
    boolean wetAt(int x, int z) {
        int i = ready ? indexAt(x, z) : -1;
        return i >= 0 && kind[i] != NONE;
    }

    void tick(ClientLevel level, double camX, double camY, double camZ, int newRadius,
              CloudMesh mesh, ClimateMap.Sky sky, double time, boolean force) {
        int x = (int) Math.floor(camX), z = (int) Math.floor(camZ);
        boolean moved = Math.abs(x - centerX) > 2 || Math.abs(z - centerZ) > 2 || newRadius != radius;
        if (!force && !moved && ready && --timer > 0) {
            return;
        }
        timer = UPDATE_INTERVAL;
        centerX = x;
        centerZ = z;
        radius = Math.min(newRadius, MAX_RADIUS);
        int eyeY = (int) Math.floor(camY);

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int i = index(dx, dz), columnX = x + dx, columnZ = z + dz;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, columnX, columnZ);
                BlockPos pos = new BlockPos(columnX, Math.max(top, eyeY), columnZ);
                ground[i] = top;
                Weather weather = ClimateMap.at(level, columnX + 0.5, columnZ + 0.5);
                kind[i] = (byte) precipitation(level, pos, weather);
                if (kind[i] == NONE) {
                    continue;
                }
                light[i] = LightCoordsUtil.getLightCoords(level, pos);
                CloudShape.Cell cloud = mesh == null ? null
                        : mesh.cellAt(columnX + 0.5 - sky.driftX(time), columnZ + 0.5 - sky.driftZ(time));
                cloudBase[i] = cloud == null ? NO_CLOUD : cloud.bottom();
                heavy[i] = heaviness(weather, cloud);
            }
        }
        ready = true;
    }

    // Tempestade é 1; na chuva comum vai de 0 na borda a 0.5 no miolo, pelo peso da nuvem em cima
    private static float heaviness(Weather weather, CloudShape.Cell cloud) {
        if (weather == Weather.STORM) {
            return 1;
        }
        if (cloud == null) {
            return 0.25f;
        }
        double inside = (cloud.weight() - CloudShape.RAINING) / (CloudShape.STORMY - CloudShape.RAINING);
        return (float) Math.clamp(inside, 0.0, 1.0) * 0.5f;
    }

    // Chuva, neve ou nada, igual ao que o servidor usa para regar e cobrir de neve
    private static int precipitation(ClientLevel level, BlockPos pos, Weather weather) {
        if (!weather.isWet()) {
            return NONE;
        }
        if (level.getPrecipitationAt(pos) == Biome.Precipitation.NONE) {
            return NONE; // deserto, ou chunk ainda não carregado
        }
        return SeasonClimateManager.isColdEnoughToSnow(level, pos) ? SNOW : RAIN;
    }
}
