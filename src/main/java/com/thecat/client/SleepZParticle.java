package com.thecat.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** Letter-Z sleep particle: drifts slowly up and a little sideways, grows to ~2x, fades out, no gravity. */
public class SleepZParticle extends SingleQuadParticle {
	public static final int LIFETIME = 40;
	private final float baseSize;

	SleepZParticle(ClientLevel level, double x, double y, double z, double scale, TextureAtlasSprite sprite) {
		super(level, x, y, z, 0, 0, 0, sprite);
		this.gravity = 0;
		this.hasPhysics = false;
		this.friction = 1.0F;
		this.lifetime = LIFETIME;
		this.xd = (random.nextDouble() - 0.5) * 0.01;
		this.zd = (random.nextDouble() - 0.5) * 0.01;
		this.yd = 0.02;
		this.baseSize = 0.12F * (float) (scale > 0 ? scale : 1.0);
		this.quadSize = baseSize;
		this.setColor(0.85F, 0.93F, 1.0F);
	}

	@Override
	public SingleQuadParticle.Layer getLayer() {
		return SingleQuadParticle.Layer.TRANSLUCENT;
	}

	@Override
	public float getQuadSize(float partialTick) {
		float t = Math.min(1F, (age + partialTick) / lifetime);
		return baseSize * (1F + t);
	}

	@Override
	public void tick() {
		super.tick();
		float t = (float) age / lifetime;
		setAlpha(t < 0.7F ? 1F : Math.max(0F, 1F - (t - 0.7F) / 0.3F));
	}

	public static class Provider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;

		public Provider(SpriteSet sprites) {
			this.sprites = sprites;
		}

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
				double xAux, double yAux, double zAux, RandomSource random) {
			return new SleepZParticle(level, x, y, z, xAux, sprites.get(random));
		}
	}
}
