package com.sinscold.newfishing.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Земля, поставленная игроком: блок «созревает» сутки (24000 тиков), только потом из него можно выкопать наживку.
 * Хранится позиция и игровое время установки; сгенерированная природой земля (и подзол под выращенными деревьями) здесь не числится.
 * Записи старше суток при добавлении новых вычищаются.
 */
public class PlacedBlocks extends SavedData {
    public static final long RIPEN_TICKS = 24000L;
    private static final String NAME = "newfishing_placed_blocks";

    private final Long2LongOpenHashMap placed = new Long2LongOpenHashMap();

    public static PlacedBlocks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(PlacedBlocks::new, PlacedBlocks::load, null), NAME);
    }

    private static PlacedBlocks load(CompoundTag tag, HolderLookup.Provider registries) {
        PlacedBlocks data = new PlacedBlocks();
        ListTag list = tag.getList("placed", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            data.placed.put(entry.getLong("pos"), entry.getLong("time"));
        }
        return data;
    }

    public void add(BlockPos pos, long gameTime) {
        if (this.placed.size() > 512) {
            this.placed.long2LongEntrySet().removeIf(entry -> gameTime - entry.getLongValue() >= RIPEN_TICKS);
        }
        this.placed.put(pos.asLong(), gameTime);
        this.setDirty();
    }

    /** Созрел ли блок (природный или поставленный больше суток назад). */
    public boolean isRipe(BlockPos pos, long gameTime) {
        long time = this.placed.getOrDefault(pos.asLong(), Long.MIN_VALUE);
        return time == Long.MIN_VALUE || gameTime - time >= RIPEN_TICKS;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        this.placed.long2LongEntrySet().forEach(entry -> {
            CompoundTag item = new CompoundTag();
            item.putLong("pos", entry.getLongKey());
            item.putLong("time", entry.getLongValue());
            list.add(item);
        });
        tag.put("placed", list);
        return tag;
    }
}
