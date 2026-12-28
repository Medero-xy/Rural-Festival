package com.medero.rural.festival.client.sky;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.client.ambiente.FoliageSway;
import com.medero.rural.festival.client.ambiente.Ambiente;
import com.medero.rural.festival.client.ambiente.Footprints;
import com.medero.rural.festival.client.ambiente.Movers;
import com.medero.rural.festival.client.ambiente.PixelAtlas;
import com.medero.rural.festival.client.ambiente.SnowTrails;
import com.medero.rural.festival.client.ambiente.WaterRipples;
import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.Wind;
import com.medero.rural.festival.season.TimeUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.client.rendering.v1.FeatureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix4f;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/**
 * Chuva e neve perto do jogador, no lugar das do Minecraft: segue o mapa de clima (dá para ver
 * a chuva de fora dela), para na base da nuvem e é empurrada pelo vento. Também cuida dos
 * respingos, do som da chuva e das partículas da natureza (folhas, pétalas e flocos de neve).
 */
public final class WeatherEffects {

    private static final double DAY_LENGTH = 24000.0;
    private static final int SPLASH_RADIUS = 12, SOUND_RADIUS = 10;

    // Quanto o vento inclina a chuva: blocos de lado para cada bloco de altura, por bloco/s de vento
    private static final float LEAN = 0.25f, STORM_LEAN = 0.2f, MAX_LEAN = 0.6f;

