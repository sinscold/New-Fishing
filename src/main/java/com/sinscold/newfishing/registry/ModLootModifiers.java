package com.sinscold.newfishing.registry;

import com.mojang.serialization.MapCodec;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.loot.FishingModifier;

import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModLootModifiers {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, NewFishing.MODID);

    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<FishingModifier>> FISHING =
            LOOT_MODIFIERS.register("fishing_modifier", () -> FishingModifier.CODEC);

    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<com.sinscold.newfishing.loot.HorseshoeModifier>> HORSESHOE =
            LOOT_MODIFIERS.register("horseshoe", () -> com.sinscold.newfishing.loot.HorseshoeModifier.CODEC);
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<com.sinscold.newfishing.loot.LuckyChestModifier>> LUCKY_CHEST =
            LOOT_MODIFIERS.register("lucky_chest", () -> com.sinscold.newfishing.loot.LuckyChestModifier.CODEC);

    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<com.sinscold.newfishing.loot.LuckyDropsModifier>> LUCKY_DROPS =
            LOOT_MODIFIERS.register("lucky_drops", () -> com.sinscold.newfishing.loot.LuckyDropsModifier.CODEC);

    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<com.sinscold.newfishing.loot.KillerBeetleModifier>> KILLER_BEETLES =
            LOOT_MODIFIERS.register("killer_beetles", () -> com.sinscold.newfishing.loot.KillerBeetleModifier.CODEC);

    private ModLootModifiers() {}
}
