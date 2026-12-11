package com.sinscold.newfishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.AutoFishingHook;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Поплавок железной удочки с приводом: та же 3D-модель, что у обычных, и пиксельная леска от лицевой грани раздатчика. */
public class AutoHookRenderer extends EntityRenderer<AutoFishingHook> {
    private static final ResourceLocation NOT_ACTIVE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/mechanical_hook/mechanical_hook_not_active.png");
    private static final ResourceLocation ACTIVE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/mechanical_hook/mechanical_hook_active.png");

    public AutoHookRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(AutoFishingHook entity) {
        return entity.isBiting() ? ACTIVE : NOT_ACTIVE;
    }

    @Override
    public void render(AutoFishingHook entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.translate(0.0F, -0.03F, 0.0F);
        BobberGeometry.SIGNAL.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(this.getTextureLocation(entity))), packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();

        Vec3 hookPos = entity.getPosition(partialTicks);
        Vec3 start = entity.lineStart();
        Vec3 hook = hookPos.add(0.0, 0.25, 0.0);
        Vec3 cameraRel = this.entityRenderDispatcher.camera.getPosition().subtract(hookPos);
        BobberRenderer.renderPixelLine(poseStack, buffer, (float) (start.x - hook.x), (float) (start.y - hook.y), (float) (start.z - hook.z),
                cameraRel, packedLight, BobberRenderer.palette(entity.lineColorKind()), false);
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }
}
