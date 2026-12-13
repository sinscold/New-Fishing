package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.Beetle;

import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** Прыжок игрока стряхивает жуков, севших на его хитбокс (по событию, без проверок каждый тик). */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class BeetleEvents {
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        for (Beetle beetle : player.level().getEntitiesOfClass(Beetle.class, player.getBoundingBox().inflate(0.6))) {
            beetle.shakeOff(player);
        }
    }

    private BeetleEvents() {}
}
