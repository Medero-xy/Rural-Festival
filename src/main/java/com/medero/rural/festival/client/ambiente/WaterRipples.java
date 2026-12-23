package com.medero.rural.festival.client.ambiente;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import java.util.Arrays;
import java.util.HashMap;

/**
 * Rastro na água: quem nada, anda na água ou passa de barco empurra a superfície, e as ondinhas se
 * espalham, se cruzam, batem na margem e voltam. É uma simulação pequena de ondas, um valor por
 * pixel (16x16 por bloco), só nos blocos de água onde alguém mexeu. Cada bloco vira um desenho na
 * {@link PixelAtlas}: crista mais clara, vale mais escuro, brilho do sol e espuma onde a água sobe muito.
 */
public final class WaterRipples {

    static final int MAX = 256, MEDIUM_LIMIT = 128, LOW_LIMIT = 64;
    private static final int CELLS = 256;
    private static final int SUBSTEPS = 2;
    private static final float SPEED = 0.25f;         // c² de cada passo (até 0,5 é estável)
    private static final float DAMPING = 0.986f;      // a onda perde força a cada passo
    private static final float LIMIT = 2.5f;          // a água não sobe nem desce mais que isso
    private static final float WAKE = 0.03f;          // onda maior que isso na borda acorda o bloco vizinho
    private static final float QUIET = 0.02f;         // menor que isso em tudo (já nem aparece): o bloco dorme
    private static final int QUIET_TICKS = 20, CHECK_INTERVAL = 40;
    private static final int YOUNG = 10;              // bloco que acabou de acordar não dá lugar para outro
    private static final double LIFT = 0.003;
    private static final float DRAW_DISTANCE = 48, FADE_START = 32;

    // Quanto cada um empurra a água, a cada passo: braçada (vai e volta) mais um empurrão para frente
    private static final float STROKE = 0.22f, STROKE_PUSH = 0.08f, SWIM_PACE = 0.075f;
    private static final float BOAT = 0.12f, BOAT_PACE = 0.12f;
    private static final float SPLASH = 0.8f, SPLASH_PER_BLOCK = 0.15f;

    final long[] key = new long[MAX];
    final int[] bx = new int[MAX], by = new int[MAX], bz = new int[MAX];
    final int[] slot = new int[MAX], light = new int[MAX], quiet = new int[MAX];
    final float[] surface = new float[MAX];
    final boolean[] openSide = new boolean[MAX * 4];   // norte, sul, oeste, leste: tem água do lado?
    final boolean[] pushed = new boolean[MAX];
    final float[] energy = new float[MAX];             // a maior onda do bloco no último tick
    final boolean[] blank = new boolean[MAX];          // o desenho está vazio (água calma)
    final long[] born = new long[MAX];
    final float[] a = new float[MAX * CELLS], b = new float[MAX * CELLS];
    private final int[] side = new int[MAX * 4];        // o bloco vizinho com onda (ou -1)
    private boolean flip;                               // falso: "a" é agora e "b" é antes
    int count;
    private int limit = MAX;
    private final HashMap<Long, Integer> index = new HashMap<>();

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private ClientLevel level;
    private PixelAtlas atlas;
    private float lightX = -0.7f, lightZ = -0.7f;
    private boolean glints;
    private long time;
    private final int[] wakeX = new int[MAX * 4], wakeY = new int[MAX * 4], wakeZ = new int[MAX * 4];

    private static final int NORTH = 0, SOUTH = 1, WEST = 2, EAST = 3;

    public int count() {
        return count;
    }

    public void clear(PixelAtlas pixels) {
        for (int t = 0; t < count; t++) {
            pixels.give(slot[t]);
        }
        count = 0;
        index.clear();
    }

