package com.sinscold.newfishing.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/** Эффект «Удача»: больше дропа с блоков, которые ломает игрок, и с мобов, которых он убил (LuckBonus.moreDrops). */
public class LuckyDropsModifier extends LootModifier {
    public static final MapCodec<LuckyDropsModifier> CODEC =
            RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, LuckyDropsModifier::new));

    public LuckyDropsModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        int level = LuckBonus.dropLevel(context);
        if (level > 0) {
            LuckBonus.moreDrops(generatedLoot, level, context.getRandom());
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
