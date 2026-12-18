package com.sinscold.newfishing.item;

import java.util.Map;

import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.registry.ModTags;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

/**
 * Очки рыбалки и наживка.
 * <p>
 * Очки складываются из деталей удочки, наживки, сумки для наживки, эффекта «Удача» и чар (приманка и везучий рыбак
 * по 0,3 за уровень). Чем больше очков, тем быстрее рыба подходит к поплавку и тем выше удача улова (больше рыбы и
 * сокровищ); чем меньше, тем больше мусора. Ванильные бонусы чар отдельно не применяются: они входят в очки.
 * <p>
 * Без подходящей наживки рыба к поплавку не плывёт. Какая наживка где работает, задают теги
 * `newfishing:baits/overworld`, `baits/nether`, `baits/end` (по измерению) и `baits/any` (везде).
 */
public final class FishingScore {
    /** Очки за предметы (детали удочки и наживка). Всё, чего здесь нет, даёт 0. */
    private static Map<Item, Double> points;

    /**
     * Очки, при которых удача улова нулевая (как в ванили без чар). Самое простое снаряжение (обычные леска, крючок и
     * наживка новичка) даёт 3 очка, то есть удачу −1: мусора больше. Максимум (около 12) даёт удачу около +3,4.
     */
    private static final double NEUTRAL_SCORE = 5.0;
    /** Сколько удачи лута даёт одно очко сверх нейтрального (и сколько отнимает ниже него). */
    private static final double LUCK_PER_POINT = 0.5;
    /** Ожидание рыбы: множитель = 1 − очки × это значение, но не меньше {@link #MIN_WAIT_FACTOR}. */
    private static final double WAIT_PER_POINT = 0.06;
    private static final double MIN_WAIT_FACTOR = 0.3;

    private static Map<Item, Double> points() {
        if (points == null) {
            points = Map.ofEntries(
                    // леска и крючок
                    Map.entry(ModItems.FISHING_HOOK.get(), 1.0),
                    Map.entry(ModItems.FISHING_LINE.get(), 1.0),
                    Map.entry(ModItems.GARLAND_LINE.get(), 1.0),
                    Map.entry(ModItems.ORNAMENT_HOOK.get(), 1.0),
                    Map.entry(ModItems.NETHERITE_HOOK.get(), 2.0),
                    Map.entry(ModItems.NETHERITE_LINE.get(), 2.0),
                    Map.entry(ModItems.ENDER_HOOK.get(), 3.0),
                    Map.entry(ModItems.MECHANICAL_HOOK.get(), 3.0),
                    Map.entry(ModItems.WHITE_PEARL_HOOK.get(), 2.0),
                    Map.entry(ModItems.BLACK_PEARL_HOOK.get(), 2.0),
                    Map.entry(ModItems.PINK_PEARL_HOOK.get(), 2.0),
                    Map.entry(ModItems.PHANTOM_LINE.get(), 3.0),
                    // наживка
                    Map.entry(ModItems.BEGINNER_BAIT.get(), 1.0),
                    Map.entry(ModItems.AMATEUR_BAIT.get(), 1.5),
                    Map.entry(ModItems.PRO_BAIT.get(), 4.0),
                    Map.entry(ModItems.WORM.get(), 2.0),
                    Map.entry(ModItems.FAT_GRUB.get(), 2.0),
                    Map.entry(ModItems.URCHIN_PULP.get(), 1.5),
                    Map.entry(ModItems.CANDY_CANE.get(), 1.0),
                    Map.entry(ModItems.GINGERBREAD_MAN.get(), 1.0),
                    Map.entry(Items.WARPED_FUNGUS, 2.0),
                    Map.entry(Items.CHORUS_FRUIT, 3.0),
                    Map.entry(Items.POPPED_CHORUS_FRUIT, 3.5));
        }
        return points;
    }

    public static double pointsOf(ItemStack stack) {
        if (isCapturedEndermite(stack)) return ENDERMITE_POINTS;
        if (isCapturedBeetle(stack)) return BEETLE_POINTS; // как был у предмета «жук»
        return stack.isEmpty() ? 0.0 : points().getOrDefault(stack.getItem(), 0.0);
    }

    /** Сила деталей: леска + крючок + наживка (пересчитывается при вкладывании, см. RodMods.set). */
    public static double partsPower(RodMods mods) {
        return pointsOf(mods.line()) + pointsOf(mods.hook()) + pointsOf(mods.bait());
    }

