package com.medero.rural.festival;

import com.medero.rural.festival.commands.SeasonCommand;
import com.medero.rural.festival.commands.YearCommand;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.tag.ModTags;
import com.medero.rural.festival.world.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.rule.GameRule;
import net.minecraft.world.rule.GameRuleCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;



public class RuralFestival implements ModInitializer {
	public static final String MOD_ID = "ruralfestival";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final GameRule<Boolean> RURAL_WATERING_ONLY = GameRuleBuilder
			.forBoolean(true)
			.category(GameRuleCategory.UPDATES)
			.buildAndRegister(id("rural_watering_only"));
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