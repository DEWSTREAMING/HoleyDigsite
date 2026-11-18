package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Gold glint and ember sprites. Both are short lived, fullbright and cheap. */
@EventBusSubscriber(modid = HoleyDigsite.MODID, value = Dist.CLIENT)
public final class CinematicParticles {
    private CinematicParticles() {}

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.GOLD_GLINT.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> new Glint(level, x, y, z, vx, vy, vz, sprites));
        event.registerSpriteSet(ModParticles.EMBER.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> new Ember(level, x, y, z, vx, vy, vz, sprites));
    }

    private static final class Glint extends TextureSheetParticle {
        private final float base;

        Glint(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz);
            pickSprite(sprites);
            lifetime = 8 + random.nextInt(6);
            base = 0.07F + random.nextFloat() * 0.04F;
            quadSize = base;
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = 0;
            hasPhysics = false;
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            quadSize = base * Mth.sin(t * Mth.PI) * 1.4F;
            roll = oRoll;
        }

        @Override
        protected int getLightColor(float partialTick) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    private static final class Ember extends TextureSheetParticle {
        Ember(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz);
            pickSprite(sprites);
            lifetime = 14 + random.nextInt(14);
            quadSize = 0.035F + random.nextFloat() * 0.025F;
            xd = vx + (random.nextDouble() - 0.5) * 0.004;
            yd = vy;
            zd = vz + (random.nextDouble() - 0.5) * 0.004;
            gravity = -0.01F;
            friction = 0.96F;
            hasPhysics = false;
        }

        @Override
        public void tick() {
            super.tick();
            alpha = 1.0F - (age / (float) lifetime) * (age / (float) lifetime);
            xd += (random.nextDouble() - 0.5) * 0.004;
            zd += (random.nextDouble() - 0.5) * 0.004;
        }

        @Override
        protected int getLightColor(float partialTick) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
