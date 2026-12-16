package com.sinscold.newfishing.client;

import java.util.Iterator;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.network.BeetlePathPayload;
import com.sinscold.newfishing.network.BeetlePaths;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Отладка (настройка {@code debugBeetlePaths}): рисует маршруты жуков линиями. Точки лежат на клетках пути, чуть сдвинутые от опоры
 * (к брюху жука); зелёная линия — путь, жёлтый крестик — точка, где жук должен быть сейчас, красный — цель. Данные приходят пакетом
 * {@link BeetlePathPayload} только когда настройка включена на сервере, поэтому при выключенной ничего не рисуется.
 */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class BeetlePathDebug {
    private BeetlePathDebug() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BeetlePaths.PATHS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());
        Iterator<Map.Entry<Integer, BeetlePathPayload>> it = BeetlePaths.PATHS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, BeetlePathPayload> entry = it.next();
            if (mc.level.getEntity(entry.getKey()) == null) { // жук исчез: маршрут забываем
                it.remove();
                continue;
            }
            BeetlePathPayload path = entry.getValue();
            PoseStack.Pose pose = poseStack.last();
            Vec3 prev = null;
            for (int i = 0; i < path.cells().size(); i++) {
                BlockPos cell = BlockPos.of(path.cells().get(i));
                int side = path.sides().get(i);
                Vec3 p = Vec3.atCenterOf(cell);
                if (side >= 0) {
                    Direction a = Direction.from3DDataValue(side);
                    p = p.add(a.getStepX() * 0.3, a.getStepY() * 0.3, a.getStepZ() * 0.3);
                } else {
                    cross(lines, pose, p.subtract(cam), 0.25, 1.0F, 0.1F, 0.1F);
                    if (prev != null) line(lines, pose, prev.subtract(cam), p.subtract(cam), 1.0F, 0.4F, 0.1F);
                    continue;
                }
                if (prev != null) line(lines, pose, prev.subtract(cam), p.subtract(cam), 0.1F, 1.0F, 0.2F);
                cross(lines, pose, p.subtract(cam), 0.05, 0.1F, 1.0F, 0.2F);
                prev = p;
            }
        }
        buffer.endBatch(RenderType.lines());
    }

    private static void cross(VertexConsumer c, PoseStack.Pose pose, Vec3 p, double r, float red, float green, float blue) {
        line(c, pose, p.add(-r, 0, 0), p.add(r, 0, 0), red, green, blue);
        line(c, pose, p.add(0, -r, 0), p.add(0, r, 0), red, green, blue);
        line(c, pose, p.add(0, 0, -r), p.add(0, 0, r), red, green, blue);
    }

    private static void line(VertexConsumer c, PoseStack.Pose pose, Vec3 a, Vec3 b, float red, float green, float blue) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        float nx = len > 1.0E-6 ? (float) (d.x / len) : 0.0F;
        float ny = len > 1.0E-6 ? (float) (d.y / len) : 1.0F;
        float nz = len > 1.0E-6 ? (float) (d.z / len) : 0.0F;
        c.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(red, green, blue, 1.0F).setNormal(pose, nx, ny, nz);
        c.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(red, green, blue, 1.0F).setNormal(pose, nx, ny, nz);
    }
}
