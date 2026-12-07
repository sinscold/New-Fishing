package com.sinscold.newfishing.item;

import java.util.Map;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Четырёхлистный клевер: ставится как часть блока клевера (CloverBlock.FOUR_LEAF). Блок по-прежнему «принадлежит»
 * трёхлистному клеверу (registerBlocks ничего не записывает), поэтому выбор блока колёсиком даёт обычный клевер.
 */
public class FourLeafCloverItem extends BlockItem {
    public FourLeafCloverItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void registerBlocks(Map<Block, Item> map, Item item) {}
}
