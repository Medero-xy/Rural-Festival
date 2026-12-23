package com.medero.rural.festival.client.ambiente;

import com.medero.rural.festival.RuralFestival;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;

/**
 * A folha de pixels do {@link PixelAtlas} na placa de vídeo: uma textura de 512x512 criada na
 * primeira vez que precisa, do mesmo jeito que o Minecraft cria a dos mapas. Se der qualquer erro,
 * avisa no log uma vez e desliga a trilha e as ondas, sem derrubar o jogo.
 */
public final class PixelTexture implements PixelAtlas.Uploader {

    private GpuTexture texture;
    private NativeImage tile, row;
    private boolean failed;

    @Override
    public boolean ready() {
        if (texture != null) {
            return true;
        }
        if (failed) {
            return false;
        }
        try {
            GpuDevice device = RenderSystem.getDevice();
            texture = device.createTexture(() -> "Rural Festival pixels",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM,
                    PixelAtlas.SIZE, PixelAtlas.SIZE, 1, 1);
            GpuTextureView view = device.createTextureView(texture);
            GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            // Não precisa limpar: todo quadrado é pintado e enviado antes de ser desenhado
            Minecraft.getInstance().getTextureManager().registerProvider(PixelAtlas.TEXTURE,
                    new ExternalTextureProvider(new TextureResources(texture, view, sampler)));
            tile = new NativeImage(PixelAtlas.TILE, PixelAtlas.TILE, false);
            row = new NativeImage(PixelAtlas.SIZE, PixelAtlas.TILE, false);
            return true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    @Override
    public void upload(int slot, int[] argb, int offset) {
        if (texture == null) {
            return;
        }
        try {
            for (int y = 0; y < PixelAtlas.TILE; y++) {
                for (int x = 0; x < PixelAtlas.TILE; x++) {
                    tile.setPixel(x, y, argb[offset + y * PixelAtlas.TILE + x]);
                }
            }
            int x = (slot % PixelAtlas.COLUMNS) * PixelAtlas.TILE, y = (slot / PixelAtlas.COLUMNS) * PixelAtlas.TILE;
            tile.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture, 0, 0, x, y);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    @Override
    public void uploadRow(int rowIndex, int[] argb) {
        if (texture == null) {
            return;
        }
        try {
            for (int column = 0; column < PixelAtlas.COLUMNS; column++) {
                int offset = PixelAtlas.offset(rowIndex * PixelAtlas.COLUMNS + column), left = column * PixelAtlas.TILE;
                for (int y = 0; y < PixelAtlas.TILE; y++) {
                    for (int x = 0; x < PixelAtlas.TILE; x++) {
                        row.setPixel(left + x, y, argb[offset + y * PixelAtlas.TILE + x]);
                    }
                }
            }
            row.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture, 0, 0, 0,
                    rowIndex * PixelAtlas.TILE);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    private void fail(Throwable e) {
        failed = true;
        texture = null;
        RuralFestival.LOGGER.warn("Não deu para usar a folha de pixels: a trilha na neve e o rastro na água ficam desligados", e);
    }
}
