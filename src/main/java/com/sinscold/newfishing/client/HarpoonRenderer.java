package com.sinscold.newfishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.HarpoonProjectile;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Снаряд гарпуна (две скрещённые плоскости, как у стрелы) и плоская цепь из ванильной текстуры от снаряда до стрелка. */
public class HarpoonRenderer extends EntityRenderer<HarpoonProjectile> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/harpoon.png");
    private static final ResourceLocation CHAIN = ResourceLocation.withDefaultNamespace("textures/block/chain.png");
    private static final float PIXEL = 1.0F / 16.0F;
    /** Снаряд на текстуре 16×16: полоса 14×5 в левом верхнем углу, остриё справа. */
    private static final int LENGTH = 14;
    private static final int WIDTH = 5;
    /** Конец цепи у руки от первого лица: доля экрана вбок и вниз (подбирается на глаз). */
    private static final float FIRST_SIDE = 0.5F;
    private static final float FIRST_DOWN = -0.35F;

    public HarpoonRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(HarpoonProjectile entity) {
        return TEXTURE;
    }

    @Override
    public void render(HarpoonProjectile entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int light) {
        Vec3 origin = entity.getPosition(partialTicks); // точка, куда уже сдвинут poseStack
        Vec3 tip = origin;
        LivingEntity hooked = entity.getHooked();
        if (hooked != null) tip = hooked.getPosition(partialTicks).add(entity.getHookOffset()); // сидит в цели без отставания
        LivingEntity owner = entity.getOwner() instanceof LivingEntity living ? living : null;
        Vec3 hand = owner == null ? null : this.handPos(owner, partialTicks);
        // остриё всегда смотрит от стрелка: и в полёте, и в цели, и на обратном пути
        Vec3 dir = hand == null ? entity.getDeltaMovement() : tip.subtract(hand);
        dir = dir.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();

        poseStack.pushPose();
        poseStack.translate(tip.x - origin.x, tip.y - origin.y, tip.z - origin.z);
        PoseStack.Pose pose = poseStack.last();
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.99 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
        Vec3 up = side.cross(dir);
        Vec3 tail = dir.scale(-LENGTH * PIXEL);
        VertexConsumer body = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float half = WIDTH * PIXEL / 2.0F;
        for (Vec3 axis : new Vec3[] {side.add(up).normalize(), side.subtract(up).normalize()}) {
            ribbon(body, pose, tail, Vec3.ZERO, axis.scale(half), 0.0F, LENGTH * PIXEL, 0.0F, WIDTH * PIXEL, true, light, light);
        }
        if (hand != null) this.renderChain(entity, tip, tip.add(tail), hand, poseStack, buffer);
        poseStack.popPose();
        super.render(entity, yaw, partialTicks, poseStack, buffer, light);
    }

    /** Лента шириной 3 пикселя, повёрнутая к камере; оба рисунка звеньев (анфас и в профиль) ложатся в одну плоскость. */
    private void renderChain(HarpoonProjectile entity, Vec3 origin, Vec3 from, Vec3 to, PoseStack poseStack, MultiBufferSource buffer) {
        Vec3 way = to.subtract(from);
        double length = way.length();
        if (length < 0.05) return;
        Vec3 dir = way.scale(1.0 / length);
        Vec3 camera = this.entityRenderDispatcher.camera.getPosition();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(CHAIN));
        PoseStack.Pose pose = poseStack.last();
        for (double s = 0.0; s < length; s += 1.0) {
            double end = Math.min(length, s + 1.0);
            Vec3 a = from.add(dir.scale(s));
            Vec3 b = from.add(dir.scale(end));
            Vec3 toCamera = camera.subtract(from.add(dir.scale(Mth.clamp(camera.subtract(from).dot(dir), 0.0, length))));
            Vec3 side = dir.cross(toCamera);
            if (side.lengthSqr() < 1.0E-6) side = dir.cross(new Vec3(0.0, 1.0, 0.01)); // смотрим точно вдоль цепи
            side = side.normalize().scale(1.5 * PIXEL);
            Vec3 lift = side.cross(dir).normalize().scale(0.004); // чтобы два слоя не мерцали
            int lightA = LevelRenderer.getLightColor(entity.level(), BlockPos.containing(a));
            int lightB = LevelRenderer.getLightColor(entity.level(), BlockPos.containing(b));
            float v = (float) (end - s);
            ribbon(consumer, pose, a.subtract(origin), b.subtract(origin), side, 0.0F, v, 0.0F, 3 * PIXEL, false, lightA, lightB);
            ribbon(consumer, pose, a.subtract(origin).add(lift), b.subtract(origin).add(lift), side, 0.0F, v, 3 * PIXEL, 6 * PIXEL, false, lightA, lightB);
        }
    }

    /** Прямоугольник вдоль отрезка a–b. along: длина идёт по U текстуры (иначе по V). */
    private static void ribbon(VertexConsumer consumer, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 side,
            float l0, float l1, float w0, float w1, boolean along, int lightA, int lightB) {
        vertex(consumer, pose, a.subtract(side), along ? l0 : w0, along ? w0 : l0, lightA);
        vertex(consumer, pose, a.add(side), along ? l0 : w1, along ? w1 : l0, lightA);
        vertex(consumer, pose, b.add(side), along ? l1 : w1, along ? w1 : l1, lightB);
        vertex(consumer, pose, b.subtract(side), along ? l1 : w0, along ? w0 : l1, lightB);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 pos, float u, float v, int light) {
        consumer.addVertex(pose, (float) pos.x, (float) pos.y, (float) pos.z)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Где держат гарпун: от первого лица точка на экране, иначе у вытянутой руки. */
    private Vec3 handPos(LivingEntity owner, float partialTicks) {
        int side = owner.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        if (!owner.getMainHandItem().is(ModItems.HARPOON.get())) side = -side;
        if (this.entityRenderDispatcher.options.getCameraType().isFirstPerson() && owner == Minecraft.getInstance().player) {
            double fovScale = 960.0 / this.entityRenderDispatcher.options.fov().get();
            return owner.getEyePosition(partialTicks).add(
                    this.entityRenderDispatcher.camera.getNearPlane().getPointOnPlane(side * FIRST_SIDE, FIRST_DOWN).scale(fovScale));
        }
        float bodyYaw = Mth.lerp(partialTicks, owner.yBodyRotO, owner.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(bodyYaw);
        double cos = Mth.cos(bodyYaw);
        double scale = owner.getScale();
        double sideways = side * 0.35 * scale;
        double forward = 0.8 * scale;
        return owner.getEyePosition(partialTicks).add(-cos * sideways - sin * forward,
                (owner.isCrouching() ? -0.1875 : 0.0) - 0.45 * scale, -sin * sideways + cos * forward);
    }
}
