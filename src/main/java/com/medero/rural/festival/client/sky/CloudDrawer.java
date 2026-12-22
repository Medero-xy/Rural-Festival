package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.climate.CloudShape;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Desenha as nuvens e a chuva distante de um quadro. x, y e z são a posição da malha em relação
 * à câmera, e forward é para onde a câmera olha.
 */
public record CloudDrawer(CloudMesh mesh, float x, float y, float z, float range,
                          float forwardX, float forwardY, float forwardZ,
                          Tint light, Tint fog, float fogStart, float fogEnd, float[] lean, float time) {

    /** Uma cor: a luz do dia ou a névoa do horizonte. */
    public record Tint(float red, float green, float blue) {
    }

    // Luz de cada lado do bloco
    private static final float TOP = 1.2f, EAST_WEST = 0.94f, NORTH_SOUTH = 0.86f, BOTTOM = 0.76f;
    private static final float SHADED_HEIGHT = 28.0f; // até onde a sombra de baixo sobe pelos lados

    // Chuva
    private static final float NEAR_START = 20.0f, NEAR_END = 72.0f; // perto, as colunas de chuva desenham
    private static final float GROUND = 50.0f, HORIZON = 62.0f;

    // ------------------ NUVENS ------------------

    public void drawClouds(VertexConsumer buffer) {
        for (CloudMesh.Box box : mesh.boxes()) {
            CloudShape.Cell cell = box.cell();
            float x1 = x + box.x(), x2 = x1 + box.size();
            float z1 = z + box.z(), z2 = z1 + box.size();
            float y1 = y + cell.bottom(), y2 = y + cell.top();

            float alpha = cell.opacity() * fade(distance((x1 + x2) / 2, (z1 + z2) / 2), range * 0.4f, range);
            float misty = mist((x1 + x2) / 2, (z1 + z2) / 2);
            if (alpha <= 0.01f || isBehindCamera((x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2, box.size() + y2 - y1)) {
                continue;
            }

            // Só os lados virados para a câmera
            if (y2 < 0) {
                int color = color(box, TOP, alpha, misty);
                vertex(buffer, x1, y2, z1, color);
                vertex(buffer, x1, y2, z2, color);
                vertex(buffer, x2, y2, z2, color);
                vertex(buffer, x2, y2, z1, color);
            }
            if (y1 > 0) {
                int color = color(box, BOTTOM, alpha, misty);
                vertex(buffer, x2, y1, z1, color);
                vertex(buffer, x2, y1, z2, color);
                vertex(buffer, x1, y1, z2, color);
                vertex(buffer, x1, y1, z1, color);
            }
            if (z1 > 0) side(buffer, box, box.north(), x1, z1, x2, z1, NORTH_SOUTH, alpha, misty);
            if (z2 < 0) side(buffer, box, box.south(), x2, z2, x1, z2, NORTH_SOUTH, alpha, misty);
            if (x1 > 0) side(buffer, box, box.west(), x1, z2, x1, z1, EAST_WEST, alpha, misty);
            if (x2 < 0) side(buffer, box, box.east(), x2, z1, x2, z2, EAST_WEST, alpha, misty);
        }
    }

    // Desenha só a parte do lado que a nuvem vizinha não esconde
    private void side(VertexConsumer buffer, CloudMesh.Box box, CloudShape.Cell neighbor,
                      float x1, float z1, float x2, float z2, float brightness, float alpha, float misty) {
        CloudShape.Cell cell = box.cell();
        boolean hidden = neighbor != null && neighbor.opacity() > cell.opacity() - 0.2f
                && neighbor.top() > cell.bottom() && neighbor.bottom() < cell.top();
        if (!hidden) {
            shadedWall(buffer, box, x1, z1, x2, z2, cell.bottom(), cell.top(), brightness, alpha, misty);
            return;
        }
        if (neighbor.top() < cell.top()) {
            shadedWall(buffer, box, x1, z1, x2, z2, neighbor.top(), cell.top(), brightness, alpha, misty);
        }
        if (neighbor.bottom() > cell.bottom()) {
            shadedWall(buffer, box, x1, z1, x2, z2, cell.bottom(), neighbor.bottom(), brightness, alpha, misty);
        }
    }

    // Os lados são mais escuros embaixo e clareiam conforme sobem
    private void shadedWall(VertexConsumer buffer, CloudMesh.Box box, float x1, float z1, float x2, float z2,
                            int from, int to, float brightness, float alpha, float misty) {
        int base = box.cell().bottom();
        float low = mix(BOTTOM, brightness, Math.min(1, (from - base) / SHADED_HEIGHT));
        float high = mix(BOTTOM, brightness, Math.min(1, (to - base) / SHADED_HEIGHT));
        int lowColor = color(box, low, alpha, misty), highColor = color(box, high, alpha, misty);
        wall(buffer, x1, z1, x2, z2, y + from, y + to, lowColor, lowColor, highColor, highColor);
    }

    // ------------------ CHUVA E NEVE DISTANTES ------------------

    public void drawRain(VertexConsumer buffer, Precipitation[] kinds) {
        float reach = Math.min(range, CloudMesh.RAIN_REACH);
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] == Precipitation.NONE) {
                continue;
            }
            CloudMesh.Slice slice = mesh.rain().get(i);
            float x1 = x + slice.x1(), x2 = x + slice.x2();
            float z1 = z + slice.z1(), z2 = z + slice.z2();
            float centerX = (x1 + x2) / 2, centerZ = (z1 + z2) / 2;
            float distance = distance(centerX, centerZ);
            float top = y + slice.top();
            if (distance > reach || isBehindCamera(centerX, top / 2, centerZ, 96 + Math.abs(top))) {
                continue;
            }

            // Fatia vista de lado não aparece: assim não dá para notar que são fatias
            float facing = Math.abs(slice.x1() == slice.x2() ? centerX : centerZ) / Math.max(1, distance);
            float gust = 0.9f + 0.1f * (float) Math.sin(time * 0.04f + slice.x1() * 0.013f + slice.z1() * 0.017f);
            float alpha = kinds[i].alpha * facing * facing * gust;
            float alpha1 = alpha * slice.strength1() * rainFade(distance(x1, z1), reach);
            float alpha2 = alpha * slice.strength2() * rainFade(distance(x2, z2), reach);
            if (alpha1 + alpha2 <= 0.004f) {
                continue;
            }

            // Longe a chuva se mistura com a névoa e some antes de tocar o horizonte
            float far = Math.clamp((distance - 160) / 420, 0.0f, 1.0f);
            float haze = Math.max(0.45f * Math.min(1, distance / reach), mist(centerX, centerZ));
            float red = mix(kinds[i].red * light.red(), fog.red(), haze);
            float green = mix(kinds[i].green * light.green(), fog.green(), haze);
            float blue = mix(kinds[i].blue * light.blue(), fog.blue(), haze);

            float bottom = y + mix(GROUND, HORIZON, far);
            float middle = bottom + (top - bottom) * 0.45f;
            float middleAlpha = mix(0.85f, 0.7f, far), bottomAlpha = 0.12f; // fraca embaixo, para não marcar o chão
            int top1 = argb(alpha1, red, green, blue), top2 = argb(alpha2, red, green, blue);
            int middle1 = argb(alpha1 * middleAlpha, red, green, blue), middle2 = argb(alpha2 * middleAlpha, red, green, blue);
            int bottom1 = argb(alpha1 * bottomAlpha, red, green, blue), bottom2 = argb(alpha2 * bottomAlpha, red, green, blue);
            // Inclinada pelo vento, como a chuva de perto
            float middleX = lean[0] * (middle - bottom), middleZ = lean[1] * (middle - bottom);
            float topX = lean[0] * (top - bottom), topZ = lean[1] * (top - bottom);
            slanted(buffer, x1, z1, x2, z2, middle, top, middleX, middleZ, topX, topZ, middle1, middle2, top1, top2);
            slanted(buffer, x1, z1, x2, z2, bottom, middle, 0, 0, middleX, middleZ, bottom1, bottom2, middle1, middle2);
        }
    }

    private static float rainFade(float distance, float reach) {
        return Math.clamp((distance - NEAR_START) / (NEAR_END - NEAR_START), 0.0f, 1.0f) * fade(distance, reach * 0.55f, reach);
    }

    // ------------------ AJUDANTES ------------------

    // Uma parede cujo topo está deslocado em relação à base
    private static void slanted(VertexConsumer buffer, float x1, float z1, float x2, float z2, float y1, float y2,
                                float lowX, float lowZ, float highX, float highZ, int low1, int low2, int high1, int high2) {
        vertex(buffer, x1 + lowX, y1, z1 + lowZ, low1);
        vertex(buffer, x1 + highX, y2, z1 + highZ, high1);
        vertex(buffer, x2 + highX, y2, z2 + highZ, high2);
        vertex(buffer, x2 + lowX, y1, z2 + lowZ, low2);
    }

    // A cor 1 é do canto (x1, z1) e a cor 2 do canto (x2, z2)
    private static void wall(VertexConsumer buffer, float x1, float z1, float x2, float z2, float y1, float y2,
                             int low1, int low2, int high1, int high2) {
        vertex(buffer, x1, y1, z1, low1);
        vertex(buffer, x1, y2, z1, high1);
        vertex(buffer, x2, y2, z2, high2);
        vertex(buffer, x2, y1, z2, low2);
    }

    private static void vertex(VertexConsumer buffer, float x, float y, float z, int color) {
        buffer.addVertex(x, y, z).setColor(color);
    }

    // 1 até start, e daí vai sumindo aos poucos até end
    private static float fade(float distance, float start, float end) {
        float amount = Math.clamp((distance - start) / (end - start), 0.0f, 1.0f);
        return 1 - amount * amount * (3 - 2 * amount);
    }

    private static float distance(float dx, float dz) {
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private boolean isBehindCamera(float dx, float dy, float dz, float radius) {
        return dx * forwardX + dy * forwardY + dz * forwardZ < -radius;
    }

    // Na chuva forte e dentro de nuvens, o que está longe se mistura com a névoa. Conta só a
    // distância no chão, para a nuvem logo acima continuar aparecendo na tempestade.
    private float mist(float dx, float dz) {
        float distance = distance(dx, dz);
        return Math.clamp((distance - fogStart) / (fogEnd - fogStart), 0.0f, 1.0f);
    }

    private int color(CloudMesh.Box box, float brightness, float alpha, float misty) {
        return argb(alpha,
                mix(box.red() * brightness * light.red(), fog.red(), misty),
                mix(box.green() * brightness * light.green(), fog.green(), misty),
                mix(box.blue() * brightness * light.blue(), fog.blue(), misty));
    }

    private static int argb(float alpha, float red, float green, float blue) {
        return channel(alpha) << 24 | channel(red) << 16 | channel(green) << 8 | channel(blue);
    }

    private static int channel(float value) {
        return (int) (Math.clamp(value, 0.0f, 1.0f) * 255);
    }

    private static float mix(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
