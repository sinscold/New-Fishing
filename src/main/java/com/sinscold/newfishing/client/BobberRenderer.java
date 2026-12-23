package com.sinscold.newfishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.NetheriteFishingHook;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;

/**
 * Рендерер поплавка: 3D-модель из Blockbench (BobberGeometry) и леска. Заменяет ванильный для обычного и незеритового поплавков.
 * Начало лески — как в ванили, но сдвинуто к кончику увеличенной удочки (константы ниже подбираются на глаз).
 */
public class BobberRenderer<T extends FishingHook> extends EntityRenderer<T> {
    private static final ResourceLocation REGULAR = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/fishing_hook.png");
    private static final ResourceLocation ENDER = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/ender_hook.png");
    private static final ResourceLocation NETHERITE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/netherite_fishing_hook.png");

    /** Смещение начала лески к кончику удочки: от 3-го лица (вперёд по телу, вверх) и от 1-го (вперёд по взгляду, вверх). */
    /** Размер «пикселя» лески (блоков) и её текстура (один белый пиксель, цвет задаётся вершинами). */
    private static final float PIXEL = 1.0F / 16.0F;
    private static final ResourceLocation[] PEARL = {
            ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/white_pearl_hook.png"),
            ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/black_pearl_hook.png"),
            ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/pink_pearl_hook.png")};
    private static final ResourceLocation ORNAMENT = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/ornament_hook.png");
    static final ResourceLocation LINE = ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "textures/entity/bobber/line.png");

    private static final double THIRD_FORWARD = 0.5625; // 5 пикселей вперёд (пиксель 0,1125)
    private static final double THIRD_UP = 0.125; // на 1 пиксель ниже прежнего (было 0,2375)
    private static final double FIRST_FORWARD = 0.20; // пиксель от первого лица ≈ 0,09
    private static final double FIRST_UP = 0.28;

    public BobberRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /** Зелье сонара (или эндер-крючок): над своим поплавком игрок видит название улова, только 3 секунды после поклёвки. */
    private void renderSonar(T entity, Player owner, PoseStack poseStack, MultiBufferSource buffer) {
        Minecraft mc = Minecraft.getInstance();
        if (!(entity instanceof NetheriteFishingHook hook) || owner != mc.player || !hook.hasSonar(mc.player)) {
            return;
        }
        ItemStack stack = hook.sonarCatch();
        if (stack.isEmpty()) return;
        net.minecraft.network.chat.Component label = stack.getHoverName().copy().withStyle(stack.getRarity().getStyleModifier());
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.5F, 0.0F); // сразу над поплавком
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(0.025F, -0.025F, 0.025F);
        net.minecraft.client.gui.Font font = this.getFont();
        float x = -font.width(label) / 2.0F;
        int background = (int) (mc.options.getBackgroundOpacity(0.25F) * 255.0F) << 24;
        font.drawInBatch(label, x, 0.0F, 0xFFFFFFFF, false, poseStack.last().pose(), buffer,
                net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, background, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        if (entity instanceof NetheriteFishingHook hook) {
            if (hook.hasEnderHookTexture()) return ENDER;
            if (hook.hasNetheriteHookTexture()) return NETHERITE;
            if (hook.pearlKind() >= 0) return PEARL[hook.pearlKind()];
            if (hook.isOrnament()) return ORNAMENT;
        }
        return REGULAR;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Player player = entity.getPlayerOwner();
        if (player == null) {
            return;
        }
        poseStack.pushPose();
        // сам поплавок
        poseStack.pushPose();
        poseStack.translate(0.0F, -0.03F, 0.0F);
        BobberGeometry.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(this.getTextureLocation(entity))), packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        poseStack.popPose();

        // леска от руки (кончика удочки) к поплавку
        float attack = player.getAttackAnim(partialTicks);
        float swing = Mth.sin(Mth.sqrt(attack) * (float) Math.PI);
        Vec3 hand = this.handPos(player, swing, partialTicks);
        Vec3 hook = entity.getPosition(partialTicks).add(0.0, 0.25, 0.0);
        float dx = (float) (hand.x - hook.x);
        float dy = (float) (hand.y - hook.y);
        float dz = (float) (hand.z - hook.z);
        Vec3 cameraRel = this.entityRenderDispatcher.camera.getPosition().subtract(entity.getPosition(partialTicks));
        this.renderPixelLine(poseStack, buffer, dx, dy, dz, cameraRel, packedLight, this.lineColor(entity),
                entity instanceof NetheriteFishingHook fightHook && fightHook.isFighting());
        poseStack.popPose();
        this.renderSonar(entity, player, poseStack, buffer);
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    /** Палитра лески: тёмный, полутон, светлый (цвета от Синса; для незеритовой и фантомной светлый подобран по их оттенку). */
    private int[] lineColor(T entity) {
        return palette(entity instanceof NetheriteFishingHook hook ? hook.lineColorKind() : 0);
    }

