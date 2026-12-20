package com.sinscold.newfishing.block;

import com.mojang.serialization.MapCodec;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Трёхлистный клевер: блок из 1–4 частей, как розовые лепестки (ставится в тот же блок, пока частей меньше 4).
 * Одна из частей может быть четырёхлистным клевером (FOUR_LEAF): так он генерируется на лугах (1 к 100) и так
 * ставится предмет четырёхлистного клевера (FourLeafCloverItem) — в пустое место или к трёхлистным в тот же блок.
 * Ломается: трёхлистный клевер по числу частей (одна часть — четырёхлистный, если он есть).
 */
public class CloverBlock extends BushBlock implements BonemealableBlock {
    public static final MapCodec<CloverBlock> CODEC = simpleCodec(CloverBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty AMOUNT = BlockStateProperties.FLOWER_AMOUNT;
    public static final BooleanProperty FOUR_LEAF = BooleanProperty.create("four_leaf");
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

    public CloverBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(AMOUNT, 1).setValue(FOUR_LEAF, false));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, AMOUNT, FOUR_LEAF);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    private static boolean isFourLeaf(ItemStack stack) {
        return stack.is(ModItems.FOUR_LEAF_CLOVER.get());
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        ItemStack stack = context.getItemInHand();
        if (!context.isSecondaryUseActive() && state.getValue(AMOUNT) < 4
                && (stack.is(this.asItem()) || (isFourLeaf(stack) && !state.getValue(FOUR_LEAF)))) {
            return true;
        }
        return super.canBeReplaced(state, context);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean four = isFourLeaf(context.getItemInHand());
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        if (existing.is(this)) {
            return existing.setValue(AMOUNT, Math.min(4, existing.getValue(AMOUNT) + 1))
                    .setValue(FOUR_LEAF, existing.getValue(FOUR_LEAF) || four);
        }
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(FOUR_LEAF, four);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        int amount = state.getValue(AMOUNT);
        if (amount < 4) {
            level.setBlock(pos, state.setValue(AMOUNT, amount + 1), 2);
        } else {
            // полный блок: клевер сажается на соседний блок, размноженный с шансом 1 к 100 четырёхлистный
            java.util.List<net.minecraft.core.Direction> dirs = new java.util.ArrayList<>(net.minecraft.core.Direction.Plane.HORIZONTAL.stream().toList());
            java.util.Collections.shuffle(dirs, new java.util.Random(random.nextLong()));
            for (net.minecraft.core.Direction d : dirs) {
                BlockPos target = pos.relative(d);
                BlockState there = level.getBlockState(target);
                if (there.is(this) && there.getValue(AMOUNT) < 4) {
                    level.setBlock(target, there.setValue(AMOUNT, there.getValue(AMOUNT) + 1), 2);
                    return;
                }
                if (there.isAir() && this.canSurvive(this.defaultBlockState(), level, target)) {
                    boolean four = random.nextInt(100) == 0;
                    level.setBlock(target, this.defaultBlockState().setValue(FACING, d).setValue(FOUR_LEAF, four), 2);
                    return;
                }
            }
        }
    }
}
