package com.sinscold.newfishing.entity;

import java.util.EnumSet;

import com.sinscold.newfishing.item.HarpoonItem;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Drowned;

/**
 * Утопленник с гарпуном: издали целится, стреляет и подтягивает зацепленную цель; вблизи задача уступает место
 * ванильной рукопашной атаке (снаряд при этом остаётся в цели, и если та отбежит, утопленник тянет её снова).
 */
public class DrownedHarpoonGoal extends Goal {
    private static final double NEAR = 3.0;
    private static final int AIM_TICKS = 20;
    private static final int COOLDOWN = 40;

    private final Drowned drowned;
    private int aim;
    private int readyAt;

    public DrownedHarpoonGoal(Drowned drowned) {
        this.drowned = drowned;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.drowned.getTarget();
        if (!this.drowned.getMainHandItem().is(ModItems.HARPOON.get()) || target == null || !target.isAlive()) return false;
        double distance = this.drowned.distanceTo(target);
        if (distance <= NEAR) return false;
        HarpoonProjectile harpoon = HarpoonLink.firedBy(this.drowned);
        if (harpoon != null) return harpoon.getHooked() == target;
        // okTarget (днём только цель в воде) важен для выстрела; зацепленную цель тянем и днём на берегу
        return this.drowned.okTarget(target) && this.drowned.tickCount >= this.readyAt && distance < HarpoonProjectile.RANGE - 1.0 && this.drowned.getSensing().hasLineOfSight(target);
    }

    @Override
    public boolean canContinueToUse() {
        HarpoonProjectile harpoon = HarpoonLink.firedBy(this.drowned);
        // пока снаряд летит к цели, стоим и ждём
        if (harpoon != null && !harpoon.isHooked() && !harpoon.isReturning()) return this.drowned.getMainHandItem().is(ModItems.HARPOON.get());
        return this.canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.aim = 0;
        this.drowned.getNavigation().stop();
        this.drowned.setAggressive(true);
        this.drowned.startUsingItem(InteractionHand.MAIN_HAND);
    }

    @Override
    public void stop() {
        this.drowned.stopUsingItem();
        this.drowned.setAggressive(false);
    }

    @Override
    public void tick() {
        LivingEntity target = this.drowned.getTarget();
        if (target == null) return;
        this.drowned.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (HarpoonLink.firedBy(this.drowned) == null && ++this.aim >= AIM_TICKS) {
            this.aim = 0;
            this.readyAt = this.drowned.tickCount + COOLDOWN;
            HarpoonItem.shootAt(this.drowned, target);
        }
    }
}
