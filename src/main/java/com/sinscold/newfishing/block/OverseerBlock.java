package com.sinscold.newfishing.block;

import javax.annotation.Nullable;

import com.sinscold.newfishing.item.FishFeedItem;
import com.sinscold.newfishing.world.FishStock;
import com.sinscold.newfishing.world.FishWaters;
import com.sinscold.newfishing.world.PoolScan;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Смотритель: следит за рыбой своего чанка. Компаратор получает от него сигнал: по единице за каждую пару рыб
 * (2 рыбы — 1, 30 рыб — 15). ПКМ показывает, сколько рыбы, икры и мальков, и что не так с бассейном.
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
        FishStock stock = FishWaters.stock(level, pos);
        if (stock != null && (random.nextInt(POOL_CHECK_ROUNDS) == 0 || !stock.isPool())) look(level, pos);
        this.refresh(state, level, pos);
    }

    private void refresh(BlockState state, ServerLevel level, BlockPos pos) {
        FishStock stock = FishWaters.stock(level, pos);
        int signal = stock == null || !stock.hasWater() ? 0 : Mth.clamp(stock.fish() / 2, 0, 15);
        if (state.getValue(SIGNAL) != signal) level.setBlock(pos, state.setValue(SIGNAL, signal), 3);
    }

    /** Проверить водоём чанка: уже известный или ближайшую к Смотрителю воду. null — воды рядом нет. */
    @Nullable
    private static PoolScan look(ServerLevel level, BlockPos pos) {
        FishStock stock = FishWaters.stock(level, pos);
        if (stock == null) return null;
        if (stock.water() != null) {
            PoolScan scan = FishWaters.checkPool(level, stock.water());
            if (scan.result() != PoolScan.Result.NO_WATER) return scan;
        }
        BlockPos water = nearestWater(level, pos);
        return water == null ? null : FishWaters.checkPool(level, water);
    }

    @Nullable
    private static BlockPos nearestWater(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        BlockPos best = null;
        for (BlockPos at : BlockPos.betweenClosed(chunk.getMinBlockX(), pos.getY() - 6, chunk.getMinBlockZ(),
                chunk.getMaxBlockX(), pos.getY() + 6, chunk.getMaxBlockZ())) {
            if ((best == null || at.distSqr(pos) < best.distSqr(pos)) && PoolScan.isWater(level, at)
                    && !level.getBlockState(at).is(net.minecraft.tags.BlockTags.FENCES)) {
                best = at.immutable();
            }
        }
        return best;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            PoolScan scan = look(server, pos);
            this.refresh(state, server, pos);
            player.sendSystemMessage(report(server, pos, scan));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static Component report(ServerLevel level, BlockPos pos, @Nullable PoolScan scan) {
        FishStock stock = FishWaters.stock(level, pos);
        if (stock == null || !stock.hasWater()) return Component.translatable("message.newfishing.overseer.no_water");
        MutableComponent text = Component.translatable("message.newfishing.overseer.fish", stock.fish(), stock.capacity());
        if (stock.eggs() > 0) text.append("\n").append(Component.translatable("message.newfishing.overseer.eggs", stock.eggs(), days(stock.eggTicksLeft())));
        if (stock.fry() > 0) text.append("\n").append(Component.translatable("message.newfishing.overseer.fry", stock.fry()));
        if (stock.fish() < FishStock.MIN) text.append("\n").append(Component.translatable("message.newfishing.overseer.recovery", days(stock.recoveryTicksLeft())));
        if (stock.isPool()) {
            long feed = stock.feedLeft(level.getGameTime());
            text.append("\n").append(feed > 0 ? Component.translatable("message.newfishing.overseer.fed", days(feed))
                    : Component.translatable("message.newfishing.overseer.hungry"));
        } else if (scan != null) {
            text.append("\n").append(FishFeedItem.describe(scan));
        }
        return text;
    }

    private static String days(long ticks) {
        return String.format(java.util.Locale.ROOT, "%.1f", ticks / (double) FishStock.DAY);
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