    /** Лампочки гирляндовой лески: лаймовая, голубая, красная (идут по кругу). */
    private static final int[] GARLAND_LIGHTS = {0xFF7FFF3A, 0xFF5AD8FF, 0xFFFF3B3B};
    /**
     * Расстояние между лампочками вдоль лески (в блоках). Лампочки отсчитываются от поплавка по длине кривой,
     * поэтому стоят на месте: длиннее леска — просто больше лампочек.
     */
    private static final float GARLAND_SPACING = 6.0F * PIXEL;
    /** Боковые огоньки по краям гирляндовой лески: через столько вдоль кривой (от поплавка), поочерёдно с одной и с другой стороны. */
    private static final float GARLAND_EDGE_SPACING = 3.0F * PIXEL;

    /** Палитра по виду лески: 0 обычная, 1 незеритовая, 2 фантомная, 3 гирляндовая (зелёная, огоньки рисуются отдельно). */
    static int[] palette(int kind) {
        return switch (kind) {
            case 3 -> new int[]{0xFF06542D, 0xFF075D2A, 0xFF086627, 1}; // гирляндовая: четвёртый элемент — признак огоньков
            case 1 -> new int[]{0xFF5A3D37, 0xFF654740, 0xFF7C5C52}; // незеритовая
            case 2 -> phantomPalette(); // фантомная, полупрозрачная
            default -> new int[]{0xFF444444, 0xFF646464, 0xFF747474}; // обычная
        };
    }

    /** Фантомная леска: прозрачность из настройки. Меньше 26 из 255 непрозрачности ставить нельзя: такие пиксели шейдер существ отбрасывает. */
    private static int[] phantomPalette() {
        int alpha = Mth.clamp((int) Math.round((1.0 - com.sinscold.newfishing.Config.phantomLineTransparency()) * 255.0), 26, 255) << 24;
        return new int[]{alpha | 0xA99B87, alpha | 0xC3B9A1, alpha | 0xE4DDCB};
    }

    /** Доли длины лески для рисунка: тёмный (по краям), полутон, светлый (длинная середина). Симметрично с обоих концов. */
    private static final float DARK_END = 0.07F;
    private static final float MID_END = 0.23F;

    private static int shadeAt(float u, int[] palette) {
        float edge = Math.min(u, 1.0F - u);
        return edge < DARK_END ? palette[0] : edge < MID_END ? palette[1] : palette[2];
    }

    /** Клетки лески текущей отрисовки (рендер идёт в одном потоке, массивы переиспользуются). */
    private static final int[] CELL_A = new int[1600];
    private static final int[] CELL_B = new int[1600];
    /** Длина кривой (от поплавка) до клетки. */
    private static final float[] CELL_S = new float[1600];
    /** Цвет лампочки в клетке (0 — лампочки нет). */
    private static final int[] CELL_LIGHT = new int[1600];
    /** Клетки и цвета боковых огоньков гирляндовой лески. */
    private static final int[] EDGE_A = new int[1600];
    private static final int[] EDGE_B = new int[1600];
    private static final int[] EDGE_C = new int[1600];

