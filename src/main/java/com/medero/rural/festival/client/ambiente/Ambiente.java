package com.medero.rural.festival.client.ambiente;

import com.medero.rural.festival.RuralFestival;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.nio.file.Path;

/**
 * Os efeitos visuais opcionais do mod: as opções salvas e o que pode ficar ligado agora.
 * Tudo deste pacote fica separado do resto, para virar um mod próprio depois.
 */
public final class Ambiente {

    private static final int SHADER_CHECK_INTERVAL = 10; // ticks

    private static AmbienteConfig config = new AmbienteConfig();
    private static Path file;
    private static KeyMapping openKey;
    private static boolean shaderPack;
    private static int shaderCheckTimer;

    // O Iris, por reflexão: o mod funciona com ou sem ele instalado
    private static boolean irisLooked;
    private static Object irisApi;
    private static Method shaderPackInUse;

    private Ambiente() {
    }

    public static void init() {
        file = FabricLoader.getInstance().getConfigDir().resolve(AmbienteConfig.FILE);
        config = AmbienteConfig.load(file);

        // Sem tecla de fábrica: quem não tem o ModMenu escolhe uma em Controles
        KeyMapping.Category category = KeyMapping.Category.register(RuralFestival.id("main"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.ruralfestival.visual_settings",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientTickEvents.END_CLIENT_TICK.register(Ambiente::tick);
    }

    private static void tick(Minecraft client) {
        if (--shaderCheckTimer <= 0) {
            shaderCheckTimer = SHADER_CHECK_INTERVAL;
            shaderPack = irisShaderPackInUse();
        }
        while (openKey.consumeClick()) {
            if (client.gui.screen() == null) {
                client.gui.setScreen(new AmbienteScreen(null));
            }
        }
    }

    public static AmbienteConfig config() {
        return config;
    }

    public static void save() {
        if (file != null) {
            config.save(file);
        }
    }

    // ------------------ O QUE OS EFEITOS LEEM ------------------

    public static boolean fallingLeaves() {
        return config.fallingLeaves;
    }

    public static boolean snowflakes() {
        return config.snowflakes;
    }

    public static boolean distantRain() {
        return config.distantRain;
    }

    public static boolean groundLeaves() {
        return config.groundLeaves;
    }

    public static boolean footprints() {
        return config.footprints;
    }

    public static boolean mobsInteract() {
        return config.mobsInteract;
    }

    public static boolean foliageSway() {
        return config.foliageSway;
    }

    public static boolean waterRipples() {
        return config.waterRipples;
    }

    /** 1 na qualidade alta, 0.5 na média, 0.25 na baixa. */
    public static float detail() {
        return config.quality.detail;
    }

    /** Partículas também longe do jogador (entre 24 e 48 blocos). */
    public static boolean farParticles() {
        return config.quality != AmbienteConfig.Quality.LOW;
    }

    /**
     * Um shader do Iris está ligado? Aí os efeitos de tela (rota 2) e de blocos (rota 3) ficam
     * desligados, porque o shader já desenha os dele. Os do nosso desenho (rota 1) continuam.
     */
    public static boolean shaderPackActive() {
        return shaderPack;
    }

    /** Efeitos de tela (pós-processo) podem rodar agora? */
    public static boolean screenEffectsAllowed() {
        return !shaderPack;
    }

    /** Efeitos no shader de blocos podem rodar agora? */
    public static boolean blockShadersAllowed() {
        return !shaderPack;
    }

    private static boolean irisShaderPackInUse() {
        if (!irisLooked) {
            irisLooked = true;
            if (FabricLoader.getInstance().isModLoaded("iris")) {
                try {
                    Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    irisApi = api.getMethod("getInstance").invoke(null);
                    shaderPackInUse = api.getMethod("isShaderPackInUse");
                } catch (ReflectiveOperationException | LinkageError e) {
                    RuralFestival.LOGGER.warn("Não deu para perguntar ao Iris se há um shader ligado", e);
                }
            }
        }
        if (shaderPackInUse == null) {
            return false;
        }
        try {
            return (Boolean) shaderPackInUse.invoke(irisApi);
        } catch (ReflectiveOperationException | RuntimeException e) {
            shaderPackInUse = null;
            RuralFestival.LOGGER.warn("O Iris não respondeu se há um shader ligado", e);
            return false;
        }
    }
}
