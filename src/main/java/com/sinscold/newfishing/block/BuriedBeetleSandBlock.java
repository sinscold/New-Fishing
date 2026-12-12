package com.sinscold.newfishing.block;

import java.util.List;

import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Песок с зарытым жуком-убийцей (выглядит как подозрительный песок). Раз в полсекунды (отложенный тик, не каждый тик) смотрит,
 * не проходит ли рядом существо (кроме жуков): тогда песок рассыпается обычным, а жук выпрыгивает и нападает. Если песок сломать,
 * жук выпрыгивает на того, кто сломал.
 */
public class BuriedBeetleSandBlock extends Block {
    private static final int POLL_TICKS = 10;

    public BuriedBeetleSandBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (!level.isClientSide) level.scheduleTick(pos, this, POLL_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        AABB area = new AABB(pos).inflate(2.0, 0.5, 2.0).expandTowards(0.0, 1.5, 0.0);
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && !(e instanceof Beetle) && !e.isSpectator() && !(e instanceof Player p && p.isCreative()));
        if (near.isEmpty()) {
            level.scheduleTick(pos, this, POLL_TICKS);
            return;
        }
        level.setBlock(pos, Blocks.SAND.defaultBlockState(), 3);
        pounce(level, pos, near.get(0));
    }

    private static void pounce(ServerLevel level, BlockPos pos, LivingEntity target) {
        Beetle beetle = ModEntities.KILLER_BEETLE.get().create(level);
        if (beetle == null) return;
        beetle.moveTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        level.addFreshEntity(beetle);
        beetle.leapAt(target);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server && !player.isCreative()) pounce(server, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }
}
