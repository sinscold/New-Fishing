package com.sinscold.newfishing.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;

/**
 * Рамка с пойманным мобом (не забальзамированным) трясётся вместе с предметом: он пытается вырваться (CapturedMobEvents выпустит его через 10 секунд).
 * Клиентский Mixin; если ванильный метод изменится, вставка тихо пропускается (в конфиге defaultRequire 0).
 */
@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameRendererMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void newfishing$shakeStart(ItemFrame frame, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        poseStack.pushPose();
        ItemStack stack = frame.getItem();
        if (stack.is(ModItems.CAPTURED_MOB.get()) && !CapturedMobs.isEmbalmed(stack)) {
            float t = frame.tickCount + partialTick;
            float angle = (float) Math.sin(t * 2.1F) * 5.0F;
            var normal = frame.getDirection().getNormal();
            // поворот вокруг оси, перпендикулярной стене, и дрожь вдоль неё
            poseStack.mulPose(Axis.of(new org.joml.Vector3f(normal.getX(), normal.getY(), normal.getZ())).rotationDegrees(angle));
            poseStack.translate((float) Math.sin(t * 3.3F) * 0.015F, (float) Math.cos(t * 2.7F) * 0.015F, (float) Math.sin(t * 1.9F) * 0.015F);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"))
    private void newfishing$shakeEnd(ItemFrame frame, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        poseStack.popPose();
    }
}
