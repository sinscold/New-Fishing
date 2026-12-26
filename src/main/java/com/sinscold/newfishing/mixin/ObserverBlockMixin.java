package com.sinscold.newfishing.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.sinscold.newfishing.world.ObserverFish;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Наблюдатель, смотрящий на источник воды, испускает сигнал по числу рыбы в чанке (см. ObserverFish). Импульсы прежние. */
@Mixin(ObserverBlock.class)
public abstract class ObserverBlockMixin {
    @Inject(method = "getSignal", at = @At("RETURN"), cancellable = true)
    private void newfishing$fishSignal(BlockState state, BlockGetter getter, BlockPos pos, Direction side, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() != 0 || state.getValue(ObserverBlock.FACING) != side) return;
        int signal = ObserverFish.signal(getter, pos, state);
        if (signal > 0) cir.setReturnValue(signal);
    }

    @Inject(method = "onPlace", at = @At("TAIL"))
    private void newfishing$placed(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved, CallbackInfo ci) {
        if (!state.is(old.getBlock()) && level instanceof ServerLevel server && ObserverFish.watches(server, pos, state)) ObserverFish.schedule(server, pos, 1);
    }

    @Inject(method = "updateShape", at = @At("HEAD"))
    private void newfishing$waterAppeared(BlockState state, Direction side, BlockState front, LevelAccessor level, BlockPos pos, BlockPos frontPos,
            CallbackInfoReturnable<BlockState> cir) {
        if (state.getValue(ObserverBlock.FACING) == side && level instanceof ServerLevel server && ObserverFish.watches(server, pos, state)) {
            ObserverFish.schedule(server, pos, 1);
        }
    }

    /** Наблюдателя сломали или сдвинули: блок за ним теряет сигнал. */
    @Inject(method = "onRemove", at = @At("TAIL"))
    private void newfishing$removed(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved, CallbackInfo ci) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server && ObserverFish.watches(server, pos, state)) ObserverFish.notifyBack(server, pos, state);
    }
}
