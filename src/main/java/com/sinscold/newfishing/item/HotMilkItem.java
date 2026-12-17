package com.sinscold.newfishing.item;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Горячее молоко (новогоднее): красная кружка, быстро выпивается со звуком зелья,
 * 2 сытости и 6 насыщения; кружка не остаётся. С Farmer's Delight даёт «Комфорт» на минуту.
 */
public class HotMilkItem extends Item {
    public static final ResourceLocation COMFORT = ResourceLocation.fromNamespaceAndPath("farmersdelight", "comfort");
    public static final int COMFORT_TICKS = 1200;

    public HotMilkItem(Properties properties) {
        super(properties);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 16;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide) {
            giveComfort(entity);
        }
        return result;
    }

    /** «Комфорт» Farmer's Delight на минуту, если мод установлен. */
    public static void giveComfort(LivingEntity entity) {
        Holder<MobEffect> comfort = BuiltInRegistries.MOB_EFFECT.getHolder(COMFORT).orElse(null);
        if (comfort != null) {
            entity.addEffect(new MobEffectInstance(comfort, COMFORT_TICKS));
        }
    }
}