    /** Сохранённая сила деталей удочки; у удочек без сохранённого значения (из лута, старых миров) считается из деталей. */
    public static double partsPower(ItemStack rod) {
        Float stored = rod.get(com.sinscold.newfishing.registry.ModDataComponents.FISHING_POWER.get());
        return stored != null ? stored : partsPower(RodMods.get(rod));
    }

    /** Сила от чар удочки: приманка и везучий рыбак по 0,3 за уровень. */
    public static double enchantPower(ItemStack rod) {
        double power = 0.0;
        for (var entry : rod.getEnchantments().entrySet()) {
            if (entry.getKey().is(Enchantments.LURE) || entry.getKey().is(Enchantments.LUCK_OF_THE_SEA)) {
                power += 0.3 * entry.getIntValue();
            }
        }
        return power;
    }

    /** Полная сила рыбалки: детали + чары + сумка для наживки + эффект «Удача». Считается при забросе (и в подсказке). */
    public static double score(Player player, ItemStack rod, boolean baitBag) {
        double score = partsPower(rod) + enchantPower(rod);
        if (baitBag) score += 1.0;
        if (player != null && player.hasEffect(MobEffects.LUCK)) score += 1.0;
        if (player != null) score += weatherPower(player.level(), player.blockPosition());
        return score;
    }

    /**
     * Погода и время суток: дождь +1, гроза −1 (гром пугает рыбу), снегопад и места без осадков — без изменений;
     * утро +1, день 0, вечер +1, ночь −1 (в измерениях без смены дня и ночи время не действует).
     */
    public static double weatherPower(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        double power = 0.0;
        if (level.isRaining() && level.getBiome(pos).value().getPrecipitationAt(pos) == net.minecraft.world.level.biome.Biome.Precipitation.RAIN) {
            power += level.isThundering() ? -1.0 : 1.0;
        }
        if (level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime()) {
            long t = level.getDayTime() % 24000L;
            if (t >= 23000L || t < 3000L) power += 1.0;       // утро
            else if (t >= 13500L) power -= 1.0;              // ночь
            else if (t >= 11000L) power += 1.0;              // вечер
        }
        return power;
    }

    /** Число для подсказки: целое без дробной части, иначе с одним знаком после запятой. */
    public static String format(double value) {
        double rounded = Math.round(value * 10.0) / 10.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
    }

    /** Удача лута для таблицы рыбалки: ниже нейтральных очков отрицательная (больше мусора), выше положительная. */
    public static float lootLuck(double score) {
        return (float) ((score - NEUTRAL_SCORE) * LUCK_PER_POINT);
    }

    /** Множитель времени ожидания рыбы. */
    public static double waitFactor(double score) {
        return Math.max(MIN_WAIT_FACTOR, 1.0 - score * WAIT_PER_POINT);
    }

    private static final double ENDERMITE_POINTS = 3.0;
    private static final double BEETLE_POINTS = 2.0;

    /** Пойманный жук (обычный; жук-убийца как наживка не годится) — наживка Верхнего мира. */
    public static boolean isCapturedBeetle(ItemStack stack) {
        return stack.is(ModItems.CAPTURED_MOB.get()) && CapturedMobs.type(stack) == ModEntities.BEETLE.get();
    }

    /** Пойманный эндермит (сачком) — наживка пустоты вместо прежнего предмета «эндермит». */
    public static boolean isCapturedEndermite(ItemStack stack) {
        return stack.is(ModItems.CAPTURED_MOB.get()) && CapturedMobs.type(stack) == net.minecraft.world.entity.EntityType.ENDERMITE;
    }

    /** Работает ли эта наживка в этом измерении (наживка профи и тег `baits/any` работают везде). */
    public static boolean baitWorks(ItemStack bait, Level level) {
        if (bait.isEmpty()) return false;
        if (bait.is(ModTags.BAITS_ANY)) return true;
        ResourceKey<Level> dimension = level.dimension();
        if (dimension == Level.OVERWORLD) return bait.is(ModTags.BAITS_OVERWORLD) || isCapturedBeetle(bait);
        if (dimension == Level.NETHER) return bait.is(ModTags.BAITS_NETHER);
        if (dimension == Level.END) return bait.is(ModTags.BAITS_END) || isCapturedEndermite(bait);
        return false;
    }

    private FishingScore() {}
}
