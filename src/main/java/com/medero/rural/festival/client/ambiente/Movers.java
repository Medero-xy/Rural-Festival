package com.medero.rural.festival.client.ambiente;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Quem está andando perto do jogador neste tick: o próprio jogador, outros jogadores, barcos e,
 * se a opção deixar, os mobs. Folhas no chão, pegadas, pó e (depois) a água usam esta lista.
 * <p>
 * Também conta os passos de cada um: a cada passada completa, um pé toca o chão (um "passo"),
 * alternando o lado. Quem cai de uma certa altura e encosta no chão também gera um passo com impacto.
 * A lista é preenchida pelo {@link MoverScan}; aqui só fica a parte que não depende do Minecraft.
 */
public final class Movers {

    public static final int MAX = 64;

    /** O desenho da pegada: a redonda de 4x4 (quase todos) ou o pezinho de ave. */
    public static final byte NO_PRINT = 0, PRINT = 1, BIRD = 2;

    // ------------------ OS DESTE TICK ------------------

    public static int count;
    public static final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX]; // os pés
    public static final float[] vx = new float[MAX], vz = new float[MAX];   // quanto andou neste tick
    public static final float[] speed = new float[MAX];                     // blocos por tick, na horizontal
    public static final float[] width = new float[MAX], height = new float[MAX];
    public static final boolean[] onGround = new boolean[MAX], inWater = new boolean[MAX];
    public static final boolean[] sprinting = new boolean[MAX], boat = new boolean[MAX];
    public static final byte[] print = new byte[MAX];
    public static final float[] splash = new float[MAX];   // caiu na água neste tick: de que altura (0 = não)

    // Os passos deste tick: de quem, de que lado (-1 esquerdo, 1 direito) e com que força caiu (0 = andando)
    public static int steps;
    public static final int[] stepMover = new int[MAX * 2];
    public static final byte[] stepSide = new byte[MAX * 2];
    public static final float[] stepImpact = new float[MAX * 2];

    // ------------------ A PASSADA DE CADA UM ------------------

    private static final float MIN_STRIDE = 0.35f, MAX_STRIDE = 1.1f, STRIDE_PER_HEIGHT = 0.42f;
    private static final float TELEPORT = 2.5f;     // andou mais que isso num tick: não conta
    private static final double HARD_LANDING = 1.2; // queda que solta pó ao chegar no chão
    private static final int FORGET_AFTER = 40;     // ticks sem ver alguém

    private static final class Walk {
        double distance;
        byte side = 1;
        boolean wasOnGround = true, wasInWater;
        double fall;
        long seen;
    }

    private static final Map<Integer, Walk> WALKS = new HashMap<>();
    private static long tick;

    /** Quem procura no mundo: o {@link MoverScan} no jogo (nos testes, a lista vem pronta). */
    public interface Scanner {
        void scan(net.minecraft.client.Minecraft client);
    }

    private static Scanner scanner;

    private Movers() {
    }

    public static void setScanner(Scanner newScanner) {
        scanner = newScanner;
    }

    /** Refaz a lista deste tick. */
    public static void scan(net.minecraft.client.Minecraft client) {
        if (scanner != null) {
            scanner.scan(client);
        }
    }

    /** Começa a lista deste tick. */
    public static void begin() {
        count = 0;
        steps = 0;
        tick++;
    }

    /** Esquece todo mundo (trocou de mundo ou desligou). */
    public static void clear() {
        count = 0;
        steps = 0;
        WALKS.clear();
    }

    /**
     * Põe alguém na lista e conta os passos dele. vx/vz é quanto andou desde o tick passado;
     * fallDistance é a altura que vem caindo (0 no chão). Devolve a posição na lista, ou -1 se cheia.
     */
    public static int add(int id, double px, double py, double pz, float moveX, float moveZ, float entityWidth,
                          float entityHeight, boolean ground, boolean water, boolean sprint, double fallDistance,
                          byte printKind, boolean isBoat) {
        if (count >= MAX) {
            return -1;
        }
        int i = count++;
        float moved = (float) Math.sqrt(moveX * moveX + moveZ * moveZ);
        if (moved > TELEPORT) {
            moveX = moveZ = moved = 0;
        }
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        vx[i] = moveX;
        vz[i] = moveZ;
        speed[i] = moved;
        width[i] = entityWidth;
        height[i] = entityHeight;
        onGround[i] = ground;
        inWater[i] = water;
        sprinting[i] = sprint;
        print[i] = printKind;
        boat[i] = isBoat;

        Walk walk = WALKS.get(id);
        if (walk == null) {
            walk = new Walk();
            walk.wasInWater = water;   // quem já aparece nadando não "caiu" na água
            WALKS.put(id, walk);
        }
        walk.seen = tick;
        if (!ground) {
            walk.fall = Math.max(walk.fall, fallDistance);
        } else {
            if (!walk.wasOnGround && walk.fall >= HARD_LANDING) {
                step(i, walk, (float) walk.fall);   // chegou no chão depois de cair
            }
            walk.fall = 0;
            if (moved > 0.005f) {
                walk.distance += moved;
                float stride = stride(entityHeight);
                if (walk.distance >= stride) {
                    walk.distance %= stride;
                    step(i, walk, 0);
                }
            }
        }
        walk.wasOnGround = ground;
        // Entrou na água: o tamanho do anel depende de quanto caiu; na água a queda não conta mais
        splash[i] = water && !walk.wasInWater ? (float) walk.fall : 0;
        if (water) {
            walk.fall = 0;
        }
        walk.wasInWater = water;
        return i;
    }

    private static void step(int i, Walk walk, float impact) {
        if (steps >= stepMover.length) {
            return;
        }
        walk.side = (byte) -walk.side;
        stepMover[steps] = i;
        stepSide[steps] = walk.side;
        stepImpact[steps] = impact;
        steps++;
    }

    /** Termina a lista: esquece quem sumiu há um tempo. */
    public static void finish() {
        Iterator<Walk> it = WALKS.values().iterator();
        while (it.hasNext()) {
            if (tick - it.next().seen > FORGET_AFTER) {
                it.remove();
            }
        }
    }

    /** Tamanho da passada: bichos maiores dão passos mais longos. */
    public static float stride(float entityHeight) {
        return Math.max(MIN_STRIDE, Math.min(MAX_STRIDE, entityHeight * STRIDE_PER_HEIGHT));
    }

    static int remembered() {
        return WALKS.size();
    }
}
