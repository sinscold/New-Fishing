package com.sinscold.newfishing.world;

import com.sinscold.newfishing.Config;
import com.sinscold.newfishing.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ванильный наблюдатель вместо Смотрителя: пока его лицо смотрит на блок-источник воды, с обратной стороны идёт постоянный
 * сигнал по числу рыбы в чанке этой воды (по единице за пару рыб, 2 — 1, 30 — 15). Обычный импульс при смене блока остаётся.
 * Состояние блока не меняется: сила считается при запросе (ObserverBlockMixin), а соседей раз в 5 секунд оповещает отложенный тик.
 * Он заведён на блок Смотрителя, а не наблюдателя, чтобы не мешать импульсам (ServerLevelMixin передаёт его сюда).
 */
public final class ObserverFish {
    private static final int INTERVAL = 100;
    /** Бассейн (заливка по воде) перепроверяется примерно раз в минуту. */
    private static final int POOL_CHECK_ROUNDS = 12;

    /** Наблюдатель с лицом к источнику воды там, где есть популяции рыбы. */
    public static boolean watches(BlockGetter getter, BlockPos pos, BlockState state) {
        if (!(getter instanceof ServerLevel level) || !Config.observerCountsFish() || !FishWaters.applies(level)) return false;
        BlockPos water = pos.relative(state.getValue(ObserverBlock.FACING));
        if (!level.isLoaded(water)) return false;
        BlockState front = level.getBlockState(water);
        return front.is(Blocks.WATER) && front.getFluidState().isSource();
    }

    /** Сила сигнала сзади наблюдателя. Заодно запускает отсчёт для наблюдателей, поставленных до обновления мода. */
    public static int signal(BlockGetter getter, BlockPos pos, BlockState state) {
        if (!watches(getter, pos, state)) return 0;
        ServerLevel level = (ServerLevel) getter;
        schedule(level, pos, INTERVAL);
        FishStock stock = FishWaters.stock(level, pos.relative(state.getValue(ObserverBlock.FACING)));
        return stock == null || !stock.hasWater() ? 0 : Mth.clamp(stock.fish() / 2, 0, 15);
    }

    public static void schedule(ServerLevel level, BlockPos pos, int delay) {
        Block key = ModBlocks.OVERSEER.get();
        if (!level.getBlockTicks().hasScheduledTick(pos, key)) level.scheduleTick(pos.immutable(), key, delay);
    }

    /** Раз в 5 секунд: рыбы могло прибавиться или убавиться. */
    public static void tick(ServerLevel level, BlockPos pos, BlockState state) {
        if (!watches(level, pos, state)) return; // воды больше нет: отсчёт начнётся заново, когда она появится
        schedule(level, pos, INTERVAL);
        BlockPos water = pos.relative(state.getValue(ObserverBlock.FACING));
        FishStock stock = FishWaters.stock(level, water);
        if (stock != null && !stock.hasWater()) FishWaters.onCast(level, water); // рукотворная вода, которую ещё не замечали
        else if (stock != null && stock.isPool() && level.random.nextInt(POOL_CHECK_ROUNDS) == 0) FishWaters.checkPool(level, stock.water());
        notifyBack(level, pos, state);
    }

    /** То же, что ванильный updateNeighborsInFront: блок за спиной наблюдателя и его соседи. */
    public static void notifyBack(ServerLevel level, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(ObserverBlock.FACING);
        BlockPos back = pos.relative(facing.getOpposite());
        level.neighborChanged(back, state.getBlock(), pos);
        level.updateNeighborsAtExceptFromFacing(back, state.getBlock(), facing);
    }

    private ObserverFish() {}
}
