package com.medero.rural.festival.season;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

public class SeasonHudOverlay implements HudRenderCallback {

    @Override
    public void onHudRender(DrawContext drawContext, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.world == null) return;

        Season currentSeason = SeasonManager.getCurrentSeason(client.world);
        int currentDayOfSeason = SeasonManager.getDayOfSeason(client.world);
        long timeOfDay = client.world.getTimeOfDay();
        long currentMinecraftDay = timeOfDay / 24000L;

        // Relógio
        long timeInDay = timeOfDay % 24000L;
        long hours = (timeInDay / 1000L + 6) % 24;
        long minutes = (timeInDay % 1000L) * 60 / 1000L;
        String timeString = String.format("%02d:%02d", hours, minutes);

        int dayIndex = (int) (currentMinecraftDay % 7);
        String[] dias = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};
        String dayString = dias[dayIndex];

        // Estação
        String seasonName;
        int seasonColor;
        switch (currentSeason) {
            case SPRING -> { seasonName = "Primavera " + currentDayOfSeason; seasonColor = 0xFFFF55FF; }
            case SUMMER -> { seasonName = "Verão " + currentDayOfSeason; seasonColor = 0xFFFFFF55; }
            case AUTUMN -> { seasonName = "Outono " + currentDayOfSeason; seasonColor = 0xFFFFAA00; }
            case WINTER -> { seasonName = "Inverno " + currentDayOfSeason; seasonColor = 0xFF55FFFF; }
            default -> { seasonName = "Primavera " + currentDayOfSeason; seasonColor = 0xFFFFFFFF; }
        }

        // ============================================
        // AJUSTES DE POSIÇÃO E TAMANHO
        // ============================================
        int imagemX = -26;
        int imagemY = -20;
        int tamanhoNaTela = 160;      // Tamanho que a flor aparece no jogo
        int tamanhoOriginalPng = 160; // Tamanho real do seu arquivo PNG

        // O X do texto não é mais 10. Ele é a posição da imagem + o tamanho dela + um espaço.
        int textoX = 30;
        int textoEstacaoY = 14;
        int textoRelogioY = 22;

        // ============================================
        // DESENHANDO NA TELA
        // ============================================

        // 1. Desenha o Ícone (Flor)
        Identifier iconTexture = Identifier.of("ruralfestival", "textures/gui/" + currentSeason.name().toLowerCase() + ".png");
        drawContext.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, iconTexture,
                imagemX, imagemY,
                0.0f, 0.0f,
                tamanhoNaTela, tamanhoNaTela,
                tamanhoOriginalPng, tamanhoOriginalPng);

        // ============================================
        // DESENHANDO O TEXTO COM TAMANHO MENOR
        // ============================================
        float escalaTexto = 0.7f; // 1.0f é o tamanho normal. 0.8f é 80% do tamanho. 0.5f seria a metade.

        // 1. "Salva" o tamanho normal da tela
        drawContext.getMatrices().pushMatrix();

        // 2. "Encolhe" a tela de acordo com a escala que escolhemos
        drawContext.getMatrices().scale(escalaTexto, escalaTexto);

        // Como encolhemos a tela, precisamos ajustar as posições dividindo pela escala
        // para que o texto continue na posição exata ao lado da imagem
        int textoXEscalado = (int) (textoX / escalaTexto);
        int textoEstacaoYEscalado = (int) (textoEstacaoY / escalaTexto);
        int textoRelogioYEscalado = (int) (textoRelogioY / escalaTexto);

        // 3. Desenha a Estação (ex: "Primavera 1")
        drawContext.drawTextWithShadow(client.textRenderer, seasonName, textoXEscalado, textoEstacaoYEscalado, seasonColor);

        // 4. Desenha o Relógio (ex: "SEG 12:05")
        String infoString = dayString.toUpperCase() + "   " + timeString;
        drawContext.drawTextWithShadow(client.textRenderer, infoString, textoXEscalado, textoRelogioYEscalado, 0xFFFFFFFF);

        // 5. "Restaura" a tela para o tamanho normal para não bugar o resto do jogo
        drawContext.getMatrices().popMatrix();
    }
}