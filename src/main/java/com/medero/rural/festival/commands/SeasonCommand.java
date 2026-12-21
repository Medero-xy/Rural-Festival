package com.medero.rural.festival.commands;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager; // Importe seu SeasonManager
import com.medero.rural.festival.season.TimeUtil;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

public class SeasonCommand {

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            // 1. Comando base: /season (Qualquer jogador pode usar para checar a estação)
            LiteralArgumentBuilder<CommandSourceStack> seasonCmd = Commands.literal("season")
                    .executes(context -> {
                        ServerLevel world = context.getSource().getLevel();
                        Season currentSeason = SeasonManager.getCurrentSeason(world);
                        int day = SeasonManager.getDayOfSeason(world);

                        context.getSource().sendSystemMessage(Component.literal("§aEstação atual: §f" + currentSeason.name() + " §7(Dia " + day + " de " + SeasonManager.DAYS_PER_SEASON + ")"));
                        return 1;
                    });

            // 2. Subcomandos: /season <spring|summer|autumn|winter> [day]
            for (Season season : Season.values()) {
                seasonCmd.then(Commands.literal(season.name().toLowerCase())
                        // REQUISITO: Apenas Nível 2 (OP) pode alterar a estação
                        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))

                        // Executa se não passar o dia (assume dia 1)
                        .executes(context -> executeSeasonChange(context.getSource(), season, 1))

                        // Executa se passar o dia
                        .then(Commands.argument("day", IntegerArgumentType.integer(1, SeasonManager.DAYS_PER_SEASON))
                                .executes(context -> executeSeasonChange(context.getSource(), season, IntegerArgumentType.getInteger(context, "day")))
                        )
                );
            }

            dispatcher.register(seasonCmd);
        });
    }

    private static int executeSeasonChange(CommandSourceStack source, Season targetSeason, int targetDay) {
        ServerLevel world = source.getLevel();

        long currentTime = TimeUtil.getDayTime(world);
        long timeInDay = currentTime % 24000L; // Guarda a hora exata do dia (sol/lua)
        long currentTotalDays = currentTime / 24000L; // Dias totais passados no mundo

        int daysPerYear = SeasonManager.DAYS_PER_SEASON * 4;

        long currentYear = currentTotalDays / daysPerYear;
        long currentDayOfYear = currentTotalDays % daysPerYear;

        // Considerando a ordem: SPRING(0), SUMMER(1), AUTUMN(2), WINTER(3)
        int targetSeasonIndex = targetSeason.ordinal();

        // Qual é o dia do ano que queremos chegar?
        long targetDayOfYear = (targetSeasonIndex * SeasonManager.DAYS_PER_SEASON) + (targetDay - 1);

        long targetTotalDays = (currentYear * daysPerYear) + targetDayOfYear;

        // Se a estação pedida já passou neste ano, temos que ir para o ano que vem!
        if (targetDayOfYear < currentDayOfYear) {
            targetTotalDays += daysPerYear;
        }

        // Reconstrói os ticks (Dias totais alvo * 24000 + horário que estava)
        long targetTimeTicks = (targetTotalDays * 24000L) + timeInDay;

        TimeUtil.setDayTime(world, targetTimeTicks);

        source.sendSystemMessage(Component.literal("§eTempo avançado! A estação agora é §f" + targetSeason.name() + " §e(Dia " + targetDay + ")"));

        return 1;
    }
}