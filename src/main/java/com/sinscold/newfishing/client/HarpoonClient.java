package com.sinscold.newfishing.client;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.HarpoonLink;
import com.sinscold.newfishing.entity.HarpoonProjectile;
import com.sinscold.newfishing.network.HarpoonStrugglePayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Свой игрок зацеплен гарпуном: сообщаем серверу, вырывается ли он (жмёт движение прочь от стрелка). */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class HarpoonClient {
    private static int harpoonId;
    private static boolean sent;

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        HarpoonProjectile harpoon = HarpoonLink.stuckIn(player).stream().findFirst().orElse(null);
        if (harpoon == null) {
            harpoonId = 0;
            return;
        }
        if (harpoon.getId() != harpoonId) { // новый снаряд: сервер начинает с «не вырывается»
            harpoonId = harpoon.getId();
            sent = false;
        }
        Entity owner = harpoon.getOwner();
        boolean fleeing = owner != null && runsAway(player, owner);
        if (fleeing != sent) {
            sent = fleeing;
            PacketDistributor.sendToServer(new HarpoonStrugglePayload(fleeing));
        }
    }

    private static boolean runsAway(LocalPlayer player, Entity owner) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        float left = player.input.leftImpulse;
        float forward = player.input.forwardImpulse;
        Vec3 move = new Vec3(left * Mth.cos(yaw) - forward * Mth.sin(yaw), 0.0, forward * Mth.cos(yaw) + left * Mth.sin(yaw));
        Vec3 away = player.position().subtract(owner.position()).multiply(1.0, 0.0, 1.0);
        return move.lengthSqr() > 1.0E-4 && move.normalize().dot(away.normalize()) > 0.3;
    }

    private HarpoonClient() {}
}
