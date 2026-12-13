package com.sinscold.newfishing.client;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.Beetle;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Жук рисуется вершинами из модели Blockbench ({@link BeetleModelData}, одна модель, две текстуры). Брюхо повёрнуто к поверхности
 * (вектор «вверх» модели = от поверхности), нос — по движению; ориентацию сглаживает сама сущность на клиенте.
 * Шаги — анимация animation.walk из модели (период 0,5 с, лапки меняются каждые 1/6 периода), фаза идёт только пока жук движется.
 */
public class BeetleRenderer extends EntityRenderer<Beetle> {
    private static final ResourceLocation BEETLE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/beetle/beetle.png");
    private static final ResourceLocation KILLER = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/beetle/killer_beetle.png");
    private static final float TEX = 32.0F;

    public BeetleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.15F;
    }

    @Override
    public ResourceLocation getTextureLocation(Beetle entity) {
        return entity.isKiller() ? KILLER : BEETLE;
    }

    @Override
    public void render(Beetle entity, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light) {
        Vec3 up = lerp(entity.upO, entity.up, partialTick);
        Vec3 fwd = lerp(entity.fwdO, entity.fwd, partialTick);
        up = up.lengthSqr() > 1.0E-6 ? up.normalize() : new Vec3(0, 1, 0);
        fwd = fwd.subtract(up.scale(fwd.dot(up)));
        fwd = fwd.lengthSqr() > 1.0E-6 ? fwd.normalize() : new Vec3(0, 0, -1);
        if (entity.deathTime > 0) { // смерть, как у паука: переворачивается кверху брюхом
            float f = Math.min((float) Math.sqrt((entity.deathTime + partialTick - 1.0F) / 20.0F * 1.6F), 1.0F);
            double angle = f * Math.PI;
            up = up.scale(Math.cos(angle)).add(fwd.cross(up).scale(Math.sin(angle)));
        }
        // оси модели Blockbench: +X, +Y (вверх, от брюха), +Z (назад: нос смотрит в −Z)
        Vec3 xAxis = fwd.cross(up);
        Matrix3f basis = new Matrix3f(
                new Vector3f((float) xAxis.x, (float) xAxis.y, (float) xAxis.z),
                new Vector3f((float) up.x, (float) up.y, (float) up.z),
                new Vector3f((float) -fwd.x, (float) -fwd.y, (float) -fwd.z));

        // центр коробки; брюхо (y = 0 модели, низ скрытого куба hitbox) лежит на поверхности на расстоянии HALF от центра;
        // центр hitbox по длине смещён на 0,5 пикселя назад (z от -4 до 5), поэтому начало модели чуть впереди центра
        double lift = Beetle.HALF;
        double ahead = 0.5 / 16.0;

        poseStack.pushPose();
        poseStack.translate(0.0, Beetle.HALF, 0.0);
        poseStack.translate(-up.x * lift + fwd.x * ahead, -up.y * lift + fwd.y * ahead, -up.z * lift + fwd.z * ahead);
        poseStack.mulPose(new Quaternionf().setFromNormalized(basis));
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);

        float phase = Mth.lerp(partialTick, entity.phaseO, entity.phase);
        float f = (phase * 3.0F) % 1.0F;
        float w = 1.0F - Math.abs(1.0F - 2.0F * f); // 0 → 1 → 0: каждое второе ключевое кадра
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(entity)));
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
        renderBone(BeetleModelData.BODY, w, poseStack, consumer, light, overlay);
        poseStack.popPose();
        super.render(entity, yaw, partialTick, poseStack, buffer, light);
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return a.add(b.subtract(a).scale(t));
    }

    /** Анимация шагов (animation.walk): поворот вокруг Y (градусы) и сдвиг по Z (пиксели) кости при значении w. */
    private static float[] animation(String bone, float w) {
        return switch (bone) {
            case "body" -> new float[] {-2.5F + 5.0F * w, 0.0F};
            case "bone2" -> new float[] {45.0F * w, 0.0F};
            case "bone3" -> new float[] {30.0F * (1.0F - w), 0.0F};
            case "bone4" -> new float[] {0.0F, 1.0F - w};
            case "bone6" -> new float[] {-45.0F * (1.0F - w), 0.0F};
            case "bone7" -> new float[] {-30.0F * w, 0.0F};
            case "bone8" -> new float[] {0.0F, w};
            default -> new float[] {0.0F, 0.0F};
        };
    }

    private static void renderBone(BeetleModelData.Bone bone, float w, PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        float[] anim = animation(bone.name(), w);
        poseStack.pushPose();
        poseStack.translate(bone.px(), bone.py(), bone.pz() + anim[1]);
        if (anim[0] != 0.0F) poseStack.mulPose(new Quaternionf().rotationY((float) Math.toRadians(anim[0])));
        poseStack.translate(-bone.px(), -bone.py(), -bone.pz());
        for (BeetleModelData.Cube cube : bone.cubes()) {
            renderCube(cube, poseStack, consumer, light, overlay);
        }
        for (BeetleModelData.Bone child : bone.children()) {
            renderBone(child, w, poseStack, consumer, light, overlay);
        }
        poseStack.popPose();
    }

    private static void renderCube(BeetleModelData.Cube c, PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        poseStack.pushPose();
        if (c.rx() != 0.0F || c.ry() != 0.0F || c.rz() != 0.0F) {
            poseStack.translate(c.ox(), c.oy(), c.oz());
            // порядок Blockbench ZYX: сначала X, затем Y, затем Z
            poseStack.mulPose(new Quaternionf().rotationZYX((float) Math.toRadians(c.rz()), (float) Math.toRadians(c.ry()), (float) Math.toRadians(c.rx())));
            poseStack.translate(-c.ox(), -c.oy(), -c.oz());
        }
        PoseStack.Pose pose = poseStack.last();
        float x1 = c.x1(), y1 = c.y1(), z1 = c.z1(), x2 = c.x2(), y2 = c.y2(), z2 = c.z2();
        float[][] uv = c.uv();
        // север, восток, юг, запад, верх, низ — тот же обход вершин, что у BobberGeometry
        face(consumer, pose, light, overlay, new float[][]{{x2, y2, z1}, {x2, y1, z1}, {x1, y1, z1}, {x1, y2, z1}}, uv[0], 0, 0, -1);
        face(consumer, pose, light, overlay, new float[][]{{x2, y2, z2}, {x2, y1, z2}, {x2, y1, z1}, {x2, y2, z1}}, uv[1], 1, 0, 0);
        face(consumer, pose, light, overlay, new float[][]{{x1, y2, z2}, {x1, y1, z2}, {x2, y1, z2}, {x2, y2, z2}}, uv[2], 0, 0, 1);
        face(consumer, pose, light, overlay, new float[][]{{x1, y2, z1}, {x1, y1, z1}, {x1, y1, z2}, {x1, y2, z2}}, uv[3], -1, 0, 0);
        face(consumer, pose, light, overlay, new float[][]{{x1, y2, z1}, {x1, y2, z2}, {x2, y2, z2}, {x2, y2, z1}}, uv[4], 0, 1, 0);
        face(consumer, pose, light, overlay, new float[][]{{x1, y1, z2}, {x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}}, uv[5], 0, -1, 0);
        poseStack.popPose();
    }

    private static void face(VertexConsumer consumer, PoseStack.Pose pose, int light, int overlay, float[][] pos, float[] uv, float nx, float ny, float nz) {
        float[][] uvs = {{uv[0], uv[1]}, {uv[0], uv[3]}, {uv[2], uv[3]}, {uv[2], uv[1]}};
        for (int i = 0; i < 4; i++) {
            consumer.addVertex(pose, pos[i][0], pos[i][1], pos[i][2])
                    .setColor(-1)
                    .setUv(uvs[i][0] / TEX, uvs[i][1] / TEX)
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }
}
