package com.medero.rural.festival.client.ambiente;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Random;

/**
 * Trilha funda na neve, no lugar das pegadas: quem anda na neve vai afundando os pixels por onde
 * passa (a perna arrasta e cada pé afunda um pouco mais para o lado dele). Cada bloco tocado guarda
 * quais dos seus 16x16 pixels afundaram e ganha um desenho na {@link PixelAtlas}: sombra de um lado,
 * parede clara do outro e a neve empurrada nas beiradas, como se a trilha fosse funda. Tudo na grade
 * de 1/16 de bloco. Cada pixel some 45 s depois da última vez que foi pisado (mais rápido com chuva
 * ou neve caindo em cima): pisar de novo só renova os pixels pisados, o resto continua sumindo.
 */
public final class SnowTrails {

    public static final int LIFE = 900;                          // 45 s
    private static final int FALLING_SPEED = 4;                  // chuva ou neve caindo: some 4x mais rápido
    static final int MAX = 600, MEDIUM_LIMIT = 300, LOW_LIMIT = 150;
    private static final int CHECK_INTERVAL = 40;
    private static final double LIFT = 0.003;                    // como as pegadas (as folhas deitadas ficam acima)
    private static final float DRAW_DISTANCE = 56, FAR_FADE = 40; // de longe vai sumindo (os pixels cintilariam)
    private static final float FADE = 0.3f;                      // some apagando nos últimos 30% da vida

    // Tamanho do que afunda, em relação à largura de quem anda
    private static final double DRAG = 0.30, STEP_ALONG = 0.45, STEP_ACROSS = 0.32, STEP_SIDE = 0.20;
    private static final double STEP_JITTER = 0.06;              // cada passo um pouco diferente
    private static final double SAMPLE = 1.0 / 32;               // de quanto em quanto o arrasto afunda

    final long[] key = new long[MAX];
    final int[] bx = new int[MAX], by = new int[MAX], bz = new int[MAX];
    final int[] slot = new int[MAX], age = new int[MAX], light = new int[MAX];
    final double[] top = new double[MAX];
    final long[] mask = new long[MAX * 4];                       // 256 pixels: afundou ou não
    final int[] born = new int[MAX * 256];                       // idade do bloco quando o pixel foi pisado
    final int[] newest = new int[MAX];                           // idade do bloco no último pixel pisado
    final int[] repaintAt = new int[MAX];                        // idade do bloco em que o desenho muda sozinho
    final boolean[] shade = new boolean[MAX];                    // precisa redesenhar
    final boolean[] painted = new boolean[MAX];                  // já foi desenhado alguma vez
    int count;
    private int limit = MAX;
    private final HashMap<Long, Integer> index = new HashMap<>();

    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final Random random = new Random(20261222L);
    private ClientLevel level;
    private PixelAtlas atlas;
    private int surfaceY;            // o bloco que snowTop/feetSurface acharam
    private double feetY;            // altura dos pés de quem está afundando agora
    private int cacheBx, cacheBz, cacheY = Integer.MIN_VALUE, cacheTile = -1;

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
     * Envelhece, afunda os pixels de quem anda na neve neste tick e redesenha o que mudou.
     * place = falso só envelhece (opção desligada).
     */
    public void tick(ClientLevel world, PixelAtlas pixels, float detail, boolean place, Footprints.Falling falling,
                     long gameTime) {
        level = world;
        atlas = pixels;
        cacheY = Integer.MIN_VALUE;
        limit = detail >= 1 ? MAX : detail >= 0.5f ? MEDIUM_LIMIT : LOW_LIMIT;
        // De trás para frente: quem sai dá o lugar para o último, que já foi visto
        for (int t = count - 1; t >= 0; t--) {
            age[t] += falling.at(bx[t], bz[t]) ? FALLING_SPEED : 1;
            if ((gameTime + t) % CHECK_INTERVAL == 0) {
                // A neve ainda está lá, na mesma altura? (derreteu, cavaram, nevou mais)
                double now = snowTop(bx[t], by[t], bz[t]);
                if (Double.isNaN(now) || Math.abs(now - top[t]) > 0.01) {
                    remove(t);
                    continue;
                }
                pos.set(bx[t], (int) Math.floor(top[t] + 0.01), bz[t]);
                light[t] = LightCoordsUtil.getLightCoords(level, pos);
            }
        }
        while (count > limit) {
            remove(oldest());
        }
        if (place) {
            carve();
        }
        // Redesenha o que mudou e o que está apagando (os pixels somem aos poucos, cada um no seu tempo).
        // Bloco sendo afundado agora: um tick sim, um não (ninguém vê 1/20 s de atraso, e custa a metade)
        for (int t = count - 1; t >= 0; t--) {
            boolean turn = ((gameTime + t) & 1) == 0 || !painted[t];
            if (shade[t] && turn || age[t] >= repaintAt[t]) {
                reshade(t);
            }
        }
        level = null;
    }

