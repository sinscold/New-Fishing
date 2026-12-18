package com.sinscold.newfishing.client;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.CapturedMobs;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Спрайты пойманных мобов для инвентаря: 128×128, нарисованы один раз на набор данных и хранятся как текстура.
 * Моб рисуется с заданного ракурса (наклон и поворот по Y), камера центрирована на голове (на высоте глаз),
 * масштаб подобран так, чтобы вся модель оказалась внутри кадра. Рисование идёт в отдельный буфер кадра в начале
 * отрисовки интерфейса (а не посреди отрисовки предметов), поэтому в первый кадр спрайта ещё нет.
 */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class CapturedMobSprites {
    public static final int SIZE = 128;
    /** Ракурс (градусы): наклон сверху и поворот по Y (прежние 225 + 90). */
    private static final float PITCH = 30.0F;
    private static final float YAW = 315.0F;

    private static final Map<String, ResourceLocation> READY = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() > 96) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };
    private static final Map<String, CompoundTag> PENDING = new LinkedHashMap<>();
    private static final Set<String> FAILED = new HashSet<>();
    private static int counter;

    /** Готовый спрайт или null (тогда он поставлен в очередь и появится со следующего кадра). */
    public static ResourceLocation get(CompoundTag data) {
        String key = data.toString();
        ResourceLocation ready = READY.get(key);
        if (ready != null) return ready;
        if (!FAILED.contains(key) && PENDING.size() < 32) PENDING.putIfAbsent(key, data.copy());
        return null;
    }

    public static boolean failed(CompoundTag data) {
        return FAILED.contains(data.toString());
    }

    @SubscribeEvent
    static void onScreen(ScreenEvent.Render.Pre event) {
        process();
    }

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Pre event) {
        process();
    }

    private static void process() {
        if (PENDING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PENDING.clear();
            return;
        }
        int budget = 2; // не больше пары спрайтов за кадр
        var it = PENDING.entrySet().iterator();
        while (it.hasNext() && budget-- > 0) {
            var entry = it.next();
            it.remove();
            try {
                ResourceLocation sprite = draw(mc, entry.getValue());
                if (sprite != null) {
                    READY.put(entry.getKey(), sprite);
                    continue;
                }
            } catch (RuntimeException | LinkageError e) {
                NewFishing.LOGGER.warn("Не удалось нарисовать спрайт пойманного моба: {}", e.toString());
            }
            FAILED.add(entry.getKey());
        }
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        READY.values().forEach(mc.getTextureManager()::release);
        READY.clear();
        PENDING.clear();
        FAILED.clear();
    }

    /** Детёныши, у которых приближение обычное (у остальных детёнышей крупнее). */
    private static final java.util.Set<net.minecraft.world.entity.EntityType<?>> BABY_NORMAL = java.util.Set.of(
            net.minecraft.world.entity.EntityType.PIG, net.minecraft.world.entity.EntityType.HOGLIN, net.minecraft.world.entity.EntityType.SNIFFER,
            net.minecraft.world.entity.EntityType.WOLF, net.minecraft.world.entity.EntityType.CHICKEN, net.minecraft.world.entity.EntityType.RABBIT,
            net.minecraft.world.entity.EntityType.FOX, net.minecraft.world.entity.EntityType.POLAR_BEAR, net.minecraft.world.entity.EntityType.CAT,
            net.minecraft.world.entity.EntityType.OCELOT, net.minecraft.world.entity.EntityType.AXOLOTL);

    /**
     * Дополнительное приближение спрайта: курица, попугай, вредина и детёныши (кроме {@link #BABY_NORMAL}) ×1,5 («на 0,5 больше»),
     * детёныш черепахи ×2.
     */
    private static float zoom(Entity entity) {
        net.minecraft.world.entity.EntityType<?> type = entity.getType();
        boolean baby = entity instanceof net.minecraft.world.entity.LivingEntity living && living.isBaby();
        if (baby && type == net.minecraft.world.entity.EntityType.TURTLE) return 2.0F;
        if (type == net.minecraft.world.entity.EntityType.CHICKEN && !baby) return 1.5F;
        if (type == net.minecraft.world.entity.EntityType.PARROT || type == net.minecraft.world.entity.EntityType.VEX) return 1.5F;
        float z = baby && !BABY_NORMAL.contains(type) ? 1.5F : 1.0F;
        if (baby && (type == net.minecraft.world.entity.EntityType.PANDA || type == net.minecraft.world.entity.EntityType.ZOGLIN
                || type == net.minecraft.world.entity.EntityType.ARMADILLO)) z *= 0.5F;
        if (baby && ZOMBIES.contains(type)) z *= 1.5F;
        return z;
    }

    /** Маленькие зомби: крупнее и кадр по голове (она занимает верх модели). */
    private static final java.util.Set<net.minecraft.world.entity.EntityType<?>> ZOMBIES = java.util.Set.of(
            net.minecraft.world.entity.EntityType.ZOMBIE, net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER,
            net.minecraft.world.entity.EntityType.HUSK, net.minecraft.world.entity.EntityType.DROWNED,
            net.minecraft.world.entity.EntityType.ZOMBIFIED_PIGLIN);

    /** Детёныши четвероногих, у которых голова впереди тела: кадр по голове. */
    private static final java.util.Set<net.minecraft.world.entity.EntityType<?>> HEAD_FORWARD = java.util.Set.of(
            net.minecraft.world.entity.EntityType.PIG, net.minecraft.world.entity.EntityType.WOLF,
            net.minecraft.world.entity.EntityType.HOGLIN, net.minecraft.world.entity.EntityType.ZOGLIN,
            net.minecraft.world.entity.EntityType.COW, net.minecraft.world.entity.EntityType.MOOSHROOM,
            net.minecraft.world.entity.EntityType.SHEEP, net.minecraft.world.entity.EntityType.PANDA,
            net.minecraft.world.entity.EntityType.GOAT);

    /** Детёныши из HEAD_FORWARD: фокус кадра на голове (она впереди тела). */
    private static boolean headFocus(Entity entity) {
        return entity instanceof net.minecraft.world.entity.LivingEntity living && living.isBaby() && HEAD_FORWARD.contains(entity.getType());
    }

    private static ResourceLocation draw(Minecraft mc, CompoundTag data) {
        Entity entity = CapturedMobItemRenderer.entityFor(data);
        if (entity == null) return null;
        float eye = Math.max(entity.getEyeHeight(), 0.1F);
        if (entity instanceof net.minecraft.world.entity.LivingEntity living && living.isBaby() && ZOMBIES.contains(entity.getType())) {
            eye = Math.max(entity.getBbHeight(), 0.1F) * 0.72F; // середина большой детской головы
        }
        float height = Math.max(entity.getBbHeight(), 0.1F);
        float width = Math.max(entity.getBbWidth(), 0.1F);
        // половина видимой области: от головы до самой далёкой точки (с запасом на ушки, хвост, наклон)
        float radius = Math.max(Math.max(eye, height - eye), width * 0.8F) * 1.3F;
        float scale = SIZE / 2.0F / radius * zoom(entity);
        float forward = headFocus(entity) ? width * 0.6F : 0.0F; // у некоторых детёнышей кадр по голове, а не по середине

        RenderTarget target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
        Matrix4f oldProjection = RenderSystem.getProjectionMatrix();
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        var dispatcher = mc.getEntityRenderDispatcher();
        boolean shadow = mc.options.entityShadows().get();
        boolean hitBoxes = dispatcher.shouldRenderHitBoxes();
        NativeImage image = null;
        try {
            target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, SIZE, SIZE, 0.0F, -3000.0F, 3000.0F), VertexSorting.ORTHOGRAPHIC_Z);
            modelView.pushMatrix();
            modelView.identity();
            RenderSystem.applyModelViewMatrix();
            Lighting.setupForEntityInInventory();

            PoseStack pose = new PoseStack();
            // та же система координат, что у предмета в интерфейсе: x вправо, y вверх, z на зрителя
            pose.translate(SIZE / 2.0F, SIZE / 2.0F, 0.0F);
            pose.scale(scale, -scale, scale);
            pose.mulPose(new Quaternionf().rotationXYZ((float) Math.toRadians(PITCH), (float) Math.toRadians(YAW), 0.0F));
            pose.translate(0.0F, -eye, -forward); // центр кадра — голова
            dispatcher.setRenderShadow(false);
            dispatcher.setRenderHitBoxes(false);
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            if (entity instanceof com.sinscold.newfishing.entity.Beetle beetle) { // модель жука смотрит по своему курсу: ставим его туда же, куда смотрят ванильные мобы (+Z)
                beetle.fwd = new net.minecraft.world.phys.Vec3(0.0, 0.0, 1.0);
                beetle.fwdO = beetle.fwd;
            }
            dispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, pose, buffers, 15728880);
            buffers.endBatch();

            image = new NativeImage(SIZE, SIZE, false);
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
        } finally {
            dispatcher.setRenderShadow(shadow);
            dispatcher.setRenderHitBoxes(hitBoxes);
            Lighting.setupFor3DItems();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            target.unbindWrite();
            target.destroyBuffers();
            mc.getMainRenderTarget().bindWrite(true);
        }
        DynamicTexture texture = new DynamicTexture(image);
        texture.setFilter(true, false);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "dynamic/captured_mob_" + counter++);
        mc.getTextureManager().register(id, texture);
        return id;
    }

    private CapturedMobSprites() {}
}
