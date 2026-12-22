package com.medero.rural.festival.client.sky;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeafLitterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;

/**
 * As partículas do pacote de Polytone do Medero, agora feitas pelo mod: folhas caindo de cada
 * árvore, folhas de tempestade, pétalas, folhas secas, folhas boiando na água e flocos de neve.
 * As fórmulas são as dele; o "vento do sol" que ele usava (sin do horário) virou o vento de
 * verdade do mapa de clima, e as folhas têm a cor da estação do bioma.
 */
final class NatureParticles {

    static final int MAX_LEAVES = 4000, MAX_FLAKES = 6000;
    private static final int MAX = MAX_LEAVES + MAX_FLAKES;

    // O Minecraft sorteia 667 blocos num raio de 16 e 667 num raio de 32 a cada tick para soltar
    // partículas. Sorteamos metade e dobramos a chance: dá o mesmo tanto gastando menos.
    private static final int SAMPLES = 333;
    private static final float CHANCE_SCALE = 2;

    private static final int SNOW_RADIUS = 16, FLAKES_PER_TICK = 48;
    private static final double REMOVE_DISTANCE = 48;
    private static final float TWO_PI = (float) (Math.PI * 2);

    // ------------------ FOLHA DE SPRITES (nature.png, 64x24, um quadrado de 8 px por sprite) ------------------

    private static final class Sprite {
        static final int OAK_1 = 0, OAK_2 = 1, BIRCH_1 = 2, BIRCH_2 = 3, ACACIA_1 = 4, ACACIA_2 = 5,
                MANGROVE_1 = 6, MANGROVE_2 = 7, AZALEA = 8, CHERRY = 9, CHERRY_1 = 10, JUNGLE = 11,
                LITTER_1 = 12, LITTER_2 = 13, LITTER_3 = 14, LITTER_4 = 15, PINK_PETAL = 16,
                WILDFLOWER_1 = 17, WILDFLOWER_2 = 18, FLAKE_1 = 19, FLAKE_2 = 20, FLAKE_3 = 21, FLAKE_4 = 22;
        static final int[] SIZE = {5, 5, 5, 5, 3, 3, 7, 7, 5, 5, 5, 6, 5, 5, 5, 5, 1, 2, 2, 3, 3, 3, 3};
        static final float SHEET_WIDTH = 64, SHEET_HEIGHT = 24;
    }

    // Cores fixas dos colormaps do pacote (as outras folhas usam a cor do bioma, que muda com a estação)
    private static final int BIRCH_COLOR = 0x94B64F, MANGROVE_COLOR = 0x3F7533, DRY_COLOR = 0xA37146,
            WHITE = 0xFFFFFF, SNOW_COLOR = 0xE6E6E6;

    // ------------------ TIPOS ------------------

    private enum Motion { FALL, DRIFT, FLUTTER, SWIRL, RISE, WILDFLOWER, HOP, GROUND, FLOAT, SNOW }

    private enum Facing { CAMERA, FLAT, TUMBLE }

    private static final int KILL = 1, FLOATS = 2, SPACED = 4;
    private static final int BELL = -1, SHRINK = -2; // outras curvas de tamanho além de "aparece e some"

    /** Cada partícula do pacote, com os números dos JSONs dele. */
    private enum Kind {
        OAK(Motion.FALL, 256, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED, 0, 0, Sprite.OAK_1, Sprite.OAK_2),
        BIRCH(Motion.FALL, 256, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED, 0, 0, Sprite.BIRCH_1, Sprite.BIRCH_2),
        DARK_OAK(Motion.FALL, 320, 0.15625f, 5, 20, Facing.CAMERA, KILL | SPACED, 0, 0, Sprite.OAK_1, Sprite.OAK_2),
        ACACIA_1(Motion.DRIFT, 300, 0.09375f, 5, 20, Facing.CAMERA, 0, 0.6f, 0.06f, Sprite.ACACIA_1),
        ACACIA_2(Motion.DRIFT, 300, 0.09375f, 5, 20, Facing.CAMERA, 0, 0.6f, 0.04f, Sprite.ACACIA_2),
        MANGROVE_1(Motion.DRIFT, 300, 0.21875f, 5, 20, Facing.CAMERA, 0, 1.2f, 0.06f, Sprite.MANGROVE_1),
        MANGROVE_2(Motion.DRIFT, 300, 0.21875f, 5, 20, Facing.CAMERA, 0, 1.2f, 0.04f, Sprite.MANGROVE_2),
        AZALEA(Motion.FLUTTER, 200, 0.2f, BELL, 0, Facing.CAMERA, 0, 0.02f, 0, Sprite.AZALEA),
        CHERRY(Motion.FLUTTER, 200, 0.2f, BELL, 0, Facing.CAMERA, 0, 0.03f, 0, Sprite.CHERRY),
        CHERRY_1(Motion.FLUTTER, 200, 0.2f, BELL, 0, Facing.CAMERA, 0, 0.03f, 0, Sprite.CHERRY_1),
        JUNGLE(Motion.FLUTTER, 200, 0.24f, BELL, 0, Facing.CAMERA, 0, 0.02f, 0, Sprite.JUNGLE),
        STORM_AZALEA(Motion.SWIRL, 100, 0.2f, BELL, 0, Facing.CAMERA, 0, 0, 0, Sprite.AZALEA),
        STORM_CHERRY(Motion.SWIRL, 100, 0.2f, BELL, 0, Facing.CAMERA, 0, 0, 0, Sprite.CHERRY),
        STORM_CHERRY_1(Motion.SWIRL, 100, 0.2f, BELL, 0, Facing.CAMERA, 0, 0, 0, Sprite.CHERRY_1),
        STORM_JUNGLE(Motion.SWIRL, 100, 0.24f, BELL, 0, Facing.CAMERA, 0, 0, 0, Sprite.JUNGLE),
        PINK_PETAL(Motion.RISE, 100, 0.05f, SHRINK, 0, Facing.CAMERA, 0, 0, 0, Sprite.PINK_PETAL),
        WILDFLOWER(Motion.WILDFLOWER, 160, 0.0625f, 5, 20, Facing.TUMBLE, KILL, 0, 0, Sprite.WILDFLOWER_1, Sprite.WILDFLOWER_2),
        WILDFLOWER_KICK(Motion.HOP, 60, 0.0625f, 5, 20, Facing.CAMERA, KILL | SPACED, 0, 0, Sprite.WILDFLOWER_1, Sprite.WILDFLOWER_2),
        LITTER(Motion.HOP, 60, 0.15625f, 5, 20, Facing.CAMERA, KILL, 0, 0,
                Sprite.LITTER_1, Sprite.LITTER_2, Sprite.LITTER_3, Sprite.LITTER_4),
        LITTER_GROUND(Motion.GROUND, 160, 0.15625f, 5, 20, Facing.FLAT, KILL, 0, 0,
                Sprite.LITTER_1, Sprite.LITTER_2, Sprite.LITTER_3, Sprite.LITTER_4),
        FLOATING(Motion.FLOAT, 1024, 0.15625f, 5, 20, Facing.FLAT, 0, 0, 0, Sprite.OAK_1),
        SNOWFLAKE(Motion.SNOW, 640, 0.09375f, 20, 20, Facing.CAMERA, KILL, 0, 0,
                Sprite.FLAKE_1, Sprite.FLAKE_2, Sprite.FLAKE_3, Sprite.FLAKE_4);

