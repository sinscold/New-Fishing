package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.registry.ModEntities;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

/** Атрибуты жука и жука-убийцы (мод-шина). */
@EventBusSubscriber(modid = NewFishing.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class BeetleSetup {
    @SubscribeEvent
    static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.BEETLE.get(), Beetle.createAttributes(false).build());
        event.put(ModEntities.KILLER_BEETLE.get(), Beetle.createAttributes(true).build());
    }

    private BeetleSetup() {}
}
