package com.entitydamage.entitydamage.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

public final class BloodDropParticle extends TextureSheetParticle {
    private BloodDropParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.gravity = 0.82F;
        this.friction = 0.88F;
        this.quadSize *= 0.22F + this.random.nextFloat() * 0.12F;
        this.lifetime = 12 + this.random.nextInt(12);
        this.hasPhysics = true;
        this.rCol = 0.55F + this.random.nextFloat() * 0.1F;
        this.gCol = 0.02F + this.random.nextFloat() * 0.03F;
        this.bCol = 0.02F + this.random.nextFloat() * 0.03F;
        this.alpha = 0.95F;
        this.pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.onGround) {
            this.xd *= 0.38D;
            this.zd *= 0.38D;
            this.yd = 0.0D;
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
            return new BloodDropParticle(level, x, y, z, xd, yd, zd, sprites);
        }
    }
}
