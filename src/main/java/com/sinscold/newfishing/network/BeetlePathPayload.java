package com.sinscold.newfishing.network;

import java.util.List;

import com.sinscold.newfishing.NewFishing;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Сервер → клиент (только при включённой отладке {@code debugBeetlePaths}): точки маршрута жука. Координаты по три числа
 * (x, y, z) в {@code xyz}, вид точки в {@code kinds}: 0 — центр клетки (первая точка — сам жук), 1 — угол блока на стыке граней, 2 — цель.
 */
public record BeetlePathPayload(int entityId, List<Float> xyz, List<Integer> kinds) implements CustomPacketPayload {
    public static final Type<BeetlePathPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "beetle_path"));
    public static final StreamCodec<ByteBuf, BeetlePathPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BeetlePathPayload::entityId,
            ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()), BeetlePathPayload::xyz,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), BeetlePathPayload::kinds,
            BeetlePathPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    static void handle(BeetlePathPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> BeetlePaths.PATHS.put(payload.entityId(), payload));
    }
}
