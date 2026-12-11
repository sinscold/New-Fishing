package com.sinscold.newfishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.item.CapturedMobs;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Рисует пойманного моба плоским значком из передней части его головы (CapturedMobIcons); с двух сторон. */
public class CapturedMobItemRenderer extends BlockEntityWithoutLevelRenderer {
    public CapturedMobItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet modelSet) {
        super(dispatcher, modelSet);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        CompoundTag data = CapturedMobs.data(stack);
        ResourceLocation icon = data == null ? CapturedMobIcons.FALLBACK : CapturedMobIcons.iconFor(data);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(icon));
        PoseStack.Pose pose = poseStack.last();
        // квадрат 1×1 в плоскости XY по центру, лицом к +Z (в инвентаре) и обратная сторона для руки
        quad(consumer, pose, packedLight, 0.5F, 1.0F);
        quad(consumer, pose, packedLight, 0.5F - 0.0625F, -1.0F);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, int light, float z, float normal) {
        float[][] corners = {{0, 0, 0, 1}, {1, 0, 1, 1}, {1, 1, 1, 0}, {0, 1, 0, 0}};
        int[] order = normal > 0 ? new int[] {0, 1, 2, 3} : new int[] {3, 2, 1, 0};
        for (int i : order) {
            float[] c = corners[i];
            consumer.addVertex(pose, c[0], c[1], z).setColor(-1).setUv(normal > 0 ? c[2] : 1.0F - c[2], c[3])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 0.0F, normal);
        }
    }
}
