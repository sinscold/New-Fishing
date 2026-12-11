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
 * <li>рыбалка: улов-рыба приходит по 2 (уровень I: 30%) или по 2–3 (уровень II: 25% на 3, 35% на 2) за раз, шанс ящика вместо
 * улова выше ({@link #crateBonus}, +2,5% за уровень);</li>
 * <li>блоки и мобы: больше дропа ({@link #moreDrops}) и +2,5% за уровень к редкому дропу ({@link #luckyChance});</li>
 * <li>сундуки и ящики мода: при раскрытии лута редкие записи таблицы выпадают чаще (веса записей «сглаживаются»,
 * см. {@link #flattenWeight} и LootEntryWeightMixin), плюс с шансом 2,5% за уровень добавляется ещё один редкий предмет
 * (LuckyChestModifier).</li>
 * </ul>
 * Уровень эффекта = amplifier + 1. Зелье удачи даёт уровень I, уровень II только командой.
 */
public final class LuckBonus {
    /**
     * Шанс получить больше рыбы: уровень I — 30% на 2 рыбы; уровень II и выше — 25% на 3 рыбы, иначе 35% на 2.
     * Перламутровый крючок умножает каждый шанс: белый ×1,15, чёрный ×1,3, розовый ×1,5 (розовый: I 45%; II 37,5% на 3 и 52,5% на 2).
     */
    private static final double DOUBLE_FISH_CHANCE_1 = 0.30;
    private static final double TRIPLE_FISH_CHANCE_2 = 0.25;
    private static final double DOUBLE_FISH_CHANCE_2 = 0.35;
    /** Блоки и мобы: шанс, что стопка дропа станет на 1 больше, за уровень (I 25%, II 50%). */
    private static final double MORE_DROPS_PER_LEVEL = 0.25;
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
        return stack.is(ItemTags.FISHES) || stack.is(ModTags.NETHER_FISH) || stack.is(ModTags.VOID_FISH)
                || stack.is(com.sinscold.newfishing.registry.ModItems.OYSTER.get());
    }

    /** Перламутровые крючки: «Удача» на рыбалке сильнее (шанс больше рыбы и шанс ящика): белый +15%, чёрный +30%, розовый +50%. */
    private static final double WHITE_PEARL_HOOK_MULTIPLIER = 1.15;
    private static final double BLACK_PEARL_HOOK_MULTIPLIER = 1.30;
    private static final double PINK_PEARL_HOOK_MULTIPLIER = 1.50;

    /** Множитель «Удачи» для крючка (1, если крючок не перламутровый). */
    public static double hookMultiplier(ItemStack hook) {
        if (hook.is(com.sinscold.newfishing.registry.ModItems.PINK_PEARL_HOOK.get())) return PINK_PEARL_HOOK_MULTIPLIER;
        if (hook.is(com.sinscold.newfishing.registry.ModItems.BLACK_PEARL_HOOK.get())) return BLACK_PEARL_HOOK_MULTIPLIER;
        if (hook.is(com.sinscold.newfishing.registry.ModItems.WHITE_PEARL_HOOK.get())) return WHITE_PEARL_HOOK_MULTIPLIER;
        return 1.0;
    }

    /** Рыбалка: множитель перламутрового крючка × множитель мешочка безделушек. */
    public static double fishingMultiplier(Player player) {
        if (player == null) return 1.0;
        return hookMultiplier(com.sinscold.newfishing.item.RodMods.get(com.sinscold.newfishing.item.RodMods.heldRod(player)).hook())
                * trinketMultiplier(player);
    }

    // ---------- мешочек безделушек ----------

    /** Можно ли положить в мешочек безделушек. */
    public static boolean isTrinket(ItemStack stack) {
        return stack.is(ModTags.LUCKY_TRINKETS);
    }

    /** Жемчуг: действует только самый сильный из лежащих в мешочке. */
    private static boolean isPearl(ItemStack stack) {
        return stack.is(ModTags.PEARLS);
    }

    /** Бонус к везению от одной вещи (доля: 0,05 = +5%). Каждая вещь считается один раз, сколько бы их ни лежало. */
    public static double trinketBonus(ItemStack stack) {
        if (stack.is(com.sinscold.newfishing.registry.ModItems.FOUR_LEAF_CLOVER.get())) return 0.50;
        if (stack.is(com.sinscold.newfishing.registry.ModItems.PINK_PEARL.get())) return 0.25;
        if (stack.is(com.sinscold.newfishing.registry.ModItems.BLACK_PEARL.get())) return 0.10;
        if (stack.is(com.sinscold.newfishing.registry.ModItems.WHITE_PEARL.get())) return 0.05;
        if (stack.is(com.sinscold.newfishing.registry.ModItems.HORSESHOE.get())) return 0.05;
        if (stack.is(net.minecraft.world.item.Items.ENDER_PEARL)) return 0.15;
        if (stack.is(net.minecraft.world.item.Items.ENDER_EYE)) return 0.05;
        if (stack.is(net.minecraft.world.item.Items.AMETHYST_SHARD)) return 0.05;
        return 0.0;
    }

    /** Сумма бонусов вещей в мешочке: разные вещи складываются, из жемчуга берётся самый сильный. */
    public static double pouchBonus(ItemStack pouch) {
        net.minecraft.world.item.component.BundleContents contents = pouch.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        if (contents == null) return 0.0;
        java.util.Set<net.minecraft.world.item.Item> counted = new java.util.HashSet<>();
        double sum = 0.0;
        double pearl = 0.0;
        for (ItemStack stack : contents.items()) {
            if (isPearl(stack)) {
                pearl = Math.max(pearl, trinketBonus(stack));
            } else if (counted.add(stack.getItem())) {
                sum += trinketBonus(stack);
            }
        }
        return sum + pearl;
    }

    /** Пересчитывает сохранённый бонус мешочка. Вызывается только при вкладывании и извлечении безделушек. */
    public static void updatePouch(ItemStack pouch) {
        if (pouch.isEmpty()) return;
        pouch.set(com.sinscold.newfishing.registry.ModDataComponents.TRINKET_LUCK.get(), (float) pouchBonus(pouch));
    }

    /** Сохранённый бонус мешочка (содержимое не перебирается); у мешочка без сохранённого значения считается один раз. */
    public static double storedPouchBonus(ItemStack pouch) {
        Float stored = pouch.get(com.sinscold.newfishing.registry.ModDataComponents.TRINKET_LUCK.get());
        return stored != null ? stored : pouchBonus(pouch);
    }

    /** Множитель шансов «Удачи» от надетого мешочка безделушек: 1 + сохранённая сумма бонусов (без мешочка 1). */
    public static double trinketMultiplier(Player player) {
        ItemStack pouch = com.sinscold.newfishing.compat.CuriosCompat.findTrinketPouch(player);
        return pouch.isEmpty() ? 1.0 : 1.0 + storedPouchBonus(pouch);
    }

    /** Улов-рыба приходит по 2–3 штуки (меняет стопки в списке); multiplier — перламутровый крючок. */
    public static void multiplyFish(List<ItemStack> items, int level, double multiplier, RandomSource random) {
        if (level <= 0) return;
        for (ItemStack stack : items) {
            if (!isFish(stack)) continue;
            double roll = random.nextDouble();
            int count = 1;
            if (level == 1) {
                if (roll < DOUBLE_FISH_CHANCE_1 * multiplier) count = 2;
            } else if (roll < TRIPLE_FISH_CHANCE_2 * multiplier) {
                count = 3;
            } else if (roll < (TRIPLE_FISH_CHANCE_2 + DOUBLE_FISH_CHANCE_2) * multiplier) {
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

    /**
     * Уровень удачи для дропа с блока (ломает игрок) или моба (убил игрок). Используется GLM LuckyDropsModifier (больше
     * дропа) и LootChanceConditionMixin (+2,5% за уровень к шансовым условиям — редкий дроп: железо с зомби, черепа,
     * яблоки и саженцы с листвы, кремень с гравия и т.п.).
     */
    public static int dropLevel(LootContext context) {
        return level(dropPlayer(context));
    }

    /** Игрок, который сломал блок или убил моба (или null). */
    public static Player dropPlayer(LootContext context) {
        if (context.hasParam(LootContextParams.BLOCK_STATE)) {
            return context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Player player ? player : null;
        }
        if (context.hasParam(LootContextParams.DAMAGE_SOURCE)) {
            return context.getParamOrNull(LootContextParams.LAST_DAMAGE_PLAYER);
        }
        return null;
    }

    /** Больше дропа: каждая стопка с шансом 25% за уровень становится на 1 больше. Сами блоки (булыжник, доски) не размножаются. */
    public static void moreDrops(List<ItemStack> items, int level, double multiplier, RandomSource random) {
        double chance = Math.min(1.0, level * MORE_DROPS_PER_LEVEL * multiplier);
        for (ItemStack stack : items) {
            if (stack.isEmpty() || stack.getMaxStackSize() == 1 || stack.getCount() >= stack.getMaxStackSize()) continue;
            if (stack.getItem() instanceof net.minecraft.world.item.BlockItem
                    && !(stack.getItem() instanceof net.minecraft.world.item.ItemNameBlockItem)) continue; // семена, морковь — можно
            if (random.nextDouble() < chance) stack.grow(1);
        }
    }

    /** Шансовое условие под удачей: с вероятностью 2,5% за уровень срабатывает сразу (иначе проверяется как обычно). */
    public static boolean luckyChance(LootContext context) {
        Player player = dropPlayer(context);
        int level = level(player);
        return level > 0 && context.getRandom().nextDouble() < crateBonus(level) * trinketMultiplier(player);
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
