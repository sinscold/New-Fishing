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

/**
 * Рисует пойманного моба целой моделью: настоящее существо (создаётся один раз на набор данных и кэшируется) уменьшается до
 * единичного куба. В инвентаре вид «изометрия» задаёт display.gui в captured_mob.json (как у блоков), в рамке и руке — свои display.
 * Если мира нет или существо создать не удалось, рисуется плоский значок из головы (CapturedMobIcons).
 */
public class CapturedMobItemRenderer extends BlockEntityWithoutLevelRenderer {
    public CapturedMobItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet modelSet) {
        super(dispatcher, modelSet);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        CompoundTag data = CapturedMobs.data(stack);
        if (data != null && renderEntity(data, poseStack, buffer, packedLight)) return;
        ResourceLocation icon = data == null ? CapturedMobIcons.FALLBACK : CapturedMobIcons.iconFor(data);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(icon));
        PoseStack.Pose pose = poseStack.last();
        // квадрат 1×1 в плоскости XY по центру, лицом к +Z (в инвентаре) и обратная сторона для руки
        quad(consumer, pose, packedLight, 0.5F, 1.0F);
        quad(consumer, pose, packedLight, 0.5F - 0.0625F, -1.0F);
    }

    /** Существа по данным предмета; сбрасываются, когда меняется мир. */
    private static final java.util.Map<String, net.minecraft.world.entity.Entity> CACHE = new java.util.LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, net.minecraft.world.entity.Entity> eldest) {
            return size() > 64;
        }
    };

    private static boolean renderEntity(CompoundTag data, PoseStack poseStack, MultiBufferSource buffer, int light) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return false;
        net.minecraft.world.entity.Entity entity = CACHE.get(data.toString());
        if (entity == null || entity.level() != mc.level) {
            try {
                entity = CapturedMobs.create(data, mc.level).orElse(null);
            } catch (RuntimeException e) {
                entity = null;
            }
            if (entity == null) return false;
            entity.setCustomNameVisible(false);
            entity.setYRot(0.0F);
            entity.setXRot(0.0F);
            if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                living.yBodyRot = 0.0F;
                living.yHeadRot = 0.0F;
                living.yBodyRotO = 0.0F;
                living.yHeadRotO = 0.0F;
            }
            CACHE.put(data.toString(), entity);
        }
        float width = Math.max(entity.getBbWidth(), 0.1F);
        float height = Math.max(entity.getBbHeight(), 0.1F);
        float scale = 0.72F / Math.max(height, width * 1.15F);
        var dispatcher = mc.getEntityRenderDispatcher();
        boolean shadow = mc.options.entityShadows().get();
        dispatcher.setRenderShadow(false);
        poseStack.pushPose();
        try {
            // центр единичного куба; ноги ниже центра на половину высоты, чтобы моб стоял по центру значка
            poseStack.translate(0.5F, 0.5F - height * scale / 2.0F, 0.5F);
            poseStack.scale(scale, scale, scale);
            dispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, poseStack, buffer, light);
        } catch (RuntimeException e) {
            CACHE.remove(data.toString());
            return false;
        } finally {
            poseStack.popPose();
            dispatcher.setRenderShadow(shadow);
        }
        return true;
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
