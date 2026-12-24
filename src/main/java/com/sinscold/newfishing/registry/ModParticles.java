package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, NewFishing.MODID);

    /** Расходящийся круг на воде: чем их больше, тем больше в чанке рыбы. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> WATER_RING =
            PARTICLES.register("water_ring", () -> new SimpleParticleType(false));
    /** Крошка прикормки, розовая или красная, плавает на воде. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FISH_FEED =
            PARTICLES.register("fish_feed", () -> new SimpleParticleType(false));

    private ModParticles() {}
}
