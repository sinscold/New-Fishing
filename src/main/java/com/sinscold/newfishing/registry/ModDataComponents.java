package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.RodMods;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, NewFishing.MODID);

    /** Что вставлено в удочку: леска и крючок. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RodMods>> ROD_MODS =
            COMPONENTS.register("rod_mods", () -> DataComponentType.<RodMods>builder()
                    .persistent(RodMods.CODEC)
                    .networkSynchronized(RodMods.STREAM_CODEC)
                    .cacheEncoding()
                    .build());

    /** Сила рыбалки деталей удочки (леска + крючок + наживка); пересчитывается только при вкладывании/извлечении (RodMods.set). */
    /** Мешочек безделушек: сумма бонусов везения (пересчитывается только при вкладывании и извлечении, TrinketPouchItem). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> TRINKET_LUCK =
            COMPONENTS.register("trinket_luck", () -> DataComponentType.<Float>builder()
                    .persistent(com.mojang.serialization.Codec.FLOAT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.FLOAT)
                    .build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> FISHING_POWER =
            COMPONENTS.register("fishing_power", () -> DataComponentType.<Float>builder()
                    .persistent(com.mojang.serialization.Codec.FLOAT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.FLOAT)
                    .build());

    /** Содержимое сумки для наживки: 3 слота. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.world.item.component.ItemContainerContents>> BAIT_BAG_CONTENTS =
            COMPONENTS.register("bait_bag_contents", () -> DataComponentType.<net.minecraft.world.item.component.ItemContainerContents>builder()
                    .persistent(net.minecraft.world.item.component.ItemContainerContents.CODEC)
                    .networkSynchronized(net.minecraft.world.item.component.ItemContainerContents.STREAM_CODEC)
                    .cacheEncoding()
                    .build());

    /** Сколько сигарет осталось в пачке (0–20). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CIGARETTES =
            COMPONENTS.register("cigarettes", () -> DataComponentType.<Integer>builder()
                    .persistent(com.mojang.serialization.Codec.intRange(0, 20))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT)
                    .build());

    /** Пойманный сачком моб: сохранённые данные существа (id и, если они есть, имя, экипировка, состояние); см. item/CapturedMobs. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.nbt.CompoundTag>> CAPTURED_MOB =
            COMPONENTS.register("captured_mob", () -> DataComponentType.<net.minecraft.nbt.CompoundTag>builder()
                    .persistent(net.minecraft.nbt.CompoundTag.CODEC)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG)
                    .build());

    /** Пойманный моб забальзамирован воском: из рамки не вырывается. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> EMBALMED =
            COMPONENTS.register("embalmed", () -> DataComponentType.<Boolean>builder()
                    .persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL)
                    .build());

    private ModDataComponents() {}
}
