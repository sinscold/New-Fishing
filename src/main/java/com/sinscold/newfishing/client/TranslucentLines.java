package com.sinscold.newfishing.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sinscold.newfishing.NewFishing;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

/**
 * Полупрозрачная пиксельная леска (сейчас фантомная): правила прозрачности как у стекла.
 * Игра рисует полупрозрачные блоки (вода, цветное стекло, лёд) после всех существ, и они пишут глубину, поэтому нарисовать
 * всю леску за один раз нельзя: до них — вода позади лески легла бы поверх неё, после них — леска за стеклом пропала бы.
 * Поэтому рендерер поплавка только складывает сюда клетки лески, а рисуются они в два приёма:
 * клетки, которые камера видит сквозь полупрозрачный блок, — до полупрозрачных блоков (стекло ляжет на них сверху);
 * остальные — после (сквозь леску видно воду, стекло, мобов и всё, что за ними).
 * Ограничение: если полупрозрачный блок есть и перед клеткой, и за ней, задний сквозь леску не виден (леска пишет глубину раньше него).
 */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class TranslucentLines {
    /** Через сколько клеток проверять, не закрыта ли леска полупрозрачным блоком (между одинаковыми ответами клетки не проверяются). */
    private static final int CHECK_STEP = 4;

    /** Одна леска: центры клеток относительно камеры, их цвета и половинки сторон клетки. */
    static final class Line {
        private final FloatArrayList positions = new FloatArrayList();
        private final IntArrayList colors = new IntArrayList();
        private final Vector3f halfA;
        private final Vector3f halfB;
        private final int light;
        private boolean[] behind = new boolean[0];

        private Line(Vector3f halfA, Vector3f halfB, int light) {
            this.halfA = halfA;
            this.halfB = halfB;
            this.light = light;
        }

        void add(PoseStack.Pose pose, float x, float y, float z, int color) {
            Vector3f p = pose.pose().transformPosition(x, y, z, new Vector3f());
            this.positions.add(p.x);
            this.positions.add(p.y);
            this.positions.add(p.z);
            this.colors.add(color);
        }
    }

    /** Лески текущего кадра (рендер идёт в одном потоке). */
    private static final List<Line> LINES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    static Line begin(PoseStack.Pose pose, Vector3f halfA, Vector3f halfB, int light) {
        Line line = new Line(pose.pose().transformDirection(halfA, new Vector3f()), pose.pose().transformDirection(halfB, new Vector3f()), light);
        LINES.add(line);
        return line;
    }

    /** Низкий приоритет: портал возвращения рисуется на той же стадии и должен попасть под леску, а не пропасть за ней. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            LINES.clear(); // начало кадра: на случай, если прошлый кадр прервался
            return;
        }
        if (LINES.isEmpty()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            for (Line line : LINES) {
                classify(line, mc, mc.level, event.getCamera());
            }
            draw(true);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            draw(false); // при «Великолепной» графике в этот момент включён слой полупрозрачных блоков, и леска попадает в него
            LINES.clear();
        }
    }

    private static void draw(boolean behind) {
        MultiBufferSource.BufferSource buffer = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucent(BobberRenderer.LINE);
        PoseStack.Pose pose = new PoseStack().last(); // клетки уже относительно камеры, её поворот лежит в общей матрице вида
        VertexConsumer consumer = null;
        for (Line line : LINES) {
            for (int i = 0; i < line.colors.size(); i++) {
                if ((i < line.behind.length && line.behind[i]) != behind) continue;
                if (consumer == null) consumer = buffer.getBuffer(type);
                BobberRenderer.quad(consumer, pose, line.positions.getFloat(i * 3), line.positions.getFloat(i * 3 + 1), line.positions.getFloat(i * 3 + 2),
                        line.halfA, line.halfB, line.light, line.colors.getInt(i));
            }
        }
        if (consumer != null) buffer.endBatch(type);
    }

    /** Решает для каждой клетки, видна ли она сквозь полупрозрачный блок. */
    private static void classify(Line line, Minecraft mc, Level level, Camera camera) {
        int cells = line.colors.size();
        line.behind = new boolean[cells];
        if (cells == 0) return;
        int from = 0;
        boolean last = line.behind[0] = isBehind(line, 0, mc, level, camera);
        while (from < cells - 1) {
            int to = Math.min(cells - 1, from + CHECK_STEP);
            boolean next = line.behind[to] = isBehind(line, to, mc, level, camera);
            for (int i = from + 1; i < to; i++) {
                line.behind[i] = next == last ? last : isBehind(line, i, mc, level, camera);
            }
            last = next;
            from = to;
        }
    }

    private static boolean isBehind(Line line, int cell, Minecraft mc, Level level, Camera camera) {
        Vec3 eye = camera.getPosition();
        Vec3 point = eye.add(line.positions.getFloat(cell * 3), line.positions.getFloat(cell * 3 + 1), line.positions.getFloat(cell * 3 + 2));
        // камера под водой: поверхность воды закрывает только то, что снаружи
        boolean underwater = camera.getFluidInCamera() == FogType.WATER;
        if (underwater && !isInWater(level, point)) return true;
        return BlockGetter.traverseBlocks(eye, point, level, (world, pos) -> {
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) return null;
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty() && !(underwater && fluid.is(FluidTags.WATER))
                    && ItemBlockRenderTypes.getRenderLayer(fluid) == RenderType.translucent()
                    && fluid.getShape(world, pos).clip(eye, point, pos) != null) {
                return Boolean.TRUE;
            }
            if (isTranslucent(mc, state) && state.getShape(world, pos).clip(eye, point, pos) != null) {
                return Boolean.TRUE;
            }
            return null;
        }, world -> Boolean.FALSE);
    }

    private static boolean isInWater(Level level, Vec3 point) {
        BlockPos pos = BlockPos.containing(point);
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) && point.y < pos.getY() + fluid.getHeight(level, pos);
    }

    private static boolean isTranslucent(Minecraft mc, BlockState state) {
        return mc.getBlockRenderer().getBlockModel(state).getRenderTypes(state, RANDOM, ModelData.EMPTY).contains(RenderType.translucent());
    }

    private TranslucentLines() {}
}
