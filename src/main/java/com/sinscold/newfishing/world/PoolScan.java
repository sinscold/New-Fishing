package com.sinscold.newfishing.world;

import com.sinscold.newfishing.registry.ModTags;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Проверка бассейна для разведения рыбы: заливка по воде от точки. Дно и стенки каменные (тег newfishing:pool_lining),
 * а с рекой, озером или морем бассейн соединён затопленным забором. Верх может быть любым.
 *
 * @param where где ошибка (не каменный блок) или любая клетка воды
 * @param cells вся найденная вода; у открытой воды (TOO_BIG) только её часть
 * @param parts вода по чанкам (ключ — ChunkPos.asLong)
 */
public record PoolScan(Result result, BlockPos where, LongOpenHashSet cells, Long2ObjectMap<Part> parts) {
    /** Часть водоёма в одном чанке: любая её клетка и сколько в ней блоков воды (0 — открытая вода, не считали). */
    public record Part(BlockPos water, int blocks) {}

    public enum Result { POOL, NOT_STONE, NO_GATE, TOO_SMALL, TOO_BIG, NO_WATER, UNLOADED }

    private PoolScan(Result result, BlockPos where) {
        this(result, where, new LongOpenHashSet(), new Long2ObjectOpenHashMap<>());
    }

    private static PoolScan of(Result result, BlockPos where, LongOpenHashSet cells) {
        Long2ObjectMap<Part> parts = new Long2ObjectOpenHashMap<>();
        for (long cell : cells) {
            BlockPos at = BlockPos.of(cell);
            int blocks = result == Result.TOO_BIG ? 0 : 1;
            parts.merge(ChunkPos.asLong(at), new Part(at, blocks), (old, one) -> new Part(old.water(), old.blocks() + one.blocks()));
        }
        return new PoolScan(result, where, cells, parts);
    }

    private static final int SMALLEST = 9;
    private static final int BIGGEST = 4096;
    /** Забор может быть толщиной до трёх блоков. */
    private static final int GATE_DEPTH = 3;

    public static boolean isWater(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    public static PoolScan scan(ServerLevel level, BlockPos start) {
        if (!level.isLoaded(start)) return new PoolScan(Result.UNLOADED, start);
        if (!isWater(level, start) || level.getBlockState(start).is(BlockTags.FENCES)) return new PoolScan(Result.NO_WATER, start);
        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(start.asLong());
        queue.enqueue(start.asLong());
        boolean gate = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        BlockPos notStone = null;
        while (!queue.isEmpty()) {
            pos.set(queue.dequeueLong());
            for (Direction side : Direction.values()) {
                next.setWithOffset(pos, side);
                if (!level.isLoaded(next)) return new PoolScan(Result.UNLOADED, next.immutable());
                BlockState state = level.getBlockState(next);
                boolean wet = state.getFluidState().is(FluidTags.WATER);
                if (wet && state.is(BlockTags.FENCES)) {
                    gate = gate || leadsToWildWater(level, next, side);
                } else if (wet && state.getCollisionShape(level, next).isEmpty()) {
                    if (seen.add(next.asLong())) {
                        if (seen.size() > BIGGEST) return of(Result.TOO_BIG, start, seen);
                        queue.enqueue(next.asLong());
                    }
                } else if (side != Direction.UP && notStone == null && !state.is(ModTags.POOL_LINING)) {
                    notStone = next.immutable();
                }
            }
        }
        // сначала заливка до конца: у открытой воды главная беда не берег, а размер
        if (notStone != null) return of(Result.NOT_STONE, notStone, seen);
        if (seen.size() < SMALLEST) return of(Result.TOO_SMALL, start, seen);
        return of(gate ? Result.POOL : Result.NO_GATE, start, seen);
    }

    /** За затопленным забором (по прямой) вода чанка, где рыба водится сама. */
    private static boolean leadsToWildWater(ServerLevel level, BlockPos fence, Direction side) {
        BlockPos.MutableBlockPos pos = fence.mutable();
        for (int i = 0; i < GATE_DEPTH; i++) {
            pos.move(side);
            if (!level.isLoaded(pos) || !isWater(level, pos)) return false;
            if (level.getBlockState(pos).is(BlockTags.FENCES)) continue;
            FishStock stock = FishWaters.stock(level, pos);
            return stock != null && stock.isNatural();
        }
        return false;
    }
}
