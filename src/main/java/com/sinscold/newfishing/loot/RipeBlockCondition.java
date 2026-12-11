package com.sinscold.newfishing.loot;

import com.mojang.serialization.MapCodec;
import com.sinscold.newfishing.registry.ModLootConditions;
import com.sinscold.newfishing.world.PlacedBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;

/** Условие: блок земли не «свежий» — создан природой или поставлен игроком больше суток назад (см. PlacedBlocks). */
public record RipeBlockCondition() implements LootItemCondition {
    public static final MapCodec<RipeBlockCondition> CODEC = MapCodec.unit(new RipeBlockCondition());

    @Override
    public LootItemConditionType getType() {
        return ModLootConditions.RIPE_BLOCK.get();
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) return true;
        return PlacedBlocks.get(context.getLevel()).isRipe(BlockPos.containing(origin), context.getLevel().getGameTime());
    }
}
