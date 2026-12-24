package com.sinscold.newfishing.registry;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.sinscold.newfishing.NewFishing;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Данные, прикрепляемые к существам и сохраняемые вместе с ними. */
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, NewFishing.MODID);

    /** На существе надет новогодний колпак (кошка, собака, лошадь). Клиенту сообщает {@link com.sinscold.newfishing.network.SantaHatPayload}. */
    public static final Supplier<AttachmentType<Boolean>> SANTA_HAT = ATTACHMENTS.register("santa_hat",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());

    /** Связь с гарпунами: выпущенный снаряд и снаряды, сидящие в существе. Не сохраняется. */
    public static final Supplier<AttachmentType<com.sinscold.newfishing.entity.HarpoonLink>> HARPOON = ATTACHMENTS.register("harpoon",
            () -> AttachmentType.builder(() -> new com.sinscold.newfishing.entity.HarpoonLink()).build());

    /** Рыба чанка (данные чанка, не существа). Есть у каждого чанка, который загружался, см. FishWaters.measure. */
    public static final Supplier<AttachmentType<com.sinscold.newfishing.world.FishStock>> FISH_STOCK = ATTACHMENTS.register("fish_stock",
            () -> AttachmentType.builder(() -> new com.sinscold.newfishing.world.FishStock()).serialize(com.sinscold.newfishing.world.FishStock.CODEC).build());

    private ModAttachments() {}
}
