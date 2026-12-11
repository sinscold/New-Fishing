package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/** Подковы для лошади: в слоте брони лошади дают +25% к скорости. */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class HorseshoeDefaults {
    @SubscribeEvent
    static void onModifyDefaults(ModifyDefaultComponentsEvent event) {
        event.modify(ModItems.HORSESHOE_ARMOR.get(), builder -> builder.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.MOVEMENT_SPEED,
                        new AttributeModifier(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "horseshoes_speed"),
                                0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                        EquipmentSlotGroup.BODY)
                .build()));
    }

    private HorseshoeDefaults() {}
}
