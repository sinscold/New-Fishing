package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.HotMilkItem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/** Горячий шоколад Farmer's Delight тоже даёт «Комфорт» на минуту (как горячее молоко). */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class HotDrinkEvents {
    private static final ResourceLocation HOT_COCOA = ResourceLocation.fromNamespaceAndPath("farmersdelight", "hot_cocoa");

    private HotDrinkEvents() {
    }

    @SubscribeEvent
    public static void onFinish(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (HOT_COCOA.equals(BuiltInRegistries.ITEM.getKey(event.getItem().getItem()))) {
            HotMilkItem.giveComfort(event.getEntity());
        }
    }
}
