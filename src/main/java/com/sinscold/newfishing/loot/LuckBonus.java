package com.sinscold.newfishing.loot;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import com.sinscold.newfishing.registry.ModTags;

/**
 * Эффект «Удача» (в ванили почти ничего не делает) переработан:
 * <ul>
 * <li>рыбалка: улов-рыба может прийти по 2 (уровень I) или до 3 (уровень II) за раз, шанс ящика вместо улова выше
 * ({@link #crateBonus}, +2,5% за уровень);</li>
 * <li>сундуки и ящики мода: при раскрытии лута редкие записи таблицы выпадают чаще (веса записей «сглаживаются»,
 * см. {@link #flattenWeight} и LootEntryWeightMixin), плюс с шансом 2,5% за уровень добавляется ещё один редкий предмет
 * (LuckyChestModifier).</li>
 * </ul>
 * Уровень эффекта = amplifier + 1. Зелье удачи даёт уровень I, уровень II только командой.
 */
public final class LuckBonus {
    /** Шанс получить больше рыбы: уровень I — 30% на 2 рыбы; уровень II и выше — 25% на 3 рыбы, иначе 35% на 2. */
    private static final double DOUBLE_FISH_CHANCE_1 = 0.30;
    private static final double TRIPLE_FISH_CHANCE_2 = 0.25;
    private static final double DOUBLE_FISH_CHANCE_2 = 0.35;
    /** Прибавка к шансу ящика (рыбалка) и редкого предмета (сундуки) за уровень. */
    private static final double RARE_CHANCE_PER_LEVEL = 0.025;
    private static final int MAX_LEVEL = 4;
    /** Насколько сильно уровень сглаживает веса записей сундука: вес → вес^(1 / (1 + это × уровень)). */
    private static final double FLATTEN_PER_LEVEL = 0.25;

    /** Уровень удачи текущего раскрытия лута (стек: таблицы могут вкладываться). 0 — удача не действует. */
    private static final ThreadLocal<Deque<Integer>> CURRENT = ThreadLocal.withInitial(ArrayDeque::new);

    public static int level(Player player) {
        if (player == null) return 0;
        MobEffectInstance luck = player.getEffect(MobEffects.LUCK);
        return luck == null ? 0 : Math.min(MAX_LEVEL, luck.getAmplifier() + 1);
    }

    /** Прибавка к шансу ящика/редкого предмета: 2,5% на I, 5% на II. */
    public static double crateBonus(int level) {
        return level * RARE_CHANCE_PER_LEVEL;
    }

    public static boolean isFish(ItemStack stack) {
        return stack.is(ItemTags.FISHES) || stack.is(ModTags.NETHER_FISH) || stack.is(ModTags.VOID_FISH);
    }

    /** Улов-рыба приходит по 2–3 штуки (меняет стопки в списке). */
    public static void multiplyFish(List<ItemStack> items, int level, RandomSource random) {
        if (level <= 0) return;
        for (ItemStack stack : items) {
            if (!isFish(stack)) continue;
            double roll = random.nextDouble();
            int count = 1;
            if (level == 1) {
                if (roll < DOUBLE_FISH_CHANCE_1) count = 2;
            } else if (roll < TRIPLE_FISH_CHANCE_2) {
                count = 3;
            } else if (roll < TRIPLE_FISH_CHANCE_2 + DOUBLE_FISH_CHANCE_2) {
                count = 2;
            }
            if (count > 1) {
                stack.setCount(Math.min(stack.getMaxStackSize(), stack.getCount() * count));
            }
        }
    }

    /** Редкий предмет: редкость выше обычной или зачарован. */
    public static boolean isRare(ItemStack stack) {
        return !stack.isEmpty() && (stack.getRarity() != Rarity.COMMON || stack.isEnchanted());
    }

    /**
     * Уровень удачи для раскрытия лута сундука: игрок открывает контейнер (THIS_ENTITY — игрок), а не ломает блок
     * и не убивает моба. Рыбалка сюда не попадает (там THIS_ENTITY — поплавок), у неё свои бонусы.
     */
    public static int chestLevel(LootContext context) {
        Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        if (!(entity instanceof Player player)) return 0;
        if (context.hasParam(LootContextParams.BLOCK_STATE) || context.hasParam(LootContextParams.DAMAGE_SOURCE)) return 0;
        return level(player);
    }

    /** Вызывается LootTableMixin в начале и конце раскрытия таблицы. */
    public static void push(int level) {
        CURRENT.get().push(level);
    }

    public static void pop() {
        Deque<Integer> stack = CURRENT.get();
        if (!stack.isEmpty()) stack.pop();
    }

    /** Сглаживание веса записи (LootEntryWeightMixin): частые записи теряют вес, редкие относительно чаще выпадают. */
    public static int flattenWeight(int weight) {
        Deque<Integer> stack = CURRENT.get();
        Integer level = stack.peek();
        if (level == null || level <= 0 || weight <= 1) return weight;
        double exponent = 1.0 / (1.0 + FLATTEN_PER_LEVEL * level);
        return Math.max(1, (int) Math.round(Math.pow(weight, exponent)));
    }

    private LuckBonus() {}
}
