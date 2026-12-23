package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.client.ambiente.Ambiente;
import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.CloudShape;
import com.medero.rural.festival.climate.Weather;
import com.medero.rural.festival.season.TimeUtil;
import com.medero.rural.festival.world.SeasonClimateManager;
import com.medero.rural.festival.world.SeasonWeatherManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTranslucentRenderContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * O céu do mod: nuvens em blocos e chuva vista de longe que seguem o ClimateMap, no lugar das nuvens
 * do Minecraft. A forma delas é calculada uma vez por segundo (CloudMesh) e a cada quadro elas só
 * deslizam com o vento (CloudDrawer).
 */
public final class WeatherSky {

    private static final double DAY_LENGTH = 24000.0;
    private static final int REBUILD_INTERVAL = 20;
    private static final double CALM_STORM_GAP = 0.20; // usado nos dias que não têm tempestade

    // A chuva não escreve profundidade, senão apagaria a água que está atrás dela
    private static final RenderPipeline CLOUDS = createPipeline("clouds", true);
    private static final RenderPipeline RAIN = createPipeline("distant_rain", false);
    private static final StagedVertexBuffer BUFFER = new StagedVertexBuffer(() -> "Rural Festival sky", 1 << 20);

    private static ClientLevel lastLevel;
    private static long previousTime, currentTime;
    private static int ticksToRebuild;

    // Mudam aos poucos, para o céu não trocar de repente na virada da estação ou com /climate
    private static double rainLimit, stormGap, fixedDensity;
    private static float fixedAmount;
    private static float overcast; // 0 = céu aberto, 1 = nuvem fechada em cima do jogador

    private static CompletableFuture<CloudMesh> pending;
    private static CloudMesh mesh;
    private static Precipitation[] precipitation;

    private static CloudDrawer drawer; // o quadro atual, ou null se não há nada para desenhar
    private static boolean drawsClouds;
    private static StagedVertexBuffer.Draw cloudDraw, rainDraw;

