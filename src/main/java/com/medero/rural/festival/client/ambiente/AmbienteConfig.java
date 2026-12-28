package com.medero.rural.festival.client.ambiente;

import com.medero.rural.festival.RuralFestival;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Properties;

/**
 * As opções dos efeitos visuais, salvas em config/ruralfestival-visual.properties.
 * Uma predefinição escolhe tudo de uma vez; mexer numa opção sozinha vira "Personalizada",
 * e voltar a combinar com uma predefinição volta para ela.
 */
public final class AmbienteConfig {

    public static final String FILE = "ruralfestival-visual.properties";

    /** Quanto de cada efeito: partículas, distância e, nas próximas fases, resolução. */
    public enum Quality {
        LOW(0.25f), MEDIUM(0.5f), HIGH(1.0f);

        public final float detail;

        Quality(float detail) {
            this.detail = detail;
        }

        Quality next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum Preset {
        LOW, MEDIUM, HIGH, CUSTOM;

        // A personalizada não entra na volta do botão: ela aparece sozinha
        Preset next() {
            return switch (this) {
                case LOW -> MEDIUM;
                case MEDIUM -> HIGH;
                case HIGH, CUSTOM -> LOW;
            };
        }
    }

    private static final Preset[] REAL_PRESETS = {Preset.LOW, Preset.MEDIUM, Preset.HIGH};

    public Preset preset = Preset.HIGH;
    public Quality quality = Quality.HIGH;

    // Efeitos que já existiam
    public boolean fallingLeaves = true;
    public boolean snowflakes = true;
    public boolean distantRain = true;

    // Fase 1a: interação
    public boolean groundLeaves = true;   // folhas ficam no chão e são chutadas
    public boolean footprints = true;     // pegadas e pó na neve e na areia
    public boolean mobsInteract = true;   // mobs também chutam folhas e deixam pegadas

    // Fase 1b
    public boolean waterRipples = true;   // rastro e ondinhas na água

    // Fase 3
    public boolean foliageSway = true;    // folhas, grama e flores balançando em pixel (no shader de blocos)

    /** Põe tudo como a predefinição manda. */
    public void apply(Preset chosen) {
        preset = chosen;
        switch (chosen) {
            case LOW -> {
                set(Quality.LOW, true, true, false);
                interaction(true, true, false);
                waterRipples = false;
                foliageSway = false;
            }
            case MEDIUM -> {
                set(Quality.MEDIUM, true, true, true);
                interaction(true, true, true);
                waterRipples = true;
                foliageSway = true;
            }
            case HIGH -> {
                set(Quality.HIGH, true, true, true);
                interaction(true, true, true);
                waterRipples = true;
                foliageSway = true;
            }
            case CUSTOM -> {
            }
        }
    }

    private void set(Quality quality, boolean fallingLeaves, boolean snowflakes, boolean distantRain) {
        this.quality = quality;
        this.fallingLeaves = fallingLeaves;
        this.snowflakes = snowflakes;
        this.distantRain = distantRain;
    }

    private void interaction(boolean groundLeaves, boolean footprints, boolean mobsInteract) {
        this.groundLeaves = groundLeaves;
        this.footprints = footprints;
        this.mobsInteract = mobsInteract;
    }

    /** Depois de mexer numa opção: fica na predefinição que combina com tudo, ou vira personalizada. */
    public void changed() {
        preset = matchingPreset();
    }

    Preset matchingPreset() {
        AmbienteConfig test = new AmbienteConfig();
        for (Preset candidate : REAL_PRESETS) {
            test.apply(candidate);
            if (sameChoices(test)) {
                return candidate;
            }
        }
        return Preset.CUSTOM;
    }

    boolean sameChoices(AmbienteConfig other) {
        return quality == other.quality
                && fallingLeaves == other.fallingLeaves
                && snowflakes == other.snowflakes
                && distantRain == other.distantRain
                && groundLeaves == other.groundLeaves
                && footprints == other.footprints
                && mobsInteract == other.mobsInteract
                && waterRipples == other.waterRipples
                && foliageSway == other.foliageSway;
    }

    // ------------------ ARQUIVO ------------------

    /** Lê o arquivo; se não existir ou estiver estragado, usa o padrão (predefinição alta). */
    public static AmbienteConfig load(Path file) {
        AmbienteConfig config = new AmbienteConfig();
        if (!Files.exists(file)) {
            return config;
        }
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            RuralFestival.LOGGER.warn("Não deu para ler {}, usando as opções padrão", file, e);
            return config;
        }

        // Primeiro a predefinição (assim opções novas de versões futuras já vêm certas),
        // depois o que estiver escrito no arquivo
        Preset saved = parse(Preset.class, values.getProperty("preset"), Preset.CUSTOM);
        if (saved != Preset.CUSTOM) {
            config.apply(saved);
        }
        config.quality = parse(Quality.class, values.getProperty("quality"), config.quality);
        config.fallingLeaves = bool(values, "falling_leaves", config.fallingLeaves);
        config.snowflakes = bool(values, "snowflakes", config.snowflakes);
        config.distantRain = bool(values, "distant_rain", config.distantRain);
        config.groundLeaves = bool(values, "ground_leaves", config.groundLeaves);
        config.footprints = bool(values, "footprints", config.footprints);
        config.mobsInteract = bool(values, "mobs_interact", config.mobsInteract);
        config.waterRipples = bool(values, "water_ripples", config.waterRipples);
        config.foliageSway = bool(values, "foliage_sway", config.foliageSway);
        config.changed();
        return config;
    }

    public void save(Path file) {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                writer.write("# Rural Festival - efeitos visuais\n");
                writer.write("# preset: low, medium, high ou custom (custom = escolhido opção por opção)\n");
                writer.write("preset=" + name(preset) + "\n");
                writer.write("# quality: low, medium ou high\n");
                writer.write("quality=" + name(quality) + "\n");
                writer.write("falling_leaves=" + fallingLeaves + "\n");
                writer.write("snowflakes=" + snowflakes + "\n");
                writer.write("distant_rain=" + distantRain + "\n");
                writer.write("ground_leaves=" + groundLeaves + "\n");
                writer.write("footprints=" + footprints + "\n");
                writer.write("mobs_interact=" + mobsInteract + "\n");
                writer.write("water_ripples=" + waterRipples + "\n");
                writer.write("foliage_sway=" + foliageSway + "\n");
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            RuralFestival.LOGGER.warn("Não deu para salvar {}", file, e);
        }
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String text, E fallback) {
        if (text == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static boolean bool(Properties values, String key, boolean fallback) {
        String text = values.getProperty(key);
        if (text == null) {
            return fallback;
        }
        text = text.trim();
        if (text.equalsIgnoreCase("true")) {
            return true;
        }
        return text.equalsIgnoreCase("false") ? false : fallback;
    }
}
