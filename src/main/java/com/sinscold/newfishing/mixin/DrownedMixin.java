package com.sinscold.newfishing.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.sinscold.newfishing.item.HarpoonItem;
import com.sinscold.newfishing.item.RodMods;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * Утопленник появляется с гарпуном так же часто, как с трезубцем (6,25%), и во всех тех же случаях: естественный спаун,
 * структуры, спаунеры, яйца. Ванильный трезубец и удочка выдаются раньше (10%), поэтому шанс считается от оставшихся 90%.
 */
@Mixin(Drowned.class)
public abstract class DrownedMixin {
    private static final float NEWFISHING$CHANCE = 0.0625F / 0.9F;

    @Inject(method = "finalizeSpawn", at = @At("TAIL"), require = 0)
    private void newfishing$giveHarpoon(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType,
            SpawnGroupData data, CallbackInfoReturnable<SpawnGroupData> cir) {
        Drowned self = (Drowned) (Object) this;
        if (self.getMainHandItem().is(Items.FISHING_ROD)) {
            // удочка утопленника сразу с обычными снастями
            RodMods.set(self.getMainHandItem(), new RodMods(new ItemStack(ModItems.FISHING_LINE.get()), new ItemStack(ModItems.FISHING_HOOK.get())));
        } else if (self.getMainHandItem().isEmpty() && level.getRandom().nextFloat() < NEWFISHING$CHANCE) {
            // шанс зачарования оружия как у ванильных мобов: растёт со сложностью
            self.setItemSlot(EquipmentSlot.MAINHAND, HarpoonItem.forDrowned(self, level.getRandom(), 0.25F * difficulty.getSpecialMultiplier()));
        }
    }

    /** Гарпун, как и трезубец, утопленник не меняет на подобранное оружие. */
    @Inject(method = "canReplaceCurrentItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void newfishing$keepHarpoon(ItemStack candidate, ItemStack existing, CallbackInfoReturnable<Boolean> cir) {
        if (existing.is(ModItems.HARPOON.get())) cir.setReturnValue(false);
    }
}
