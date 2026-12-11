package com.sinscold.newfishing.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;

/**
 * Рамка с пойманным мобом (не забальзамированным) дёргается рывками (client/FrameShake): он пытается вырваться (CapturedMobEvents выпустит его через 10 секунд).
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
            var shake = com.sinscold.newfishing.client.FrameShake.offset(frame, partialTick);
            poseStack.translate(shake.x, shake.y, shake.z);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"))
    private void newfishing$shakeEnd(ItemFrame frame, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        poseStack.popPose();
    }
}
