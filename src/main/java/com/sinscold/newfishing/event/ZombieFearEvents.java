package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.ZombieFearGoal;

import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

/** Зомби, кроме кадавра, убегают от жуков-убийц и всего, что на них похоже (ZombieFearGoal), и не нападают на них. */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class ZombieFearEvents {
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Zombie zombie && !(zombie instanceof Husk)) {
            zombie.goalSelector.addGoal(0, new ZombieFearGoal(zombie)); // важнее нападения
        }
    }

    @SubscribeEvent
    static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Zombie && !(event.getEntity() instanceof Husk)
                && event.getNewAboutToBeSetTarget() != null && ZombieFearGoal.isScary(event.getNewAboutToBeSetTarget())) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    private ZombieFearEvents() {}
}
