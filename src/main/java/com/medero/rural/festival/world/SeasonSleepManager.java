package com.medero.rural.festival.world;

import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.level.Level;

/**
 * No Rural Festival dá para dormir a qualquer hora no Overworld. Dormir de dia também pula
 * para a manhã seguinte, como no Harvest Moon. Quem aplica isso é o BedRuleMixin.
 */
public class SeasonSleepManager {

    /**
     * Só muda a cama comum (que no Minecraft só funciona no escuro). Camas que explodem, como no
     * Nether e no End, continuam iguais.
     */
    public static boolean canSleepAnyTime(BedRule rule, Level level) {
        return level.dimension() == Level.OVERWORLD && rule.canSleep() == BedRule.Rule.WHEN_DARK;
    }
}