    /**
     * Леска из «пикселей» в 2D по сетке: вся леска лежит в одной плоскости, которая проходит через её концы (руку и поплавок)
     * и повёрнута вокруг этой линии к камере. В плоскости строится сетка (вертикаль мира и перпендикуляр к ней), кривая
     * провисания растеризуется по клеткам, получается ступенчатая лесенка. Все квадратики копланарны, поэтому нет
     * разрывов от разной глубины. Оттенок слегка меняется от клетки к клетке.
     */
    static void renderPixelLine(PoseStack poseStack, MultiBufferSource buffer, float dx, float dy, float dz, Vec3 camRel, int light, int[] palette, boolean straight) {
        org.joml.Vector3f chord = new org.joml.Vector3f(dx, dy, dz);
        float length = chord.length();
        if (length < 1.0E-3F) {
            return;
        }
        chord.div(length);
        float originY = 0.25F;
        // нормаль плоскости: направление на камеру без составляющей вдоль лески
        org.joml.Vector3f toCamera = new org.joml.Vector3f((float) camRel.x - dx * 0.5F, (float) camRel.y - originY - dy * 0.5F, (float) camRel.z - dz * 0.5F);
        org.joml.Vector3f normal = new org.joml.Vector3f(toCamera).sub(new org.joml.Vector3f(chord).mul(toCamera.dot(chord)));
        if (normal.lengthSquared() < 1.0E-6F) {
            normal.set(0.0F, 0.0F, 1.0F).sub(new org.joml.Vector3f(chord).mul(chord.z));
            if (normal.lengthSquared() < 1.0E-6F) {
                normal.set(1.0F, 0.0F, 0.0F);
            }
        }
        normal.normalize();
        // ось «вверх» в плоскости: вертикаль мира, спроецированная на плоскость
        org.joml.Vector3f axisB = new org.joml.Vector3f(0.0F, 1.0F, 0.0F).sub(new org.joml.Vector3f(normal).mul(normal.y));
        if (axisB.lengthSquared() < 1.0E-6F) {
            axisB.set(chord);
        }
        axisB.normalize();
        org.joml.Vector3f axisA = new org.joml.Vector3f(axisB).cross(normal).normalize();
        org.joml.Vector3f halfA = new org.joml.Vector3f(axisA).mul(PIXEL * 0.5F);
        org.joml.Vector3f halfB = new org.joml.Vector3f(axisB).mul(PIXEL * 0.5F);

        int samples = Mth.clamp((int) (length / PIXEL) * 3, 24, 1500);
        // 1) клетки сетки вдоль кривой без повторов
        int cells = 0;
        int lastA = Integer.MIN_VALUE;
        int lastB = Integer.MIN_VALUE;
        float arc = 0.0F;
        float prevX = 0.0F, prevY = 0.0F, prevZ = 0.0F;
        for (int i = 0; i <= samples; i++) {
            float t = (float) i / (float) samples;
            float px = dx * t;
            float py = straight ? dy * t : dy * (t * t + t) * 0.5F; // в бою леска натянута в прямую
            float pz = dz * t;
            float sx = px - prevX, sy = py - prevY, sz = pz - prevZ;
            arc += Mth.sqrt(sx * sx + sy * sy + sz * sz);
            prevX = px;
            prevY = py;
            prevZ = pz;
            int ca = Math.round((px * axisA.x + py * axisA.y + pz * axisA.z) / PIXEL);
            int cb = Math.round((px * axisB.x + py * axisB.y + pz * axisB.z) / PIXEL);
            if (ca == lastA && cb == lastB) {
                continue;
            }
            lastA = ca;
            lastB = cb;
            CELL_A[cells] = ca;
            CELL_B[cells] = cb;
            CELL_S[cells] = arc;
            CELL_LIGHT[cells] = 0;
            cells++;
        }
        // лампочки гирлянды: через равные расстояния по кривой от поплавка (t = 0), цвет по номеру лампочки.
        // Когда леска удлиняется, она выходит из удочки, поэтому новые лампочки появляются у кончика удочки, а не у поплавка
        if (palette.length > 3 && cells > 2) {
            int k = 0;
            for (int n = 1; ; n++) {
                float at = n * GARLAND_SPACING;
                if (at > arc - 2.0F * PIXEL) break; // у самого кончика удочки лампочек нет
                while (k < cells - 1 && CELL_S[k] < at) k++;
                int pick = (k > 0 && at - CELL_S[k - 1] < CELL_S[k] - at) ? k - 1 : k;
                if (pick > 0 && pick < cells - 1) CELL_LIGHT[pick] = GARLAND_LIGHTS[(n - 1) % GARLAND_LIGHTS.length];
            }
        }
        // боковые огоньки гирлянды: клетка рядом с леской (поперёк её местного направления), поочерёдно с разных сторон,
        // по тем же правилам, что и лампочки на леске: отсчёт от поплавка по длине кривой, цвета лайм/голубой/красный по кругу
        int edges = 0;
        if (palette.length > 3 && cells > 4) {
            int k = 0;
            for (int n = 1; edges < EDGE_A.length; n++) {
                float at = n * GARLAND_EDGE_SPACING;
                if (at > arc - 2.0F * PIXEL) break; // у кончика удочки боковых огоньков нет
                while (k < cells - 1 && CELL_S[k] < at) k++;
                int lo = Math.max(0, k - 2), hi = Math.min(cells - 1, k + 2);
                int da = CELL_A[hi] - CELL_A[lo], db = CELL_B[hi] - CELL_B[lo];
                int side = (n & 1) == 0 ? 1 : -1;
                int ea = CELL_A[k], eb = CELL_B[k];
                if (Math.abs(da) >= Math.abs(db)) eb += side; // леска идёт вдоль оси A: хвоинка выше или ниже
                else ea += side; // леска идёт вдоль B: хвоинка слева или справа
                boolean onLine = false; // не рисуем поверх самой лески (лесенка может проходить рядом)
                for (int j = Math.max(0, k - 4); j <= Math.min(cells - 1, k + 4); j++) {
                    if (CELL_A[j] == ea && CELL_B[j] == eb) {
                        onLine = true;
                        break;
                    }
                }
                if (onLine) continue;
                EDGE_A[edges] = ea;
                EDGE_B[edges] = eb;
                EDGE_C[edges] = GARLAND_LIGHTS[(n - 1) % GARLAND_LIGHTS.length];
                edges++;
            }
        }
        // 2) рисунок растягивается на всю длину лески: тёмные концы, полутон, длинная светлая середина
        PoseStack.Pose pose = poseStack.last();
        // полупрозрачная леска рисуется не сразу, а вокруг полупрозрачных блоков (см. TranslucentLines)
        boolean translucent = (palette[0] >>> 24) < 255;
        TranslucentLines.Line deferred = translucent ? TranslucentLines.begin(pose, halfA, halfB, light) : null;
        VertexConsumer consumer = translucent ? null : buffer.getBuffer(RenderType.entityCutoutNoCull(LINE));
        for (int k = 0; k < cells; k++) {
            float a = CELL_A[k] * PIXEL;
            float b = CELL_B[k] * PIXEL;
            float x = axisA.x * a + axisB.x * b;
            float y = axisA.y * a + axisB.y * b + originY;
            float z = axisA.z * a + axisB.z * b;
            float u = cells > 1 ? (float) k / (float) (cells - 1) : 0.5F;
            int color = shadeAt(u, palette);
            if (CELL_LIGHT[k] != 0) {
                color = CELL_LIGHT[k]; // лампочка гирлянды
            }
            if (translucent) {
                deferred.add(pose, x, y, z, color);
            } else {
                quad(consumer, pose, x, y, z, halfA, halfB, light, color);
            }
        }
        for (int k = 0; k < edges; k++) { // бывают только у гирляндовой лески, она непрозрачная
            float a = EDGE_A[k] * PIXEL;
            float b = EDGE_B[k] * PIXEL;
            quad(consumer, pose, axisA.x * a + axisB.x * b, axisA.y * a + axisB.y * b + originY, axisA.z * a + axisB.z * b,
                    halfA, halfB, light, EDGE_C[k]);
        }
    }

