package com.sinscold.newfishing.item;

import com.sinscold.newfishing.block.BuriedBeetleSandBlock;
import com.sinscold.newfishing.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Личинка: наживка, а ещё её можно посадить в песок (ПКМ): песок становится «подозрительным», через игровой день из личинки созреет жук-убийца. */
public class FatGrubItem extends Item {
    public FatGrubItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.SAND) && !state.is(Blocks.RED_SAND)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            net.minecraft.world.level.block.Block buried = (state.is(Blocks.RED_SAND) ? ModBlocks.BURIED_BEETLE_RED_SAND : ModBlocks.BURIED_BEETLE_SAND).get();
            level.setBlock(pos, buried.defaultBlockState().setValue(BuriedBeetleSandBlock.LARVA, true), 3);
            level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
            context.getItemInHand().consume(1, context.getPlayer());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
