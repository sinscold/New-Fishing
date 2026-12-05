package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.registry.ModEffects;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * «Инферно»:
 * <ul>
 * <li>огнестойкость внутри эффекта: огонь и лава носителю не вредят;</li>
 * <li>удар носителя наносит цели урон одного тика огня (1), который проходит сквозь огнестойкость (свой тип урона
 * `newfishing:inferno_burn`, не огненный), и поджигает её на 3 секунды обычным огнём (огнестойкость его гасит).</li>
 * </ul>
 */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class InfernoEvents {
    public static final ResourceKey<DamageType> INFERNO_BURN =
            ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "inferno_burn"));
    private static final float BURN_DAMAGE = 1.0F;

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().is(DamageTypeTags.IS_FIRE) && event.getEntity().hasEffect(ModEffects.INFERNO)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post event) {
        if (event.getSource().is(INFERNO_BURN)) return; // наш же урон огнём
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == event.getEntity()) return;
        if (attacker.level().isClientSide || !attacker.hasEffect(ModEffects.INFERNO)) return;
        LivingEntity victim = event.getEntity();
        if (!victim.isAlive()) return;
        victim.igniteForSeconds(3.0F);
        DamageSource burn = new DamageSource(attacker.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(INFERNO_BURN), attacker);
        // удар только что поставил неуязвимость: снимаем её на один дополнительный удар огнём и возвращаем
        int invulnerable = victim.invulnerableTime;
        victim.invulnerableTime = 0;
        victim.hurt(burn, BURN_DAMAGE);
        victim.invulnerableTime = invulnerable;
    }

    private InfernoEvents() {}
}
