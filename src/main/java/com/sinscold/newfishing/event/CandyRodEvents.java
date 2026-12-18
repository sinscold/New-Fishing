package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;

/** Карамельная удочка (обычная удочка с custom_model_data 1) не горит в печи, в отличие от обычной. */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class CandyRodEvents {
    @SubscribeEvent
    static void onFuel(FurnaceFuelBurnTimeEvent event) {
        var stack = event.getItemStack();
        if (stack.is(Items.FISHING_ROD) && stack.has(DataComponents.CUSTOM_MODEL_DATA)
                && stack.get(DataComponents.CUSTOM_MODEL_DATA).value() == 1) {
            event.setBurnTime(0);
        }
    }

    private CandyRodEvents() {}
}
