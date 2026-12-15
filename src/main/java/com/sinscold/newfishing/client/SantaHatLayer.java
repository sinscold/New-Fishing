package com.sinscold.newfishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.event.SantaHats;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * Новогодний колпак на голове кошки, собаки или лошади. Слой работает в системе координат модели (пиксели/16, ось Y вниз,
 * начало на 24 пикселя выше земли), колпак ставится в точку верха головы и поворачивается вместе с головой.
 * Положение и размер под каждое существо — константы {@link #pose}, подбираются на глаз.
 */
public final class SantaHatLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "santa_hat"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/santa_hat.png");

    private final ModelPart hat;

    public SantaHatLayer(RenderLayerParent<T, M> parent, ModelPart hat) {
        super(parent);
        this.hat = hat;
    }

    /** Модель колпака 32×32: поля, тулья, верхушка и помпон (рисуется вокруг точки (0, 0, 0), вверх — минус по Y). */
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("brim", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -1.0F, -3.0F, 6.0F, 1.0F, 6.0F), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 8).addBox(-2.0F, -4.0F, -2.0F, 4.0F, 3.0F, 4.0F), PartPose.ZERO);
        root.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 16).addBox(-1.0F, -6.0F, -0.5F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("pom", CubeListBuilder.create().texOffs(16, 16).addBox(-1.0F, -7.0F, 0.5F, 2.0F, 1.0F, 2.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!SantaHats.has(entity) || entity.isInvisible()) return;
        float[] p = pose(entity.getType());
        if (p == null) return;
        poseStack.pushPose();
        // сначала на шарнир головы и поворот головы, потом из шарнира к макушке
        poseStack.translate(p[0] / 16.0F, p[1] / 16.0F, p[2] / 16.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(0.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(netHeadYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(headPitch + p[3]));
        poseStack.translate(p[4] / 16.0F, p[5] / 16.0F, p[6] / 16.0F);
        poseStack.scale(p[7], p[7], p[7]);
        this.hat.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    /**
     * {шарнир головы x, y, z (пиксели), наклон головы по умолчанию (градусы), смещение колпака от шарнира x, y, z, масштаб}.
     * Значения взяты из ванильных моделей (волк: голова (−1; 13,5; −7), верх на y −3; кошка: (0; 15; −9), верх на y −2;
     * лошадь: (0; 4; −12) с наклоном 30°, верх на y −11) и подбираются на глаз.
     */
    private static float[] pose(EntityType<?> type) {
        if (type == EntityType.WOLF) return new float[]{-1.0F, 13.5F, -7.0F, 0.0F, 1.0F, -3.0F, 0.0F, 1.0F};
        if (type == EntityType.CAT) return new float[]{0.0F, 15.0F, -9.0F, 0.0F, 0.0F, -2.0F, -1.0F, 0.85F};
        if (type == EntityType.HORSE) return new float[]{0.0F, 4.0F, -12.0F, 30.0F, 0.0F, -10.0F, 1.0F, 1.1F};
        return null;
    }
}
