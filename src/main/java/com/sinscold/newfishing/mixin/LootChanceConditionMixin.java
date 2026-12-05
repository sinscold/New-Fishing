package com.sinscold.newfishing.mixin;

import com.sinscold.newfishing.loot.LuckBonus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.BonusLevelTableCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;

/**
 * Эффект «Удача» и редкий дроп с блоков и мобов: шансовые условия таблиц (случайный шанс, шанс с бонусом от чар,
 * таблица бонуса от чар) под эффектом срабатывают ещё в 2,5% случаев за уровень (LuckBonus.luckyChance).
 */
@Mixin({LootItemRandomChanceCondition.class, LootItemRandomChanceWithEnchantedBonusCondition.class, BonusLevelTableCondition.class})
public abstract class LootChanceConditionMixin {
    @Inject(method = "test(Lnet/minecraft/world/level/storage/loot/LootContext;)Z", at = @At("HEAD"), cancellable = true)
    private void newfishing$luckyChance(LootContext context, CallbackInfoReturnable<Boolean> cir) {
        if (LuckBonus.luckyChance(context)) cir.setReturnValue(true);
    }
}
