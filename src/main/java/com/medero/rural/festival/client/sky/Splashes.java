package com.medero.rural.festival.client.sky;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Random;

/**
 * Os respingos e as ondinhas da chuva no chão e na água, com as texturas do pacote de partículas
 * do Medero. O comportamento segue o que ele fez no Polytone (rain.json e rain_ripple.json).
 */
final class Splashes {

    static final int SPLASH_LIFE = 20, RIPPLE_LIFE = 10;
    private static final int MAX = 1200;
    private static final float SPLASH_SIZE = 0.2f, RIPPLE_SIZE = 0.3125f;
    private static final float SPLASH_ALPHA = 0.15f, RIPPLE_ALPHA = 0.15f;

    // Posição na folha rain_splashes.png (96x24): ondinhas em cima, respingos embaixo
    private static final float SHEET_WIDTH = 96, SHEET_HEIGHT = 24;

    final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX];
    final int[] age = new int[MAX], sprite = new int[MAX], light = new int[MAX];
    final boolean[] ripple = new boolean[MAX];
    int count;

    private final Random random = new Random();

    void tick() {
        int kept = 0;
        for (int i = 0; i < count; i++) {
            if (++age[i] < (ripple[i] ? RIPPLE_LIFE : SPLASH_LIFE)) {
                copy(i, kept++);
            }
        }
        count = kept;
    }

    /** Respingos em colunas sorteadas onde está chovendo. */
    void spawn(ClientLevel level, NearbyWeather columns, double camY, int attempts, int radius) {
        for (int n = 0; n < attempts && count < MAX - 2; n++) {
            int dx = random.nextInt(radius * 2 + 1) - radius, dz = random.nextInt(radius * 2 + 1) - radius;
            int i = NearbyWeather.index(dx, dz);
            int ground = columns.ground[i];
            if (columns.kind[i] != NearbyWeather.RAIN || Math.abs(ground - camY) > 16) {
                continue;
            }
            if (random.nextFloat() >= RainDrawer.columnsShown(columns.heavy[i])) {
                continue; // na chuva comum respinga menos
            }
            BlockPos pos = new BlockPos(columns.centerX + dx, ground - 1, columns.centerZ + dz);
            double surface = surface(level, pos);
            if (Double.isNaN(surface)) {
                continue;
            }
            double px = pos.getX() + random.nextDouble(), pz = pos.getZ() + random.nextDouble();
            add(px, surface, pz, random.nextInt(4), false, columns.light[i]);
            if (surface - Math.floor(surface) == 0 || isWater(level, pos)) {
                add(px, surface + 0.01, pz, 0, true, columns.light[i]); // ondinha só em superfície lisa
            }
        }
    }

    // Altura do topo do bloco (ou da água), ou NaN se não dá para respingar ali
    private static double surface(ClientLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.isEmpty()) {
            return pos.getY() + fluid.getOwnHeight();
        }
        BlockState state = level.getBlockState(pos);
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            return Double.NaN;
        }
        double top = shape.max(Direction.Axis.Y);
        return top >= 0.9 ? pos.getY() + top : Double.NaN;
    }

    private static boolean isWater(ClientLevel level, BlockPos pos) {
        return !level.getFluidState(pos).isEmpty();
    }

    private void add(double px, double py, double pz, int frame, boolean isRipple, int lightCoords) {
        x[count] = px;
        y[count] = py;
        z[count] = pz;
        age[count] = 0;
        sprite[count] = frame;
        ripple[count] = isRipple;
        light[count] = lightCoords;
        count++;
    }

    private void copy(int from, int to) {
        x[to] = x[from];
        y[to] = y[from];
        z[to] = z[from];
        age[to] = age[from];
        sprite[to] = sprite[from];
        ripple[to] = ripple[from];
        light[to] = light[from];
    }

    // ------------------ DESENHO ------------------

    void draw(RainDrawer.Sink sink, double camX, double camY, double camZ, float partialTick) {
        for (int i = 0; i < count; i++) {
            float time = age[i] + partialTick;
            float rx = (float) (x[i] - camX), ry = (float) (y[i] - camY), rz = (float) (z[i] - camZ);
            if (ripple[i]) {
                int frame = Math.min(7, (int) (time * 8 / RIPPLE_LIFE));
                float alpha = RIPPLE_ALPHA * Math.min(time / 4, 1) * (1 - Math.max(0, (time - 4) / 6));
                flat(sink, rx, ry, rz, RIPPLE_SIZE, frame * 12 + 1, 1, 10, alpha, light[i]);
            } else {
                // Um pulinho e depois afunda devagar, como no Polytone
                float rise = time >= 1 ? 0.07f : 0.07f * time;
                float alpha = SPLASH_ALPHA * Math.min(1, (SPLASH_LIFE - time) / 4);
                upright(sink, rx, ry + rise - 0.01f * time + SPLASH_SIZE, rz, SPLASH_SIZE,
                        sprite[i] * 12 + 2, 14, 8, alpha, light[i]);
            }
        }
    }

    // Deitada no chão
    private static void flat(RainDrawer.Sink sink, float x, float y, float z, float half,
                             int px, int py, int size, float alpha, int light) {
        float u0 = px / SHEET_WIDTH, u1 = (px + size) / SHEET_WIDTH, v0 = py / SHEET_HEIGHT, v1 = (py + size) / SHEET_HEIGHT;
        int color = RainDrawer.argb(alpha);
        sink.vertex(x - half, y, z - half, u0, v0, color, light);
        sink.vertex(x - half, y, z + half, u0, v1, color, light);
        sink.vertex(x + half, y, z + half, u1, v1, color, light);
        sink.vertex(x + half, y, z - half, u1, v0, color, light);
    }

    // Em pé, virada para a câmera
    private static void upright(RainDrawer.Sink sink, float x, float y, float z, float half,
                                int px, int py, int size, float alpha, int light) {
        float length = (float) Math.sqrt(x * x + z * z);
        float sideX = length < 0.001f ? half : -z / length * half, sideZ = length < 0.001f ? 0 : x / length * half;
        float u0 = px / SHEET_WIDTH, u1 = (px + size) / SHEET_WIDTH, v0 = py / SHEET_HEIGHT, v1 = (py + size) / SHEET_HEIGHT;
        int color = RainDrawer.argb(alpha);
        sink.vertex(x - sideX, y + half, z - sideZ, u0, v0, color, light);
        sink.vertex(x - sideX, y - half, z - sideZ, u0, v1, color, light);
        sink.vertex(x + sideX, y - half, z + sideZ, u1, v1, color, light);
        sink.vertex(x + sideX, y + half, z + sideZ, u1, v0, color, light);
    }
}