    static void quad(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                             org.joml.Vector3f right, org.joml.Vector3f up, int light, int color) {
        float[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (float[] c : corners) {
            consumer.addVertex(pose, x + right.x * c[0] + up.x * c[1], y + right.y * c[0] + up.y * c[1], z + right.z * c[0] + up.z * c[1])
                    .setColor(color)
                    .setUv(0.5F, 0.5F)
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, 0.0F, 1.0F, 0.0F);
        }
    }

    private Vec3 handPos(Player player, float swing, float partialTicks) {
        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        ItemStack mainHand = player.getMainHandItem();
        if (!mainHand.canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            side = -side;
        }
        Minecraft mc = Minecraft.getInstance();
        if (this.entityRenderDispatcher.options.getCameraType().isFirstPerson() && player == mc.player) {
            double fovScale = 960.0 / (double) this.entityRenderDispatcher.options.fov().get().intValue();
            // во время вытаскивания удочка ездит по экрану за мышью (FishingFightClient): начало лески следует за ней
            float planeX = FishingFightClient.isActive() ? FishingFightClient.rodX() * 0.65F : (float) side * 0.525F;
            float planeY = FishingFightClient.isActive() ? -0.1F + FishingFightClient.rodY() * 0.4F : -0.1F;
            Vec3 offset = this.entityRenderDispatcher.camera.getNearPlane().getPointOnPlane(planeX, planeY)
                    .scale(fovScale).yRot(swing * 0.5F).xRot(-swing * 0.7F);
            var look = this.entityRenderDispatcher.camera.getLookVector();
            var up = this.entityRenderDispatcher.camera.getUpVector();
            return player.getEyePosition(partialTicks).add(offset).add(
                    look.x() * FIRST_FORWARD + up.x() * FIRST_UP,
                    look.y() * FIRST_FORWARD + up.y() * FIRST_UP,
                    look.z() * FIRST_FORWARD + up.z() * FIRST_UP);
        }
        float bodyYaw = Mth.lerp(partialTicks, player.yBodyRotO, player.yBodyRot) * ((float) Math.PI / 180F);
        double sin = Mth.sin(bodyYaw);
        double cos = Mth.cos(bodyYaw);
        float scale = player.getScale();
        double sideOffset = (double) side * 0.35 * scale;
        double forward = 0.8 * scale;
        float crouch = player.isCrouching() ? -0.1875F : 0.0F;
        return player.getEyePosition(partialTicks).add(
                -cos * sideOffset - sin * forward - sin * THIRD_FORWARD,
                (double) crouch - 0.45 * scale + THIRD_UP,
                -sin * sideOffset + cos * forward + cos * THIRD_FORWARD);
    }
}
