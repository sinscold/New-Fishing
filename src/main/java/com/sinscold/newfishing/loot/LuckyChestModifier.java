package com.sinscold.newfishing.loot;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * Эффект «Удача» и сундуки (любые таблицы `chests/...`, в том числе водяной и лавовый ящики): с шансом 2,5% за уровень
 * в сундук добавляется ещё один редкий предмет из той же таблицы (до 3 попыток найти редкий, иначе ничего).
 */
public class LuckyChestModifier extends LootModifier {
    public static final MapCodec<LuckyChestModifier> CODEC =
            RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, LuckyChestModifier::new));
    private static final int ATTEMPTS = 3;

    public LuckyChestModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (!context.getQueriedLootTableId().getPath().startsWith("chests/")) return generatedLoot;
        int level = LuckBonus.chestLevel(context);
        if (level <= 0 || !(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Player player)) return generatedLoot;
        if (context.getRandom().nextDouble() >= LuckBonus.crateBonus(level) * LuckBonus.trinketMultiplier(player)) return generatedLoot;
        LootTable table = context.getLevel().getServer().reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, context.getQueriedLootTableId()));
        for (int i = 0; i < ATTEMPTS; i++) {
            List<ItemStack> extra = new ArrayList<>();
            table.getRandomItemsRaw(context, extra::add);
            List<ItemStack> rare = extra.stream().filter(LuckBonus::isRare).toList();
            if (!rare.isEmpty()) {
                generatedLoot.add(rare.get(context.getRandom().nextInt(rare.size())));
                break;
            }
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
