package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.DrownedHarpoonGoal;
import com.sinscold.newfishing.entity.HarpoonLink;
import com.sinscold.newfishing.entity.HarpoonProjectile;

import net.minecraft.world.entity.monster.Drowned;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** Гарпун: прыжки зацепленной цели и поведение утопленников. */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class HarpoonEvents {
    @SubscribeEvent
    static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity().level().isClientSide) return;
        HarpoonLink.stuckIn(event.getEntity()).forEach(HarpoonProjectile::onTargetJump);
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Drowned drowned) {
            drowned.goalSelector.addGoal(1, new DrownedHarpoonGoal(drowned)); // важнее рукопашной (2)
        }
    }

    /** Попадание гарпуна с «Силой» не смертельно: у цели остаётся не меньше 1 здоровья (броня уже учтена, поглощение ещё нет). */
    @SubscribeEvent
    static void onHarpoonDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        if (!(event.getSource().getDirectEntity() instanceof HarpoonProjectile harpoon) || !harpoon.spares()) return;
        float most = Math.max(0.0F, event.getEntity().getHealth() - 1.0F) + event.getEntity().getAbsorptionAmount();
        if (event.getNewDamage() > most) event.setNewDamage(most);
    }

    private HarpoonEvents() {}
}
