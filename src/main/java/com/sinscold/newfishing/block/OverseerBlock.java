package com.sinscold.newfishing.block;

import javax.annotation.Nullable;

import com.sinscold.newfishing.world.FishStock;
import com.sinscold.newfishing.world.FishWaters;
import com.sinscold.newfishing.world.PoolScan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Смотритель: пока касается воды любой стороной, испускает сигнал красного камня по числу рыбы в чанке этой воды:
 * по единице за каждую пару рыб (2 рыбы — 1, 30 рыб — 15). Компаратор читает то же число.
 */
public class OverseerBlock extends Block {
    public static final IntegerProperty SIGNAL = BlockStateProperties.POWER;
    private static final int INTERVAL = 100;
    /** Стройка бассейна (заливка по воде) перепроверяется реже, примерно раз в минуту. */
    private static final int POOL_CHECK_ROUNDS = 12;

    public OverseerBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState().setValue(SIGNAL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIGNAL);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.scheduleTick(pos, this, INTERVAL);
        BlockPos water = touchedWater(level, pos);
        FishStock stock = water == null ? null : FishWaters.stock(level, water);
        if (stock != null && (random.nextInt(POOL_CHECK_ROUNDS) == 0 || !stock.isPool())) checkWater(level, stock, water);
        refresh(state, level, pos, water);
    }

    /** Рядом появилась или пропала вода: сигнал меняется сразу, не дожидаясь очередной проверки. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level instanceof ServerLevel server) refresh(state, server, pos, touchedWater(server, pos));
    }

    private static void refresh(BlockState state, ServerLevel level, BlockPos pos, @Nullable BlockPos water) {
        FishStock stock = water == null ? null : FishWaters.stock(level, water);
        int signal = stock == null || !stock.hasWater() ? 0 : Mth.clamp(stock.fish() / 2, 0, 15);
        if (state.getValue(SIGNAL) != signal) level.setBlock(pos, state.setValue(SIGNAL, signal), 3);
    }

    /** Вода вплотную к блоку (сначала в его же чанке, на границе годится и соседний); null — не касается воды. */
    @Nullable
    private static BlockPos touchedWater(ServerLevel level, BlockPos pos) {
        BlockPos found = null;
        for (Direction side : Direction.values()) {
            BlockPos at = pos.relative(side);
            if (!level.isLoaded(at) || !PoolScan.isWater(level, at)) continue;
            if (new ChunkPos(at).equals(new ChunkPos(pos))) return at;
            if (found == null) found = at;
        }
        return found;
    }

    /** Проверить водоём чанка: уже известный, а если там больше нет воды, то тот, которого касается Смотритель. */
    private static void checkWater(ServerLevel level, FishStock stock, BlockPos water) {
        if (stock.water() != null && FishWaters.checkPool(level, stock.water()).result() != PoolScan.Result.NO_WATER) return;
        FishWaters.checkPool(level, water);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getValue(SIGNAL);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(SIGNAL);
    }
}
