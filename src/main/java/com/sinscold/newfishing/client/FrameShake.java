package com.sinscold.newfishing.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.Vec3;

/**
 * Тряска рамки с пойманным мобом: рывки по горизонтали и вертикали (без поворота и покачивания) в случайные моменты всё время,
 * пока он в рамке. Расписание рывков — функция времени мира и UUID рамки (псевдослучайная, без хранения и без сети): время делится
 * на отрезки по 6 тиков, в каждом с вероятностью 3/8 случается рывок в случайную из восьми сторон. В начале рывка играет звук
 * «рамка заполнена». Только клиент.
 */
public final class FrameShake {
    private static final int SLOT = 6;
    private static final float AMPLITUDE = 0.05F;
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
    /** Последний отрезок, в котором уже сыграл звук, для каждой рамки. */
    private static final Map<ItemFrame, Long> LAST_SOUND = new WeakHashMap<>();

    private FrameShake() {}

    private static int hash(ItemFrame frame, long slot) {
        long h = frame.getUUID().getLeastSignificantBits() ^ (slot * 0x9E3779B97F4A7C15L);
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (int) h & 0x7FFFFFFF;
    }

    /** Смещение рамки в мировых осях на этот кадр (в блоках). */
    public static Vec3 offset(ItemFrame frame, float partialTick) {
        float time = frame.level().getGameTime() + partialTick;
        long slot = (long) Math.floor(time / SLOT);
        int h = hash(frame, slot);
        if ((h & 7) >= 3) return Vec3.ZERO;
        if (!LAST_SOUND.containsKey(frame) || LAST_SOUND.get(frame) != slot) {
            LAST_SOUND.put(frame, slot);
            frame.level().playLocalSound(frame.getX(), frame.getY(), frame.getZ(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.NEUTRAL, 1.0F, 1.0F, false);
        }
        float phase = (time - slot * SLOT) / SLOT;
        float amount = AMPLITUDE * (1.0F - phase) * (1.0F - phase);
        int[] dir = DIRECTIONS[(h >> 3) & 7];
        var normal = frame.getDirection().getNormal();
        Vec3 right;
        Vec3 up;
        if (normal.getY() != 0) {
            right = new Vec3(1, 0, 0);
            up = new Vec3(0, 0, 1);
        } else {
            right = new Vec3(-normal.getZ(), 0, normal.getX());
            up = new Vec3(0, 1, 0);
        }
        return right.scale(dir[0] * amount).add(up.scale(dir[1] * amount));
    }
}
