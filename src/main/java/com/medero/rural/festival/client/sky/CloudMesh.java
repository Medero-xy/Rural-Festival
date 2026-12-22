package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.climate.CloudShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Todas as nuvens e a chuva ao redor do jogador. Perto os blocos têm 12 de largura, como no
 * Minecraft; longe eles ficam maiores, para o jogo continuar leve.
 * As posições são relativas a originX/originZ.
 */
public record CloudMesh(CloudShape shape, double originX, double originZ, List<Box> boxes, List<Slice> rain) {

    public static final int REACH = 2016;
    public static final int FAST_REACH = 768; // opção "Nuvens: Rápidas"
    public static final int RAIN_REACH = 1344;

    private static final int[] SIZES = {12, 24, 48};
    private static final int[] REACHES = {384, FAST_REACH, REACH};
    private static final int GRID = 96; // tamanho do maior bloco (o da chuva de longe)
    private static final int RAIN_OFFSET = 6; // a chuva passa no meio dos blocos, para não piscar com os lados deles

    // Do sol à tempestade: branco, cinza e quase preto
    private static final float[] WHITE = {1.0f, 1.0f, 1.0f};
    private static final float[] GRAY = {0.58f, 0.62f, 0.68f};
    private static final float[] DARK = {0.22f, 0.25f, 0.30f};

    /** Um bloco de nuvem. north, south, west e east são as nuvens vizinhas (null se não tem). */
    public record Box(float x, float z, float size, CloudShape.Cell cell, float red, float green, float blue,
                      CloudShape.Cell north, CloudShape.Cell south, CloudShape.Cell west, CloudShape.Cell east) {
    }

    /**
     * Uma fatia vertical da chuva, de (x1, z1) a (x2, z2). Muitas fatias juntas parecem um volume.
     * strength1 e strength2 são a força da chuva em cada ponta, então a borda some aos poucos.
     */
    public record Slice(float x1, float z1, float x2, float z2, float top, float strength1, float strength2) {
    }

    public static CloudMesh build(CloudShape shape, double centerX, double centerZ) {
        // Preso a uma grade fixa, para as nuvens não mudarem de forma quando o jogador anda
        double originX = Math.floor(centerX / GRID) * GRID;
        double originZ = Math.floor(centerZ / GRID) * GRID;

        List<Box> boxes = new ArrayList<>();
        for (int ring = 0; ring < SIZES.length; ring++) {
            addRing(boxes, shape, originX, originZ, SIZES[ring], REACHES[ring], ring == 0 ? 0 : REACHES[ring - 1]);
        }
        // De longe para perto, porque as nuvens são um pouco transparentes
        float playerX = (float) (centerX - originX), playerZ = (float) (centerZ - originZ);
        boxes.sort(Comparator.comparingDouble(box ->
                -Math.hypot(box.x() + box.size() / 2 - playerX, box.z() + box.size() / 2 - playerZ)));

        List<Slice> rain = new ArrayList<>();
        addRain(rain, shape, originX, originZ, 48, FAST_REACH, 0);
        addRain(rain, shape, originX, originZ, 96, RAIN_REACH, FAST_REACH);

        return new CloudMesh(shape, originX, originZ, boxes, rain);
    }

    private static void addRing(List<Box> boxes, CloudShape shape, double originX, double originZ, int size, int reach, int hole) {
        int cells = 2 * reach / size + 2; // uma célula a mais de cada lado, só para conhecer os vizinhos
        CloudShape.Cell[][] grid = new CloudShape.Cell[cells][cells];
        for (int i = 0; i < cells; i++) {
            for (int j = 0; j < cells; j++) {
                double x = (i - 0.5) * size - reach;
                double z = (j - 0.5) * size - reach;
                if (Math.max(Math.abs(x), Math.abs(z)) > hole - size) {
                    grid[i][j] = shape.cell(originX + x, originZ + z, size);
                }
            }
        }

        for (int i = 1; i < cells - 1; i++) {
            for (int j = 1; j < cells - 1; j++) {
                CloudShape.Cell cell = grid[i][j];
                double x = (i - 0.5) * size - reach;
                double z = (j - 0.5) * size - reach;
                if (cell == null || Math.max(Math.abs(x), Math.abs(z)) < hole || Math.hypot(x, z) > REACH) {
                    continue;
                }
                float shade = 0.95f + 0.05f * ((cell.top() / 4) % 3) / 2; // quebra o visual de placa lisa
                boxes.add(new Box((float) (x - size / 2.0), (float) (z - size / 2.0), size, cell,
                        color(cell.weight(), 0) * shade, color(cell.weight(), 1) * shade, color(cell.weight(), 2) * shade,
                        grid[i][j - 1], grid[i][j + 1], grid[i - 1][j], grid[i + 1][j]));
            }
        }
    }

    private static void addRain(List<Slice> rain, CloudShape shape, double originX, double originZ, int size, int reach, int hole) {
        int points = 2 * reach / size + 1;
        float[][] strength = new float[points][points];
        for (int i = 0; i < points; i++) {
            for (int j = 0; j < points; j++) {
                double weight = shape.weight(originX + i * size - reach + RAIN_OFFSET, originZ + j * size - reach + RAIN_OFFSET);
                strength[i][j] = (float) Math.clamp((weight - CloudShape.RAINING + 0.04) / 0.10, 0.0, 1.0) * size / 48;
            }
        }

        for (int i = 0; i < points; i++) {
            for (int j = 0; j < points; j++) {
                if (i + 1 < points) addSlice(rain, shape, originX, originZ, strength, i, j, i + 1, j, size, reach, hole);
                if (j + 1 < points) addSlice(rain, shape, originX, originZ, strength, i, j, i, j + 1, size, reach, hole);
            }
        }
    }

    private static void addSlice(List<Slice> rain, CloudShape shape, double originX, double originZ, float[][] strength,
                                 int i1, int j1, int i2, int j2, int size, int reach, int hole) {
        float x1 = i1 * size - reach + RAIN_OFFSET, z1 = j1 * size - reach + RAIN_OFFSET;
        float x2 = i2 * size - reach + RAIN_OFFSET, z2 = j2 * size - reach + RAIN_OFFSET;
        double middleX = (x1 + x2) / 2, middleZ = (z1 + z2) / 2;
        float strength1 = strength[i1][j1], strength2 = strength[i2][j2];
        if (strength1 + strength2 == 0 || Math.max(Math.abs(middleX), Math.abs(middleZ)) < hole) {
            return;
        }
        CloudShape.Cell cloud = shape.cell(originX + middleX, originZ + middleZ, size);
        float top = cloud == null ? 192 : cloud.bottom() + 8;
        rain.add(new Slice(x1, z1, x2, z2, top, strength1, strength2));
    }

    /** A nuvem desenhada nesta posição (coordenadas que andam com o vento), ou null. */
    public CloudShape.Cell cellAt(double x, double z) {
        double centerX = Math.floor(x / SIZES[0]) * SIZES[0] + SIZES[0] / 2.0;
        double centerZ = Math.floor(z / SIZES[0]) * SIZES[0] + SIZES[0] / 2.0;
        return shape.cell(centerX, centerZ, SIZES[0]);
    }

    static float color(float weight, int channel) {
        return weight < CloudShape.RAINING
                ? mix(WHITE[channel], GRAY[channel], weight / (float) CloudShape.RAINING)
                : mix(GRAY[channel], DARK[channel], (weight - (float) CloudShape.RAINING) / (1 - (float) CloudShape.RAINING));
    }

    private static float mix(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
