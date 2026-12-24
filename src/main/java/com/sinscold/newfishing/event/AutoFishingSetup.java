package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.IronRodDispenseBehavior;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** Железная удочка с приводом и сачок работают в раздатчике. */
@EventBusSubscriber(modid = NewFishing.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class AutoFishingSetup {
    @SubscribeEvent
    static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> DispenserBlock.registerBehavior(ModItems.IRON_FISHING_ROD.get(), new IronRodDispenseBehavior()));
        event.enqueueWork(() -> DispenserBlock.registerBehavior(ModItems.BUG_NET.get(), new com.sinscold.newfishing.item.BugNetDispenseBehavior()));
        event.enqueueWork(() -> DispenserBlock.registerBehavior(ModItems.FISH_FEED_BUCKET.get(), new com.sinscold.newfishing.item.FishFeedItem.DispenseBehavior()));
        // сумка для наживки на поясе даёт ещё один слот пояса (для мешочка безделушек)
        event.enqueueWork(com.sinscold.newfishing.compat.CuriosCompat::registerBaitBagSlot);
    }

    private AutoFishingSetup() {}
}
