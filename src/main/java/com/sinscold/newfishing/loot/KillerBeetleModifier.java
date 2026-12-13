package com.sinscold.newfishing.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModEntities;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * Жуки-убийцы в добыче. Если в той же добыче есть их еда (кожа, мясо, гнилая плоть), жуков нет;
 * если жуки выпали, еда из добычи убирается. Шанс и число задаются в JSON; `ignore_food` отключает правило (кадавр роняет гнилую плоть сам).
 */
public class KillerBeetleModifier extends LootModifier {
    public static final MapCodec<KillerBeetleModifier> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).and(inst.group(
            Codec.DOUBLE.fieldOf("chance").forGetter(m -> m.chance),
            Codec.INT.optionalFieldOf("min", 1).forGetter(m -> m.min),
            Codec.INT.optionalFieldOf("max", 1).forGetter(m -> m.max),
            Codec.BOOL.optionalFieldOf("ignore_food", false).forGetter(m -> m.ignoreFood)
    )).apply(inst, KillerBeetleModifier::new));

    private final double chance;
    private final int min;
    private final int max;
    private final boolean ignoreFood;

    public KillerBeetleModifier(LootItemCondition[] conditions, double chance, int min, int max, boolean ignoreFood) {
        super(conditions);
        this.chance = chance;
        this.min = min;
        this.max = max;
        this.ignoreFood = ignoreFood;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (!ignoreFood && loot.stream().anyMatch(Beetle::isFood)) return loot; // еда уже выпала: жуков нет
        if (context.getRandom().nextDouble() >= chance) return loot;
        int count = min + context.getRandom().nextInt(Math.max(1, max - min + 1));
        ItemStack beetles = CapturedMobs.plain(ModEntities.KILLER_BEETLE.get(), null);
        beetles.setCount(count);
        if (!ignoreFood) loot.removeIf(Beetle::isFood); // жуки съели еду из той же добычи
        loot.add(beetles);
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
