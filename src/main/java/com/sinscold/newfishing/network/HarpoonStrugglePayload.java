package com.sinscold.newfishing.network;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.HarpoonLink;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Клиент → сервер: зацепленный гарпуном игрок жмёт (или перестал жать) движение прочь от стрелка. Шлётся только при изменении. */
public record HarpoonStrugglePayload(boolean fleeing) implements CustomPacketPayload {
    public static final Type<HarpoonStrugglePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "harpoon_struggle"));
    public static final StreamCodec<ByteBuf, HarpoonStrugglePayload> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(HarpoonStrugglePayload::new, HarpoonStrugglePayload::fleeing);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    static void handle(HarpoonStrugglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!HarpoonLink.stuckIn(context.player()).isEmpty()) HarpoonLink.of(context.player()).fleeing = payload.fleeing();
        });
    }
}
