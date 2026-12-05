package com.sinscold.newfishing.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * «Сонар»: пока действует, игрок видит, что сейчас подплывает к его поплавку и сидит на крючке (предмет и название над
 * поплавком, сообщение над хотбаром). Сам эффект без тика: улов заранее выбирает поплавок (NetheriteFishingHook.predictCatch),
 * а показывает его рендерер поплавка.
 */
public class SonarEffect extends MobEffect {
    public SonarEffect(MobEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}
