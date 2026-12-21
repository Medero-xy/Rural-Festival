package com.medero.rural.festival.commands;

import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.season.TimeUtil;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

public class YearCommand {

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            // Comando base: /year (mostra o ano atual)
            LiteralArgumentBuilder<CommandSourceStack> yearCmd = Commands.literal("year")
                    .executes(context -> {
                        ServerLevel world = context.getSource().getLevel();
                        long currentYear = calculateCurrentYear(world);

                        context.getSource().sendSystemMessage(Component.literal("§aAno atual: §f" + currentYear));
                        return 1;
                    })
                    // Subcomando: /year set <valor> (Apenas OP nível 2)
                    .then(Commands.literal("set")
                            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                            // Definimos o mínimo como 1. O Ano 1 é o início do mundo (Tempo 0 do Minecraft).
                            .then(Commands.argument("value", IntegerArgumentType.integer(1))
                                    .executes(context -> {
                                        ServerLevel world = context.getSource().getLevel();
                                        int targetYear = IntegerArgumentType.getInteger(context, "value");

                                        setYear(world, targetYear);

                                        context.getSource().sendSystemMessage(Component.literal("§eO ano do mundo foi definido para: §f" + targetYear));
                                        return 1;
                                    })
                            )
                    );

            dispatcher.register(yearCmd);
        });
    }

    /**
     * Calcula o ano atual baseado no tempo total do mundo.
     */
    public static long calculateCurrentYear(ServerLevel world) {
        long totalDays = TimeUtil.getDayTime(world) / 24000L;
        int daysPerYear = SeasonManager.DAYS_PER_SEASON * 4;

        // Se estamos no dia 0, a divisão dá 0. Somamos 1 para ser o "Ano 1".
        return (totalDays / daysPerYear) + 1L;
    }

    /**
     * Altera o tempo do mundo para bater com o ano desejado, mantendo a estação e o dia atual intactos.
     */
    private static void setYear(ServerLevel world, int targetYear) {
        long currentTime = TimeUtil.getDayTime(world);
        long timeInDay = currentTime % 24000L; // Mantém a hora exata (manhã, tarde, etc)
        long totalDays = currentTime / 24000L; // Dias totais passados

        int daysPerYear = SeasonManager.DAYS_PER_SEASON * 4;

        // Descobre em que dia do ano estamos (ex: Dia 15 da Primavera = Dia 14 do ano)
        long currentDayOfYear = totalDays % daysPerYear;

        // Calcula a nova quantidade de dias totais
        // Subtraímos 1 do targetYear porque o Ano 1 equivale a 0 anos completos passados.
        long targetTotalDays = ((targetYear - 1L) * daysPerYear) + currentDayOfYear;

        // Transforma os dias de volta em Ticks
        long targetTimeTicks = (targetTotalDays * 24000L) + timeInDay;

        // Define o novo tempo no mundo
        TimeUtil.setDayTime(world, targetTimeTicks);
    }
}