    private WeatherSky() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(WeatherSky::tick);
        LevelExtractionEvents.END_EXTRACTION.register(WeatherSky::darkenSky);
        LevelRenderEvents.COLLECT_SUBMITS.register(WeatherSky::prepareFrame);
        LevelRenderEvents.BEFORE_RENDER_PASS.register(context -> upload());
        LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(WeatherSky::draw);
        LevelRenderEvents.AFTER_RENDER_PASS.register(context -> finishFrame());
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> IrisCompat.register(CLOUDS, RAIN));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BUFFER.close());
    }

    /** As nuvens de agora (null antes da primeira ficar pronta). */
    static CloudMesh mesh() {
        return mesh;
    }

    /** O mod está cuidando das nuvens neste mundo? */
    public static boolean isActive() {
        return mesh != null;
    }

    // ------------------ A CADA TICK ------------------

    private static void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null || client.player == null || !ClimateMap.isActive(level)) {
            lastLevel = null;
            pending = null;
            mesh = null;
            return;
        }

        boolean justJoined = lastLevel != level;
        lastLevel = level;

        previousTime = currentTime;
        currentTime = TimeUtil.getDayTime(level);
        boolean timeJumped = justJoined || Math.abs(currentTime - previousTime) > 100;
        if (timeJumped) {
            previousTime = currentTime; // entrou no mundo, dormiu ou usou /time
            ticksToRebuild = 0;
        }

        ClimateMap.Sky sky = ClimateMap.sky(level);
        followSky(sky, timeJumped);

        double time = currentTime / DAY_LENGTH;
        CloudShape shape = new CloudShape(sky.seed(), time, rainLimit, stormGap, fixedDensity, fixedAmount);
        double x = client.player.getX() - sky.driftX(time);
        double z = client.player.getZ() - sky.driftZ(time);

        float target = (float) Math.clamp(shape.weight(x, z) / CloudShape.RAINING, 0.0, 1.0);
        overcast += (target - overcast) * (timeJumped ? 1.0f : 0.03f);

        WeatherFog.tick(client, level, mesh, sky, time, client.options.getCloudStatus() != CloudStatus.OFF);

        if (pending != null && pending.isDone()) {
            mesh = pending.join();
            precipitation = findPrecipitation(level, mesh, sky, time);
            pending = null;
        }
        if (pending == null && --ticksToRebuild <= 0) {
            ticksToRebuild = REBUILD_INTERVAL;
            pending = CompletableFuture.supplyAsync(() -> CloudMesh.build(shape, x, z));
        }
    }

    private static void followSky(ClimateMap.Sky sky, boolean instantly) {
        boolean noStorms = sky.stormLimit() > 1;
        double newGap = noStorms ? CALM_STORM_GAP : sky.stormLimit() - sky.rainLimit();
        double speed = instantly ? 1.0 : 0.03;
        rainLimit += (sky.rainLimit() - rainLimit) * speed;
        stormGap += (newGap - stormGap) * speed;

        Weather everywhere = sky.everywhere();
        if (everywhere != null) {
            double density = switch (everywhere) {
                case CLEAR -> -0.30;
                case CLOUDY -> -0.03;
                case RAIN -> 0.04;
                case STORM -> stormGap * 1.3;
            };
            fixedDensity += (density - fixedDensity) * (fixedAmount == 0 ? 1.0 : speed);
        }
        fixedAmount = instantly
                ? (everywhere != null ? 1.0f : 0.0f)
                : SeasonWeatherManager.approach(fixedAmount, everywhere != null);
    }

    // Chuva, neve ou nada (deserto) embaixo de cada nuvem carregada
    private static Precipitation[] findPrecipitation(ClientLevel level, CloudMesh mesh, ClimateMap.Sky sky, double time) {
        List<CloudMesh.Slice> rain = mesh.rain();
        Precipitation[] result = new Precipitation[rain.size()];
        for (int i = 0; i < result.length; i++) {
            CloudMesh.Slice slice = rain.get(i);
            BlockPos pos = BlockPos.containing(
                    mesh.originX() + sky.driftX(time) + (slice.x1() + slice.x2()) / 2,
                    level.getSeaLevel(),
                    mesh.originZ() + sky.driftZ(time) + (slice.z1() + slice.z2()) / 2);
            if (!level.getBiome(pos).value().hasPrecipitation()) {
                result[i] = Precipitation.NONE;
            } else {
                result[i] = SeasonClimateManager.isColdEnoughToSnow(level, pos) ? Precipitation.SNOW : Precipitation.RAIN;
            }
        }
        return result;
    }

    // ------------------ A CADA QUADRO ------------------

    // O céu vai ficando cinza conforme a frente de chuva chega, e some dentro de uma nuvem
    private static void darkenSky(LevelExtractionContext context) {
        if (!isActive()) {
            return;
        }
        Vector3fc sky = context.levelState().skyRenderState.skyColor;
        float gray = (sky.x() * 0.30f + sky.y() * 0.59f + sky.z() * 0.11f) * 0.85f;
        Vector3f color = new Vector3f(sky).lerp(new Vector3f(gray), overcast * 0.6f);

        float inside = WeatherFog.insideAmount(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        if (inside > 0) {
            CloudDrawer.Tint cloud = WeatherFog.cloudColor();
            CloudDrawer.Tint light = daylight(TimeUtil.getDayTime(Minecraft.getInstance().level) / DAY_LENGTH);
            color.lerp(new Vector3f(cloud.red() * light.red(), cloud.green() * light.green(), cloud.blue() * light.blue()), inside);
        }
        context.levelState().skyRenderState.skyColor = color;
    }

    private static void prepareFrame(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        CloudStatus quality = client.options.cloudStatus().get();
        if (!isActive() || client.level == null || quality == CloudStatus.OFF) {
            drawer = null;
            return;
        }

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double ticks = previousTime + (currentTime - previousTime) * partialTick;
        double time = ticks / DAY_LENGTH;
        ClimateMap.Sky sky = ClimateMap.sky(client.level);
        CameraRenderState camera = context.levelState().cameraRenderState;
        Matrix4f view = camera.viewRotationMatrix;
        float range = Math.min(camera.depthFar, quality == CloudStatus.FAST ? CloudMesh.FAST_REACH : CloudMesh.REACH);

        drawer = new CloudDrawer(mesh,
                (float) (mesh.originX() + sky.driftX(time) - camera.pos.x),
                (float) -camera.pos.y,
                (float) (mesh.originZ() + sky.driftZ(time) - camera.pos.z),
                range,
                -view.m02(), -view.m12(), -view.m22(),
                daylight(time),
                sunset(time),
                new CloudDrawer.Tint(camera.fogData.color.x(), camera.fogData.color.y(), camera.fogData.color.z()),
                WeatherFog.extraStart(), WeatherFog.extraEnd(),
                WeatherEffects.lean(client.level, partialTick),
                (float) (ticks % 100000));

        // Shaders que já têm as próprias nuvens desligam as do Minecraft: aí fica só a nossa chuva
        drawsClouds = client.options.getCloudStatus() != CloudStatus.OFF;

        // A opção "Transparência aprimorada" do Minecraft desenha tudo de outro jeito
        if (client.gameRenderer.useImprovedTransparency()) {
            CloudDrawer frame = drawer;
            boolean withClouds = drawsClouds;
            boolean withRain = Ambiente.distantRain();
            drawer = null;
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugFilledBox(), (pose, buffer) -> {
                if (withClouds) {
                    frame.drawClouds(buffer);
                }
                if (withRain) {
                    frame.drawRain(buffer, precipitation);
                }
            });
        }
    }

    private static void upload() {
        if (drawer == null) {
            return;
        }
        if (drawsClouds) {
            cloudDraw = BUFFER.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS, null);
            drawer.drawClouds(BUFFER.getVertexBuilder(cloudDraw));
        }
        // A chuva embaixo das nuvens distantes pode ser desligada nas opções
        if (Ambiente.distantRain()) {
            rainDraw = BUFFER.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS, null);
            drawer.drawRain(BUFFER.getVertexBuilder(rainDraw), precipitation);
        }
        if (cloudDraw != null || rainDraw != null) {
            BUFFER.upload();
        }
    }

    private static void draw(LevelTranslucentRenderContext context) {
        if (context.oitStage() == null) {
            draw(context.renderPass(), CLOUDS, cloudDraw);
            draw(context.renderPass(), RAIN, rainDraw);
        }
    }

    private static void draw(RenderPass pass, RenderPipeline pipeline, StagedVertexBuffer.Draw draw) {
        StagedVertexBuffer.ExecuteInfo info = draw == null ? null : BUFFER.getExecuteInfo(draw);
        if (info == null) {
            return;
        }
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
                RenderSystem.getModelViewMatrixCopy(), new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());

        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transforms);
        pass.setVertexBuffer(0, info.vertexBuffer().slice());
        pass.setIndexBuffer(info.indexBuffer(), info.indexType());
        pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
    }

    private static void finishFrame() {
        // Fecha o quadro sempre que algo foi enviado (as nuvens ou a chuva de longe)
        if (cloudDraw != null || rainDraw != null) {
            cloudDraw = null;
            rainDraw = null;
            BUFFER.endFrame();
        }
    }

    private static RenderPipeline createPipeline(String name, boolean writeDepth) {
        return RenderPipeline.builder()
                .withLocation(RuralFestival.id("pipeline/" + name))
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, writeDepth))
                .withCull(false)
                .build();
    }

    /** Luz das nuvens: branca de dia, um pouco quente no nascer e no pôr do sol, escura à noite. */
    static CloudDrawer.Tint daylight(double time) {
        double height = Math.cos(sunAngle(time)); // altura do sol: 1 ao meio-dia, -1 à meia-noite
        float light = (float) Math.clamp(height * 2 + 0.5, 0.0, 1.0);
        float warmth = (float) Math.pow(Math.max(0, 1 - Math.abs(height) / 0.4), 1.5);
        return new CloudDrawer.Tint(
                Math.min(1, light * 0.90f + 0.10f + warmth * 0.12f),
                light * 0.90f + 0.10f + warmth * 0.03f,
                light * 0.85f + 0.15f - warmth * 0.02f
        );
    }

    /**
     * Cores do entardecer e do amanhecer: forte com o sol perto do horizonte (um pouco antes e
     * depois dele), nada com o sol alto ou de madrugada. O sol nasce no leste (+x) e se põe no oeste.
     */
    static CloudDrawer.Sunset sunset(double time) {
        double angle = sunAngle(time);
        double height = Math.cos(angle);
        float amount = (float) Math.pow(Math.max(0, 1 - Math.abs(height + 0.04) / 0.5), 1.1);
        return new CloudDrawer.Sunset(amount, (float) -Math.sin(angle));
    }

    // O mesmo ângulo do sol que o Minecraft usa (0 ao meio-dia)
    private static double sunAngle(double time) {
        double day = time - 0.25 - Math.floor(time - 0.25);
        return (day * 2 + 0.5 - Math.cos(day * Math.PI) / 2) / 3 * 2 * Math.PI;
    }
}
