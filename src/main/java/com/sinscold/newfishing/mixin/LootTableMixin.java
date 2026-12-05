package com.sinscold.newfishing.mixin;

import java.util.function.Consumer;

import com.sinscold.newfishing.loot.LuckBonus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;

/** Запоминает уровень эффекта «Удача» на время раскрытия таблицы сундука (для LootEntryWeightMixin). */
@Mixin(LootTable.class)
public abstract class LootTableMixin {
    @Inject(method = "getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V", at = @At("HEAD"))
    private void newfishing$luckStart(LootContext context, Consumer<ItemStack> output, CallbackInfo ci) {
        LuckBonus.push(LuckBonus.chestLevel(context));
    }

    @Inject(method = "getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V", at = @At("RETURN"))
    private void newfishing$luckEnd(LootContext context, Consumer<ItemStack> output, CallbackInfo ci) {
        LuckBonus.pop();
    }
}
