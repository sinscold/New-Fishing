package com.sinscold.newfishing.block;

import java.util.List;

import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;

/**
 * Песок с зарытым жуком-убийцей (выглядит как подозрительный песок). Раз в полсекунды (отложенный тик, не каждый тик) смотрит,
 * не проходит ли рядом существо (кроме жуков; крадущихся игроков, творческих и наблюдателей жук не замечает): тогда песок рассыпается
 * обычным, жук выпрыгивает и нападает, а по цепочке выпрыгивают и жуки соседних блоков до 5 блоков от этого. Если песок сломать,
 * жук выпрыгивает на того, кто сломал (кроме крадущегося). Свойство {@link #LARVA}: в песок посадили личинку, через игровой день из неё созреет жук.
 * Кистью песок очищается: личинка возвращается предметом, жук-убийца попадает в инвентарь пойманным (см. BeetleEvents).
 */
public class BuriedBeetleSandBlock extends Block {
    public static final BooleanProperty LARVA = BooleanProperty.create("larva");
    private static final int POLL_TICKS = 10;
    private static final int LARVA_TICKS = 24000;
    private static final int CHAIN_RADIUS = 5;

    private final boolean red;

    public BuriedBeetleSandBlock(Properties properties, boolean red) {
        super(properties);
        this.red = red;
        registerDefaultState(stateDefinition.any().setValue(LARVA, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LARVA);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (!level.isClientSide) level.scheduleTick(pos, this, state.getValue(LARVA) ? LARVA_TICKS : POLL_TICKS);
    }

    /** Обычный песок того же цвета, во что рассыпается этот блок. */
    public static BlockState plainOf(BlockState buried) {
        return buried.getBlock() instanceof BuriedBeetleSandBlock b && b.red ? Blocks.RED_SAND.defaultBlockState() : Blocks.SAND.defaultBlockState();
    }

    private static boolean notices(LivingEntity e) {
        if (!e.isAlive() || e instanceof Beetle || e.isSpectator()) return false;
        return !(e instanceof Player p && (p.isCreative() || p.isShiftKeyDown()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        if (!level.isClientSide && fromPos.equals(pos.below()) && !isSupported(level, pos)) level.scheduleTick(pos, this, 1);
    }

    private static boolean isSupported(Level level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return !below.getCollisionShape(level, pos.below()).isEmpty() || !level.getFluidState(pos.below()).isEmpty();
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!isSupported(level, pos)) { // под песком ничего нет: жук выпрыгивает, песок обычный и падает
            level.setBlock(pos, plainOf(state), 3); // обычный песок сам запланирует падение
            burst(level, pos, plainOf(state));
            if (state.getValue(LARVA)) {
                Block.popResource(level, pos, new ItemStack(com.sinscold.newfishing.registry.ModItems.FAT_GRUB.get()));
            } else {
                pounce(level, pos, null);
            }
            return;
        }
        if (state.getValue(LARVA)) { // личинка подросла: теперь тут жук-убийца
            level.setBlock(pos, state.setValue(LARVA, false), 3);
            return;
        }
        AABB area = new AABB(pos).inflate(3.5, 1.0, 3.5).expandTowards(0.0, 1.5, 0.0);
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, area, BuriedBeetleSandBlock::notices);
        if (near.isEmpty()) {
            level.scheduleTick(pos, this, POLL_TICKS);
            return;
        }
        LivingEntity target = near.get(0);
        wake(level, pos, target);
        // цепочка: ближайшие жуки в песке выбираются следом
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-CHAIN_RADIUS, -2, -CHAIN_RADIUS), pos.offset(CHAIN_RADIUS, 2, CHAIN_RADIUS))) {
            BlockState other = level.getBlockState(p);
            if (!p.equals(pos) && other.getBlock() instanceof BuriedBeetleSandBlock && !other.getValue(LARVA)) wake(level, p.immutable(), target);
        }
    }

    private static void wake(ServerLevel level, BlockPos pos, LivingEntity target) {
        BlockState plain = plainOf(level.getBlockState(pos));
        level.setBlock(pos, plain, 3);
        burst(level, pos, plain);
        pounce(level, pos, target);
    }

    private static void pounce(ServerLevel level, BlockPos pos, LivingEntity target) {
        Beetle beetle = ModEntities.KILLER_BEETLE.get().create(level);
        if (beetle == null) return;
        beetle.moveTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        level.addFreshEntity(beetle);
        if (target != null) beetle.leapAt(target);
    }

    /** Звук удара по песку и разлетающиеся частицы песка: жук выпрыгивает из песка или зарывается в него. */
    public static void burst(ServerLevel level, BlockPos pos) {
        BlockState now = level.getBlockState(pos);
        burst(level, pos, now.getBlock() instanceof BuriedBeetleSandBlock ? plainOf(now) : now.is(Blocks.RED_SAND) ? now : Blocks.SAND.defaultBlockState());
    }

    public static void burst(ServerLevel level, BlockPos pos, BlockState plain) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, plain),
                pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 24, 0.25, 0.1, 0.25, 0.15);
        level.playSound(null, pos, SoundEvents.SAND_HIT, SoundSource.BLOCKS, 1.0F, 0.7F);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server && !player.isCreative()) {
            if (state.getValue(LARVA)) {
                Block.popResource(server, pos, new ItemStack(com.sinscold.newfishing.registry.ModItems.FAT_GRUB.get()));
            } else if (!player.isShiftKeyDown()) {
                burst(server, pos, plainOf(state));
                pounce(server, pos, player);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
