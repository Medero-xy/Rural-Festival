package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.CloudShape;
import com.medero.rural.festival.season.TimeUtil;
import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

/**
 * Névoa do clima: fecha a visão na chuva e na neve, e deixa tudo branco dentro de uma nuvem,
 * como quando se entra na água. Chamado pelo FogRendererMixin.
 */
public final class WeatherFog {

    // Até onde se enxerga com chuva forte
    private static final float RAIN_END = 176, STORM_END = 104;
    private static final float SNOW_END = 112, BLIZZARD_END = 56;
    private static final float CLOUD_END = 14; // dentro da nuvem
    private static final float RAIN_CLOUD_SCALE = 3.5f;

    // Pontos ao redor do jogador usados para ver se ele está a céu aberto
    private static final int[][] SKY_SAMPLES = {{0, 0}, {10, 0}, {-10, 0}, {0, 10}, {0, -10}};
    // Pontos usados para ver quanto da câmera está dentro da nuvem (a borda fica suave)
    private static final int[] CLOUD_SAMPLES = {-5, 0, 5};

    private static float openSky, previousOpenSky;
    private static boolean snow;
    private static float inside, previousInside;
    private static float cloudRed = 1, cloudGreen = 1, cloudBlue = 1;

    // A névoa a mais deste quadro, para as nuvens do mod usarem também
    private static float extraStart = 1e6f, extraEnd = 2e6f;

    private WeatherFog() {
    }

    // ------------------ A CADA TICK ------------------

    static void tick(Minecraft client, ClientLevel level, CloudMesh mesh, ClimateMap.Sky sky, double time, boolean drawsClouds) {
        Vec3 eye = client.gameRenderer.mainCamera().position();
        BlockPos pos = BlockPos.containing(eye.x, eye.y, eye.z);

        // Numa caverna ou dentro de casa a névoa da chuva quase some
        int open = 0;
        for (int[] offset : SKY_SAMPLES) {
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX() + offset[0], pos.getZ() + offset[1]) <= eye.y + 6) {
                open++;
            }
        }
        boolean wets = level.getBiome(pos).value().hasPrecipitation();
        previousOpenSky = openSky;
        openSky += ((wets ? open / (float) SKY_SAMPLES.length : 0) - openSky) * 0.1f;
        snow = SeasonClimateManager.isColdEnoughToSnow(level, pos);

        previousInside = inside;
        float target = drawsClouds && mesh != null ? insideCloud(mesh, sky, time, eye) : 0;
        inside += (target - inside) * 0.35f;
    }

    // De 0 (fora) a 1 (bem dentro da nuvem). Também guarda a cor da nuvem para a névoa.
    private static float insideCloud(CloudMesh mesh, ClimateMap.Sky sky, double time, Vec3 eye) {
        double x = eye.x - sky.driftX(time), z = eye.z - sky.driftZ(time);
        float total = 0, red = 0, green = 0, blue = 0;
        for (int dx : CLOUD_SAMPLES) {
            for (int dz : CLOUD_SAMPLES) {
                CloudShape.Cell cell = mesh.cellAt(x + dx, z + dz);
                if (cell == null) {
                    continue;
                }
                // Some aos poucos perto do teto e do chão da nuvem
                double depth = Math.min(eye.y - cell.bottom(), cell.top() - eye.y);
                float solid = Math.clamp((cell.opacity() - 0.1f) / 0.4f, 0.0f, 1.0f); // pedaços bem finos embaçam menos
                float amount = (float) Math.clamp((depth + 1) / 4, 0.0, 1.0) * solid;
                total += amount;
                red += amount * CloudMesh.color(cell.weight(), 0);
                green += amount * CloudMesh.color(cell.weight(), 1);
                blue += amount * CloudMesh.color(cell.weight(), 2);
            }
        }
        if (total > 0) {
            // Por dentro a nuvem é um pouco mais clara do que vista de fora
            cloudRed = lighten(red / total);
            cloudGreen = lighten(green / total);
            cloudBlue = lighten(blue / total);
        }
        return total / (CLOUD_SAMPLES.length * CLOUD_SAMPLES.length);
    }

    // ------------------ A CADA QUADRO ------------------

    /** Chamado depois que o Minecraft montou a névoa do quadro. */
    public static void apply(FogData fog, Camera camera, ClientLevel level, float partialTick) {
        extraStart = 1e6f;
        extraEnd = 2e6f;
        if (camera.getFogType() != FogType.NONE || !ClimateMap.isActive(level)) {
            return; // debaixo d'água, na lava etc. o Minecraft já cuida
        }

        // Chuva e neve
        float rain = level.getRainLevel(partialTick) * lerp(previousOpenSky, openSky, partialTick);
        float thunder = level.getThunderLevel(partialTick);
        float rainEnd = snow ? lerp(SNOW_END, BLIZZARD_END, thunder) : lerp(RAIN_END, STORM_END, thunder);
        close(fog, rainEnd, -0.12f * rainEnd, rain, RAIN_CLOUD_SCALE);

        // Dentro da nuvem
        float cloud = lerp(previousInside, inside, partialTick);
        if (cloud > 0.002f) {
            close(fog, CLOUD_END, 0, cloud, 1);
            CloudDrawer.Tint light = WeatherSky.daylight(TimeUtil.getDayTime(level) / 24000.0);
            float amount = smooth(cloud);
            fog.color.set(
                    lerp(fog.color.x, cloudRed * light.red(), amount),
                    lerp(fog.color.y, cloudGreen * light.green(), amount),
                    lerp(fog.color.z, cloudBlue * light.blue(), amount),
                    fog.color.w);
        }
    }

    // Aproxima a névoa até "end" na proporção "amount", sem nunca abrir mais do que já estava.
    // cloudScale: as nuvens do mod somem mais longe que o chão (a base da nuvem fica bem alta).
    private static void close(FogData fog, float end, float start, float amount, float cloudScale) {
        if (amount <= 0.002f) {
            return;
        }
        float newEnd = lerp(fog.environmentalEnd, end, amount);
        if (newEnd >= fog.environmentalEnd) {
            return; // cegueira e afins já enxergam menos
        }
        fog.environmentalStart = Math.min(lerp(fog.environmentalStart, start, amount), newEnd - 4);
        fog.environmentalEnd = newEnd;

        float ourEnd = lerp(4000, end * cloudScale, amount);
        if (ourEnd < extraEnd) {
            extraEnd = ourEnd;
            extraStart = Math.min(lerp(2000, start * cloudScale, amount), ourEnd - 4);
        }
    }

    /** Quanto a câmera está dentro de uma nuvem, de 0 a 1. */
    static float insideAmount(float partialTick) {
        return smooth(lerp(previousInside, inside, partialTick));
    }

    static CloudDrawer.Tint cloudColor() {
        return new CloudDrawer.Tint(cloudRed, cloudGreen, cloudBlue);
    }

    static float extraStart() {
        return extraStart;
    }

    static float extraEnd() {
        return extraEnd;
    }

    private static float lighten(float color) {
        return color + (1 - color) * 0.25f;
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static float smooth(float value) {
        float t = Math.clamp(value, 0.0f, 1.0f);
        return t * t * (3 - 2 * t);
    }
}
