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
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("item.newfishing.four_leaf_clover.desc")
                .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
    }

    /** BlockItem берёт название у блока (то есть у трёхлистного клевера); у этого предмета своё название. */
    @Override
    public String getDescriptionId() {
        return "item.newfishing.four_leaf_clover";
    }

    @Override
    public void registerBlocks(Map<Block, Item> map, Item item) {}
}