        final Motion motion;
        final int life, fadeIn, fadeOut, flags;
        final float size, a, b;
        final Facing facing;
        final int[] sprites;

        Kind(Motion motion, int life, float size, int fadeIn, int fadeOut, Facing facing, int flags,
             float a, float b, int... sprites) {
            this.motion = motion;
            this.life = life;
            this.size = size;
            this.fadeIn = fadeIn;
            this.fadeOut = fadeOut;
            this.facing = facing;
            this.flags = flags;
            this.a = a;
            this.b = b;
            this.sprites = sprites;
        }

        boolean has(int flag) {
            return (flags & flag) != 0;
        }

        // Tamanho em cada idade, como o "size" dos JSONs
        float sizeAt(int age, int life) {
            float f;
            if (fadeIn == BELL) {
                float half = life / 2f, t = (age - half) / half;
                f = 1 - t * t;
            } else if (fadeIn == SHRINK) {
                f = 1 - (float) age / life;
            } else {
                f = Math.min((float) age / fadeIn, 1) * (1 - Math.max(0, (float) (age - (life - fadeOut)) / fadeOut));
            }
            return size * Math.max(0, f);
        }
    }

    private static final Kind[] KINDS = Kind.values();

    /** As árvores e plantas que soltam partículas, e o que cada uma solta. */
    private enum Source { OAK, BIRCH, DARK_OAK, ACACIA, MANGROVE, AZALEA, CHERRY, JUNGLE, PINK_PETALS, WILDFLOWERS }

    private static Map<Block, Source> sources;

    private static Map<Block, Source> sources() {
        if (sources == null) {
            Map<Block, Source> map = new IdentityHashMap<>();
            map.put(Blocks.OAK_LEAVES, Source.OAK);
            map.put(Blocks.BIRCH_LEAVES, Source.BIRCH);
            map.put(Blocks.DARK_OAK_LEAVES, Source.DARK_OAK);
            map.put(Blocks.ACACIA_LEAVES, Source.ACACIA);
            map.put(Blocks.MANGROVE_LEAVES, Source.MANGROVE);
            map.put(Blocks.AZALEA_LEAVES, Source.AZALEA);
            map.put(Blocks.FLOWERING_AZALEA_LEAVES, Source.AZALEA);
            map.put(Blocks.CHERRY_LEAVES, Source.CHERRY);
            map.put(Blocks.JUNGLE_LEAVES, Source.JUNGLE);
            map.put(Blocks.PINK_PETALS, Source.PINK_PETALS);
            map.put(Blocks.WILDFLOWERS, Source.WILDFLOWERS);
            sources = map;
        }
        return sources;
    }

    /** Folhas que agora são do mod (as do Minecraft para essas árvores ficam desligadas). */
    static boolean handles(Block block) {
        Source source = sources().get(block);
        return source != null && source != Source.PINK_PETALS && source != Source.WILDFLOWERS;
    }

    /** O tempo agora, igual para todas as partículas no tick. */
    static final class Conditions {
        float rain, thunder;           // 0 a 1, no lugar do jogador
        float windX, windZ;            // blocos por tick
        double time;                   // ticks de jogo
        float daylight;                // 0 a 1, o "sin(DAY_TIME)" dos flocos
        double playerX, playerY, playerZ;
        float playerSpeed;             // blocos por tick
        boolean playerOnGround;
        double camX, camY, camZ;
        float rate;                    // 1 com partículas "Todas", 0.5 com "Reduzidas"

        // O vento aperta na chuva e mais ainda na tempestade
        float gust() {
            return 1 + 2 * rain + 2 * thunder;
        }
    }

    // ------------------ AS PARTÍCULAS ------------------

