package com.medero.rural.festival.client.colormap;

import com.medero.rural.festival.RuralFestival;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class SeasonColormapLoader implements SimpleSynchronousResourceReloadListener {

    public static final Identifier ID = Identifier.of("ruralfestival", "season_colormaps");
    private static final Map<String, int[]> COLORMAPS = new HashMap<>();

    @Override
    public Identifier getFabricId() {
        return ID;
    }

    public static int getSeasonalColor(String family, String season, double temperature, double humidity) {
        int[] pixels = COLORMAPS.get(family + "_" + season);

        if (pixels == null) return -1;

        humidity *= temperature;
        int x = (int) ((1.0 - temperature) * 255.0);
        int y = (int) ((1.0 - humidity) * 255.0);

        x = MathHelper.clamp(x, 0, 255);
        y = MathHelper.clamp(y, 0, 255);

        if (pixels.length == 256 * 256) {
            return pixels[y * 256 + x];
        } else if (pixels.length == 256) {
            return pixels[x];
        }
        return -1;
    }

    @Override
    public void reload(ResourceManager manager) {
        COLORMAPS.clear();
        String[] families = {"grass", "foliage", "birch"};
        String[] seasons = {"spring", "summer", "autumn", "winter"};

        for (String family : families) {
            for (String season : seasons) {
                String name = family + "_" + season;
                Identifier loc = Identifier.of("ruralfestival", "textures/colormap/" + name + ".png");

                try {
                    Optional<Resource> resourceOpt = manager.getResource(loc);
                    if (resourceOpt.isPresent()) {
                        try (InputStream is = resourceOpt.get().getInputStream()) {
                            NativeImage image = NativeImage.read(is);
                            int width = image.getWidth();
                            int height = image.getHeight();
                            int[] pixels = new int[width * height];

                            for (int y = 0; y < height; y++) {
                                for (int x = 0; x < width; x++) {
                                    // Pega a cor diretamente do Minecraft
                                    pixels[y * width + x] = image.getColorArgb(x, y);
                                }
                            }
                            COLORMAPS.put(name, pixels);
                            image.close();
                        }
                    }
                } catch (Exception e) {
                    RuralFestival.LOGGER.error("[RuralFestival] Erro ao ler colormap: " + loc, e);
                }
            }
        }
        RuralFestival.LOGGER.info("[RuralFestival] Colormaps sazonais carregados com sucesso.");
    }
}