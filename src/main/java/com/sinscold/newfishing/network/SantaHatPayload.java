package com.sinscold.newfishing.network;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.event.SantaHats;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Сервер → клиент: на существе с этим номером надет (или снят) новогодний колпак. */
public record SantaHatPayload(int entityId, boolean worn) implements CustomPacketPayload {
    public static final Type<SantaHatPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "santa_hat"));
    public static final StreamCodec<ByteBuf, SantaHatPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SantaHatPayload::entityId,
            ByteBufCodecs.BOOL, SantaHatPayload::worn,
            SantaHatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    static void handle(SantaHatPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> SantaHats.setClient(payload.entityId(), payload.worn()));
    }
}
