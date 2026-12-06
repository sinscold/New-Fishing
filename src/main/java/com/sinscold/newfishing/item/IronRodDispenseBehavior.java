package com.sinscold.newfishing.item;

import com.sinscold.newfishing.entity.AutoFishingHook;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;

/**
 * Раздатчик с железной удочкой: сигнал редстоуна забрасывает поплавок (удочка остаётся в раздатчике), сигнал при
 * закинутом поплавке сматывает его. Нужны леска и механический поплавок; в Незере не забрасывает (щелчок отказа).
 */
public class IronRodDispenseBehavior extends OptionalDispenseItemBehavior {
    @Override
    protected ItemStack execute(BlockSource source, ItemStack stack) {
        ServerLevel level = source.level();
        BlockPos pos = source.pos();
        AutoFishingHook existing = AutoFishingHook.find(level, pos);
        if (existing != null) {
            existing.reelIn();
            this.setSuccess(true);
            return stack;
        }
        RodMods mods = RodMods.get(stack);
        if (!mods.canAutoFish() || level.dimension() == Level.NETHER) {
            this.setSuccess(false);
            return stack;
        }
        int slot = -1;
        for (int i = 0; i < source.blockEntity().getContainerSize(); i++) {
            if (source.blockEntity().getItem(i) == stack) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            this.setSuccess(false);
            return stack;
        }
        Direction facing = source.state().getValue(DispenserBlock.FACING);
        level.addFreshEntity(AutoFishingHook.launch(level, pos, facing, slot, stack));
        level.playSound(null, pos, SoundEvents.FISHING_BOBBER_THROW, SoundSource.BLOCKS, 0.5F,
                0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        this.setSuccess(true);
        return stack;
    }
}