    // ------------------ AFUNDAR ------------------

    private void carve() {
        for (int m = 0; m < Movers.count; m++) {
            if (!walksOnSnow(m)) {
                continue;
            }
            double width = Movers.width[m];
            double x1 = Movers.x[m], z1 = Movers.z[m], x0 = x1 - Movers.vx[m], z0 = z1 - Movers.vz[m];
            feetY = Movers.y[m];
            double length = Math.sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0));
            int samples = Math.max(1, (int) Math.ceil(length / SAMPLE));
            for (int k = 1; k <= samples; k++) {
                double f = (double) k / samples;
                disc(x0 + (x1 - x0) * f, z0 + (z1 - z0) * f, width * DRAG);
            }
        }
        // Cada passo afunda um pouco mais para o lado do pé
        for (int s = 0; s < Movers.steps; s++) {
            int m = Movers.stepMover[s];
            if (!walksOnSnow(m)) {
                continue;
            }
            double width = Movers.width[m];
            float speed = Movers.speed[m];
            double dx = speed > 0.001f ? Movers.vx[m] / speed : 0, dz = speed > 0.001f ? Movers.vz[m] / speed : 1;
            double side = Movers.stepSide[s] * width * STEP_SIDE;
            feetY = Movers.y[m];
            double jitter = 1 + (random.nextDouble() * 2 - 1) * STEP_JITTER;
            oval(Movers.x[m] - dz * side, Movers.z[m] + dx * side, dx, dz, width * STEP_ALONG * jitter,
                    width * STEP_ACROSS * jitter);
        }
    }

    // Galinha e papagaio continuam com o pezinho (são leves); barco não anda na neve
    private static boolean walksOnSnow(int m) {
        return Movers.onGround[m] && !Movers.boat[m] && Movers.print[m] == Movers.PRINT;
    }

    private void disc(double cx, double cz, double radius) {
        int x0 = (int) Math.floor((cx - radius) * 16), x1 = (int) Math.floor((cx + radius) * 16);
        int z0 = (int) Math.floor((cz - radius) * 16), z1 = (int) Math.floor((cz + radius) * 16);
        double r2 = radius * radius * 256;
        for (int iz = z0; iz <= z1; iz++) {
            double pz = iz + 0.5 - cz * 16;
            for (int ix = x0; ix <= x1; ix++) {
                double px = ix + 0.5 - cx * 16;
                if (px * px + pz * pz <= r2) {
                    press(ix, iz);
                }
            }
        }
    }

    // Oval deitado na direção (dx, dz) de quem anda
    private void oval(double cx, double cz, double dx, double dz, double along, double across) {
        double reach = Math.max(along, across);
        int x0 = (int) Math.floor((cx - reach) * 16), x1 = (int) Math.floor((cx + reach) * 16);
        int z0 = (int) Math.floor((cz - reach) * 16), z1 = (int) Math.floor((cz + reach) * 16);
        for (int iz = z0; iz <= z1; iz++) {
            double pz = (iz + 0.5) / 16 - cz;
            for (int ix = x0; ix <= x1; ix++) {
                double px = (ix + 0.5) / 16 - cx;
                double a = (px * dx + pz * dz) / along, c = (-px * dz + pz * dx) / across;
                if (a * a + c * c <= 1) {
                    press(ix, iz);
                }
            }
        }
    }

    // Afunda um pixel (em pixels do mundo: 16 por bloco)
    private void press(int ix, int iz) {
        int tileX = Math.floorDiv(ix, 16), tileZ = Math.floorDiv(iz, 16);
        int t = tileUnderFeet(tileX, tileZ);
        if (t < 0) {
            return;
        }
        int lx = ix & 15, lz = iz & 15, bit = lz * 16 + lx;
        long b = 1L << (bit & 63);
        int word = t * 4 + (bit >> 6);
        int previous = age[t] - born[t * 256 + bit];
        born[t * 256 + bit] = age[t];
        newest[t] = age[t];
        if ((mask[word] & b) != 0) {
            // Já estava afundado: só muda o desenho se já estava começando a apagar
            if (previous >= FADE_START - REPAINT) {
                shade[t] = true;
            }
            return;
        }
        mask[word] |= b;
        shade[t] = true;
        // Perto da beirada do bloco: o vizinho também muda (a parede e a neve empurrada passam para ele)
        if (lx < 3 || lx > 12 || lz < 3 || lz > 12) {
            int x = bx[t], y = by[t], z = bz[t];
            int sx = lx < 3 ? -1 : lx > 12 ? 1 : 0, sz = lz < 3 ? -1 : lz > 12 ? 1 : 0;
            neighbor(x, y, z, sx, 0);
            neighbor(x, y, z, 0, sz);
            neighbor(x, y, z, sx, sz);
        }
    }

    private void neighbor(int x, int y, int z, int dx, int dz) {
        if (dx == 0 && dz == 0) {
            return;
        }
        int n = tile(x + dx, y, z + dz, true);
        if (n >= 0) {
            shade[n] = true;
        }
    }

    // O bloco de neve debaixo dos pés (camada de neve no bloco dos pés, ou bloco de neve embaixo)
    private int tileUnderFeet(int tileX, int tileZ) {
        int feetBlock = (int) Math.floor(feetY);
        if (tileX == cacheBx && tileZ == cacheBz && feetBlock == cacheY) {
            return cacheTile;
        }
        int t = -1;
        if (!Double.isNaN(snowTop(tileX, feetBlock, tileZ))) {
            t = tile(tileX, feetBlock, tileZ, true);
        } else {
            int below = (int) Math.floor(feetY - 0.05);
            if (below != feetBlock && !Double.isNaN(snowTop(tileX, below, tileZ))) {
                t = tile(tileX, below, tileZ, true);
            }
        }
        cacheBx = tileX;
        cacheBz = tileZ;
        cacheY = feetBlock;
        cacheTile = t;
        return t;
    }

    /** Topo da neve se o bloco é a superfície da neve (camada, bloco de neve ou neve fofa), ou NaN. */
    double snowTop(int x, int y, int z) {
        pos.set(x, y, z);
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (block == Blocks.SNOW) {
            VoxelShape shape = state.getShape(level, pos);
            return shape.isEmpty() ? y + 0.125 : y + shape.max(Direction.Axis.Y);
        }
        if (block == Blocks.SNOW_BLOCK || block == Blocks.POWDER_SNOW) {
            // Só se nada cobre o bloco por cima (senão a superfície é outra)
            pos.set(x, y + 1, z);
            BlockState above = level.getBlockState(pos);
            if (!above.getShape(level, pos).isEmpty() || above.getBlock() == Blocks.SNOW) {
                return Double.NaN;
            }
            return y + 1;
        }
        return Double.NaN;
    }

    // O bloco com trilha, ou cria um novo se for neve (create); -1 se não for neve ou não couber
    private int tile(int x, int y, int z, boolean create) {
        long k = pack(x, y, z);
        Integer found = index.get(k);
        if (found != null) {
            return found;
        }
        if (!create) {
            return -1;
        }
        double surface = snowTop(x, y, z);
        if (Double.isNaN(surface)) {
            return -1;
        }
        if (count >= limit) {
            remove(oldest());
        }
        int s = atlas.take();
        if (s < 0) {
            if (count == 0) {
                return -1;
            }
            remove(oldest());
            s = atlas.take();
            if (s < 0) {
                return -1;
            }
        }
        int t = count++;
        key[t] = k;
        bx[t] = x;
        by[t] = y;
        bz[t] = z;
        top[t] = surface;
        slot[t] = s;
        age[t] = 0;
        newest[t] = 0;
        repaintAt[t] = 0;
        shade[t] = true;
        painted[t] = false;
        mask[t * 4] = mask[t * 4 + 1] = mask[t * 4 + 2] = mask[t * 4 + 3] = 0;
        pos.set(x, (int) Math.floor(surface + 0.01), z);
        light[t] = LightCoordsUtil.getLightCoords(level, pos);
        index.put(k, t);
        cacheY = Integer.MIN_VALUE;   // os índices podem ter mudado
        return t;
    }

    static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    private int oldest() {
        int best = 0;
        for (int t = 1; t < count; t++) {
            if (age[t] - newest[t] > age[best] - newest[best]) {
                best = t;
            }
        }
        return best;
    }

    private void remove(int t) {
        atlas.give(slot[t]);
        index.remove(key[t]);
        // Os vizinhos perdem a parede e a beirada que vinham deste
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Integer n = index.get(pack(bx[t] + dx, by[t], bz[t] + dz));
                if (n != null) {
                    shade[n] = true;
                }
            }
        }
        int last = --count;
        if (t != last) {
            key[t] = key[last];
            bx[t] = bx[last];
            by[t] = by[last];
            bz[t] = bz[last];
            top[t] = top[last];
            slot[t] = slot[last];
            age[t] = age[last];
            light[t] = light[last];
            shade[t] = shade[last];
            newest[t] = newest[last];
            repaintAt[t] = repaintAt[last];
            painted[t] = painted[last];
            System.arraycopy(mask, last * 4, mask, t * 4, 4);
            System.arraycopy(born, last * 256, born, t * 256, 256);
            index.put(key[t], t);
        }
        cacheY = Integer.MIN_VALUE;
    }

    // ------------------ DESENHO DO BLOCO ------------------

    private static final int GRID = 24, BORDER = 4, CAP = 3, NEAR = 3;
    private static final int NONE = Integer.MAX_VALUE / 2;         // nenhum pixel afundado perto
    private static final int REPAINT = 10;                         // apagando: redesenha a cada 10 de idade
    private static final int FADE_START = Math.round(LIFE * (1 - FADE));
    private final boolean[] sunk = new boolean[GRID * GRID];
    private final int[] pixelAge = new int[GRID * GRID], youngest = new int[GRID * GRID], minRow = new int[GRID * GRID];
    private final int[] distance = new int[GRID * GRID];
    private final float[] height = new float[GRID * GRID];
    private final int[] around = new int[9];

    // A luz vem de cima e do noroeste (cima-esquerda da textura), como nas texturas do jogo
    private static final float LX = -0.55f, LZ = -0.55f, LY = 0.63f;
    private static final float FLAT = LY / (float) Math.sqrt(LX * LX + LZ * LZ + LY * LY);

    /** Recalcula o desenho de um bloco a partir dos pixels afundados dele e dos vizinhos. */
    private void reshade(int t) {
        shade[t] = false;
        // Os pixels deste bloco que passaram do tempo deixam de estar afundados (os vizinhos também mudam)
        boolean expired = false;
        for (int bit = 0; bit < 256; bit++) {
            int word = t * 4 + (bit >> 6);
            long b = 1L << (bit & 63);
            if ((mask[word] & b) != 0 && age[t] - born[t * 256 + bit] >= LIFE) {
                mask[word] &= ~b;
                expired = true;
            }
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Integer n = index.get(pack(bx[t] + dx, by[t], bz[t] + dz));
                around[(dz + 1) * 3 + dx + 1] = n == null ? -1 : n;
                if (expired && n != null && n != t) {
                    shade[n] = true;
                }
            }
        }
        boolean any = false;
        for (int gz = 0; gz < GRID; gz++) {
            for (int gx = 0; gx < GRID; gx++) {
                int i = gz * GRID + gx;
                int pixel = ageAt(gx - BORDER, gz - BORDER);
                sunk[i] = pixel < LIFE;
                pixelAge[i] = sunk[i] ? pixel : NONE;
                any |= sunk[i];
            }
        }
        int[] out = atlas.pixels();
        int base = PixelAtlas.offset(slot[t]);
        if (!any) {
            // Nada afundado aqui nem perto: este bloco não precisa mais de desenho
            java.util.Arrays.fill(out, base, base + PixelAtlas.TILE_PIXELS, 0);
            remove(t);
            return;
        }
        // Distância até o outro lado (dentro: até a beirada; fora: até a trilha), até 3 pixels
        chamfer();
        // O pixel afundado mais novo a até 3 pixels: a parede e a beirada somem junto com ele
        nearestYoungest();
        for (int i = 0; i < GRID * GRID; i++) {
            int d = distance[i];
            if (sunk[i]) {
                height[i] = -Math.min(d, CAP);
            } else {
                height[i] = d == 1 ? 1f : d == 2 ? 0.4f : 0f;   // neve empurrada para a beirada
            }
        }
        boolean drawn = false, changed = false;
        int oldestShown = -1;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = (z + BORDER) * GRID + x + BORDER;
                float gx = (height[i + 1] - height[i - 1]) / 2, gz = (height[i + GRID] - height[i - GRID]) / 2;
                float nx = -gx, nz = -gz, ny = 1.2f;
                float length = (float) Math.sqrt(nx * nx + nz * nz + ny * ny);
                float light = (nx * LX + nz * LZ + ny * LY) / length / (float) Math.sqrt(LX * LX + LZ * LZ + LY * LY);
                float s = light - FLAT;
                int argb;
                if (sunk[i]) {
                    s -= 0.05f * Math.min(distance[i], CAP);   // lá no fundo chega menos luz
                    if (s > 0.12f) {
                        argb = color(0xEEF3FF, 0.55f);
                    } else if (s < -0.30f) {
                        argb = color(0x7A8DB8, 0.62f);
                    } else if (s < -0.17f) {
                        argb = color(0x8FA2C9, 0.55f);
                    } else if (s < -0.06f) {
                        argb = color(0xA7B8DA, 0.50f);
                    } else {
                        argb = color(0xC2D0EA, 0.45f);
                    }
                } else if (s > 0.10f) {
                    argb = color(0xFFFFFF, 0.75f);
                } else if (s < -0.12f) {
                    argb = color(0x9FB1D5, 0.45f);
                } else if (s < -0.04f) {
                    argb = color(0xC0CDE6, 0.35f);
                } else {
                    argb = 0;
                }
                if (argb != 0) {
                    // Apaga nos últimos 30% da vida do pixel (ou do pixel afundado mais novo perto dele)
                    int pixel = sunk[i] ? pixelAge[i] : youngest[i];
                    float fade = pixel >= LIFE ? 0 : Math.min(1, (LIFE - pixel) / (LIFE * FADE));
                    int alpha = Math.round((argb >>> 24) * fade);
                    argb = alpha < 3 ? 0 : alpha << 24 | (argb & 0xFFFFFF);
                    if (argb != 0) {
                        oldestShown = Math.max(oldestShown, pixel);
                    }
                }
                int j = base + z * 16 + x;
                if (out[j] != argb) {
                    out[j] = argb;
                    changed = true;
                }
                drawn |= argb != 0;
            }
        }
        boolean ownPixels = (mask[t * 4] | mask[t * 4 + 1] | mask[t * 4 + 2] | mask[t * 4 + 3]) != 0;
        if (!drawn && !ownPixels) {
            remove(t);
            return;
        }
        // Quando o desenho vai mudar sozinho: já apagando, daqui a pouco; senão, quando o mais velho começar
        repaintAt[t] = oldestShown < 0 || oldestShown >= FADE_START ? age[t] + REPAINT
                : age[t] + Math.max(REPAINT, FADE_START - oldestShown);
        if (changed || !painted[t]) {
            painted[t] = true;
            atlas.markDirty(slot[t]);
        }
    }

    private static int color(int rgb, float alpha) {
        return Math.round(alpha * 255) << 24 | rgb;
    }

    // Idade do pixel afundado na posição (x, z) a partir do canto do bloco do meio (pode ser de um
    // vizinho), ou NONE se não está afundado
    private int ageAt(int x, int z) {
        int tx = x < 0 ? 0 : x < 16 ? 1 : 2, tz = z < 0 ? 0 : z < 16 ? 1 : 2;
        int n = around[tz * 3 + tx];
        if (n < 0) {
            return NONE;
        }
        int bit = (z & 15) * 16 + (x & 15);
        if ((mask[n * 4 + (bit >> 6)] & (1L << (bit & 63))) == 0) {
            return NONE;
        }
        return age[n] - born[n * 256 + bit];
    }

    // youngest[i] = a menor idade de pixel afundado a até NEAR pixels (quadrado 7x7), em duas passadas
    private void nearestYoungest() {
        for (int z = 0; z < GRID; z++) {
            for (int x = 0; x < GRID; x++) {
                int best = NONE;
                for (int k = Math.max(0, x - NEAR); k <= Math.min(GRID - 1, x + NEAR); k++) {
                    best = Math.min(best, pixelAge[z * GRID + k]);
                }
                minRow[z * GRID + x] = best;
            }
        }
        for (int z = 0; z < GRID; z++) {
            for (int x = 0; x < GRID; x++) {
                int best = NONE;
                for (int k = Math.max(0, z - NEAR); k <= Math.min(GRID - 1, z + NEAR); k++) {
                    best = Math.min(best, minRow[k * GRID + x]);
                }
                youngest[z * GRID + x] = best;
            }
        }
    }

    // Distância em passos de pixel (diagonal conta 1) até um pixel do outro tipo, até CAP + 1
    private void chamfer() {
        int far = CAP + 1;
        for (int z = 0; z < GRID; z++) {
            for (int x = 0; x < GRID; x++) {
                int i = z * GRID + x;
                int d = far;
                boolean in = sunk[i];
                if (x > 0 && sunk[i - 1] != in || x < GRID - 1 && sunk[i + 1] != in
                        || z > 0 && sunk[i - GRID] != in || z < GRID - 1 && sunk[i + GRID] != in
                        || x > 0 && z > 0 && sunk[i - GRID - 1] != in || x < GRID - 1 && z > 0 && sunk[i - GRID + 1] != in
                        || x > 0 && z < GRID - 1 && sunk[i + GRID - 1] != in
                        || x < GRID - 1 && z < GRID - 1 && sunk[i + GRID + 1] != in) {
                    d = 1;
                }
                distance[i] = d;
            }
        }
        // Duas passadas espalham a distância a partir de quem está colado no outro lado
        for (int pass = 0; pass < 2; pass++) {
            for (int z = 1; z < GRID - 1; z++) {
                for (int x = 1; x < GRID - 1; x++) {
                    relax(z * GRID + x);
                }
            }
            for (int z = GRID - 2; z >= 1; z--) {
                for (int x = GRID - 2; x >= 1; x--) {
                    relax(z * GRID + x);
                }
            }
        }
    }

    private static final int[] AROUND = {-1, 1, -GRID, GRID, -GRID - 1, -GRID + 1, GRID - 1, GRID + 1};

    private void relax(int i) {
        if (distance[i] == 1) {
            return;
        }
        boolean in = sunk[i];
        int best = distance[i];
        for (int step : AROUND) {
            int j = i + step;
            if (sunk[j] == in && distance[j] + 1 < best) {
                best = distance[j] + 1;
            }
        }
        distance[i] = Math.min(best, CAP + 1);
    }

    // ------------------ DESENHAR ------------------

    public void draw(PixelAtlas.Sink sink, double camX, double camY, double camZ, float forwardX, float forwardY,
                     float forwardZ) {
        for (int t = 0; t < count; t++) {
            if (!painted[t]) {
                continue; // ainda sem desenho próprio neste quadrado da folha
            }
            float px = (float) (bx[t] - camX), py = (float) (top[t] + LIFT - camY), pz = (float) (bz[t] - camZ);
            float cx = px + 0.5f, cz = pz + 0.5f;
            float distance = (float) Math.sqrt(cx * cx + cz * cz);
            if (cx * forwardX + py * forwardY + cz * forwardZ < -1.5f || distance > DRAW_DISTANCE) {
                continue;
            }
            float alpha = 1;
            if (distance > FAR_FADE) {
                alpha = 1 - (distance - FAR_FADE) / (DRAW_DISTANCE - FAR_FADE);
            }
            if (alpha < 0.02f) {
                continue;
            }
            PixelAtlas.flatTile(sink, px, py, pz, slot[t], (int) (alpha * 255) << 24 | 0xFFFFFF, light[t]);
        }
    }
}
