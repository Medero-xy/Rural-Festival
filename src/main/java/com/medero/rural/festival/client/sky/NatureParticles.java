package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.client.ambiente.Movers;
import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.season.SeasonManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LeafLitterBlock;
import net.minecraft.world.level.block.LeavesBlock;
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

    // Limites: com partículas "Todas" e com "Reduzidas"
    static final int MAX_LEAVES = 4000, MAX_FLAKES = 6000;
    static final int REDUCED_LEAVES = 1500, REDUCED_FLAKES = 2500;
    static final int LOW_LEAVES = 700, LOW_FLAKES = 1200;
    private static final int MAX = MAX_LEAVES + MAX_FLAKES;

    // O Minecraft sorteia 667 blocos num raio de 16 e 667 num raio de 32 a cada tick para soltar
    // partículas, quase todos colados no jogador. Aqui os raios são 24 e 40 (metade dos sorteios,
    // com o dobro da chance), mais 1000 sorteios espalhados entre 24 e 48 blocos: as folhas nascem
    // mais longe e as árvores distantes também soltam.
    private static final int SAMPLES = 333, NEAR = 24, MIDDLE = 40, FAR_SAMPLES = 1000;
    private static final int FAR_FROM = 24, FAR_TO = 48, FAR_HEIGHT = 24;
    private static final float CHANCE_SCALE = 2;

    // Quebrando um bloco de folhas: quantas folhas caem e por quantos ticks elas atravessam as
    // outras folhas (para sair de dentro da copa)
    private static final int BREAK_LEAVES = 8;

    private static final int SNOW_RADIUS = 16, FLAKES_PER_TICK = 48;
    private static final double REMOVE_DISTANCE = 64;
    private static final float TWO_PI = (float) (Math.PI * 2);

    // ------------------ FOLHA DE SPRITES (nature.png, 64x32, um quadrado de 8 px por sprite) ------------------
    // Linha 1: carvalho, bétula, acácia, mangue. Linha 2: azaleia, cerejeira, selva, folhas secas.
    // Linha 3: pétala rosa, flores silvestres, flocos. Linha 4: pinheiro, carvalho-pálido, álamo.

    // Linhas 5 e 6 (fase 1a): pegadas (desenhadas pelo Footprints) e pó.
    private static final class Sprite {
        static final int OAK_1 = 0, OAK_2 = 1, BIRCH_1 = 2, BIRCH_2 = 3, ACACIA_1 = 4, ACACIA_2 = 5,
                MANGROVE_1 = 6, MANGROVE_2 = 7, AZALEA = 8, CHERRY = 9, CHERRY_1 = 10, JUNGLE = 11,
                LITTER_1 = 12, LITTER_2 = 13, LITTER_3 = 14, LITTER_4 = 15, PINK_PETAL = 16,
                WILDFLOWER_1 = 17, WILDFLOWER_2 = 18, FLAKE_1 = 19, FLAKE_2 = 20, FLAKE_3 = 21, FLAKE_4 = 22,
                SPRUCE_1 = 24, SPRUCE_2 = 25, PALE_OAK_1 = 26, PALE_OAK_2 = 27, POPLAR_1 = 28, POPLAR_2 = 29,
                POWDER_1 = 40, POWDER_2 = 41;
        static final int[] SIZE = {5, 5, 5, 5, 3, 3, 7, 7, 5, 5, 5, 6, 5, 5, 5, 5, 1, 2, 2, 3, 3, 3, 3, 0,
                5, 5, 5, 5, 5, 5, 0, 0,
                5, 5, 3, 0, 3, 0, 3, 0,
                1, 2};
        static final float SHEET_WIDTH = 64, SHEET_HEIGHT = 64;
    }

    // Cores. As negativas são "a mesma cor que o bloco tem agora": a folhagem do bioma (carvalho,
    // selva, acácia, carvalho-escuro), o colormap de bétula e as folhas secas, que mudam com a estação.
    // As fixas são das árvores que o Minecraft pinta sempre igual.
    private static final int FOLIAGE = -1, BIRCH = -2, DRY = -3;
    private static final int MANGROVE_COLOR = 0x3F7533, SPRUCE_COLOR = 0x619961, PALE_OAK_COLOR = 0xA4AA9C,
            RED_POPLAR = 0xC03A3A, ORANGE_POPLAR = 0xE8782A, YELLOW_POPLAR = 0xF2B43C,
            WHITE = 0xFFFFFF, SNOW_COLOR = 0xE6E6E6;

    // ------------------ TIPOS ------------------

    private enum Motion { FALL, DRIFT, FLUTTER, SWIRL, RISE, WILDFLOWER, HOP, GROUND, FLOAT, SNOW, REST, KICK, POWDER }

    private enum Facing { CAMERA, FLAT, TUMBLE }

    // RESTS: ao chegar no chão fica deitada um tempo (se a opção "Folhas no chão" estiver ligada)
    private static final int KILL = 1, FLOATS = 2, SPACED = 4, RESTS = 8;
    private static final int BELL = -1, SHRINK = -2; // outras curvas de tamanho além de "aparece e some"

    /** Cada partícula do pacote, com os números dos JSONs dele. */
    private enum Kind {
        OAK(Motion.FALL, 256, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED | RESTS, 0, 0, Sprite.OAK_1, Sprite.OAK_2),
        BIRCH(Motion.FALL, 256, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED | RESTS, 0, 0, Sprite.BIRCH_1, Sprite.BIRCH_2),
        DARK_OAK(Motion.FALL, 320, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED | RESTS, 0, 0, Sprite.OAK_1, Sprite.OAK_2),
        ACACIA_1(Motion.DRIFT, 300, 0.09375f, 5, 20, Facing.CAMERA, FLOATS | RESTS, 0.6f, 0.06f, Sprite.ACACIA_1),
        ACACIA_2(Motion.DRIFT, 300, 0.09375f, 5, 20, Facing.CAMERA, FLOATS | RESTS, 0.6f, 0.04f, Sprite.ACACIA_2),
        MANGROVE_1(Motion.DRIFT, 300, 0.21875f, 5, 20, Facing.CAMERA, FLOATS | RESTS, 1.2f, 0.06f, Sprite.MANGROVE_1),
        MANGROVE_2(Motion.DRIFT, 300, 0.21875f, 5, 20, Facing.CAMERA, FLOATS | RESTS, 1.2f, 0.04f, Sprite.MANGROVE_2),
        AZALEA(Motion.FLUTTER, 200, 0.2f, BELL, 0, Facing.CAMERA, FLOATS | RESTS, 0.02f, 0, Sprite.AZALEA),
        CHERRY(Motion.FLUTTER, 200, 0.2f, BELL, 0, Facing.CAMERA, FLOATS | RESTS, 0.03f, 0, Sprite.CHERRY),
        CHERRY_1(Motion.FLUTTER, 200, 0.2f, BELL, 0, Facing.CAMERA, FLOATS | RESTS, 0.03f, 0, Sprite.CHERRY_1),
        JUNGLE(Motion.FLUTTER, 200, 0.24f, BELL, 0, Facing.CAMERA, FLOATS | RESTS, 0.02f, 0, Sprite.JUNGLE),
        STORM_AZALEA(Motion.SWIRL, 100, 0.2f, BELL, 0, Facing.CAMERA, FLOATS, 0, 0, Sprite.AZALEA),
        STORM_CHERRY(Motion.SWIRL, 100, 0.2f, BELL, 0, Facing.CAMERA, FLOATS, 0, 0, Sprite.CHERRY),
        STORM_CHERRY_1(Motion.SWIRL, 100, 0.2f, BELL, 0, Facing.CAMERA, FLOATS, 0, 0, Sprite.CHERRY_1),
        STORM_JUNGLE(Motion.SWIRL, 100, 0.24f, BELL, 0, Facing.CAMERA, FLOATS, 0, 0, Sprite.JUNGLE),
        PINK_PETAL(Motion.RISE, 100, 0.05f, SHRINK, 0, Facing.CAMERA, FLOATS, 0, 0, Sprite.PINK_PETAL),
        WILDFLOWER(Motion.WILDFLOWER, 160, 0.0625f, 5, 20, Facing.TUMBLE, KILL | FLOATS, 0, 0, Sprite.WILDFLOWER_1, Sprite.WILDFLOWER_2),
        WILDFLOWER_KICK(Motion.HOP, 60, 0.0625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED, 0, 0, Sprite.WILDFLOWER_1, Sprite.WILDFLOWER_2),
        LITTER(Motion.HOP, 60, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | RESTS, 0, 0,
                Sprite.LITTER_1, Sprite.LITTER_2, Sprite.LITTER_3, Sprite.LITTER_4),
        LITTER_GROUND(Motion.GROUND, 160, 0.15625f, 5, 20, Facing.FLAT, KILL, 0, 0,
                Sprite.LITTER_1, Sprite.LITTER_2, Sprite.LITTER_3, Sprite.LITTER_4),
        SPRUCE(Motion.FALL, 256, 0.125f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED | RESTS, 0, 0, Sprite.SPRUCE_1, Sprite.SPRUCE_2),
        PALE_OAK(Motion.FALL, 320, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED | RESTS, 0, 0, Sprite.PALE_OAK_1, Sprite.PALE_OAK_2),
        POPLAR(Motion.FALL, 256, 0.15625f, 5, 20, Facing.CAMERA, KILL | FLOATS | SPACED | RESTS, 0, 0, Sprite.POPLAR_1, Sprite.POPLAR_2),
        FLOATING(Motion.FLOAT, 1024, 0.15625f, 5, 20, Facing.FLAT, 0, 0, 0, Sprite.OAK_1),
        SNOWFLAKE(Motion.SNOW, 640, 0.09375f, 20, 20, Facing.CAMERA, KILL, 0, 0,
                Sprite.FLAKE_1, Sprite.FLAKE_2, Sprite.FLAKE_3, Sprite.FLAKE_4),

        // Fase 1a. Deitada no chão (guarda o desenho, a cor e o tamanho de antes) e chutada para o ar.
        RESTING(Motion.REST, 600, 0, 1, 40, Facing.FLAT, FLOATS, 0, 0, Sprite.OAK_1),
        KICKED(Motion.KICK, 200, 0, 1, 1, Facing.CAMERA, FLOATS | RESTS, 0, 0, Sprite.OAK_1),
        // Pó de neve ou areia que sobe dos passos
        POWDER(Motion.POWDER, 24, 0.03125f, 1, 6, Facing.CAMERA, KILL, 0, 0, Sprite.POWDER_1, Sprite.POWDER_2);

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

        // Quanto do tamanho cheio em cada idade, como o "size" dos JSONs
        float scaleAt(int age, int life) {
            float f;
            if (fadeIn == BELL) {
                float half = life / 2f, t = (age - half) / half;
                f = 1 - t * t;
            } else if (fadeIn == SHRINK) {
                f = 1 - (float) age / life;
            } else {
                f = Math.min((float) age / fadeIn, 1) * (1 - Math.max(0, (float) (age - (life - fadeOut)) / fadeOut));
            }
            return Math.max(0, f);
        }
    }

    private static final Kind[] KINDS = Kind.values();

    /** As árvores e plantas que soltam partículas, e o que cada uma solta. */
    private enum Source {
        OAK(FOLIAGE, Kind.OAK), BIRCH(NatureParticles.BIRCH, Kind.BIRCH), DARK_OAK(FOLIAGE, Kind.DARK_OAK),
        ACACIA(FOLIAGE, Kind.ACACIA_1, Kind.ACACIA_2), MANGROVE(MANGROVE_COLOR, Kind.MANGROVE_1, Kind.MANGROVE_2),
        AZALEA(WHITE, Kind.AZALEA), CHERRY(WHITE, Kind.CHERRY, Kind.CHERRY_1), JUNGLE(FOLIAGE, Kind.JUNGLE),
        SPRUCE(SPRUCE_COLOR, Kind.SPRUCE), PALE_OAK(PALE_OAK_COLOR, Kind.PALE_OAK),
        RED_POPLAR(NatureParticles.RED_POPLAR, Kind.POPLAR), ORANGE_POPLAR(NatureParticles.ORANGE_POPLAR, Kind.POPLAR),
        YELLOW_POPLAR(NatureParticles.YELLOW_POPLAR, Kind.POPLAR), PINK_PETALS(WHITE), WILDFLOWERS(WHITE);

        final int color;
        final Kind[] leaves;  // as folhas que caem ao quebrar o bloco (vazio para as flores)

        Source(int color, Kind... leaves) {
            this.color = color;
            this.leaves = leaves;
        }
    }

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
            map.put(Blocks.SPRUCE_LEAVES, Source.SPRUCE);
            map.put(Blocks.PALE_OAK_LEAVES, Source.PALE_OAK);
            map.put(Blocks.RED_POPLAR_LEAVES, Source.RED_POPLAR);
            map.put(Blocks.ORANGE_POPLAR_LEAVES, Source.ORANGE_POPLAR);
            map.put(Blocks.YELLOW_POPLAR_LEAVES, Source.YELLOW_POPLAR);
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

        // Das opções de efeitos visuais do mod
        float detail = 1;              // qualidade: 1 alta, 0.5 média, 0.25 baixa
        boolean far = true;            // folhas também entre 24 e 48 blocos
        boolean leaves = true;         // folhas e pétalas
        boolean flakes = true;         // flocos de neve
        boolean groundLeaves = true;   // folhas ficam no chão e são chutadas
        boolean powder = true;         // pó dos passos na neve e na areia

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
    final float[] baseSize = new float[MAX];  // tamanho cheio; a folha que cai na água mantém o dela
    final float[] extra = new float[MAX];   // na água: altura da superfície; nos flocos: o "CUSTOM" dele
    final int[] age = new int[MAX], life = new int[MAX], tint = new int[MAX], light = new int[MAX];
    final byte[] kind = new byte[MAX], sprite = new byte[MAX];
    final boolean[] onGround = new boolean[MAX];
    final long[] freeCell = new long[MAX];  // último bloco vazio visto, para não olhar o mesmo bloco a cada tick
    final long[] cellNow = new long[MAX];   // bloco onde está, para ver água e luz só ao trocar de bloco
    final float[] pushX = new float[MAX], pushY = new float[MAX], pushZ = new float[MAX]; // empurrão que vai sumindo
    int count, leaves, flakes, resting;
    private int maxLeaves = MAX_LEAVES, maxFlakes = MAX_FLAKES;
    private int restLimit = MAX_LEAVES / 3, restedLastTick, restedNow;   // quantas podem estar deitadas no chão

    private final Random random = new Random();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final CellSet spaced = new CellSet();
    private double lastPlayerX = Double.NaN, lastPlayerZ;

    void clear() {
        count = leaves = flakes = resting = 0;
        restedLastTick = 0;
        lastPlayerX = Double.NaN;
    }

    void tick(ClientLevel level, Conditions now, NearbyWeather columns, boolean spawn) {
        spaced.clear();
        int kept = 0;
        leaves = flakes = resting = 0;
        restedNow = 0;
        for (int i = 0; i < count; i++) {
            // Desligou nas opções: some na hora
            Kind was = KINDS[kind[i]];
            if (!allowed(was, now)) {
                continue;
            }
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
                if (k == Kind.RESTING) {
                    resting++;
                }
            }
            if (k.has(SPACED)) {
                spaced.add(cell(x[kept], y[kept], z[kept]));
            }
            kept++;
        }
        count = kept;
        restedLastTick = resting;

        // Partículas do Minecraft ("Todas" ou "Reduzidas") vezes a qualidade do mod
        float amount = now.rate * now.detail;
        maxLeaves = limit(amount, MAX_LEAVES, REDUCED_LEAVES, LOW_LEAVES);
        maxFlakes = limit(amount, MAX_FLAKES, REDUCED_FLAKES, LOW_FLAKES);
        restLimit = maxLeaves / 3;
        if (spawn && amount > 0) {
            if (now.leaves) {
                sampleBlocks(level, now);
                kickUp(level, now);
            }
            if (now.flakes) {
                snow(columns, now);
            }
        }
    }

    static int limit(float amount, int full, int reduced, int low) {
        return amount >= 1 ? full : amount >= 0.5f ? reduced : low;
    }

    // As opções que mandam em cada tipo
    private static boolean allowed(Kind k, Conditions now) {
        return switch (k) {
            case SNOWFLAKE -> now.flakes;
            case POWDER -> now.powder;
            case RESTING, KICKED -> now.leaves && now.groundLeaves;
            default -> now.leaves;
        };
    }

    /** Pó de neve ou areia que sobe de um passo (o Footprints chama). */
    void powder(ClientLevel level, double px, double py, double pz, float pushX, float pushZ, int color, int amount,
                int lightCoords, Conditions now) {
        int n = Math.round(amount * now.rate * now.detail);
        if (amount > 0 && now.rate > 0 && n == 0) {
            n = 1;
        }
        for (int k = 0; k < n && leaves < maxLeaves && count < MAX; k++) {
            int i = add(Kind.POWDER, px + random.nextGaussian() * 0.08, py + 0.03, pz + random.nextGaussian() * 0.08,
                    pushX * 0.35f + (float) random.nextGaussian() * 0.025f, 0.05f + random.nextFloat() * 0.06f,
                    pushZ * 0.35f + (float) random.nextGaussian() * 0.025f, color, lightCoords);
            baseSize[i] = Sprite.SIZE[sprite[i]] / 32f;   // 1 ou 2 pixels de verdade
            life[i] = 14 + random.nextInt(12);
            leaves++;
        }
    }

    // ------------------ SOLTAR ------------------

    private void sampleBlocks(ClientLevel level, Conditions now) {
        int px = (int) Math.floor(now.playerX), py = (int) Math.floor(now.playerY), pz = (int) Math.floor(now.playerZ);
        float scale = CHANCE_SCALE * now.rate;
        // Qualidade menor olha menos blocos (menos trabalho e menos folhas)
        int samples = Math.max(1, Math.round(SAMPLES * now.detail));
        for (int n = 0; n < samples; n++) {
            sampleAt(level, now, px + random.nextInt(NEAR) - random.nextInt(NEAR), py + random.nextInt(NEAR) - random.nextInt(NEAR),
                    pz + random.nextInt(NEAR) - random.nextInt(NEAR), scale);
            sampleAt(level, now, px + random.nextInt(MIDDLE) - random.nextInt(MIDDLE), py + random.nextInt(MIDDLE) - random.nextInt(MIDDLE),
                    pz + random.nextInt(MIDDLE) - random.nextInt(MIDDLE), scale);
        }
        int farSamples = now.far ? Math.round(FAR_SAMPLES * now.detail) : 0;
        for (int n = 0; n < farSamples; n++) {
            int dx = random.nextInt(FAR_TO * 2 + 1) - FAR_TO, dz = random.nextInt(FAR_TO * 2 + 1) - FAR_TO;
            if (dx * dx + dz * dz < FAR_FROM * FAR_FROM || dx * dx + dz * dz > FAR_TO * FAR_TO) {
                continue;
            }
            sampleAt(level, now, px + dx, py + random.nextInt(FAR_HEIGHT * 2 + 1) - FAR_HEIGHT, pz + dz, scale);
        }
    }

    /** O jogador quebrou um bloco de folhas: algumas folhas da árvore caem dali, num pequeno estouro. */
    void leavesBroken(ClientLevel level, BlockPos broken, BlockState state, float rate) {
        Source source = sources().get(state.getBlock());
        if (source == null || source.leaves.length == 0 || rate <= 0) {
            return;
        }
        int bx = broken.getX(), by = broken.getY(), bz = broken.getZ();
        int color = source.color >= 0 ? source.color : seasonalColor(level, source.color, bx, by, bz);
        int light = lightAt(level, bx, by, bz);
        int amount = Math.round(BREAK_LEAVES * rate);
        for (int n = 0; n < amount && leaves < maxLeaves && count < MAX; n++) {
            Kind k = source.leaves[random.nextInt(source.leaves.length)];
            int i = add(k, bx + 0.15 + random.nextDouble() * 0.7, by + 0.15 + random.nextDouble() * 0.7,
                    bz + 0.15 + random.nextDouble() * 0.7, 0, 0, 0, color, light);
            pushX[i] = (float) random.nextGaussian() * 0.06f;
            pushY[i] = 0.03f + random.nextFloat() * 0.05f;
            pushZ[i] = (float) random.nextGaussian() * 0.06f;
            roll[i] = oRoll[i] = random.nextFloat() * TWO_PI;
            leaves++;
        }
    }

    private void sampleAt(ClientLevel level, Conditions now, int bx, int by, int bz, float scale) {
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
        if (sampleNewTrees(level, source, bx, by, bz, scale, now.rain)) {
            return;
        }
        float rain = now.rain;
        switch (source) {
            case OAK -> treeLeaves(level, Kind.OAK, bx, by, bz, FOLIAGE, 0.025f + rain / 5, scale, true);
            case BIRCH -> treeLeaves(level, Kind.BIRCH, bx, by, bz, BIRCH, 0.025f + rain / 5, scale, true);
            case DARK_OAK -> treeLeaves(level, Kind.DARK_OAK, bx, by, bz, FOLIAGE, 0.025f + rain / 5, scale, false);
            case ACACIA, MANGROVE -> {
                // 0.01 * (chuva forte * céu aberto * 2 + 1)
                float sky = skyLight(lightAt(level, bx, by - 1, bz));
                float chance = 0.01f * (2 * rain * sky + 1);
                boolean acacia = source == Source.ACACIA;
                int color = acacia ? FOLIAGE : MANGROVE_COLOR;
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
                below(level, Kind.JUNGLE, bx, by, bz, FOLIAGE, 0.02f * scale);
                storm(level, now, Kind.STORM_JUNGLE, bx, by, bz, FOLIAGE, 0.05f * scale);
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
            default -> {
            }
        }
    }

    // Árvores que não estavam no pacote: pinheiro, carvalho-pálido e os três álamos.
    // Soltam como o carvalho (o carvalho-pálido só por baixo, como o carvalho-escuro).
    private boolean sampleNewTrees(ClientLevel level, Source source, int bx, int by, int bz, float scale, float rain) {
        switch (source) {
            case SPRUCE -> treeLeaves(level, Kind.SPRUCE, bx, by, bz, SPRUCE_COLOR, 0.015f + rain / 8, scale, true);
            case PALE_OAK -> treeLeaves(level, Kind.PALE_OAK, bx, by, bz, PALE_OAK_COLOR, 0.025f + rain / 5, scale, false);
            case RED_POPLAR -> treeLeaves(level, Kind.POPLAR, bx, by, bz, RED_POPLAR, 0.025f + rain / 5, scale, true);
            case ORANGE_POPLAR -> treeLeaves(level, Kind.POPLAR, bx, by, bz, ORANGE_POPLAR, 0.025f + rain / 5, scale, true);
            case YELLOW_POPLAR -> treeLeaves(level, Kind.POPLAR, bx, by, bz, YELLOW_POPLAR, 0.025f + rain / 5, scale, true);
            default -> {
                return false;
            }
        }
        return true;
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
                now.windZ * push + (float) random.nextGaussian() * now.rain / 12, tintFor(level, DRY, bx, by, bz));
    }

    // Andando em folhas secas ou flores silvestres, o jogador chuta algumas
    private void kickUp(ClientLevel level, Conditions now) {
        // Jogadores e mobs andando (ver Movers)
        for (int m = 0; m < Movers.count; m++) {
            if (Movers.onGround[m] && Movers.speed[m] >= 0.1f && !Movers.boat[m]) {
                kickUpAt(level, now, Movers.x[m], Movers.y[m], Movers.z[m]);
            }
        }
    }

    private void kickUpAt(ClientLevel level, Conditions now, double feetX, double feetY, double feetZ) {
        pos.set(Math.floor(feetX), Math.floor(feetY), Math.floor(feetZ));
        Block block = level.getBlockState(pos).getBlock();
        int bx = pos.getX(), by = pos.getY(), bz = pos.getZ();
        if (block instanceof LeafLitterBlock) {
            int dry = tintFor(level, DRY, bx, by, bz);
            for (int n = 0; n < 3; n++) {
                if (chance(now.rate)) {
                    trySpawn(level, Kind.LITTER, bx + random.nextDouble(), by + 0.1, bz + random.nextDouble(),
                            (float) random.nextGaussian() * 0.05f, 0, (float) random.nextGaussian() * 0.05f, dry);
                    trySpawn(level, Kind.LITTER_GROUND, bx + random.nextDouble(), by + random.nextDouble() * 0.2,
                            bz + random.nextDouble(), (float) random.nextGaussian() * 0.05f, 0,
                            (float) random.nextGaussian() * 0.05f, dry);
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
        int tries = Math.round(FLAKES_PER_TICK * now.rate * now.detail);
        for (int n = 0; n < tries && flakes < maxFlakes && count < MAX; n++) {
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

    // A cor do bloco que solta a partícula (as negativas mudam com a estação)
    private int tintFor(ClientLevel level, int color, int bx, int by, int bz) {
        return color >= 0 ? color : seasonalColor(level, color, bx, by, bz);
    }

    // As mesmas contas que pintam os blocos (BiomeColorsMixin e RuralFestivalClient), feitas direto
    // no colormap da estação: assim funciona até com o bloco já quebrado
    private int seasonalColor(ClientLevel level, int color, int bx, int by, int bz) {
        pos.set(bx, by, bz);
        if (color == DRY) {
            return BiomeColors.getAverageDryFoliageColor(level, pos) & 0xFFFFFF;
        }
        String season = SeasonManager.getCurrentSeason(level).name().toLowerCase();
        Biome biome = level.getBiome(pos).value();
        double temperature = biome.getBaseTemperature();
        double humidity = biome.hasPrecipitation() ? Math.max(0.4, 1.0 - temperature * 0.5) : 0.0;
        boolean birch = color == BIRCH;
        int seasonal = SeasonColormapLoader.getSeasonalColor(birch ? "birch" : "foliage", season, temperature, humidity);
        if (seasonal != -1) {
            return seasonal & 0xFFFFFF;
        }
        return birch ? 0x80A755 : BiomeColors.getAverageFoliageColor(level, pos) & 0xFFFFFF;
    }

    // Só nasce em lugar vazio, sem água, e sem outra igual no mesmo bloco (o "exclusion_radius" dele)
    private void trySpawn(ClientLevel level, Kind k, double px, double py, double pz, float svx, float svy, float svz,
                          int color) {
        if (leaves >= maxLeaves || count >= MAX) {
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
        baseSize[i] = k.size;
        extra[i] = 0;
        pushX[i] = pushY[i] = pushZ[i] = 0;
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
                float[] push = push(i, 0.75, 0.75, 0.9);
                vx[i] = push[0];
                vy[i] = 0;
                vz[i] = push[1];
            }
            case REST -> {
                return rest(level, now, i, wx, wz);
            }
            case KICK -> {
                // No ar depois do chute: freia, o vento leva um pouco, e cai devagar girando
                vx[i] = vx[i] * 0.9f + wx * 0.06f + (float) Math.sin(a * 0.3f) * 0.004f;
                vz[i] = vz[i] * 0.9f + wz * 0.06f + (float) Math.cos(a * 0.3f) * 0.004f;
                vy[i] = Math.max(vy[i] - 0.022f, -0.06f);
                roll[i] += 0.25f;
            }
            case POWDER -> {
                vx[i] = vx[i] * 0.9f + wx * 0.03f;
                vz[i] = vz[i] * 0.9f + wz * 0.03f;
                vy[i] -= 0.025f;
            }
            case FLOAT -> {
                // Desliza devagar: na água o vento leva bem menos que no ar, quem nada perto empurra de leve,
                // e ela ganha e perde velocidade aos poucos (segue deslizando um pouco depois do empurrão)
                float[] push = push(i, 25, 0.1, 4.9);
                float targetX = push[0] * WATER_PUSH + (float) Math.sin(a * 0.1f) * 0.0025f + now.windX * WATER_WIND * shelter;
                float targetZ = push[1] * WATER_PUSH + (float) Math.cos(a * 0.1f) * 0.0025f + now.windZ * WATER_WIND * shelter;
                vx[i] += (targetX - vx[i]) * WATER_GLIDE;
                vz[i] += (targetZ - vz[i]) * WATER_GLIDE;
                // Gira devagar, mais quando desliza rápido; cada uma para um lado (o vy guarda o lado)
                float sliding = (float) Math.sqrt(vx[i] * vx[i] + vz[i] * vz[i]);
                roll[i] += (WATER_SPIN + sliding * WATER_SPIN_PER_BLOCK) * vy[i];
                floatOnWater(level, i, a);
                size[i] = baseSize[i] * k.scaleAt(age[i], life[i]);
                return isNear(now, i);
            }
            case SNOW -> {
                return snowflake(now, columns, i, a, k);
            }
        }

        // O estouro de quando o bloco foi quebrado, sumindo aos poucos
        if (pushX[i] != 0 || pushY[i] != 0 || pushZ[i] != 0) {
            vx[i] += pushX[i];
            vy[i] += pushY[i];
            vz[i] += pushZ[i];
            pushX[i] *= 0.82f;
            pushY[i] *= 0.82f;
            pushZ[i] *= 0.82f;
            if (Math.abs(pushX[i]) + Math.abs(pushY[i]) + Math.abs(pushZ[i]) < 0.002f) {
                pushX[i] = pushY[i] = pushZ[i] = 0;
            }
        }
        // Folha, pétala e pó atravessam as copas (não ficam presas nelas); só o floco de neve pousa nas folhas
        passLeaves = k != Kind.SNOWFLAKE;
        boolean hit = move(level, i);
        passLeaves = false;
        size[i] = baseSize[i] * k.scaleAt(age[i], life[i]);

        if (hit && age[i] > 1) {
            boolean rests = now.groundLeaves && k.has(RESTS);
            // Chegou no chão: fica deitada um tempo (se ainda couber)
            if (rests && onGround[i] && restedLastTick + restedNow < restLimit) {
                toResting(level, now, i);
                restedNow++;
                return isNear(now, i);
            }
            // Com as folhas no chão ligadas, bater de lado não apaga a folha: ela escorrega
            if (k.has(KILL) && (!rests || onGround[i])) {
                return false;
            }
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

    // Empurrão de quem passa perto (jogadores, mobs e barcos), com a curva do pacote:
    // se distância² < limite, pow(1 - (distância - início) / alcance, 2.5) * velocidade de quem passa
    private final float[] push = new float[2];

    private float[] push(int i, double limitSquared, double start, double reach) {
        push[0] = push[1] = 0;
        for (int m = 0; m < Movers.count; m++) {
            double dx = x[i] - Movers.x[m], dz = z[i] - Movers.z[m];
            double distanceSquared = dx * dx + dz * dz;
            if (distanceSquared >= limitSquared || Math.abs(y[i] - Movers.y[m]) > 2) {
                continue;
            }
            double distance = Math.sqrt(distanceSquared);
            double strength = Math.pow(Math.max(0, 1 - (distance - start) / reach), 2.5) * Movers.speed[m];
            push[0] += (float) (strength * dx / Math.max(0.001, distance));
            push[1] += (float) (strength * dz / Math.max(0.001, distance));
        }
        return push;
    }

    // ------------------ FOLHAS NO CHÃO ------------------

    private static final double REST_LIFT = 0.004;              // um pouco acima do chão
    private static final double THIN_SURFACE = 0.13;            // camada de neve: 2 pixels acima da parte sólida
    private static final int REST_TICKS_MIN = 300, REST_TICKS_EXTRA = 300; // 30 s na qualidade alta
    private static final float KICK_SPEED = 0.03f;              // mais devagar que isso não chuta
    private static final double KICK_REACH = 0.3;               // além da metade da largura de quem passa
    private static final float LIFT_WIND = 0.12f, LIFT_CHANCE = 0.03f; // rajada forte levanta as do chão

    private void toResting(ClientLevel level, Conditions now, int i) {
        // A altura exata do chão (o move deixa a folha um milésimo acima)
        double top = solidTop(level, x[i], y[i] - 0.002, z[i]);
        if (Double.isNaN(top)) {
            top = y[i];
        }
        // Camada de neve e folhas secas: deita em cima do desenho do bloco, não só da parte sólida.
        // Só para coisas baixas (até 2 pixels): no meio da grama ou das flores ela fica no chão.
        pos.set(Math.floor(x[i]), Math.floor(top + 0.0005), Math.floor(z[i]));
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        if (!shape.isEmpty()) {
            double visual = pos.getY() + shape.max(Direction.Axis.Y);
            if (visual > top && visual - top <= THIN_SURFACE) {
                top = visual;
            }
        }
        int pixels = Sprite.SIZE[sprite[i]];
        kind[i] = (byte) Kind.RESTING.ordinal();
        // Fica onde caiu e do jeito que estava girando, sem pular para a grade (neste tick o desenho
        // ainda termina o último pedacinho do caminho e do giro)
        y[i] = oy[i] = top + REST_LIFT;
        vx[i] = vy[i] = vz[i] = 0;
        pushX[i] = pushY[i] = pushZ[i] = 0;
        baseSize[i] = pixels / 32f;   // pixels do mesmo tamanho dos do chão
        size[i] = oSize[i] = baseSize[i];
        age[i] = 1;
        life[i] = 1 + Math.round(REST_TICKS_MIN + REST_TICKS_EXTRA * now.detail);
        onGround[i] = true;
    }

    // Deitada no chão: espera alguém chutar ou uma rajada levantar
    private boolean rest(ClientLevel level, Conditions now, int i, float wx, float wz) {
        vx[i] = vy[i] = vz[i] = 0;
        size[i] = oSize[i] = baseSize[i];
        if (age[i] % 10 == 0) {
            if (!Double.isNaN(solidTop(level, x[i], y[i] + 0.01, z[i]))) {
                return false; // puseram um bloco em cima
            }
            if (!restingSupported(level, i)) {
                launch(i, 0, 0, 0); // o chão sumiu: cai
                return isNear(now, i);
            }
        }
        int m = kicker(i);
        if (m >= 0) {
            kick(i, m);
            return isNear(now, i);
        }
        float wind = (float) Math.sqrt(wx * wx + wz * wz);
        if (wind > LIFT_WIND && chance((wind - LIFT_WIND) * LIFT_CHANCE)) {
            launch(i, wx * 1.6f + (float) random.nextGaussian() * 0.02f, 0.05f + wind * 0.3f,
                    wz * 1.6f + (float) random.nextGaussian() * 0.02f);
        }
        return isNear(now, i);
    }

    private boolean restingSupported(ClientLevel level, int i) {
        pos.set(Math.floor(x[i]), Math.floor(y[i] - REST_LIFT - 0.01), Math.floor(z[i]));
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        if (shape.isEmpty()) {
            return false;
        }
        double top = pos.getY() + shape.max(Direction.Axis.Y);
        return Math.abs(top + REST_LIFT - y[i]) < 0.05;
    }

    // Quem está andando com o pé em cima da folha (ou -1)
    private int kicker(int i) {
        for (int m = 0; m < Movers.count; m++) {
            if (!Movers.onGround[m] || Movers.boat[m] || Movers.speed[m] < KICK_SPEED) {
                continue;
            }
            double dy = y[i] - Movers.y[m];
            if (dy < -0.3 || dy > 0.5) {
                continue;
            }
            double reach = Movers.width[m] * 0.5 + KICK_REACH;
            double dx = x[i] - Movers.x[m], dz = z[i] - Movers.z[m];
            if (dx * dx + dz * dz < reach * reach) {
                return m;
            }
        }
        return -1;
    }

    // Para longe do pé e um pouco para onde ele anda; mais rápido, mais longe e mais alto
    private void kick(int i, int m) {
        double dx = x[i] - Movers.x[m], dz = z[i] - Movers.z[m];
        double distance = Math.sqrt(dx * dx + dz * dz);
        float awayX, awayZ;
        if (distance < 0.01) {
            double angle = random.nextDouble() * Math.PI * 2;
            awayX = (float) Math.cos(angle);
            awayZ = (float) Math.sin(angle);
        } else {
            awayX = (float) (dx / distance);
            awayZ = (float) (dz / distance);
        }
        float speed = Movers.speed[m];
        float dirX = awayX * 0.6f + Movers.vx[m] / speed * 0.4f, dirZ = awayZ * 0.6f + Movers.vz[m] / speed * 0.4f;
        float length = (float) Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (length < 0.01f) {
            dirX = awayX;
            dirZ = awayZ;
            length = 1;
        }
        float push = 0.04f + speed * 0.55f + random.nextFloat() * 0.03f;
        float up = Math.min(0.22f, 0.06f + speed * 0.35f + random.nextFloat() * 0.03f);
        launch(i, dirX / length * push, up, dirZ / length * push);
    }

    private void launch(int i, float launchX, float launchY, float launchZ) {
        kind[i] = (byte) Kind.KICKED.ordinal();
        vx[i] = launchX;
        vy[i] = launchY;
        vz[i] = launchZ;
        pushX[i] = pushY[i] = pushZ[i] = 0;
        age[i] = 1;
        life[i] = Kind.KICKED.life;
        onGround[i] = false;
        freeCell[i] = Long.MIN_VALUE;
    }

    // Na água: o vento leva 10% (no ar leva tudo), quem nada perto empurra pela metade,
    // e a velocidade muda 5% por tick (uns 2 s para parar). Gira uma volta a cada 45 s, mais quando desliza.
    private static final float WATER_WIND = 0.1f, WATER_PUSH = 0.5f, WATER_GLIDE = 0.05f;
    private static final float WATER_SPIN = TWO_PI / 900, WATER_SPIN_PER_BLOCK = 3;

    private void toFloating(int i, float surface) {
        kind[i] = (byte) Kind.FLOATING.ordinal();
        vx[i] *= 0.3f;                              // a água segura: sobra só um pouco do embalo da queda
        vz[i] *= 0.3f;
        vy[i] = random.nextBoolean() ? 1 : -1;      // para que lado gira (na água o vy não é usado)
        extra[i] = surface;
        y[i] = oy[i] = surface;
        age[i] = Kind.FLOATING.fadeIn;              // já estava grande, não encolhe ao cair na água
        life[i] = Kind.FLOATING.life;
        size[i] = oSize[i] = baseSize[i];
        onGround[i] = false;
    }

    // Anda na água sem sair dela; sobe e desce um pouquinho
    private void floatOnWater(ClientLevel level, int i, float a) {
        double surface = extra[i];
        double nx = x[i] + vx[i], nz = z[i] + vz[i];
        if (!isWaterAt(level, nx, surface - 0.1, z[i])) {
            nx = x[i];
            vx[i] = 0;                              // encostou na margem
        }
        if (!isWaterAt(level, nx, surface - 0.1, nz)) {
            nz = z[i];
            vz[i] = 0;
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
        size[i] = baseSize[i] * k.scaleAt(age[i], life[i]);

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
    private boolean passLeaves;   // a partícula que está andando agora atravessa folhas

    // Altura do topo do bloco se o ponto está dentro dele, ou NaN se está livre (deixa "pos" no bloco)
    private double solidTop(ClientLevel level, double px, double py, double pz) {
        pos.set(Math.floor(px), Math.floor(py), Math.floor(pz));
        BlockState state = level.getBlockState(pos);
        if (passLeaves && state.getBlock() instanceof LeavesBlock) {
            emptyShape = false; // não guarda como bloco vazio
            return Double.NaN;
        }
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
        baseSize[to] = baseSize[from];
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
        pushX[to] = pushX[from];
        pushY[to] = pushY[from];
        pushZ[to] = pushZ[from];
    }

    // ------------------ DESENHAR ------------------

    /** forward é para onde a câmera olha; o que fica atrás dela não é desenhado. */
    void draw(RainDrawer.Sink sink, double camX, double camY, double camZ,
              float forwardX, float forwardY, float forwardZ, float partialTick) {
        for (int i = 0; i < count; i++) {
            float half = oSize[i] + (size[i] - oSize[i]) * partialTick;
            if (half < 0.002f) {
                continue;
            }
            Kind k = KINDS[kind[i]];
            float px = (float) (ox[i] + (x[i] - ox[i]) * partialTick - camX);
            float py = (float) (oy[i] + (y[i] - oy[i]) * partialTick - camY);
            float pz = (float) (oz[i] + (z[i] - oz[i]) * partialTick - camZ);
            if (px * forwardX + py * forwardY + pz * forwardZ < -1) {
                continue; // atrás da câmera
            }
            float alpha = 1;
            if (k == Kind.SNOWFLAKE) {
                alpha = 1 - (float) Math.sqrt(px * px + py * py + pz * pz) / SNOW_RADIUS;
                if (alpha < 0.1f) {
                    continue; // o jogo apagaria mesmo
                }
            } else if (k == Kind.RESTING) {
                // Deitada some apagando, sem encolher (os pixels continuam do tamanho dos do chão)
                alpha = Kind.RESTING.scaleAt(age[i], life[i]);
                if (alpha < 0.1f) {
                    continue;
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
                    if (k == Kind.RESTING) {
                        // No chão só se vê de cima: só o lado virado para cima (metade dos quadrados)
                        quad(sink, px, py, pz, -cos, 0, -sin, -sin, 0, cos, u1, v0, u0, v1, color, light[i]);
                    } else {
                        twoSided(sink, px, py, pz, cos, 0, sin, -sin, 0, cos, u0, v0, u1, v1, color, light[i]);
                    }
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
