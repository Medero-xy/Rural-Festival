package com.medero.rural.festival;

import com.medero.rural.festival.block.CustomFarmlandBlock;
import com.medero.rural.festival.block.NaturalLeafLitterBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

public class RuralBlocks {

    public static final Block NATURAL_LEAF_LITTER;
    public static final Block CUSTOM_FARMLAND;

    static {
        NATURAL_LEAF_LITTER = createBlock("natural_leaf_litter",
                s -> new NaturalLeafLitterBlock(s.nonOpaque().noCollision()),
                AbstractBlock.Settings.copy(Blocks.OAK_LEAVES));

        CUSTOM_FARMLAND = createBlock("custom_farmland",
                CustomFarmlandBlock::new,
                AbstractBlock.Settings.copy(Blocks.FARMLAND));
    }

    private static Block createBlock(String name, java.util.function.Function<AbstractBlock.Settings, Block> factory, AbstractBlock.Settings settings) {
        Identifier id = Identifier.of(RuralFestival.MOD_ID, name);
        RegistryKey<Block> blockKey = RegistryKey.of(RegistryKeys.BLOCK, id);

        // Passa a key para o settings e cria o bloco
        Block block = factory.apply(settings.registryKey(blockKey));

        // Registra o bloco
        Registry.register(Registries.BLOCK, blockKey, block);

        // Registra o BlockItem automaticamente
        RegistryKey<Item> itemKey = RegistryKey.of(RegistryKeys.ITEM, id);
        BlockItem item = new BlockItem(block, new Item.Settings()
                .registryKey(itemKey)
                .useBlockPrefixedTranslationKey());
        Registry.register(Registries.ITEM, itemKey, item);

        return block;
    }

    public static void initialize() {
        RuralFestival.LOGGER.info("Inicializando os Blocos do Rural Festival");
    }
}