    /**
     * Um tick: quem está na água empurra, as ondas andam e os blocos mudados são redesenhados.
     * lightX/lightZ: de que lado vem a luz (do sol ou da lua); sunGlints: o sol está brilhando.
     */
    public void tick(ClientLevel world, PixelAtlas pixels, float detail, boolean enabled, double camX, double camZ,
                     float lightFromX, float lightFromZ, boolean sunGlints, long gameTime) {
        level = world;
        atlas = pixels;
        time = gameTime;
        limit = detail >= 1 ? MAX : detail >= 0.5f ? MEDIUM_LIMIT : LOW_LIMIT;
        float length = (float) Math.sqrt(lightFromX * lightFromX + lightFromZ * lightFromZ);
        lightX = length > 0.001f ? lightFromX / length : -0.7f;
        lightZ = length > 0.001f ? lightFromZ / length : -0.7f;
        glints = sunGlints;
        Arrays.fill(pushed, 0, count, false);

        // Longe demais para ver, a água mudou ou a qualidade baixou: o bloco sai
        double far = DRAW_DISTANCE + 8;
        for (int t = count - 1; t >= 0; t--) {
            double dx = bx[t] + 0.5 - camX, dz = bz[t] + 0.5 - camZ;
            boolean gone = dx * dx + dz * dz > far * far;
            if (!gone && (gameTime + t) % CHECK_INTERVAL == 0) {
                float now = surfaceAt(bx[t], by[t], bz[t]);
                gone = Float.isNaN(now) || Math.abs(now - surface[t]) > 0.01f;
                if (!gone) {
                    checkSides(t);
                    pos.set(bx[t], by[t] + 1, bz[t]);
                    light[t] = LightCoordsUtil.getLightCoords(level, pos);
                }
            }
            if (gone || !enabled) {
                remove(t);
            }
        }
        while (count > limit) {
            remove(count - 1);
        }
        for (int step = 0; step < SUBSTEPS; step++) {
            if (enabled) {
                sources(gameTime, step);
            }
            if (count > 0) {
                findSides();
                step();
            }
        }
        if (count > 0) {
            wakeAndSleep();
            for (int t = 0; t < count; t++) {
                paint(t);
            }
        }
        level = null;
    }

    // ------------------ QUEM EMPURRA ------------------

    // Um pedaço do tick (step de SUBSTEPS): cada um empurra a água onde estava naquele pedaço
    private void sources(long gameTime, int step) {
        double back = (double) (SUBSTEPS - 1 - step) / SUBSTEPS;
        for (int m = 0; m < Movers.count; m++) {
            boolean isBoat = Movers.boat[m];
            if (!isBoat && !Movers.inWater[m]) {
                continue;
            }
            double x = Movers.x[m] - Movers.vx[m] * back, y = Movers.y[m], z = Movers.z[m] - Movers.vz[m] * back;
            int column = surfaceBlock((int) Math.floor(x), (int) Math.floor(z),
                    (int) Math.floor(y + (isBoat ? 0.5 : Math.min(Movers.height[m], 1.8))), (int) Math.floor(y) - 1);
            if (column == Integer.MIN_VALUE) {
                continue;
            }
            float speed = Movers.speed[m];
            float width = Movers.width[m];
            if (step == 0 && Movers.splash[m] >= 1) {
                // Caiu na água: um anel grande
                push(x, z, column, Math.max(3, width * 12), SPLASH + SPLASH_PER_BLOCK * Math.min(8, Movers.splash[m]));
            }
            if (isBoat) {
                if (speed > 0.01f) {
                    push(x, z, column, Math.max(3, width * 3.6f), BOAT * Math.min(2, speed / BOAT_PACE));
                }
            } else {
                // Braçadas: a água vai e volta (é isso que faz os anéis); parado ainda mexe um pouco
                float pace = Math.min(1.5f, Math.max(0.25f, speed / SWIM_PACE));
                float amount = (STROKE * (float) Math.sin(gameTime * 1.3 + step + m * 0.7) + STROKE_PUSH) * pace;
                push(x, z, column, Math.max(2, Math.min(8, width * 5)), amount);
            }
        }
    }

