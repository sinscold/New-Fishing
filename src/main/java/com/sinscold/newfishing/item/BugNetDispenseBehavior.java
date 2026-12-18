package com.sinscold.newfishing.item;

import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Сачок в раздатчике ловит одного моба перед собой в радиусе 2 блоков от клетки перед раздатчиком; пойманный остаётся внутри раздатчика. */
public class BugNetDispenseBehavior extends OptionalDispenseItemBehavior {
    public static final double RADIUS = 2.0;

    @Override
    protected ItemStack execute(BlockSource source, ItemStack stack) {
        ServerLevel level = source.level();
        BlockPos pos = source.pos();
        Direction facing = source.state().getValue(DispenserBlock.FACING);
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 front = Vec3.atCenterOf(pos.relative(facing));
        Vec3 normal = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        List<LivingEntity> mobs = level.getEntitiesOfClass(LivingEntity.class, new AABB(front, front).inflate(RADIUS),
                e -> CapturedMobs.isCatchable(e, null) && e.position().subtract(center).dot(normal) > 0.3);
        mobs.sort(Comparator.comparingDouble(e -> e.distanceToSqr(front)));
        for (LivingEntity mob : mobs) {
            ItemStack captured = CapturedMobs.capture(mob);
            if (captured.isEmpty()) continue;
            ItemStack rest = HopperBlockEntity.addItem(null, source.blockEntity(), captured, null);
            if (!rest.isEmpty()) {
                this.setSuccess(false); // некуда положить: ловить не будем
                return stack;
            }
            CapturedMobs.dropLeash(mob);
            mob.discard();
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.8F, 1.2F);
            stack.hurtAndBreak(1, level, (net.minecraft.server.level.ServerPlayer) null, item -> {});
            this.setSuccess(true);
            return stack;
        }
        this.setSuccess(false);
        return stack;
    }
}
