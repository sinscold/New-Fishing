package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.effect.ReturnEffect;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, NewFishing.MODID);

    /** Мгновенный эффект: возвращает на точку возрождения. */
    public static final DeferredHolder<MobEffect, ReturnEffect> RETURN =
            EFFECTS.register("return", () -> new ReturnEffect(MobEffectCategory.BENEFICIAL, 0x6A2CA0));

    /** «Инферно»: удары поджигают цель. */
    public static final DeferredHolder<MobEffect, com.sinscold.newfishing.effect.InfernoEffect> INFERNO =
            EFFECTS.register("inferno", () -> new com.sinscold.newfishing.effect.InfernoEffect(MobEffectCategory.BENEFICIAL, 0xE8601C));

    /** «Балдёж» от бутылки пива. */
    public static final DeferredHolder<MobEffect, com.sinscold.newfishing.effect.TipsyEffect> TIPSY =
            EFFECTS.register("tipsy", () -> new com.sinscold.newfishing.effect.TipsyEffect(MobEffectCategory.NEUTRAL, 0xE0A040));

    /** «Сонар»: показывает, что на крючке. */
    public static final DeferredHolder<MobEffect, com.sinscold.newfishing.effect.SonarEffect> SONAR =
            EFFECTS.register("sonar", () -> new com.sinscold.newfishing.effect.SonarEffect(MobEffectCategory.BENEFICIAL, 0x3FA7D6));

    private ModEffects() {}
}
