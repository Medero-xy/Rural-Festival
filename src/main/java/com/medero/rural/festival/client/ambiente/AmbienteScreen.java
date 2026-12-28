package com.medero.rural.festival.client.ambiente;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Tela de opções dos efeitos visuais, no estilo das telas de opções do Minecraft.
 * Abre pelo ModMenu ou pela tecla "Abrir efeitos visuais" (em Controles).
 * Cada mudança vale na hora e já fica salva.
 */
public final class AmbienteScreen extends Screen {

    // Bem junto, para caber tudo até na menor tela do jogo (240 de altura)
    private static final int BUTTON_WIDTH = 150, BUTTON_HEIGHT = 20, GAP = 10, ROW = 22, SECTION = 14;
    private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFA0A0A0, YELLOW = 0xFFFFD25A;
    private static final String KEY = "ruralfestival.ambiente.";

    private final Screen parent;
    private int left, right, natureLabelY, interactionLabelY;
    private Button presetButton, qualityButton, leavesButton, flakesButton, rainButton, cloudsButton, swayButton;
    private Button groundLeavesButton, footprintsButton, mobsButton, waterButton;

    public AmbienteScreen(Screen parent) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        left = this.width / 2 - BUTTON_WIDTH - GAP / 2;
        right = this.width / 2 + GAP / 2;

        int y = 32;
        presetButton = button(left, y, "preset", b -> {
            config().apply(config().preset.next());
            changed();
        });
        qualityButton = button(right, y, "quality", b -> {
            config().quality = config().quality.next();
            config().changed();
            changed();
        });

        y += ROW + SECTION;
        natureLabelY = y - 11;
        leavesButton = button(left, y, "falling_leaves", b -> {
            config().fallingLeaves = !config().fallingLeaves;
            config().changed();
            changed();
        });
        flakesButton = button(right, y, "snowflakes", b -> {
            config().snowflakes = !config().snowflakes;
            config().changed();
            changed();
        });
        y += ROW;
        rainButton = button(left, y, "distant_rain", b -> {
            config().distantRain = !config().distantRain;
            config().changed();
            changed();
        });
        cloudsButton = button(right, y, "clouds", b -> nextClouds());
        y += ROW;
        swayButton = button(left, y, "foliage_sway", b -> {
            config().foliageSway = !config().foliageSway;
            config().changed();
            changed();
        });

        y += ROW + SECTION;
        interactionLabelY = y - 11;
        groundLeavesButton = button(left, y, "ground_leaves", b -> {
            config().groundLeaves = !config().groundLeaves;
            config().changed();
            changed();
        });
        footprintsButton = button(right, y, "footprints", b -> {
            config().footprints = !config().footprints;
            config().changed();
            changed();
        });
        y += ROW;
        mobsButton = button(left, y, "mobs_interact", b -> {
            config().mobsInteract = !config().mobsInteract;
            config().changed();
            changed();
        });
        waterButton = button(right, y, "water_ripples", b -> {
            config().waterRipples = !config().waterRipples;
            config().changed();
            changed();
        });

        int bottom = this.height - 26;
        this.addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), b -> {
            config().apply(AmbienteConfig.Preset.HIGH);
            changed();
        }).bounds(left, bottom, BUTTON_WIDTH, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(right, bottom, BUTTON_WIDTH, BUTTON_HEIGHT).build());

        refresh();
    }

    private Button button(int x, int y, String name, Button.OnPress press) {
        Button button = this.addRenderableWidget(Button.builder(CommonComponents.EMPTY, press)
                .bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT).build());
        button.setTooltip(Tooltip.create(Component.translatable(KEY + name + ".tooltip")));
        return button;
    }

    private static AmbienteConfig config() {
        return Ambiente.config();
    }

    // Vale na hora e já salva: não depende de como a tela é fechada
    private void changed() {
        Ambiente.save();
        refresh();
    }

    private void refresh() {
        AmbienteConfig config = config();
        presetButton.setMessage(option("preset", Component.translatable(KEY + "preset." + lower(config.preset))));
        qualityButton.setMessage(option("quality", Component.translatable(KEY + "quality." + lower(config.quality))));
        leavesButton.setMessage(option("falling_leaves", onOff(config.fallingLeaves)));
        flakesButton.setMessage(option("snowflakes", onOff(config.snowflakes)));
        rainButton.setMessage(option("distant_rain", onOff(config.distantRain)));
        cloudsButton.setMessage(option("clouds", cloudsName(this.minecraft.options.cloudStatus().get())));
        groundLeavesButton.setMessage(option("ground_leaves", onOff(config.groundLeaves)));
        footprintsButton.setMessage(option("footprints", onOff(config.footprints)));
        mobsButton.setMessage(option("mobs_interact", onOff(config.mobsInteract)));
        waterButton.setMessage(option("water_ripples", onOff(config.waterRipples)));
        swayButton.setMessage(option("foliage_sway", onOff(config.foliageSway)));
    }

    // A opção "Nuvens" do Minecraft: as nuvens do mod seguem ela
    private void nextClouds() {
        CloudStatus[] all = CloudStatus.values();
        CloudStatus now = this.minecraft.options.cloudStatus().get();
        this.minecraft.options.cloudStatus().set(all[(now.ordinal() + 1) % all.length]);
        this.minecraft.options.save();
        refresh();
    }

    private static Component cloudsName(CloudStatus status) {
        return switch (status.name()) {
            case "OFF", "FAST", "FANCY" -> Component.translatable(KEY + "clouds." + lower(status));
            default -> Component.literal(status.name());
        };
    }

    private static Component option(String name, Component value) {
        return Component.translatable(KEY + "option", Component.translatable(KEY + name), value);
    }

    private static Component onOff(boolean on) {
        return Component.translatable(KEY + (on ? "on" : "off"));
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 12, WHITE);
        graphics.text(this.font, Component.translatable(KEY + "section.nature"), left, natureLabelY, GRAY);
        graphics.text(this.font, Component.translatable(KEY + "section.interaction"), left, interactionLabelY, GRAY);
        if (Ambiente.shaderPackActive()) {
            graphics.centeredText(this.font, Component.translatable(KEY + "shader_pack"), this.width / 2, this.height - 38, YELLOW);
        }
    }

    @Override
    public void onClose() {
        Ambiente.save();
        this.minecraft.gui.setScreen(parent);
    }
}
