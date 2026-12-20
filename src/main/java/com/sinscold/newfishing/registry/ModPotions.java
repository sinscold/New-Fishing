package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.alchemy.Potion;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = NewFishing.MODID)
public final class ModPotions {
    public static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, NewFishing.MODID);

    /** Зелье возвращения (бутылка): при выпивании возвращает на точку возрождения. */
    public static final DeferredHolder<Potion, Potion> RETURN =
            POTIONS.register("return", () -> new Potion("return", new MobEffectInstance(ModEffects.RETURN, 1)));

    /** Зелье Инферно (огнестойкость, сила и поджог — всё внутри эффекта): 2:00, с красной пылью 4:00, Инферно II со светокаменной пылью 1:00. */
    public static final DeferredHolder<Potion, Potion> INFERNO = POTIONS.register("inferno",
            () -> new Potion("inferno", new MobEffectInstance(ModEffects.INFERNO, 2400)));
    public static final DeferredHolder<Potion, Potion> LONG_INFERNO = POTIONS.register("long_inferno",
            () -> new Potion("inferno", new MobEffectInstance(ModEffects.INFERNO, 4800)));
    public static final DeferredHolder<Potion, Potion> STRONG_INFERNO = POTIONS.register("strong_inferno",
            () -> new Potion("inferno", new MobEffectInstance(ModEffects.INFERNO, 1200, 1)));

    /** Зелье сонара (3:00): пока только в творческом, без варки, взрывного и туманного (PotionBrewingMixin). */
    public static final DeferredHolder<Potion, Potion> SONAR =
            POTIONS.register("sonar", () -> new Potion("sonar", new MobEffectInstance(ModEffects.SONAR, 3600)));

    /** Зелье удачи II (3:00): ванильное зелье удачи + светокаменная пыль. Название как у ванильного («luck»), уровень виден по эффекту. */
    public static final DeferredHolder<Potion, Potion> STRONG_LUCK =
            POTIONS.register("strong_luck", () -> new Potion("luck", new MobEffectInstance(MobEffects.LUCK, 3600, 1)));

    /** Варка: неловкое зелье + потроха пустотной щуки. */
    @SubscribeEvent
    static void onRegisterBrewing(RegisterBrewingRecipesEvent event) {
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.ReturnBrewingRecipe());
        // неловкое зелье + лавакарп = Инферно; Инферно + красная пыль = долгое Инферно
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.PotionMixRecipe(
                net.minecraft.world.item.alchemy.Potions.AWKWARD, st -> st.is(ModItems.LAVACARP.get()), INFERNO));
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.PotionMixRecipe(
                INFERNO, st -> st.is(net.minecraft.world.item.Items.REDSTONE), LONG_INFERNO));
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.PotionMixRecipe(
                INFERNO, st -> st.is(net.minecraft.world.item.Items.GLOWSTONE_DUST), STRONG_INFERNO));
        // неловкое зелье + любой жемчуг (тег newfishing:pearls) = зелье удачи
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.PotionMixRecipe(
                net.minecraft.world.item.alchemy.Potions.AWKWARD, st -> st.is(com.sinscold.newfishing.registry.ModTags.PEARLS), net.minecraft.world.item.alchemy.Potions.LUCK));
        // мутное (awkward, в ваниле en «Awkward», ru «Мутное зелье») + четырёхлистный клевер = зелье удачи
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.PotionMixRecipe(
                net.minecraft.world.item.alchemy.Potions.AWKWARD, st -> st.is(ModItems.FOUR_LEAF_CLOVER.get()), net.minecraft.world.item.alchemy.Potions.LUCK));
        // зелье удачи + светокаменная пыль = зелье удачи II
        event.getBuilder().addRecipe(new com.sinscold.newfishing.item.PotionMixRecipe(
                net.minecraft.world.item.alchemy.Potions.LUCK, st -> st.is(net.minecraft.world.item.Items.GLOWSTONE_DUST), STRONG_LUCK));
    }

    private ModPotions() {}
}
