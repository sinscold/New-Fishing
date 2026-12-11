package com.sinscold.newfishing.registry;

import java.util.List;
import java.util.Map;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Материалы брони. Подковы для лошади: защиты нет, только скорость (атрибут в event/HorseshoeDefaults). */
public final class ModArmorMaterials {
    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, NewFishing.MODID);

    /** Текстура на лошади: assets/newfishing/textures/entity/horse/armor/horse_armor_horseshoes.png. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> HORSESHOES = MATERIALS.register("horseshoes",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.BODY, 0), 0, SoundEvents.ARMOR_EQUIP_IRON,
                    () -> Ingredient.of(ModItems.HORSESHOE.get()),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "horseshoes"))),
                    0.0F, 0.0F));

    private ModArmorMaterials() {}
}
