package com.medero.rural.festival.client.ambiente;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Pegadas na neve e na areia, de quem está no {@link Movers}. Cada pegada é um desenho de poucos
 * pixels deitado no chão, sempre na grade de 1/16 de bloco, como os pixels das texturas: uma marca
 * redonda de 4x4 para quase todos e o pezinho de ave (3x3), virado para onde a galinha anda.
 * Somem aos poucos, mais rápido com chuva ou neve caindo em cima.
 */
public final class Footprints {

    // nature.png: 64x64, quadrados de 8 pixels
    private static final float SHEET = 64;
    private static final int ROUND = 32, BIRD = 38;           // os quadrados do desenho
    private static final int ROUND_SIZE = 4, BIRD_SIZE = 3;   // em pixels

    public static final int SNOW = 1, SAND = 2, RED_SAND = 3;

    private static final int MAX = 600, MEDIUM_LIMIT = 300, LOW_LIMIT = 150;
    private static final int SNOW_LIFE = 1200, SAND_LIFE = 600;   // ticks
    private static final int FALLING_SPEED = 4;                    // chuva ou neve caindo: some 4x mais rápido
    private static final int CHECK_INTERVAL = 40;                  // de quanto em quanto tempo vê se o chão mudou
    private static final double LIFT = 0.003;                      // um pouco acima do chão
    private static final float DRAW_DISTANCE = 48;                 // mais longe que isso nem dá para ver

    // Pegada fresca: cor e transparência (a cor do pixel é multiplicada pelo chão embaixo)
    private static final int SNOW_PRINT = 0x8EA0C0, SAND_PRINT = 0x8A6E46, RED_SAND_PRINT = 0x8E4A20;
    private static final float SNOW_ALPHA = 0.5f, SAND_ALPHA = 0.42f;
    // Cor do pó que levanta
    private static final int SNOW_POWDER = 0xF2F6FF, SAND_POWDER = 0xD9C38C, RED_SAND_POWDER = 0xC0662E;

    /** Quem solta o pó (as partículas da natureza). */
    public interface Powder {
        void spawn(double x, double y, double z, float pushX, float pushZ, int color, int amount, int light);
    }

    /** Está chovendo ou nevando em cima dessa coluna agora? */
    public interface Falling {
        boolean at(int blockX, int blockZ);
    }