    // Usam o mesmo desenho da chuva do Minecraft, então shaders tratam como chuva de verdade
    private static final RenderType RAIN = weatherType("rain", RuralFestival.id("textures/environment/rain.png"));
    private static final RenderType SNOW = weatherType("snow", Identifier.withDefaultNamespace("textures/environment/snow.png"));
    private static final RenderType SPLASHES = RenderType.create("ruralfestival_rain_splashes",
            RenderSetup.builder(stage -> RenderPipelines.particle(
                            new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, stage)))
                    .withTexture("Sampler0", RuralFestival.id("textures/particle/rain_splashes.png"))
                    .useLightmap()
                    .sortOnUpload()
                    .createRenderSetup());
    private static final RenderType NATURE = RenderType.create("ruralfestival_nature",
            RenderSetup.builder(stage -> RenderPipelines.particle(
                            new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, stage)))
                    .withTexture("Sampler0", RuralFestival.id("textures/particle/nature.png"))
                    .useLightmap()
                    .sortOnUpload()
                    .createRenderSetup());
    // A folha de pixels que o mod redesenha: trilha na neve e rastro na água
    private static final RenderType PIXELS = RenderType.create("ruralfestival_pixels",
            RenderSetup.builder(stage -> RenderPipelines.particle(
                            new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, stage)))
                    .withTexture("Sampler0", PixelAtlas.TEXTURE)
                    .useLightmap()
                    .sortOnUpload()
                    .createRenderSetup());

    private static final FeatureRendererType<Frame> TYPE = FeatureRendererType.create("ruralfestival_weather");

    private static final NearbyWeather COLUMNS = new NearbyWeather();
    private static final Splashes SPLASH = new Splashes();
    private static final NatureParticles PARTICLES = new NatureParticles();
    private static final Footprints FOOTPRINTS = new Footprints();
    private static final PixelAtlas ATLAS = new PixelAtlas();
    private static final SnowTrails TRAILS = new SnowTrails();
    private static final WaterRipples RIPPLES = new WaterRipples();
    private static final NatureParticles.Conditions NOW = new NatureParticles.Conditions();
    private static final Random RANDOM = new Random();
    private static ClientLevel lastLevel;
    private static int soundTimer;
    private static boolean naturalParticles;   // falso com partículas "Mínimas"
    private static double lastPlayerX = Double.NaN, lastPlayerZ;

    private WeatherEffects() {
    }

    public static void register() {
        FeatureRendererRegistry.register(TYPE, Renderer::new);
        ClientTickEvents.END_CLIENT_TICK.register(WeatherEffects::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(WeatherEffects::submit);
        // Quebrou um bloco de folhas: caem algumas folhas dali
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
            if (isActive() && naturalParticles && Ambiente.fallingLeaves() && level == lastLevel) {
                PARTICLES.leavesBroken(level, pos, state, NOW.rate * NOW.detail);
            }
        });
    }

    /** O mod está desenhando a chuva neste mundo (e a do Minecraft fica desligada)? */
    public static boolean isActive() {
        return lastLevel != null && COLUMNS.ready;
    }

    /** As folhas dessa árvore caem pelo mod (então as do Minecraft não devem cair)? */
    public static boolean replacesFallingLeaves(Block block) {
        return isActive() && naturalParticles && Ambiente.fallingLeaves() && NatureParticles.handles(block);
    }

    private static RenderType weatherType(String name, Identifier texture) {
        return RenderType.create("ruralfestival_" + name, RenderSetup.builder(stage -> RenderPipelines.particle(
                        new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.WEATHER, stage)))
                .withTexture("Sampler0", texture)
                .useLightmap()
                .sortOnUpload()
                .createRenderSetup());
    }

    // ------------------ A CADA TICK ------------------

    private static void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null || client.player == null || !ClimateMap.isActive(level)) {
            lastLevel = null;
            COLUMNS.ready = false;
            SPLASH.count = 0;
            PARTICLES.clear();
            FOOTPRINTS.clear();
            clearPixels();
            Movers.clear();
            lastPlayerX = Double.NaN;
            return;
        }
        boolean changedLevel = lastLevel != level;
        lastLevel = level;

        Vec3 camera = client.gameRenderer.mainCamera().position();
        double time = TimeUtil.getDayTime(level) / DAY_LENGTH;
        int radius = Math.min(NearbyWeather.MAX_RADIUS, client.options.weatherRadius().get() + 6);
        COLUMNS.tick(level, camera.x, camera.y, camera.z, radius, WeatherSky.mesh(), ClimateMap.sky(level), time, changedLevel);

        SPLASH.tick();
        ParticleStatus particles = client.options.particles().get();
        int attempts = particles == ParticleStatus.ALL ? 30 : particles == ParticleStatus.DECREASED ? 12 : 0;
        attempts = Math.round(attempts * Ambiente.detail());
        SPLASH.spawn(level, COLUMNS, camera.y, attempts, Math.min(SPLASH_RADIUS, COLUMNS.radius));

        playRainSound(level, camera);

        naturalParticles = particles != ParticleStatus.MINIMAL;
        if (changedLevel) {
            PARTICLES.clear();
            FOOTPRINTS.clear();
            clearPixels();
            Movers.clear();
        }
        fillConditions(client, level, camera, particles);
        FoliageSway.tick(NOW.windX * 20, NOW.windZ * 20);
        // Quem anda por perto (jogador, mobs e barcos): chuta folhas, deixa pegadas, empurra o que boia
        if (naturalParticles) {
            Movers.scan(client);
        } else {
            Movers.begin();
        }
        PARTICLES.tick(level, NOW, COLUMNS, naturalParticles);
        // A folha de pixels (trilha e ondas) só existe se a placa de vídeo deixou criar a textura
        boolean pixels = ATLAS.prepare();
        if (Ambiente.footprints()) {
            FOOTPRINTS.tick(level, Ambiente.detail(), naturalParticles, pixels, COLUMNS::wetAt,
                    (px, py, pz, pushX, pushZ, color, amount, light) ->
                            PARTICLES.powder(level, px, py, pz, pushX, pushZ, color, amount, light, NOW));
        } else {
            FOOTPRINTS.clear();
        }
        if (pixels) {
            long gameTime = level.getGameTime();
            if (Ambiente.footprints()) {
                TRAILS.tick(level, ATLAS, Ambiente.detail(), naturalParticles, COLUMNS::wetAt, gameTime);
            } else {
                TRAILS.clear(ATLAS);
            }
            double day = TimeUtil.getDayTime(level) % 24000 / DAY_LENGTH;
            float[] light = lightFrom(day);
            boolean sun = day < 0.5 && Math.sin(day * 2 * Math.PI) > 0.05 && level.getRainLevel(1) < 0.2f;
            RIPPLES.tick(level, ATLAS, Ambiente.detail(), Ambiente.waterRipples() && naturalParticles,
                    camera.x, camera.z, light[0], light[1], sun, gameTime);
            ATLAS.flush();
        } else {
            clearPixels();
        }
    }

    private static void clearPixels() {
        TRAILS.clear(ATLAS);
        RIPPLES.clear(ATLAS);
        ATLAS.reset();
    }

    /**
     * De que lado vem a luz que brilha na água: o sol nasce no leste (+x) e se põe no oeste; de noite
     * a lua faz o mesmo caminho. Um pouco do norte também, para ter sombra até ao meio-dia.
     */
    static float[] lightFrom(double day) {
        double inSky = day < 0.5 ? day * 2 : (day - 0.5) * 2;
        return new float[]{(float) Math.cos(inSky * Math.PI) * 0.8f, -0.45f};
    }

    /** O vento do clima com a rajada deste instante, em blocos por segundo. */
    static float[] windNow(ClientLevel level, float partialTick) {
        Wind wind = ClimateMap.wind(level);
        return Gusts.apply(wind.x(), wind.z(), level.getGameTime() + partialTick,
                level.getRainLevel(partialTick), level.getThunderLevel(partialTick));
    }

    private static void fillConditions(Minecraft client, ClientLevel level, Vec3 camera, ParticleStatus particles) {
        float[] wind = windNow(level, 1);
        NOW.rain = level.getRainLevel(1);
        NOW.thunder = level.getThunderLevel(1);
        NOW.windX = wind[0] / 20;   // de blocos por segundo para blocos por tick
        NOW.windZ = wind[1] / 20;
        NOW.time = level.getGameTime();
        NOW.daylight = (float) Math.max(0, Math.sin(TimeUtil.getDayTime(level) % 24000 / DAY_LENGTH * 2 * Math.PI));
        double px = client.player.getX(), pz = client.player.getZ();
        NOW.playerSpeed = Double.isNaN(lastPlayerX) ? 0 : (float) Math.sqrt((px - lastPlayerX) * (px - lastPlayerX)
                + (pz - lastPlayerZ) * (pz - lastPlayerZ));
        lastPlayerX = px;
        lastPlayerZ = pz;
        NOW.playerX = px;
        NOW.playerY = client.player.getY();
        NOW.playerZ = pz;
        NOW.playerOnGround = client.player.onGround();
        NOW.camX = camera.x;
        NOW.camY = camera.y;
        NOW.camZ = camera.z;
        NOW.rate = particles == ParticleStatus.ALL ? 1 : particles == ParticleStatus.DECREASED ? 0.5f : 0;
        NOW.detail = Ambiente.detail();
        NOW.far = Ambiente.farParticles();
        NOW.leaves = Ambiente.fallingLeaves();
        NOW.flakes = Ambiente.snowflakes();
        NOW.groundLeaves = Ambiente.groundLeaves();
        NOW.powder = Ambiente.footprints();
    }

    // O som da chuva vem de uma coluna molhada perto do jogador, como no Minecraft
    private static void playRainSound(ClientLevel level, Vec3 camera) {
        if (soundTimer++ <= RANDOM.nextInt(3)) {
            return;
        }
        int radius = Math.min(SOUND_RADIUS, COLUMNS.radius);
        for (int attempt = 0; attempt < 12; attempt++) {
            int dx = RANDOM.nextInt(radius * 2 + 1) - radius, dz = RANDOM.nextInt(radius * 2 + 1) - radius;
            int i = NearbyWeather.index(dx, dz);
            if (COLUMNS.kind[i] != NearbyWeather.RAIN || Math.abs(COLUMNS.ground[i] - camera.y) > 10) {
                continue;
            }
            soundTimer = 0;
            BlockPos pos = new BlockPos(COLUMNS.centerX + dx, COLUMNS.ground[i], COLUMNS.centerZ + dz);
            int eye = (int) Math.floor(camera.y);
            boolean above = pos.getY() > eye + 1
                    && level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(camera.x), (int) Math.floor(camera.z)) > eye;
            if (above) {
                level.playLocalSound(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                        SoundEvents.WEATHER_RAIN_ABOVE, SoundSource.WEATHER, 0.1f, 0.5f, false);
            } else {
                level.playLocalSound(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                        SoundEvents.WEATHER_RAIN, SoundSource.WEATHER, 0.2f, 1.0f, false);
            }
            return;
        }
    }

    // ------------------ A CADA QUADRO ------------------

    private static void submit(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        if (!isActive() || client.level == null) {
            return;
        }
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float ticks = (float) (client.level.getGameTime() % 100000) + partialTick;
        float[] lean = lean(client.level, partialTick);

        RainDrawer rain = new RainDrawer(COLUMNS, camera.x, camera.y, camera.z, COLUMNS.radius, ticks, lean[0], lean[1]);
        // Com os flocos ligados, a neve perto é só de flocos, como no pacote do Medero
        boolean snowSheet = !naturalParticles || !Ambiente.snowflakes();
        context.submitNodeCollector().submitCustom(SubmitRenderPhases.AFTER_TERRAIN,
                new Frame(context.poseStack().last().copy(), rain, SPLASH, PARTICLES, FOOTPRINTS, TRAILS, RIPPLES,
                        ATLAS.available(), snowSheet, camera, forward(context.levelState().cameraRenderState.viewRotationMatrix),
                        partialTick));
    }

    /** Para onde e quanto o vento inclina a chuva agora (blocos de lado por bloco de altura). */
    static float[] lean(ClientLevel level, float partialTick) {
        float[] wind = windNow(level, partialTick);
        float amount = LEAN + STORM_LEAN * level.getThunderLevel(partialTick);
        float x = -wind[0] * amount, z = -wind[1] * amount; // o topo fica do lado de onde o vento vem
        float length = (float) Math.sqrt(x * x + z * z);
        float limit = length > MAX_LEAN ? MAX_LEAN / length : 1;
        return new float[]{x * limit, z * limit};
    }

    /** O que vai ser desenhado neste quadro. */
    // Para onde a câmera olha (a terceira linha da rotação da vista, com o sinal trocado)
    private static float[] forward(Matrix4f view) {
        return new float[]{-view.m02(), -view.m12(), -view.m22()};
    }

    private record Frame(PoseStack.Pose pose, RainDrawer rain, Splashes splashes, NatureParticles nature, Footprints footprints,
                         SnowTrails trails, WaterRipples ripples, boolean pixels, boolean snowSheet, Vec3 camera,
                         float[] forward, float partialTick) implements SubmitNode {
        @Override
        public FeatureRendererType<? extends SubmitNode> featureType() {
            return TYPE;
        }
    }

    /**
     * O Minecraft só deixa escrever em um tipo de desenho por vez: pedir o próximo fecha o anterior.
     * Por isso cada tipo é montado primeiro numa lista e depois copiado de uma vez.
     */
    private static final class Renderer extends RenderTypeFeatureRenderer<Frame> {
        private final Quads quads = new Quads();

        @Override
        protected void buildGroup(FeatureFrameContext context, List<Frame> frames) {
            for (Frame frame : frames) {
                quads.clear();
                frame.rain().draw(quads, NearbyWeather.RAIN);
                write(frame.pose(), RAIN);

                if (frame.snowSheet()) {
                    quads.clear();
                    frame.rain().draw(quads, NearbyWeather.SNOW);
                    write(frame.pose(), SNOW);
                }

                Vec3 camera = frame.camera();
                quads.clear();
                frame.splashes().draw(quads, camera.x, camera.y, camera.z, frame.partialTick());
                write(frame.pose(), SPLASHES);

                quads.clear();
                float[] forward = frame.forward();
                frame.nature().draw(quads, camera.x, camera.y, camera.z, forward[0], forward[1], forward[2], frame.partialTick());
                frame.footprints().draw(quads, camera.x, camera.y, camera.z, forward[0], forward[1], forward[2]);
                write(frame.pose(), NATURE);

                if (frame.pixels()) {
                    quads.clear();
                    frame.trails().draw(quads, camera.x, camera.y, camera.z, forward[0], forward[1], forward[2]);
                    frame.ripples().draw(quads, camera.x, camera.y, camera.z, forward[0], forward[1], forward[2]);
                    write(frame.pose(), PIXELS);
                }
            }
        }

        // Só pede o desenho quando tem algo para pôr nele
        private void write(PoseStack.Pose pose, RenderType type) {
            if (quads.count == 0) {
                return;
            }
            VertexConsumer buffer = getVertexBuilder(type);
            for (int i = 0; i < quads.count; i++) {
                buffer.addVertex(pose, quads.x[i], quads.y[i], quads.z[i])
                        .setUv(quads.u[i], quads.v[i]).setColor(quads.color[i]).setLight(quads.light[i]);
            }
        }
    }

    /** Vértices guardados antes de ir para o desenho do Minecraft. */
    private static final class Quads implements RainDrawer.Sink, Footprints.Sink, PixelAtlas.Sink {
        float[] x = new float[4096], y = new float[4096], z = new float[4096], u = new float[4096], v = new float[4096];
        int[] color = new int[4096], light = new int[4096];
        int count;

        void clear() {
            count = 0;
        }

        @Override
        public void vertex(float px, float py, float pz, float pu, float pv, int argb, int lightCoords) {
            if (count == x.length) {
                int size = count * 2;
                x = java.util.Arrays.copyOf(x, size);
                y = java.util.Arrays.copyOf(y, size);
                z = java.util.Arrays.copyOf(z, size);
                u = java.util.Arrays.copyOf(u, size);
                v = java.util.Arrays.copyOf(v, size);
                color = java.util.Arrays.copyOf(color, size);
                light = java.util.Arrays.copyOf(light, size);
            }
            x[count] = px;
            y[count] = py;
            z[count] = pz;
            u[count] = pu;
            v[count] = pv;
            color[count] = argb;
            light[count] = lightCoords;
            count++;
        }
    }
}
