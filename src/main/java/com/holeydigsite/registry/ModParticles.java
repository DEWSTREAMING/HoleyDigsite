package com.holeydigsite.registry;

import com.holeydigsite.HoleyDigsite;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The two particles of the Cinematic graphics setting. Only the client ever spawns them. */
public final class ModParticles {
    private ModParticles() {}

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, HoleyDigsite.MODID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> GOLD_GLINT = PARTICLES.register("gold_glint", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> EMBER = PARTICLES.register("ember", () -> new SimpleParticleType(false));
}
