package com.sinscold.newfishing.mixin;

import com.sinscold.newfishing.loot.LuckBonus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Под эффектом «Удача» веса записей в таблицах сундуков сглаживаются: редкое выпадает чаще (LuckBonus.flattenWeight). */
@Mixin(targets = "net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer$EntryBase")
public abstract class LootEntryWeightMixin {
    @Inject(method = "getWeight", at = @At("RETURN"), cancellable = true)
    private void newfishing$luckyWeight(float luck, CallbackInfoReturnable<Integer> cir) {
        int weight = cir.getReturnValueI();
        int flattened = LuckBonus.flattenWeight(weight);
        if (flattened != weight) cir.setReturnValue(flattened);
    }
}
