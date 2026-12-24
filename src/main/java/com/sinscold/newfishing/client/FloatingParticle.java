package com.sinscold.newfishing.client;

import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.BlockPos;

/** Частица, лежащая на поверхности воды плашмя: круги на воде и крошки прикормки. */
public class FloatingParticle extends TextureSheetParticle {
    private static final Quaternionf FLAT = new Quaternionf().rotationX((float) (-Math.PI / 2.0));

    /** У кругов кадры сменяются (круг расходится), у крошки спрайт один. */
    private final SpriteSet frames;

    private FloatingParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, boolean ring) {
        super(level, x, y, z);
        this.hasPhysics = false;
        this.gravity = 0.0F;
        this.frames = ring ? sprites : null;
        if (ring) {
            this.lifetime = 30 + this.random.nextInt(15);
            this.quadSize = 0.5F;
            this.alpha = 0.7F;
            this.setSpriteFromAge(sprites);
        } else {
            this.lifetime = 80 + this.random.nextInt(80);
            this.quadSize = 0.06F + this.random.nextFloat() * 0.03F;
            this.xd = (this.random.nextDouble() - 0.5) * 0.01;
            this.zd = (this.random.nextDouble() - 0.5) * 0.01;
            if (this.random.nextBoolean()) this.setColor(0.95F, 0.5F, 0.65F); // розовая
            else this.setColor(0.8F, 0.13F, 0.15F); // красная
            this.pickSprite(sprites);
        }
    }

    static FloatingParticle ring(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        return new FloatingParticle(level, x, y, z, sprites, true);
    }

    static FloatingParticle feed(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        return new FloatingParticle(level, x, y, z, sprites, false);
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }
        if (this.frames != null) {
            this.setSpriteFromAge(this.frames);
            this.alpha = 0.7F * (1.0F - (float) this.age / this.lifetime);
        } else if (this.level.getFluidState(BlockPos.containing(this.x + this.xd, this.y - 0.1, this.z + this.zd)).is(FluidTags.WATER)) {
            this.setPos(this.x + this.xd, this.y, this.z + this.zd);
        } else if (!this.level.getFluidState(BlockPos.containing(this.x, this.y - 0.1, this.z)).is(FluidTags.WATER)) {
            this.remove(); // упала мимо воды или вода ушла
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        this.renderRotatedQuad(buffer, camera, FLAT, partialTicks);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
