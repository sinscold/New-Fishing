package com.sinscold.newfishing.block;

import com.sinscold.newfishing.block.entity.EatenLogBlockEntity;
import com.sinscold.newfishing.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Выеденное бревно: дом жуков (см. EatenLogBlockEntity). Сломанное выпускает жуков и роняет личинок. */
public class EatenLogBlock extends RotatedPillarBlock implements EntityBlock {
    public EatenLogBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EatenLogBlockEntity(pos, state);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof EatenLogBlockEntity be) be.process(level);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof EatenLogBlockEntity be) {
            be.dropContents(server);
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
