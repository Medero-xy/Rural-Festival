package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.RuralFestival;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/**
 * Compatibilidade com shaders. Com um shader ligado, o Iris só desenha o que está registrado nele.
 * É feito por reflexão para o mod funcionar com ou sem o Iris instalado.
 */
final class IrisCompat {

    private IrisCompat() {
    }

    static void register(RenderPipeline... pipelines) {
        if (!FabricLoader.getInstance().isModLoaded("iris")) {
            return;
        }
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Class<?> program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            Method assign = api.getMethod("assignPipeline", RenderPipeline.class, program);
            Object iris = api.getMethod("getInstance").invoke(null);
            // Não pode ser CLOUDS: esse programa só entende os dados das nuvens do Minecraft
            Object basic = program.getField("BASIC").get(null);
            for (RenderPipeline pipeline : pipelines) {
                assign.invoke(iris, pipeline, basic);
            }
        } catch (ReflectiveOperationException e) {
            RuralFestival.LOGGER.warn("Não deu para registrar as nuvens no Iris", e);
        }
    }
}
