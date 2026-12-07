package com.sinscold.newfishing.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sinscold.newfishing.registry.ModItems;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/** Подковка: в сундуке любой ванильной структуры (таблицы `minecraft:chests/...`, кроме бонусного сундука) с шансом 1 к 50. */
public class HorseshoeModifier extends LootModifier {
    public static final MapCodec<HorseshoeModifier> CODEC =
            RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, HorseshoeModifier::new));
    private static final double CHANCE = 0.02;

    public HorseshoeModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ResourceLocation id = context.getQueriedLootTableId();
        if (id.getNamespace().equals("minecraft") && id.getPath().startsWith("chests/")
                && !id.getPath().equals("chests/spawn_bonus_chest") && context.getRandom().nextDouble() < CHANCE) {
            generatedLoot.add(new ItemStack(ModItems.HORSESHOE.get()));
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
