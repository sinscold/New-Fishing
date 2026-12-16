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
 * Сервер → клиент (только при включённой отладке {@code debugBeetlePaths}): маршрут жука по поверхностям. Клетки пути
 * ({@code BlockPos.asLong}) и стороны опоры ({@code Direction.get3DDataValue}); последняя запись — цель (сторона −1).
 */
public record BeetlePathPayload(int entityId, List<Long> cells, List<Integer> sides) implements CustomPacketPayload {
    public static final Type<BeetlePathPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "beetle_path"));
    public static final StreamCodec<ByteBuf, BeetlePathPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BeetlePathPayload::entityId,
            ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()), BeetlePathPayload::cells,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), BeetlePathPayload::sides,
            BeetlePathPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    static void handle(BeetlePathPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> BeetlePaths.PATHS.put(payload.entityId(), payload));
    }
}