    // A superfície da água na coluna (x, z), procurando de "from" até "to" para baixo; o y do bloco ou MIN_VALUE
    private int surfaceBlock(int x, int z, int from, int to) {
        for (int y = from; y >= to; y--) {
            if (!Float.isNaN(surfaceAt(x, y, z))) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Altura da superfície se o bloco é água parada com ar em cima, ou NaN. */
    float surfaceAt(int x, int y, int z) {
        pos.set(x, y, z);
        FluidState fluid = level.getFluidState(pos);
        if (fluid.isEmpty() || !fluid.is(FluidTags.WATER) || !fluid.isSource()) {
            return Float.NaN;
        }
        BlockState state = level.getBlockState(pos);
        // Água de verdade, ou planta de água (alga, capim); escada e laje alagadas não
        if (state.getBlock() != Blocks.WATER && !state.getCollisionShape(level, pos).isEmpty()) {
            return Float.NaN;
        }
        pos.set(x, y + 1, z);
        if (!level.getFluidState(pos).isEmpty()) {
            return Float.NaN;
        }
        return y + fluid.getOwnHeight();
    }

    // Empurra a água num círculo (raio em pixels), mais no meio
    private void push(double cx, double cz, int y, float radius, float amount) {
        float[] now = flip ? b : a;
        double px = cx * 16, pz = cz * 16;
        int x0 = (int) Math.floor(px - radius), x1 = (int) Math.floor(px + radius);
        int z0 = (int) Math.floor(pz - radius), z1 = (int) Math.floor(pz + radius);
        int lastX = Integer.MIN_VALUE, lastZ = 0, t = -1;
        for (int iz = z0; iz <= z1; iz++) {
            for (int ix = x0; ix <= x1; ix++) {
                double dx = ix + 0.5 - px, dz = iz + 0.5 - pz;
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d >= radius) {
                    continue;
                }
                int tileX = Math.floorDiv(ix, 16), tileZ = Math.floorDiv(iz, 16);
                if (tileX != lastX || tileZ != lastZ) {
                    t = tile(tileX, y, tileZ);
                    lastX = tileX;
                    lastZ = tileZ;
                    now = flip ? b : a;
                }
                if (t < 0) {
                    continue;
                }
                int i = t * CELLS + (iz & 15) * 16 + (ix & 15);
                now[i] = Math.max(-LIMIT, Math.min(LIMIT, now[i] + amount * (float) (1 - d / radius)));
                pushed[t] = true;
            }
        }
    }

    // O bloco com onda, ou acorda um novo se for superfície de água; -1 se não der
    private int tile(int x, int y, int z) {
        long k = SnowTrails.pack(x, y, z);
        Integer found = index.get(k);
        if (found != null) {
            return found;
        }
        float top = surfaceAt(x, y, z);
        if (Float.isNaN(top)) {
            return -1;
        }
        // Cheio: o rastro mais velho e fraco dá lugar ao novo (senão a onda fica presa onde já tem bloco)
        if (count >= limit && !evictWeakest()) {
            return -1;
        }
        int s = atlas.take();
        if (s < 0 && (!evictWeakest() || (s = atlas.take()) < 0)) {
            return -1;
        }
        int t = count++;
        key[t] = k;
        bx[t] = x;
        by[t] = y;
        bz[t] = z;
        surface[t] = top;
        slot[t] = s;
        quiet[t] = 0;
        pushed[t] = false;
        energy[t] = 0;
        born[t] = time;
        blank[t] = false;
        Arrays.fill(a, t * CELLS, t * CELLS + CELLS, 0);
        Arrays.fill(b, t * CELLS, t * CELLS + CELLS, 0);
        checkSides(t);
        pos.set(x, y + 1, z);
        light[t] = LightCoordsUtil.getLightCoords(level, pos);
        index.put(k, t);
        return t;
    }

    // Tira o bloco com a onda mais fraca (fora os que alguém empurra agora e os que acabaram de acordar)
    private boolean evictWeakest() {
        int weakest = -1;
        for (int t = 0; t < count; t++) {
            if (pushed[t] || time - born[t] < YOUNG) {
                continue;
            }
            if (weakest < 0 || energy[t] < energy[weakest]) {
                weakest = t;
            }
        }
        if (weakest < 0) {
            return false;
        }
        remove(weakest);
        return true;
    }

    private void checkSides(int t) {
        openSide[t * 4 + NORTH] = !Float.isNaN(surfaceAt(bx[t], by[t], bz[t] - 1));
        openSide[t * 4 + SOUTH] = !Float.isNaN(surfaceAt(bx[t], by[t], bz[t] + 1));
        openSide[t * 4 + WEST] = !Float.isNaN(surfaceAt(bx[t] - 1, by[t], bz[t]));
        openSide[t * 4 + EAST] = !Float.isNaN(surfaceAt(bx[t] + 1, by[t], bz[t]));
    }

    private void remove(int t) {
        atlas.give(slot[t]);
        index.remove(key[t]);
        int last = --count;
        if (t != last) {
            key[t] = key[last];
            bx[t] = bx[last];
            by[t] = by[last];
            bz[t] = bz[last];
            surface[t] = surface[last];
            slot[t] = slot[last];
            light[t] = light[last];
            quiet[t] = quiet[last];
            pushed[t] = pushed[last];
            energy[t] = energy[last];
            born[t] = born[last];
            blank[t] = blank[last];
            System.arraycopy(openSide, last * 4, openSide, t * 4, 4);
            System.arraycopy(a, last * CELLS, a, t * CELLS, CELLS);
            System.arraycopy(b, last * CELLS, b, t * CELLS, CELLS);
            index.put(key[t], t);
        }
    }

    // ------------------ AS ONDAS ANDAM ------------------

    private void findSides() {
        for (int t = 0; t < count; t++) {
            side[t * 4 + NORTH] = find(bx[t], by[t], bz[t] - 1);
            side[t * 4 + SOUTH] = find(bx[t], by[t], bz[t] + 1);
            side[t * 4 + WEST] = find(bx[t] - 1, by[t], bz[t]);
            side[t * 4 + EAST] = find(bx[t] + 1, by[t], bz[t]);
        }
    }

    private int find(int x, int y, int z) {
        Integer found = index.get(SnowTrails.pack(x, y, z));
        return found == null ? -1 : found;
    }

    // Um passo da onda em todos os blocos ao mesmo tempo: o "antes" vira o "depois", e trocam
    private void step() {
        float[] now = flip ? b : a, before = flip ? a : b;
        for (int t = 0; t < count; t++) {
            int base = t * CELLS;
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int i = base + z * 16 + x;
                    float h = now[i];
                    float west = x > 0 ? now[i - 1] : beyond(now, t, WEST, z, h);
                    float east = x < 15 ? now[i + 1] : beyond(now, t, EAST, z, h);
                    float north = z > 0 ? now[i - 16] : beyond(now, t, NORTH, x, h);
                    float south = z < 15 ? now[i + 16] : beyond(now, t, SOUTH, x, h);
                    float next = (2 * h - before[i] + SPEED * (west + east + north + south - 4 * h)) * DAMPING;
                    before[i] = next > LIMIT ? LIMIT : next < -LIMIT ? -LIMIT : next;
                }
            }
        }
        flip = !flip;
    }

    // A altura logo depois da borda do bloco: do vizinho com onda, água calma (0) ou a margem (devolve a onda)
    private float beyond(float[] now, int t, int direction, int along, float own) {
        int n = side[t * 4 + direction];
        if (n >= 0) {
            int cell = switch (direction) {
                case NORTH -> 15 * 16 + along;
                case SOUTH -> along;
                case WEST -> along * 16 + 15;
                default -> along * 16;
            };
            return now[n * CELLS + cell];
        }
        return openSide[t * 4 + direction] ? 0 : own;
    }

    // Onda chegando na borda acorda o vizinho; bloco calmo há um tempo volta a dormir
    private void wakeAndSleep() {
        float[] now = flip ? b : a, before = flip ? a : b;
        int wakes = 0;
        for (int t = 0; t < count; t++) {
            float strongest = 0, change = 0;
            int base = t * CELLS;
            for (int i = 0; i < CELLS; i++) {
                strongest = Math.max(strongest, Math.abs(now[base + i]));
                change = Math.max(change, Math.abs(now[base + i] - before[base + i]));
            }
            energy[t] = strongest;
            if (strongest < QUIET && change < QUIET && !pushed[t]) {
                quiet[t]++;
            } else {
                quiet[t] = 0;
            }
            if (strongest < WAKE) {
                continue;
            }
            for (int direction = 0; direction < 4; direction++) {
                if (!openSide[t * 4 + direction] || side[t * 4 + direction] >= 0 || edge(now, t, direction) < WAKE) {
                    continue;
                }
                wakeX[wakes] = bx[t] + (direction == WEST ? -1 : direction == EAST ? 1 : 0);
                wakeY[wakes] = by[t];
                wakeZ[wakes] = bz[t] + (direction == NORTH ? -1 : direction == SOUTH ? 1 : 0);
                wakes++;
            }
        }
        for (int t = count - 1; t >= 0; t--) {
            if (quiet[t] >= QUIET_TICKS) {
                remove(t);
            }
        }
        // Acorda os vizinhos só agora, com a lista já arrumada (acordar pode tirar o bloco mais fraco)
        for (int w = 0; w < wakes; w++) {
            tile(wakeX[w], wakeY[w], wakeZ[w]);
        }
    }

    private float edge(float[] now, int t, int direction) {
        float strongest = 0;
        int base = t * CELLS;
        for (int k = 0; k < 16; k++) {
            int cell = switch (direction) {
                case NORTH -> k;
                case SOUTH -> 15 * 16 + k;
                case WEST -> k * 16;
                default -> k * 16 + 15;
            };
            strongest = Math.max(strongest, Math.abs(now[base + cell]));
        }
        return strongest;
    }

    // ------------------ DESENHO DO BLOCO ------------------

    private static final float LIT = 0.09f, GLINT = 0.30f, FOAM = 1.0f;

    private void paint(int t) {
        findSides(t);
        float[] now = flip ? b : a;
        int[] out = atlas.pixels();
        int base = PixelAtlas.offset(slot[t]), cells = t * CELLS;
        boolean empty = true;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = cells + z * 16 + x;
                float h = now[i];
                float west = x > 0 ? now[i - 1] : beyond(now, t, WEST, z, h);
                float east = x < 15 ? now[i + 1] : beyond(now, t, EAST, z, h);
                float north = z > 0 ? now[i - 16] : beyond(now, t, NORTH, x, h);
                float south = z < 15 ? now[i + 16] : beyond(now, t, SOUTH, x, h);
                // Quanto este pixel está virado para a luz
                float facing = -((east - west) * lightX + (south - north) * lightZ);
                int argb;
                if (Math.abs(h) > FOAM) {
                    argb = 0x8CF2F6FF;              // espuma
                } else if (glints && facing > GLINT) {
                    argb = 0xCCFFFFFF;              // brilho do sol
                } else if (facing > LIT) {
                    argb = 0x38FFFFFF;              // crista
                } else if (facing < -LIT) {
                    argb = 0x5914306E;              // vale
                } else {
                    argb = 0;
                }
                out[base + z * 16 + x] = argb;
                empty &= argb == 0;
            }
        }
        // Calma e já mandada vazia: não precisa mandar de novo
        if (!(empty && blank[t])) {
            atlas.markDirty(slot[t]);
        }
        blank[t] = empty;
    }

    // Os vizinhos podem ter mudado de lugar na lista (acordou ou dormiu alguém)
    private void findSides(int t) {
        side[t * 4 + NORTH] = find(bx[t], by[t], bz[t] - 1);
        side[t * 4 + SOUTH] = find(bx[t], by[t], bz[t] + 1);
        side[t * 4 + WEST] = find(bx[t] - 1, by[t], bz[t]);
        side[t * 4 + EAST] = find(bx[t] + 1, by[t], bz[t]);
    }

    // ------------------ DESENHAR ------------------

    public void draw(PixelAtlas.Sink sink, double camX, double camY, double camZ, float forwardX, float forwardY,
                     float forwardZ) {
        for (int t = 0; t < count; t++) {
            float px = (float) (bx[t] - camX), py = (float) (surface[t] + LIFT - camY), pz = (float) (bz[t] - camZ);
            float cx = px + 0.5f, cz = pz + 0.5f;
            float distance = (float) Math.sqrt(cx * cx + cz * cz);
            if (cx * forwardX + py * forwardY + cz * forwardZ < -1.5f || distance > DRAW_DISTANCE) {
                continue;
            }
            // De longe as ondinhas somem aos poucos (os pixels ficariam cintilando)
            float alpha = distance < FADE_START ? 1 : 1 - (distance - FADE_START) / (DRAW_DISTANCE - FADE_START);
            if (alpha < 0.02f) {
                continue;
            }
            PixelAtlas.flatTile(sink, px, py, pz, slot[t], (int) (alpha * 255) << 24 | 0xFFFFFF, light[t]);
        }
    }
}
