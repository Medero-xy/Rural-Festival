package com.medero.rural.festival.commands;

import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.Weather;
import com.medero.rural.festival.climate.Wind;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.season.TimeUtil;
import com.medero.rural.festival.world.SeasonClimateManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

public class ClimateCommand {

    private static final int FRONT_WARNING = 6000; // /climate front: 5 minutos antes da chuva

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            // /forecast: qualquer jogador vê o clima e a previsão de onde está
            dispatcher.register(Commands.literal("forecast")
                    .executes(context -> showForecast(context.getSource())));

            // /climate: ferramentas de teste (só OP)
            dispatcher.register(Commands.literal("climate")
                    .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("auto").executes(context -> force(context.getSource(), null)))
                    .then(Commands.literal("clear").executes(context -> force(context.getSource(), Weather.CLEAR)))
                    .then(Commands.literal("rain").executes(context -> force(context.getSource(), Weather.RAIN)))
                    .then(Commands.literal("storm").executes(context -> force(context.getSource(), Weather.STORM)))
                    .then(Commands.literal("next").executes(context -> skipToNextRain(context.getSource(), 0)))
                    .then(Commands.literal("front").executes(context -> skipToNextRain(context.getSource(), FRONT_WARNING))));
        });
    }

    private static int showForecast(CommandSourceStack source) {
        ServerLevel world = source.getLevel();
        if (!ClimateMap.isActive(world)) {
            return fail(source);
        }

        double x = source.getPosition().x;
        double z = source.getPosition().z;
        boolean snow = SeasonClimateManager.isColdEnoughToSnow(world, BlockPos.containing(source.getPosition()));
        Wind wind = ClimateMap.wind(world);

        say(source, "§aAgora: §f" + nameOf(ClimateMap.at(world, x, z), snow));
        say(source, "§aAmanhã: §f" + ClimateMap.forecast(world, x, z, 1) + "% de chance de chover na sua região");
        say(source, "§aDaqui a 3 dias: §f" + ClimateMap.forecast(world, x, z, 3) + "%");
        say(source, "§aVento: §f" + wind.strengthName() + ", soprando para " + wind.directionName());
        return 1;
    }

    private static int force(CommandSourceStack source, Weather weather) {
        ServerLevel world = source.getLevel();
        if (!ClimateMap.isActive(world)) {
            return fail(source);
        }
        ClimateMap.force(world, weather);
        say(source, weather == null ? "§eClima automático de volta." : "§eClima forçado: §f" + nameOf(weather, false));
        return 1;
    }

    // Avança até a próxima chuva, ou até um pouco antes dela para dar tempo de ver a frente chegando
    private static int skipToNextRain(CommandSourceStack source, int ticksBefore) {
        ServerLevel world = source.getLevel();
        if (!ClimateMap.isActive(world)) {
            return fail(source);
        }
        long time = ClimateMap.nextRain(world, source.getPosition().x, source.getPosition().z);
        if (time < 0) {
            say(source, "§cNenhuma chuva aqui no próximo ano.");
            return 0;
        }
        long arrival = Math.max(TimeUtil.getDayTime(world), time - ticksBefore);
        TimeUtil.setDayTime(world, arrival);
        long day = time / 24000L;
        say(source, "§eTempo avançado até a próxima chuva: §f" + nameOf(SeasonManager.getSeasonOfDay(day))
                + " §7(Dia " + SeasonManager.getDayOfSeason(day) + ")");
        if (ticksBefore > 0) {
            Wind wind = ClimateMap.wind(world);
            say(source, "§eEla chega em §f" + Math.ceilDiv(time - arrival, 1200) + " min§e. Olhe para o §f"
                    + new Wind(-wind.x(), -wind.z()).directionName() + "§e.");
        }
        return 1;
    }

    private static String nameOf(Weather weather, boolean snow) {
        return switch (weather) {
            case CLEAR -> "sol";
            case CLOUDY -> "nublado";
            case RAIN -> snow ? "neve" : "chuva";
            case STORM -> snow ? "nevasca" : "tempestade";
        };
    }

    private static String nameOf(Season season) {
        return switch (season) {
            case SPRING -> "primavera";
            case SUMMER -> "verão";
            case AUTUMN -> "outono";
            case WINTER -> "inverno";
        };
    }

    private static int fail(CommandSourceStack source) {
        say(source, "§cO clima do Rural Festival só existe no Overworld.");
        return 0;
    }

    private static void say(CommandSourceStack source, String text) {
        source.sendSystemMessage(Component.literal(text));
    }
}
