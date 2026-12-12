package com.medero.rural.festival;

import com.medero.rural.festival.commands.SeasonCommand;
import com.medero.rural.festival.commands.YearCommand;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.tag.ModTags;
import com.medero.rural.festival.world.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.GameRules;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;


public class RuralFestival implements ModInitializer {
	public static final String MOD_ID = "ruralfestival";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final GameRules.Key<GameRules.BooleanRule> RURAL_WATERING_ONLY =
			GameRuleRegistry.register(
					"ruralWateringOnly",
					GameRules.Category.UPDATES,
					GameRuleFactory.createBooleanRule(true)
			);
	public static Identifier id(String path) {
		return Identifier.of(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		LOGGER.info("Inicializando as estacoes de Rural Festival...");

		ModTags.register();



		SeasonalLeafLitterSpawner.register();
		VanillaLeafLitterRemoval.register();
		SeasonWeatherManager.register();
		SeasonCommand.register();
		YearCommand.register();
		SeasonSleepManager.register();
		RuralBlocks.initialize();  // Blocos primeiro!
		//RuralItems.initialize();   // Itens depois!
		DailyFarmingManager.register();
		RuralItems.registerModItems();
	}
}