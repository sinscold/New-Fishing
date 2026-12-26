package com.sinscold.newfishing.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.sinscold.newfishing.registry.ModBlocks;
import com.sinscold.newfishing.world.ObserverFish;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Отложенный тик с ключом «Смотритель» на месте наблюдателя: пора проверить рыбу (см. ObserverFish). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "tickBlock", at = @At("HEAD"), cancellable = true)
    private void newfishing$observerFish(BlockPos pos, Block block, CallbackInfo ci) {
        if (block != ModBlocks.OVERSEER.get()) return;
        ServerLevel level = (ServerLevel) (Object) this;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ObserverBlock)) return;
        ObserverFish.tick(level, pos, state);
        ci.cancel();
    }
}
