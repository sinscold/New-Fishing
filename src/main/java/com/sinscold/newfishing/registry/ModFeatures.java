package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.world.EatenLogFeature;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Генерация наживки: выеденные брёвна (настройка в data/newfishing/worldgen и neoforge/biome_modifier). */
public final class ModFeatures {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, NewFishing.MODID);

    public static final DeferredHolder<Feature<?>, EatenLogFeature> EATEN_LOG = FEATURES.register("eaten_log", EatenLogFeature::new);

    public static final DeferredHolder<Feature<?>, com.sinscold.newfishing.world.BuriedBeetlesFeature> BURIED_BEETLES =
            FEATURES.register("buried_beetles", com.sinscold.newfishing.world.BuriedBeetlesFeature::new);

    private ModFeatures() {}
}
