package com.medero.rural.festival.client.ambiente;

import com.medero.rural.festival.RuralFestival;
import net.minecraft.resources.Identifier;

import java.util.Arrays;

/**
 * Uma folha de pixels que o mod redesenha enquanto o jogo roda. Cada bloco com trilha na neve ou
 * ondinhas na água ganha um quadrado de 16x16 aqui, um pixel para cada pixel do bloco, e é desenhado
 * com um quadrado só por cima do bloco. Quem desenha escreve as cores e marca o quadrado; uma vez
 * por tick os quadrados marcados vão para a placa de vídeo (no jogo, pelo {@link PixelTexture}).
 */
public final class PixelAtlas {

    /** O nome da textura no jogo. */
    public static final Identifier TEXTURE = RuralFestival.id("dynamic/pixels");

    public static final int TILE = 16, COLUMNS = 32, SIZE = TILE * COLUMNS, SLOTS = COLUMNS * COLUMNS;
    public static final int TILE_PIXELS = TILE * TILE;

    /** Quem manda os pixels para a placa de vídeo. */
    public interface Uploader {
        /** Cria a textura na primeira vez; falso se não deu (aí trilha e ondas ficam desligadas). */
        boolean ready();

        /** Manda um quadrado: 256 cores ARGB a partir de "offset", linha por linha. */
        void upload(int slot, int[] argb, int offset);

        /** Manda uma linha inteira da folha (32 quadrados seguidos, a partir do quadrado row * 32). */
        void uploadRow(int row, int[] argb);
    }

    // Com tantos quadrados mudados na mesma linha, manda a linha inteira de uma vez (menos idas à placa)
    private static final int ROW_BATCH = 4;
    private final int[] rowDirty = new int[COLUMNS];

    private static Uploader uploader;

    final int[] pixels = new int[SLOTS * TILE_PIXELS];
    private final boolean[] dirty = new boolean[SLOTS];
    private final int[] dirtyList = new int[SLOTS];
    private final int[] free = new int[SLOTS];
    private int dirtyCount, freeCount;
    private boolean available;

    public PixelAtlas() {
        reset();
    }

    public static void setUploader(Uploader newUploader) {
        uploader = newUploader;
    }

    /** Devolve todos os quadrados (trocou de mundo ou desligou tudo). */
    public void reset() {
        freeCount = SLOTS;
        for (int i = 0; i < SLOTS; i++) {
            free[i] = SLOTS - 1 - i;
        }
        Arrays.fill(dirty, false);
        dirtyCount = 0;
    }

    /** A textura existe e dá para desenhar com ela? Pergunta de novo a cada tick. */
    public boolean prepare() {
        available = uploader != null && uploader.ready();
        return available;
    }

    public boolean available() {
        return available;
    }

    /** Um quadrado livre, ou -1 se acabaram. */
    public int take() {
        return freeCount > 0 ? free[--freeCount] : -1;
    }

    public void give(int slot) {
        if (slot >= 0) {
            free[freeCount++] = slot;
        }
    }

    public int freeSlots() {
        return freeCount;
    }

    public int[] pixels() {
        return pixels;
    }

    public static int offset(int slot) {
        return slot * TILE_PIXELS;
    }

    public void markDirty(int slot) {
        if (!dirty[slot]) {
            dirty[slot] = true;
            dirtyList[dirtyCount++] = slot;
        }
    }

    /** Manda os quadrados mudados para a placa de vídeo. */
    public void flush() {
        if (available) {
            Arrays.fill(rowDirty, 0);
            for (int k = 0; k < dirtyCount; k++) {
                rowDirty[dirtyList[k] / COLUMNS]++;
            }
            for (int row = 0; row < COLUMNS; row++) {
                if (rowDirty[row] >= ROW_BATCH) {
                    uploader.uploadRow(row, pixels);
                }
            }
            for (int k = 0; k < dirtyCount; k++) {
                int slot = dirtyList[k];
                dirty[slot] = false;
                if (rowDirty[slot / COLUMNS] < ROW_BATCH) {
                    uploader.upload(slot, pixels, offset(slot));
                }
            }
        } else {
            for (int k = 0; k < dirtyCount; k++) {
                dirty[dirtyList[k]] = false;
            }
        }
        dirtyCount = 0;
    }

    // Onde fica o quadrado na textura (de 0 a 1); um fio para dentro, para não pegar o vizinho
    private static final float EDGE = 0.01f / SIZE;

    public static float u0(int slot) {
        return (slot % COLUMNS) * TILE / (float) SIZE + EDGE;
    }

    public static float v0(int slot) {
        return (slot / COLUMNS) * TILE / (float) SIZE + EDGE;
    }

    public static float u1(int slot) {
        return ((slot % COLUMNS) + 1) * TILE / (float) SIZE - EDGE;
    }

    public static float v1(int slot) {
        return ((slot / COLUMNS) + 1) * TILE / (float) SIZE - EDGE;
    }

    /** Quem recebe os vértices (os mesmos quadrados das partículas). */
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, int color, int light);
    }

    /** Um quadrado deitado de (x, z) a (x + 1, z + 1), virado para cima, com o desenho do slot. */
    static void flatTile(Sink sink, float x, float y, float z, int slot, int color, int light) {
        float u0 = u0(slot), v0 = v0(slot), u1 = u1(slot), v1 = v1(slot);
        // Noroeste, sudoeste, sudeste, nordeste: visto de cima, no sentido certo (o lado de baixo não aparece)
        sink.vertex(x, y, z, u0, v0, color, light);
        sink.vertex(x, y, z + 1, u0, v1, color, light);
        sink.vertex(x + 1, y, z + 1, u1, v1, color, light);
        sink.vertex(x + 1, y, z, u1, v0, color, light);
    }
}
