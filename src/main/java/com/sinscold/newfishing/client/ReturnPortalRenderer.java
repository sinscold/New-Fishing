package com.sinscold.newfishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.ReturnPortal;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Портал возвращения: анимированный спрайт Синса (textures/entity/return_portal.png, кадры 16×16 друг под другом),
 * плоскость поворачивается к камере вокруг вертикали, светится в темноте. Кадр выбирается по возрасту сущности.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = NewFishing.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public class ReturnPortalRenderer extends EntityRenderer<ReturnPortal> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/return_portal.png");
    /** Число кадров в полосе (высота / ширина картинки) и тиков на кадр. */
    private static final int FRAMES = 32;
    private static final int TICKS_PER_FRAME = 2;
    /** Размер портала в блоках (подбирается на глаз). */
    private static final float SIZE = 2.0F;

    public ReturnPortalRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /**
     * Сам портал рисуется не здесь, а после всех существ и блок-сущностей, но до полупрозрачных блоков (RenderLevelStageEvent
     * в {@link #onRenderLevel}): существа позади видны сквозь прозрачные пиксели, а цветное стекло, вода и лёд, которые
     * рисуются позже, ложатся поверх портала с прозрачностью. Раньше он рисовался после полупрозрачных блоков, и цветное
     * стекло перед ним (пишет глубину) его полностью закрывало. Портал глубину не пишет (entityTranslucentEmissive).
     */
    @Override
    public void render(ReturnPortal entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onRenderLevel(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return;
        net.minecraft.world.phys.Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucentEmissive(TEXTURE);
        boolean any = false;
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ReturnPortal portal)) continue;
            net.minecraft.world.phys.Vec3 p = portal.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false));
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.translate(p.x - cam.x, p.y - cam.y + SIZE / 2.0F, p.z - cam.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - event.getCamera().getYRot()));
            poseStack.scale(SIZE, SIZE, SIZE);
            PoseStack.Pose pose = poseStack.last();
            VertexConsumer consumer = buffer.getBuffer(type);
            int frame = (portal.tickCount / TICKS_PER_FRAME) % FRAMES;
            float v0 = frame / (float) FRAMES;
            float v1 = (frame + 1) / (float) FRAMES;
            vertex(consumer, pose, -0.5F, -0.5F, 0.0F, v1);
            vertex(consumer, pose, 0.5F, -0.5F, 1.0F, v1);
            vertex(consumer, pose, 0.5F, 0.5F, 1.0F, v0);
            vertex(consumer, pose, -0.5F, 0.5F, 0.0F, v0);
            poseStack.popPose();
            any = true;
        }
        if (any) buffer.endBatch(type);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v) {
        consumer.addVertex(pose, x, y, 0.0F)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(ReturnPortal entity) {
        return TEXTURE;
    }
}