    final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX];
    final byte[] sprite = new byte[MAX], pixels = new byte[MAX], turn = new byte[MAX];
    final int[] color = new int[MAX], age = new int[MAX], life = new int[MAX], light = new int[MAX], surface = new int[MAX];
    final float[] alpha = new float[MAX];
    int count;
    private int limit = MAX;

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private int foundSurface;   // o que surfaceAt achou por último

    public void clear() {
        count = 0;
    }

    public int count() {
        return count;
    }

    /**
     * Envelhece as pegadas e põe as novas dos passos deste tick. place = falso só envelhece
     * (opção desligada ou partículas "Mínimas").
     */
    public void tick(ClientLevel level, float detail, boolean place, Falling falling, Powder powder) {
        tick(level, detail, place, false, falling, powder);
    }

    /** snowTrails: na neve quem deixa trilha ({@link SnowTrails}) não deixa pegada, só o pó. */
    public void tick(ClientLevel level, float detail, boolean place, boolean snowTrails, Falling falling, Powder powder) {
        limit = detail >= 1 ? MAX : detail >= 0.5f ? MEDIUM_LIMIT : LOW_LIMIT;
        int kept = 0;
        for (int i = 0; i < count; i++) {
            int speed = falling.at((int) Math.floor(x[i]), (int) Math.floor(z[i])) ? FALLING_SPEED : 1;
            age[i] += speed;
            if (age[i] >= life[i]) {
                continue;
            }
            // De vez em quando: o chão ainda está lá, do mesmo jeito? (derreteu, cavaram, nevou mais)
            if (age[i] % CHECK_INTERVAL < speed && !stillThere(level, i)) {
                continue;
            }
            if (kept != i) {
                copy(i, kept);
            }
            kept++;
        }
        // Baixou a qualidade: ficam as mais novas
        if (kept > limit) {
            int drop = kept - limit;
            for (int i = 0; i < limit; i++) {
                copy(i + drop, i);
            }
            kept = limit;
        }
        count = kept;
        if (!place) {
            return;
        }
        for (int s = 0; s < Movers.steps; s++) {
            stepOn(level, Movers.stepMover[s], Movers.stepSide[s], Movers.stepImpact[s], detail, snowTrails, powder);
        }
    }

    private void stepOn(ClientLevel level, int m, int side, float impact, float detail, boolean snowTrails, Powder powder) {
        byte kind = Movers.print[m];
        if (kind == Movers.NO_PRINT) {
            return;
        }
        float speed = Movers.speed[m];
        float dirX = speed > 0.001f ? Movers.vx[m] / speed : 0, dirZ = speed > 0.001f ? Movers.vz[m] / speed : 1;
        // Cada pé um pouco para o lado
        double offset = side * Movers.width[m] * 0.2;
        double px = Movers.x[m] - dirZ * offset, pz = Movers.z[m] + dirX * offset;
        double top = surfaceAt(level, px, Movers.y[m], pz);
        if (Double.isNaN(top)) {
            return;
        }
        int ground = foundSurface;
        pos.set(Math.floor(px), Math.floor(top + 0.01), Math.floor(pz));
        int lightCoords = LightCoordsUtil.getLightCoords(level, pos);

        // Pó: um pouco andando, mais correndo, bastante caindo de cima
        int amount = impact > 0 ? Math.min(12, 3 + Math.round(impact * 2)) : Movers.sprinting[m] ? 4 : 2;
        powder.spawn(px, top, pz, Movers.vx[m], Movers.vz[m], powderColor(ground), amount, lightCoords);
        if (impact > 0 && speed < 0.01f) {
            return; // só caiu parado: o pó já basta
        }
        if (snowTrails && ground == SNOW && kind != Movers.BIRD) {
            return; // na neve fica a trilha no lugar da pegada
        }
        place(px, top, pz, dirX, dirZ, kind, ground, lightCoords);
    }

    private void place(double px, double top, double pz, float dirX, float dirZ, byte kind, int ground,
                       int lightCoords) {
        boolean bird = kind == Movers.BIRD;
        int cell = bird ? BIRD : ROUND;
        int size = bird ? BIRD_SIZE : ROUND_SIZE;
        // O pezinho de ave aponta para onde ela anda, de 90 em 90 graus (o desenho aponta para o
        // norte, -z, quando "turn" é 0). A redonda fica sempre igual: a sombra dela cai sempre do mesmo lado.
        int turnSteps = 0;
        if (bird) {
            double angle = Math.atan2(dirZ, dirX) + Math.PI / 2;
            turnSteps = Math.floorMod((int) Math.round(angle / (Math.PI / 2)), 4);
        }

        int i;
        if (count < limit) {
            i = count++;
        } else {
            i = oldest(); // cheio: a mais velha dá lugar
        }
        x[i] = snap(px, size);
        z[i] = snap(pz, size);
        y[i] = top + LIFT;
        sprite[i] = (byte) cell;
        pixels[i] = (byte) size;
        turn[i] = (byte) turnSteps;
        surface[i] = ground;
        color[i] = ground == SNOW ? SNOW_PRINT : ground == SAND ? SAND_PRINT : RED_SAND_PRINT;
        alpha[i] = ground == SNOW ? SNOW_ALPHA : SAND_ALPHA;
        age[i] = 0;
        life[i] = ground == SNOW ? SNOW_LIFE : SAND_LIFE;
        light[i] = lightCoords;
    }

    private int oldest() {
        int best = 0;
        for (int i = 1; i < count; i++) {
            if (age[i] > age[best]) {
                best = i;
            }
        }
        return best;
    }

    // Centro na grade: desenho ímpar no meio do pixel, par na linha entre pixels
    static double snap(double v, int size) {
        return size % 2 == 1 ? (Math.floor(v * 16) + 0.5) / 16 : Math.round(v * 16) / 16.0;
    }

    /**
     * Altura de cima da neve ou areia embaixo dos pés, ou NaN se não for neve nem areia.
     * Uma camada de neve fica no bloco dos pés (o pé afunda nela); a areia fica no bloco de baixo.
     */
    double surfaceAt(ClientLevel level, double px, double py, double pz) {
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        pos.set(bx, (int) Math.floor(py), bz);
        BlockState here = level.getBlockState(pos);
        if (here.getBlock() == Blocks.SNOW) {
            foundSurface = SNOW;
            return top(level, here);
        }
        pos.set(bx, (int) Math.floor(py - 0.05), bz);
        BlockState below = level.getBlockState(pos);
        Block block = below.getBlock();
        if (block == Blocks.SNOW || block == Blocks.SNOW_BLOCK || block == Blocks.POWDER_SNOW) {
            foundSurface = SNOW;
        } else if (block == Blocks.SAND || block == Blocks.SUSPICIOUS_SAND) {
            foundSurface = SAND;
        } else if (block == Blocks.RED_SAND) {
            foundSurface = RED_SAND;
        } else {
            return Double.NaN;
        }
        return top(level, below);
    }

    private double top(ClientLevel level, BlockState state) {
        VoxelShape shape = state.getShape(level, pos);
        return shape.isEmpty() ? pos.getY() + 1 : pos.getY() + shape.max(Direction.Axis.Y);
    }

    // A neve ou areia embaixo da pegada continua igual?
    private boolean stillThere(ClientLevel level, int i) {
        double top = surfaceAt(level, x[i], y[i] - LIFT, z[i]);
        return !Double.isNaN(top) && foundSurface == surface[i] && Math.abs(top + LIFT - y[i]) < 0.01;
    }

    private static int powderColor(int ground) {
        return ground == SNOW ? SNOW_POWDER : ground == SAND ? SAND_POWDER : RED_SAND_POWDER;
    }

    private void copy(int from, int to) {
        x[to] = x[from];
        y[to] = y[from];
        z[to] = z[from];
        sprite[to] = sprite[from];
        pixels[to] = pixels[from];
        turn[to] = turn[from];
        color[to] = color[from];
        alpha[to] = alpha[from];
        age[to] = age[from];
        life[to] = life[from];
        light[to] = light[from];
        surface[to] = surface[from];
    }

    // ------------------ DESENHAR ------------------

    /** Quem recebe os vértices (os mesmos quadrados das partículas). */
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, int color, int light);
    }

    private final float[] us = new float[4], vs = new float[4], cu = new float[4], cv = new float[4];

    public void draw(Sink sink, double camX, double camY, double camZ, float forwardX, float forwardY, float forwardZ) {
        for (int i = 0; i < count; i++) {
            float px = (float) (x[i] - camX), py = (float) (y[i] - camY), pz = (float) (z[i] - camZ);
            if (px * forwardX + py * forwardY + pz * forwardZ < -1 || px * px + pz * pz > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue; // atrás da câmera ou longe demais para ver
            }
            // Some nos últimos 30% da vida
            float left = (life[i] - age[i]) / (life[i] * 0.3f);
            float a = alpha[i] * Math.min(1, left);
            if (a < 0.02f) {
                continue;
            }
            int argb = (int) (a * 255) << 24 | color[i];
            int cell = sprite[i], size = pixels[i];
            float u0 = (cell % 8) * 8 / SHEET, v0 = (cell / 8) * 8 / SHEET;
            float u1 = u0 + size / SHEET, v1 = v0 + size / SHEET;
            // Cantos do desenho em cima-esq, cima-dir, baixo-dir, baixo-esq, girados de 90 em 90
            cu[0] = u0;
            cu[1] = u1;
            cu[2] = u1;
            cu[3] = u0;
            cv[0] = v0;
            cv[1] = v0;
            cv[2] = v1;
            cv[3] = v1;
            for (int c = 0; c < 4; c++) {
                int from = Math.floorMod(c - turn[i], 4);
                us[c] = cu[from];
                vs[c] = cv[from];
            }
            float half = size / 32f;
            float x0 = px - half, x1 = px + half, z0 = pz - half, z1 = pz + half;
            // Noroeste, sudoeste, sudeste, nordeste: virado para cima (o desenho tira o lado de trás,
            // e pegada só se vê de cima)
            sink.vertex(x0, py, z0, us[0], vs[0], argb, light[i]);
            sink.vertex(x0, py, z1, us[3], vs[3], argb, light[i]);
            sink.vertex(x1, py, z1, us[2], vs[2], argb, light[i]);
            sink.vertex(x1, py, z0, us[1], vs[1], argb, light[i]);
        }
    }
}
