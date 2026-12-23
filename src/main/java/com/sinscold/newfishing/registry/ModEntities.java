package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.BlindEye;
import com.sinscold.newfishing.entity.NetheriteFishingHook;
import com.sinscold.newfishing.entity.ReturnPortal;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, NewFishing.MODID);

    /** Лавовый поплавок: не горит, ловит только в лаве (см. NetheriteFishingHook). */
    public static final DeferredHolder<EntityType<?>, EntityType<NetheriteFishingHook>> NETHERITE_FISHING_HOOK =
            ENTITIES.register("netherite_fishing_hook", () -> EntityType.Builder.<NetheriteFishingHook>of(NetheriteFishingHook::new, MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(1) // позиция каждый тик: в бою поплавок быстро ходит, след и улов должны совпадать с ним
                    .build("netherite_fishing_hook"));

    /** Поплавок железной удочки с приводом (забрасывает раздатчик). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.sinscold.newfishing.entity.AutoFishingHook>> AUTO_FISHING_HOOK =
            ENTITIES.register("auto_fishing_hook", () -> EntityType.Builder.<com.sinscold.newfishing.entity.AutoFishingHook>of(com.sinscold.newfishing.entity.AutoFishingHook::new, MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("auto_fishing_hook"));

    /** Брошенное слепое око. */
    public static final DeferredHolder<EntityType<?>, EntityType<BlindEye>> BLIND_EYE =
            ENTITIES.register("blind_eye", () -> EntityType.Builder.<BlindEye>of(BlindEye::new, MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(1) // движением ведёт сервер, позиция каждый тик
                    .build("blind_eye"));

    /** Портал от зелья возвращения. */
    public static final DeferredHolder<EntityType<?>, EntityType<ReturnPortal>> RETURN_PORTAL =
            ENTITIES.register("return_portal", () -> EntityType.Builder.<ReturnPortal>of(ReturnPortal::new, MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .sized(1.0F, 2.0F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .build("return_portal"));

    /** Жук: медленный, ползает по любым поверхностям, мирный. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.sinscold.newfishing.entity.Beetle>> BEETLE =
            ENTITIES.register("beetle", () -> EntityType.Builder.<com.sinscold.newfishing.entity.Beetle>of(com.sinscold.newfishing.entity.Beetle::new, MobCategory.CREATURE)
                    .sized(0.375F, 0.375F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("beetle"));

    /** Жук-убийца: быстрый, петляет, нападает на всех. Модель та же, текстура другая. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.sinscold.newfishing.entity.Beetle>> KILLER_BEETLE =
            ENTITIES.register("killer_beetle", () -> EntityType.Builder.<com.sinscold.newfishing.entity.Beetle>of(com.sinscold.newfishing.entity.Beetle::new, MobCategory.MONSTER)
                    .sized(0.375F, 0.375F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("killer_beetle"));

    /** Снаряд гарпуна (хитбокс как у стрелы). Не сохраняется: после перезахода гарпун просто заряжен. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.sinscold.newfishing.entity.HarpoonProjectile>> HARPOON =
            ENTITIES.register("harpoon", () -> EntityType.Builder.<com.sinscold.newfishing.entity.HarpoonProjectile>of(com.sinscold.newfishing.entity.HarpoonProjectile::new, MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .sized(0.5F, 0.5F)
                    .eyeHeight(0.13F)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build("harpoon"));

    private ModEntities() {}
}
