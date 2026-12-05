package com.sinscold.newfishing.effect;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Эффект «Инферно»: +2 к урону атаки за уровень (I +2, II +4; свой модификатор, поэтому складывается с силой),
 * огнестойкость внутри эффекта и поджог цели при ударе (логика огня в event/InfernoEvents). Сам эффект без тика.
 */
public class InfernoEffect extends MobEffect {
    public InfernoEffect(MobEffectCategory category, int color) {
        super(category, color);
        this.addAttributeModifier(Attributes.ATTACK_DAMAGE, ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "effect.inferno"),
                2.0, AttributeModifier.Operation.ADD_VALUE);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}
