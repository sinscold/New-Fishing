package com.sinscold.newfishing.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.NewFishing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Значки пойманных мобов: фронтальная часть головы из текстуры существа, 16×16.
 * Голова берётся из модели существа: часть «head» рисуется в перехватчик вершин, из её граней берётся самая большая, смотрящая вперёд
 * (нормаль −Z), и её прямоугольник вырезается из текстуры. Значки считаются один раз на вид моба и хранятся; если что-то не вышло
 * (нет мира, нет текстуры, необычная модель), показывается запасной значок.
 */
public final class CapturedMobIcons {
    public static final ResourceLocation FALLBACK = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/item/captured_mob.png");
    private static final Map<CompoundTag, ResourceLocation> CACHE = new HashMap<>();
    private static int counter;

    /** Значок для сохранённых данных моба. */
    public static ResourceLocation iconFor(CompoundTag data) {
        ResourceLocation cached = CACHE.get(data);
        if (cached != null) return cached;
        ResourceLocation icon = FALLBACK;
        try {
            ResourceLocation generated = generate(data);
            if (generated != null) icon = generated;
        } catch (RuntimeException | LinkageError e) {
            NewFishing.LOGGER.warn("Не удалось нарисовать значок пойманного моба {}: {}", data.getString("id"), e.toString());
        }
        CACHE.put(data.copy(), icon);
        return icon;
    }

    public static void clear() {
        CACHE.clear();
    }

    @SuppressWarnings("unchecked")
    private static ResourceLocation generate(CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Optional<Entity> created = net.minecraft.world.entity.EntityType.create(data, mc.level);
        if (created.isEmpty()) return null;
        Entity entity = created.get();
        EntityRenderer<? super Entity> renderer = (EntityRenderer<? super Entity>) mc.getEntityRenderDispatcher().getRenderer(entity);
        if (!(renderer instanceof LivingEntityRenderer<?, ?> living) || !(entity instanceof LivingEntity livingEntity)) return null;
        LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>> typed = (LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>>) living;
        ResourceLocation texture = typed.getTextureLocation(livingEntity);
        ModelPart part = findHead(typed.getModel());
        if (part == null) return null;

        Capture capture = new Capture();
        part.render(new PoseStack(), capture, 0, 0);
        float[] uv = capture.frontFace();
        if (uv == null) return null;

        try (java.io.InputStream in = mc.getResourceManager().getResourceOrThrow(texture).open(); NativeImage source = NativeImage.read(in)) {
            int x0 = Math.round(uv[0] * source.getWidth());
            int y0 = Math.round(uv[1] * source.getHeight());
            int w = Math.max(1, Math.round((uv[2] - uv[0]) * source.getWidth()));
            int h = Math.max(1, Math.round((uv[3] - uv[1]) * source.getHeight()));
            NativeImage icon = new NativeImage(16, 16, true);
            // грань масштабируется в рамку 14×14 с сохранением пропорций и ставится по центру; соседние пиксели не смешиваются
            float scale = 14.0F / Math.max(w, h);
            int dw = Math.max(1, Math.round(w * scale));
            int dh = Math.max(1, Math.round(h * scale));
            int ox = (16 - dw) / 2;
            int oy = (16 - dh) / 2;
            for (int x = 0; x < dw; x++) {
                for (int y = 0; y < dh; y++) {
                    int sx = Math.min(source.getWidth() - 1, x0 + Math.min(w - 1, (int) (x / scale)));
                    int sy = Math.min(source.getHeight() - 1, y0 + Math.min(h - 1, (int) (y / scale)));
                    icon.setPixelRGBA(ox + x, oy + y, source.getPixelRGBA(sx, sy));
                }
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "dynamic/captured_" + counter++);
            mc.getTextureManager().register(id, new DynamicTexture(icon));
            return id;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** Голова модели: HeadedModel, часть «head» у иерархической модели, headParts у списочной; иначе вся модель. */
    private static ModelPart findHead(EntityModel<?> model) {
        if (model instanceof HeadedModel headed) return headed.getHead();
        if (model instanceof HierarchicalModel<?> hierarchical) {
            ModelPart root = hierarchical.root();
            try {
                return root.getChild("head");
            } catch (RuntimeException e) {
                return root;
            }
        }
        if (model instanceof net.minecraft.client.model.AgeableListModel<?> list) {
            try {
                java.lang.reflect.Method method = net.minecraft.client.model.AgeableListModel.class.getDeclaredMethod("headParts");
                method.setAccessible(true);
                Iterable<?> parts = (Iterable<?>) method.invoke(list);
                for (Object part : parts) {
                    if (part instanceof ModelPart modelPart) return modelPart;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** Перехватчик вершин: собирает четырёхугольники с их текстурными координатами и нормалью. */
    private static final class Capture implements VertexConsumer {
        private final float[] pos = new float[12];
        private final float[] uv = new float[8];
        private int vertex;
        private float normalZ;
        private float bestArea;
        private float[] best;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            int i = this.vertex % 4;
            this.pos[i * 3] = x;
            this.pos[i * 3 + 1] = y;
            this.pos[i * 3 + 2] = z;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            int i = this.vertex % 4;
            this.uv[i * 2] = u;
            this.uv[i * 2 + 1] = v;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.normalZ = z;
            if (this.vertex % 4 == 3 && this.normalZ < -0.5F) {
                // четырёхугольник целиком: площадь по размаху вершин в плоскости XY
                float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
                float minU = Float.MAX_VALUE, maxU = -Float.MAX_VALUE, minV = Float.MAX_VALUE, maxV = -Float.MAX_VALUE;
                for (int i = 0; i < 4; i++) {
                    minX = Math.min(minX, this.pos[i * 3]);
                    maxX = Math.max(maxX, this.pos[i * 3]);
                    minY = Math.min(minY, this.pos[i * 3 + 1]);
                    maxY = Math.max(maxY, this.pos[i * 3 + 1]);
                    minU = Math.min(minU, this.uv[i * 2]);
                    maxU = Math.max(maxU, this.uv[i * 2]);
                    minV = Math.min(minV, this.uv[i * 2 + 1]);
                    maxV = Math.max(maxV, this.uv[i * 2 + 1]);
                }
                float area = (maxX - minX) * (maxY - minY);
                if (area > this.bestArea) {
                    this.bestArea = area;
                    this.best = new float[] {minU, minV, maxU, maxV};
                }
            }
            this.vertex++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        /** Прямоугольник (minU, minV, maxU, maxV) самой большой передней грани или null. */
        float[] frontFace() {
            return this.best;
        }
    }

    private CapturedMobIcons() {}
}
