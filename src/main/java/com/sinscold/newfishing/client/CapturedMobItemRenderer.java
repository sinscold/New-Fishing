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
        if (data != null && context == ItemDisplayContext.GUI && !CapturedMobSprites.failed(data)) {
            // инвентарь: готовый спрайт 128×128 (в первый кадр его ещё нет, рисуется после генерации)
            ResourceLocation sprite = CapturedMobSprites.get(data);
            if (sprite != null) {
                VertexConsumer sc = buffer.getBuffer(RenderType.entityCutoutNoCull(sprite));
                quad(sc, poseStack.last(), packedLight, 0.5F, 1.0F);
            }
            return;
        }
        if (data != null && renderEntity(data, context, poseStack, buffer, packedLight)) return;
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

    /** Существо для рисования (создаётся один раз на набор данных), либо null. */
    static net.minecraft.world.entity.Entity entityFor(CompoundTag data) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return null;
        net.minecraft.world.entity.Entity entity = CACHE.get(data.toString());
        if (entity == null || entity.level() != mc.level) {
            try {
                entity = CapturedMobs.create(data, mc.level).orElse(null);
            } catch (RuntimeException e) {
                entity = null;
            }
            if (entity == null) return null;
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
        return entity;
    }

    private static boolean renderEntity(CompoundTag data, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int light) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return false;
        net.minecraft.world.entity.Entity entity = entityFor(data);
        if (entity == null) return false;
        float width = Math.max(entity.getBbWidth(), 0.1F);
        float height = Math.max(entity.getBbHeight(), 0.1F);
        boolean frame = context == ItemDisplayContext.FIXED;
        boolean hand = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        float scale;
        if (frame) {
            scale = 2.0F; // рамка рисует предмет вдвое меньше: так моб в натуральную величину
        } else if (hand) {
            scale = 1.0F; // display руки в captured_mob.json имеет масштаб 1
        } else {
            // инвентарь (изометрия): помещаем в слот с запасом на поворот
            float diagonal = width * 1.414F;
            scale = 0.68F / Math.max(diagonal, height * 0.866F + diagonal * 0.5F); // запас: модель шире и выше хитбокса (лапы, уши, хвост)
        }
        // длинные звери лежат на боку в рамке: видим профиль, длина вдоль плоскости рамки
        boolean lying = frame && !(entity instanceof net.minecraft.world.entity.animal.Chicken || entity instanceof net.minecraft.world.entity.animal.Parrot
                || entity instanceof net.minecraft.world.entity.ambient.Bat || entity instanceof net.minecraft.world.entity.monster.Zombie
                || entity instanceof net.minecraft.world.entity.monster.Creeper || entity instanceof net.minecraft.world.entity.animal.Squid);
        var dispatcher = mc.getEntityRenderDispatcher();
        boolean shadow = mc.options.entityShadows().get();
        boolean hitBoxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        poseStack.pushPose();
        try {
            // в рамке моб выходит вперёд, к смотрящему (в пространстве модели вперёд = +Z)
            float z = frame ? 0.5F + width * 0.4F : 0.5F;
            poseStack.translate(0.5F, 0.5F - height * scale / 2.0F, z);
            poseStack.scale(scale, scale, scale);
            if (lying) poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90.0F));
            if (entity instanceof com.sinscold.newfishing.entity.Beetle beetle) { // модель жука смотрит по своему курсу: ставим его туда же, куда смотрят ванильные мобы (+Z)
                beetle.fwd = new net.minecraft.world.phys.Vec3(0.0, 0.0, 1.0);
                beetle.fwdO = beetle.fwd;
            }
            dispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, poseStack, buffer, light);
        } catch (RuntimeException e) {
            CACHE.remove(data.toString());
            return false;
        } finally {
            poseStack.popPose();
            dispatcher.setRenderShadow(shadow);
            dispatcher.setRenderHitBoxes(hitBoxes);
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
