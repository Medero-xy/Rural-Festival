package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.CloudShape;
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
                kind[i] = (byte) precipitation(level, pos, columnX, columnZ);
                if (kind[i] == NONE) {
                    continue;
                }
                light[i] = LightCoordsUtil.getLightCoords(level, pos);
                CloudShape.Cell cloud = mesh == null ? null
                        : mesh.cellAt(columnX + 0.5 - sky.driftX(time), columnZ + 0.5 - sky.driftZ(time));
                cloudBase[i] = cloud == null ? NO_CLOUD : cloud.bottom();
            }
        }
        ready = true;
    }

    // Chuva, neve ou nada, igual ao que o servidor usa para regar e cobrir de neve
    private static int precipitation(ClientLevel level, BlockPos pos, int x, int z) {
        if (!ClimateMap.at(level, x + 0.5, z + 0.5).isWet()) {
            return NONE;
        }
        if (level.getPrecipitationAt(pos) == Biome.Precipitation.NONE) {
            return NONE; // deserto, ou chunk ainda não carregado
        }
        return SeasonClimateManager.isColdEnoughToSnow(level, pos) ? SNOW : RAIN;
    }
}
