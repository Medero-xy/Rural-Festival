package com.medero.rural.festival;

import com.medero.rural.festival.block.CustomFarmlandBlock;
import com.medero.rural.festival.block.NaturalLeafLitterBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class RuralBlocks {

    public static final Block NATURAL_LEAF_LITTER;
    public static final Block CUSTOM_FARMLAND;

    static {
        NATURAL_LEAF_LITTER = createBlock("natural_leaf_litter",
                s -> new NaturalLeafLitterBlock(s.noOcclusion().noCollision()),
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES));

        CUSTOM_FARMLAND = createBlock("custom_farmland",
                CustomFarmlandBlock::new,
                BlockBehaviour.Properties.ofFullCopy(Blocks.FARMLAND));
    }

    private static Block createBlock(String name, java.util.function.Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties settings) {
        Identifier id = Identifier.fromNamespaceAndPath(RuralFestival.MOD_ID, name);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);

        // Passa a key para o settings e cria o bloco
        Block block = factory.apply(settings.setId(blockKey));

        // Registra o bloco
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        // Registra o BlockItem automaticamente
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        BlockItem item = new BlockItem(block, new Item.Properties()
                .setId(itemKey)
                .useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);

        return block;
    }

    public static void initialize() {
        RuralFestival.LOGGER.info("Inicializando os Blocos do Rural Festival");
    }
}