    final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX];
    final double[] ox = new double[MAX], oy = new double[MAX], oz = new double[MAX];
    final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    final float[] roll = new float[MAX], oRoll = new float[MAX], size = new float[MAX], oSize = new float[MAX];
    final float[] extra = new float[MAX];   // na água: altura da superfície; nos flocos: o "CUSTOM" dele
    final int[] age = new int[MAX], life = new int[MAX], tint = new int[MAX], light = new int[MAX];
    final byte[] kind = new byte[MAX], sprite = new byte[MAX];
    final boolean[] onGround = new boolean[MAX];
    final long[] freeCell = new long[MAX];  // último bloco vazio visto, para não olhar o mesmo bloco a cada tick
    final long[] cellNow = new long[MAX];   // bloco onde está, para ver água e luz só ao trocar de bloco
    int count, leaves, flakes;

    private final Random random = new Random();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final CellSet spaced = new CellSet();
    private double lastPlayerX = Double.NaN, lastPlayerZ;

    void clear() {
        count = leaves = flakes = 0;
        lastPlayerX = Double.NaN;
    }

    void tick(ClientLevel level, Conditions now, NearbyWeather columns, boolean spawn) {
        spaced.clear();
        int kept = 0;
        leaves = flakes = 0;
        for (int i = 0; i < count; i++) {
            if (!update(level, now, columns, i)) {
                continue;
            }
            if (kept != i) {
                copy(i, kept);
            }
            Kind k = KINDS[kind[kept]];
            if (k == Kind.SNOWFLAKE) {
                flakes++;
            } else {
                leaves++;
            }
            if (k.has(SPACED)) {
                spaced.add(cell(x[kept], y[kept], z[kept]));
            }
            kept++;
        }
        count = kept;

        if (spawn && now.rate > 0) {
            sampleBlocks(level, now);
            kickUp(level, now);
            snow(columns, now);
        }
    }

    // ------------------ SOLTAR ------------------

    private void sampleBlocks(ClientLevel level, Conditions now) {
        int px = (int) Math.floor(now.playerX), py = (int) Math.floor(now.playerY), pz = (int) Math.floor(now.playerZ);
        float scale = CHANCE_SCALE * now.rate;
        for (int n = 0; n < SAMPLES; n++) {
            sampleAt(level, now, px, py, pz, 16, scale);
            sampleAt(level, now, px, py, pz, 32, scale);
        }
    }

    private void sampleAt(ClientLevel level, Conditions now, int px, int py, int pz, int r, float scale) {
        int bx = px + random.nextInt(r) - random.nextInt(r);
        int by = py + random.nextInt(r) - random.nextInt(r);
        int bz = pz + random.nextInt(r) - random.nextInt(r);
        pos.set(bx, by, bz);
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        Source source = sources().get(block);
        if (source == null) {
            if (block instanceof LeafLitterBlock && chance(now.rain * scale)) {
                litterInWind(level, now, bx, by, bz);
            }
            return;
        }
        float rain = now.rain;
        switch (source) {
            case OAK -> treeLeaves(level, Kind.OAK, bx, by, bz, -1, 0.025f + rain / 5, scale, true);
            case BIRCH -> treeLeaves(level, Kind.BIRCH, bx, by, bz, BIRCH_COLOR, 0.025f + rain / 5, scale, true);
            case DARK_OAK -> treeLeaves(level, Kind.DARK_OAK, bx, by, bz, -1, 0.025f + rain / 5, scale, false);
            case ACACIA, MANGROVE -> {
                // 0.01 * (chuva forte * céu aberto * 2 + 1)
                float sky = skyLight(lightAt(level, bx, by - 1, bz));
                float chance = 0.01f * (2 * rain * sky + 1);
                boolean acacia = source == Source.ACACIA;
                int color = acacia ? -1 : MANGROVE_COLOR;
                below(level, acacia ? Kind.ACACIA_1 : Kind.MANGROVE_1, bx, by, bz, color, chance * scale);
                below(level, acacia ? Kind.ACACIA_2 : Kind.MANGROVE_2, bx, by, bz, color, chance * scale);
            }
            case AZALEA -> {
                below(level, Kind.AZALEA, bx, by, bz, WHITE, 0.02f * scale);
                storm(level, now, Kind.STORM_AZALEA, bx, by, bz, WHITE, 0.05f * scale);
            }
            case CHERRY -> {
                below(level, Kind.CHERRY, bx, by, bz, WHITE, 0.03f * scale);
                below(level, Kind.CHERRY_1, bx, by, bz, WHITE, 0.03f * scale);
                storm(level, now, Kind.STORM_CHERRY, bx, by, bz, WHITE, 0.025f * scale);
                storm(level, now, Kind.STORM_CHERRY_1, bx, by, bz, WHITE, 0.025f * scale);
            }
            case JUNGLE -> {
                below(level, Kind.JUNGLE, bx, by, bz, -1, 0.02f * scale);
                storm(level, now, Kind.STORM_JUNGLE, bx, by, bz, -1, 0.05f * scale);
            }
            case PINK_PETALS -> {
                if (chance(0.05f * scale)) {
                    trySpawn(level, Kind.PINK_PETAL, bx + random.nextDouble(), by + random.nextDouble(),
                            bz + random.nextDouble(), 0, 0, 0, WHITE);
                }
            }
            case WILDFLOWERS -> {
                if (chance(0.025f * scale)) {
                    trySpawn(level, Kind.WILDFLOWER, bx + 0.5, by + 0.3, bz + 0.5, 0, 0, 0, WHITE);
                }
            }
        }
    }

    // Carvalho e bétula soltam por baixo e pelos lados; carvalho escuro só por baixo
    private void treeLeaves(ClientLevel level, Kind k, int bx, int by, int bz, int color, float chance, float scale,
                            boolean sides) {
        below(level, k, bx, by, bz, color, chance * scale);
        if (!sides) {
            return;
        }
        for (int side = 0; side < 2; side++) {
            if (!chance(chance * scale)) {
                continue;
            }
            // O pacote soltava dos lados leste e oeste; aqui o lado é sorteado entre os quatro
            int side4 = random.nextInt(4);
            int stepX = side4 == 0 ? 1 : side4 == 1 ? -1 : 0, stepZ = side4 == 2 ? 1 : side4 == 3 ? -1 : 0;
            double sx = bx + 0.5 + stepX * 0.6 + (stepX == 0 ? random.nextDouble() - 0.5 : 0);
            double sz = bz + 0.5 + stepZ * 0.6 + (stepZ == 0 ? random.nextDouble() - 0.5 : 0);
            trySpawn(level, k, sx, by + random.nextDouble(), sz, 0, 0, 0, tintFor(level, color, bx, by, bz));
        }
    }

    private void below(ClientLevel level, Kind k, int bx, int by, int bz, int color, float chance) {
        if (chance(chance)) {
            trySpawn(level, k, bx + random.nextDouble(), by - 0.15, bz + random.nextDouble(), 0, 0, 0,
                    tintFor(level, color, bx, by, bz));
        }
    }

    // Folhas de tempestade: só com chuva forte, num quadrado de 20 blocos em volta da árvore
    private void storm(ClientLevel level, Conditions now, Kind k, int bx, int by, int bz, int color, float chance) {
        if (now.rain >= 0.99f && chance(chance)) {
            trySpawn(level, k, bx + 0.5 + random.nextDouble() * 20 - 10, by + 0.5 + random.nextDouble() * 4 - 3,
                    bz + 0.5 + random.nextDouble() * 20 - 10, 0, 0, 0, tintFor(level, color, bx, by, bz));
        }
    }

    // Folhas secas no chão levantam na chuva, levadas pelo vento
    private void litterInWind(ClientLevel level, Conditions now, int bx, int by, int bz) {
        float push = 6 * now.rain;
        trySpawn(level, Kind.LITTER, bx + random.nextDouble(), by + 0.5, bz + random.nextDouble(),
                now.windX * push + (float) random.nextGaussian() * now.rain / 12, 0,
                now.windZ * push + (float) random.nextGaussian() * now.rain / 12, DRY_COLOR);
    }

    // Andando em folhas secas ou flores silvestres, o jogador chuta algumas
    private void kickUp(ClientLevel level, Conditions now) {
        if (!now.playerOnGround || now.playerSpeed < 0.1f) {
            return;
        }
        pos.set(Math.floor(now.playerX), Math.floor(now.playerY), Math.floor(now.playerZ));
        Block block = level.getBlockState(pos).getBlock();
        int bx = pos.getX(), by = pos.getY(), bz = pos.getZ();
        if (block instanceof LeafLitterBlock) {
            for (int n = 0; n < 3; n++) {
                if (chance(now.rate)) {
                    trySpawn(level, Kind.LITTER, bx + random.nextDouble(), by + 0.1, bz + random.nextDouble(),
                            (float) random.nextGaussian() * 0.05f, 0, (float) random.nextGaussian() * 0.05f, DRY_COLOR);
                    trySpawn(level, Kind.LITTER_GROUND, bx + random.nextDouble(), by + random.nextDouble() * 0.2,
                            bz + random.nextDouble(), (float) random.nextGaussian() * 0.05f, 0,
                            (float) random.nextGaussian() * 0.05f, DRY_COLOR);
                }
            }
        } else if (block == Blocks.WILDFLOWERS) {
            for (int n = 0; n < 6; n++) {
                if (chance(now.rate)) {
                    trySpawn(level, Kind.WILDFLOWER_KICK, bx + random.nextDouble(), by + 0.1, bz + random.nextDouble(),
                            (float) random.nextGaussian() * 0.05f, 0, (float) random.nextGaussian() * 0.05f, WHITE);
                }
            }
        }
    }

    // Flocos de neve em volta do jogador, só nas colunas onde está nevando
    private void snow(NearbyWeather columns, Conditions now) {
        if (!columns.ready) {
            return;
        }
        int radius = Math.min(SNOW_RADIUS, columns.radius);
        int tries = Math.round(FLAKES_PER_TICK * now.rate);
        for (int n = 0; n < tries && flakes < MAX_FLAKES && count < MAX; n++) {
            int dx = random.nextInt(radius * 2 + 1) - radius, dz = random.nextInt(radius * 2 + 1) - radius;
            int i = NearbyWeather.index(dx, dz);
            if (columns.kind[i] != NearbyWeather.SNOW) {
                continue;
            }
            double low = Math.max(columns.ground[i], now.camY - 6), high = Math.min(columns.cloudBase[i], now.camY + 16);
            if (high <= low) {
                continue;
            }
            // Só dentro da esfera de 16 blocos onde eles aparecem
            double fx = columns.centerX + dx + random.nextDouble(), fz = columns.centerZ + dz + random.nextDouble();
            double fy = low + random.nextDouble() * (high - low);
            double ddx = fx - now.camX, ddy = fy - now.camY, ddz = fz - now.camZ;
            if (ddx * ddx + ddy * ddy + ddz * ddz > SNOW_RADIUS * SNOW_RADIUS) {
                continue;
            }
            int slot = add(Kind.SNOWFLAKE, fx, fy, fz, 0, 0, 0, SNOW_COLOR, columns.light[i]);
            extra[slot] = random.nextFloat();
            roll[slot] = oRoll[slot] = random.nextFloat() * 2;
            flakes++;
        }
    }

    private boolean chance(float chance) {
        return random.nextFloat() < chance;
    }

    // -1 quer dizer "cor da folhagem do bioma", que o mod muda com a estação
    private int tintFor(ClientLevel level, int color, int bx, int by, int bz) {
        if (color != -1) {
            return color;
        }
        pos.set(bx, by, bz);
        return BiomeColors.getAverageFoliageColor(level, pos) & 0xFFFFFF;
    }

    // Só nasce em lugar vazio, sem água, e sem outra igual no mesmo bloco (o "exclusion_radius" dele)
    private void trySpawn(ClientLevel level, Kind k, double px, double py, double pz, float svx, float svy, float svz,
                          int color) {
        if (leaves >= MAX_LEAVES || count >= MAX) {
            return;
        }
        if (k.has(SPACED) && spaced.contains(cell(px, py, pz))) {
            return;
        }
        if (!Double.isNaN(solidTop(level, px, py, pz)) || !level.getFluidState(pos).isEmpty()) {
            return;
        }
        int slot = add(k, px, py, pz, svx, svy, svz, color, LightCoordsUtil.getLightCoords(level, pos));
        if (k == Kind.LITTER_GROUND) {
            roll[slot] = oRoll[slot] = random.nextFloat() * TWO_PI;
        }
        if (k.has(SPACED)) {
            spaced.add(cell(px, py, pz));
        }
        leaves++;
    }

    private int add(Kind k, double px, double py, double pz, float svx, float svy, float svz, int color, int lightCoords) {
        int i = count++;
        x[i] = ox[i] = px;
        y[i] = oy[i] = py;
        z[i] = oz[i] = pz;
        vx[i] = svx;
        vy[i] = svy;
        vz[i] = svz;
        roll[i] = oRoll[i] = 0;
        size[i] = oSize[i] = 0;
        extra[i] = 0;
        age[i] = 0;
        life[i] = k.life;
        tint[i] = color;
        light[i] = lightCoords;
        kind[i] = (byte) k.ordinal();
        int[] sprites = k.sprites;
        sprite[i] = (byte) sprites[sprites.length == 1 ? 0 : random.nextInt(sprites.length)];
        onGround[i] = false;
        freeCell[i] = Long.MIN_VALUE;
        cellNow[i] = cell(px, py, pz);
        return i;
    }

    // ------------------ MOVER ------------------

    // Falso quando a partícula acabou
    private boolean update(ClientLevel level, Conditions now, NearbyWeather columns, int i) {
        Kind k = KINDS[kind[i]];
        if (++age[i] >= life[i]) {
            return false;
        }
        ox[i] = x[i];
        oy[i] = y[i];
        oz[i] = z[i];
        oRoll[i] = roll[i];
        oSize[i] = size[i];
        float a = age[i];
        float shelter = skyLight(light[i]);         // embaixo das árvores venta menos
        float wx = now.windX * now.gust() * shelter, wz = now.windZ * now.gust() * shelter;
        float sway = 1 + 2 * now.rain * shelter;     // na chuva elas balançam mais

        switch (k.motion) {
            case FALL -> {
                vx[i] = wx + (float) Math.sin(a * 0.1f) * 0.05f * sway;
                vy[i] = -0.05f;
                vz[i] = wz + (float) Math.cos(a * 0.1f) * 0.05f * sway;
                roll[i] += TWO_PI / 120;
            }
            case DRIFT -> {
                // Pegam velocidade aos poucos; no chão só o vento arrasta, devagar
                float speedUp = Math.min(1, a / 150);
                float swayX = k.b, swayZ = 0.1f - k.b;
                float ground = onGround[i] ? 0.3f : 1;
                vx[i] = k.a * (wx * speedUp + (onGround[i] ? 0 : (float) Math.sin(a * 0.1f) * swayX * sway)) * ground;
                vy[i] = -0.05f;
                vz[i] = k.a * (wz * speedUp + (onGround[i] ? 0 : (float) Math.cos(a * 0.1f) * swayZ * sway)) * ground;
                roll[i] += TWO_PI / 120;
            }
            case FLUTTER -> {
                // Cerejeira, azaleia e selva: vão ganhando velocidade com o vento
                float carry = Math.min(2, a / 100) * k.a / 0.02f * 1.5f;
                float ground = onGround[i] ? 0.2f : 1;
                vx[i] = wx * carry * ground;
                vy[i] = -0.05f;
                vz[i] = wz * carry * ground;
                roll[i] += (float) Math.PI / 100;
            }
            case SWIRL -> {
                vx[i] = 0.14f * (float) Math.sin(a * 0.12f) + wx;
                vy[i] = 0.16f * (float) Math.sin(a * 0.1f);
                vz[i] = 0.13f * (float) Math.sin(a * 0.14f) + wz;
                roll[i] += (float) Math.PI / 100;
            }
            case RISE -> {
                vx[i] = 0.03f * (float) Math.sin(a * 0.1f) + wx * 0.5f;
                vy[i] = 0.005f;
                vz[i] = wz * 0.5f;
                roll[i] += (float) Math.PI / 100;
            }
            case WILDFLOWER -> {
                vx[i] = (float) Math.sin(a * 0.1f) * 0.03f + wx;
                vy[i] = 0.006f;
                vz[i] = (float) Math.cos(a * 0.1f) * 0.025f + wz;
                roll[i] += TWO_PI / 320;
            }
            case HOP -> {
                // Mantém o empurrão inicial, freando; pula um pouco na chuva
                vx[i] = vx[i] * 0.98f + wx * 0.02f;
                vz[i] = vz[i] * 0.98f + wz * 0.02f;
                vy[i] = (float) Math.sin(a * 0.1f) * 0.02f * now.rain * 4;
                roll[i] += TWO_PI / 120;
            }
            case GROUND -> {
                float[] push = push(now, i, 0.75, 0.75, 0.9);
                vx[i] = push[0];
                vy[i] = 0;
                vz[i] = push[1];
            }
            case FLOAT -> {
                float[] push = push(now, i, 25, 0.1, 4.9);
                vx[i] = push[0] + (float) Math.sin(a * 0.1f) * 0.0025f + now.windX * 0.6f * shelter;
                vz[i] = push[1] + (float) Math.cos(a * 0.1f) * 0.0025f + now.windZ * 0.6f * shelter;
                roll[i] += TWO_PI / 120;
                floatOnWater(level, i, a);
                size[i] = k.sizeAt(age[i], life[i]);
                return isNear(now, i);
            }
            case SNOW -> {
                return snowflake(now, columns, i, a, k);
            }
        }

        boolean hit = move(level, i);
        size[i] = k.sizeAt(age[i], life[i]);

        if (hit && k.has(KILL) && age[i] > 1) {
            return false;
        }
        // Trocou de bloco: entrou na água? Boia (carvalho e bétula) ou some. E a luz muda.
        long here = cell(x[i], y[i], z[i]);
        if (here != cellNow[i] || age[i] % 20 == 0) {
            cellNow[i] = here;
            pos.set(Math.floor(x[i]), Math.floor(y[i]), Math.floor(z[i]));
            FluidState fluid = level.getFluidState(pos);
            if (!fluid.isEmpty()) {
                if (!k.has(FLOATS) || !fluid.is(FluidTags.WATER)) {
                    return false;
                }
                toFloating(i, pos.getY() + fluid.getOwnHeight() + 0.02f);
                return true;
            }
            light[i] = LightCoordsUtil.getLightCoords(level, pos);
        }
        return isNear(now, i);
    }

    private boolean isNear(Conditions now, int i) {
        double dx = x[i] - now.camX, dy = y[i] - now.camY, dz = z[i] - now.camZ;
        return dx * dx + dy * dy + dz * dz < REMOVE_DISTANCE * REMOVE_DISTANCE;
    }

    // Empurrão do jogador passando perto, com a curva do pacote:
    // se distância² < limite, pow(1 - (distância - início) / alcance, 2.5) * velocidade do jogador
    private final float[] push = new float[2];

    private float[] push(Conditions now, int i, double limitSquared, double start, double reach) {
        push[0] = push[1] = 0;
        double dx = x[i] - now.playerX, dz = z[i] - now.playerZ;
        double distanceSquared = dx * dx + dz * dz;
        if (distanceSquared >= limitSquared || Math.abs(y[i] - now.playerY) > 2) {
            return push;
        }
        double distance = Math.sqrt(distanceSquared);
        double strength = Math.pow(Math.max(0, 1 - (distance - start) / reach), 2.5) * now.playerSpeed;
        push[0] = (float) (strength * dx / Math.max(0.001, distance));
        push[1] = (float) (strength * dz / Math.max(0.001, distance));
        return push;
    }

    private void toFloating(int i, float surface) {
        kind[i] = (byte) Kind.FLOATING.ordinal();
        extra[i] = surface;
        y[i] = oy[i] = surface;
        age[i] = Kind.FLOATING.fadeIn;              // já estava grande, não encolhe ao cair na água
        life[i] = Kind.FLOATING.life;
        size[i] = oSize[i] = Kind.FLOATING.size;
        onGround[i] = false;
    }

    // Anda na água sem sair dela; sobe e desce um pouquinho
    private void floatOnWater(ClientLevel level, int i, float a) {
        double surface = extra[i];
        double nx = x[i] + vx[i], nz = z[i] + vz[i];
        if (!isWaterAt(level, nx, surface - 0.1, z[i])) {
            nx = x[i];
        }
        if (!isWaterAt(level, nx, surface - 0.1, nz)) {
            nz = z[i];
        }
        x[i] = nx;
        z[i] = nz;
        y[i] = surface + (float) Math.sin(a * 0.1f) * 0.01f;
    }

    private boolean isWaterAt(ClientLevel level, double px, double py, double pz) {
        pos.set(Math.floor(px), Math.floor(py), Math.floor(pz));
        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
            return false;
        }
        return Double.isNaN(solidTop(level, px, py + 0.15, pz));
    }

    private boolean snowflake(Conditions now, NearbyWeather columns, int i, float a, Kind k) {
        float c = extra[i], storm = now.thunder;   // nevasca na tempestade
        float wind = (1 + c / 2) * (1 + 7 * storm);
        float sway = 0.025f * (1 + 4 * storm);
        vx[i] = (float) Math.sin((now.time + 5 * c) * 0.05) * 0.025f * (1 + 4 * storm * now.daylight) + now.windX * wind;
        vy[i] = -0.07f - 0.03f * c * (1 + 4 * storm) - (float) Math.sin(a * 0.1f) * 0.0125f * (1 + 4 * storm);
        vz[i] = (float) Math.cos(a * 0.05f) * sway + now.windZ * wind;
        x[i] += vx[i];
        y[i] += vy[i];
        z[i] += vz[i];
        size[i] = k.sizeAt(age[i], life[i]);

        // Some ao tocar o chão (ou a copa, ou a água) da coluna onde está, ou ao entrar na chuva
        int dx = (int) Math.floor(x[i]) - columns.centerX, dz = (int) Math.floor(z[i]) - columns.centerZ;
        if (Math.abs(dx) > columns.radius || Math.abs(dz) > columns.radius) {
            return false;
        }
        int column = NearbyWeather.index(dx, dz);
        if (y[i] < columns.ground[column] || columns.kind[column] == NearbyWeather.RAIN) {
            return false;
        }
        light[i] = columns.light[column];
        double ddx = x[i] - now.camX, ddy = y[i] - now.camY, ddz = z[i] - now.camZ;
        return ddx * ddx + ddy * ddy + ddz * ddz <= SNOW_RADIUS * SNOW_RADIUS;
    }

    // Anda um eixo de cada vez; verdadeiro se bateu em algo
    private boolean move(ClientLevel level, int i) {
        double nx = x[i] + vx[i], ny = y[i] + vy[i], nz = z[i] + vz[i];
        boolean hit = false;
        double top = blockedAt(level, i, x[i], ny, z[i]);
        if (!Double.isNaN(top)) {
            hit = true;
            if (vy[i] < 0) {
                ny = Math.min(y[i], top + 0.001);
                onGround[i] = true;
            } else {
                ny = y[i];
            }
        } else if (vy[i] < 0) {
            onGround[i] = false;
        }
        if (!Double.isNaN(blockedAt(level, i, nx, ny, z[i]))) {
            hit = true;
            nx = x[i];
        }
        if (!Double.isNaN(blockedAt(level, i, nx, ny, nz))) {
            hit = true;
            nz = z[i];
        }
        x[i] = nx;
        y[i] = ny;
        z[i] = nz;
        return hit;
    }

    private double blockedAt(ClientLevel level, int i, double px, double py, double pz) {
        long key = cell(px, py, pz);
        if (key == freeCell[i]) {
            return Double.NaN;
        }
        double top = solidTop(level, px, py, pz);
        if (Double.isNaN(top) && emptyShape) {
            freeCell[i] = key;
        }
        return top;
    }

    private boolean emptyShape;

    // Altura do topo do bloco se o ponto está dentro dele, ou NaN se está livre (deixa "pos" no bloco)
    private double solidTop(ClientLevel level, double px, double py, double pz) {
        pos.set(Math.floor(px), Math.floor(py), Math.floor(pz));
        BlockState state = level.getBlockState(pos);
        VoxelShape shape = state.getCollisionShape(level, pos);
        emptyShape = shape.isEmpty();
        if (emptyShape) {
            return Double.NaN;
        }
        double lx = px - pos.getX(), ly = py - pos.getY(), lz = pz - pos.getZ();
        if (lx < shape.min(Direction.Axis.X) || lx > shape.max(Direction.Axis.X)
                || ly < shape.min(Direction.Axis.Y) || ly > shape.max(Direction.Axis.Y)
                || lz < shape.min(Direction.Axis.Z) || lz > shape.max(Direction.Axis.Z)) {
            return Double.NaN;
        }
        return pos.getY() + shape.max(Direction.Axis.Y);
    }

    private int lightAt(ClientLevel level, int bx, int by, int bz) {
        pos.set(bx, by, bz);
        return LightCoordsUtil.getLightCoords(level, pos);
    }

    // A luz vem empacotada: luz do céu nos bits 20 a 23
    static float skyLight(int lightCoords) {
        return ((lightCoords >>> 20) & 15) / 15f;
    }

    static long cell(double px, double py, double pz) {
        long bx = (long) Math.floor(px), by = (long) Math.floor(py), bz = (long) Math.floor(pz);
        return (bx & 0x3FFFFFFL) << 38 | (bz & 0x3FFFFFFL) << 12 | (by & 0xFFFL);
    }

    private void copy(int from, int to) {
        x[to] = x[from];
        y[to] = y[from];
        z[to] = z[from];
        ox[to] = ox[from];
        oy[to] = oy[from];
        oz[to] = oz[from];
        vx[to] = vx[from];
        vy[to] = vy[from];
        vz[to] = vz[from];
        roll[to] = roll[from];
        oRoll[to] = oRoll[from];
        size[to] = size[from];
        oSize[to] = oSize[from];
        extra[to] = extra[from];
        age[to] = age[from];
        life[to] = life[from];
        tint[to] = tint[from];
        light[to] = light[from];
        kind[to] = kind[from];
        sprite[to] = sprite[from];
        onGround[to] = onGround[from];
        freeCell[to] = freeCell[from];
        cellNow[to] = cellNow[from];
    }

    // ------------------ DESENHAR ------------------

    void draw(RainDrawer.Sink sink, double camX, double camY, double camZ, float partialTick) {
        for (int i = 0; i < count; i++) {
            float half = oSize[i] + (size[i] - oSize[i]) * partialTick;
            if (half < 0.002f) {
                continue;
            }
            Kind k = KINDS[kind[i]];
            float px = (float) (ox[i] + (x[i] - ox[i]) * partialTick - camX);
            float py = (float) (oy[i] + (y[i] - oy[i]) * partialTick - camY);
            float pz = (float) (oz[i] + (z[i] - oz[i]) * partialTick - camZ);
            float alpha = 1;
            if (k == Kind.SNOWFLAKE) {
                alpha = 1 - (float) Math.sqrt(px * px + py * py + pz * pz) / SNOW_RADIUS;
                if (alpha < 0.1f) {
                    continue; // o jogo apagaria mesmo
                }
            }
            int color = (int) (alpha * 255) << 24 | tint[i];
            int s = sprite[i];
            float u0 = (s % 8) * 8 / Sprite.SHEET_WIDTH, v0 = (s / 8) * 8 / Sprite.SHEET_HEIGHT;
            float u1 = u0 + Sprite.SIZE[s] / Sprite.SHEET_WIDTH, v1 = v0 + Sprite.SIZE[s] / Sprite.SHEET_HEIGHT;
            float angle = oRoll[i] + (roll[i] - oRoll[i]) * partialTick;

            switch (k.facing) {
                case CAMERA -> facingCamera(sink, px, py, pz, half, angle, u0, v0, u1, v1, color, light[i]);
                case FLAT -> {
                    float cos = (float) Math.cos(angle) * half, sin = (float) Math.sin(angle) * half;
                    twoSided(sink, px, py, pz, cos, 0, sin, -sin, 0, cos, u0, v0, u1, v1, color, light[i]);
                }
                case TUMBLE -> {
                    // Gira nos três eixos ao mesmo tempo, como o "rotation_mode" das pétalas
                    float t = (age[i] + partialTick) * 0.1f;
                    float ca = (float) Math.cos(t), sa = (float) Math.sin(t);
                    // Rz(t) * Ry(t) * Rx(t) aplicado em (1,0,0) e (0,1,0)
                    float sxx = ca * ca, sxy = sa * ca, sxz = -sa;
                    float uxx = ca * sa * sa - sa * ca, uxy = sa * sa * sa + ca * ca, uxz = ca * sa;
                    twoSided(sink, px, py, pz, sxx * half, sxy * half, sxz * half, uxx * half, uxy * half, uxz * half,
                            u0, v0, u1, v1, color, light[i]);
                }
            }
        }
    }

    // Virada para a câmera, girando no próprio plano
    private static void facingCamera(RainDrawer.Sink sink, float px, float py, float pz, float half, float angle,
                                     float u0, float v0, float u1, float v1, int color, int light) {
        float flat = (float) Math.sqrt(px * px + pz * pz);
        float sideX, sideZ;
        if (flat < 0.001f) {
            sideX = 1;
            sideZ = 0;
        } else {
            sideX = -pz / flat;
            sideZ = px / flat;
        }
        // "Para cima" da tela: lado × direção
        float upX = -sideZ * py, upY = sideZ * px - sideX * pz, upZ = sideX * py;
        float upLength = (float) Math.sqrt(upX * upX + upY * upY + upZ * upZ);
        if (upLength < 0.0001f) {
            upX = 0;
            upY = 0;
            upZ = 1;
        } else {
            upX /= upLength;
            upY /= upLength;
            upZ /= upLength;
        }
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        float sx = (sideX * cos + upX * sin) * half, sy = (upY * sin) * half, sz = (sideZ * cos + upZ * sin) * half;
        float ux = (-sideX * sin + upX * cos) * half, uy = (upY * cos) * half, uz = (-sideZ * sin + upZ * cos) * half;
        quad(sink, px, py, pz, sx, sy, sz, ux, uy, uz, u0, v0, u1, v1, color, light);
    }

    private static void twoSided(RainDrawer.Sink sink, float px, float py, float pz, float sx, float sy, float sz,
                                 float ux, float uy, float uz, float u0, float v0, float u1, float v1, int color, int light) {
        quad(sink, px, py, pz, sx, sy, sz, ux, uy, uz, u0, v0, u1, v1, color, light);
        quad(sink, px, py, pz, -sx, -sy, -sz, ux, uy, uz, u1, v0, u0, v1, color, light);
    }

    // Mesma ordem de cantos dos respingos: em cima à esquerda, embaixo à esquerda, embaixo à direita, em cima à direita
    private static void quad(RainDrawer.Sink sink, float px, float py, float pz, float sx, float sy, float sz,
                             float ux, float uy, float uz, float u0, float v0, float u1, float v1, int color, int light) {
        sink.vertex(px - sx + ux, py - sy + uy, pz - sz + uz, u0, v0, color, light);
        sink.vertex(px - sx - ux, py - sy - uy, pz - sz - uz, u0, v1, color, light);
        sink.vertex(px + sx - ux, py + sy - uy, pz + sz - uz, u1, v1, color, light);
        sink.vertex(px + sx + ux, py + sy + uy, pz + sz + uz, u1, v0, color, light);
    }

    /** Blocos ocupados por partículas que não podem ficar juntas, refeito a cada tick. */
    private static final class CellSet {
        private static final long EMPTY = Long.MIN_VALUE;
        private final long[] cells = new long[16384];
        private int size;

        void clear() {
            if (size > 0) {
                Arrays.fill(cells, EMPTY);
                size = 0;
            }
        }

        CellSet() {
            Arrays.fill(cells, EMPTY);
        }

        void add(long key) {
            if (size >= cells.length / 2) {
                return;
            }
            int mask = cells.length - 1;
            for (int slot = hash(key) & mask; ; slot = (slot + 1) & mask) {
                if (cells[slot] == key) {
                    return;
                }
                if (cells[slot] == EMPTY) {
                    cells[slot] = key;
                    size++;
                    return;
                }
            }
        }

        boolean contains(long key) {
            int mask = cells.length - 1;
            for (int slot = hash(key) & mask; ; slot = (slot + 1) & mask) {
                if (cells[slot] == key) {
                    return true;
                }
                if (cells[slot] == EMPTY) {
                    return false;
                }
            }
        }

        private static int hash(long key) {
            key *= 0x9E3779B97F4A7C15L;
            return (int) (key ^ key >>> 32);
        }
    }
}
