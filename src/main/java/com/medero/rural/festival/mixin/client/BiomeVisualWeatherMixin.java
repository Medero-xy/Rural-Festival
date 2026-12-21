package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
public abstract class BiomeVisualWeatherMixin {

    @Inject(method = "getBaseTemperature", at = @At("HEAD"), cancellable = true)
    private void injectVisualWeatherType(CallbackInfoReturnable<Float> cir) {

        if (Minecraft.getInstance().level != null && Minecraft.getInstance().player != null) {

            // Só alteramos na hora de desenhar a tela (Render thread)
            if (Thread.currentThread().getName().equals("Render thread")) {

                // Pegamos a estação global do mundo atual
                Season currentSeason = SeasonManager.getCurrentSeason(Minecraft.getInstance().level);

                // Se for inverno, forçamos o valor de temperatura visual a ser frio (-0.75f).
                // Isso garante que QUALQUER bloco do Minecraft que decida desenhar clima (seja perto ou longe do jogador)
                // vai desenhar Neve em vez de Chuva. Biomas que não têm clima (Savana/Deserto) já barram o clima em outro método,
                // então forçar a temperatura aqui não fará chover na Savana, apenas forçará a chuva da Floresta vizinha a virar Neve.
                if (currentSeason == Season.WINTER || SeasonManager.isLateAutumn(Minecraft.getInstance().level)) {
                    cir.setReturnValue(-0.75f);
                }
            }
        }
    }
}